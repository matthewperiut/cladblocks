package com.periut.cladblocks.block;

import com.periut.cladblocks.block.CladProperties.Half;
import com.periut.cladblocks.block.CladProperties.StairShape;
import com.periut.cladblocks.shape.Boxes;
import com.periut.retroapi.state.RetroBlockState;
import com.periut.retroapi.state.RetroFacing;
import com.periut.retroapi.state.RetroStates;
import com.periut.retroapi.voxelshapes.VoxelBox;
import net.minecraft.block.material.Material;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * A stair that turns corners.
 *
 * <p>Beta has stairs in the sense that it has a block shaped like one: four facings, no upside-down, no
 * corners, and a shape that ignores what it is standing next to. Everything a staircase actually needs
 * was added later. This is the modern rule, whole: eight stored states (four facings, two halves) and
 * five shapes computed from the neighbours, which is where the inner and outer corners come from.
 *
 * <h2>The shape rule</h2>
 * Look at the stair the shape is facing. If it is a stair at the same half whose facing is on the other
 * axis, and the stair beyond <em>this</em> one on that side is not an identically-oriented stair, this is
 * an outer corner turning that way. Otherwise look behind, and the same test makes an inner corner. The
 * "and the one beyond is not identical" clause is what stops a straight run of stairs alongside a
 * perpendicular one from breaking up into corners.
 *
 * <p>Computed, not stored. A corner is a fact about the neighbourhood, and neighbourhoods change; storing
 * it would mean writing state from a neighbour update, which cascades into the neighbours of the
 * neighbours and is wrong for as long as the two disagree.
 */
public class CladStairsBlock extends CladBlock {

	private static final RetroFacing[] FACINGS = RetroFacing.values();

	private final VoxelBox[][] renderShapes;

	public CladStairsBlock(int id) {
		super(id, Material.WOOD);
		shapes(buildShapes());
		this.renderShapes = buildShapes(CladStairsBlock::renderBuild);
	}

	// --- shape table --------------------------------------------------------------------------
	// key = facing * 10 + half * 5 + shape, so every (facing, half, shape) triple has its own entry.

	private static final int SHAPES_PER_HALF = StairShape.values().length;
	private static final int SHAPES_PER_FACING = SHAPES_PER_HALF * 2;

	private static VoxelBox[][] buildShapes() {
		return buildShapes(CladStairsBlock::build);
	}

	private static VoxelBox[][] buildShapes(
			java.util.function.BiFunction<RetroFacing, StairShape, VoxelBox[]> bottomShape) {
		VoxelBox[][] table = new VoxelBox[FACINGS.length * SHAPES_PER_FACING][];
		for (RetroFacing facing : FACINGS) {
			for (Half half : Half.values()) {
				for (StairShape shape : StairShape.values()) {
					VoxelBox[] boxes = bottomShape.apply(facing, shape);
					if (half == Half.TOP) {
						boxes = Boxes.flipY(boxes);
					}
					table[key(facing, half, shape)] = boxes;
				}
			}
		}
		return table;
	}

	/**
	 * One stair, bottom half. A full lower slab, plus the raised part, whose footprint is the whole
	 * difference between the five shapes: the facing half for a straight run, one quarter of it for an
	 * outer corner, and that half plus the opposite quarter for an inner one.
	 */
	private static VoxelBox[] build(RetroFacing facing, StairShape shape) {
		VoxelBox slab = Boxes.px(0, 0, 0, 16, 8, 16);
		RetroFacing left = facing.rotateLeft();
		RetroFacing right = facing.rotateRight();
		switch (shape) {
			case OUTER_LEFT:
				return new VoxelBox[]{slab, Boxes.quarter(facing, left, 8, 16)};
			case OUTER_RIGHT:
				return new VoxelBox[]{slab, Boxes.quarter(facing, right, 8, 16)};
			case INNER_LEFT:
				return new VoxelBox[]{slab, Boxes.half(facing, 8, 16),
					Boxes.quarter(facing.opposite(), left, 8, 16)};
			case INNER_RIGHT:
				return new VoxelBox[]{slab, Boxes.half(facing, 8, 16),
					Boxes.quarter(facing.opposite(), right, 8, 16)};
			default:
				return new VoxelBox[]{slab, Boxes.half(facing, 8, 16)};
		}
	}

	/**
	 * The same stair, cut so that no face is half-hidden.
	 *
	 * <p>The renderer drops a face when another box of the shape is pressed flat against the whole of it,
	 * which is all-or-nothing: a face that is covered over part of its area is drawn in full and the
	 * covered part ends up buried inside the block. With one 16x16 lower slab that is exactly what happens
	 * under the raised step, and a stair clad in glass shows the sheet running through it.
	 *
	 * <p>So the lower half is cut along the edges of whatever stands on it, and where that cut leaves an L
	 * (both corner shapes) it goes all the way to quarters, because two boxes covering one face between
	 * them still count as neither covering it. A straight stair, which is nearly all of them, only needs
	 * the one cut. Selection and collision keep the whole slab: nothing there cares how it is divided, and
	 * the outline would grow a seam across it.
	 */
	private static VoxelBox[] renderBuild(RetroFacing facing, StairShape shape) {
		RetroFacing back = facing.opposite();
		RetroFacing left = facing.rotateLeft();
		RetroFacing right = facing.rotateRight();
		switch (shape) {
			case OUTER_LEFT:
				return new VoxelBox[]{quarters(facing, left), quarters(facing, right),
					quarters(back, left), quarters(back, right),
					Boxes.quarter(facing, left, 8, 16)};
			case OUTER_RIGHT:
				return new VoxelBox[]{quarters(facing, left), quarters(facing, right),
					quarters(back, left), quarters(back, right),
					Boxes.quarter(facing, right, 8, 16)};
			case INNER_LEFT:
				return new VoxelBox[]{quarters(facing, left), quarters(facing, right),
					quarters(back, left), quarters(back, right),
					Boxes.quarter(facing, left, 8, 16), Boxes.quarter(facing, right, 8, 16),
					Boxes.quarter(back, left, 8, 16)};
			case INNER_RIGHT:
				return new VoxelBox[]{quarters(facing, left), quarters(facing, right),
					quarters(back, left), quarters(back, right),
					Boxes.quarter(facing, left, 8, 16), Boxes.quarter(facing, right, 8, 16),
					Boxes.quarter(back, right, 8, 16)};
			default:
				return new VoxelBox[]{Boxes.half(facing, 0, 8), Boxes.half(back, 0, 8),
					Boxes.half(facing, 8, 16)};
		}
	}

