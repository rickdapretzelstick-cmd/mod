# Rika carries blocks: plan

The ask: Rika can pick up any block except bedrock, chests and other "things" included, and they still work while
they're in her arms. This is the plan, written before the code.

## How it plays

Yuta, in Vanilla Minecraft mode (the utility kit, like Gojo's), with the same two keys:

| Key | What happens |
|---|---|
| **R (Special): Rika, lift / set down** | Look at a block up to 24 blocks away and press R. Rika manifests if she isn't out. The block tears out of the world and flies into her arms; she holds it in front of her chest at your side. Press R again, looking at a spot, and it flies from her arms into that spot. |
| **G (Awakening): use what she holds** | Opens the block in her arms as if you'd clicked it: a chest's inventory, a crafting table's grid, a furnace's slots, your ender chest, and so on. |

What she can lift: anything you could break, the hardest blocks included (obsidian, reinforced deepslate, ancient
debris). What she can't:

- unbreakable blocks: bedrock, barriers, end portal frames, command and structure blocks, portals, light blocks;
- air, fluids and fire;
- moving pistons, and a piston while it's extended;
- anything spawn protection or another mod forbids you to break (the normal block-break check runs first).

**Blocks in two parts come as one.** Doors, beds, tall flowers and grass, and double chests are lifted whole, both
halves together, and put down whole.

**Facing follows you.** A block put down is turned by however far you've turned since she lifted it. Lift a chest
facing you, turn round, put it down, and it still faces you.

## "Still works in her arms"

The block's real data goes with it: a chest keeps its items, a sign its text, a shulker box its contents, a banner its
pattern, a spawner its mob. She holds a live copy of it, and G opens it:

- **Storage** (chest, trapped chest, barrel, shulker box, dispenser, dropper, hopper, crafter, and any other
  container): its inventory, with the menu it normally has.
- **Ender chest:** your own ender chest inventory.
- **Workstations** (crafting table, anvil, stonecutter, loom, grindstone, cartography table, smithing table,
  enchanting table): their normal menus. Anything left in a grid comes back to you when you close it, as normal.
- **Furnaces and the brewing stand:** their slots, to load or take out. They **pause** while carried (they can't burn
  without being in the world) and carry on when set down.
- Anything else (a sign, a jukebox, a bell) has no menu: G just shows what she's holding.

The menu stays open only while she holds the block and you're near her. Set it down and the menu closes, and nothing is
duplicated: the block in her arms is the only copy until it's back in the world.

## Nothing is ever lost

- **She drops it safely** if she can't keep holding it: you die, log out or change character, switch to Combat Mode,
  dismiss her, or the server stops. She sets it down at the nearest free spot by you. If there's nowhere to put it, it
  drops as its item with its contents (a full shulker box stays full).
- **Lifting doesn't spill or break anything.** A chest's contents are taken with it, not spilled; neighbours aren't
  updated mid-lift.
- **Putting it down needs room.** It needs empty or replaceable space for every part (grass, snow, water count as
  room), and nobody standing in it. If there's no room, she keeps holding it, with a "no room" sound.

## How it looks

1. **Lift:** Rika turns to the block. Black smoke bursts where it was, and the block flies in an arc into her arms over
   about half a second.
2. **Carry:** Rika holds it cradled in front of her chest with both arms (a new looping `rika_carry` pose). The block
   is drawn at her hands, and it follows her as she floats at your side.
3. **Set down:** the block flies from her arms in an arc to its spot, smoke bursts, and it's placed with its normal
   placing sound.

## How it's built

- **Server (`yuta/RikaCarry.java`)**
  - Per-player carry state: the parts (state plus block-entity data, relative offsets), the yaw at lift, and the live
    block entity.
  - It registers Yuta's two utilities.
  - It checks the lift and place rules, does the safe removal (data copied, container emptied first, then the block
    removed without side effects) and placement (the `BlockSnapshots` path).
  - It drops the block safely on every way out, and builds the menus: the container wrapper or the workstation menu,
    whose validity is "she still holds it".
- **Rika (`RikaEntity`):** synced carried state (the block, its second part and where that part sits) and the
  animation (where it flew from or to, and when).
- **Client:** RikaRenderer draws the carried block at her hands (lerped along the arc while lifting or setting down)
  and plays `rika_carry` while she holds something.
- **Pose:** `tools/rika_carry_anim.py` writes `animations/rika/rika_carry.json` (a generated asset, from its script).

**Checks:**

- Server gametests:
  - lifting a chest keeps its items and leaves air with nothing dropped;
  - putting it down restores it with its items;
  - bedrock and barriers refused;
  - a door and a double chest lifted whole and put down whole;
  - no room keeps it held;
  - dismissing Rika, or switching to Combat Mode, sets it down;
  - opening the held chest's menu and moving an item changes what she holds, and the change is still there after
    it's put down.
- A client recording: Rika lifting a chest, carrying it, and putting it down, looked at frame by frame.
