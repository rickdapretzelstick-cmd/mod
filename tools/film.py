#!/usr/bin/env python3
"""Films the real game fast: several clients at once, every picture straight into a video.

    python3 -B tools/film.py OUT_DIR SHOTS.txt [SHOTS.txt ...] [--clients 3] [--size 1280x720] [--fps 30]

Each SHOTS.txt is what one client does: the lines of HushClientTest's live client (tools/live_client.sh), and among them
``film NAME TICKS [SPEED]``, which films the next ticks into OUT_DIR/NAME.mp4 and the sounds that played into NAME.sounds
(their times in seconds of it). Lines right after it that begin ``+N`` are done N ticks into the film. ``skip TICKS`` lets
time go by without drawing it. Speed 0.5 is half speed, with every picture of it real.

Why it is quick: Gradle only runs once, to build; the clients start straight from the launch line it writes, each in its
own folder on its own display; the game waits for each picture, so none is dropped or drawn twice; nothing is drawn that is
not in a film; and no picture is ever a PNG. The repository's own files are left alone.
"""
import argparse
import json
import os
import shutil
import signal
import subprocess
import sys
import tempfile
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
GT = os.path.join(ROOT, 'build/resources/gametest')


def launch(info, shots, out, a, n, tmp):
    """One client with its own folder, its test list trimmed in a copy of the test mod."""
    run = os.path.join(tmp, 'run%d' % n)
    mod = os.path.join(tmp, 'mod%d' % n)
    os.makedirs(run)
    shutil.copytree(GT, mod)
    p = os.path.join(mod, 'fabric.mod.json')
    d = json.load(open(p))
    d['entrypoints'] = {'fabric-client-gametest': ['dev.rick.jjk.test.HushClientTest']}
    json.dump(d, open(p, 'w'))
    args = []
    for x in info['jvmArgs']:
        if x.startswith('@'):
            f = os.path.join(tmp, 'args%d' % n)
            open(f, 'w').write(open(x[1:]).read().replace(GT, mod))
            x = '@' + f
        elif x.startswith('-Dfabric.dli.config='):
            f = os.path.join(tmp, 'launch%d.cfg' % n)
            open(f, 'w').write(open(x.split('=', 1)[1]).read().replace(GT, mod))
            x = '-Dfabric.dli.config=' + f
        args.append(x)
    if a.mods:
        args.append('-Dfabric.addMods=' + os.pathsep.join(os.path.abspath(m) for m in a.mods))
    env = dict(os.environ, JJK_SKIP_GROUND='1', JJK_LIVE=os.path.abspath(shots), JJK_FILM=out, JJK_FPS=str(a.fps), JJK_SIZE=a.size,
               LIBGL_ALWAYS_SOFTWARE='1', LP_NUM_THREADS=str(max(1, (os.cpu_count() or 4) // a.clients + 1)))
    w, h = (int(v) for v in a.size.split('x'))
    java = os.path.join(os.environ['JAVA_HOME'], 'bin/java')
    log = open(os.path.join(out, os.path.splitext(os.path.basename(shots))[0] + '.log'), 'w')
    return subprocess.Popen(['xvfb-run', '-a', '-s', '-screen 0 %dx%dx24' % (w, h + 80), java, *args, '-Xmx3g', '-XX:+UseSerialGC', info['main'], *info['args']],
                            cwd=run, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('out')
    ap.add_argument('shots', nargs='+')
    ap.add_argument('--clients', type=int, default=3)
    ap.add_argument('--size', default='1280x720')
    ap.add_argument('--fps', type=int, default=30)
    ap.add_argument('--no-build', action='store_true')
    ap.add_argument('--mods', nargs='*', default=[], help='other mods\' jars to have in the game (Sodium)')
    a = ap.parse_args()
    out = os.path.abspath(a.out)
    os.makedirs(out, exist_ok=True)
    began = time.time()
    if not a.no_build:
        subprocess.run(['./gradlew', 'filmLaunchInfo', '-q', '--console=plain'], cwd=ROOT, check=True)
    info = json.load(open(os.path.join(ROOT, 'build/film/launch.json')))
    tmp = tempfile.mkdtemp(prefix='film')
    todo, live, bad, n = list(a.shots), {}, 0, 0
    try:
        while todo or live:
            while todo and len(live) < a.clients:
                s = todo.pop(0)
                live[launch(info, s, out, a, n, tmp)] = (s, time.time())
                n += 1
                time.sleep(3)
            time.sleep(1)
            for p in [p for p in live if p.poll() is not None]:
                s, t = live.pop(p)
                bad += p.returncode != 0
                print('%s: %s in %.0f s' % (os.path.basename(s), 'done' if p.returncode == 0 else 'FAILED, see its log', time.time() - t), flush=True)
    finally:
        for p in live:
            os.killpg(p.pid, signal.SIGTERM)
        shutil.rmtree(tmp, ignore_errors=True)
    print('all in %.0f s' % (time.time() - began))
    sys.exit(bad > 0)


if __name__ == '__main__':
    main()
