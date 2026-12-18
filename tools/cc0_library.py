#!/usr/bin/env python3
"""
The free, licence-clean recordings the mod's sounds are built from (docs/AUDIO_SOURCING_PROMPT.md).

Source: OpenGameArt sound effects released CC0 (no rights reserved: any use, no credit needed). Entries that also list
other licences are used under their CC0 option. Nothing else goes in: no Freesound (needs an account), no Sonniss
(its download host refuses automated clients), no Pixabay/Zapsplat/Mixkit, nothing ripped, nothing AI-generated.

The raw recordings (gigabytes) live in a cache outside the repository: JJK_SFX_CACHE (default ~/.cache/jjk-sfx)/cc0/.
Every file used is recorded in tools/audio_sources.json by tools/build_sounds.py: entry URL, author, licence, date,
archive and member names, SHA-256.

    python3 tools/cc0_library.py index [pages]   # crawl OpenGameArt's CC0 sound-effect listings (1 request/s)
    python3 tools/cc0_library.py fetch           # download and unpack every relevant entry
    python3 tools/cc0_library.py takes           # split every recording into takes, measure them
    python3 tools/cc0_library.py embed           # CLAP embeddings of every take (for searching)
"""
import hashlib
import html
import json
import os
import re
import shutil
import subprocess
import sys
import time
import urllib.parse
import urllib.request

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
CACHE = os.path.join(os.environ.get("JJK_SFX_CACHE", os.path.expanduser("~/.cache/jjk-sfx")), "cc0")
INDEX = os.path.join(CACHE, "oga_index.json")
RAW = os.path.join(CACHE, "raw")
TAKES = os.path.join(CACHE, "takes")
UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Safari/537.36"
AUDIO = (".wav", ".flac", ".ogg", ".mp3", ".aif", ".aiff", ".opus")
ARCH = (".zip", ".7z", ".gz", ".tgz", ".rar", ".tar")
# Entries whose name/tags/description say they are of no use to a fighting game (or not real sound at all).
SKIP = re.compile(r"\b(8[- ]?bit|chiptune|chip ?tune|nes|gameboy|midi|floppy|typing|keyboard|mouse click|cat|dog|"
                  r"meow|bark|bird|chicken|cow|pig|sheep|frog|duck|horse|farm|music loop|soundtrack|song|melody|"
                  r"jingle bells|piano|guitar|retro|arcade|bfxr|sfxr|jsfxr|beep|car|engine|traffic|train|"
                  r"elevator|phone|baby|toilet|burp|fart)\b", re.I)


def get(url, binary=False, tries=4):
    err = None
    for i in range(tries):
        try:
            data = urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": UA}), timeout=120).read()
            return data if binary else data.decode("utf-8", "replace")
        except Exception as e:  # noqa: BLE001
            err = e
            time.sleep(3 * (i + 1))
    print("FAIL", url, err, file=sys.stderr)
    return None


def index(pages=14):
    os.makedirs(CACHE, exist_ok=True)
    idx = json.load(open(INDEX)) if os.path.exists(INDEX) else {}
    slugs = []
    for pg in range(pages):
        h = get("https://opengameart.org/art-search-advanced?keys=&field_art_type_tid%5B%5D=13&field_art_licenses_tid"
                f"%5B%5D=4&sort_by=count&sort_order=DESC&items_per_page=144&page={pg}") or ""
        for s in re.findall(r'href="/content/([^"/]+)"', h):
            if s not in slugs:
                slugs.append(s)
        time.sleep(1)
    for i, s in enumerate(slugs):
        if s in idx:
            continue
        h = get("https://opengameart.org/content/" + s)
        time.sleep(1)
        if not h:
            continue
        t = re.search(r'<div property="dc:title"><h2>(.*?)</h2>', h) or re.search(r"<title>(.*?) \|", h)
        author = re.search(r'Author:.*?<a href="/users/([^"]+)"', h, re.S)
        desc = re.search(r'field-name-body.*?<div class="field-item even"[^>]*>(.*?)</div>', h, re.S)
        idx[s] = {"title": html.unescape(t.group(1)) if t else s,
                  "author": author.group(1) if author else None,
                  "licenses": re.findall(r"<div class=.license-name.>(.*?)</div>", h),
                  "tags": re.findall(r'href="/art-search-advanced\?field_art_tags_tid=[^"]*"[^>]*>([^<]+)</a>', h),
                  "desc": re.sub(r"<[^>]+>", " ", html.unescape(desc.group(1)))[:1500] if desc else "",
                  "files": [{"url": u, "size": z} for u, z in re.findall(
                      r'<span class="file"><img[^>]*>\s*<a href="(https://opengameart.org/sites/default/files/[^"]+)"'
                      r'[^>]*>[^<]*</a>\s*([0-9.]+ [KMG]b)?', h)]}
        if i % 50 == 0:
            json.dump(idx, open(INDEX, "w"))
    json.dump(idx, open(INDEX, "w"))


