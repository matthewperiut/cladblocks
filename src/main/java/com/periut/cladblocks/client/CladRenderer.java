package com.periut.cladblocks.client;

import com.periut.cladblocks.block.CladBlock;
import com.periut.cladblocks.camo.Camo;
import com.periut.retroapi.register.rendertype.BlockRenderContext;
import com.periut.retroapi.register.rendertype.CustomBlockRenderer;
import com.periut.retroapi.voxelshapes.VoxelBox;
import net.minecraft.block.Block;

/**
 * Draws a clad block: its boxes, wearing its cladding.
 *
 * <p>Each box is a cuboid, so each is six faces of the camo block's own sprites, lit the way vanilla
 * lights a block face, smooth or flat according to the player's setting. Which faces are worth drawing is
 * the only interesting question, and it has two answers. A face lying flat against the edge of the block
 * is hidden exactly when the neighbour beyond it is opaque, the ordinary test. A face inside the block is
 * hidden when another box of the same shape is pressed against it, which happens constantly: the step of
 * a stair sits on its slab, and the bottom of that step is never visible.
 *
 * <p>Nothing here allocates. The box arrays are the block's own prebuilt shape tables, and a chunk
 * rebuild walks thousands of blocks.
 */
public class CladRenderer implements CustomBlockRenderer {

	/** Which axis each face is perpendicular to, and whether it is the low or high side of it. */
	private static final int[] FACE_AXIS = {1, 1, 2, 2, 0, 0};
	private static final boolean[] FACE_HIGH = {false, true, false, true, false, true};

	@Override
	public boolean render(BlockRenderContext ctx) {
		Block block = ctx.getBlock();
		if (!(block instanceof CladBlock clad)) {
			return false;
		}
		int x = ctx.getX();
		int y = ctx.getY();
		int z = ctx.getZ();

		VoxelBox[] boxes = clad.renderBoxesAt(ctx.getWorld(), x, y, z);
		int worn = Camo.get(ctx.getWorld(), x, y, z);
		int[] anchor = clad.camoAnchor(ctx.getWorld(), x, y, z);
		if (anchor[1] != y || anchor[0] != x || anchor[2] != z) {
			worn = Camo.get(ctx.getWorld(), anchor[0], anchor[1], anchor[2]);
		}

		// The cladding goes along with the sprite so the face is tinted as that block would be: grass and
		// leaves take their biome colour, and grass gets its green edge down the sides. Null when bare.
		Block material = Camo.blockOf(worn);
		int materialMeta = Camo.metaOf(worn);

		boolean drew = false;
		for (VoxelBox box : boxes) {
			// The bounds say where the face is, and so how it is lit: against the edge of the block it
			// takes the neighbour's light, inset it takes the block's own, as a vanilla slab or stair does.
			setBounds(block, box);
			for (int face = 0; face < 6; face++) {
				if (!visible(ctx, boxes, box, face)) {
					continue;
				}
				ctx.renderLitFace(face, Camo.sprite(worn, face), material, materialMeta);
				drew = true;
			}
		}

		// The bounds are the block's own mutable state and everything after this reads them, so put
		// back the whole-shape box the renderer was handed.
		clad.updateBoundingBox(ctx.getWorld(), x, y, z);
		return drew;
	}

	/** Points the block's shared bounds at one box, which is how every face method knows where to draw. */
	public static void setBounds(Block block, VoxelBox box) {
		block.setBoundingBox((float) box.minX(), (float) box.minY(), (float) box.minZ(),
			(float) box.maxX(), (float) box.maxY(), (float) box.maxZ());
	}

	/**
	 * Whether a face is worth drawing on a shape with no world around it, which is the item form. There
	 * are no neighbours to hide anything, so only the shape's own interior faces are dropped, and those
	 * have to be: two boxes that meet leave a pair of coincident faces, and coincident faces z-fight.
	 */
	public static boolean itemFaceVisible(VoxelBox[] boxes, VoxelBox box, int face) {
		return !coveredByOther(boxes, box, face, facePlane(box, face));
	}

	private static boolean visible(BlockRenderContext ctx, VoxelBox[] boxes, VoxelBox box, int face) {
		double plane = facePlane(box, face);
		boolean high = FACE_HIGH[face];
		if (plane == (high ? 1.0 : 0.0)) {
			// On the edge of the block: the neighbour decides, exactly as for a plain cube.
			return ctx.shouldRenderFace(face);
		}
		return !coveredByOther(boxes, box, face, plane);
	}

	/** True when some other box of the shape presses flat against this face and covers all of it. */
	private static boolean coveredByOther(VoxelBox[] boxes, VoxelBox box, int face, double plane) {
		for (VoxelBox other : boxes) {
			if (other == box) {
				continue;
			}
			// The other box has to start (or end) exactly where this face is, from the outside.
			double meeting = FACE_HIGH[face] ? min(other, FACE_AXIS[face]) : max(other, FACE_AXIS[face]);
			if (meeting != plane) {
				continue;
			}
			if (spans(other, box, face)) {
				return true;
			}
		}
		return false;
	}

	/** True when {@code cover} reaches across the whole of {@code box}'s face on both of its other axes. */
	private static boolean spans(VoxelBox cover, VoxelBox box, int face) {
		int axis = FACE_AXIS[face];
		for (int other = 0; other < 3; other++) {
			if (other == axis) {
				continue;
			}
			if (min(cover, other) > min(box, other) || max(cover, other) < max(box, other)) {
				return false;
			}
		}
		return true;
	}

	private static double facePlane(VoxelBox box, int face) {
		return FACE_HIGH[face] ? max(box, FACE_AXIS[face]) : min(box, FACE_AXIS[face]);
	}

	private static double min(VoxelBox box, int axis) {
		return axis == 0 ? box.minX() : (axis == 1 ? box.minY() : box.minZ());
	}

	private static double max(VoxelBox box, int axis) {
		return axis == 0 ? box.maxX() : (axis == 1 ? box.maxY() : box.maxZ());
	}
}
