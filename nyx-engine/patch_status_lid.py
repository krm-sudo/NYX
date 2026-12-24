#!/usr/bin/env python3
"""
Patches vendored go.mau.fi/whatsmeow to fix tulir/whatsmeow#1293:
routes status@broadcast via LID-only participants + ownLID + addressing_mode="lid"
and filters HostedServer/HostedLIDServer devices on BroadcastServer.
"""
from pathlib import Path

wm = Path("vendor/go.mau.fi/whatsmeow")
broadcast_path = wm / "broadcast.go"
send_path = wm / "send.go"

# --- Patch broadcast.go ---
b_src = broadcast_path.read_text(encoding="utf-8")

old_get_parts = """	ownID := cli.getOwnID().ToNonAD()
	if ownID.IsEmpty() {
		return nil, ErrNotLoggedIn
	}
	selfIndex := -1
	for i, participant := range list {
		if participant.User == ownID.User {
			selfIndex = i
			break
		}
	}
	if selfIndex < 0 {
		list = append(list, ownID)
	}
	return list, nil"""

new_get_parts = """	ownLID := cli.getOwnLID().ToNonAD()
	ownID := cli.getOwnID().ToNonAD()
	if ownID.IsEmpty() {
		return nil, ErrNotLoggedIn
	}
	if jid == types.StatusBroadcastJID && !ownLID.IsEmpty() {
		seen := make(map[types.JID]struct{}, len(list)+1)
		norm := make([]types.JID, 0, len(list)+1)
		for _, participant := range list {
			p := participant.ToNonAD()
			if p.Server == types.DefaultUserServer {
				if lid, lerr := cli.Store.LIDs.GetLIDForPN(ctx, p); lerr == nil && !lid.IsEmpty() {
					p = lid.ToNonAD()
				} else {
					continue
				}
			}
			if p.Server != types.HiddenUserServer {
				continue
			}
			if _, ok := seen[p]; !ok {
				seen[p] = struct{}{}
				norm = append(norm, p)
			}
		}
		if _, ok := seen[ownLID]; !ok {
			norm = append(norm, ownLID)
		}
		return norm, nil
	}
	selfIndex := -1
	for i, participant := range list {
		if participant.User == ownID.User {
			selfIndex = i
			break
		}
	}
	if selfIndex < 0 {
		list = append(list, ownID)
	}
	return list, nil"""

if old_get_parts in b_src:
    b_src = b_src.replace(old_get_parts, new_get_parts, 1)
    print("Patched broadcast.go: getBroadcastListParticipants -> LID-only normalization")
else:
    print("WARNING: broadcast.go getBroadcastListParticipants already updated upstream or changed")

old_blacklist = """	if statusPrivacy.Type == types.StatusPrivacyTypeBlacklist {
		for _, jid := range statusPrivacy.List {
			blacklist[jid] = struct{}{}
		}
	}"""

new_blacklist = """	if statusPrivacy.Type == types.StatusPrivacyTypeBlacklist {
		for _, jid := range statusPrivacy.List {
			clean := jid.ToNonAD()
			blacklist[clean] = struct{}{}
			if clean.Server == types.DefaultUserServer {
				if lid, lerr := cli.Store.LIDs.GetLIDForPN(ctx, clean); lerr == nil && !lid.IsEmpty() {
					blacklist[lid.ToNonAD()] = struct{}{}
				}
			} else if clean.Server == types.HiddenUserServer {
				if pn, perr := cli.Store.LIDs.GetPNForLID(ctx, clean); perr == nil && !pn.IsEmpty() {
					blacklist[pn.ToNonAD()] = struct{}{}
				}
			}
		}
	}"""

if old_blacklist in b_src:
    b_src = b_src.replace(old_blacklist, new_blacklist, 1)
    print("Patched broadcast.go: bidirectional PN/LID blacklist privacy matching")

broadcast_path.write_text(b_src, encoding="utf-8")

# --- Patch send.go ---
s_src = send_path.read_text(encoding="utf-8")

old_bcast_send = """		} else {
			groupParticipants, err = cli.getBroadcastListParticipants(ctx, to)
			if err != nil {
				err = fmt.Errorf("failed to get broadcast list members: %w", err)
				return
			}
		}"""

new_bcast_send = """		} else {
			groupParticipants, err = cli.getBroadcastListParticipants(ctx, to)
			if err != nil {
				err = fmt.Errorf("failed to get broadcast list members: %w", err)
				return
			}
			if to == types.StatusBroadcastJID && !cli.getOwnLID().IsEmpty() {
				ownID = cli.getOwnLID()
				extraParams.addressingMode = types.AddressingModeLID
			}
		}"""

if old_bcast_send in s_src:
    s_src = s_src.replace(old_bcast_send, new_bcast_send, 1)
    print("Patched send.go: StatusBroadcastJID uses ownLID + addressing_mode=lid")
else:
    print("WARNING: send.go BroadcastServer block already updated upstream or changed")

old_hosted = "	if to.Server == types.GroupServer {"
new_hosted = "	if to.Server == types.GroupServer || to.Server == types.BroadcastServer {"
if old_hosted in s_src:
    s_src = s_src.replace(old_hosted, new_hosted, 1)
    print("Patched send.go: filter HostedServer/HostedLIDServer on BroadcastServer")

send_path.write_text(s_src, encoding="utf-8")
print("whatsmeow Status LID patch complete!")