	/** One quarter of the lower half. */
	private static VoxelBox quarters(RetroFacing a, RetroFacing b) {
		return Boxes.quarter(a, b, 0, 8);
	}

	@Override
	public VoxelBox[] renderBoxesAt(BlockView world, int x, int y, int z) {
		return renderShapes[shapeKey(world, x, y, z)];
	}

	@Override
	public VoxelBox[] itemRenderBoxes() {
		return renderShapes[itemShapeKey()];
	}

	private static int key(RetroFacing facing, Half half, StairShape shape) {
		return facing.ordinal() * SHAPES_PER_FACING + half.ordinal() * SHAPES_PER_HALF + shape.ordinal();
	}

	@Override
	public int shapeKey(BlockView world, int x, int y, int z) {
		RetroBlockState state = stateAt(world, x, y, z);
		RetroFacing facing = state.get(CladProperties.FACING);
		Half half = state.get(CladProperties.HALF);
		return key(facing, half, shapeOf(world, x, y, z, facing, half));
	}

	/**
	 * The facing the item form is drawn with. The inventory transform turns the model before it is
	 * projected, so an asymmetric shape has to be aimed to come out square to the slot; a full cube,
	 * which is all vanilla ever draws here, looks identical whichever way it is pointed and so vanilla
	 * has no orientation to copy.
	 */
	private static final RetroFacing ITEM_FACING = RetroFacing.NORTH;

	@Override
	public int itemShapeKey() {
		return key(ITEM_FACING, Half.BOTTOM, StairShape.STRAIGHT);
	}

	// --- the corner rule ----------------------------------------------------------------------

	/** The shape this stair takes given what stands around it. */
	public StairShape shapeOf(BlockView world, int x, int y, int z, RetroFacing facing, Half half) {
		RetroFacing front = facingOfStairAt(world, x + facing.offsetX(), y, z + facing.offsetZ(), half);
		if (front != null && perpendicular(front, facing)
			&& differsAt(world, x, y, z, front.opposite(), facing, half)) {
			return front == facing.rotateLeft() ? StairShape.OUTER_LEFT : StairShape.OUTER_RIGHT;
		}

		RetroFacing back = facingOfStairAt(world, x - facing.offsetX(), y, z - facing.offsetZ(), half);
		if (back != null && perpendicular(back, facing)
			&& differsAt(world, x, y, z, back, facing, half)) {
			return back == facing.rotateLeft() ? StairShape.INNER_LEFT : StairShape.INNER_RIGHT;
		}

		return StairShape.STRAIGHT;
	}

	/** The facing of a clad stair at a position that sits in the same half, or null if there is none. */
	private RetroFacing facingOfStairAt(BlockView world, int x, int y, int z, Half half) {
		if (world.getBlockId(x, y, z) != this.id) {
			return null;
		}
		RetroBlockState state = RetroStates.get(world, x, y, z);
		if (state == null || state.getBlock() != this || state.get(CladProperties.HALF) != half) {
			return null;
		}
		return state.get(CladProperties.FACING);
	}

	/**
	 * True when the stair one step along {@code side} is not the same stair over again. Without this a
	 * straight run laid beside a perpendicular run would corner at every block along its length.
	 */
	private boolean differsAt(BlockView world, int x, int y, int z, RetroFacing side, RetroFacing facing, Half half) {
		RetroFacing neighbor = facingOfStairAt(world, x + side.offsetX(), y, z + side.offsetZ(), half);
		return neighbor != facing;
	}

	private static boolean perpendicular(RetroFacing a, RetroFacing b) {
		return a != b && a != b.opposite();
	}

	// --- placement ----------------------------------------------------------------------------

	/**
	 * A stair faces the way the player is looking, and takes the half of the block the click landed in:
	 * the underside of an overhang or the upper half of a wall gives an upside-down stair, the way it
	 * has worked in every version since beta.
	 */
	@Override
	protected RetroBlockState placementState(World world, int x, int y, int z, Hit hit) {
		Half half = (hit.side == 0 || (hit.side != 1 && hit.y > 0.5)) ? Half.TOP : Half.BOTTOM;
		return RetroStates.getDefault(this)
			.with(CladProperties.FACING, RetroFacing.fromYaw(hit.player.yaw).opposite())
			.with(CladProperties.HALF, half);
	}
}
