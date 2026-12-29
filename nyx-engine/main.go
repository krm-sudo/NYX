package main

import (
	"context"
	"crypto/sha1"
	"encoding/hex"
	"io"
	"database/sql"
	"encoding/json"
	"flag"
	"fmt"
	"mime"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"regexp"
	"strconv"
	"sort"
	"strings"
	"sync"
	"sync/atomic"
	"time"

	"go.mau.fi/whatsmeow"
	"go.mau.fi/whatsmeow/proto/waE2E"
	"go.mau.fi/whatsmeow/proto/waWa6"
	"go.mau.fi/whatsmeow/store"
	"go.mau.fi/whatsmeow/store/sqlstore"
	"go.mau.fi/whatsmeow/types"
	"go.mau.fi/whatsmeow/types/events"
	waLog "go.mau.fi/whatsmeow/util/log"
	_ "golang.org/x/crypto/x509roots/fallback"
	_ "modernc.org/sqlite"
)

type Engine struct {
	mu          sync.RWMutex
	dataDir     string
	mediaDir      string
	rvoVaultDir   string
	statusDir     string
	avatarDir     string
	avatarMu      sync.Mutex
	avatarChecked    map[string]time.Time
	groupNameChecked map[string]time.Time
	typingMu           sync.RWMutex
	typingMap          map[string]TypingInfo
	presenceMu         sync.Mutex
	presenceSubscribed map[string]time.Time
	token       string
	db          *sql.DB
	container   *sqlstore.Container
	client      *whatsmeow.Client
	pairingCode string
	lastError    string
	statusMu        sync.Mutex
	statusWebGen    atomic.Int64
	statusActive    atomic.Bool
	statusBusyUntil atomic.Int64
	postPairAndroid atomic.Bool
	pairingUntil    atomic.Int64
	statusProgMu    sync.RWMutex
	statusStage   string
	statusPercent int
	waLogger      *nyxWaLogger
	connMu        sync.Mutex
	connCh        chan struct{}
	updateSeq      atomic.Int64
	updateMu       sync.Mutex
	updateCh       chan struct{}
	groupNameCache   sync.Map
	lidToPnCache     sync.Map
	contactNameCache sync.Map
	fastMediaQueue    chan mediaDownloadJob
	videoMediaQueue   chan mediaDownloadJob
	reconnectMu       sync.Mutex
	lastReconnect     time.Time
	inflightDownloads sync.Map
	failedMu          sync.Mutex
	failedMediaJobs   map[string]mediaDownloadJob
}

type mediaDownloadJob struct {
	msgID      string
	mediaType  string
	mimeType   string
	isViewOnce bool
	isStatus   bool
	dl         whatsmeow.DownloadableMessage
}

type nyxWaLogEntry struct {
	at  time.Time
	msg string
}

type nyxWaLogger struct {
	mu      sync.Mutex
	module  string
	root    *nyxWaLogger
	entries []nyxWaLogEntry
}

func newNyxWaLogger(module string) *nyxWaLogger {
	l := &nyxWaLogger{module: module}
	l.root = l
	return l
}

func (l *nyxWaLogger) record(level, format string, args ...any) {
	r := l.root
	if r == nil {
		r = l
	}
	text := fmt.Sprintf("[%s/%s] "+format, append([]any{l.module, level}, args...)...)
	r.mu.Lock()
	defer r.mu.Unlock()
	r.entries = append(r.entries, nyxWaLogEntry{at: time.Now(), msg: text})
	if len(r.entries) > 48 {
		r.entries = r.entries[len(r.entries)-48:]
	}
}

func (l *nyxWaLogger) Warnf(msg string, args ...any)  { l.record("W", msg, args...) }
func (l *nyxWaLogger) Errorf(msg string, args ...any) { l.record("E", msg, args...) }
func (l *nyxWaLogger) Infof(msg string, args ...any)  {}
func (l *nyxWaLogger) Debugf(msg string, args ...any) {}
func (l *nyxWaLogger) Sub(module string) waLog.Logger {
	r := l.root
	if r == nil {
		r = l
	}
	return &nyxWaLogger{module: module, root: r}
}

func (l *nyxWaLogger) recentSince(since time.Time) []string {
	if l == nil {
		return nil
	}
	r := l.root
	if r == nil {
		r = l
	}
	r.mu.Lock()
	defer r.mu.Unlock()
	var out []string
	for _, e := range r.entries {
		if !e.at.Before(since) {
			out = append(out, e.msg)
		}
	}
	return out
}


type MsgRow struct {
	ID          string `json:"id"`
	ChatJID     string `json:"chatJid"`
	ChatName    string `json:"chatName"`
	SenderJID   string `json:"senderJid"`
	SenderName  string `json:"senderName"`
	IsFromMe    bool   `json:"isFromMe"`
	Text        string `json:"text"`
	MediaType   string `json:"mediaType"`
	MimeType    string `json:"mimeType"`
	MediaPath   string `json:"mediaPath"`
	IsViewOnce  bool   `json:"isViewOnce"`
	IsDeleted   bool   `json:"isDeleted"`
	DeletedAt    int64  `json:"deletedAt"`
	Timestamp    int64  `json:"timestamp"`
	QuotedID      string `json:"quotedId"`
	QuotedSender  string `json:"quotedSender"`
	QuotedText    string `json:"quotedText"`
	Reactions     string `json:"reactions"`
	AudioDuration int    `json:"audioDuration"`
	IsPtt         bool   `json:"isPtt"`
	AudioWaveform string `json:"audioWaveform"`
	MentionsJson  string `json:"mentionsJson"`
}

type ChatSummary struct {
	ChatJID       string `json:"chatJid"`
	ChatName      string `json:"chatName"`
	LastText      string `json:"lastText"`
	LastMediaType string `json:"lastMediaType"`
	LastTimestamp int64  `json:"lastTimestamp"`
	TotalCount    int    `json:"totalCount"`
	DeletedCount  int    `json:"deletedCount"`
	ViewOnceCount int    `json:"viewOnceCount"`
	UnreadCount   int    `json:"unreadCount"`
	AvatarPath    string `json:"avatarPath"`
}

type TypingInfo struct {
	ChatJID    string `json:"chatJid"`
	SenderJID  string `json:"senderJid"`
	SenderName string `json:"senderName"`
	Media      string `json:"media"`
	UpdatedAt  int64  `json:"updatedAt"`
}

type StatusRow struct {
	ID         string `json:"id"`
	SenderJID  string `json:"senderJid"`
	SenderName string `json:"senderName"`
	Text       string `json:"text"`
	MediaType  string `json:"mediaType"`
	MimeType   string `json:"mimeType"`
	MediaPath  string `json:"mediaPath"`
	IsDeleted  bool   `json:"isDeleted"`
	Timestamp  int64  `json:"timestamp"`
	AvatarPath string `json:"avatarPath"`
}

var (
	dnsMu         sync.RWMutex
	dnsServerList []string
	dnsInitOnce   sync.Once
)

func configureAndroidDNS(dnsList string) {
	servers := make([]string, 0, 8)
	seen := make(map[string]bool)
	addServer := func(raw string) {
		s := strings.TrimSpace(raw)
		if s == "" {
			return
		}
		if _, _, err := net.SplitHostPort(s); err != nil {
			s = net.JoinHostPort(s, "53")
		}
		if !seen[s] {
			seen[s] = true
			servers = append(servers, s)
		}
	}

	for _, part := range strings.Split(dnsList, ",") {
		addServer(part)
	}
	// Rock-solid public DNS fallbacks (Android has no /etc/resolv.conf)
	addServer("1.1.1.1:53")
	addServer("8.8.8.8:53")
	addServer("8.8.4.4:53")
	addServer("9.9.9.9:53")

	dnsMu.Lock()
	dnsServerList = servers
	dnsMu.Unlock()

	dnsInitOnce.Do(func() {
		net.DefaultResolver = &net.Resolver{
			PreferGo: true,
			Dial: func(ctx context.Context, network, address string) (net.Conn, error) {
				dnsMu.RLock()
				current := make([]string, len(dnsServerList))
				copy(current, dnsServerList)
				dnsMu.RUnlock()

				d := &net.Dialer{Timeout: 4 * time.Second}
				var lastErr error
				for _, srv := range current {
					conn, err := d.DialContext(ctx, "udp", srv)
					if err == nil {
						return conn, nil
					}
					lastErr = err
					conn, err = d.DialContext(ctx, "tcp", srv)
					if err == nil {
						return conn, nil
					}
					lastErr = err
				}
				return nil, lastErr
			},
		}
	})
}

func main() {
	port := flag.Int("port", 19847, "local HTTP port")
	dataDir := flag.String("data", ".", "data directory")
	token := flag.String("token", "", "shared auth token")
	dnsServers := flag.String("dns", "", "comma-separated DNS servers from Android")
	flag.Parse()

	configureAndroidDNS(*dnsServers)

	if err := os.MkdirAll(*dataDir, 0o700); err != nil {
		fmt.Fprintf(os.Stderr, "mkdir dataDir: %v\n", err)
		os.Exit(1)
	}
	mediaDir := filepath.Join(*dataDir, "media")
	rvoVaultDir := filepath.Join(*dataDir, "rvo_vault")
	statusDir := filepath.Join(*dataDir, "status_media")
	avatarDir := filepath.Join(*dataDir, "avatars")
	_ = os.MkdirAll(mediaDir, 0o700)
	_ = os.MkdirAll(rvoVaultDir, 0o700)
	_ = os.MkdirAll(statusDir, 0o700)
	_ = os.MkdirAll(avatarDir, 0o700)

	eng := &Engine{
		dataDir:       *dataDir,
		mediaDir:      mediaDir,
		rvoVaultDir:   rvoVaultDir,
		statusDir:     statusDir,
		avatarDir:     avatarDir,
		token:         *token,
		avatarChecked: make(map[string]time.Time),
		typingMap:          make(map[string]TypingInfo),
		presenceSubscribed: make(map[string]time.Time),
		updateCh:           make(chan struct{}),
		fastMediaQueue:     make(chan mediaDownloadJob, 512),
		videoMediaQueue:    make(chan mediaDownloadJob, 256),
		failedMediaJobs:    make(map[string]mediaDownloadJob),
	}

	if err := eng.initVaultDB(); err != nil {
		fmt.Fprintf(os.Stderr, "initVaultDB: %v\n", err)
		os.Exit(1)
	}

	if err := eng.initWhatsApp(); err != nil {
		eng.setError(err.Error())
	}

	mux := http.NewServeMux()
	mux.HandleFunc("/status", eng.auth(eng.handleStatus))
	mux.HandleFunc("/pair", eng.auth(eng.handlePair))
	mux.HandleFunc("/logout", eng.auth(eng.handleLogout))
	mux.HandleFunc("/chats", eng.auth(eng.handleChats))
	mux.HandleFunc("/messages", eng.auth(eng.handleMessages))
	mux.HandleFunc("/deleted", eng.auth(eng.handleDeleted))
	mux.HandleFunc("/viewonce", eng.auth(eng.handleViewOnce))
	mux.HandleFunc("/search", eng.auth(eng.handleSearch))
	mux.HandleFunc("/clear", eng.auth(eng.handleClear))
	mux.HandleFunc("/clear-chat", eng.auth(eng.handleClearChat))
	mux.HandleFunc("/send", eng.auth(eng.handleSend))
	mux.HandleFunc("/send-media", eng.auth(eng.handleSendMedia))
	mux.HandleFunc("/typing", eng.auth(eng.handleTyping))
	mux.HandleFunc("/statuses", eng.auth(eng.handleStatuses))
	mux.HandleFunc("/mark-read", eng.auth(eng.handleMarkRead))
	mux.HandleFunc("/post-status", eng.auth(eng.handlePostStatus))
	mux.HandleFunc("/post-status-progress", eng.auth(eng.handlePostStatusProgress))
	mux.HandleFunc("/revoke-status", eng.auth(eng.handleRevokeStatus))
	mux.HandleFunc("/status-privacy", eng.auth(eng.handleStatusPrivacy))
	mux.HandleFunc("/wait-update", eng.auth(eng.handleWaitUpdate))
	mux.HandleFunc("/temp-cache-stats", eng.auth(eng.handleTempCacheStats))
	mux.HandleFunc("/clear-temp-cache", eng.auth(eng.handleClearTempCache))
	mux.HandleFunc("/reconnect", eng.auth(eng.handleReconnect))

	eng.startMediaWorkers(6, 3)
	go eng.startTempCachePruner()
	go eng.startReconnectWatchdog()
	go eng.startFailedMediaRetryLoop()

	addr := fmt.Sprintf("127.0.0.1:%d", *port)
	srv := &http.Server{
		Addr:              addr,
		Handler:           mux,
		ReadHeaderTimeout: 10 * time.Second,
	}
	if err := srv.ListenAndServe(); err != nil {
		fmt.Fprintf(os.Stderr, "http server: %v\n", err)
		os.Exit(1)
	}
}

func (e *Engine) auth(next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		if e.token != "" && r.Header.Get("X-Nyx-Token") != e.token {
			http.Error(w, "unauthorized", http.StatusUnauthorized)
			return
		}
		w.Header().Set("Content-Type", "application/json; charset=utf-8")
		next(w, r)
	}
}

func (e *Engine) setError(msg string) {
	e.mu.Lock()
	e.lastError = msg
	e.mu.Unlock()
}

func (e *Engine) initVaultDB() error {
	dbPath := filepath.Join(e.dataDir, "nyx_vault.db")
	dsn := fmt.Sprintf("file:%s?_pragma=journal_mode(WAL)&_pragma=busy_timeout(5000)", dbPath)
	db, err := sql.Open("sqlite", dsn)
	if err != nil {
		return err
	}
	schema := `
	CREATE TABLE IF NOT EXISTS messages (
		id TEXT PRIMARY KEY,
		chat_jid TEXT NOT NULL,
		chat_name TEXT NOT NULL DEFAULT '',
		sender_jid TEXT NOT NULL DEFAULT '',
		sender_name TEXT NOT NULL DEFAULT '',
		is_from_me INTEGER NOT NULL DEFAULT 0,
		text TEXT NOT NULL DEFAULT '',
		media_type TEXT NOT NULL DEFAULT '',
		mime_type TEXT NOT NULL DEFAULT '',
		media_path TEXT NOT NULL DEFAULT '',
		is_view_once INTEGER NOT NULL DEFAULT 0,
		is_deleted INTEGER NOT NULL DEFAULT 0,
		deleted_at INTEGER NOT NULL DEFAULT 0,
		timestamp INTEGER NOT NULL DEFAULT 0,
		quoted_id TEXT NOT NULL DEFAULT '',
		quoted_sender TEXT NOT NULL DEFAULT '',
		quoted_text TEXT NOT NULL DEFAULT ''
	);
	CREATE INDEX IF NOT EXISTS idx_messages_chat ON messages(chat_jid, timestamp DESC);
	CREATE INDEX IF NOT EXISTS idx_messages_deleted ON messages(is_deleted, deleted_at DESC);
	CREATE INDEX IF NOT EXISTS idx_messages_vo ON messages(is_view_once, timestamp DESC);
	CREATE TABLE IF NOT EXISTS statuses (
		id TEXT PRIMARY KEY,
		sender_jid TEXT NOT NULL,
		sender_name TEXT NOT NULL DEFAULT '',
		text TEXT NOT NULL DEFAULT '',
		media_type TEXT NOT NULL DEFAULT '',
		mime_type TEXT NOT NULL DEFAULT '',
		media_path TEXT NOT NULL DEFAULT '',
		is_deleted INTEGER NOT NULL DEFAULT 0,
		timestamp INTEGER NOT NULL DEFAULT 0
	);
	CREATE INDEX IF NOT EXISTS idx_statuses_ts ON statuses(timestamp DESC);
	CREATE INDEX IF NOT EXISTS idx_statuses_sender ON statuses(sender_jid, timestamp DESC);
	CREATE TABLE IF NOT EXISTS chat_read_state (
		chat_jid TEXT PRIMARY KEY,
		last_read_ts INTEGER NOT NULL DEFAULT 0
	);
	CREATE TABLE IF NOT EXISTS saved_chats (
		chat_jid TEXT PRIMARY KEY,
		chat_name TEXT NOT NULL DEFAULT '',
		last_timestamp INTEGER NOT NULL DEFAULT 0
	);
	CREATE TABLE IF NOT EXISTS message_reactions (
		message_id TEXT NOT NULL,
		sender_jid TEXT NOT NULL,
		sender_name TEXT NOT NULL DEFAULT '',
		emoji TEXT NOT NULL,
		timestamp INTEGER NOT NULL DEFAULT 0,
		PRIMARY KEY (message_id, sender_jid)
	);
	CREATE INDEX IF NOT EXISTS idx_reactions_msg ON message_reactions(message_id);
	`
	if _, err := db.Exec(schema); err != nil {
		return err
	}
	// Safe migrations for existing vaults + lightweight SQLite tuning
	_, _ = db.Exec(`ALTER TABLE messages ADD COLUMN quoted_id TEXT NOT NULL DEFAULT ''`)
	_, _ = db.Exec(`ALTER TABLE messages ADD COLUMN quoted_sender TEXT NOT NULL DEFAULT ''`)
	_, _ = db.Exec(`ALTER TABLE messages ADD COLUMN quoted_text TEXT NOT NULL DEFAULT ''`)
	_, _ = db.Exec(`ALTER TABLE messages ADD COLUMN audio_duration INTEGER NOT NULL DEFAULT 0`)
	_, _ = db.Exec(`ALTER TABLE messages ADD COLUMN is_ptt INTEGER NOT NULL DEFAULT 0`)
	_, _ = db.Exec(`ALTER TABLE messages ADD COLUMN audio_waveform TEXT NOT NULL DEFAULT ''`)
	_, _ = db.Exec(`ALTER TABLE messages ADD COLUMN mentions_json TEXT NOT NULL DEFAULT ''`)
	_, _ = db.Exec(`CREATE INDEX IF NOT EXISTS idx_messages_chat_from_ts ON messages(chat_jid, is_from_me, timestamp DESC)`)
	_, _ = db.Exec(`PRAGMA synchronous = NORMAL; PRAGMA temp_store = MEMORY; PRAGMA cache_size = -6000;`)
	db.SetMaxOpenConns(4)
	db.SetMaxIdleConns(2)
	e.db = db
	return nil
}

