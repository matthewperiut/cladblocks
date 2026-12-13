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
 * <p>The box arrays are the block's own prebuilt shape tables; the only allocation is the small list of visible
 * faces per block, so coplanar ones can be drawn as one.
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

		// Visible faces as {face, minX, minY, minZ, maxX, maxY, maxZ}, flat on their own axis (min = max = plane).
		double[][] quads = new double[boxes.length * 6][];
		int count = 0;
		for (VoxelBox box : boxes) {
			setBounds(block, box);
			for (int face = 0; face < 6; face++) {
				if (!visible(ctx, boxes, box, face) || hiddenByNeighbor(ctx, box, face, worn)) {
					continue;
				}
				double plane = facePlane(box, face);
				double[] q = {face, box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()};
				q[1 + FACE_AXIS[face]] = plane;
				q[4 + FACE_AXIS[face]] = plane;
				quads[count++] = q;
			}
		}
		// Faces of two boxes lying in one plane and making one rectangle (a stair's back: the slab's and the step's)
		// are one face: drawn whole, so textures with a frame or connections do not show a seam where they meet.
		for (boolean merged = true; merged; ) {
			merged = false;
			for (int i = 0; i < count; i++) {
				for (int j = i + 1; j < count && quads[i] != null; j++) {
					if (quads[j] != null && merge(quads[i], quads[j])) {
						quads[j] = null;
						merged = true;
					}
				}
			}
		}
		boolean drew = false;
		// Tells texture edges which faces continue which, so a cut that another face carries on draws no frame.
		com.periut.retroapi.client.ctm.RetroEdges.setSiblings(quads);
		try {
		for (int i = 0; i < count; i++) {
			double[] q = quads[i];
			if (q == null) {
				continue;
			}
			int face = (int) q[0];
			// The bounds say where the face is, and so how it is lit: against the edge of the block it
			// takes the neighbour's light, inset it takes the block's own, as a vanilla slab or stair does.
			ctx.renderLitFace(face, Camo.sprite(worn, face), q[1], q[2], q[3], q[4], q[5], q[6], material, materialMeta);
			drew = true;
		}
		} finally {
			com.periut.retroapi.client.ctm.RetroEdges.clearSiblings();
		}

		// The bounds are the block's own mutable state and everything after this reads them, so put
		// back the whole-shape box the renderer was handed.
		clad.updateBoundingBox(ctx.getWorld(), x, y, z);
		return drew;
	}

	/**
	 * Grows {@code a} into the rectangle it makes with {@code b}, when both face the same way in the same plane and
	 * share a whole edge. False, and {@code a} unchanged, otherwise.
	 */
	private static boolean merge(double[] a, double[] b) {
		if (a[0] != b[0]) {
			return false;
		}
		int axis = FACE_AXIS[(int) a[0]];
		if (a[1 + axis] != b[1 + axis]) {
			return false;
		}
		int p = axis == 0 ? 1 : 0, r = axis == 2 ? 1 : 2;   // the two axes in the face's plane
		for (int k = 0; k < 2; k++) {
			int same = k == 0 ? p : r, along = k == 0 ? r : p;
			if (a[1 + same] != b[1 + same] || a[4 + same] != b[4 + same]) {
				continue;
			}
			if (a[4 + along] == b[1 + along] || b[4 + along] == a[1 + along]) {
				a[1 + along] = Math.min(a[1 + along], b[1 + along]);
				a[4 + along] = Math.max(a[4 + along], b[4 + along]);
				return true;
			}
		}
		return false;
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

	private static final int[] DX = {0, 0, 0, 0, -1, 1}, DY = {-1, 1, 0, 0, 0, 0}, DZ = {0, 0, -1, 1, 0, 0};

	/**
	 * Modern culling for a face on the edge of the block: hidden when the neighbour's face on the other side
	 * covers all of it and is either solid or the same material (glass against glass, as modern skips faces
	 * between two of the same see-through block). Beta's own test only knows full opaque cubes.
	 */
	private static boolean hiddenByNeighbor(BlockRenderContext ctx, VoxelBox box, int face, int worn) {
		double plane = facePlane(box, face);
		if (plane != (FACE_HIGH[face] ? 1.0 : 0.0)) {
			return false;
		}
		net.minecraft.world.BlockView world = ctx.getWorld();
		int nx = ctx.getX() + DX[face], ny = ctx.getY() + DY[face], nz = ctx.getZ() + DZ[face];
		if (ny < 0 || ny > 127) {
			return false;
		}
		int id = world.getBlockId(nx, ny, nz);
		if (id <= 0 || id >= Block.BLOCKS.length || Block.BLOCKS[id] == null) {
			return false;
		}
		Block neighbor = Block.BLOCKS[id];
		if (!(neighbor instanceof CladBlock other)) {
			// A plain block of what this one wears (a glass stair against glass).
			return worn != 0 && neighbor.isFullCube() && worn == Camo.encode(neighbor, world.getBlockMeta(nx, ny, nz));
		}
		int[] anchor = other.camoAnchor(world, nx, ny, nz);
		int theirs = Camo.get(world, anchor[0], anchor[1], anchor[2]);
		Block material = Camo.blockOf(theirs);
		if (material == null || theirs != worn && !material.isOpaque()) {
			return false;
		}
		double meeting = FACE_HIGH[face] ? 0.0 : 1.0;
		for (VoxelBox o : other.renderBoxesAt(world, nx, ny, nz)) {
			if ((FACE_HIGH[face] ? min(o, FACE_AXIS[face]) : max(o, FACE_AXIS[face])) == meeting && spans(o, box, face)) {
				return true;
			}
		}
		return false;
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
