"""Writes Kasumi Miwa's (New Shadow Style) animation clips. Run: python3 tools/gen_miwa_anims.py

Clips follow docs/ANIMATION.md: keys at milliseconds, bone rotations in degrees [x, y, z] (rightArm x -90 = arm straight
out in front; thigh x negative = leg forward; shin x positive = knee bent), root pos in pixels [right, up, forward].
Timings follow her moves' ticks (1 tick = 50 ms) so a cut lands on the frame it lands in the code
(docs/MIWA_KIT_PROMPT.md). Her style is iaido: a low, bladed stance with the right hand on the hilt and the left holding
the sheath at her hip; every draw explodes out of stillness and stops dead. Her M1s reuse Yuta's katana clips.
"""
import json
import os

OUT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'assets', 'jjk', 'animations', 'miwa')
os.makedirs(OUT, exist_ok=True)


def merge(*poses):
    out = {}
    for p in poses:
        for k, v in p.items():
            out[k] = dict(out.get(k, {}), **v)
    return out


NEUTRAL = {
    "head": {"rot": [0, 0, 0]}, "chest": {"rot": [0, 0, 0]}, "hips": {"rot": [0, 0, 0]},
    "rightArm": {"rot": [0, 0, 6]}, "rightForearm": {"rot": [0, 0, 0]}, "rightHand": {"rot": [0, 0, 0]},
    "leftArm": {"rot": [0, 0, -6]}, "leftForearm": {"rot": [0, 0, 0]}, "leftHand": {"rot": [0, 0, 0]},
    "rightThigh": {"rot": [0, 0, 2]}, "rightShin": {"rot": [0, 0, 0]},
    "leftThigh": {"rot": [0, 0, -2]}, "leftShin": {"rot": [0, 0, 0]},
    "root": {"pos": [0, 0, 0]},
}

# Ready after a cut: upright, the blade low at her right side.
READY = merge(NEUTRAL, {
    "chest": {"rot": [4, -6, 0]}, "hips": {"rot": [2, -4, 0]},
    "rightArm": {"rot": [-30, -10, 18]}, "rightForearm": {"rot": [-20, 0, 0]},
    "leftArm": {"rot": [-14, 10, -10]}, "leftForearm": {"rot": [-40, 0, 0]},
    "rightThigh": {"rot": [-10, 0, 4]}, "rightShin": {"rot": [12, 0, 0]},
    "leftThigh": {"rot": [10, 0, -4]}, "leftShin": {"rot": [10, 0, 0]},
    "root": {"pos": [0, -1, 0]},
})


def stance(breath=0.0, depth=1.0):
    """The iai stance: low and bladed, right foot forward, right hand across on the hilt, left hand on the sheath."""
    return {
        "head": {"rot": [-8 - 2 * breath, -22, 0]},
        "chest": {"rot": [16 + 2 * breath, 24, 0]},
        "hips": {"rot": [8, 20, 0]},
        "rightArm": {"rot": [-52 - breath, 28, -6]}, "rightForearm": {"rot": [-46, 0, 0]}, "rightHand": {"rot": [22, 0, 0]},
        "leftArm": {"rot": [-24, 8, -12]}, "leftForearm": {"rot": [-58, 0, 0]}, "leftHand": {"rot": [10, 0, 0]},
        "rightThigh": {"rot": [-38 * depth, -8, 6]}, "rightShin": {"rot": [44 * depth, 0, 0]},
        "leftThigh": {"rot": [26 * depth, 6, -8]}, "leftShin": {"rot": [40 * depth, 0, 0]},
        "root": {"pos": [0, -3.5 * depth - 0.4 * breath, 0]},
    }


def drawn(depth=1.0, twist=1.0):
    """The draw's end: the blade swept out level to her right, the body turned into it, the left hand pulling the
    sheath back."""
    return {
        "head": {"rot": [-4, 10 * twist, 0]},
        "chest": {"rot": [10, -34 * twist, 0]},
        "hips": {"rot": [6, -16 * twist, 0]},
        "rightArm": {"rot": [-92, -62 * twist, 0]}, "rightForearm": {"rot": [-6, 0, 0]}, "rightHand": {"rot": [78, 0, 0]},
        "leftArm": {"rot": [14, 18, -18]}, "leftForearm": {"rot": [-34, 0, 0]}, "leftHand": {"rot": [0, 0, 0]},
        "rightThigh": {"rot": [-44 * depth, -10, 6]}, "rightShin": {"rot": [40 * depth, 0, 0]},
        "leftThigh": {"rot": [32 * depth, 8, -8]}, "leftShin": {"rot": [36 * depth, 0, 0]},
        "root": {"pos": [0, -4 * depth, 2.5 * depth]},
    }


def clip(name, duration, keys, hold=False, priority="SPECIAL", blend_in=40, blend_out=140, loop=None, tremble=None):
    data = {"name": name, "duration": duration, "blendIn": blend_in, "blendOut": blend_out, "priority": priority}
    if hold:
        data["hold"] = True
    if loop:
        data["loop"] = True
        data["loopStart"], data["loopEnd"] = loop
    if tremble:
        data["tremble"] = tremble
    data["authored"] = "tools/gen_miwa_anims.py"
    data["keys"] = [dict({"t": t, "bones": b}, **({"ease": e} if e else {})) for t, e, b in keys]
    with open(os.path.join(OUT, name + '.json'), 'w') as f:
        json.dump(data, f, indent=1)