// setClientPlatform switches ClientPayload UserAgent.Platform dynamically:
// - WEB during 8-digit pairing (prevents 400: bad-request on PairPhone)
// - ANDROID once paired/connected (RVO ClientPayload patch so WhatsApp delivers View-Once payloads)
func setClientPlatform(android bool) {
	if store.BaseClientPayload == nil || store.BaseClientPayload.UserAgent == nil {
		return
	}
	if android {
		store.BaseClientPayload.UserAgent.Platform = waWa6.ClientPayload_UserAgent_ANDROID.Enum()
	} else {
		store.BaseClientPayload.UserAgent.Platform = waWa6.ClientPayload_UserAgent_WEB.Enum()
	}
}

func (e *Engine) initWhatsApp() error {
	osName := "Nyx"
	store.DeviceProps.Os = &osName
	ctx := context.Background()
	waDB := filepath.Join(e.dataDir, "nyx_wa_session.db")
	dsn := fmt.Sprintf("file:%s?_pragma=foreign_keys(1)&_pragma=journal_mode(WAL)&_pragma=busy_timeout(5000)", waDB)
	container, err := sqlstore.New(ctx, "sqlite", dsn, waLog.Noop)
	if err != nil {
		return err
	}
	deviceStore, err := container.GetFirstDevice(ctx)
	if err != nil {
		return err
	}
	// Use ANDROID ClientPayload when already paired; WEB when unpaired for 8-digit PairPhone
	setClientPlatform(deviceStore.ID != nil)

	if e.waLogger == nil {
		e.waLogger = newNyxWaLogger("WA")
	}
	client := whatsmeow.NewClient(deviceStore, e.waLogger)
	client.AddEventHandler(e.onEvent)

	e.mu.Lock()
	e.container = container
	e.client = client
	e.mu.Unlock()

	if client.Store.ID != nil {
		go func() {
			setClientPlatform(true)
			if err := client.Connect(); err != nil {
				e.setError("Reconnect gagal: " + err.Error())
			}
		}()
	}
	return nil
}

func (e *Engine) resetWhatsAppSession() error {
	e.mu.Lock()
	oldCli := e.client
	oldCont := e.container
	e.client = nil
	e.container = nil
	e.pairingCode = ""
	e.postPairAndroid.Store(false)
	e.pairingUntil.Store(0)
	e.mu.Unlock()

	if oldCli != nil {
		oldCli.Disconnect()
	}
	if oldCont != nil {
		_ = oldCont.Close()
	}
	_ = os.Remove(filepath.Join(e.dataDir, "nyx_wa_session.db"))
	_ = os.Remove(filepath.Join(e.dataDir, "nyx_wa_session.db-wal"))
	_ = os.Remove(filepath.Join(e.dataDir, "nyx_wa_session.db-shm"))
	setClientPlatform(false)
	return e.initWhatsApp()
}

func (e *Engine) onEvent(rawEvt any) {
	switch evt := rawEvt.(type) {
	case *events.Connected:
		e.mu.Lock()
		e.lastError = ""
		if e.client != nil && e.client.Store.ID != nil {
			e.pairingCode = ""
		}
		e.mu.Unlock()
		e.connMu.Lock()
		if e.connCh != nil {
			close(e.connCh)
			e.connCh = nil
		}
		e.connMu.Unlock()
		e.notifyUpdate()
		if e.postPairAndroid.CompareAndSwap(true, false) {
			e.pairingUntil.Store(time.Now().Add(18 * time.Second).Unix())
			// Let primary WhatsApp finish its "Masuk..." & initial sync on the clean WEB session
			// before silently switching to ANDROID payload for View-Once delivery.
			go func() {
				time.Sleep(12 * time.Second)
				e.statusMu.Lock()
				defer e.statusMu.Unlock()
				e.mu.RLock()
				cli := e.client
				e.mu.RUnlock()
				if cli == nil || cli.Store.ID == nil {
					e.pairingUntil.Store(0)
					return
				}
				setClientPlatform(true)
				cli.Disconnect()
				time.Sleep(400 * time.Millisecond)
				for attempt := 0; attempt < 3; attempt++ {
					if err := cli.Connect(); err == nil {
						break
					}
					time.Sleep(1500 * time.Millisecond)
				}
				e.pairingUntil.Store(0)
				e.notifyUpdate()
				go e.flushFailedMediaJobs()
			}()
		} else if !e.isPairingBusy() {
			go e.flushFailedMediaJobs()
		}

	case *events.Receipt:
		if evt.Chat == types.StatusBroadcastJID && e.waLogger != nil && evt.Type == types.ReceiptTypeRetry {
			e.waLogger.Warnf("status retry receipt from %s ids=%v", evt.Sender.String(), evt.MessageIDs)
		}

	case *events.PairSuccess:
		// Keep WEB platform during the immediate 515 post-pair reconnect so WhatsApp's
		// "Masuk..." handshake completes cleanly without stalling or timing out.
		e.postPairAndroid.Store(true)
		e.pairingUntil.Store(time.Now().Add(25 * time.Second).Unix())
		e.mu.Lock()
		e.pairingCode = ""
		e.lastError = ""
		e.mu.Unlock()
		e.notifyUpdate()

	case *events.LoggedOut:
		e.mu.Lock()
		e.pairingCode = ""
		e.lastError = "Sesi WhatsApp terputus. Silakan pairing ulang."
		e.mu.Unlock()
		e.notifyUpdate()
		go func() {
			_ = e.resetWhatsAppSession()
			e.notifyUpdate()
		}()

	case *events.Message:
		e.handleIncomingMessage(evt)

	case *events.Disconnected, *events.StreamReplaced:
		e.notifyUpdate()

	case *events.ChatPresence:
		e.handleChatPresence(evt)
	}
}

func unwrapMessage(m *waE2E.Message) (*waE2E.Message, bool) {
	cur := m
	isViewOnce := false
	for depth := 0; cur != nil && depth < 8; depth++ {
		if vo := cur.GetViewOnceMessage(); vo != nil && vo.GetMessage() != nil {
			isViewOnce = true
			cur = vo.GetMessage()
			continue
		}
		if vo2 := cur.GetViewOnceMessageV2(); vo2 != nil && vo2.GetMessage() != nil {
			isViewOnce = true
			cur = vo2.GetMessage()
			continue
		}
		if vo2e := cur.GetViewOnceMessageV2Extension(); vo2e != nil && vo2e.GetMessage() != nil {
			isViewOnce = true
			cur = vo2e.GetMessage()
			continue
		}
		if eph := cur.GetEphemeralMessage(); eph != nil && eph.GetMessage() != nil {
			cur = eph.GetMessage()
			continue
		}
		if doc := cur.GetDocumentWithCaptionMessage(); doc != nil && doc.GetMessage() != nil {
			cur = doc.GetMessage()
			continue
		}
		if dsm := cur.GetDeviceSentMessage(); dsm != nil && dsm.GetMessage() != nil {
			cur = dsm.GetMessage()
			continue
		}
		if acm := cur.GetAssociatedChildMessage(); acm != nil && acm.GetMessage() != nil {
			cur = acm.GetMessage()
			continue
		}
		if lsm := cur.GetLottieStickerMessage(); lsm != nil && lsm.GetMessage() != nil {
			cur = lsm.GetMessage()
			continue
		}
		break
	}
	return cur, isViewOnce
}

func (e *Engine) resolveToPhoneJID(jid types.JID) types.JID {
	nonAD := jid.ToNonAD()
	if nonAD.Server == types.HiddenUserServer {
		key := nonAD.String()
		if cached, ok := e.lidToPnCache.Load(key); ok {
			if parsed, err := types.ParseJID(cached.(string)); err == nil && !parsed.IsEmpty() {
				return parsed
			}
		}
		e.mu.RLock()
		cli := e.client
		e.mu.RUnlock()
		if cli != nil && cli.Store != nil && cli.Store.LIDs != nil {
			if pn, err := cli.Store.LIDs.GetPNForLID(context.Background(), nonAD); err == nil && !pn.IsEmpty() && pn.User != "" {
				res := pn.ToNonAD()
				e.lidToPnCache.Store(key, res.String())
				return res
			}
		}
	}
	return nonAD
}

func (e *Engine) resolveChatName(chat types.JID, sender types.JID, pushName string, isFromMe bool) string {
	chat = e.resolveToPhoneJID(chat)
	if chat.Server == types.GroupServer {
		chatStr := chat.String()
		if cached, ok := e.groupNameCache.Load(chatStr); ok {
			if s := strings.TrimSpace(cached.(string)); s != "" {
				return s
			}
		}
		if e.db != nil {
			var dbName string
			if err := e.db.QueryRow(`SELECT chat_name FROM saved_chats WHERE chat_jid = ? AND chat_name != '' AND chat_name NOT LIKE 'Grup %' AND chat_name NOT LIKE '%@%' LIMIT 1`, chatStr).Scan(&dbName); err == nil {
				dbName = strings.TrimSpace(dbName)
				if dbName != "" {
					e.groupNameCache.Store(chatStr, dbName)
					return dbName
				}
			}
		}
		go e.ensureGroupNameAsync(chatStr)
		return "Grup " + chat.User
	}
	e.mu.RLock()
	cli := e.client
	e.mu.RUnlock()
	if cli != nil && cli.Store != nil && cli.Store.Contacts != nil {
		if contact, err := cli.Store.Contacts.GetContact(context.Background(), chat); err == nil {
			if fn := strings.TrimSpace(contact.FullName); fn != "" {
				return fn
			}
			if fn := strings.TrimSpace(contact.FirstName); fn != "" {
				return fn
			}
			if !isFromMe && strings.TrimSpace(pushName) != "" {
				return strings.TrimSpace(pushName)
			}
			if pn := strings.TrimSpace(contact.PushName); pn != "" {
				return pn
			}
		}
	}
	if !isFromMe && strings.TrimSpace(pushName) != "" {
		return strings.TrimSpace(pushName)
	}
	return "+" + chat.User
}

