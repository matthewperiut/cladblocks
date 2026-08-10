package com.periut.cladblocks.shape;

import com.periut.retroapi.state.RetroFacing;
import com.periut.retroapi.voxelshapes.VoxelBox;

/**
 * Box arithmetic in block space, in the units block models are actually written in - sixteenths.
 *
 * <p>Every clad shape is built here rather than transcribed four times, once per facing. A stair is one
 * canonical description ("a slab, plus the half on the facing side, raised") and the direction helpers
 * turn that into the right box for any of the four facings - which is also why the corner shapes can be
 * generated instead of hand-listed.
 */
public final class Boxes {

	private Boxes() {}

	/** A box from pixel coordinates (0-16 on each axis), the units a block model JSON uses. */
	public static VoxelBox px(double x1, double y1, double z1, double x2, double y2, double z2) {
		return new VoxelBox(x1 / 16.0, y1 / 16.0, z1 / 16.0, x2 / 16.0, y2 / 16.0, z2 / 16.0);
	}

	public static final VoxelBox FULL = px(0, 0, 0, 16, 16, 16);

	/**
	 * The half of the block on one side, over a given vertical range. {@code half(EAST, 8, 16)} is the
	 * raised step of an east-facing stair.
	 */
	public static VoxelBox half(RetroFacing side, double y1, double y2) {
		switch (side) {
			case NORTH: return px(0, y1, 0, 16, y2, 8);
			case SOUTH: return px(0, y1, 8, 16, y2, 16);
			case WEST: return px(0, y1, 0, 8, y2, 16);
			default: return px(8, y1, 0, 16, y2, 16);
		}
	}

	/** The quarter of the block where two perpendicular sides meet, over a vertical range. */
	public static VoxelBox quarter(RetroFacing a, RetroFacing b, double y1, double y2) {
		double minX = 0, maxX = 16, minZ = 0, maxZ = 16;
		for (RetroFacing side : new RetroFacing[]{a, b}) {
			switch (side) {
				case NORTH: maxZ = Math.min(maxZ, 8); break;
				case SOUTH: minZ = Math.max(minZ, 8); break;
				case WEST: maxX = Math.min(maxX, 8); break;
				default: minX = Math.max(minX, 8); break;
			}
		}
		return px(minX, y1, minZ, maxX, y2, maxZ);
	}

	/**
	 * A slab of thickness {@code depth} pressed against one side of the block - the panel of a door, the
	 * leaf of an open trapdoor, the sheet of a vertical slab.
	 */
	public static VoxelBox plate(RetroFacing side, double depth) {
		switch (side) {
			case NORTH: return px(0, 0, 0, 16, 16, depth);
			case SOUTH: return px(0, 0, 16 - depth, 16, 16, 16);
			case WEST: return px(0, 0, 0, depth, 16, 16);
			default: return px(16 - depth, 0, 0, 16, 16, 16);
		}
	}

	/**
	 * An arm reaching from the block's centre out to one side: the rail of a fence, the wing of a wall,
	 * the pane of a glass pane. {@code width} is centred on the axis it does not run along.
	 */
	public static VoxelBox arm(RetroFacing side, double width, double y1, double y2, double reach) {
		double lo = (16 - width) / 2.0;
		double hi = lo + width;
		switch (side) {
			case NORTH: return px(lo, y1, 0, hi, y2, reach);
			case SOUTH: return px(lo, y1, 16 - reach, hi, y2, 16);
			case WEST: return px(0, y1, lo, reach, y2, hi);
			default: return px(16 - reach, y1, lo, 16, y2, hi);
		}
	}

	/** A centred column, {@code size} pixels square, over a vertical range. */
	public static VoxelBox post(double size, double y1, double y2) {
		double lo = (16 - size) / 2.0;
		return px(lo, y1, lo, 16 - lo, y2, 16 - lo);
	}

	/** The box flipped about the block's horizontal mid-plane: the {@code half=top} form of any shape. */
	public static VoxelBox flipY(VoxelBox box) {
		return new VoxelBox(box.minX(), 1.0 - box.maxY(), box.minZ(), box.maxX(), 1.0 - box.minY(), box.maxZ());
	}

	/** {@link #flipY} over a whole shape. */
	public static VoxelBox[] flipY(VoxelBox[] boxes) {
		VoxelBox[] flipped = new VoxelBox[boxes.length];
		for (int i = 0; i < boxes.length; i++) {
			flipped[i] = flipY(boxes[i]);
		}
		return flipped;
	}

	/** The box raised by {@code height} block units at the top only - how a fence collides taller than it looks. */
	public static VoxelBox raiseTop(VoxelBox box, double height) {
		return new VoxelBox(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY() + height, box.maxZ());
	}

	/** {@link #raiseTop} over a whole shape. */
	public static VoxelBox[] raiseTop(VoxelBox[] boxes, double height) {
		VoxelBox[] raised = new VoxelBox[boxes.length];
		for (int i = 0; i < boxes.length; i++) {
			raised[i] = raiseTop(boxes[i], height);
		}
		return raised;
	}

	/** The smallest box containing every box of a shape - the block's overall bounding box. */
	public static VoxelBox union(VoxelBox[] boxes) {
		if (boxes.length == 0) {
			return FULL;
		}
		double minX = boxes[0].minX(), minY = boxes[0].minY(), minZ = boxes[0].minZ();
		double maxX = boxes[0].maxX(), maxY = boxes[0].maxY(), maxZ = boxes[0].maxZ();
		for (int i = 1; i < boxes.length; i++) {
			VoxelBox box = boxes[i];
			minX = Math.min(minX, box.minX());
			minY = Math.min(minY, box.minY());
			minZ = Math.min(minZ, box.minZ());
			maxX = Math.max(maxX, box.maxX());
			maxY = Math.max(maxY, box.maxY());
			maxZ = Math.max(maxZ, box.maxZ());
		}
		return new VoxelBox(minX, minY, minZ, maxX, maxY, maxZ);
	}
}
