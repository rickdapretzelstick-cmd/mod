#!/usr/bin/env python3
"""The post effects of a first death's dark (client/firstdeath/FirstDeathClient): twelve strengths, for the player's own eyes
(near) and for the scene's cameras, which stand further off (far)."""
import json
import os

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/jjk/post_effect')
QUAD = 'minecraft:core/screenquad'
main = {'sampler_name': 'In', 'target': 'minecraft:main'}
depth = {'sampler_name': 'Depth', 'target': 'minecraft:main', 'use_depth_buffer': True}
for view, near, over in (('near', 3.6, 4.0), ('far', 8.0, 7.0)):
    for level in range(1, 13):
        passes = [{'vertex_shader': QUAD, 'fragment_shader': 'jjk:post/first_death', 'inputs': [main, depth], 'output': 'swap',
                   'uniforms': {'StillConfig': [{'name': 'Params', 'type': 'vec4', 'value': [round(level / 12, 4), near, over, 0.0]}]}},
                  {'vertex_shader': QUAD, 'fragment_shader': 'minecraft:post/blit', 'inputs': [{'sampler_name': 'In', 'target': 'swap'}],
                   'output': 'minecraft:main', 'uniforms': {'BlitConfig': [{'name': 'ColorModulate', 'type': 'vec4', 'value': [1.0] * 4}]}}]
        with open(os.path.join(OUT, f'first_death_{view}_{level}.json'), 'w') as f:
            json.dump({'targets': {'swap': {}}, 'passes': passes}, f, indent=2)
            f.write('\n')

# Never Again (client/render/NeverStill): only she and her sword keep their colour. From her own eyes, over the finished
# picture (what is right by her: her hands); from outside, in the outline pass, where her figure is in the silhouette buffer.
def blit(to, k=1.0):
    return {'vertex_shader': QUAD, 'fragment_shader': 'minecraft:post/blit', 'inputs': [{'sampler_name': 'In', 'target': 'swap'}], 'output': to,
            'uniforms': {'BlitConfig': [{'name': 'ColorModulate', 'type': 'vec4', 'value': [k] * 4}]}}


mask = {'sampler_name': 'Mask', 'target': 'minecraft:entity_outline'}
for view, near, over in (('fp', 6.0, 9.0), ('mask', 6.0, 9.0)):
    for level in range(1, 13):
        passes = [{'vertex_shader': QUAD, 'fragment_shader': 'jjk:post/never' if view == 'mask' else 'jjk:post/never_eyes',
                   'inputs': [main, depth, mask] if view == 'mask' else [main, depth], 'output': 'swap',
                   'uniforms': {'StillConfig': [{'name': 'Params', 'type': 'vec4', 'value': [round(level / 12, 4), near, over, 0.0]}]}}, blit('minecraft:main')]
        if view == 'mask':
            passes.append(blit('minecraft:entity_outline', 0.0))
        with open(os.path.join(OUT, f'never_{view}_{level}.json'), 'w') as f:
            json.dump({'targets': {'swap': {}}, 'passes': passes}, f, indent=2)
            f.write('\n')
