use serde::{Deserialize, Serialize};
use std::cmp::Ordering;
use std::collections::HashMap;

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct SongMeta {
    pub uri: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    #[serde(rename = "durationMs")]
    pub duration_ms: i64,
    pub fav: bool,
    pub path: String,
}

/// Strips leading digits/punctuation so sorting starts at the first letter (e.g. "01 - Moon" -> "moon").
/// Returns `(has_letter, normalized_key)` so lettered entries always sort before digit/symbol-only (`#`) entries.
pub fn alpha_sort_key(s: &str, skip_articles: bool) -> (bool, String) {
    let trimmed = s.trim();
    if let Some(first_alpha_idx) = trimmed.char_indices().find(|(_, c)| c.is_alphabetic()).map(|(i, _)| i) {
        let mut t = trimmed[first_alpha_idx..].to_lowercase();
        if skip_articles {
            for prefix in ["the ", "an ", "a "] {
                if t.starts_with(prefix) && t.len() > prefix.len() {
                    let rest = &t[prefix.len()..];
                    if rest.chars().next().map(|c| c.is_alphabetic()).unwrap_or(false) {
                        t = rest.to_string();
                        break;
                    }
                }
            }
        }
        (true, t)
    } else {
        (false, trimmed.to_lowercase())
    }
}

/// Returns A-Z bucket for the first alphabetic character (after optional article skip), or '#' if none.
pub fn alpha_bucket(s: &str, skip_articles: bool) -> char {
    let (has_alpha, key) = alpha_sort_key(s, skip_articles);
    if !has_alpha {
        return '#';
    }
    match key.chars().next() {
        Some(c) if c.is_ascii_alphabetic() => c.to_ascii_uppercase(),
        _ => '#',
    }
}

/// First-letter-priority natural compare: letters (A-Z) always sort before symbol/number-only titles (#),
/// leading track numbers are ignored, and embedded numbers still order naturally (2 before 10).
pub fn natural_compare(a: &str, b: &str, skip_articles: bool) -> Ordering {
    let (ha, xa) = alpha_sort_key(a, skip_articles);
    let (hb, xb) = alpha_sort_key(b, skip_articles);
    match (ha, hb) {
        (true, false) => return Ordering::Less,
        (false, true) => return Ordering::Greater,
        _ => {}
    }

    let x: Vec<char> = xa.chars().collect();
    let y: Vec<char> = xb.chars().collect();
    let mut i = 0;
    let mut j = 0;

    while i < x.len() && j < y.len() {
        if x[i].is_ascii_digit() && y[j].is_ascii_digit() {
            let mut ie = i;
            while ie < x.len() && x[ie].is_ascii_digit() {
                ie += 1;
            }
            let mut je = j;
            while je < y.len() && y[je].is_ascii_digit() {
                je += 1;
            }
            let nx: String = x[i..ie].iter().collect();
            let ny: String = y[j..je].iter().collect();
            let nx_trim = nx.trim_start_matches('0');
            let ny_trim = ny.trim_start_matches('0');
            match nx_trim.len().cmp(&ny_trim.len()) {
                Ordering::Equal => match nx_trim.cmp(ny_trim) {
                    Ordering::Equal => {
                        i = ie;
                        j = je;
                    }
                    ord => return ord,
                },
                ord => return ord,
            }
        } else {
            match x[i].cmp(&y[j]) {
                Ordering::Equal => {
                    i += 1;
                    j += 1;
                }
                ord => return ord,
            }
        }
    }
    (x.len() - i).cmp(&(y.len() - j))
}

fn file_part(path: &str) -> &str {
    path.rsplit('/').next().unwrap_or(path)
}

fn folder_part(path: &str) -> &str {
    match path.rfind('/') {
        Some(idx) => &path[..idx],
        None => "",
    }
}

/// Multi-word AND search + 8-mode first-letter natural sort. Returns ordered song URIs.
pub fn filter_and_sort(
    songs: &[SongMeta],
    plays: &HashMap<String, i32>,
    query: &str,
    mode: i32,
    desc: bool,
    folder_view: bool,
) -> Vec<String> {
    let terms: Vec<String> = query
        .trim()
        .to_lowercase()
        .split_whitespace()
        .map(|s| s.to_string())
        .collect();

    let mut filtered: Vec<&SongMeta> = if terms.is_empty() {
        songs.iter().collect()
    } else {
        songs
            .iter()
            .filter(|sg| {
                let hay = format!(
                    "{} {} {} {}",
                    sg.title, sg.artist, sg.album, sg.path
                )
                .to_lowercase();
                terms.iter().all(|t| hay.contains(t.as_str()))
            })
            .collect()
    };

    let cmp_title = |a: &SongMeta, b: &SongMeta| natural_compare(&a.title, &b.title, true);
    let cmp_artist = |a: &SongMeta, b: &SongMeta| natural_compare(&a.artist, &b.artist, true);
    let cmp_album = |a: &SongMeta, b: &SongMeta| {
        let ab = a.album.trim().is_empty();
        let bb = b.album.trim().is_empty();
        if ab != bb {
            if ab { Ordering::Greater } else { Ordering::Less }
        } else {
            natural_compare(&a.album, &b.album, true)
        }
    };
    let cmp_file = |a: &SongMeta, b: &SongMeta| {
        natural_compare(file_part(&a.path), file_part(&b.path), false)
    };
    let cmp_folder = |a: &SongMeta, b: &SongMeta| {
        natural_compare(folder_part(&a.path), folder_part(&b.path), false)
    };

    match mode {
        1 => filtered.sort_by(|a, b| cmp_title(a, b).then_with(|| cmp_artist(a, b))),
        2 => filtered.sort_by(|a, b| {
            cmp_artist(a, b)
                .then_with(|| cmp_album(a, b))
                .then_with(|| cmp_title(a, b))
        }),
        3 => filtered.sort_by(|a, b| {
            a.duration_ms
                .cmp(&b.duration_ms)
                .then_with(|| cmp_title(a, b))
        }),
        4 => filtered.sort_by(|a, b| {
            cmp_album(a, b)
                .then_with(|| cmp_artist(a, b))
                .then_with(|| cmp_title(a, b))
        }),
        5 => filtered.sort_by(|a, b| cmp_folder(a, b).then_with(|| cmp_file(a, b))),
        6 => filtered.sort_by(|a, b| {
            let pa = plays.get(&a.uri).copied().unwrap_or(0);
            let pb = plays.get(&b.uri).copied().unwrap_or(0);
            pb.cmp(&pa).then_with(|| cmp_title(a, b))
        }),
        7 => filtered.sort_by(|a, b| {
            let fa = if a.fav { 1 } else { 0 };
            let fb = if b.fav { 1 } else { 0 };
            fb.cmp(&fa).then_with(|| cmp_title(a, b))
        }),
        _ => {
            if folder_view {
                filtered.sort_by(|a, b| cmp_file(a, b));
            }
        }
    }

    if desc {
        filtered.reverse();
    }

    filtered.into_iter().map(|s| s.uri.clone()).collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn sorts_by_first_letter_not_leading_number() {
        assert_eq!(natural_compare("01 - Alpha", "02 - Beta", true), Ordering::Less);
        assert_eq!(natural_compare("09 - Apple", "01 - Zebra", true), Ordering::Less);
        assert_eq!(natural_compare("Alpha", "1984", true), Ordering::Less);
        assert_eq!(alpha_bucket("03. The Midnight", true), 'M');
        assert_eq!(alpha_bucket("1984", true), '#');
    }
}
