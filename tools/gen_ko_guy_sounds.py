#!/usr/bin/env python3
"""What Ko-Guy sounds like: insects, and things that are wet; and the Roppongi Curse, which is mostly wheezing. All of them are recordings their authors gave away (CC0, OpenGameArt).

    python3 -B tools/gen_ko_guy_sounds.py DIR [NAME ...]      # downloads into DIR what isn't there, and writes the .ogg files
"""
import datetime
import hashlib
import json
import os
import subprocess
import sys
import urllib.request
import shutil
import tempfile
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
OUT = os.path.join(ROOT, 'src/main/resources/assets/jjk/sounds')
SITE = 'https://opengameart.org/'
FILES = SITE + 'sites/default/files/'
ENC = ['-ar', '44100', '-ac', '1', '-c:a', 'libvorbis', '-q:a', '3']
# page, title, file
FROM = {
    'insect': ('insect-sounds', 'Insect sounds', 'insect.zip'),
    'hopper': ('grasshopper', 'Grasshopper', 'grasshopper.zip'),
    'cicada': ('cicada-sounds', 'Cicada sounds', '082526-cicadasounds2_0.ogg'),
    'scream': ('insect-or-alien-scream', 'Insect or Alien Scream', 'insectoralien.flac'),
    'creature': ('80-cc0-creature-sfx', '80 CC0 creature SFX', '80-CC0-creature-SFX_0.zip'),
    'help': ('please-help-somebody', 'Please Help Somebody', 'please_help_somebody.ogg'),
    'slime': ('40-cc0-water-splash-slime-sfx', '40 CC0 water / splash / slime SFX', 'water-splash-slime-sfx.zip'),
}


AUTHORS = {'insect': 'fvcalderan', 'hopper': 'AntumDeluge (recorded by straget)', 'cicada': 'syncopika', 'scream': 'qubodup', 'creature': 'rubberduck', 'help': 'NocturnalVanguard', 'slime': 'rubberduck'}


def low(k):
    return f'aresample=44100,asetrate=44100*{k},aresample=44100'


# A name; every take of it: whose, which, what is done to it; how loud
SOUNDS = {
    'ko_guy_chitter': ([('insect', f'insect{i}.ogg', low(0.72)) for i in range(6)], -20),
    'ko_guy_rasp': ([('hopper', 'grasshopper.ogg', low(0.66))], -20),
    # (Four wings as long as he is: a lot lower than any cicada, and it comes and goes with them.)
    'ko_guy_buzz': ([('cicada', None, f'atrim={a}:{a + 0.55},asetpts=PTS-STARTPTS,highpass=f=3200,highpass=f=3200,asplit=2[x][y];[x]{low(0.40)},tremolo=f=26:d=0.92[u];[y]{low(0.16)},atempo=2,atempo=1.25,tremolo=f=26:d=0.92,volume=2[v];'
                     '[u][v]amix=inputs=2:normalize=0:duration=first,afade=t=in:d=0.07,afade=t=out:st=0.75:d=0.6') for a in (17, 25, 33)], -19),
    'ko_guy_scream': ([('scream', None, low(0.80) + ',aecho=0.8:0.5:60|110:0.25|0.14'), ('creature', 'scream_01.ogg', low(0.86) + ',aecho=0.8:0.5:60|110:0.25|0.14')], -14),
    'ko_guy_hurt': ([('creature', f'bug_0{i}.ogg', low(0.78)) for i in (1, 2, 3, 4)], -17),
    'ko_guy_spit': ([('creature', 'spit_01.ogg', low(0.72)), ('creature', 'spit_02.ogg', low(0.76))], -16),
    'ko_guy_splat': ([('slime', f'slime_0{i}.ogg', low(0.78)) for i in (1, 4, 7, 9)], -17),
    'ko_guy_chew': ([('creature', f'eat_0{i}.ogg', low(0.70)) for i in (1, 2, 4)], -16),
    # The Roppongi Curse: a good deal of it, and all of it wheezing.
    'shaggy_chuckle': ([('creature', 'troll_02.ogg', low(0.74)), ('creature', 'troll_03.ogg', low(0.70)), ('creature', 'troll_01.ogg', low(0.84))], -17),
    'shaggy_grunt': ([('creature', f'grunt_0{i}.ogg', low(0.66)) for i in (1, 2, 4)], -17),
    # What one hears of the empty building before one sees it (curse/Lairs): somebody small, in there somewhere.
    'lost_child': ([('help', None, f'atrim={a}:{b},asetpts=PTS-STARTPTS,asetrate=44100*1.2,aresample=44100,highpass=f=220,lowpass=f=3400,aecho=0.8:0.55:90|170|290:0.34|0.24|0.15,afade=t=in:d=0.05') for a, b in ((0.35, 5.1), (6.4, 11.3))], -19),
    'shaggy_scream': ([('creature', 'howl.ogg', low(0.80) + ',aecho=0.8:0.5:60|110:0.25|0.14'), ('creature', 'scream_02.ogg', low(0.62) + ',aecho=0.8:0.5:60|110:0.25|0.14')], -14),
}


