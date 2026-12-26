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
