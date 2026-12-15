#!/usr/bin/env python3
"""Converts the mod's post effects (impact frames, slow motion) from the 26.3 format to the 1.20.1 one.

26.3 sources (kept as the source of truth):
  assets/jjk/post_effect/<effect>.json       the effect: targets and passes
  assets/jjk/shaders/post/<shader>.fsh       GLSL 330 fragment shaders with std140 uniform blocks

1.20.1 outputs (generated, never hand-edit):
  assets/jjk/shaders/post/<effect>.json              the post chain (old "targets"/"passes" format)
  assets/minecraft/shaders/program/jjk_<shader>.json the program: vanilla blit vertex shader, our fragment shader
  assets/minecraft/shaders/program/jjk_<shader>.fsh  GLSL 150, plain uniforms

The rules:
  * a pass's "In" input is its intarget (DiffuseSampler); every other input is an auxtarget named <name>Sampler;
    "use_depth_buffer" reads the target's depth ("<target>:depth").
  * "minecraft:entity_outline" (the glowing silhouettes) becomes the chain's own "figures" target, which
    client/fx/PostFx fills with the silhouettes each frame. Passes that write back to it are dropped: the 1.20.1 chain
    runs after the outline is already on screen and paints over it.
  * Depth is not reversed on 1.20.1: distance in blocks is close to 0.05 / (1 - depth), not 0.05 / depth.

Run from the repository root: python3 tools/port_post_effects_1201.py
"""
import json
import os
import re

ROOT = 'src/main/resources/assets'
SRC_EFFECTS = f'{ROOT}/jjk/post_effect'
SRC_SHADERS = f'{ROOT}/jjk/shaders/post'
OUT_CHAINS = f'{ROOT}/jjk/shaders/post'
OUT_PROGRAMS = f'{ROOT}/minecraft/shaders/program'

GLSL_SIZE = {'float': 1, 'vec2': 2, 'vec3': 3, 'vec4': 4}


def parse_shader(name):
    """Returns (body converted to GLSL 150, {uniform: count}, [aux sampler names in declaration order])."""
    src = open(f'{SRC_SHADERS}/{name}.fsh').read()
    uniforms = {}
    samplers = re.findall(r'uniform\s+sampler2D\s+(\w+)\s*;', src)
    aux = [s for s in samplers if s != 'InSampler']

    def block(m):
        block_name, members = m.group(1), m.group(2)
        out = []
        for typ, var in re.findall(r'(float|vec2|vec3|vec4)\s+(\w+)\s*;', members):
            if block_name == 'SamplerInfo':
                continue  # sizes come from vanilla: OutSize, InSize, AuxSize<i>
            uniforms[var] = GLSL_SIZE[typ]
            out.append(f'uniform {typ} {var};')
        return '\n'.join(out)

    body = re.sub(r'layout\s*\(\s*std140\s*\)\s*uniform\s+(\w+)\s*\{([^}]*)\};', block, src)
    body = re.sub(r'#version\s+\d+.*\n', '', body)
    body = re.sub(r'#extension[^\n]*\n', '', body)
    body = re.sub(r'layout\s*\(\s*location\s*=\s*\d+\s*\)\s*', '', body)
    body = body.replace('uniform sampler2D InSampler;', 'uniform sampler2D DiffuseSampler;')
    body = re.sub(r'\bInSampler\b', 'DiffuseSampler', body)
    body = body.replace('0.05 / max(1e-6, d)', '0.05 / max(1e-6, 1.0 - d)')
    body = body.replace('Reversed depth (1 at the near plane, 0 at infinity): distance in blocks is close to 0.05 / depth.',
                        'Depth 0 at the near plane, 1 at infinity: distance in blocks is close to 0.05 / (1 - depth).')
    header = ['#version 150', '', 'uniform vec2 OutSize;', 'uniform vec2 InSize;']
    for i, s in enumerate(aux):
        size = s[:-len('Sampler')] + 'Size'
        header.append(f'uniform vec2 AuxSize{i};')
        header.append(f'#define {size} AuxSize{i}')
    return '\n'.join(header) + '\n' + body.lstrip('\n'), uniforms, aux