func (e *Engine) handleIncomingMessage(evt *events.Message) {
	if evt == nil || evt.Message == nil {
		return
	}
	info := evt.Info
	if info.Chat.Server == types.BroadcastServer {
		if info.Chat.User == "status" {
			e.handleIncomingStatus(evt)
		}
		return
	}
	if info.Chat.Server == types.NewsletterServer {
		return
	}
	if !info.IsFromMe {
		chatStr := info.Chat.ToNonAD().String()
		e.clearTyping(chatStr)
		go e.subscribePresenceAsync(chatStr)
	}

	rawMsg, isViewOnce := unwrapMessage(evt.Message)
	if evt.RawMessage != nil {
		rawFromWire, rawVO := unwrapMessage(evt.RawMessage)
		if rawVO {
			isViewOnce = true
		}
		if rawMsg == nil && rawFromWire != nil {
			rawMsg = rawFromWire
		}
	}
	if evt.IsViewOnce || evt.IsViewOnceV2 || evt.IsViewOnceV2Extension {
		isViewOnce = true
	}
	if rawMsg == nil {
		return
	}

	// 1. Detect REVOKE (Anti-Delete Shield: mark deleted WITHOUT wiping original text/media!)
	if pm := rawMsg.GetProtocolMessage(); pm != nil {
		if pm.GetType() == waE2E.ProtocolMessage_REVOKE && pm.GetKey() != nil {
			targetID := pm.GetKey().GetID()
			if targetID != "" {
				nowMs := time.Now().UnixMilli()
				_, _ = e.db.Exec(
					`UPDATE messages SET is_deleted = 1, deleted_at = CASE WHEN deleted_at = 0 THEN ? ELSE deleted_at END WHERE id = ?`,
					nowMs, targetID,
				)
				e.notifyUpdate()
			}
			return
		}
		return
	}

	// 1b. Detect REACTION (WhatsApp emoji reactions on messages)
	if rxn := rawMsg.GetReactionMessage(); rxn != nil && rxn.GetKey() != nil {
		targetID := strings.TrimSpace(rxn.GetKey().GetID())
		emoji := strings.TrimSpace(rxn.GetText())
		if targetID != "" {
			senderJID := info.Sender.ToNonAD().String()
			if info.IsFromMe {
				senderJID = "me"
			}
			senderName := "Anda"
			if !info.IsFromMe {
				senderName = strings.TrimSpace(info.PushName)
				if senderName == "" {
					senderName = info.Sender.User
				}
			}
			if emoji == "" {
				_, _ = e.db.Exec(`DELETE FROM message_reactions WHERE message_id = ? AND sender_jid = ?`, targetID, senderJID)
			} else {
				ts := info.Timestamp.UnixMilli()
				if ts <= 0 {
					ts = time.Now().UnixMilli()
				}
				_, _ = e.db.Exec(`
					INSERT INTO message_reactions (message_id, sender_jid, sender_name, emoji, timestamp)
					VALUES (?, ?, ?, ?, ?)
					ON CONFLICT(message_id, sender_jid) DO UPDATE SET
						sender_name = excluded.sender_name,
						emoji = excluded.emoji,
						timestamp = excluded.timestamp
				`, targetID, senderJID, senderName, emoji, ts)
			}
			e.notifyUpdate()
		}
		return
	}

	var text, mediaType, mimeType, audioWaveform string
	var audioDuration int
	var isPtt bool
	var thumbBytes []byte
	var downloadable whatsmeow.DownloadableMessage

	switch {
	case rawMsg.GetConversation() != "":
		text = rawMsg.GetConversation()
	case rawMsg.GetExtendedTextMessage() != nil:
		ext := rawMsg.GetExtendedTextMessage()
		if ext.GetViewOnce() {
			isViewOnce = true
		}
		text = ext.GetText()
	case rawMsg.GetImageMessage() != nil:
		img := rawMsg.GetImageMessage()
		if img.GetViewOnce() {
			isViewOnce = true
		}
		text = img.GetCaption()
		mediaType = "image"
		mimeType = img.GetMimetype()
		thumbBytes = img.GetJPEGThumbnail()
		downloadable = img
	case rawMsg.GetVideoMessage() != nil:
		vid := rawMsg.GetVideoMessage()
		if vid.GetViewOnce() {
			isViewOnce = true
		}
		text = vid.GetCaption()
		mediaType = "video"
		mimeType = vid.GetMimetype()
		thumbBytes = vid.GetJPEGThumbnail()
		downloadable = vid
	case rawMsg.GetPtvMessage() != nil:
		ptv := rawMsg.GetPtvMessage()
		if ptv.GetViewOnce() {
			isViewOnce = true
		}
		text = ptv.GetCaption()
		mediaType = "video"
		mimeType = ptv.GetMimetype()
		thumbBytes = ptv.GetJPEGThumbnail()
		downloadable = ptv
	case rawMsg.GetAudioMessage() != nil:
		aud := rawMsg.GetAudioMessage()
		if aud.GetViewOnce() {
			isViewOnce = true
		}
		mediaType = "audio"
		mimeType = aud.GetMimetype()
		audioDuration = int(aud.GetSeconds())
		isPtt = aud.GetPTT()
		audioWaveform = encodeWaveform(aud.GetWaveform())
		downloadable = aud
	case rawMsg.GetDocumentMessage() != nil:
		doc := rawMsg.GetDocumentMessage()
		text = doc.GetTitle()
		if doc.GetCaption() != "" {
			text = doc.GetCaption()
		}
		mediaType = "document"
		mimeType = doc.GetMimetype()
		downloadable = doc
	case rawMsg.GetStickerMessage() != nil:
		stk := rawMsg.GetStickerMessage()
		mediaType = "sticker"
		mimeType = stk.GetMimetype()
		downloadable = stk
	default:
		return
	}

	if text == "" && mediaType == "" {
		return
	}

	msgID := info.ID
	resolvedChat := info.Chat.ToNonAD()
	if resolvedChat.Server == types.HiddenUserServer {
		if info.IsFromMe && info.RecipientAlt.Server == types.DefaultUserServer && info.RecipientAlt.User != "" {
			resolvedChat = info.RecipientAlt.ToNonAD()
		} else if !info.IsFromMe && info.SenderAlt.Server == types.DefaultUserServer && info.SenderAlt.User != "" {
			resolvedChat = info.SenderAlt.ToNonAD()
		} else {
			resolvedChat = e.resolveToPhoneJID(resolvedChat)
		}
	}
	resolvedSender := info.Sender.ToNonAD()
	if resolvedSender.Server == types.HiddenUserServer {
		if info.SenderAlt.Server == types.DefaultUserServer && info.SenderAlt.User != "" {
			resolvedSender = info.SenderAlt.ToNonAD()
		} else {
			resolvedSender = e.resolveToPhoneJID(resolvedSender)
		}
	}
	chatJID := resolvedChat.String()
	senderJID := resolvedSender.String()
	senderName := strings.TrimSpace(info.PushName)
	if senderName == "" {
		if info.IsFromMe {
			senderName = "Saya"
		} else {
			senderName = "+" + resolvedSender.User
		}
	}
	chatName := e.resolveChatName(resolvedChat, resolvedSender, info.PushName, info.IsFromMe)
	tsMs := info.Timestamp.UnixMilli()
	if tsMs == 0 {
		tsMs = time.Now().UnixMilli()
	}

	quotedID, quotedSender, quotedText := e.extractQuotedContext(rawMsg)
	mentionsJSON := e.extractMentionsJSON(rawMsg)

	initialMediaPath := ""
	if len(thumbBytes) > 0 && e.mediaDir != "" {
		safeID := safeMediaIDRe.ReplaceAllString(msgID, "_")
		thumbPath := filepath.Join(e.mediaDir, safeID+"_thumb.jpg")
		if os.WriteFile(thumbPath, thumbBytes, 0o600) == nil {
			initialMediaPath = thumbPath
		}
	}

	// Insert with Anti-Wipe (INSERT OR IGNORE so we never overwrite an already-captured record!)
	_, _ = e.db.Exec(`
		INSERT OR IGNORE INTO messages
		(id, chat_jid, chat_name, sender_jid, sender_name, is_from_me, text, media_type, mime_type, media_path, is_view_once, is_deleted, deleted_at, timestamp, quoted_id, quoted_sender, quoted_text, audio_duration, is_ptt, audio_waveform, mentions_json)
		VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, ?, ?, ?, ?, ?, ?, ?, ?)
	`, msgID, chatJID, chatName, senderJID, senderName, boolToInt(info.IsFromMe), text, mediaType, mimeType, initialMediaPath, boolToInt(isViewOnce), tsMs, quotedID, quotedSender, quotedText, audioDuration, boolToInt(isPtt), audioWaveform, mentionsJSON)
	_, _ = e.db.Exec(`
		INSERT INTO saved_chats (chat_jid, chat_name, last_timestamp)
		VALUES (?, ?, ?)
		ON CONFLICT(chat_jid) DO UPDATE SET
			chat_name = CASE WHEN excluded.chat_name != '' AND excluded.chat_name NOT LIKE '+%' AND excluded.chat_name NOT LIKE '%@%' AND excluded.chat_name NOT LIKE 'Grup %' THEN excluded.chat_name WHEN saved_chats.chat_name = '' THEN excluded.chat_name ELSE saved_chats.chat_name END,
			last_timestamp = MAX(saved_chats.last_timestamp, excluded.last_timestamp)
	`, chatJID, chatName, tsMs)

	e.notifyUpdate()
	go e.ensureAvatarAsync(chatJID)

	// Queue ALL media types (including documents) on dual-lane worker pools so nothing stalls or gets dropped
	if downloadable != nil && (isViewOnce || mediaType == "image" || mediaType == "video" || mediaType == "audio" || mediaType == "sticker" || mediaType == "document") {
		e.enqueueMediaDownload(msgID, mediaType, mimeType, isViewOnce, false, downloadable)
	}
}

func (e *Engine) extractQuotedContext(rawMsg *waE2E.Message) (string, string, string) {
	if rawMsg == nil {
		return "", "", ""
	}
	var ci *waE2E.ContextInfo
	switch {
	case rawMsg.GetExtendedTextMessage() != nil:
		ci = rawMsg.GetExtendedTextMessage().GetContextInfo()
	case rawMsg.GetImageMessage() != nil:
		ci = rawMsg.GetImageMessage().GetContextInfo()
	case rawMsg.GetVideoMessage() != nil:
		ci = rawMsg.GetVideoMessage().GetContextInfo()
	case rawMsg.GetPtvMessage() != nil:
		ci = rawMsg.GetPtvMessage().GetContextInfo()
	case rawMsg.GetAudioMessage() != nil:
		ci = rawMsg.GetAudioMessage().GetContextInfo()
	case rawMsg.GetDocumentMessage() != nil:
		ci = rawMsg.GetDocumentMessage().GetContextInfo()
	case rawMsg.GetStickerMessage() != nil:
		ci = rawMsg.GetStickerMessage().GetContextInfo()
	}
	if ci == nil {
		return "", "", ""
	}
	quotedID := strings.TrimSpace(ci.GetStanzaID())
	qm := ci.GetQuotedMessage()
	if quotedID == "" && qm == nil {
		return "", "", ""
	}

	// Resolve quoted text preview
	var quotedText string
	if qm != nil {
		switch {
		case qm.GetConversation() != "":
			quotedText = qm.GetConversation()
		case qm.GetExtendedTextMessage() != nil:
			quotedText = qm.GetExtendedTextMessage().GetText()
		case qm.GetImageMessage() != nil:
			quotedText = strings.TrimSpace(qm.GetImageMessage().GetCaption())
			if quotedText == "" {
				quotedText = "Foto"
			}
		case qm.GetVideoMessage() != nil:
			quotedText = strings.TrimSpace(qm.GetVideoMessage().GetCaption())
			if quotedText == "" {
				quotedText = "Video"
			}
		case qm.GetPtvMessage() != nil:
			quotedText = strings.TrimSpace(qm.GetPtvMessage().GetCaption())
			if quotedText == "" {
				quotedText = "Video"
			}
		case qm.GetAudioMessage() != nil:
			quotedText = "Pesan Suara"
		case qm.GetStickerMessage() != nil:
			quotedText = "Stiker"
		case qm.GetDocumentMessage() != nil:
			quotedText = strings.TrimSpace(qm.GetDocumentMessage().GetCaption())
			if quotedText == "" {
				quotedText = strings.TrimSpace(qm.GetDocumentMessage().GetTitle())
			}
			if quotedText == "" {
				quotedText = "Dokumen"
			}
		}
	}

	// Resolve quoted sender name
	var quotedSender string
	participant := strings.TrimSpace(ci.GetParticipant())
	if quotedID != "" && e.db != nil {
		var dbSender, dbText string
		var dbFromMe int
		if err := e.db.QueryRow(`SELECT sender_name, text, is_from_me FROM messages WHERE id = ? LIMIT 1`, quotedID).Scan(&dbSender, &dbText, &dbFromMe); err == nil {
			if dbFromMe == 1 {
				quotedSender = "Anda"
			} else if strings.TrimSpace(dbSender) != "" {
				quotedSender = strings.TrimSpace(dbSender)
			}
			if quotedText == "" && strings.TrimSpace(dbText) != "" {
				quotedText = strings.TrimSpace(dbText)
			}
		}
	}
	if quotedSender == "" && participant != "" {
		if parsed, err := types.ParseJID(participant); err == nil {
			nonAD := e.resolveToPhoneJID(parsed)
			e.mu.RLock()
			cli := e.client
			e.mu.RUnlock()
			if cli != nil && cli.Store != nil && cli.Store.ID != nil && nonAD.User == cli.Store.ID.ToNonAD().User {
				quotedSender = "Anda"
			} else if e.db != nil {
				_ = e.db.QueryRow(`SELECT sender_name FROM messages WHERE sender_jid = ? AND sender_name != '' AND sender_name NOT LIKE '+%' ORDER BY timestamp DESC LIMIT 1`, nonAD.String()).Scan(&quotedSender)
			}
			if quotedSender == "" && cli != nil && cli.Store != nil && cli.Store.Contacts != nil {
				if contact, err := cli.Store.Contacts.GetContact(context.Background(), nonAD); err == nil && contact.Found {
					if contact.FullName != "" {
						quotedSender = contact.FullName
					} else if contact.PushName != "" {
						quotedSender = contact.PushName
					}
				}
			}
			if quotedSender == "" && nonAD.User != "" {
				quotedSender = "+" + nonAD.User
			}
		}
	}
	return quotedID, quotedSender, quotedText
}

var safeMediaIDRe = regexp.MustCompile(`[^a-zA-Z0-9_-]`)

func encodeWaveform(raw []byte) string {
	if len(raw) == 0 {
		return ""
	}
	const maxBars = 40
	var bars []string
	if len(raw) <= maxBars {
		bars = make([]string, len(raw))
		for i, b := range raw {
			v := int(b)
			if v > 100 {
				v = 100
			}
			bars[i] = strconv.Itoa(v)
		}
	} else {
		bars = make([]string, maxBars)
		for i := 0; i < maxBars; i++ {
			start := i * len(raw) / maxBars
			end := (i + 1) * len(raw) / maxBars
			if end <= start {
				end = start + 1
			}
			sum := 0
			for j := start; j < end && j < len(raw); j++ {
				sum += int(raw[j])
			}
			avg := sum / (end - start)
			if avg > 100 {
				avg = 100
			}
			bars[i] = strconv.Itoa(avg)
		}
	}
	return strings.Join(bars, ",")
}

func (e *Engine) extractMentionsJSON(rawMsg *waE2E.Message) string {
	if rawMsg == nil {
		return ""
	}
	var ci *waE2E.ContextInfo
	switch {
	case rawMsg.GetExtendedTextMessage() != nil:
		ci = rawMsg.GetExtendedTextMessage().GetContextInfo()
	case rawMsg.GetImageMessage() != nil:
		ci = rawMsg.GetImageMessage().GetContextInfo()
	case rawMsg.GetVideoMessage() != nil:
		ci = rawMsg.GetVideoMessage().GetContextInfo()
	case rawMsg.GetPtvMessage() != nil:
		ci = rawMsg.GetPtvMessage().GetContextInfo()
	case rawMsg.GetDocumentMessage() != nil:
		ci = rawMsg.GetDocumentMessage().GetContextInfo()
	}
	if ci == nil {
		return ""
	}
	mentioned := ci.GetMentionedJID()
	if len(mentioned) == 0 {
		return ""
	}
	e.mu.RLock()
	cli := e.client
	e.mu.RUnlock()

	type mentionEntry struct {
		PN   string `json:"pn"`
		Name string `json:"name"`
	}
	result := make(map[string]mentionEntry, len(mentioned))
	for _, rawJID := range mentioned {
		rawJID = strings.TrimSpace(rawJID)
		if rawJID == "" {
			continue
		}
		parsed, err := types.ParseJID(rawJID)
		if err != nil || parsed.User == "" {
			continue
		}
		rawUser := parsed.ToNonAD().User
		resolved := e.resolveToPhoneJID(parsed)
		pnDigits := ""
		if resolved.Server == types.DefaultUserServer && resolved.User != "" {
			pnDigits = resolved.User
		}
		name := ""
		if cli != nil && cli.Store != nil && cli.Store.ID != nil {
			selfUser := cli.Store.ID.ToNonAD().User
			if resolved.User == selfUser || rawUser == selfUser {
				name = "Anda"
			}
		}
		if name == "" && cli != nil && cli.Store != nil && cli.Store.Contacts != nil {
			if contact, err := cli.Store.Contacts.GetContact(context.Background(), resolved); err == nil && contact.Found {
				if fn := strings.TrimSpace(contact.FullName); fn != "" {
					name = fn
				} else if fn := strings.TrimSpace(contact.FirstName); fn != "" {
					name = fn
				} else if pn := strings.TrimSpace(contact.PushName); pn != "" {
					name = pn
				}
			}
		}
		if name == "" && e.db != nil {
			_ = e.db.QueryRow(`SELECT sender_name FROM messages WHERE (sender_jid = ? OR sender_jid = ?) AND sender_name != '' AND sender_name NOT LIKE '+%' AND sender_name NOT LIKE '%@%' ORDER BY timestamp DESC LIMIT 1`, resolved.String(), parsed.ToNonAD().String()).Scan(&name)
			name = strings.TrimSpace(name)
		}
		entry := mentionEntry{PN: pnDigits, Name: name}
		result[rawUser] = entry
		if pnDigits != "" && pnDigits != rawUser {
			result[pnDigits] = entry
		}
	}
	if len(result) == 0 {
		return ""
	}
	b, err := json.Marshal(result)
	if err != nil {
		return ""
	}
	return string(b)
}

func (e *Engine) startMediaWorkers(fastCount, videoCount int) {
	runJob := func(job mediaDownloadJob) {
		if job.isStatus {
			e.preDecryptStatusMedia(job.msgID, job.mediaType, job.mimeType, job.dl)
		} else {
			e.preDecryptAndSave(job.msgID, job.mediaType, job.mimeType, job.isViewOnce, job.dl)
		}
	}
	for i := 0; i < fastCount; i++ {
		go func() {
			for job := range e.fastMediaQueue {
				runJob(job)
			}
		}()
	}
	for i := 0; i < videoCount; i++ {
		go func() {
			for job := range e.videoMediaQueue {
				runJob(job)
			}
		}()
	}
}

func (e *Engine) enqueueMediaDownload(msgID, mediaType, mimeType string, isViewOnce, isStatus bool, dl whatsmeow.DownloadableMessage) {
	// View-Once ALWAYS bypasses queues so it decrypts immediately (<1s)
	if isViewOnce && !isStatus {
		go e.preDecryptAndSave(msgID, mediaType, mimeType, true, dl)
		return
	}
	job := mediaDownloadJob{
		msgID:      msgID,
		mediaType:  mediaType,
		mimeType:   mimeType,
		isViewOnce: isViewOnce,
		isStatus:   isStatus,
		dl:         dl,
	}
	targetQueue := e.fastMediaQueue
	if mediaType == "video" {
		targetQueue = e.videoMediaQueue
	}
	// Never silently drop media jobs when a burst fills the buffer
	select {
	case targetQueue <- job:
	default:
		go func() {
			targetQueue <- job
		}()
	}
}

