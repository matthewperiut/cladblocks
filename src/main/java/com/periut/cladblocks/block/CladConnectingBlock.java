package com.periut.cladblocks.block;

import com.periut.retroapi.state.RetroFacing;
import com.periut.retroapi.voxelshapes.VoxelBox;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.world.BlockView;

/**
 * The shared half of the three clad blocks that reach out to their neighbours: fences, walls and panes.
 *
 * <p>None of them stores its connections. A connection is a statement about two blocks, and the only
 * place it can be true of both is the gap between them, so it is read from the world when it is needed
 * and never written down. Sixteen combinations, sixteen prebuilt shapes, one array lookup per query.
 */
public abstract class CladConnectingBlock extends CladBlock {

	protected static final RetroFacing[] FACINGS = RetroFacing.values();

	protected CladConnectingBlock(int id, Material material) {
		super(id, material);
	}

	/** The bit a side occupies in a connection mask. */
	protected static int bit(RetroFacing facing) {
		return 1 << facing.ordinal();
	}

	/** Builds the sixteen shapes of a connecting block from a per-side description. */
	protected static VoxelBox[][] connectionShapes(VoxelBox[] post, java.util.function.Function<RetroFacing, VoxelBox[]> arm) {
		VoxelBox[][] table = new VoxelBox[16][];
		for (int mask = 0; mask < 16; mask++) {
			java.util.List<VoxelBox> boxes = new java.util.ArrayList<>(post.length + 8);
			java.util.Collections.addAll(boxes, post);
			for (RetroFacing facing : FACINGS) {
				if ((mask & bit(facing)) != 0) {
					java.util.Collections.addAll(boxes, arm.apply(facing));
				}
			}
			table[mask] = boxes.toArray(new VoxelBox[0]);
		}
		return table;
	}

	@Override
	public int shapeKey(BlockView world, int x, int y, int z) {
		int mask = 0;
		for (RetroFacing facing : FACINGS) {
			if (connectsTo(world, x + facing.offsetX(), y, z + facing.offsetZ(), facing)) {
				mask |= bit(facing);
			}
		}
		return mask;
	}

	/** Whether this block reaches out toward the neighbour at a position. */
	protected abstract boolean connectsTo(BlockView world, int x, int y, int z, RetroFacing side);

	/**
	 * Beta's own rule for what a fence grabs onto, kept because builders already know it: a whole,
	 * light-blocking cube, and not a pumpkin. Every clad block answers false here and connects through
	 * its own kind instead, which is why a clad fence does not fuse to a clad stair.
	 */
	protected static boolean isSolidCube(BlockView world, int x, int y, int z) {
		int id = world.getBlockId(x, y, z);
		if (id <= 0 || id >= Block.BLOCKS.length) {
			return false;
		}
		Block block = Block.BLOCKS[id];
		if (block == null || block instanceof CladBlock) {
			return false;
		}
		return block.material.blocksVision() && block.isFullCube() && block.material != Material.PUMPKIN;
	}
}