def uniform_values(pass_json):
    vals = {}
    for block in pass_json.get('uniforms', {}).values():
        for u in block:
            v = u['value']
            vals[u['name']] = v if isinstance(v, list) else [v]
    return vals


def program_name(fragment):
    ns, path = fragment.split(':')
    if fragment == 'minecraft:post/blit':
        return 'blit'
    return 'jjk_' + path.split('/')[-1]


def write_program(shader, uniforms, aux, defaults):
    prog = {
        'blend': {'func': 'add', 'srcrgb': 'one', 'dstrgb': 'zero'},
        'vertex': 'blit',
        'fragment': f'jjk_{shader}',
        'attributes': ['Position'],
        'samplers': [{'name': 'DiffuseSampler'}] + [{'name': a} for a in aux],
        'uniforms': [
            {'name': 'ProjMat', 'type': 'matrix4x4', 'count': 16,
             'values': [1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0]},
            {'name': 'OutSize', 'type': 'float', 'count': 2, 'values': [1.0, 1.0]},
            {'name': 'InSize', 'type': 'float', 'count': 2, 'values': [1.0, 1.0]},
        ] + [{'name': f'AuxSize{i}', 'type': 'float', 'count': 2, 'values': [1.0, 1.0]} for i in range(len(aux))]
          + [{'name': n, 'type': 'float', 'count': c, 'values': [float(x) for x in defaults.get(n, [0.0] * c)]}
             for n, c in uniforms.items()],
    }
    with open(f'{OUT_PROGRAMS}/jjk_{shader}.json', 'w') as f:
        json.dump(prog, f, indent=2)
        f.write('\n')


def target(name):
    return 'figures' if name == 'minecraft:entity_outline' else name


def main():
    os.makedirs(OUT_PROGRAMS, exist_ok=True)
    shaders = {}
    for fn in sorted(os.listdir(SRC_EFFECTS)):
        effect = json.load(open(f'{SRC_EFFECTS}/{fn}'))
        targets = list(effect.get('targets', {}).keys())
        passes = []
        for p in effect['passes']:
            if p['output'] == 'minecraft:entity_outline':
                continue
            inputs = p['inputs']
            main_in = next((i for i in inputs if i['sampler_name'] == 'In'), inputs[0])
            out = {'name': program_name(p['fragment_shader']), 'intarget': target(main_in['target']),
                   'outtarget': target(p['output'])}
            aux = []
            for i in inputs:
                if i is main_in:
                    continue
                if i['target'] == 'minecraft:entity_outline' and 'figures' not in targets:
                    targets.append('figures')
                tid = target(i['target']) + (':depth' if i.get('use_depth_buffer') else '')
                a = {'name': i['sampler_name'] + 'Sampler', 'id': tid}
                if i.get('bilinear'):
                    a['bilinear'] = True
                aux.append(a)
            if aux:
                out['auxtargets'] = aux
            vals = uniform_values(p)
            if vals:
                out['uniforms'] = [{'name': n, 'values': [float(x) for x in v]} for n, v in vals.items()]
            passes.append(out)
            frag = p['fragment_shader']
            if frag.startswith('jjk:'):
                shaders.setdefault(frag.split('/')[-1], vals)
        name = fn[:-len('.json')]
        with open(f'{OUT_CHAINS}/{name}.json', 'w') as f:
            json.dump({'targets': targets, 'passes': passes}, f, indent=2)
            f.write('\n')
        print('chain', name)
    for shader, defaults in sorted(shaders.items()):
        body, uniforms, aux = parse_shader(shader)
        with open(f'{OUT_PROGRAMS}/jjk_{shader}.fsh', 'w') as f:
            f.write(body)
        write_program(shader, uniforms, aux, defaults)
        print('program', shader, 'aux', aux, 'uniforms', list(uniforms))


if __name__ == '__main__':
    main()