func (e *Engine) isPairingBusy() bool {
	return e.postPairAndroid.Load() || time.Now().Unix() < e.pairingUntil.Load()
}

func (e *Engine) isStatusBusy() bool {
	return e.statusActive.Load() || time.Now().Unix() < e.statusBusyUntil.Load()
}

func (e *Engine) rememberFailedMediaJob(job mediaDownloadJob) {
	e.failedMu.Lock()
	defer e.failedMu.Unlock()
	if len(e.failedMediaJobs) >= 64 {
		for k := range e.failedMediaJobs {
			delete(e.failedMediaJobs, k)
			break
		}
	}
	key := job.msgID
	if job.isStatus {
		key = "status:" + job.msgID
	}
	e.failedMediaJobs[key] = job
}

func (e *Engine) flushFailedMediaJobs() {
	if e.isPairingBusy() || e.isStatusBusy() {
		return
	}
	e.mu.RLock()
	cli := e.client
	e.mu.RUnlock()
	if cli == nil || !cli.IsConnected() {
		return
	}
	e.failedMu.Lock()
	if len(e.failedMediaJobs) == 0 {
		e.failedMu.Unlock()
		return
	}
	jobs := make([]mediaDownloadJob, 0, len(e.failedMediaJobs))
	for k, j := range e.failedMediaJobs {
		jobs = append(jobs, j)
		delete(e.failedMediaJobs, k)
	}
	e.failedMu.Unlock()

	for _, job := range jobs {
		e.enqueueMediaDownload(job.msgID, job.mediaType, job.mimeType, job.isViewOnce, job.isStatus, job.dl)
	}
}

func (e *Engine) startFailedMediaRetryLoop() {
	ticker := time.NewTicker(25 * time.Second)
	defer ticker.Stop()
	for range ticker.C {
		e.flushFailedMediaJobs()
	}
}

func (e *Engine) triggerReconnect(force bool) bool {
	e.reconnectMu.Lock()
	defer e.reconnectMu.Unlock()

	if !force && time.Since(e.lastReconnect) < 5*time.Second {
		return false
	}
	if e.isPairingBusy() || e.isStatusBusy() {
		return false
	}

	e.mu.RLock()
	cli := e.client
	e.mu.RUnlock()
	if cli == nil || cli.Store.ID == nil {
		return false
	}
	if !force && cli.IsConnected() {
		return true
	}

	e.lastReconnect = time.Now()
	setClientPlatform(true)
	if force && cli.IsConnected() {
		cli.Disconnect()
		time.Sleep(300 * time.Millisecond)
	}
	if err := cli.Connect(); err != nil {
		e.setError("Reconnect gagal: " + err.Error())
		e.notifyUpdate()
		return false
	}
	e.mu.Lock()
	e.lastError = ""
	e.mu.Unlock()
	e.notifyUpdate()
	go e.flushFailedMediaJobs()
	return true
}

func (e *Engine) startReconnectWatchdog() {
	time.Sleep(6 * time.Second)
	ticker := time.NewTicker(8 * time.Second)
	defer ticker.Stop()
	for range ticker.C {
		if e.isPairingBusy() || e.isStatusBusy() {
			continue
		}
		e.mu.RLock()
		cli := e.client
		e.mu.RUnlock()
		if cli == nil || cli.Store.ID == nil {
			continue
		}
		if !cli.IsConnected() {
			e.triggerReconnect(false)
		}
	}
}

func (e *Engine) handleReconnect(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
		return
	}
	var body struct {
		DNS   string `json:"dns"`
		Force bool   `json:"force"`
	}
	_ = json.NewDecoder(r.Body).Decode(&body)
	if strings.TrimSpace(body.DNS) != "" {
		configureAndroidDNS(body.DNS)
	}
	ok := e.triggerReconnect(body.Force)
	_ = json.NewEncoder(w).Encode(map[string]any{"ok": ok})
}

func (e *Engine) preDecryptAndSave(msgID, mediaType, mimeType string, isViewOnce bool, dl whatsmeow.DownloadableMessage) {
	if _, loaded := e.inflightDownloads.LoadOrStore(msgID, struct{}{}); loaded {
		return
	}
	defer e.inflightDownloads.Delete(msgID)

	e.mu.RLock()
	cli := e.client
	e.mu.RUnlock()
	if cli == nil {
		return
	}

	maxMediaBytes := 64 * 1024 * 1024
	dlTimeout := 25 * time.Second
	if mediaType == "video" {
		maxMediaBytes = 100 * 1024 * 1024
		dlTimeout = 35 * time.Second
	}
	var data []byte
	var err error
	backoffs := []time.Duration{0, 1000 * time.Millisecond}
	for _, wait := range backoffs {
		if wait > 0 {
			time.Sleep(wait)
		}
		ctx, cancel := context.WithTimeout(context.Background(), dlTimeout)
		data, err = cli.Download(ctx, dl)
		cancel()
		if err == nil && len(data) > 0 {
			break
		}
	}
	if err != nil || len(data) == 0 {
		e.rememberFailedMediaJob(mediaDownloadJob{
			msgID: msgID, mediaType: mediaType, mimeType: mimeType,
			isViewOnce: isViewOnce, isStatus: false, dl: dl,
		})
		return
	}
	if len(data) > maxMediaBytes {
		return
	}

	ext := guessExt(mediaType, mimeType)
	safeID := safeMediaIDRe.ReplaceAllString(msgID, "_")
	outPath := filepath.Join(e.mediaDir, safeID+ext)
	if isViewOnce && e.rvoVaultDir != "" {
		rvoPath := filepath.Join(e.rvoVaultDir, safeID+ext)
		if err := os.WriteFile(rvoPath, data, 0o600); err != nil {
			return
		}
		outPath = rvoPath
	} else {
		if err := os.WriteFile(outPath, data, 0o600); err != nil {
			return
		}
	}
	// Anti-Wipe Shield: only populate media_path if still empty or upgrading from _thumb.jpg
	_, _ = e.db.Exec(`UPDATE messages SET media_path = ? WHERE id = ? AND (media_path = '' OR media_path IS NULL OR media_path LIKE '%_thumb.jpg')`, outPath, msgID)
	thumbPath := filepath.Join(e.mediaDir, safeID+"_thumb.jpg")
	if thumbPath != outPath {
		_ = os.Remove(thumbPath)
	}
	e.notifyUpdate()
}

func guessExt(mediaType, mimeType string) string {
	if mimeType != "" {
		if exts, err := mime.ExtensionsByType(strings.Split(mimeType, ";")[0]); err == nil && len(exts) > 0 {
			for _, ex := range exts {
				if ex == ".jpg" || ex == ".png" || ex == ".webp" || ex == ".mp4" || ex == ".ogg" || ex == ".mp3" || ex == ".m4a" || ex == ".pdf" {
					return ex
				}
			}
			return exts[0]
		}
	}
	switch mediaType {
	case "image":
		return ".jpg"
	case "video":
		return ".mp4"
	case "audio":
		return ".ogg"
	case "sticker":
		return ".webp"
	default:
		return ".bin"
	}
}

func boolToInt(b bool) int {
	if b {
		return 1
	}
	return 0
}

func cleanPhone(raw string) string {
	digits := regexp.MustCompile(`\D`).ReplaceAllString(strings.TrimSpace(raw), "")
	if strings.HasPrefix(digits, "0") && len(digits) >= 9 {
		digits = "62" + digits[1:]
	}
	return digits
}

func (e *Engine) handleStatus(w http.ResponseWriter, r *http.Request) {
	e.mu.RLock()
	cli := e.client
	code := e.pairingCode
	lastErr := e.lastError
	e.mu.RUnlock()

	connected := false
	loggedIn := false
	jid := ""
	pushName := ""
	if cli != nil {
		connected = cli.IsConnected()
		loggedIn = cli.IsLoggedIn() && cli.Store.ID != nil
		if cli.Store.ID != nil {
			jid = cli.Store.ID.ToNonAD().String()
			pushName = cli.Store.PushName
		}
	}

	var totalCount, delCount, voCount int
	_ = e.db.QueryRow(`SELECT COUNT(*), COALESCE(SUM(CASE WHEN is_deleted=1 THEN 1 ELSE 0 END),0), COALESCE(SUM(CASE WHEN is_view_once=1 THEN 1 ELSE 0 END),0) FROM messages`).
		Scan(&totalCount, &delCount, &voCount)

	_ = json.NewEncoder(w).Encode(map[string]any{
		"connected":     connected,
		"loggedIn":      loggedIn,
		"jid":           jid,
		"pushName":      pushName,
		"pairingCode":   code,
		"lastError":     lastErr,
		"messageCount":  totalCount,
		"deletedCount":  delCount,
		"viewOnceCount": voCount,
	})
}

func (e *Engine) handlePair(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
		return
	}
	var body struct {
		Phone string `json:"phone"`
	}
	if err := json.NewDecoder(r.Body).Decode(&body); err != nil {
		http.Error(w, `{"error":"invalid json"}`, http.StatusBadRequest)
		return
	}
	phone := cleanPhone(body.Phone)
	if len(phone) < 9 {
		w.WriteHeader(http.StatusBadRequest)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "Nomor WhatsApp tidak valid (contoh: 0812xxxx atau 62812xxxx)."})
		return
	}

	e.mu.RLock()
	cli := e.client
	e.mu.RUnlock()
	if cli == nil {
		if err := e.initWhatsApp(); err != nil {
			w.WriteHeader(http.StatusInternalServerError)
			_ = json.NewEncoder(w).Encode(map[string]string{"error": err.Error()})
			return
		}
		e.mu.RLock()
		cli = e.client
		e.mu.RUnlock()
	}

	if cli.Store.ID != nil {
		_ = json.NewEncoder(w).Encode(map[string]any{"alreadyLoggedIn": true, "jid": cli.Store.ID.ToNonAD().String()})
		return
	}

	e.postPairAndroid.Store(false)
	e.pairingUntil.Store(time.Now().Add(90 * time.Second).Unix())
	setClientPlatform(false)
	// Always start from a fresh WEB WebSocket so retrying after a failed/slow attempt never reuses a stale socket
	if cli.IsConnected() {
		cli.Disconnect()
		time.Sleep(300 * time.Millisecond)
	}
	if err := cli.Connect(); err != nil {
		// Auto-recover if WhatsApp remotely logged out / deleted the previous device store
		if rerr := e.resetWhatsAppSession(); rerr == nil {
			e.mu.RLock()
			cli = e.client
			e.mu.RUnlock()
			setClientPlatform(false)
			if cli != nil {
				err = cli.Connect()
			}
		}
		if err != nil {
			e.setError(err.Error())
			w.WriteHeader(http.StatusInternalServerError)
			_ = json.NewEncoder(w).Encode(map[string]string{"error": "Gagal terhubung ke server WhatsApp: " + err.Error()})
			return
		}
	}
	time.Sleep(1200 * time.Millisecond)

	ctx, cancel := context.WithTimeout(context.Background(), 25*time.Second)
	defer cancel()
	code, err := cli.PairPhone(ctx, phone, true, whatsmeow.PairClientChrome, "Chrome (Linux)")
	if err != nil {
		e.setError(err.Error())
		w.WriteHeader(http.StatusInternalServerError)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "Gagal membuat kode pairing: " + err.Error()})
		return
	}

	e.mu.Lock()
	e.pairingCode = code
	e.lastError = ""
	e.mu.Unlock()

	_ = json.NewEncoder(w).Encode(map[string]string{"code": code})
}

func (e *Engine) handleLogout(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
		return
	}
	e.mu.Lock()
	cli := e.client
	cont := e.container
	e.client = nil
	e.container = nil
	e.pairingCode = ""
	e.lastError = ""
	e.postPairAndroid.Store(false)
	e.pairingUntil.Store(0)
	e.mu.Unlock()

	if cli != nil {
		ctx, cancel := context.WithTimeout(context.Background(), 3*time.Second)
		_ = cli.Logout(ctx)
		cancel()
		cli.Disconnect()
	}
	if cont != nil {
		_ = cont.Close()
	}
	_ = os.Remove(filepath.Join(e.dataDir, "nyx_wa_session.db"))
	_ = os.Remove(filepath.Join(e.dataDir, "nyx_wa_session.db-wal"))
	_ = os.Remove(filepath.Join(e.dataDir, "nyx_wa_session.db-shm"))
	setClientPlatform(false)
	_ = e.initWhatsApp()

	_ = json.NewEncoder(w).Encode(map[string]bool{"ok": true})
}

func (e *Engine) handleChats(w http.ResponseWriter, r *http.Request) {
	rows, err := e.db.Query(`
		WITH agg AS (
			SELECT
				chat_jid,
				MAX(timestamp) AS max_ts,
				COUNT(*) AS total_cnt,
				SUM(CASE WHEN is_deleted = 1 THEN 1 ELSE 0 END) AS del_cnt,
				SUM(CASE WHEN is_view_once = 1 THEN 1 ELSE 0 END) AS vo_cnt,
				MAX(CASE WHEN is_from_me = 1 THEN timestamp ELSE 0 END) AS max_me_ts
			FROM messages
			GROUP BY chat_jid
		),
		all_chats AS (
			SELECT chat_jid FROM agg
			UNION
			SELECT chat_jid FROM saved_chats
		)
		SELECT
			c.chat_jid,
			COALESCE(
				NULLIF((SELECT chat_name FROM saved_chats WHERE chat_jid = c.chat_jid AND chat_name != '' AND chat_name NOT LIKE '+%' AND chat_name NOT LIKE '%@%' AND chat_name NOT LIKE 'Grup %'), ''),
				(SELECT chat_name FROM messages WHERE chat_jid = c.chat_jid AND chat_name != '' AND chat_name NOT LIKE '+%' AND chat_name NOT LIKE '%@%' AND chat_name NOT LIKE 'Grup %' ORDER BY timestamp DESC LIMIT 1),
				(SELECT chat_name FROM messages WHERE chat_jid = c.chat_jid AND chat_name != '' ORDER BY timestamp DESC LIMIT 1),
				NULLIF((SELECT chat_name FROM saved_chats WHERE chat_jid = c.chat_jid), ''),
				c.chat_jid
			),
			COALESCE((SELECT text FROM messages WHERE chat_jid = c.chat_jid ORDER BY timestamp DESC LIMIT 1), ''),
			COALESCE((SELECT media_type FROM messages WHERE chat_jid = c.chat_jid ORDER BY timestamp DESC LIMIT 1), ''),
			MAX(COALESCE(a.max_ts, 0), COALESCE(sc.last_timestamp, 0)) AS last_ts,
			COALESCE(a.total_cnt, 0) AS total_cnt,
			COALESCE(a.del_cnt, 0) AS del_cnt,
			COALESCE(a.vo_cnt, 0) AS vo_cnt,
			COALESCE((
				SELECT COUNT(*) FROM messages m
				WHERE m.chat_jid = c.chat_jid
				  AND m.is_from_me = 0
				  AND m.timestamp > MAX(COALESCE(rs.last_read_ts, 0), COALESCE(a.max_me_ts, 0))
			), 0) AS unread_cnt
		FROM all_chats c
		LEFT JOIN agg a ON a.chat_jid = c.chat_jid
		LEFT JOIN saved_chats sc ON sc.chat_jid = c.chat_jid
		LEFT JOIN chat_read_state rs ON rs.chat_jid = c.chat_jid
		ORDER BY last_ts DESC
		LIMIT 200
	`)
	if err != nil {
		http.Error(w, err.Error(), http.StatusInternalServerError)
		return
	}
	defer rows.Close()

	e.mu.RLock()
	cliContacts := e.client
	e.mu.RUnlock()
	out := make([]ChatSummary, 0)
	for rows.Next() {
		var c ChatSummary
		if err := rows.Scan(&c.ChatJID, &c.ChatName, &c.LastText, &c.LastMediaType, &c.LastTimestamp, &c.TotalCount, &c.DeletedCount, &c.ViewOnceCount, &c.UnreadCount); err == nil {
			if strings.HasSuffix(c.ChatJID, "@g.us") {
				if c.ChatName == "" || strings.HasPrefix(c.ChatName, "Grup ") || strings.Contains(c.ChatName, "@") {
					go e.ensureGroupNameAsync(c.ChatJID)
				}
			} else if cliContacts != nil && cliContacts.Store != nil && cliContacts.Store.Contacts != nil {
				if cachedName, ok := e.contactNameCache.Load(c.ChatJID); ok {
					if s, sok := cachedName.(string); sok && s != "" {
						c.ChatName = s
					}
				} else if parsed, perr := types.ParseJID(c.ChatJID); perr == nil {
					resolvedJID := e.resolveToPhoneJID(parsed)
					foundName := ""
					if contact, cerr := cliContacts.Store.Contacts.GetContact(context.Background(), resolvedJID); cerr == nil {
						if fn := strings.TrimSpace(contact.FullName); fn != "" {
							foundName = fn
						} else if fn := strings.TrimSpace(contact.FirstName); fn != "" {
							foundName = fn
						}
					}
					e.contactNameCache.Store(c.ChatJID, foundName)
					if foundName != "" {
						c.ChatName = foundName
					}
				}
			}
			if strings.HasSuffix(c.ChatJID, "@lid") {
				if parsed, perr := types.ParseJID(c.ChatJID); perr == nil {
					pn := e.resolveToPhoneJID(parsed)
					if pn.Server == types.DefaultUserServer && pn.User != "" {
						if c.ChatName == "" || strings.HasPrefix(c.ChatName, "+") || strings.Contains(c.ChatName, "@") {
							c.ChatName = e.resolveChatName(pn, pn, "", true)
						}
					}
				}
			}
			av := e.avatarFilePath(c.ChatJID)
			if fi, err := os.Stat(av); err == nil && fi.Size() > 100 {
				c.AvatarPath = av
			} else {
				go e.ensureAvatarAsync(c.ChatJID)
			}
			out = append(out, c)
		}
	}
	_ = json.NewEncoder(w).Encode(out)
}

