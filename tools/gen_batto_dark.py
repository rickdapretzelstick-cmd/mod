#!/usr/bin/env python3
"""The post effects of Batto Circle's darkness (client/render/BattoDark): one that marks whatever moves in the picture, and the
dark itself at four strengths, for each camera (first person keeps her own hands)."""
import json
import os

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/jjk/post_effect')
QUAD = 'minecraft:core/screenquad'


def blit(to, k=1.0):
    return {'vertex_shader': QUAD, 'fragment_shader': 'minecraft:post/blit', 'inputs': [{'sampler_name': 'In', 'target': 'swap'}], 'output': to,
            'uniforms': {'BlitConfig': [{'name': 'ColorModulate', 'type': 'vec4', 'value': [k] * 4}]}}


def write(name, passes):
    with open(os.path.join(OUT, name + '.json'), 'w') as f:
        json.dump({'targets': {'swap': {}}, 'passes': passes}, f, indent=2)
        f.write('\n')


main = {'sampler_name': 'In', 'target': 'minecraft:main'}
depth = {'sampler_name': 'Depth', 'target': 'minecraft:main', 'use_depth_buffer': True}
write('batto_mark', [{'vertex_shader': QUAD, 'fragment_shader': 'jjk:post/batto_mark', 'output': 'swap',
                      'inputs': [main, {'sampler_name': 'Mask', 'target': 'minecraft:entity_outline'}]}, blit('minecraft:main'), blit('minecraft:entity_outline', 0.0)])
for view, hands in (('fp', 1.0), ('tp', 0.0)):
    for level in range(1, 5):
        write(f'batto_dark_{view}_{level}', [{'vertex_shader': QUAD, 'fragment_shader': 'jjk:post/batto_dark', 'inputs': [main, depth], 'output': 'swap',
              'uniforms': {'DarkConfig': [{'name': 'Params', 'type': 'vec4', 'value': [level / 4, hands, 0.0, 0.0]}]}}, blit('minecraft:main')])
