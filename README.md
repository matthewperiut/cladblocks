# Clad Blocks

Framed blocks for Minecraft Beta 1.7.3. Craft a bare stick frame, right-click it with any block, and it
takes that block's look while keeping its own shape.

Built on [RetroAPI](https://github.com/matthewperiut/RetroAPI), and works with
[RetroDragon](https://github.com/matthewperiut/retrodragon).

## What it adds

Eight shapes, each available in every block in the game:

| Block | Notes |
| --- | --- |
| Clad Stairs | Four facings, upside down, and inner and outer corners |
| Clad Slab | Floor or ceiling; two make a whole block |
| Clad Vertical Slab | Half a block split down the middle; two make a whole block |
| Clad Wall | Drops its post in the middle of a straight run, as a modern wall does |
| Clad Fence | Vanilla's shape exactly, including its taller collision |
| Clad Trapdoor | Hangs from a floor or a ceiling |
| Clad Pane | Beta never had glass panes; this is one, in any material |
| Clad Door | Two blocks, with a hinge, so a pair opens as double doors |

The point is that shape and material stop being one decision. Beta pairs stairs with two materials and
slabs with one, so building a shape in a material nobody paired up means picking whichever pair is least
wrong. Here every shape is available in every block, including the shapes beta has none of at all.

## Using them

- **Craft** any of them from sticks alone. The patterns are the vanilla ones wherever those are free; see
  the note in `CladBlocks.registerRecipes` for the three that had to move and why.
- **Clad** a placed frame by right-clicking it with a block. Glass, leaves and ice work and stay
  see-through: clad blocks draw in the terrain pass, which alpha-tests.
- **Un-clad** it by sneaking and right-clicking with an empty hand. You get the block back. Re-cladding
  gives the old one back too, rather than eating it.
- **Break** it and it drops both the frame and whatever it was wearing.

Anything drawn as a plain cube can be worn. Blocks with their own renderer or a block entity (a torch, a
chest, a fence) cannot, because their look does not survive being copied onto someone else's boxes.

## How it stores the cladding

One 16 bit number per position, in RetroAPI's `RetroBlockData`: a block id and a metadata value, which is
the whole state of a clad block's appearance.

It is worth saying why it is not a block entity, because that is the obvious answer and it is the wrong
one here. b1.7.3 walks every loaded block entity every tick and range-checks it against the chunk map
before calling `tick()`. That is fine for the dozens of chests a world has and ruinous for the tens of
thousands of blocks a decoration mod invites you to place, and it would be paid forever, per block, per
tick, for data that changes when a player right-clicks. Block state was the other candidate and is 12
bits total for every property a block has, which the shape already needs. So: sparse maps on the chunk,
one entry per position that actually carries data, no per-tick cost at all, riding the save and sync
plumbing RetroAPI's extended block ids already use.

Shapes that depend on neighbours are computed, never stored. A stair's corner, a fence's connections and
a pane's connections are facts about the neighbourhood, and neighbourhoods change; keeping a copy in
state would mean writing state from a neighbour update, cascading into the neighbours of the neighbours,
and being wrong for as long as the two disagree. Beta's own fences take the same view.

## Building

```
./gradlew build      # jar in build/libs, plus a babric variant
./gradlew runClient
```

Requires RetroAPI 0.3.7 or newer.