func (e *Engine) handleMarkRead(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
		return
	}
	var body struct {
		ChatJID   string `json:"chatJid"`
		Timestamp int64  `json:"timestamp"`
	}
	if err := json.NewDecoder(r.Body).Decode(&body); err != nil || strings.TrimSpace(body.ChatJID) == "" {
		http.Error(w, "invalid payload", http.StatusBadRequest)
		return
	}
	ts := body.Timestamp
	if ts <= 0 {
		ts = time.Now().UnixMilli()
	}
	_, _ = e.db.Exec(`
		INSERT INTO chat_read_state (chat_jid, last_read_ts)
		VALUES (?, ?)
		ON CONFLICT(chat_jid) DO UPDATE SET last_read_ts = MAX(chat_read_state.last_read_ts, excluded.last_read_ts)
	`, body.ChatJID, ts)
	_ = json.NewEncoder(w).Encode(map[string]bool{"ok": true})
}

const msgSelectCols = `id, chat_jid, chat_name, sender_jid, sender_name, is_from_me, text, media_type, mime_type, media_path, is_view_once, is_deleted, deleted_at, timestamp, COALESCE(quoted_id,''), COALESCE(quoted_sender,''), COALESCE(quoted_text,''), COALESCE((SELECT GROUP_CONCAT(emoji, '|') FROM message_reactions WHERE message_id = messages.id), ''), COALESCE(audio_duration, 0), COALESCE(is_ptt, 0), COALESCE(audio_waveform, ''), COALESCE(mentions_json, '')`

func scanMsgRows(rows *sql.Rows) []MsgRow {
	out := make([]MsgRow, 0)
	for rows.Next() {
		var m MsgRow
		var fromMe, isVO, isDel, isPtt int
		if err := rows.Scan(
			&m.ID, &m.ChatJID, &m.ChatName, &m.SenderJID, &m.SenderName,
			&fromMe, &m.Text, &m.MediaType, &m.MimeType, &m.MediaPath,
			&isVO, &isDel, &m.DeletedAt, &m.Timestamp,
			&m.QuotedID, &m.QuotedSender, &m.QuotedText, &m.Reactions,
			&m.AudioDuration, &isPtt, &m.AudioWaveform, &m.MentionsJson,
		); err == nil {
			m.IsFromMe = fromMe == 1
			m.IsViewOnce = isVO == 1
			m.IsDeleted = isDel == 1
			m.IsPtt = isPtt == 1
			if m.IsViewOnce && m.MediaPath != "" {
				if _, statErr := os.Stat(m.MediaPath); statErr != nil {
					rvoCandidate := filepath.Join(filepath.Dir(filepath.Dir(m.MediaPath)), "rvo_vault", filepath.Base(m.MediaPath))
					if _, rvoErr := os.Stat(rvoCandidate); rvoErr == nil {
						m.MediaPath = rvoCandidate
					}
				}
			}
			out = append(out, m)
		}
	}
	return out
}

func (e *Engine) handleMessages(w http.ResponseWriter, r *http.Request) {
	chatJID := strings.TrimSpace(r.URL.Query().Get("chatJid"))
	if chatJID != "" {
		go e.subscribePresenceAsync(chatJID)
	}
	rows, err := e.db.Query(`
		SELECT * FROM (
			SELECT `+msgSelectCols+`
			FROM messages
			WHERE chat_jid = ?
			ORDER BY timestamp DESC
			LIMIT 500
		) sub
		ORDER BY timestamp ASC
	`, chatJID)
	if err != nil {
		http.Error(w, err.Error(), http.StatusInternalServerError)
		return
	}
	defer rows.Close()
	_ = json.NewEncoder(w).Encode(scanMsgRows(rows))
}

func (e *Engine) handleDeleted(w http.ResponseWriter, r *http.Request) {
	rows, err := e.db.Query(`
		SELECT ` + msgSelectCols + `
		FROM messages
		WHERE is_deleted = 1
		ORDER BY deleted_at DESC, timestamp DESC
		LIMIT 200
	`)
	if err != nil {
		http.Error(w, err.Error(), http.StatusInternalServerError)
		return
	}
	defer rows.Close()
	_ = json.NewEncoder(w).Encode(scanMsgRows(rows))
}

func (e *Engine) handleViewOnce(w http.ResponseWriter, r *http.Request) {
	rows, err := e.db.Query(`
		SELECT ` + msgSelectCols + `
		FROM messages
		WHERE is_view_once = 1 OR media_path != ''
		ORDER BY is_view_once DESC, timestamp DESC
		LIMIT 200
	`)
	if err != nil {
		http.Error(w, err.Error(), http.StatusInternalServerError)
		return
	}
	defer rows.Close()
	_ = json.NewEncoder(w).Encode(scanMsgRows(rows))
}

func (e *Engine) handleSearch(w http.ResponseWriter, r *http.Request) {
	q := strings.TrimSpace(r.URL.Query().Get("q"))
	chatJID := strings.TrimSpace(r.URL.Query().Get("chatJid"))
	if q == "" {
		_ = json.NewEncoder(w).Encode([]MsgRow{})
		return
	}
	like := "%" + q + "%"
	var rows *sql.Rows
	var err error
	if chatJID != "" {
		rows, err = e.db.Query(`
			SELECT `+msgSelectCols+`
			FROM messages
			WHERE chat_jid = ? AND (text LIKE ? OR sender_name LIKE ?)
			ORDER BY timestamp DESC
			LIMIT 120
		`, chatJID, like, like)
	} else {
		rows, err = e.db.Query(`
			SELECT `+msgSelectCols+`
			FROM messages
			WHERE text LIKE ? OR sender_name LIKE ? OR chat_name LIKE ?
			ORDER BY timestamp DESC
			LIMIT 120
		`, like, like, like)
	}
	if err != nil {
		http.Error(w, err.Error(), http.StatusInternalServerError)
		return
	}
	defer rows.Close()
	_ = json.NewEncoder(w).Encode(scanMsgRows(rows))
}

func (e *Engine) handleClear(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
		return
	}
	_, _ = e.db.Exec(`DELETE FROM messages`)
	_, _ = e.db.Exec(`DELETE FROM statuses`)
	_, _ = e.db.Exec(`DELETE FROM chat_read_state`)
	_, _ = e.db.Exec(`DELETE FROM saved_chats`)
	_, _ = e.db.Exec(`DELETE FROM message_reactions`)
	if entries, err := os.ReadDir(e.statusDir); err == nil {
		for _, ent := range entries {
			_ = os.Remove(filepath.Join(e.statusDir, ent.Name()))
		}
	}
	if entries, err := os.ReadDir(e.mediaDir); err == nil {
		for _, ent := range entries {
			_ = os.Remove(filepath.Join(e.mediaDir, ent.Name()))
		}
	}
	if entries, err := os.ReadDir(e.rvoVaultDir); err == nil {
		for _, ent := range entries {
			_ = os.Remove(filepath.Join(e.rvoVaultDir, ent.Name()))
		}
	}
	if entries, err := os.ReadDir(e.avatarDir); err == nil {
		for _, ent := range entries {
			_ = os.Remove(filepath.Join(e.avatarDir, ent.Name()))
		}
	}
	e.notifyUpdate()
	_ = json.NewEncoder(w).Encode(map[string]bool{"ok": true})
}

func (e *Engine) handleClearChat(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
		return
	}
	var body struct {
		ChatJID string `json:"chatJid"`
	}
	if err := json.NewDecoder(r.Body).Decode(&body); err != nil || strings.TrimSpace(body.ChatJID) == "" {
		http.Error(w, "invalid payload", http.StatusBadRequest)
		return
	}
	chatJID := strings.TrimSpace(body.ChatJID)
	if rows, err := e.db.Query(`SELECT media_path FROM messages WHERE chat_jid = ? AND media_path != '' AND is_view_once = 0`, chatJID); err == nil {
		for rows.Next() {
			var mp string
			if rows.Scan(&mp) == nil && mp != "" {
				_ = os.Remove(mp)
			}
		}
		rows.Close()
	}
	_, _ = e.db.Exec(`DELETE FROM message_reactions WHERE message_id IN (SELECT id FROM messages WHERE chat_jid = ?)`, chatJID)
	_, _ = e.db.Exec(`DELETE FROM messages WHERE chat_jid = ?`, chatJID)
	_, _ = e.db.Exec(`PRAGMA wal_checkpoint(TRUNCATE)`)
	e.notifyUpdate()
	_ = json.NewEncoder(w).Encode(map[string]bool{"ok": true})
}

func (e *Engine) handleSend(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
		return
	}
	var body struct {
		ChatJID         string `json:"chatJid"`
		Text            string `json:"text"`
		QuotedID        string `json:"quotedId"`
		QuotedSender    string `json:"quotedSender"`
		QuotedSenderJID string `json:"quotedSenderJid"`
		QuotedText      string `json:"quotedText"`
	}
	if err := json.NewDecoder(r.Body).Decode(&body); err != nil {
		w.WriteHeader(http.StatusBadRequest)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "invalid json"})
		return
	}
	msgText := strings.TrimSpace(body.Text)
	if body.ChatJID == "" || msgText == "" {
		w.WriteHeader(http.StatusBadRequest)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "chatJid dan text wajib diisi"})
		return
	}

	e.mu.RLock()
	cli := e.client
	e.mu.RUnlock()
	if cli == nil || cli.Store == nil || cli.Store.ID == nil {
		w.WriteHeader(http.StatusServiceUnavailable)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "WhatsApp belum terhubung"})
		return
	}
	if !cli.IsConnected() {
		e.triggerReconnect(false)
		for i := 0; i < 10 && !cli.IsConnected(); i++ {
			time.Sleep(200 * time.Millisecond)
		}
	}
	if !cli.IsLoggedIn() {
		w.WriteHeader(http.StatusServiceUnavailable)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "Koneksi WhatsApp sedang menyambung ulang, coba sebentar lagi"})
		return
	}

	targetJID, err := types.ParseJID(body.ChatJID)
	if err != nil {
		w.WriteHeader(http.StatusBadRequest)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "JID tidak valid"})
		return
	}

	ctx, cancel := context.WithTimeout(context.Background(), 25*time.Second)
	defer cancel()
	quotedID := strings.TrimSpace(body.QuotedID)
	quotedSender := strings.TrimSpace(body.QuotedSender)
	quotedText := strings.TrimSpace(body.QuotedText)
	var waMsg *waE2E.Message
	if quotedID != "" {
		participant := strings.TrimSpace(body.QuotedSenderJID)
		if participant == "" || participant == "me" {
			if cli.Store != nil && cli.Store.ID != nil {
				participant = cli.Store.ID.ToNonAD().String()
			}
		}
		qPreview := quotedText
		if qPreview == "" {
			qPreview = "Pesan"
		}
		ci := &waE2E.ContextInfo{
			StanzaID:      &quotedID,
			QuotedMessage: &waE2E.Message{Conversation: &qPreview},
		}
		if participant != "" {
			ci.Participant = &participant
		}
		waMsg = &waE2E.Message{
			ExtendedTextMessage: &waE2E.ExtendedTextMessage{
				Text:        &msgText,
				ContextInfo: ci,
			},
		}
	} else {
		waMsg = &waE2E.Message{
			Conversation: &msgText,
		}
	}
	resp, err := cli.SendMessage(ctx, targetJID, waMsg)
	if err != nil {
		w.WriteHeader(http.StatusInternalServerError)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "Gagal mengirim pesan: " + err.Error()})
		return
	}

	nowMs := resp.Timestamp.UnixMilli()
	if nowMs == 0 {
		nowMs = time.Now().UnixMilli()
	}
	selfJID := ""
	if cli.Store != nil && cli.Store.ID != nil {
		selfJID = cli.Store.ID.ToNonAD().String()
	}
	nonAD := targetJID.ToNonAD()
	chatName := ""
	_ = e.db.QueryRow(`
		SELECT chat_name FROM messages
		WHERE chat_jid = ? AND chat_name != '' AND chat_name NOT LIKE '+%' AND chat_name NOT LIKE '%@%'
		ORDER BY timestamp DESC LIMIT 1
	`, nonAD.String()).Scan(&chatName)
	if strings.TrimSpace(chatName) == "" {
		chatName = e.resolveChatName(nonAD, nonAD, "", true)
	}
	_, _ = e.db.Exec(`
		INSERT OR IGNORE INTO messages
		(id, chat_jid, chat_name, sender_jid, sender_name, is_from_me, text, media_type, mime_type, media_path, is_view_once, is_deleted, deleted_at, timestamp, quoted_id, quoted_sender, quoted_text)
		VALUES (?, ?, ?, ?, 'Saya', 1, ?, '', '', '', 0, 0, 0, ?, ?, ?, ?)
	`, resp.ID, nonAD.String(), chatName, selfJID, msgText, nowMs, quotedID, quotedSender, quotedText)
	e.notifyUpdate()

	_ = json.NewEncoder(w).Encode(map[string]any{"ok": true, "id": resp.ID})
}


func (e *Engine) avatarFilePath(chatJID string) string {
	sum := sha1.Sum([]byte(chatJID))
	return filepath.Join(e.avatarDir, hex.EncodeToString(sum[:])+"_hd.jpg")
}

