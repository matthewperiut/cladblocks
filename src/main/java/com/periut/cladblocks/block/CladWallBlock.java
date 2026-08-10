package com.periut.cladblocks.block;

import com.periut.cladblocks.shape.Boxes;
import com.periut.retroapi.state.RetroFacing;
import com.periut.retroapi.voxelshapes.HasCollisionVoxelShape;
import com.periut.retroapi.voxelshapes.VoxelBox;
import com.periut.retroapi.voxelshapes.VoxelData;
import com.periut.retroapi.voxelshapes.VoxelShape;
import net.minecraft.block.material.Material;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * A wall: a thick centre post with lower wings, which drops the post when it is standing in the middle of
 * a straight run and nothing sits on top of it.
 *
 * <p>That last rule is the whole difference between a wall and a thick fence, and it is why a long wall
 * reads as one continuous barrier rather than a row of pillars. Modern Minecraft spends two state
 * properties and a neighbour update on it; here it falls out of the connection mask that was going to be
 * computed anyway, plus one look at the block above.
 */
public class CladWallBlock extends CladConnectingBlock implements HasCollisionVoxelShape {

	private static final double COLLISION_EXTRA = 0.5;

	/** Shapes with the post, indexed by connection mask, then the same sixteen without it. */
	private static final int NO_POST = 16;

	private final VoxelData[] collisionData;

	public CladWallBlock(int id) {
		super(id, Material.STONE);
		VoxelBox[][] withPost = connectionShapes(
			new VoxelBox[]{Boxes.post(8, 0, 16)},
			facing -> new VoxelBox[]{Boxes.arm(facing, 6, 0, 14, 8)});
		VoxelBox[][] withoutPost = connectionShapes(
			new VoxelBox[0],
			facing -> new VoxelBox[]{Boxes.arm(facing, 6, 0, 14, 8)});

		VoxelBox[][] table = new VoxelBox[32][];
		System.arraycopy(withPost, 0, table, 0, 16);
		for (int mask = 0; mask < 16; mask++) {
			// A wall with no connections at all still has to be something to stand on.
			table[NO_POST + mask] = mask == 0 ? withPost[0] : withoutPost[mask];
		}
		shapes(table);

		this.collisionData = new VoxelData[table.length];
		for (int i = 0; i < table.length; i++) {
			collisionData[i] = new VoxelData(Boxes.raiseTop(table[i], COLLISION_EXTRA));
		}
	}

	@Override
	public int shapeKey(BlockView world, int x, int y, int z) {
		int mask = super.shapeKey(world, x, y, z);
		return needsPost(world, x, y, z, mask) ? mask : NO_POST + mask;
	}

	/**
	 * A wall keeps its post unless it is a link in a straight run with open sky above it. Two opposite
	 * connections and nothing else is a straight run; anything on top needs something to rest on.
	 */
	private boolean needsPost(BlockView world, int x, int y, int z, int mask) {
		boolean northSouth = mask == (bit(RetroFacing.NORTH) | bit(RetroFacing.SOUTH));
		boolean eastWest = mask == (bit(RetroFacing.WEST) | bit(RetroFacing.EAST));
		if (!northSouth && !eastWest) {
			return true;
		}
		return world.getBlockId(x, y + 1, z) != 0;
	}

	/** Connected, like the fence and like a modern wall's inventory model: post plus a wing each side. */
	@Override
	public int itemShapeKey() {
		return bit(RetroFacing.WEST) | bit(RetroFacing.EAST);
	}

	@Override
	public VoxelShape getCollisionVoxelShape(World world, int x, int y, int z) {
		return collisionData[shapeKey(world, x, y, z)].withOffset(x, y, z);
	}

	@Override
	protected boolean connectsTo(BlockView world, int x, int y, int z, RetroFacing side) {
		if (world.getBlockId(x, y, z) == this.id) {
			return true;
		}
		return isSolidCube(world, x, y, z);
	}
}
