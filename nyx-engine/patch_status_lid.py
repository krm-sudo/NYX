#!/usr/bin/env python3
"""
Patches vendored go.mau.fi/whatsmeow to fix tulir/whatsmeow#1293:
routes status@broadcast via LID-only participants + ownLID + addressing_mode="lid"
and filters HostedServer/HostedLIDServer devices on BroadcastServer without touching getCachedGroupData.
"""
import sys
from pathlib import Path

wm = Path("vendor/go.mau.fi/whatsmeow")
broadcast_path = wm / "broadcast.go"
send_path = wm / "send.go"

# --- Patch broadcast.go ---
b_src = broadcast_path.read_text(encoding="utf-8")

old_get_parts = """\townID := cli.getOwnID().ToNonAD()
\tif ownID.IsEmpty() {
\t\treturn nil, ErrNotLoggedIn
\t}
\tselfIndex := -1
\tfor i, participant := range list {
\t\tif participant.User == ownID.User {
\t\t\tselfIndex = i
\t\t\tbreak
\t\t}
\t}
\tif selfIndex < 0 {
\t\tlist = append(list, ownID)
\t}
\treturn list, nil"""

new_get_parts = """\townLID := cli.getOwnLID().ToNonAD()
\townID := cli.getOwnID().ToNonAD()
\tif ownID.IsEmpty() {
\t\treturn nil, ErrNotLoggedIn
\t}
\tif jid == types.StatusBroadcastJID && !ownLID.IsEmpty() {
\t\tseen := make(map[types.JID]struct{}, len(list)+1)
\t\tnorm := make([]types.JID, 0, len(list)+1)
\t\tfor _, participant := range list {
\t\t\tp := participant.ToNonAD()
\t\t\tif p.Server == types.DefaultUserServer {
\t\t\t\tif lid, lerr := cli.Store.LIDs.GetLIDForPN(ctx, p); lerr == nil && !lid.IsEmpty() {
\t\t\t\t\tp = lid.ToNonAD()
\t\t\t\t} else {
\t\t\t\t\tcontinue
\t\t\t\t}
\t\t\t}
\t\t\tif p.Server != types.HiddenUserServer {
\t\t\t\tcontinue
\t\t\t}
\t\t\tif _, ok := seen[p]; !ok {
\t\t\t\tseen[p] = struct{}{}
\t\t\t\tnorm = append(norm, p)
\t\t\t}
\t\t}
\t\tif _, ok := seen[ownLID]; !ok {
\t\t\tnorm = append(norm, ownLID)
\t\t}
\t\treturn norm, nil
\t}
\tselfIndex := -1
\tfor i, participant := range list {
\t\tif participant.User == ownID.User {
\t\t\tselfIndex = i
\t\t\tbreak
\t\t}
\t}
\tif selfIndex < 0 {
\t\tlist = append(list, ownID)
\t}
\treturn list, nil"""

if old_get_parts in b_src:
    b_src = b_src.replace(old_get_parts, new_get_parts, 1)
    print("Patched broadcast.go: getBroadcastListParticipants -> LID-only normalization")
else:
    print("WARNING: broadcast.go getBroadcastListParticipants already updated upstream or changed")

old_blacklist = """\tif statusPrivacy.Type == types.StatusPrivacyTypeBlacklist {
\t\tfor _, jid := range statusPrivacy.List {
\t\t\tblacklist[jid] = struct{}{}
\t\t}
\t}"""

new_blacklist = """\tif statusPrivacy.Type == types.StatusPrivacyTypeBlacklist {
\t\tfor _, jid := range statusPrivacy.List {
\t\t\tclean := jid.ToNonAD()
\t\t\tblacklist[clean] = struct{}{}
\t\t\tif clean.Server == types.DefaultUserServer {
\t\t\t\tif lid, lerr := cli.Store.LIDs.GetLIDForPN(ctx, clean); lerr == nil && !lid.IsEmpty() {
\t\t\t\t\tblacklist[lid.ToNonAD()] = struct{}{}
\t\t\t\t}
\t\t\t} else if clean.Server == types.HiddenUserServer {
\t\t\t\tif pn, perr := cli.Store.LIDs.GetPNForLID(ctx, clean); perr == nil && !pn.IsEmpty() {
\t\t\t\t\tblacklist[pn.ToNonAD()] = struct{}{}
\t\t\t\t}
\t\t\t}
\t\t}
\t}"""

if old_blacklist in b_src:
    b_src = b_src.replace(old_blacklist, new_blacklist, 1)
    print("Patched broadcast.go: bidirectional PN/LID blacklist privacy matching")

broadcast_path.write_text(b_src, encoding="utf-8")

# --- Patch send.go ---
s_src = send_path.read_text(encoding="utf-8")

old_bcast_send = """\t\t} else {
\t\t\tgroupParticipants, err = cli.getBroadcastListParticipants(ctx, to)
\t\t\tif err != nil {
\t\t\t\terr = fmt.Errorf("failed to get broadcast list members: %w", err)
\t\t\t\treturn
\t\t\t}
\t\t}"""

new_bcast_send = """\t\t} else {
\t\t\tgroupParticipants, err = cli.getBroadcastListParticipants(ctx, to)
\t\t\tif err != nil {
\t\t\t\terr = fmt.Errorf("failed to get broadcast list members: %w", err)
\t\t\t\treturn
\t\t\t}
\t\t\tif to == types.StatusBroadcastJID && !cli.getOwnLID().IsEmpty() {
\t\t\t\townID = cli.getOwnLID()
\t\t\t\textraParams.addressingMode = types.AddressingModeLID
\t\t\t}
\t\t}"""

if old_bcast_send in s_src:
    s_src = s_src.replace(old_bcast_send, new_bcast_send, 1)
    print("Patched send.go: StatusBroadcastJID uses ownLID + addressing_mode=lid")
else:
    print("WARNING: send.go BroadcastServer block already updated upstream or changed")

# Target ONLY the exact multi-line HostedServer/HostedLIDServer filter block in prepareMessageNode
old_hosted = """\tif to.Server == types.GroupServer {
\t\tallDevices = slices.DeleteFunc(allDevices, func(jid types.JID) bool {
\t\t\treturn jid.Server == types.HostedServer || jid.Server == types.HostedLIDServer
\t\t})
\t}"""

new_hosted = """\tif to.Server == types.GroupServer || to.Server == types.BroadcastServer {
\t\tallDevices = slices.DeleteFunc(allDevices, func(jid types.JID) bool {
\t\t\treturn jid.Server == types.HostedServer || jid.Server == types.HostedLIDServer
\t\t})
\t}"""

if old_hosted in s_src:
    s_src = s_src.replace(old_hosted, new_hosted, 1)
    print("Patched send.go: filter HostedServer/HostedLIDServer on BroadcastServer")
else:
    print("WARNING: send.go HostedServer block not found (may already be updated upstream)")

# Safety invariant: getCachedGroupData must remain strictly under GroupServer only
bad_guard_1 = "if to.Server == types.GroupServer || to.Server == types.BroadcastServer {\n\t\t\tcachedData, err = cli.getCachedGroupData"
bad_guard_2 = "BroadcastServer {\n\t\tcachedData, err = cli.getCachedGroupData"
if bad_guard_1 in s_src or bad_guard_2 in s_src:
    print("FATAL: getCachedGroupData was accidentally matched by BroadcastServer!", file=sys.stderr)
    sys.exit(1)

send_path.write_text(s_src, encoding="utf-8")
print("whatsmeow Status LID patch complete!")
