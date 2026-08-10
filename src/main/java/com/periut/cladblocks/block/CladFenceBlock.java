package com.periut.cladblocks.block;

import com.periut.cladblocks.shape.Boxes;
import com.periut.retroapi.state.RetroFacing;
import com.periut.retroapi.voxelshapes.HasCollisionVoxelShape;
import com.periut.retroapi.voxelshapes.VoxelBox;
import com.periut.retroapi.voxelshapes.VoxelData;
import com.periut.retroapi.voxelshapes.VoxelShape;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * A fence, shaped exactly like beta's.
 *
 * <p>Vanilla's fence is three different shapes at once and all three are deliberate, so this copies all
 * three rather than inventing a fourth:
 *
 * <ul>
 *   <li><b>What you see</b> is a post with two thin rails per axis, and gaps between them. Transcribed
 *       from {@code BlockRenderManager.renderFence}, down to the rails being per <em>axis</em> rather
 *       than per side, and to a fence with no neighbours at all still showing its rail stubs across the
 *       X axis so a lone post does not look like a fencepost nobody finished.</li>
 *   <li><b>What you select</b> is a post with solid, full-height arms, from RetroAPI's own
 *       {@code FenceVoxelShapeMixin}. Aiming at a rail with a gap above and below it is miserable, so
 *       vanilla does not ask you to.</li>
 *   <li><b>What you collide with</b> is that same shape half a block taller, which is the whole reason
 *       a fence cannot be jumped while looking one block high.</li>
 * </ul>
 */
public class CladFenceBlock extends CladConnectingBlock implements HasCollisionVoxelShape {

	private static final double COLLISION_EXTRA = 0.5;

	/** Beta's fence rail geometry, in the sixteenths {@code renderFence} writes it in. */
	private static final double POST = 6;          // post spans 6..10
	private static final double RAIL_EDGE = 7;     // rails span 7..9 across
	private static final double RAIL_FAR = 9;
	private static final double LOWER_RAIL_BOTTOM = 6;
	private static final double LOWER_RAIL_TOP = 9;
	private static final double UPPER_RAIL_BOTTOM = 12;
	private static final double UPPER_RAIL_TOP = 15;

	private final VoxelBox[][] renderShapes;
	private final VoxelData[] collisionData;

	public CladFenceBlock(int id) {
		super(id, Material.WOOD);

		// Selection: post plus a solid full-height arm per connected side.
		VoxelBox[][] table = connectionShapes(
			new VoxelBox[]{Boxes.px(POST, 0, POST, 16 - POST, 16, 16 - POST)},
			facing -> new VoxelBox[]{Boxes.arm(facing, 16 - 2 * POST, 0, 16, POST)});
		shapes(table);

		this.collisionData = new VoxelData[table.length];
		for (int i = 0; i < table.length; i++) {
			collisionData[i] = new VoxelData(Boxes.raiseTop(table[i], COLLISION_EXTRA));
		}

		this.renderShapes = new VoxelBox[16][];
		for (int mask = 0; mask < 16; mask++) {
			renderShapes[mask] = buildRendered(mask);
		}
	}

	/**
	 * One rendered fence, following {@code renderFence} exactly: the post, then a pair of rails along
	 * each axis that has a connection, each rail running to the block edge on the sides that connect and
	 * stopping at the post on the sides that do not.
	 */
	private static VoxelBox[] buildRendered(int mask) {
		boolean west = (mask & bit(RetroFacing.WEST)) != 0;
		boolean east = (mask & bit(RetroFacing.EAST)) != 0;
		boolean north = (mask & bit(RetroFacing.NORTH)) != 0;
		boolean south = (mask & bit(RetroFacing.SOUTH)) != 0;

		boolean alongX = west || east;
		boolean alongZ = north || south;
		// Vanilla's own fallback: an isolated fence still shows its X rails rather than a bare post.
		if (!alongX && !alongZ) {
			alongX = true;
		}

		double xLow = west ? 0 : RAIL_EDGE;
		double xHigh = east ? 16 : RAIL_FAR;
		double zLow = north ? 0 : RAIL_EDGE;
		double zHigh = south ? 16 : RAIL_FAR;

		java.util.List<VoxelBox> boxes = new java.util.ArrayList<>(5);
		boxes.add(Boxes.px(POST, 0, POST, 16 - POST, 16, 16 - POST));
		if (alongX) {
			boxes.add(Boxes.px(xLow, UPPER_RAIL_BOTTOM, RAIL_EDGE, xHigh, UPPER_RAIL_TOP, RAIL_FAR));
			boxes.add(Boxes.px(xLow, LOWER_RAIL_BOTTOM, RAIL_EDGE, xHigh, LOWER_RAIL_TOP, RAIL_FAR));
		}
		if (alongZ) {
			boxes.add(Boxes.px(RAIL_EDGE, UPPER_RAIL_BOTTOM, zLow, RAIL_FAR, UPPER_RAIL_TOP, zHigh));
			boxes.add(Boxes.px(RAIL_EDGE, LOWER_RAIL_BOTTOM, zLow, RAIL_FAR, LOWER_RAIL_TOP, zHigh));
		}
		return boxes.toArray(new VoxelBox[0]);
	}

	@Override
	public VoxelBox[] renderBoxesAt(BlockView world, int x, int y, int z) {
		return renderShapes[shapeKey(world, x, y, z)];
	}

	/**
	 * Beta's own fence icon, transcribed from the {@code renderType == 11} branch of the item renderer:
	 * two posts, one at each end, and two rails running between them and out past the block on both
	 * sides. It is not the shape a fence takes in the world, and it is not meant to be. A single post
	 * with stubs says "post"; this says "fence", which is the job of an icon.
	 */
	private static final VoxelBox[] ITEM_BOXES = {
		Boxes.px(6, 0, 0, 10, 16, 4),      // near post
		Boxes.px(6, 0, 12, 10, 16, 16),    // far post
		Boxes.px(7, 13, -2, 9, 15, 18),    // upper rail, overhanging exactly as vanilla's does
		Boxes.px(7, 5, -2, 9, 7, 18),      // lower rail
	};

	@Override
	public VoxelBox[] itemRenderBoxes() {
		return ITEM_BOXES;
	}

	/** Only used for the icon's overall bounds; the drawn shape is {@link #ITEM_BOXES}. */
	@Override
	public int itemShapeKey() {
		return bit(RetroFacing.NORTH) | bit(RetroFacing.SOUTH);
	}

	@Override
	public VoxelShape getCollisionVoxelShape(World world, int x, int y, int z) {
		return collisionData[shapeKey(world, x, y, z)].withOffset(x, y, z);
	}

	@Override
	protected boolean connectsTo(BlockView world, int x, int y, int z, RetroFacing side) {
		int id = world.getBlockId(x, y, z);
		if (id == this.id || id == Block.FENCE.id) {
			return true;
		}
		return isSolidCube(world, x, y, z);
	}
}
