#!/usr/bin/env python3
"""One-off conversion of the server gametests from Fabric's 26.3 gametest API to the 1.20.1 one (run once, kept for
reference). The annotation: maxTicks -> timeoutTicks, environment -> batch, the empty template, and padding -> a batch of its
own named pad<N>_<class>_<method> (1.20.1 lays tests 5 blocks apart; servermixin/PaddingMixin reads N and spaces them)."""
import glob
import re

for p in glob.glob('src/gametest/java/dev/rick/jjk/test/*.java'):
    if 'ClientTest' in p or 'ClientGameTest' in p:
        continue
    s = open(p).read()
    if '@GameTest' not in s:
        continue
    cls = p.split('/')[-1][:-5]
    s = s.replace('import net.fabricmc.fabric.api.gametest.v1.GameTest;',
                  'import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;\nimport net.minecraft.gametest.framework.GameTest;')

    def conv(m):
        args = m.group(1) or ''
        rest = s[m.end():]
        meth = re.search(r'\s(\w+)\s*\(\s*GameTestHelper', rest).group(1)
        kv = dict((k.strip(), v.strip()) for k, v in re.findall(r'(\w+)\s*=\s*([^,]+)', args))
        out = ['template = FabricGameTest.EMPTY_STRUCTURE']
        pad = None
        for k, v in kv.items():
            if k == 'maxTicks':
                out.append(f'timeoutTicks = {v}')
            elif k == 'padding':
                pad = v
            elif k == 'environment':
                pass
            elif k == 'skyAccess':
                pass
            elif k in ('setupTicks', 'required'):
                out.append(f'{k} = {v}')
            else:
                raise SystemExit(f'{p}: unknown key {k}')
        if pad is not None:
            out.append(f'batch = "pad{pad}_{cls}_{meth}"')
        elif 'environment' in kv:
            out.append(f'batch = {kv["environment"]}')
        else:
            # 1.20.1 would run every unbatched test of every class at once; each class installs its own global test
            # config, so a class runs in a batch of its own.
            out.append(f'batch = "cls_{cls}"')
        return '@GameTest(' + ', '.join(out) + ')'

    s = re.sub(r'@GameTest(?:\(([^)]*)\))?', conv, s)
    s = re.sub(r'\b(\w+)\.assertValueEqual\(', r'Gt.assertValueEqual(\1, ', s)
    open(p, 'w').write(s)
    print('converted', cls)
