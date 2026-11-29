# Gojo's item grab: how to make it cinematic

The ask: Lapse Blue's pull (Vanilla mode, hold G) should feel like the Force. You see your own arm reach out and pull;
the item comes flying over; it hangs in front of your face, spinning and bobbing the way a dropped item does; your arm
sweeps across and snatches it; your fist carries it down to your pocket. This is the plan, written before the code.

## What "cool" means here

1. **You see it in first person.** The whole sequence is drawn on your own arm, from your own eyes. Third person and
   other players get a body pose, but the first-person view is the point.
2. **The item is the real item.** The dropped item entity itself flies in and hangs there (with its natural spin and
   bob, untouched), so it looks exactly like the thing you're picking up. Only after the snatch does the client draw a
   copy of it in your fist.
3. **The hand meets the item exactly.** Hands are drawn with their own 70° field of view, the world with yours. The
   grab target is the hovering item's real position, converted into hand space with the same field-of-view factor the
   rifle uses for its muzzle, so the fist closes on the item, not near it.
4. **Timed by the server, felt on the client.** The server decides when each item arrives, hovers and is taken (and
   puts it in the inventory at the moment of the snatch); the client only animates. Nothing can be duplicated or lost.
5. **One snatch per pull.** Everything that arrives hangs in a small cluster in front of you, and one sweep takes the
   lot. A pull over a pile of drops stays one beat, not twenty.

## The sequence (ticks at 20 a second)

| Beat | Server | Your arm (first person) |
|---|---|---|
| Reach | G pressed: the pull starts | The arm rises from below the view and extends forward, palm out, with a slight strain tremble |
| Fly | Each loose item in range flies toward a point about 0.9 blocks in front of your eyes; gravity off, vanilla pickup off | Held out, trembling, following the items |
| Hover | An arrived item is held at its spot in the cluster (it follows your gaze), spinning and bobbing as it normally does | Held out, slightly lower, beside the items |
| Snatch (6 ticks) | When you let go of G (or 15 ticks after the last item arrives), the grab begins; at tick 6, contact: the items go into your inventory (leftovers drop at your feet) and their entities are removed, with the pickup sound | One cinematic swipe: the hand winds out wide to the right, then sweeps across the face to the left in an arc (with a whoosh), closing on the cluster as it passes, on the contact tick |
| Pocket (14 ticks) | Done; the pull is over | The swipe carries on past the cluster to the left with the items in the fist (a small copy of them, slightly shrinking), then swings down in an arc and round to your right hip and out of view, with a soft pocket sound; then your normal hands come back up |

Experience orbs still fly straight into you and creatures are still drawn in and stop short. Only items get the
cinematic.

## How it's built

- **Server (`GojoUtilities`)**: per-item state (flying, hovering, taken); item entities get `noGravity` and a never-pickup
  delay while held, both restored if the pull is cancelled (death, Combat Mode, running dry), so nothing is left
  floating. Contact gives the stacks to the inventory and discards the entities.
- **Network**: a new `GojoGrabPayload` (phase: reach / snatch / end, plus the snatched stacks for the fist), sent to the
  player doing it.
- **Client**: `GojoGrabClient` holds the phase and its start time; a mixin on the first-person hands renderer (like the
  rifle's) draws your main arm with the rifle's straight-arm helper and the item in the fist through the item model
  resolver. Other players see Gojo's Blue cast pose while he pulls.
- **Checks**: server gametests for the item flying in and hovering (not picked up by vanilla), the snatch putting it in
  the inventory exactly once, a full inventory dropping leftovers, and a cancelled pull releasing hovering items with
  gravity back on. A client recording of the whole sequence in first person, looked at frame by frame for the hand
  meeting the item, before it's called done.
