# What rests in the Hush, and who may take it

Yuji's finger isn't handed over at the end of a scene any more. It rests on a pedestal in **the Sealed Shrine**, a small broken place of its own in the
Hush, and it has to be pulled out. Nothing guards it: it does that itself. The scene it used to end (The Old Collection) is what one remembers the
moment it comes free; where that plays is a long way out, and nobody is led there. **Only Yuji's so far**: the other five are still walked into, as before.

## Pulling it
One holds the use key on the pedestal, and holds on.
- It takes one's hearts. One's own heart gets louder, the dark closes in, the colours come back into the world, Sukuna's marks climb the arm.
- **Let go with two hearts or less left:** it has marked one. That one looks at their hand, and sees a moment of that evening. The finger sits a little
  higher from then on, with one wrapping less. The pedestal is cold until the next day (`sanctums.markRestMinutes`: so many minutes instead; 0: not at all).
- **Let go sooner:** it cost that much, and was for nothing. **Hold on too long:** dead of it, and one mark poorer. Nobody becomes a fighter by that death.
- **With three marks** the fourth pull brings it out, and leaves half a heart. Then the scene; then they are back in the shrine with it in their hand.

Nobody gets through this by knowing the trick: it never takes at the same pace for long, nor twice the same way, and near the end the hearts themselves are in
the dark. What is left to go by is the heartbeat. What one has lost is kept apart from one's health until one lets go, so armour, apples, totems and healing
have no part in it; it takes a share of the whole bar, so more hearts are no help either; and nobody starts hurt.

Marks are each player's own, last through death, and can be seen on the arm. There is one finger in a world: whoever is first has it. Lost, it is back on its pedestal.

## How it is made
- `rest/Rest.java`: which there are. `rest/Pulls.java`: the rules, all on the server. `rest/Mark.java`: what a player has. `rest/RestPayload.java`: who is told what.
- `client/sanctum/RestClient.java`: hands, hearts, dark, what is remembered. `client/render/RestLayer.java`: the marks on the arm.
- `tools/gen_rests.py`: the shrine, the pedestal, the finger, the marks. `tools/gen_rest_anims.py`: what the body does.
- `hush/HushPlaces.java` puts the shrine and the scene's place into the Hush; `hush/StarCall.remember` is the way there and back.

To look at it: `/jjk place finger_rest`; `/jjk marks finger_rest 3` (that many marks, and warm).

## The others, if this one is good
Another needs a line in `Rest`, a template, what it does to the hand, and three moments of its scene. What would wait there: Yuta's ring that wants to be worn,
Gojo's blindfold that takes one's sight, Hakari's ticket, Ryu's comb, Miwa's sword.
