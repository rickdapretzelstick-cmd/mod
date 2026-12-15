#!/usr/bin/env python3
"""Lists the 26.3 server gametests that had skyAccess = true (no barrier ceiling over their plot) as 1.20.1 test names
(lower-case class.method), for servermixin/EncaseMixin. Reads the 26.3 sources from the shared branch, since this branch's
tests were converted and no longer carry the flag."""
import re
import subprocess

REF = 'origin/claude/minecraft-mod-testing-mo7vla'
DIR = 'src/gametest/java/dev/rick/jjk/test/'
OUT = 'src/gametest/resources/jjk-test-sky-access.txt'

files = subprocess.run(['git', 'ls-tree', '--name-only', REF, DIR], capture_output=True, text=True, check=True).stdout.split()
names = []
for f in files:
    if not f.endswith('.java') or 'Client' in f:
        continue
    s = subprocess.run(['git', 'show', f'{REF}:{f}'], capture_output=True, text=True, check=True).stdout
    cls = f.split('/')[-1][:-5]
    for m in re.finditer(r'@GameTest\(([^)]*)\)', s):
        if not re.search(r'skyAccess\s*=\s*true', m.group(1)):
            continue
        meth = re.search(r'\s(\w+)\s*\(\s*GameTestHelper', s[m.end():]).group(1)
        names.append(f'{cls}.{meth}'.lower())
open(OUT, 'w').write('\n'.join(sorted(names)) + '\n')
print(len(names), 'tests with sky access ->', OUT)