func (e *Engine) ensureGroupNameAsync(chatJID string) {
	if !strings.HasSuffix(chatJID, "@g.us") {
		return
	}
	e.mu.RLock()
	cli := e.client
	e.mu.RUnlock()
	if cli == nil || !cli.IsLoggedIn() {
		return
	}
	e.avatarMu.Lock()
	if e.groupNameChecked == nil {
		e.groupNameChecked = make(map[string]time.Time)
	}
	if last, ok := e.groupNameChecked[chatJID]; ok && time.Since(last) < 60*time.Second {
		e.avatarMu.Unlock()
		return
	}
	e.groupNameChecked[chatJID] = time.Now()
	e.avatarMu.Unlock()

	jid, err := types.ParseJID(chatJID)
	if err != nil {
		return
	}
	ctx, cancel := context.WithTimeout(context.Background(), 6*time.Second)
	defer cancel()
	gi, err := cli.GetGroupInfo(ctx, jid)
	if err != nil || gi == nil {
		return
	}
	name := strings.TrimSpace(gi.Name)
	if name == "" {
		return
	}
	e.groupNameCache.Store(chatJID, name)
	_, _ = e.db.Exec(`UPDATE messages SET chat_name = ? WHERE chat_jid = ? AND (chat_name = '' OR chat_name LIKE 'Grup %' OR chat_name LIKE '%@%')`, name, chatJID)
	_, _ = e.db.Exec(`UPDATE saved_chats SET chat_name = ? WHERE chat_jid = ? AND (chat_name = '' OR chat_name LIKE 'Grup %' OR chat_name LIKE '%@%')`, name, chatJID)
	e.notifyUpdate()
}

func (e *Engine) ensureAvatarAsync(chatJID string) {
	if chatJID == "" {
		return
	}
	e.avatarMu.Lock()
	if last, ok := e.avatarChecked[chatJID]; ok && time.Since(last) < 6*time.Hour {
		e.avatarMu.Unlock()
		return
	}
	e.avatarChecked[chatJID] = time.Now()
	e.avatarMu.Unlock()

	e.mu.RLock()
	cli := e.client
	e.mu.RUnlock()
	if cli == nil || !cli.IsLoggedIn() {
		return
	}
	jid, err := types.ParseJID(chatJID)
	if err != nil {
		return
	}

	ctx, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	info, err := cli.GetProfilePictureInfo(ctx, jid, &whatsmeow.GetProfilePictureParams{Preview: false})
	if err != nil || info == nil || info.URL == "" {
		return
	}

	req, err := http.NewRequestWithContext(ctx, http.MethodGet, info.URL, nil)
	if err != nil {
		return
	}
	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		return
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		return
	}
	data, err := io.ReadAll(io.LimitReader(resp.Body, 2*1024*1024))
	if err != nil || len(data) < 100 {
		return
	}
	dest := e.avatarFilePath(chatJID)
	_ = os.WriteFile(dest, data, 0o600)
}


var safeSendFileRe = regexp.MustCompile(`[^a-zA-Z0-9._-]+`)

func (e *Engine) resolveTwinJID(cli *whatsmeow.Client, jid types.JID) string {
	if cli == nil || cli.Store == nil || cli.Store.LIDs == nil {
		return ""
	}
	ctx, cancel := context.WithTimeout(context.Background(), 2*time.Second)
	defer cancel()
	if jid.Server == types.HiddenUserServer {
		if pn, err := cli.Store.LIDs.GetPNForLID(ctx, jid); err == nil && !pn.IsEmpty() {
			return pn.ToNonAD().String()
		}
	} else if jid.Server == types.DefaultUserServer {
		if lid, err := cli.Store.LIDs.GetLIDForPN(ctx, jid); err == nil && !lid.IsEmpty() {
			return lid.ToNonAD().String()
		}
	}
	return ""
}

func (e *Engine) subscribePresenceAsync(chatJID string) {
	if chatJID == "" || strings.HasSuffix(chatJID, "@g.us") || strings.HasSuffix(chatJID, "@broadcast") {
		return
	}
	e.presenceMu.Lock()
	if last, ok := e.presenceSubscribed[chatJID]; ok && time.Since(last) < 2*time.Minute {
		e.presenceMu.Unlock()
		return
	}
	e.presenceSubscribed[chatJID] = time.Now()
	e.presenceMu.Unlock()

	e.mu.RLock()
	cli := e.client
	e.mu.RUnlock()
	if cli == nil || !cli.IsLoggedIn() || !cli.IsConnected() {
		return
	}
	jid, err := types.ParseJID(chatJID)
	if err != nil {
		return
	}
	ctx, cancel := context.WithTimeout(context.Background(), 8*time.Second)
	defer cancel()
	_ = cli.SubscribePresence(ctx, jid.ToNonAD())
	if twinStr := e.resolveTwinJID(cli, jid.ToNonAD()); twinStr != "" {
		if twinJID, err := types.ParseJID(twinStr); err == nil {
			_ = cli.SubscribePresence(ctx, twinJID.ToNonAD())
		}
	}
}

func (e *Engine) clearTyping(chatJID string) {
	e.mu.RLock()
	cli := e.client
	e.mu.RUnlock()
	twin := ""
	if jid, err := types.ParseJID(chatJID); err == nil {
		twin = e.resolveTwinJID(cli, jid.ToNonAD())
	}
	e.typingMu.Lock()
	delete(e.typingMap, chatJID)
	if twin != "" {
		delete(e.typingMap, twin)
	}
	e.typingMu.Unlock()
}

func (e *Engine) handleChatPresence(evt *events.ChatPresence) {
	if evt == nil || evt.IsFromMe {
		return
	}
	chatNonAD := evt.Chat.ToNonAD()
	chatJID := chatNonAD.String()
	if evt.State == types.ChatPresencePaused {
		e.clearTyping(chatJID)
		return
	}
	if evt.State != types.ChatPresenceComposing {
		return
	}

	senderJID := evt.Sender.ToNonAD()
	senderName := ""
	e.mu.RLock()
	cli := e.client
	e.mu.RUnlock()
	if cli != nil && cli.Store != nil && cli.Store.Contacts != nil {
		if contact, err := cli.Store.Contacts.GetContact(context.Background(), senderJID); err == nil {
			if strings.TrimSpace(contact.FullName) != "" {
				senderName = strings.TrimSpace(contact.FullName)
			} else if strings.TrimSpace(contact.FirstName) != "" {
				senderName = strings.TrimSpace(contact.FirstName)
			} else if strings.TrimSpace(contact.PushName) != "" {
				senderName = strings.TrimSpace(contact.PushName)
			}
		}
	}
	if senderName == "" {
		senderName = "+" + senderJID.User
	}

	media := "text"
	if evt.Media == types.ChatPresenceMediaAudio {
		media = "audio"
	}

	nowMs := time.Now().UnixMilli()
	twin := e.resolveTwinJID(cli, chatNonAD)
	e.typingMu.Lock()
	e.typingMap[chatJID] = TypingInfo{
		ChatJID:    chatJID,
		SenderJID:  senderJID.String(),
		SenderName: senderName,
		Media:      media,
		UpdatedAt:  nowMs,
	}
	if twin != "" && twin != chatJID {
		e.typingMap[twin] = TypingInfo{
			ChatJID:    twin,
			SenderJID:  senderJID.String(),
			SenderName: senderName,
			Media:      media,
			UpdatedAt:  nowMs,
		}
	}
	e.typingMu.Unlock()
}

func (e *Engine) handleSendMedia(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		w.WriteHeader(http.StatusMethodNotAllowed)
		return
	}
	if err := r.ParseMultipartForm(64 << 20); err != nil {
		w.WriteHeader(http.StatusBadRequest)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "Gagal membaca file lampiran"})
		return
	}
	chatJIDStr := strings.TrimSpace(r.FormValue("chatJid"))
	mediaType := strings.TrimSpace(r.FormValue("mediaType"))
	caption := strings.TrimSpace(r.FormValue("caption"))
	fileName := strings.TrimSpace(r.FormValue("fileName"))
	mimeType := strings.TrimSpace(r.FormValue("mimeType"))

	file, header, err := r.FormFile("file")
	if err != nil {
		w.WriteHeader(http.StatusBadRequest)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "File tidak ditemukan"})
		return
	}
	defer file.Close()
	if fileName == "" && header != nil {
		fileName = header.Filename
	}

	data, err := io.ReadAll(io.LimitReader(file, 64<<20))
	if err != nil || len(data) == 0 {
		w.WriteHeader(http.StatusBadRequest)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "File kosong atau gagal dibaca"})
		return
	}

	e.mu.RLock()
	cli := e.client
	e.mu.RUnlock()
	if cli == nil || !cli.IsLoggedIn() || !cli.IsConnected() {
		w.WriteHeader(http.StatusConflict)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "WhatsApp belum terhubung"})
		return
	}

	targetJID, err := types.ParseJID(chatJIDStr)
	if err != nil {
		w.WriteHeader(http.StatusBadRequest)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "JID tidak valid"})
		return
	}

	if mimeType == "" {
		mimeType = http.DetectContentType(data)
	}
	if mediaType == "" {
		switch {
		case strings.HasPrefix(mimeType, "image/"):
			mediaType = "image"
		case strings.HasPrefix(mimeType, "video/"):
			mediaType = "video"
		default:
			mediaType = "document"
		}
	}

	var uploadType whatsmeow.MediaType
	switch mediaType {
	case "image":
		uploadType = whatsmeow.MediaImage
	case "video":
		uploadType = whatsmeow.MediaVideo
	default:
		mediaType = "document"
		uploadType = whatsmeow.MediaDocument
	}

	ctx, cancel := context.WithTimeout(context.Background(), 90*time.Second)
	defer cancel()

	uploaded, err := cli.Upload(ctx, data, uploadType)
	if err != nil {
		w.WriteHeader(http.StatusInternalServerError)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "Gagal upload media: " + err.Error()})
		return
	}

	urlStr := uploaded.URL
	directPath := uploaded.DirectPath
	fileLen := uploaded.FileLength
	var waMsg *waE2E.Message

	switch mediaType {
	case "image":
		if mimeType == "" || mimeType == "application/octet-stream" {
			mimeType = "image/jpeg"
		}
		m := &waE2E.ImageMessage{
			URL:           &urlStr,
			DirectPath:    &directPath,
			MediaKey:      uploaded.MediaKey,
			Mimetype:      &mimeType,
			FileEncSHA256: uploaded.FileEncSHA256,
			FileSHA256:    uploaded.FileSHA256,
			FileLength:    &fileLen,
		}
		if caption != "" {
			m.Caption = &caption
		}
		waMsg = &waE2E.Message{ImageMessage: m}
	case "video":
		if mimeType == "" || mimeType == "application/octet-stream" {
			mimeType = "video/mp4"
		}
		m := &waE2E.VideoMessage{
			URL:           &urlStr,
			DirectPath:    &directPath,
			MediaKey:      uploaded.MediaKey,
			Mimetype:      &mimeType,
			FileEncSHA256: uploaded.FileEncSHA256,
			FileSHA256:    uploaded.FileSHA256,
			FileLength:    &fileLen,
		}
		if caption != "" {
			m.Caption = &caption
		}
		waMsg = &waE2E.Message{VideoMessage: m}
	default:
		if fileName == "" {
			fileName = "document"
		}
		m := &waE2E.DocumentMessage{
			URL:           &urlStr,
			DirectPath:    &directPath,
			MediaKey:      uploaded.MediaKey,
			Mimetype:      &mimeType,
			Title:         &fileName,
			FileName:      &fileName,
			FileEncSHA256: uploaded.FileEncSHA256,
			FileSHA256:    uploaded.FileSHA256,
			FileLength:    &fileLen,
		}
		if caption != "" {
			m.Caption = &caption
		}
		waMsg = &waE2E.Message{DocumentMessage: m}
	}

	resp, err := cli.SendMessage(ctx, targetJID, waMsg)
	if err != nil {
		w.WriteHeader(http.StatusInternalServerError)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "Gagal mengirim media: " + err.Error()})
		return
	}

	ext := filepath.Ext(fileName)
	if ext == "" {
		if exts, _ := mime.ExtensionsByType(mimeType); len(exts) > 0 {
			ext = exts[0]
		}
	}
	if ext == "" {
		switch mediaType {
		case "image":
			ext = ".jpg"
		case "video":
			ext = ".mp4"
		default:
			ext = ".bin"
		}
	}
	safeID := safeSendFileRe.ReplaceAllString(resp.ID, "_")
	localPath := filepath.Join(e.mediaDir, safeID+ext)
	_ = os.WriteFile(localPath, data, 0o600)

	nowMs := resp.Timestamp.UnixMilli()
	if nowMs == 0 {
		nowMs = time.Now().UnixMilli()
	}
	selfJID := ""
	if cli.Store != nil && cli.Store.ID != nil {
		selfJID = cli.Store.ID.ToNonAD().String()
	}
	nonAD := targetJID.ToNonAD()
	chatName := ""
	_ = e.db.QueryRow(`
		SELECT chat_name FROM messages
		WHERE chat_jid = ? AND chat_name != '' AND chat_name NOT LIKE '+%' AND chat_name NOT LIKE '%@%'
		ORDER BY timestamp DESC LIMIT 1
	`, nonAD.String()).Scan(&chatName)
	if strings.TrimSpace(chatName) == "" {
		chatName = e.resolveChatName(nonAD, nonAD, "", true)
	}
	displayText := caption
	if displayText == "" && mediaType == "document" && fileName != "" {
		displayText = fileName
	}
	_, _ = e.db.Exec(`
		INSERT OR IGNORE INTO messages
		(id, chat_jid, chat_name, sender_jid, sender_name, is_from_me, text, media_type, mime_type, media_path, is_view_once, is_deleted, deleted_at, timestamp)
		VALUES (?, ?, ?, ?, 'Saya', 1, ?, ?, ?, ?, 0, 0, 0, ?)
	`, resp.ID, nonAD.String(), chatName, selfJID, displayText, mediaType, mimeType, localPath, nowMs)

	_ = json.NewEncoder(w).Encode(map[string]any{"ok": true, "id": resp.ID})
}

func (e *Engine) handleTyping(w http.ResponseWriter, r *http.Request) {
	now := time.Now().UnixMilli()
	const maxAgeMs = 14000
	out := make([]TypingInfo, 0)

	e.typingMu.Lock()
	for k, v := range e.typingMap {
		if now-v.UpdatedAt > maxAgeMs {
			delete(e.typingMap, k)
			continue
		}
		out = append(out, v)
	}
	e.typingMu.Unlock()

	_ = json.NewEncoder(w).Encode(out)
}


func (e *Engine) handleIncomingStatus(evt *events.Message) {
	if evt == nil || evt.Message == nil {
		return
	}
	info := evt.Info
	rawMsg, _ := unwrapMessage(evt.Message)
	if rawMsg == nil && evt.RawMessage != nil {
		rawMsg, _ = unwrapMessage(evt.RawMessage)
	}
	if rawMsg == nil {
		return
	}

	if pm := rawMsg.GetProtocolMessage(); pm != nil {
		if pm.GetType() == waE2E.ProtocolMessage_REVOKE && pm.GetKey() != nil {
			targetID := pm.GetKey().GetID()
			if targetID != "" {
				_, _ = e.db.Exec(`UPDATE statuses SET is_deleted = 1 WHERE id = ?`, targetID)
				e.notifyUpdate()
			}
		}
		return
	}

	var text, mediaType, mimeType string
	var thumbBytes []byte
	var downloadable whatsmeow.DownloadableMessage

	switch {
	case rawMsg.GetImageMessage() != nil:
		img := rawMsg.GetImageMessage()
		text = img.GetCaption()
		mediaType = "image"
		mimeType = img.GetMimetype()
		thumbBytes = img.GetJPEGThumbnail()
		downloadable = img
	case rawMsg.GetVideoMessage() != nil:
		vid := rawMsg.GetVideoMessage()
		text = vid.GetCaption()
		mediaType = "video"
		mimeType = vid.GetMimetype()
		thumbBytes = vid.GetJPEGThumbnail()
		downloadable = vid
	case rawMsg.GetPtvMessage() != nil:
		ptv := rawMsg.GetPtvMessage()
		text = ptv.GetCaption()
		mediaType = "video"
		mimeType = ptv.GetMimetype()
		thumbBytes = ptv.GetJPEGThumbnail()
		downloadable = ptv
	case rawMsg.GetAudioMessage() != nil:
		aud := rawMsg.GetAudioMessage()
		mediaType = "audio"
		mimeType = aud.GetMimetype()
		downloadable = aud
	case rawMsg.GetExtendedTextMessage() != nil:
		text = rawMsg.GetExtendedTextMessage().GetText()
		mediaType = "text"
	case rawMsg.GetConversation() != "":
		text = rawMsg.GetConversation()
		mediaType = "text"
	default:
		return
	}

	if text == "" && mediaType == "" {
		return
	}

	msgID := info.ID
	sender := info.Sender.ToNonAD()
	senderJID := sender.String()
	senderName := e.resolveChatName(sender, sender, info.PushName, info.IsFromMe)
	if info.IsFromMe {
		senderName = "Status Saya"
	}
	tsMs := info.Timestamp.UnixMilli()
	if tsMs == 0 {
		tsMs = time.Now().UnixMilli()
	}

	initialMediaPath := ""
	if len(thumbBytes) > 0 && e.statusDir != "" {
		safeID := safeMediaIDRe.ReplaceAllString(msgID, "_")
		thumbPath := filepath.Join(e.statusDir, safeID+"_thumb.jpg")
		if os.WriteFile(thumbPath, thumbBytes, 0o600) == nil {
			initialMediaPath = thumbPath
		}
	}

	_, _ = e.db.Exec(`
		INSERT OR IGNORE INTO statuses
		(id, sender_jid, sender_name, text, media_type, mime_type, media_path, is_deleted, timestamp)
		VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?)
	`, msgID, senderJID, senderName, text, mediaType, mimeType, initialMediaPath, tsMs)

	e.notifyUpdate()
	go e.ensureAvatarAsync(senderJID)

	if downloadable != nil {
		e.enqueueMediaDownload(msgID, mediaType, mimeType, false, true, downloadable)
	}
}

