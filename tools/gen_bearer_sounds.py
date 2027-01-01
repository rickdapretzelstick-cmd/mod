#!/usr/bin/env python3
"""The Finger Bearer's laugh and the three pieces its fight is set to. All of them are recordings their authors gave away (CC0, OpenGameArt).

    python3 -B tools/gen_bearer_sounds.py DIR      # downloads into DIR what isn't there, and writes the .ogg files

While it plays with you, when it doesn't any more, and when its ring is open: client/bearer/BearerMusic goes from one to the next.
"""
import datetime
import hashlib
import json
import os
import subprocess
import sys
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
OUT = os.path.join(ROOT, 'src/main/resources/assets/jjk/sounds')
SITE = 'https://opengameart.org/'
FILES = SITE + 'sites/default/files/'
LOUD = -19
# (A minute and a half of the long one, its end laid over its beginning.)
FROM, LONG, OVER = 24, 92, 4
MUSIC = ['-ar', '44100', '-ac', '2', '-c:a', 'libvorbis', '-q:a', '1']
SOUNDS = {
    'bearer_music_play': ('menacing-otherworld', 'Menacing Otherworld', 'ruskerdax', 'ruskerdax_-_menacing_otherworld.mp3',
                          f'[0:a]atrim={FROM}:{FROM + LONG + OVER},asetpts=PTS-STARTPTS,asplit=3[a][b][c];[a]atrim={LONG}:{LONG + OVER},asetpts=PTS-STARTPTS,afade=t=out:d={OVER}:curve=qsin[x];'
                          f'[b]atrim=0:{OVER},asetpts=PTS-STARTPTS,afade=t=in:d={OVER}:curve=qsin[y];[x][y]amix=inputs=2:normalize=0[z];[c]atrim={OVER}:{LONG},asetpts=PTS-STARTPTS[w];[z][w]concat=n=2:v=0:a=1', MUSIC, LOUD, 'a part of it, its end laid over its beginning, levelled'),
    'bearer_music_cold': ('heavy-boss-battle-2', 'Heavy Boss Battle 2', 'mintodog', 'heavy_boss_battle_2_bpm110_0.ogg', '[0:a]anull', MUSIC, LOUD, 'levelled'),
    'bearer_music_open': ('heavy-boss-battle-1', 'Heavy Boss Battle 1', 'mintodog', 'heavy_boss_battle_1_bpm200_0.ogg', '[0:a]anull', MUSIC, LOUD, 'levelled'),
    # A man's laugh, a good deal lower than he is, and something a lot bigger laughing along under it.
    'bearer_laugh': ('evil-laugh', 'Evil Laugh', 'antumdeluge', 'laugh-evil-1_0.ogg',
                     '[0:a]aresample=44100,silenceremove=start_periods=1:start_threshold=-45dB,asplit=2[a][b];[a]asetrate=44100*0.76,aresample=44100[x];[b]asetrate=44100*0.52,aresample=44100,atempo=1.46,lowpass=f=1600,volume=1.1[y];'
                     '[x][y]amix=inputs=2:normalize=0:duration=first,aecho=0.8:0.6:70|130:0.28|0.16', ['-ar', '44100', '-ac', '1', '-c:a', 'libvorbis', '-q:a', '4'], -15, 'pitched down, layered with itself, room added, levelled'),
}


def level(path, graph):
    r = subprocess.run(['ffmpeg', '-hide_banner', '-i', path, '-filter_complex', graph + ',ebur128', '-f', 'null', '-'], capture_output=True, text=True).stderr
    return float([ln for ln in r.splitlines() if ln.strip().startswith('I:')][-1].split()[1])


def main(d):
    led_p, sj_p = os.path.join(HERE, 'audio_sources.json'), os.path.join(ROOT, 'src/main/resources/assets/jjk/sounds.json')
    led, sj = json.load(open(led_p)), json.load(open(sj_p))
    for name, (page, title, author, file, graph, enc, loud, how) in SOUNDS.items():
        p = os.path.join(d, file)
        if not os.path.exists(p):
            q = urllib.request.Request(FILES + file, headers={'User-Agent': 'Mozilla/5.0'})
            open(p, 'wb').write(urllib.request.urlopen(q, timeout=60).read())
        gain = loud - level(p, graph)
        subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', p, '-filter_complex', f'{graph},volume={gain:.2f}dB,alimiter=limit=0.94:level=0', '-map_metadata', '-1', *enc, os.path.join(OUT, name + '.ogg')], check=True)
        rec = page + '/' + file
        led['recordings'][rec] = {'entry': SITE + 'content/' + page, 'title': title, 'author': author, 'licence': 'CC0 1.0', 'licence_url': 'https://creativecommons.org/publicdomain/zero/1.0/',
                                  'listed_licences': ['CC0'], 'download': file, 'download_sha256': hashlib.sha256(open(p, 'rb').read()).hexdigest(),
                                  'downloaded': led['recordings'].get(rec, {}).get('downloaded') or datetime.date.today().isoformat(), 'member': rec}
        led['files'][name + '.ogg'] = {'event': name, 'built_by': 'tools/gen_bearer_sounds.py', 'from': [{'recording': rec, 'start_s': float(FROM) if page == 'menacing-otherworld' else 0.0}], 'processing': how}
        sj[name] = {'sounds': [{'name': 'jjk:' + name, 'stream': True} if 'music' in name else 'jjk:' + name]}
        print(name, f'{gain:+.1f} dB', os.path.getsize(os.path.join(OUT, name + '.ogg')) // 1024, 'KiB')
    import build_sounds
    build_sounds.write_credits(led)
    # (Byte for byte as it was, but for what is new.)
    for path, data in ((led_p, led), (sj_p, sj)):
        end = '\n' if open(path).read().endswith('\n') else ''
        text = json.dumps(data, indent=1 if path == led_p else 2) + end
        open(path, 'w').write(text)


if __name__ == '__main__':
    main(sys.argv[1])