# 2 · the stance: dropping in (150 ms), then breathing in place while she holds it.
clip("miwa_stance", 1650, [
    (0, None, READY),
    (150, "EASE_OUT", stance()),
    (650, "EASE_IN_OUT", stance(1.0)),
    (1150, "EASE_IN_OUT", stance()),
    (1650, "EASE_IN_OUT", stance(1.0)),
], loop=(650, 1650), blend_in=60, tremble=0.12)

# The release: out of stillness in 60 ms (the cut lands as the clip starts), held, then back up.
clip("miwa_draw", 650, [
    (0, None, stance()),
    (60, "EASE_OUT", drawn()),
    (260, "EASE_OUT", merge(drawn(), {"rightArm": {"rot": [-88, -66, 0]}})),
    (650, "EASE_IN_OUT", READY),
], blend_in=0)

# The Perfect Draw: deeper, further round, and a long still hold on the follow-through.
clip("miwa_perfect_draw", 1000, [
    (0, None, stance(depth=1.15)),
    (40, "EASE_OUT", drawn(depth=1.25, twist=1.3)),
    (480, "LINEAR", merge(drawn(depth=1.25, twist=1.3), {"head": {"rot": [-6, 14, 0]}})),
    (1000, "EASE_IN_OUT", READY),
], blend_in=0)

# R in the stance: the parry window, the blade an inch out of the sheath, then the catch.
clip("miwa_parry_ready", 350, [
    (0, None, stance()),
    (80, "EASE_OUT", merge(stance(), {"rightArm": {"rot": [-66, 18, -4]}, "rightForearm": {"rot": [-30, 0, 0]}})),
    (350, "LINEAR", merge(stance(), {"rightArm": {"rot": [-68, 18, -4]}, "rightForearm": {"rot": [-30, 0, 0]}})),
], hold=True, blend_in=0)
clip("miwa_parry", 500, [
    (0, None, merge(stance(), {"rightArm": {"rot": [-68, 18, -4]}})),
    (50, "EASE_OUT", merge(stance(0, 0.8), {
        "chest": {"rot": [6, 10, 0]},
        "rightArm": {"rot": [-128, -14, 4]}, "rightForearm": {"rot": [-20, 0, 0]}, "rightHand": {"rot": [56, 0, 0]},
        "leftArm": {"rot": [-60, 22, -10]}, "leftForearm": {"rot": [-30, 0, 0]},
        "root": {"pos": [0, -2.5, -1]}})),
    (220, "EASE_OUT", merge(stance(0, 0.8), {"rightArm": {"rot": [-120, -18, 4]}, "rightForearm": {"rot": [-18, 0, 0]}})),
    (500, "EASE_IN_OUT", READY),
], blend_in=0)

# 1 · Rising Draw: the draw turned upward, the body rising with it into the leap.
clip("miwa_rising_draw", 650, [
    (0, None, stance()),
    (100, "EASE_OUT", {
        "head": {"rot": [-24, 0, 0]}, "chest": {"rot": [-14, -10, 0]}, "hips": {"rot": [-4, -6, 0]},
        "rightArm": {"rot": [-172, -12, 8]}, "rightForearm": {"rot": [-4, 0, 0]}, "rightHand": {"rot": [80, 0, 0]},
        "leftArm": {"rot": [10, 12, -22]}, "leftForearm": {"rot": [-30, 0, 0]},
        "rightThigh": {"rot": [-30, 0, 4]}, "rightShin": {"rot": [20, 0, 0]},
        "leftThigh": {"rot": [20, 0, -4]}, "leftShin": {"rot": [50, 0, 0]},
        "root": {"pos": [0, 1.5, 1]}}),
    (300, "EASE_OUT", {
        "rightArm": {"rot": [-150, -20, 10]}, "leftThigh": {"rot": [-10, 0, -4]}, "leftShin": {"rot": [70, 0, 0]},
        "rightThigh": {"rot": [-50, 0, 4]}, "rightShin": {"rot": [60, 0, 0]}}),
    (650, "EASE_IN_OUT", READY),
], blend_in=0)

# 1 · the scabbard thrown: a sidearm flick of the left hand (the sword comes out of it).
clip("miwa_scabbard_throw", 550, [
    (0, None, READY),
    (100, "EASE_IN", merge(READY, {
        "chest": {"rot": [6, 34, 0]}, "hips": {"rot": [4, 20, 0]},
        "leftArm": {"rot": [-30, 60, -70]}, "leftForearm": {"rot": [-50, 0, 0]}})),
    (180, "EASE_OUT", merge(READY, {
        "chest": {"rot": [8, -24, 0]}, "hips": {"rot": [4, -12, 0]},
        "leftArm": {"rot": [-92, -40, 0]}, "leftForearm": {"rot": [-4, 0, 0]}, "leftHand": {"rot": [-20, 0, 0]},
        "root": {"pos": [0, -1.5, 1.5]}})),
    (550, "EASE_IN_OUT", READY),
])

