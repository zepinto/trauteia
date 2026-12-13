#!/usr/bin/env python3
"""Look up every song of tools/songs.txt on Deezer and write app/src/main/assets/songs.txt.

The game only needs the Deezer track id of each song: the phone asks Deezer for the 30 second preview when the
song comes up. Usage: python3 tools/songs.py [--only-new]
Lines of the source: pack|year|title|artist. Lines of the result: pack|year|deezer id|title|artist.
A report of what was matched (and how well) goes to tools/songs-report.txt: read it after changing the list.
"""
import json, re, sys, time, unicodedata, urllib.parse, urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "tools" / "songs.txt"
OUT = ROOT / "app" / "src" / "main" / "assets" / "songs.txt"
REPORT = ROOT / "tools" / "songs-report.txt"
BAD = re.compile(r"\b(karaoke|remix|instrumental|cover|tribute|acoustic|demo|reprise|medley|made famous|originally|in the style|party|workout|trailer|clubmix|bootleg|rework)\b", re.I)
LIVE = re.compile(r"\b(live|ao vivo|en vivo|en directo|unplugged)\b", re.I)


def norm(s):
    s = unicodedata.normalize("NFKD", s).encode("ascii", "ignore").decode().lower()
    s = re.sub(r"\(.*?\)|\[.*?\]", " ", s)
    return re.sub(r"[^a-z0-9]+", " ", s.replace("&", " and ")).strip()


def get(url):
    for attempt in range(4):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "songlist-tool"}), timeout=20) as r:
                data = json.load(r)
            if isinstance(data, dict) and data.get("error", {}).get("code") == 4:  # quota: wait and retry
                time.sleep(2 + attempt * 2)
                continue
            return data
        except Exception:
            time.sleep(1 + attempt)
    return {}


def search(title, artist):
    """Best match as (quality, track), quality 2 = same artist and title, 1 = title only, 0 = nothing."""
    nt, na = norm(title), norm(artist)
    queries = ['artist:"%s" track:"%s"' % (artist, title), "%s %s" % (title, artist), 'track:"%s"' % title]
    best_score, best = (0, 0, 0, -1), None
    for q in queries:
        data = get("https://api.deezer.com/search?limit=40&q=" + urllib.parse.quote(q))
        time.sleep(0.12)
        for t in data.get("data", []):
            if not t.get("preview") or not t.get("readable", True):
                continue
            full = t.get("title", "")
            short = t.get("title_short") or full
            tt, ta = norm(short), norm(t["artist"]["name"])
            if not (tt == nt or tt.startswith(nt) or (nt.startswith(tt) and len(tt) > 5)):
                continue
            extra = full[len(short):] + " " + (t.get("title_version") or "")
            if BAD.search(extra) and not BAD.search(title):
                continue
            if BAD.search(t["artist"]["name"]):
                continue
            wa, wt = set(na.split()) - {"the", "and"}, set(ta.split()) - {"the", "and"}
            same_artist = na == ta or (wa and wa <= wt) or (wt and wt <= wa)
            score = (2 if same_artist else 1, 1 if tt == nt else 0, 0 if LIVE.search(extra) else 1, t.get("rank", 0))
            if score > best_score:
                best_score, best = score, t
        if best_score[0] == 2:
            break
    return best_score[0], best


def main():
    only_new = "--only-new" in sys.argv
    known = {}
    if only_new and OUT.exists():
        for line in OUT.read_text(encoding="utf-8").splitlines():
            p = line.split("|")
            if len(p) == 5:
                known[(p[0], p[3], p[4])] = p[2]
    out, report, seen = [], [], set()
    for line in SRC.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        pack, year, title, artist = [x.strip() for x in line.split("|")]
        if (pack, title, artist) in known:
            out.append("%s|%s|%s|%s|%s" % (pack, year, known[(pack, title, artist)], title, artist))
            continue
        quality, t = search(title, artist)
        if quality == 2 and (pack, t["id"]) not in seen:
            seen.add((pack, t["id"]))
            out.append("%s|%s|%d|%s|%s" % (pack, year, t["id"], title, artist))
            report.append("ok    %s | %s | %s  ->  %s | %s" % (pack, title, artist, t["title"], t["artist"]["name"]))
        elif quality == 1:
            report.append("OTHER %s | %s | %s  ->  %s | %s (id %d, not used)" % (pack, title, artist, t["title"], t["artist"]["name"], t["id"]))
        else:
            report.append("MISS  %s | %s | %s" % (pack, title, artist))
        print(report[-1], flush=True)
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(out) + "\n", encoding="utf-8")
    REPORT.write_text("\n".join(report) + "\n", encoding="utf-8")
    print("%d songs written to %s" % (len(out), OUT))


if __name__ == "__main__":
    main()
