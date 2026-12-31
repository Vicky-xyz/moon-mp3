use lofty::file::TaggedFileExt;
use lofty::probe::Probe;
use serde::Serialize;
use std::io::Cursor;

#[derive(Debug, Default, Serialize)]
pub struct AudioTags {
    #[serde(rename = "replayGainDb")]
    pub replay_gain_db: Option<f32>,
    pub lyrics: Option<String>,
}

fn parse_db(raw: &str) -> Option<f32> {
    let cleaned = raw
        .trim()
        .trim_end_matches("dB")
        .trim_end_matches("db")
        .trim_end_matches("DB")
        .trim();
    cleaned.parse::<f32>().ok().filter(|v| v.is_finite() && *v > -30.0 && *v < 30.0)
}

/// Decodes ID3v2 SYLT (Synchronized Lyrics) frames into LRC `[mm:ss.xx] text` lines.
fn extract_id3_sylt(data: &[u8]) -> Option<String> {
    if data.len() < 10 || &data[0..3] != b"ID3" {
        return None;
    }
    let ver = data[3];
    if ver != 3 && ver != 4 {
        return None;
    }
    let tag_size = (((data[6] as usize) & 0x7f) << 21)
        | (((data[7] as usize) & 0x7f) << 14)
        | (((data[8] as usize) & 0x7f) << 7)
        | ((data[9] as usize) & 0x7f);
    let end = (10 + tag_size).min(data.len());
    let mut pos = 10usize;
    while pos + 10 <= end {
        let id = &data[pos..pos + 4];
        if id[0] == 0 {
            break;
        }
        let fsize = if ver == 4 {
            (((data[pos + 4] as usize) & 0x7f) << 21)
                | (((data[pos + 5] as usize) & 0x7f) << 14)
                | (((data[pos + 6] as usize) & 0x7f) << 7)
                | ((data[pos + 7] as usize) & 0x7f)
        } else {
            u32::from_be_bytes([data[pos + 4], data[pos + 5], data[pos + 6], data[pos + 7]]) as usize
        };
        let body_start = pos + 10;
        let body_end = body_start.saturating_add(fsize).min(end);
        if id == b"SYLT" && body_end > body_start + 6 {
            let b = &data[body_start..body_end];
            let enc = b[0]; // 0=Latin1, 1=UTF-16 BOM, 2=UTF-16BE, 3=UTF-8
            let ts_format = b[4]; // 2 = milliseconds
            if ts_format == 2 {
                let mut i = 6usize;
                // Skip content descriptor (null-terminated)
                if enc == 1 || enc == 2 {
                    while i + 1 < b.len() && !(b[i] == 0 && b[i + 1] == 0) {
                        i += 2;
                    }
                    i = (i + 2).min(b.len());
                } else {
                    while i < b.len() && b[i] != 0 {
                        i += 1;
                    }
                    i = (i + 1).min(b.len());
                }
                let mut lines = Vec::new();
                while i < b.len() {
                    let text_start = i;
                    if enc == 1 || enc == 2 {
                        while i + 1 < b.len() && !(b[i] == 0 && b[i + 1] == 0) {
                            i += 2;
                        }
                        let raw_slice = &b[text_start..i];
                        i = (i + 2).min(b.len());
                        if i + 4 > b.len() {
                            break;
                        }
                        let ms = u32::from_be_bytes([b[i], b[i + 1], b[i + 2], b[i + 3]]);
                        i += 4;
                        let text = decode_utf16(raw_slice, enc == 2);
                        let clean = text.trim().replace('\n', " ");
                        if !clean.is_empty() {
                            let mm = ms / 60_000;
                            let ss = (ms / 1_000) % 60;
                            let cc = (ms % 1_000) / 10;
                            lines.push(format!("[{:02}:{:02}.{:02}]{}", mm, ss, cc, clean));
                        }
                    } else {
                        while i < b.len() && b[i] != 0 {
                            i += 1;
                        }
                        let raw_slice = &b[text_start..i];
                        i = (i + 1).min(b.len());
                        if i + 4 > b.len() {
                            break;
                        }
                        let ms = u32::from_be_bytes([b[i], b[i + 1], b[i + 2], b[i + 3]]);
                        i += 4;
                        let text = if enc == 3 {
                            String::from_utf8_lossy(raw_slice).into_owned()
                        } else {
                            raw_slice.iter().map(|&c| c as char).collect()
                        };
                        let clean = text.trim().replace('\n', " ");
                        if !clean.is_empty() {
                            let mm = ms / 60_000;
                            let ss = (ms / 1_000) % 60;
                            let cc = (ms % 1_000) / 10;
                            lines.push(format!("[{:02}:{:02}.{:02}]{}", mm, ss, cc, clean));
                        }
                    }
                }
                if !lines.is_empty() {
                    return Some(lines.join("\n"));
                }
            }
        }
        if fsize == 0 {
            break;
        }
        pos = body_end;
    }
    None
}

