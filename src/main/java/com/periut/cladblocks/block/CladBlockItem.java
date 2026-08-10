package com.periut.cladblocks.block;

import com.periut.cladblocks.util.Hits;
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

		int clickedId = world.getBlockId(x, y, z);
		if (clickedId == blockId && block.absorbPlacement(world, x, y, z, hit)) {
			playPlaceSound(world, x, y, z, block);
			stack.count--;
			return true;
		}

		int px = x;
		int py = y;
		int pz = z;
		// Snow is beta's one replaceable block: you place into it, not against it.
		if (clickedId != Block.SNOW.id) {
			switch (side) {
				case 0: py--; break;
				case 1: py++; break;
				case 2: pz--; break;
				case 3: pz++; break;
				case 4: px--; break;
				default: px++; break;
			}
		}

		if (!world.canPlace(blockId, px, py, pz, false, side)) {
			return false;
		}
		if (!block.placeAt(world, px, py, pz, hit)) {
			return false;
		}

		playPlaceSound(world, px, py, pz, block);
		stack.count--;
		return true;
	}

	private static void playPlaceSound(World world, int x, int y, int z, Block block) {
		world.playSound(x + 0.5, y + 0.5, z + 0.5, block.soundGroup.getSound(),
			(block.soundGroup.volume + 1.0F) / 2.0F, block.soundGroup.pitch * 0.8F);
	}
}