func (e *Engine) preDecryptStatusMedia(msgID, mediaType, mimeType string, dl whatsmeow.DownloadableMessage) {
	key := "status:" + msgID
	if _, loaded := e.inflightDownloads.LoadOrStore(key, struct{}{}); loaded {
		return
	}
	defer e.inflightDownloads.Delete(key)

	e.mu.RLock()
	cli := e.client
	e.mu.RUnlock()
	if cli == nil {
		return
	}

	const maxStatusBytes = 100 * 1024 * 1024
	dlTimeout := 25 * time.Second
	if mediaType == "video" {
		dlTimeout = 35 * time.Second
	}
	var data []byte
	var err error
	backoffs := []time.Duration{0, 1000 * time.Millisecond}
	for _, wait := range backoffs {
		if wait > 0 {
			time.Sleep(wait)
		}
		ctx, cancel := context.WithTimeout(context.Background(), dlTimeout)
		data, err = cli.Download(ctx, dl)
		cancel()
		if err == nil && len(data) > 0 {
			break
		}
	}
	if err != nil || len(data) == 0 {
		e.rememberFailedMediaJob(mediaDownloadJob{
			msgID: msgID, mediaType: mediaType, mimeType: mimeType,
			isViewOnce: false, isStatus: true, dl: dl,
		})
		return
	}
	if len(data) > maxStatusBytes {
		return
	}

	ext := guessExt(mediaType, mimeType)
	safeID := safeMediaIDRe.ReplaceAllString(msgID, "_")
	outPath := filepath.Join(e.statusDir, safeID+ext)
	if err := os.WriteFile(outPath, data, 0o600); err != nil {
		return
	}
	_, _ = e.db.Exec(`UPDATE statuses SET media_path = ? WHERE id = ? AND (media_path = '' OR media_path IS NULL OR media_path LIKE '%_thumb.jpg')`, outPath, msgID)
	thumbPath := filepath.Join(e.statusDir, safeID+"_thumb.jpg")
	if thumbPath != outPath {
		_ = os.Remove(thumbPath)
	}
	e.notifyUpdate()
}

func (e *Engine) handleStatuses(w http.ResponseWriter, r *http.Request) {
	cutoff := time.Now().Add(-48 * time.Hour).UnixMilli()
	rows, err := e.db.Query(`
		SELECT id, sender_jid, sender_name, text, media_type, mime_type, media_path, is_deleted, timestamp
		FROM statuses
		WHERE timestamp >= ?
		ORDER BY timestamp DESC
		LIMIT 150
	`, cutoff)
	if err != nil {
		http.Error(w, err.Error(), http.StatusInternalServerError)
		return
	}
	defer rows.Close()

	out := make([]StatusRow, 0)
	for rows.Next() {
		var s StatusRow
		var isDel int
		if err := rows.Scan(&s.ID, &s.SenderJID, &s.SenderName, &s.Text, &s.MediaType, &s.MimeType, &s.MediaPath, &isDel, &s.Timestamp); err == nil {
			if (s.MediaType == "image" || s.MediaType == "video") {
				if s.MediaPath == "" {
					continue
				}
				if fi, err := os.Stat(s.MediaPath); err != nil || fi.Size() == 0 {
					continue
				}
			}
			s.IsDeleted = isDel == 1
			av := e.avatarFilePath(s.SenderJID)
			if fi, err := os.Stat(av); err == nil && fi.Size() > 100 {
				s.AvatarPath = av
			} else {
				go e.ensureAvatarAsync(s.SenderJID)
			}
			out = append(out, s)
		}
	}
	_ = json.NewEncoder(w).Encode(out)
}
func (e *Engine) setStatusProgress(stage string, percent int) {
	e.statusProgMu.Lock()
	e.statusStage = stage
	e.statusPercent = percent
	e.statusProgMu.Unlock()
}

func (e *Engine) handlePostStatusProgress(w http.ResponseWriter, r *http.Request) {
	e.statusProgMu.RLock()
	stage := e.statusStage
	percent := e.statusPercent
	e.statusProgMu.RUnlock()
	_ = json.NewEncoder(w).Encode(map[string]any{
		"stage":   stage,
		"percent": percent,
	})
}

func formatStatusPrivacyLabel(sp types.StatusPrivacy) string {
	switch sp.Type {
	case types.StatusPrivacyTypeWhitelist:
		return fmt.Sprintf("Hanya %d kontak", len(sp.List))
	case types.StatusPrivacyTypeBlacklist:
		return fmt.Sprintf("Kontak kecuali %d orang", len(sp.List))
	case types.StatusPrivacyTypeContacts:
		return "Semua kontak"
	default:
		return string(sp.Type)
	}
}

func (e *Engine) handleStatusPrivacy(w http.ResponseWriter, r *http.Request) {
	e.mu.RLock()
	cli := e.client
	e.mu.RUnlock()
	if cli == nil || !cli.IsLoggedIn() || !cli.IsConnected() {
		_ = json.NewEncoder(w).Encode(map[string]any{
			"ok":    false,
			"type":  "",
			"count": 0,
			"label": "WhatsApp belum terhubung",
			"error": "WhatsApp belum terhubung",
		})
		return
	}
	ctx, cancel := context.WithTimeout(r.Context(), 8*time.Second)
	defer cancel()
	sp, err := cli.GetStatusPrivacy(ctx)
	if err != nil || len(sp) == 0 {
		errMsg := "Privasi Status belum terbaca dari server"
		if err != nil {
			errMsg = err.Error()
		}
		_ = json.NewEncoder(w).Encode(map[string]any{
			"ok":    false,
			"type":  "",
			"count": 0,
			"label": "Gagal membaca privasi WA",
			"error": errMsg,
		})
		return
	}
	active := sp[0]
	_ = json.NewEncoder(w).Encode(map[string]any{
		"ok":    true,
		"type":  string(active.Type),
		"count": len(active.List),
		"label": formatStatusPrivacyLabel(active),
		"error": "",
	})
}

func (e *Engine) handlePostStatus(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		w.WriteHeader(http.StatusMethodNotAllowed)
		return
	}
	e.setStatusProgress("Menyiapkan media HD...", 22)
	defer e.setStatusProgress("", 0)
	// Keep small memory threshold (4 MB) so large HD videos spill to temp file and are guaranteed wiped on return
	if err := r.ParseMultipartForm(4 << 20); err != nil {
		w.WriteHeader(http.StatusBadRequest)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "Gagal membaca file status HD"})
		return
	}
	defer func() {
		if r.MultipartForm != nil {
			_ = r.MultipartForm.RemoveAll()
		}
	}()

	mediaType := strings.TrimSpace(r.FormValue("mediaType"))
	caption := strings.TrimSpace(r.FormValue("caption"))
	mimeType := strings.TrimSpace(r.FormValue("mimeType"))
	widthVal, _ := strconv.ParseUint(strings.TrimSpace(r.FormValue("width")), 10, 32)
	heightVal, _ := strconv.ParseUint(strings.TrimSpace(r.FormValue("height")), 10, 32)
	secondsVal, _ := strconv.ParseUint(strings.TrimSpace(r.FormValue("seconds")), 10, 32)
	expectedSizeVal, _ := strconv.ParseInt(strings.TrimSpace(r.FormValue("expectedSize")), 10, 64)

	file, _, err := r.FormFile("file")
	if err != nil {
		w.WriteHeader(http.StatusBadRequest)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "File media tidak ditemukan"})
		return
	}
	defer file.Close()

	// Cap at 64 MB (+1 byte sentinel to detect overflow cleanly)
	const maxStatusBytes = 64 << 20
	data, err := io.ReadAll(io.LimitReader(file, maxStatusBytes+1))
	if err != nil || len(data) == 0 {
		w.WriteHeader(http.StatusBadRequest)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "File kosong atau gagal dibaca"})
		return
	}
	if len(data) > maxStatusBytes {
		w.WriteHeader(http.StatusRequestEntityTooLarge)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "Ukuran file maksimal 64 MB"})
		return
	}
	if expectedSizeVal > 0 && int64(len(data)) != expectedSizeVal {
		w.WriteHeader(http.StatusBadRequest)
		_ = json.NewEncoder(w).Encode(map[string]string{
			"error": fmt.Sprintf("File media terpotong saat dikirim ke engine (%d/%d byte). Posting dibatalkan agar video tidak rusak.", len(data), expectedSizeVal),
		})
		return
	}

	var thumbBytes []byte
	if tf, _, terr := r.FormFile("thumb"); terr == nil {
		thumbBytes, _ = io.ReadAll(io.LimitReader(tf, 512<<10))
		_ = tf.Close()
	}

	e.mu.RLock()
	cli := e.client
	e.mu.RUnlock()
	if cli == nil || !cli.IsLoggedIn() || !cli.IsConnected() {
		w.WriteHeader(http.StatusConflict)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "WhatsApp belum terhubung"})
		return
	}

	if mimeType == "" || mimeType == "application/octet-stream" {
		mimeType = http.DetectContentType(data)
	}
	if mediaType == "" {
		if strings.HasPrefix(mimeType, "video/") {
			mediaType = "video"
		} else {
			mediaType = "image"
		}
	}

	var uploadType whatsmeow.MediaType
	switch mediaType {
	case "video":
		uploadType = whatsmeow.MediaVideo
	case "image":
		uploadType = whatsmeow.MediaImage
	default:
		w.WriteHeader(http.StatusBadRequest)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "Status HD hanya mendukung foto atau video"})
		return
	}

	fastStartApplied := false
	if mediaType == "video" {
		e.setStatusProgress("Mengoptimalkan struktur video...", 25)
		if relocated, ok := relocateMP4Moov(data); ok {
			data = relocated
			fastStartApplied = true
		}
	}

	ctx, cancel := context.WithTimeout(r.Context(), 180*time.Second)
	defer cancel()

	// Switch to WEB session FIRST and wait for genuine *events.Connected so Upload,
	// GetStatusPrivacy, GetUserDevices, and SendMessage all execute on one clean WEB session.
	// Block reconnect watchdog & NetworkCallback for the entire upload + 18s post-send WEB hold.
	e.statusMu.Lock()
	defer e.statusMu.Unlock()
	e.statusActive.Store(true)
	defer e.statusActive.Store(false)

	gen := e.statusWebGen.Add(1)
	postedOK := false

	e.setStatusProgress("Menghubungkan jalur Status...", 28)
	e.connMu.Lock()
	waitConn := make(chan struct{})
	e.connCh = waitConn
	e.connMu.Unlock()

	setClientPlatform(false)
	cli.Disconnect()
	defer func() {
		if postedOK {
			// Keep WEB session locked for 18s so primary phone & recipients can complete Signal retry receipts
			e.statusBusyUntil.Store(time.Now().Add(18 * time.Second).Unix())
			go func(myGen int64) {
				time.Sleep(15 * time.Second)
				if e.statusWebGen.Load() != myGen {
					return
				}
				e.statusMu.Lock()
				defer e.statusMu.Unlock()
				if e.statusWebGen.Load() != myGen {
					return
				}
				setClientPlatform(true)
				cli.Disconnect()
				_ = cli.Connect()
				e.statusBusyUntil.Store(0)
			}(gen)
		} else {
			e.statusBusyUntil.Store(time.Now().Add(4 * time.Second).Unix())
			setClientPlatform(true)
			cli.Disconnect()
			go func() {
				_ = cli.Connect()
				e.statusBusyUntil.Store(0)
			}()
		}
	}()

	if cerr := cli.Connect(); cerr != nil {
		w.WriteHeader(http.StatusInternalServerError)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "Gagal beralih ke jalur Status: " + cerr.Error()})
		return
	}
	select {
	case <-waitConn:
	case <-ctx.Done():
		w.WriteHeader(http.StatusRequestTimeout)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "Unggahan dibatalkan"})
		return
	case <-time.After(14 * time.Second):
		if !cli.IsConnected() || !cli.IsLoggedIn() {
			w.WriteHeader(http.StatusGatewayTimeout)
			_ = json.NewEncoder(w).Encode(map[string]string{"error": "Timeout menghubungkan jalur Status"})
			return
		}
	}

	// Upload raw original bytes directly (E2EE, zero re-encoding / zero compression)
	// Retry once on transient HTTP/2 or socket close errors while staying strictly on WEB session.
	e.setStatusProgress("Mengunggah ke server WhatsApp...", 42)
	uploaded, err := cli.Upload(ctx, data, uploadType)
	if err != nil && ctx.Err() == nil {
		errLower := strings.ToLower(err.Error())
		if strings.Contains(errLower, "http2") || strings.Contains(errLower, "clientconn") || strings.Contains(errLower, "eof") || strings.Contains(errLower, "closed") || strings.Contains(errLower, "reset") {
			e.setStatusProgress("Mengulang unggahan media...", 48)
			if !cli.IsConnected() {
				setClientPlatform(false)
				_ = cli.Connect()
				time.Sleep(1200 * time.Millisecond)
			} else {
				time.Sleep(600 * time.Millisecond)
			}
			uploaded, err = cli.Upload(ctx, data, uploadType)
		}
	}
	if err != nil {
		w.WriteHeader(http.StatusInternalServerError)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "Gagal mengunggah status HD: " + err.Error()})
		return
	}

	if uploaded.FileLength > 0 && uploaded.FileLength != uint64(len(data)) {
		w.WriteHeader(http.StatusBadGateway)
		_ = json.NewEncoder(w).Encode(map[string]string{
			"error": fmt.Sprintf("Ukuran hasil unggahan tidak cocok (%d/%d byte). Posting dibatalkan agar video tidak rusak.", uploaded.FileLength, len(data)),
		})
		return
	}
	urlStr := uploaded.URL
	directPath := uploaded.DirectPath
	fileLen := uploaded.FileLength
	var waMsg *waE2E.Message

	switch mediaType {
	case "video":
		if mimeType == "" || mimeType == "application/octet-stream" {
			mimeType = "video/mp4"
		}
		m := &waE2E.VideoMessage{
			URL:              &urlStr,
			DirectPath:       &directPath,
			MediaKey:         uploaded.MediaKey,
			Mimetype:         &mimeType,
			FileEncSHA256:    uploaded.FileEncSHA256,
			FileSHA256:       uploaded.FileSHA256,
			FileLength:       &fileLen,
			StreamingSidecar: uploaded.StreamingSidecar,
		}
		if caption != "" {
			m.Caption = &caption
		}
		if len(thumbBytes) > 0 {
			m.JPEGThumbnail = thumbBytes
		}
		if widthVal > 0 {
			w32 := uint32(widthVal)
			m.Width = &w32
		}
		if heightVal > 0 {
			h32 := uint32(heightVal)
			m.Height = &h32
		}
		if secondsVal > 0 {
			s32 := uint32(secondsVal)
			m.Seconds = &s32
		}
		waMsg = &waE2E.Message{VideoMessage: m}
	default:
		if mimeType == "" || mimeType == "application/octet-stream" {
			mimeType = "image/jpeg"
		}
		m := &waE2E.ImageMessage{
			URL:           &urlStr,
			DirectPath:    &directPath,
			MediaKey:      uploaded.MediaKey,
			Mimetype:      &mimeType,
			FileEncSHA256: uploaded.FileEncSHA256,
			FileSHA256:    uploaded.FileSHA256,
			FileLength:    &fileLen,
		}
		if caption != "" {
			m.Caption = &caption
		}
		if len(thumbBytes) > 0 {
			m.JPEGThumbnail = thumbBytes
		}
		if widthVal > 0 {
			w32 := uint32(widthVal)
			m.Width = &w32
		}
		if heightVal > 0 {
			h32 := uint32(heightVal)
			m.Height = &h32
		}
		waMsg = &waE2E.Message{ImageMessage: m}
	}

	// Stamp MediaKeyTimestamp for full playback compatibility on recipient devices
	mediaTS := time.Now().Unix()
	if waMsg.VideoMessage != nil {
		waMsg.VideoMessage.MediaKeyTimestamp = &mediaTS
	} else if waMsg.ImageMessage != nil {
		waMsg.ImageMessage.MediaKeyTimestamp = &mediaTS
	}

	// Strict pre-send privacy verification: NEVER allow silent fallback to all contacts
	// if GetStatusPrivacy fails or returns empty.
	e.setStatusProgress("Memverifikasi privasi Status...", 76)
	sp, sperr := cli.GetStatusPrivacy(ctx)
	if sperr != nil || len(sp) == 0 {
		w.WriteHeader(http.StatusBadGateway)
		_ = json.NewEncoder(w).Encode(map[string]string{
			"error": "Gagal membaca privasi Status WhatsApp. Posting dibatalkan demi keamanan agar tidak terkirim ke semua kontak. Coba lagi sebentar.",
		})
		return
	}
	lidCnt, pnCnt := 0, 0
	for _, j := range sp[0].List {
		if j.Server == types.HiddenUserServer {
			lidCnt++
		} else if j.Server == types.DefaultUserServer {
			pnCnt++
		}
	}
	privTag := fmt.Sprintf("%s(l=%d,lid=%d,pn=%d)", sp[0].Type, len(sp[0].List), lidCnt, pnCnt)
	ownLID := cli.Store.LID.ToNonAD()
	lidFlag := "no"
	own0Flag := "no"
	devCount := 0
	if !ownLID.IsEmpty() {
		lidFlag = "yes"
		if devs, derr := cli.GetUserDevices(ctx, []types.JID{ownLID}); derr == nil {
			devCount = len(devs)
			for _, d := range devs {
				if d.Device == 0 {
					own0Flag = "yes"
				}
			}
		}
	} else if cli.Store.ID != nil {
		if devs, derr := cli.GetUserDevices(ctx, []types.JID{cli.Store.ID.ToNonAD()}); derr == nil {
			devCount = len(devs)
			for _, d := range devs {
				if d.Device == 0 {
					own0Flag = "yes"
				}
			}
		}
	}

	sendStart := time.Now()
	e.setStatusProgress("Memposting ke Status WhatsApp...", 82)
	resp, err := cli.SendMessage(ctx, types.StatusBroadcastJID, waMsg)
	if err != nil {
		w.WriteHeader(http.StatusInternalServerError)
		_ = json.NewEncoder(w).Encode(map[string]string{
			"error": fmt.Sprintf("Gagal memposting status HD: %v [priv=%s, lid=%s, own0=%s, sc=%d]", err, privTag, lidFlag, own0Flag, len(uploaded.StreamingSidecar)),
		})
		return
	}

	// Give whatsmeow 1.2s to log any immediate phash / encrypt / retry warnings
	e.setStatusProgress("Memverifikasi pengiriman...", 94)
	time.Sleep(1200 * time.Millisecond)
	warns := e.waLogger.recentSince(sendStart)
	diag := fmt.Sprintf("priv=%s sender=%s lid=%s ownDev=%d(own0=%s) sc=%d fs=%t", privTag, resp.Sender.Server, lidFlag, devCount, own0Flag, len(uploaded.StreamingSidecar), fastStartApplied)
	if len(warns) > 0 {
		limit := len(warns)
		if limit > 3 {
			limit = 3
		}
		diag += " | WARN: " + strings.Join(warns[:limit], " ; ")
	}

	postedOK = true
	e.setStatusProgress("Selesai!", 100)
	_ = json.NewEncoder(w).Encode(map[string]any{
		"ok":      true,
		"id":      resp.ID,
		"diag":    diag,
		"hasWarn": len(warns) > 0,
	})
}

