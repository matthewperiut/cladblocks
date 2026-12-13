package com.periut.cladblocks.block;

import com.periut.retroapi.sound.api.RetroWorldSounds;
import com.periut.cladblocks.CladBlocks;
import com.periut.cladblocks.camo.Camo;
import com.periut.cladblocks.camo.PredictBridge;
import com.periut.cladblocks.util.Hits;
import com.periut.retroapi.component.RetroComponentType;
import com.periut.retroapi.component.RetroComponents;
import net.minecraft.block.Block;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * The item side of every clad block.
 *
 * <p>It exists for two reasons vanilla's {@code BlockItem} cannot cover. The first is the hit point: beta
 * places a block knowing only which face was clicked, and half of what a clad block does at placement,
 * upside-down stairs, ceiling slabs, which edge a door hangs on, is a question about where on that face
 * the click landed. See {@link Hits}. The second is that a clad block may answer the click without being
 * placed at all: a second slab fills out the first rather than starting a new one behind it.
 */
public class CladBlockItem extends BlockItem {

	/**
	 * Cladding a stack already carries (a packed {@link Camo} reference): the stack places clad. Only the
	 * shape picker makes these, as a stand-in for "this frame plus that block"; see ShapePicker.
	 */
	public static final RetroComponentType<Integer> CAMO =
		RetroComponents.register(CladBlocks.id("item_camo"), 0, RetroComponentType.INT);

	public CladBlockItem(int id) {
		super(id);
	}

	private CladBlock cladBlock() {
		Block block = Block.BLOCKS[blockId];
		return block instanceof CladBlock clad ? clad : null;
	}

	@Override
	public boolean useOnBlock(ItemStack stack, PlayerEntity player, World world, int x, int y, int z, int side) {
		CladBlock block = cladBlock();
		if (block == null || stack.count == 0) {
			return false;
		}

		// The point on the face of the block that was CLICKED, worked out before the placement position
		// moves off it. Every placement rule below is phrased in terms of that block's own faces.
		CladBlock.Hit hit = Hits.on(player, x, y, z, side);

		int camo = RetroComponents.has(stack, CAMO) ? RetroComponents.get(stack, CAMO) : 0;
		int clickedId = world.getBlockId(x, y, z);
		// A filled stack only doubles up a slab that is bare or already wearing the same thing.
		boolean mayAbsorb = camo == 0 || isBareOrCladWith(world, block, x, y, z, camo);
		if (clickedId == blockId && mayAbsorb && block.absorbPlacement(world, x, y, z, hit)) {
			clad(world, block, x, y, z, camo);
			playPlaceSound(world, player, x, y, z, block, camo);
			stack.count--;
			return true;
		}

		int[] target = placementPos(world, x, y, z, side);
		int px = target[0];
		int py = target[1];
		int pz = target[2];

		// The space being placed into already holds the other half (an upside-down slab, reached by
		// clicking the side of the block next to it, say): the new half joins it, as in modern Minecraft.
		if (world.getBlockId(px, py, pz) == blockId && (camo == 0 || isBareOrCladWith(world, block, px, py, pz, camo))
				&& block.wouldFill(world, px, py, pz, hit)) {
			block.fill(world, px, py, pz);
			clad(world, block, px, py, pz, camo);
			playPlaceSound(world, player, px, py, pz, block, camo);
			stack.count--;
			return true;
		}

		if (!world.canPlace(blockId, px, py, pz, false, side)) {
			return false;
		}
		if (!block.placeAt(world, px, py, pz, hit)) {
			return false;
		}
		clad(world, block, px, py, pz, camo);

		playPlaceSound(world, player, px, py, pz, block, camo);
		stack.count--;
		return true;
	}