def level(path, graph):
    r = subprocess.run(['ffmpeg', '-hide_banner', '-i', path, '-filter_complex', f'[0:a]{graph},apad=whole_dur=3,ebur128', '-f', 'null', '-'], capture_output=True, text=True).stderr
    return float([ln for ln in r.splitlines() if ln.strip().startswith('I:')][-1].split()[1])


def fetch(d, file):
    p = os.path.join(d, file)
    if not os.path.exists(p):
        q = urllib.request.Request(FILES + file, headers={'User-Agent': 'Mozilla/5.0'})
        open(p, 'wb').write(urllib.request.urlopen(q, timeout=90).read())
    return p


def member(d, file, name):
    """One recording out of a zip (by its bare name), or the file itself."""
    p = fetch(d, file)
    if name is None:
        return p
    to = os.path.join(d, file.rsplit('.', 1)[0] + '__' + name)
    if not os.path.exists(to) and p.endswith('.7z'):
        import py7zr
        with py7zr.SevenZipFile(p) as z:
            inside = [n for n in z.getnames() if os.path.basename(n) == name][0]
        with tempfile.TemporaryDirectory() as t, py7zr.SevenZipFile(p) as z:
            z.extract(t, [inside])
            shutil.move(os.path.join(t, inside), to)
    if not os.path.exists(to):
        with zipfile.ZipFile(p) as z:
            inside = [n for n in z.namelist() if os.path.basename(n) == name][0]
            open(to, 'wb').write(z.read(inside))
    return to


def main(d, only=()):
    led_p, sj_p = os.path.join(HERE, 'audio_sources.json'), os.path.join(ROOT, 'src/main/resources/assets/jjk/sounds.json')
    led, sj = json.load(open(led_p)), json.load(open(sj_p))
    for name, (takes, loud) in SOUNDS.items():
        if only and name not in only:
            continue
        made = []
        for i, (src, take, graph) in enumerate(takes):
            page, title, file = FROM[src]
            p = member(d, file, take)
            gain = min(45, loud - level(p, graph))
            out = name + ('' if len(takes) == 1 else f'_{i + 1}')
            subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', p, '-filter_complex', f'[0:a]{graph},volume={gain:.2f}dB,alimiter=limit=0.94:level=0', '-map_metadata', '-1', *ENC, os.path.join(OUT, out + '.ogg')], check=True)
            rec = page + '/' + (take or file)
            led['recordings'][rec] = {'entry': SITE + 'content/' + page, 'title': title, 'author': AUTHORS[src], 'licence': 'CC0 1.0', 'licence_url': 'https://creativecommons.org/publicdomain/zero/1.0/',
                                      'listed_licences': ['CC0'], 'download': file, 'download_sha256': hashlib.sha256(open(os.path.join(d, file), 'rb').read()).hexdigest(),
                                      'downloaded': led['recordings'].get(rec, {}).get('downloaded') or datetime.date.today().isoformat(), 'member': rec}
            led['files'][out + '.ogg'] = {'event': name, 'built_by': 'tools/gen_ko_guy_sounds.py', 'from': [{'recording': rec, 'start_s': 0.0}], 'processing': 'pitched, cut, levelled'}
            made.append('jjk:' + out)
            print(out, f'{gain:+.1f} dB', os.path.getsize(os.path.join(OUT, out + '.ogg')) // 1024, 'KiB')
        sj[name] = {'sounds': made}
    import build_sounds
    build_sounds.write_credits(led)
    # (Byte for byte as it was, but for what is new.)
    for path, data in ((led_p, led), (sj_p, sj)):
        end = '\n' if open(path).read().endswith('\n') else ''
        text = json.dumps(data, indent=1 if path == led_p else 2) + end
        open(path, 'w').write(text)


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2:])
