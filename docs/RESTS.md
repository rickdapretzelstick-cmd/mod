# What rests in the Hush, and who may take it

None of the six items is handed over at the end of a scene any more. Each rests on a pedestal in a small broken place of its own in the Hush, and has to be
pulled out. Nothing guards it: it does that itself. The scene it used to end is what one remembers the moment it comes free; where that plays is a long
way out, and nobody is led there.

| | Where it rests | What has hold of it | Its energy |
|---|---|---|---|
| Yuji's finger | the Sealed Shrine | paper and cord, five wrappings of it | crimson |
| Gojo's blindfold | the Unfallen Dome | three cubes of light, one in the other | its fighter's colour, as for all that follow |
| Yuta's ring | the Roadside Vow | three fingers out of the stone | |
| Hakari's ticket | the Gate of Odds | three steel jaws; for each that opens there is another seven | |
| Ryu's comb | the Cold Counter | what boiled over and burnt on, still hot | |
| Miwa's sword | the Cut Grove | the rock, and a cord tied three times round it | |

## Pulling it
One holds the use key on the pedestal, and holds on.
- It takes one's hearts. One's own heart gets louder, the dark closes in (the same for all of them: cubes, in from every side, their edge in the colour of the thing), the colours come back into the world, and the energy in the thing burns up round it: see-through cubes in
  its own colour (`client/render/Veil.java`). Nothing happens to the arms.
- **Let go with two hearts or less left:** it has marked one. That one sees a moment of the scene. It sits a little
  higher from then on, with one thing less that has hold of it. The pedestal is cold until the next day (`sanctums.markRestMinutes`: so many minutes instead; 0: not at all).
- **Let go sooner:** it cost that much, and was for nothing. **Hold on too long:** dead of it, and one mark poorer. Nobody becomes a fighter by that death.
- **With three marks** the fourth pull brings it out, and leaves half a heart. Then the scene; then they are back at the pedestal with it in their hand.

Nobody gets through this by knowing the trick: it never takes at the same pace for long, nor twice the same way. One's hearts are there the whole time, three times their size and in
front of everything else, the dark too: one sees them go, and the one that goes next throbs. What one has lost is kept apart from one's health until one lets go, so armour, apples, totems and healing
have no part in it; it takes a share of the whole bar, so more hearts are no help either; and nobody starts hurt.

Marks are each player's own, last through death, and can be seen on the thing itself: for whoever has three, nothing has hold of it any more. There is one of each in a world: whoever is first has it. Lost, it is back on its pedestal.

## How it is made
- `rest/Rest.java`: which there are, and what is said. `rest/Pulls.java`: the rules, all on the server. `rest/Mark.java`: what a player has. `rest/RestPayload.java`: who is told what.
- `client/sanctum/RestClient.java`: hands, hearts, dark, what is remembered; `client/sanctum/RestLook.java`: what of that is each one's own.
- `tools/gen_rests.py` (Yuji's) and `tools/gen_rest_places.py` (the other five): the places, and the pedestals. `tools/gen_rest_anims.py`: what the body does.
- `tools/item_models.py`: the items themselves. A picture in a slot, a thing in the hand, on the pedestal and in the scenes. They are Minecraft's: cubes a
  pixel large and a handful of flat colours; from the show they have their shape and their colours. No finer than that.
- `hush/HushPlaces.java` puts a place and its scene's place into the Hush; `hush/StarCall.remember` is the way there and back.

To look at one: `/jjk place finger_rest` (`blindfold_`, `ring_`, `ticket_`, `comb_`, `sword_`); `/jjk marks finger_rest 3` (that many marks, and warm).
