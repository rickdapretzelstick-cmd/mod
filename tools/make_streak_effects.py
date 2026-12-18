#!/usr/bin/env python3
"""Writes the motion-blur screen streak post effects (assets/jjk/post_effect/motion_streak_*.json).

Each is one pass of shaders/post/motion_streak.fsh with its own static parameters: three directions (zoom, horizontal,
vertical), each in a strong first beat (_a) and a fading second beat (_b). client/render/MotionBlur picks one per frame.
"""
import json
import os

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "src/main/resources/assets/jjk/post_effect")

MODES = {"zoom": 0.0, "h": 1.0, "v": 2.0}
# beat -> (strength at the screen edge, inner radius kept sharp)
BEATS = {"a": (0.06, 0.16), "b": (0.03, 0.22)}


def effect(mode, strength, inner):
    return {
        "targets": {"swap": {}},
        "passes": [
            {
                "vertex_shader": "minecraft:core/screenquad",
                "fragment_shader": "jjk:post/motion_streak",
                "inputs": [{"sampler_name": "In", "target": "minecraft:main", "bilinear": True}],
                "output": "swap",
                "uniforms": {"StreakConfig": [{"name": "Params", "type": "vec4", "value": [mode, strength, inner, 0.0]}]},
            },
            {
                "vertex_shader": "minecraft:core/screenquad",
                "fragment_shader": "minecraft:post/blit",
                "inputs": [{"sampler_name": "In", "target": "swap"}],
                "uniforms": {"BlitConfig": [{"name": "ColorModulate", "type": "vec4", "value": [1.0, 1.0, 1.0, 1.0]}]},
                "output": "minecraft:main",
            },
        ],
    }


def main():
    for name, mode in MODES.items():
        for beat, (strength, inner) in BEATS.items():
            path = os.path.join(OUT, f"motion_streak_{name}_{beat}.json")
            with open(path, "w") as fh:
                json.dump(effect(mode, strength, inner), fh, indent=2)
                fh.write("\n")
            print(path)


if __name__ == "__main__":
    main()
