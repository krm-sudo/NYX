package main

import (
	"encoding/binary"
	"math"
)

type mp4Box struct {
	boxType string
	start   int64
	size    int64
	hdrSize int64
}

// relocateMP4Moov moves the 'moov' atom right after 'ftyp' (FastStart) without
// re-encoding any video or audio samples. If the file is not an MP4/MOV or
// 'moov' already precedes 'mdat', it returns the original slice unchanged.
func relocateMP4Moov(data []byte) ([]byte, bool) {
	n := int64(len(data))
	if n < 16 {
		return data, false
	}

	boxes, ok := parseTopLevelMP4Boxes(data)
	if !ok || len(boxes) < 3 {
		return data, false
	}
	if boxes[0].boxType != "ftyp" {
		return data, false
	}

	moovIdx := -1
	mdatIdx := -1
	for i, b := range boxes {
		if b.boxType == "moov" && moovIdx < 0 {
			moovIdx = i
		} else if b.boxType == "mdat" && mdatIdx < 0 {
			mdatIdx = i
		}
	}
	// Only relocate when moov exists and appears after mdat
	if moovIdx < 0 || mdatIdx < 0 || moovIdx < mdatIdx {
		return data, false
	}

	ftypBox := boxes[0]
	moovBox := boxes[moovIdx]
	moovLen := moovBox.size
	ftypEnd := ftypBox.start + ftypBox.size
	oldMoovStart := moovBox.start

	moovCopy := make([]byte, moovLen)
	copy(moovCopy, data[moovBox.start:moovBox.start+moovLen])

	// Shift all stco/co64 chunk offsets that fall between ftypEnd and oldMoovStart
	if !patchMoovChunkOffsets(moovCopy, moovBox.hdrSize, moovLen, ftypEnd, oldMoovStart, moovLen) {
		return data, false
	}

	out := make([]byte, 0, len(data))
	out = append(out, data[ftypBox.start:ftypEnd]...)
	out = append(out, moovCopy...)
	for i, b := range boxes {
		if i == 0 || i == moovIdx {
			continue
		}
		out = append(out, data[b.start:b.start+b.size]...)
	}
	if len(out) != len(data) {
		return data, false
	}
	return out, true
}

func parseTopLevelMP4Boxes(data []byte) ([]mp4Box, bool) {
	n := int64(len(data))
	var boxes []mp4Box
	var pos int64
	for pos < n {
		if pos+8 > n {
			return nil, false
		}
		size32 := uint64(binary.BigEndian.Uint32(data[pos : pos+4]))
		boxType := string(data[pos+4 : pos+8])
		var size int64
		var hdrSize int64 = 8
		if size32 == 1 {
			if pos+16 > n {
				return nil, false
			}
			size64 := binary.BigEndian.Uint64(data[pos+8 : pos+16])
			if size64 < 16 || size64 > uint64(n-pos) {
				return nil, false
			}
			size = int64(size64)
			hdrSize = 16
		} else if size32 == 0 {
			size = n - pos
		} else {
			if size32 < 8 || size32 > uint64(n-pos) {
				return nil, false
			}
			size = int64(size32)
		}
		boxes = append(boxes, mp4Box{
			boxType: boxType,
			start:   pos,
			size:    size,
			hdrSize: hdrSize,
		})
		pos += size
	}
	return boxes, true
}

func isMP4ContainerBox(boxType string) bool {
	switch boxType {
	case "moov", "trak", "mdia", "minf", "stbl", "edts", "dinf", "udta", "mvex":
		return true
	default:
		return false
	}
}

func patchMoovChunkOffsets(buf []byte, start, end, shiftMin, shiftMax, delta int64) bool {
	pos := start
	for pos < end {
		if pos+8 > end {
			return false
		}
		size32 := uint64(binary.BigEndian.Uint32(buf[pos : pos+4]))
		boxType := string(buf[pos+4 : pos+8])
		var size int64
		var hdrSize int64 = 8
		if size32 == 1 {
			if pos+16 > end {
				return false
			}
			size64 := binary.BigEndian.Uint64(buf[pos+8 : pos+16])
			if size64 < 16 || size64 > uint64(end-pos) {
				return false
			}
			size = int64(size64)
			hdrSize = 16
		} else if size32 == 0 {
			size = end - pos
		} else {
			if size32 < 8 || size32 > uint64(end-pos) {
				return false
			}
			size = int64(size32)
		}

		bodyStart := pos + hdrSize
		bodyEnd := pos + size

		switch {
		case boxType == "stco":
			if bodyStart+8 > bodyEnd {
				return false
			}
			count := int64(binary.BigEndian.Uint32(buf[bodyStart+4 : bodyStart+8]))
			tableStart := bodyStart + 8
			if count < 0 || tableStart+count*4 > bodyEnd {
				return false
			}
			for i := int64(0); i < count; i++ {
				offPos := tableStart + i*4
				oldOff := int64(binary.BigEndian.Uint32(buf[offPos : offPos+4]))
				if oldOff >= shiftMin && oldOff < shiftMax {
					newOff := uint64(oldOff) + uint64(delta)
					if newOff > math.MaxUint32 {
						return false
					}
					binary.BigEndian.PutUint32(buf[offPos:offPos+4], uint32(newOff))
				}
			}
		case boxType == "co64":
			if bodyStart+8 > bodyEnd {
				return false
			}
			count := int64(binary.BigEndian.Uint32(buf[bodyStart+4 : bodyStart+8]))
			tableStart := bodyStart + 8
			if count < 0 || tableStart+count*8 > bodyEnd {
				return false
			}
			for i := int64(0); i < count; i++ {
				offPos := tableStart + i*8
				oldOff := binary.BigEndian.Uint64(buf[offPos : offPos+8])
				if oldOff >= uint64(shiftMin) && oldOff < uint64(shiftMax) {
					binary.BigEndian.PutUint64(buf[offPos:offPos+8], oldOff+uint64(delta))
				}
			}
		case isMP4ContainerBox(boxType):
			if !patchMoovChunkOffsets(buf, bodyStart, bodyEnd, shiftMin, shiftMax, delta) {
				return false
			}
		}

		pos = bodyEnd
	}
	return true
}