	/**
	 * A picked-shape half slab (see ShapePicker) put onto the other half of a clad slab wearing the same
	 * block: two halves of stone brick are a stone brick, so the position becomes that block outright
	 * instead of a clad double slab. The frame inside the standing half goes back to the player (at their
	 * feet when the inventory is full). The world change is the server's; the client only answers.
	 *
	 * @return true when this was that case and the click is used; the caller spends the held block only
	 */
	public static boolean completeAsBlock(ItemStack filled, PlayerEntity player, World world, int x, int y, int z, int side) {
		if (!(filled.getItem() instanceof CladBlockItem item) || !RetroComponents.has(filled, CAMO)) {
			return false;
		}
		CladBlock block = item.cladBlock();
		if (!(block instanceof CladSlabBlock) && !(block instanceof CladVerticalSlabBlock)) {
			return false;
		}
		int camo = RetroComponents.get(filled, CAMO);
		Block material = Camo.blockOf(camo);
		if (camo == 0 || material == null) {
			return false;
		}
		CladBlock.Hit hit = Hits.on(player, x, y, z, side);
		// Either the clicked half slab's own open face, or the space the new half would go into
		// (clicking a neighbouring block's face) when that space holds the other half.
		if (!(world.getBlockId(x, y, z) == block.id && Camo.get(world, x, y, z) == camo
				&& block.wouldAbsorb(world, x, y, z, hit))) {
			int[] target = placementPos(world, x, y, z, side);
			x = target[0];
			y = target[1];
			z = target[2];
			if (world.getBlockId(x, y, z) != block.id || Camo.get(world, x, y, z) != camo
					|| !block.wouldFill(world, x, y, z, hit)) {
				return false;
			}
		}
		// Both sides: the acting client hears it at the click, the server sends it to everyone else.
		playPlaceSound(world, player, x, y, z, block, camo);
		final int bx = x, by = y, bz = z;
		if (world.isRemote) {
			// A dedicated server's client: show the whole block now when RetroNetwork will confirm it (the
			// server's block update and data sync) or put the clad half back.
			PredictBridge.predict(world, bx, by, bz, () -> {
				Camo.set(world, bx, by, bz, 0);
				world.setBlock(bx, by, bz, material.id, Camo.metaOf(camo));
			});
			return true;
		}
		// Cleared first: replacing a clad block otherwise drops what it wore (CladInteraction).
		Camo.set(world, x, y, z, 0);
		world.setBlock(x, y, z, material.id, Camo.metaOf(camo));
		ItemStack frame = new ItemStack(item, 1, 0);
		player.inventory.addStack(frame);
		if (frame.count > 0) {
			player.dropItem(frame);
		}
		return true;
	}

	/** The position a click on this face places into: the block beyond it, or the clicked snow itself. */
	private static int[] placementPos(World world, int x, int y, int z, int side) {
		// Snow is beta's one replaceable block: you place into it, not against it.
		if (world.getBlockId(x, y, z) != Block.SNOW.id) {
			switch (side) {
				case 0: y--; break;
				case 1: y++; break;
				case 2: z--; break;
				case 3: z++; break;
				case 4: x--; break;
				default: x++; break;
			}
		}
		return new int[]{x, y, z};
	}

	/**
	 * Clads a just-placed block with a filled stack's cladding. The server's value is the real one and is
	 * synced; a multiplayer client sets it too, as a prediction, so the shape never shows bare first.
	 */
	private static void clad(World world, CladBlock block, int x, int y, int z, int camo) {
		if (camo == 0 || world.getBlockId(x, y, z) != block.id) {
			return;
		}
		int[] anchor = block.camoAnchor(world, x, y, z);
		if (block.canClad(world, anchor[0], anchor[1], anchor[2])) {
			Camo.set(world, anchor[0], anchor[1], anchor[2], camo);
		}
	}

	private static boolean isBareOrCladWith(World world, CladBlock block, int x, int y, int z, int camo) {
		if (world.getBlockId(x, y, z) != block.id) {
			return false;
		}
		int[] anchor = block.camoAnchor(world, x, y, z);
		int worn = Camo.get(world, anchor[0], anchor[1], anchor[2]);
		return worn == camo || worn == 0;
	}

	/**
	 * Sounds like what was placed: the stack's cladding when it carries one (read from the stack, not the
	 * world, because a dedicated server's client never clads locally), else whatever the position now
	 * wears (a bare slab doubled onto a clad one), else the bare wooden frame.
	 */
	private static void playPlaceSound(World world, PlayerEntity player, int x, int y, int z, CladBlock block, int camo) {
		Block sound = camo != 0 ? Camo.blockOf(camo) : null;
		if (sound == null && world.getBlockId(x, y, z) == block.id) {
			sound = block.disguisedBlock(world, x, y, z);
		}
		if (sound == null || sound.soundGroup == null) {
			sound = block;
		}
		// Like vanilla's block place: the placing client runs this too and plays it at once; the server sends
		// it to every other player in range (playToAll here made the placer hear it a round trip late).
		RetroWorldSounds.playFromServer(world, player, x + 0.5, y + 0.5, z + 0.5, sound.soundGroup.getSound(),
			(sound.soundGroup.volume + 1.0F) / 2.0F, sound.soundGroup.pitch * 0.8F);
	}
}