func (e *Engine) handleRevokeStatus(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		w.WriteHeader(http.StatusMethodNotAllowed)
		return
	}
	var body struct {
		ID string `json:"id"`
	}
	if err := json.NewDecoder(io.LimitReader(r.Body, 8192)).Decode(&body); err != nil {
		w.WriteHeader(http.StatusBadRequest)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "Format permintaan tidak valid"})
		return
	}
	msgID := strings.TrimSpace(body.ID)
	if msgID == "" {
		w.WriteHeader(http.StatusBadRequest)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "ID status tidak boleh kosong"})
		return
	}

	e.mu.RLock()
	cli := e.client
	e.mu.RUnlock()
	if cli == nil || !cli.IsLoggedIn() || !cli.IsConnected() {
		w.WriteHeader(http.StatusConflict)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "WhatsApp belum terhubung"})
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 45*time.Second)
	defer cancel()

	e.statusMu.Lock()
	defer e.statusMu.Unlock()
	e.statusActive.Store(true)
	defer e.statusActive.Store(false)

	gen := e.statusWebGen.Add(1)
	revokedOK := false

	e.connMu.Lock()
	waitConn := make(chan struct{})
	e.connCh = waitConn
	e.connMu.Unlock()

	setClientPlatform(false)
	cli.Disconnect()
	defer func() {
		if revokedOK {
			e.statusBusyUntil.Store(time.Now().Add(8 * time.Second).Unix())
			go func(myGen int64) {
				time.Sleep(6 * time.Second)
				if e.statusWebGen.Load() != myGen {
					return
				}
				e.statusMu.Lock()
				defer e.statusMu.Unlock()
				if e.statusWebGen.Load() != myGen {
					return
				}
				setClientPlatform(true)
				cli.Disconnect()
				_ = cli.Connect()
				e.statusBusyUntil.Store(0)
			}(gen)
		} else {
			e.statusBusyUntil.Store(time.Now().Add(4 * time.Second).Unix())
			setClientPlatform(true)
			cli.Disconnect()
			go func() {
				_ = cli.Connect()
				e.statusBusyUntil.Store(0)
			}()
		}
	}()

	if cerr := cli.Connect(); cerr != nil {
		w.WriteHeader(http.StatusInternalServerError)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "Gagal beralih ke jalur Status: " + cerr.Error()})
		return
	}
	select {
	case <-waitConn:
	case <-ctx.Done():
		w.WriteHeader(http.StatusRequestTimeout)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "Penghapusan status dibatalkan"})
		return
	case <-time.After(14 * time.Second):
		if !cli.IsConnected() || !cli.IsLoggedIn() {
			w.WriteHeader(http.StatusGatewayTimeout)
			_ = json.NewEncoder(w).Encode(map[string]string{"error": "Timeout menghubungkan jalur Status"})
			return
		}
	}

	revokeMsg := cli.BuildRevoke(types.StatusBroadcastJID, types.EmptyJID, types.MessageID(msgID))
	if _, err := cli.SendMessage(ctx, types.StatusBroadcastJID, revokeMsg); err != nil {
		w.WriteHeader(http.StatusInternalServerError)
		_ = json.NewEncoder(w).Encode(map[string]string{"error": "Gagal menghapus status: " + err.Error()})
		return
	}

	revokedOK = true
	if e.db != nil {
		_, _ = e.db.Exec(`UPDATE statuses SET is_deleted = 1 WHERE id = ?`, msgID)
		e.notifyUpdate()
	}
	_ = json.NewEncoder(w).Encode(map[string]any{
		"ok": true,
		"id": msgID,
	})
}

func (e *Engine) notifyUpdate() {
	e.updateSeq.Add(1)
	e.updateMu.Lock()
	if e.updateCh != nil {
		close(e.updateCh)
		e.updateCh = make(chan struct{})
	}
	e.updateMu.Unlock()
}

func (e *Engine) handleWaitUpdate(w http.ResponseWriter, r *http.Request) {
	since, _ := strconv.ParseInt(strings.TrimSpace(r.URL.Query().Get("since")), 10, 64)
	cur := e.updateSeq.Load()
	if cur != since {
		_ = json.NewEncoder(w).Encode(map[string]int64{"seq": cur})
		return
	}

	e.updateMu.Lock()
	ch := e.updateCh
	e.updateMu.Unlock()

	// Re-check after grabbing channel to avoid missing a concurrent notify
	if cur = e.updateSeq.Load(); cur != since {
		_ = json.NewEncoder(w).Encode(map[string]int64{"seq": cur})
		return
	}

	select {
	case <-ch:
		_ = json.NewEncoder(w).Encode(map[string]int64{"seq": e.updateSeq.Load()})
	case <-time.After(25 * time.Second):
		_ = json.NewEncoder(w).Encode(map[string]int64{"seq": e.updateSeq.Load()})
	case <-r.Context().Done():
		return
	}
}


const (
	tempCacheMaxBytes = int64(1024 * 1024 * 1024) // 1 GB cap for temporary cache so media/docs have plenty of breathing room
	tempCacheMaxAge   = 14 * 24 * time.Hour       // 14 days max age for avatars & regular chat media
	statusMediaMaxAge = 48 * time.Hour           // 48 hours max age for contact statuses (matches /statuses window)
)

type tempCacheFile struct {
	path    string
	size    int64
	modTime time.Time
	maxAge  time.Duration
}

func (e *Engine) startTempCachePruner() {
	time.Sleep(5 * time.Second)
	e.pruneTempCache(tempCacheMaxBytes, tempCacheMaxAge, false)
	ticker := time.NewTicker(1 * time.Hour)
	defer ticker.Stop()
	for range ticker.C {
		e.pruneTempCache(tempCacheMaxBytes, tempCacheMaxAge, false)
	}
}

func (e *Engine) collectProtectedMediaPaths() map[string]struct{} {
	protected := make(map[string]struct{})
	if e.db == nil {
		return protected
	}
	if rows, err := e.db.Query(`SELECT media_path FROM messages WHERE (is_view_once = 1 OR is_deleted = 1) AND media_path != ''`); err == nil {
		for rows.Next() {
			var p string
			if err := rows.Scan(&p); err == nil && p != "" {
				protected[filepath.Clean(p)] = struct{}{}
			}
		}
		rows.Close()
	}
	if sRows, err := e.db.Query(`SELECT media_path FROM statuses WHERE is_deleted = 1 AND media_path != ''`); err == nil {
		for sRows.Next() {
			var p string
			if err := sRows.Scan(&p); err == nil && p != "" {
				protected[filepath.Clean(p)] = struct{}{}
			}
		}
		sRows.Close()
	}
	return protected
}

func (e *Engine) listTempCacheFiles() ([]tempCacheFile, int64) {
	protected := e.collectProtectedMediaPaths()
	var files []tempCacheFile
	var total int64

	scanDir := func(dir string, ageLimit time.Duration, checkProtected bool) {
		if dir == "" {
			return
		}
		entries, err := os.ReadDir(dir)
		if err != nil {
			return
		}
		for _, ent := range entries {
			if ent.IsDir() {
				continue
			}
			full := filepath.Clean(filepath.Join(dir, ent.Name()))
			if checkProtected {
				if _, keep := protected[full]; keep {
					continue
				}
			}
			info, err := ent.Info()
			if err != nil {
				continue
			}
			sz := info.Size()
			total += sz
			files = append(files, tempCacheFile{
				path:    full,
				size:    sz,
				modTime: info.ModTime(),
				maxAge:  ageLimit,
			})
		}
	}

	// Never scan rvoVaultDir — View-Once vault stays permanently protected
	scanDir(e.avatarDir, tempCacheMaxAge, false)
	scanDir(e.statusDir, statusMediaMaxAge, true)
	scanDir(e.mediaDir, tempCacheMaxAge, true)

	return files, total
}

func (e *Engine) pruneTempCache(maxBytes int64, maxAge time.Duration, forceAll bool) (int, int64) {
	files, _ := e.listTempCacheFiles()
	now := time.Now()
	deleted := 0
	var freed int64
	var remaining []tempCacheFile
	var remainingBytes int64

	for _, f := range files {
		ageCap := f.maxAge
		if maxAge > 0 && ageCap > maxAge {
			ageCap = maxAge
		}
		expired := forceAll || (ageCap > 0 && now.Sub(f.modTime) > ageCap)
		if expired {
			if err := os.Remove(f.path); err == nil {
				deleted++
				freed += f.size
				if e.db != nil && e.mediaDir != "" && strings.HasPrefix(f.path, filepath.Clean(e.mediaDir)) {
					_, _ = e.db.Exec(`UPDATE messages SET media_path = '' WHERE media_path = ? AND is_view_once = 0 AND is_deleted = 0`, f.path)
				} else if e.db != nil && e.statusDir != "" && strings.HasPrefix(f.path, filepath.Clean(e.statusDir)) {
					_, _ = e.db.Exec(`UPDATE statuses SET media_path = '' WHERE media_path = ? AND is_deleted = 0`, f.path)
				}
			}
		} else {
			remaining = append(remaining, f)
			remainingBytes += f.size
		}
	}

	if !forceAll && maxBytes > 0 && remainingBytes > maxBytes {
		// LRU eviction: oldest modified files removed first until within 80 MB cap
		sort.Slice(remaining, func(i, j int) bool {
			return remaining[i].modTime.Before(remaining[j].modTime)
		})
		for _, f := range remaining {
			if remainingBytes <= maxBytes {
				break
			}
			if err := os.Remove(f.path); err == nil {
				deleted++
				freed += f.size
				remainingBytes -= f.size
				if e.db != nil && e.mediaDir != "" && strings.HasPrefix(f.path, filepath.Clean(e.mediaDir)) {
					_, _ = e.db.Exec(`UPDATE messages SET media_path = '' WHERE media_path = ? AND is_view_once = 0 AND is_deleted = 0`, f.path)
				} else if e.db != nil && e.statusDir != "" && strings.HasPrefix(f.path, filepath.Clean(e.statusDir)) {
					_, _ = e.db.Exec(`UPDATE statuses SET media_path = '' WHERE media_path = ? AND is_deleted = 0`, f.path)
				}
			}
		}
	}

	return deleted, freed
}

func (e *Engine) handleTempCacheStats(w http.ResponseWriter, r *http.Request) {
	files, totalBytes := e.listTempCacheFiles()
	var vaultBytes int64
	if e.rvoVaultDir != "" {
		if entries, err := os.ReadDir(e.rvoVaultDir); err == nil {
			for _, ent := range entries {
				if info, err := ent.Info(); err == nil && !ent.IsDir() {
					vaultBytes += info.Size()
				}
			}
		}
	}
	w.Header().Set("Content-Type", "application/json")
	_ = json.NewEncoder(w).Encode(map[string]any{
		"ok":          true,
		"bytes":       totalBytes,
		"file_count":  len(files),
		"vault_bytes": vaultBytes,
		"max_bytes":   tempCacheMaxBytes,
		"max_days":    5,
	})
}

func (e *Engine) handleClearTempCache(w http.ResponseWriter, r *http.Request) {
	deleted, freed := e.pruneTempCache(0, 0, true)
	w.Header().Set("Content-Type", "application/json")
	_ = json.NewEncoder(w).Encode(map[string]any{
		"ok":            true,
		"deleted_count": deleted,
		"freed_bytes":   freed,
	})
}