fn decode_utf16(bytes: &[u8], force_be: bool) -> String {
    if bytes.len() < 2 {
        return String::new();
    }
    let (be, slice) = if force_be {
        (true, bytes)
    } else if bytes[0] == 0xFE && bytes[1] == 0xFF {
        (true, &bytes[2..])
    } else if bytes[0] == 0xFF && bytes[1] == 0xFE {
        (false, &bytes[2..])
    } else {
        (false, bytes)
    };
    let u16s: Vec<u16> = slice
        .chunks_exact(2)
        .map(|c| if be { u16::from_be_bytes([c[0], c[1]]) } else { u16::from_le_bytes([c[0], c[1]]) })
        .collect();
    String::from_utf16_lossy(&u16s)
}

/// Reads ReplayGain (track/album/R128) and embedded lyrics (SYLT/USLT/Vorbis/MP4) via lofty.
pub fn extract_audio_tags(data: &[u8]) -> AudioTags {
    let mut out = AudioTags::default();
    if data.is_empty() {
        return out;
    }

    // Prefer synced ID3v2 SYLT if present
    out.lyrics = extract_id3_sylt(data);

    let probe = match Probe::new(Cursor::new(data)).guess_file_type() {
        Ok(p) => p,
        Err(_) => return out,
    };
    let tagged = match probe.read() {
        Ok(t) => t,
        Err(_) => return out,
    };

    let mut album_gain: Option<f32> = None;

    for tag in tagged.tags() {
        for item in tag.items() {
            let Some(val) = item.value().text() else {
                continue;
            };
            let trimmed = val.trim();
            if trimmed.is_empty() {
                continue;
            }
            let key_dbg = format!("{:?}", item.key()).to_ascii_lowercase();

            if out.replay_gain_db.is_none()
                && ((key_dbg.contains("replaygain") && key_dbg.contains("track") && key_dbg.contains("gain"))
                    || key_dbg.contains("replaygaintrackgain"))
            {
                if let Some(db) = parse_db(trimmed) {
                    out.replay_gain_db = Some(db);
                }
            } else if out.replay_gain_db.is_none() && key_dbg.contains("r128_track_gain") {
                if let Ok(q78) = trimmed.parse::<f32>() {
                    // Opus R128 is Q7.8 dB relative to -23 LUFS; shift +5 dB toward -18 LUFS ReplayGain target.
                    out.replay_gain_db = Some((q78 / 256.0) + 5.0);
                }
            } else if album_gain.is_none()
                && ((key_dbg.contains("replaygain") && key_dbg.contains("album") && key_dbg.contains("gain"))
                    || key_dbg.contains("replaygainalbumgain"))
            {
                album_gain = parse_db(trimmed);
            } else if out.lyrics.is_none()
                && (key_dbg.contains("lyric") || key_dbg.contains("uslt") || key_dbg.contains("sylt"))
            {
                out.lyrics = Some(trimmed.to_string());
            }
        }
    }

    if out.replay_gain_db.is_none() {
        out.replay_gain_db = album_gain;
    }

    out
}
