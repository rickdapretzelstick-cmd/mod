# Prompt: make voxel Rika move like something alive

Rework every animation of voxel Rika in this mod (idles, smash, downslam, haymaker, launch, throw, slam, barrage, beam, summon).
The poses are good. What happens between them is not.

## What is bad now
1. **She stops dead at every pose.** Each segment eases in and out, so her speed falls to zero at every key: pose, stop, pose, stop.
2. **Everything arrives together.** Hips, chest, shoulder, elbow and fist are within about 60 ms of each other. Nothing leads, nothing is dragged.
3. **No follow-through.** Head, jaw, wrists, fingers, hair, tail and the arm she isn't using stop when the body stops.
4. **Blows weigh nothing.** No stretch on the way in, no squash when they land, no recoil. Her fist is simply there, then not there.
5. **Holds are frozen.** A held pose is a photograph.
6. **The idle is small and even.** Both arms swing in step, by little, on one steady wave.
7. **Her loose parts only follow the clip.** They should answer to how hard the body under them was thrown.
8. **Her hair weighs nothing.** The long strands stay wherever the model was built, so when she tips over or flies they float. They have to hang: gravity pulls each joint down, moving swings it, her own head stops it, and it comes to rest (`RikaHair`).

## How to fix it
1. **Flow through poses.** One smooth curve through all keys, speed carried across each. Only a blow is stopped, and by what it hits.
2. **Break the joints one after another.** Hips, spine, chest, shoulder, elbow, wrist, fingers, spread over 100 ms or more. Close that up just before contact so the whole body is in the hit.
3. **Hang the loose parts on springs.** Head, jaw, wrists, fingers, free arm, hair and tail lag when their parent turns and swing past when it stops, later and wider toward the tip.
4. **Stretch and squash.** A fast forearm draws out up to a fifth longer. On contact she gives by 8%, then rebounds and settles.
5. **Moving holds.** A held pose drifts on the way it was already going, and shakes under strain.
6. **A bigger, uneven idle.** One wave from the hips through spine, neck and jaw, out along arms and tail. Weight rolls side to side at half that speed. Her arms never keep time with each other.
7. **Blend in and out** from wherever the idle has her, never through a stiff rest pose.

## What must not change
- Hit times on the server, and where the fist is at each of them: a move that looks better and misses is broken.
- Whoever she holds stays in her fist, and the beam leaves her mouth where the server fires it.
- No hand through her own body or the floor. Every clip starts and ends at rest.

## How to judge it
Film each move at 60 fps, full speed and slowed, and go through it frame by frame:
- Cover the face and hands. Can you still tell where the force comes from?
- At any frame outside a blow, is something still moving?
- At the blow, does the whole body land, then give?
- Do the tail and hair finish after everything else?