def relevant(e):
    text = " ".join([e["title"], " ".join(e["tags"]), e["desc"][:400]])
    return "CC0" in e["licenses"] and not SKIP.search(text)


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for b in iter(lambda: fh.read(1 << 20), b""):
            h.update(b)
    return h.hexdigest()


def unpack(path, dest):
    low = path.lower()
    os.makedirs(dest, exist_ok=True)
    if low.endswith(".zip"):
        subprocess.run(["unzip", "-q", "-o", path, "-d", dest], check=False)
    elif low.endswith((".7z", ".rar")):
        subprocess.run(["7z", "x", "-y", "-o" + dest, path], check=False, capture_output=True)
    elif low.endswith((".tar.gz", ".tgz", ".tar")):
        subprocess.run(["tar", "-xf", path, "-C", dest], check=False)
    elif low.endswith(".gz"):
        with open(os.path.join(dest, os.path.basename(path)[:-3]), "wb") as fh:
            subprocess.run(["gzip", "-dc", path], stdout=fh, check=False)


PRIORITY = re.compile(r"impact|punch|hit|fight|melee|combat|sword|blade|slash|katana|metal|clang|whoosh|swish|swing|"
                      r"woosh|magic|spell|explosion|explode|blast|boom|fire|electric|thunder|lightning|zap|energy|"
                      r"glass|shatter|crash|debris|rock|stone|power|charge|portal|teleport|laser|beam|body|kick|"
                      r"weapon|break|smash|wind|rumble|cinematic|trailer|hybrid", re.I)


def fetch(workers=6):
    from concurrent.futures import ThreadPoolExecutor
    import threading
    idx = json.load(open(INDEX))
    meta_path = os.path.join(CACHE, "downloads.json")
    meta = json.load(open(meta_path)) if os.path.exists(meta_path) else {}
    lock = threading.Lock()
    jobs = []
    for slug, e in idx.items():
        if not relevant(e):
            continue
        for f in e["files"]:
            name = urllib.parse.unquote(f["url"].rsplit("/", 1)[-1])
            if name.lower().endswith(AUDIO + ARCH) and f["url"] not in meta:
                jobs.append((slug, f["url"], name))

    def prio(job):
        e = idx[job[0]]
        return 0 if PRIORITY.search(" ".join([e["title"], " ".join(e["tags"])])) else 1

    jobs.sort(key=prio)

    def one(job):
        slug, url, name = job
        d = os.path.join(RAW, slug)
        os.makedirs(d, exist_ok=True)
        path = os.path.join(d, name)
        data = get(url, binary=True)
        time.sleep(0.5)
        if data is None:
            return
        open(path, "wb").write(data)
        if name.lower().endswith(ARCH):
            unpack(path, os.path.join(d, name + ".d"))
        with lock:
            meta[url] = {"slug": slug, "file": name, "sha256": sha256(path), "date": time.strftime("%Y-%m-%d")}
            if len(meta) % 20 == 0:
                json.dump(meta, open(meta_path, "w"))
                print(len(meta), "files", file=sys.stderr)

    with ThreadPoolExecutor(workers) as ex:
        list(ex.map(one, jobs))
    json.dump(meta, open(meta_path, "w"))


def probe(path):
    """(sample rate, bits or 0, codec, bitrate kbps or 0) of an audio file."""
    r = subprocess.run(["ffprobe", "-v", "error", "-select_streams", "a:0", "-show_entries",
                        "stream=sample_rate,bits_per_raw_sample,bits_per_sample,codec_name,bit_rate:format=bit_rate",
                        "-of", "json", path], capture_output=True, text=True)
    try:
        j = json.loads(r.stdout)
        s = j["streams"][0]
        bits = int(s.get("bits_per_raw_sample") or s.get("bits_per_sample") or 0)
        br = int(s.get("bit_rate") or j.get("format", {}).get("bit_rate") or 0) // 1000
        return int(s["sample_rate"]), bits, s["codec_name"], br
    except Exception:  # noqa: BLE001
        return 0, 0, "?", 0