# 3 · Passing Cut: a crouch, then (at 100 ms) the follow-through after blasting past, held while the cut catches up.
clip("miwa_passing_cut", 800, [
    (0, None, stance(depth=1.1)),
    (80, "EASE_IN", merge(stance(depth=1.2), {"chest": {"rot": [26, 20, 0]}, "root": {"pos": [0, -4.5, 2]}})),
    (110, "EASE_OUT", {
        "head": {"rot": [-6, 30, 0]}, "chest": {"rot": [22, -40, 0]}, "hips": {"rot": [10, -24, 0]},
        "rightArm": {"rot": [-60, -96, 20]}, "rightForearm": {"rot": [-4, 0, 0]}, "rightHand": {"rot": [52, 0, 0]},
        "leftArm": {"rot": [20, 10, -30]}, "leftForearm": {"rot": [-30, 0, 0]},
        "rightThigh": {"rot": [-56, -12, 8]}, "rightShin": {"rot": [56, 0, 0]},
        "leftThigh": {"rot": [40, 10, -10]}, "leftShin": {"rot": [30, 0, 0]},
        "root": {"pos": [0, -5, 3]}}),
    (420, "LINEAR", {"chest": {"rot": [20, -42, 0]}, "rightArm": {"rot": [-58, -98, 20]}, "root": {"pos": [0, -5, 3]}}),
    (800, "EASE_IN_OUT", READY),
], blend_in=0)


def thrust(out):
    """One thrust of the flurry: the arm driven straight at them (out=1) or drawn back (out=0)."""
    return {
        "chest": {"rot": [12, -18 * out + 8 * (1 - out), 0]},
        "hips": {"rot": [6, -10 * out + 4 * (1 - out), 0]},
        "rightArm": {"rot": [-92 + 22 * (1 - out), -8, 0]}, "rightForearm": {"rot": [-60 * (1 - out), 0, 0]},
        "rightHand": {"rot": [86 + 30 * (1 - out), 0, 0]},
        "leftArm": {"rot": [-30, 20, -12]}, "leftForearm": {"rot": [-60, 0, 0]},
        "rightThigh": {"rot": [-36, -6, 6]}, "rightShin": {"rot": [36, 0, 0]},
        "leftThigh": {"rot": [26, 6, -8]}, "leftShin": {"rot": [30, 0, 0]},
        "root": {"pos": [0, -3, 1.5 + 1.5 * out]},
    }


# 4 · Piercing Flurry: a thrust every 100 ms (the server's interval), looping until the bury and the kick.
clip("miwa_flurry", 300, [
    (0, None, stance()),
    (100, "EASE_IN", thrust(0)),
    (150, "EASE_OUT", thrust(1)),
    (200, "EASE_IN", thrust(0)),
    (250, "EASE_OUT", thrust(1)),
    (300, "EASE_IN", thrust(0)),
], loop=(100, 300), blend_in=0)

# The kick off the blade: the foot planted on their chest, the sword pulled free behind her.
clip("miwa_flurry_kick", 750, [
    (0, None, thrust(1)),
    (90, "EASE_OUT", {
        "head": {"rot": [6, 0, 0]}, "chest": {"rot": [-16, 0, 0]}, "hips": {"rot": [-12, 0, 0]},
        "rightArm": {"rot": [-36, -20, 40]}, "rightForearm": {"rot": [-20, 0, 0]},
        "leftArm": {"rot": [-50, 30, -30]}, "leftForearm": {"rot": [-40, 0, 0]},
        "rightThigh": {"rot": [-100, 0, 4]}, "rightShin": {"rot": [6, 0, 0]},
        "leftThigh": {"rot": [8, 0, -4]}, "leftShin": {"rot": [16, 0, 0]},
        "root": {"pos": [0, -1, -1]}}),
    (300, "EASE_OUT", merge(READY, {"rightArm": {"rot": [-40, -30, 30]}, "root": {"pos": [0, -1.5, -1]}})),
    (750, "EASE_IN_OUT", READY),
], blend_in=0)


def step(side):
    """Iai Step: a low, fast shift; the body leans into the step."""
    lean = {"left": (0, 0, -16), "right": (0, 0, 16), "back": (-14, 0, 0), "forward": (16, 0, 0)}[side]
    pose = merge(stance(0, 0.9), {
        "chest": {"rot": [16 + lean[0], 24, lean[2]]},
        "hips": {"rot": [8 + lean[0] * 0.5, 20, lean[2] * 0.6]},
        "root": {"pos": [0, -4, 0]},
    })
    return pose


for side in ("left", "right", "back", "forward"):
    clip("miwa_step_" + side, 400, [
        (0, None, READY),
        (60, "EASE_OUT", step(side)),
        (220, "EASE_OUT", step(side)),
        (400, "EASE_IN_OUT", READY),
    ], blend_in=20)

print('wrote', len(os.listdir(OUT)), 'clips to', os.path.normpath(OUT))
