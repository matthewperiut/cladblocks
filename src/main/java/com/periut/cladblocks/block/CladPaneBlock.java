package com.periut.cladblocks.block;

import com.periut.cladblocks.shape.Boxes;
import com.periut.retroapi.state.RetroFacing;
import com.periut.retroapi.voxelshapes.VoxelBox;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.world.BlockView;

/**
 * A pane: a two pixel thick sheet with a centre post, reaching to whichever sides have something to reach
 * to. Clad in glass it is a glass pane, which beta never had at all; clad in anything else it is the same
 * shape in that material, which no version has.
 *
 * <p>The post stays even on an isolated pane, so a single one is a thin column rather than nothing.
 */
public class CladPaneBlock extends CladConnectingBlock {

	public CladPaneBlock(int id) {
		super(id, Material.GLASS);
		shapes(connectionShapes(
			new VoxelBox[]{Boxes.post(2, 0, 16)},
			facing -> new VoxelBox[]{Boxes.arm(facing, 2, 0, 16, 7)}));
	}

	@Override
	public int itemShapeKey() {
		// The item shows a pane spanning the block, which is what one looks like in a window.
		return bit(RetroFacing.WEST) | bit(RetroFacing.EAST);
	}

	@Override
	protected boolean connectsTo(BlockView world, int x, int y, int z, RetroFacing side) {
		int id = world.getBlockId(x, y, z);
		if (id == this.id || id == Block.GLASS.id) {
			return true;
		}
		return isSolidCube(world, x, y, z);
	}
}