def source_ok(sr, bits, codec, br):
    """The source-quality rule: 44.1 kHz+, and lossless 16-bit+ or lossy at 256 kbps or more."""
    lossless = codec.startswith("pcm") or codec in ("flac", "alac")
    if sr < 44100:
        return False
    return (lossless and bits >= 16) or (not lossless and br >= 256)


def takes():
    """Split every usable recording into takes (separated by >= 120 ms of near-silence); write each as a float32 .npy
    at 48 kHz with its metadata in takes.json."""
    sys.path.insert(0, HERE)
    import audio_judge as aj
    os.makedirs(TAKES, exist_ok=True)
    out_path = os.path.join(CACHE, "takes.json")
    out = json.load(open(out_path)) if os.path.exists(out_path) else {}
    done = {t["path"] for t in out.values()}
    n = 0
    for root, _, files in os.walk(RAW):
        for fn in files:
            if not fn.lower().endswith(AUDIO):
                continue
            p = os.path.join(root, fn)
            rel = os.path.relpath(p, RAW)
            if rel in done:
                continue
            sr, bits, codec, br = probe(p)
            ok = source_ok(sr, bits, codec, br)
            try:
                x = aj.load(p, limit=90)
            except subprocess.CalledProcessError:
                continue
            if len(x) < aj.SR * 0.03 or np.max(np.abs(x)) < 1e-3:
                continue
            floor = aj.source_floor(x)
            env = aj.envelope(x)
            rel_db = aj.db(env / env.max())
            on = rel_db > -45
            # takes: runs of sound, joined across gaps shorter than 120 ms
            idx = np.nonzero(on)[0]
            if len(idx) == 0:
                continue
            spans, a, prev = [], idx[0], idx[0]
            for i in idx[1:]:
                if i - prev > 24:
                    spans.append((a, prev))
                    a = i
                prev = i
            spans.append((a, prev))
            for k, (s0, s1) in enumerate(spans):
                st, en = max(0, s0 * 240 - 480), min(len(x), (s1 + 1) * 240 + 4800)
                seg = x[st:en]
                if len(seg) < aj.SR * 0.04:
                    continue
                tid = hashlib.sha1(f"{rel}#{k}".encode()).hexdigest()[:16]
                np.save(os.path.join(TAKES, tid + ".npy"), seg.astype(np.float32))
                out[tid] = {"path": rel, "take": k, "start": st / aj.SR, "dur": len(seg) / aj.SR, "sr": sr,
                            "bits": bits, "codec": codec, "kbps": br, "source_ok": ok, "floor": floor}
            n += 1
            if n % 200 == 0:
                json.dump(out, open(out_path, "w"))
                print(n, "files", len(out), "takes", file=sys.stderr)
    json.dump(out, open(out_path, "w"))
    print(len(out), "takes", file=sys.stderr)


def embed():
    sys.path.insert(0, HERE)
    import audio_judge as aj
    meta = json.load(open(os.path.join(CACHE, "takes.json")))
    ids = sorted(t for t, m in meta.items() if m["source_ok"] and m["dur"] <= 30)
    ep = os.path.join(CACHE, "emb.npz")
    have = dict(np.load(ep)) if os.path.exists(ep) else {}
    todo = [t for t in ids if t not in have]
    j = aj.Judge()
    for i in range(0, len(todo), 64):
        batch = todo[i:i + 64]
        embs = j.audio_emb([np.load(os.path.join(TAKES, t + ".npy")).astype(np.float64) for t in batch])
        for t, e in zip(batch, embs):
            have[t] = e.astype(np.float32)
        if (i // 64) % 20 == 0:
            np.savez(ep, **have)
            print(i, "/", len(todo), file=sys.stderr)
    np.savez(ep, **have)


if __name__ == "__main__":
    cmd = sys.argv[1] if len(sys.argv) > 1 else ""
    if cmd == "index":
        index(int(sys.argv[2]) if len(sys.argv) > 2 else 14)
    elif cmd == "fetch":
        fetch()
    elif cmd == "takes":
        takes()
    elif cmd == "embed":
        embed()
    else:
        print(__doc__)
