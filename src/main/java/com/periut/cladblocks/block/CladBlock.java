package com.periut.cladblocks.block;

import com.periut.cladblocks.CladBlocks;
import com.periut.cladblocks.camo.Camo;
import com.periut.cladblocks.shape.Boxes;
import com.periut.retroapi.state.RetroBlockState;
import com.periut.retroapi.state.RetroStates;
import com.periut.retroapi.voxelshapes.HasVoxelShape;
import com.periut.retroapi.voxelshapes.VoxelBox;
import com.periut.retroapi.voxelshapes.VoxelData;
import com.periut.retroapi.voxelshapes.VoxelShape;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.util.math.Box;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * The shared half of every clad block: a shape made of boxes, and a block worn over it.
 *
 * <p>Shapes are built once, at registration, into a table indexed by a small integer key. Whether that
 * key is the block's state (a stair's facing and half) or a summary of its neighbours (a fence's four
 * connections) is the subclass's business; either way, a position asks for its key and gets a shape that
 * already exists, so nothing here allocates while a chunk is being rebuilt or an entity is moving.
 *
 * <p>Shapes that depend on neighbours are computed rather than stored. A stair's corner shape and a
 * fence's connections are functions of what is next to them, so keeping a copy in block state would mean
 * writing state on every neighbour update, cascading updates into neighbours of neighbours, and being
 * wrong whenever the two disagree. Beta's own fences take the same view.
 */
public abstract class CladBlock extends Block
		implements HasVoxelShape, com.periut.retroapi.register.block.RetroBlockDisguise,
		com.periut.retroapi.register.block.RetroFaceCulling, com.periut.retroapi.register.block.RetroBlockFaces {

	private VoxelBox[][] shapes;
	private VoxelData[] shapeData;
	private Box[] shapeBounds;

	protected CladBlock(int id, Material material) {
		super(id, material);
	}

	// --- shape table --------------------------------------------------------------------------

	/** Installs the shape table. Call once, from the subclass constructor. */
	protected final void shapes(VoxelBox[][] table) {
		this.shapes = table;
		this.shapeData = new VoxelData[table.length];
		this.shapeBounds = new Box[table.length];
		for (int i = 0; i < table.length; i++) {
			this.shapeData[i] = new VoxelData(table[i]).preCache();
			VoxelBox union = Boxes.union(table[i]);
			this.shapeBounds[i] = Box.create(union.minX(), union.minY(), union.minZ(),
				union.maxX(), union.maxY(), union.maxZ());
		}
	}

	/** Which shape this position wears. Never out of range: subclasses clamp what they read. */
	public abstract int shapeKey(BlockView world, int x, int y, int z);

	/** The shape the block shows in an inventory slot or in a hand. */
	public abstract int itemShapeKey();

	/** The boxes of one shape, for the renderer. Shared and immutable: do not modify. */
	public final VoxelBox[] shapeBoxes(int key) {
		return shapes[key];
	}

	/** The boxes at a position: what the block is, for selection and collision. */
	public final VoxelBox[] boxesAt(BlockView world, int x, int y, int z) {
		return shapes[shapeKey(world, x, y, z)];
	}

	/**
	 * The boxes the renderer draws, which are not always the boxes the block collides with.
	 *
	 * <p>Vanilla separates the two for its fence and its walls, and it is right to: a fence is drawn as
	 * a post and two thin rails with gaps between them, and is collided with as a solid slab, because
	 * nobody wants to be caught on a rail or to shoot an arrow through a fence. Most shapes have no
	 * reason to disagree, so this defaults to {@link #boxesAt}.
	 */
	public VoxelBox[] renderBoxesAt(BlockView world, int x, int y, int z) {
		return boxesAt(world, x, y, z);
	}

	/** The boxes the item form draws. Follows {@link #renderBoxesAt}, for the same reason. */
	public VoxelBox[] itemRenderBoxes() {
		return shapeBoxes(itemShapeKey());
	}

	// --- selection, collision, bounds ---------------------------------------------------------

	@Override
	public VoxelShape getVoxelShape(World world, int x, int y, int z) {
		return shapeData[shapeKey(world, x, y, z)].withOffset(x, y, z);
	}

	@Override
	public void updateBoundingBox(BlockView world, int x, int y, int z) {
		if (shapes == null) {
			// Reachable only from inside the Block constructor, before the subclass has installed its
			// table. Leave the full cube vanilla just set.
			return;
		}
		Box bounds = shapeBounds[shapeKey(world, x, y, z)];
		setBoundingBox((float) bounds.minX, (float) bounds.minY, (float) bounds.minZ,
			(float) bounds.maxX, (float) bounds.maxY, (float) bounds.maxZ);
	}

	@Override
	public void setupRenderBoundingBox() {
		if (shapes == null) {
			return;
		}
		VoxelBox union = Boxes.union(shapes[itemShapeKey()]);
		setBoundingBox((float) union.minX(), (float) union.minY(), (float) union.minZ(),
			(float) union.maxX(), (float) union.maxY(), (float) union.maxZ());
	}

	/**
	 * The whole-shape box. The per-box precision that actually matters comes from
	 * {@link #getVoxelShape} through RetroAPI's voxel shape hooks; this is the coarse answer for
	 * everything that asks a block for one box.
	 */
	@Override
	public Box getCollisionShape(World world, int x, int y, int z) {
		Box bounds = shapeBounds[shapeKey(world, x, y, z)];
		return Box.create(x + bounds.minX, y + bounds.minY, z + bounds.minZ,
			x + bounds.maxX, y + bounds.maxY, z + bounds.maxZ);
	}

	@Override
	public Box getBoundingBox(World world, int x, int y, int z) {
		return getCollisionShape(world, x, y, z);
	}

	@Override
	public boolean isOpaque() {
		return false;
	}

	@Override
	public boolean isFullCube() {
		return false;
	}

	// --- state --------------------------------------------------------------------------------

	/** This block's state at a position, never null. */
	public final RetroBlockState stateAt(BlockView world, int x, int y, int z) {
		RetroBlockState state = RetroStates.get(world, x, y, z);
		if (state == null || state.getBlock() != this) {
			return RetroStates.getDefault(this);
		}
		return state;
	}

	// --- appearance ---------------------------------------------------------------------------

	/**
	 * The bare frame, for the inventory icon and for break particles on an un-clad block. The clad look
	 * is per position and lives in {@link #getTextureId}.
	 */
	@Override
	public int getTexture(int face, int meta) {
		return CladBlocks.frameSprite();
	}

	@Override
	public int getTexture(int face) {
		return CladBlocks.frameSprite();
	}

	/** What this position is wearing, so break and step particles match the cladding. */
	@Override
	public int getTextureId(BlockView world, int x, int y, int z, int face) {
		// From the anchor: a door's upper half stores no cladding of its own. Connected textures read this too.
		int[] anchor = camoAnchor(world, x, y, z);
		return Camo.sprite(Camo.get(world, anchor[0], anchor[1], anchor[2]), face);
	}

	/**
	 * A clad block IS the block it wears, as far as tools, particles and sounds are concerned. RetroAPI
	 * takes it from here: the cladding decides which tool bites (on top of the axe the frame already
	 * answers to, never instead of it), what colour the debris is, and what it sounds like underfoot and
	 * when it breaks. A bare frame answers null and stays a wooden frame in all three.
	 */
	@Override
	public Block disguisedBlock(BlockView world, int x, int y, int z) {
		int[] anchor = camoAnchor(world, x, y, z);
		return Camo.blockOf(Camo.get(world, anchor[0], anchor[1], anchor[2]));
	}

	@Override
	public int disguisedMeta(BlockView world, int x, int y, int z) {
		int[] anchor = camoAnchor(world, x, y, z);
		return Camo.metaOf(Camo.get(world, anchor[0], anchor[1], anchor[2]));
	}

	/**
	 * Modern culling for the neighbour: its face against this side is hidden when this side is one full face
	 * (a slab's bottom, a stair's back) and the cladding is solid, or is the same block the neighbour is or wears
	 * (a glass slab on glass). A see-through cladding goes one further for its own material: a shape that only
	 * touches this side (a glass door's panel in a glass wall) still hides the neighbour's face, so the glass reads
	 * as one piece and the doorway's inner faces do not show through the door.
	 */
	@Override
	public boolean hidesFace(BlockView world, int x, int y, int z, int face, int ox, int oy, int oz) {
		int mine = cladAt(world, x, y, z);
		Block material = Camo.blockOf(mine);
		if (material == null || !touchesFace(world, x, y, z, face, false)) {
			return false;
		}
		boolean covers = touchesFace(world, x, y, z, face, true);
		if (covers && material.isOpaque()) {
			return true;
		}
		int id = world.getBlockId(ox, oy, oz);
		Block other = id > 0 && id < Block.BLOCKS.length ? Block.BLOCKS[id] : null;
		if (other == null) {
			return false;
		}
		int theirs = other instanceof CladBlock ? cladAt(world, ox, oy, oz) : Camo.encode(other, world.getBlockMeta(ox, oy, oz));
		return theirs == mine && (covers || !material.isOpaque());
	}

	private static int cladAt(BlockView world, int x, int y, int z) {
		Block block = Block.BLOCKS[world.getBlockId(x, y, z)];
		if (!(block instanceof CladBlock clad)) {
			return 0;
		}
		int[] anchor = clad.camoAnchor(world, x, y, z);
		return Camo.get(world, anchor[0], anchor[1], anchor[2]);
	}

	/** Connected textures: a face of any drawn box on this side, at this depth (a stair's step top at 0.5). */
	@Override
	public boolean hasFace(BlockView world, int x, int y, int z, int face, double plane) {
		for (VoxelBox b : renderBoxesAt(world, x, y, z)) {
			double at = switch (face) {
				case 0 -> b.minY();
				case 1 -> b.maxY();
				case 2 -> b.minZ();
				case 3 -> b.maxZ();
				case 4 -> b.minX();
				default -> b.maxX();
			};
			if (Math.abs(at - plane) < 1.0E-4) {
				return true;
			}
		}
		return false;
	}

	/** Whether a box of the drawn shape lies on this side of the cell: filling all of it when {@code full}. */
	private boolean touchesFace(BlockView world, int x, int y, int z, int face, boolean full) {
		for (VoxelBox b : renderBoxesAt(world, x, y, z)) {
			boolean onSide = switch (face) {
				case 0 -> b.minY() <= 0.0;
				case 1 -> b.maxY() >= 1.0;
				case 2 -> b.minZ() <= 0.0;
				case 3 -> b.maxZ() >= 1.0;
				case 4 -> b.minX() <= 0.0;
				default -> b.maxX() >= 1.0;
			};
			if (!onSide) {
				continue;
			}
			if (!full) {
				return true;
			}
			boolean x01 = b.minX() <= 0.0 && b.maxX() >= 1.0;
			boolean y01 = b.minY() <= 0.0 && b.maxY() >= 1.0;
			boolean z01 = b.minZ() <= 0.0 && b.maxZ() >= 1.0;
			if (face < 2 ? x01 && z01 : face < 4 ? x01 && y01 : y01 && z01) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Clad blocks draw in the terrain pass, which alpha-tests, so cladding a frame in glass or leaves
	 * gives a see-through block with no extra work. The translucent pass is for sorted, blended geometry
	 * and would cost the sort on every clad block in the world to serve the two vanilla blocks that use
	 * it.
	 */
	@Override
	public int getRenderLayer() {
		return 0;
	}

	// --- cladding lifecycle -------------------------------------------------------------------

	/**
	 * Every frame drop goes through here (slabs and doors override this and call up). A creative break
	 * drops nothing; beyond {@code afterBreak}, which RetroAPI already cancels, this catches the door's
	 * lower half dropping the door when its upper half is the one broken.
	 */
	@Override
	public void dropStacks(World world, int x, int y, int z, int meta, float chance) {
		if (com.periut.cladblocks.camo.CreativeBreak.covers(world, x, y, z)) {
			return;
		}
		super.dropStacks(world, x, y, z, meta, chance);
	}

	/**
	 * Where the cladding for this position is actually stored. Every clad block keeps it at its own
	 * position except the door, whose two halves share the lower one, so breaking a door drops its
	 * cladding once rather than twice.
	 */
	public int[] camoAnchor(BlockView world, int x, int y, int z) {
		return new int[]{x, y, z};
	}

	/** Whether this position accepts cladding right now. The door's upper half defers to its lower. */
	public boolean canClad(World world, int x, int y, int z) {
		return true;
	}

	// --- placement ----------------------------------------------------------------------------

	/**
	 * A chance to answer the click without placing anything: what turns a second slab into a whole
	 * block instead of a slab in the next block along. Called on the block that was clicked, before
	 * the placement position is worked out.
	 *
	 * @return true when the click has been dealt with and one item should be consumed
	 */
	public boolean absorbPlacement(World world, int x, int y, int z, Hit hit) {
		return false;
	}

	/** Whether {@link #absorbPlacement} would take this click, changing nothing. */
	public boolean wouldAbsorb(World world, int x, int y, int z, Hit hit) {
		return false;
	}

	/**
	 * Whether a placement aimed INTO this position (the block beyond the clicked face, as modern
	 * Minecraft places a slab into a space already holding the other half) would fill this block out.
	 * The hit is on the clicked block, which shares this position's row/column along the placement axis.
	 */
	public boolean wouldFill(World world, int x, int y, int z, Hit hit) {
		return false;
	}

	/** Fills this block out after {@link #wouldFill} said yes: the second half joins the first. */
	public void fill(World world, int x, int y, int z) {
	}

	/**
	 * Puts this block in the world with the state the click asks for. Overridden by the door, which is
	 * two blocks and either places both or neither.
	 *
	 * @return true when something was placed
	 */
	public boolean placeAt(World world, int x, int y, int z, Hit hit) {
		if (!world.setBlock(x, y, z, this.id)) {
			return false;
		}
		RetroBlockState state = placementState(world, x, y, z, hit);
		if (state != null) {
			RetroStates.set(world, x, y, z, state);
		}
		return true;
	}

	/** The state this block takes for a click, or null to keep the default. */
	protected RetroBlockState placementState(World world, int x, int y, int z, Hit hit) {
		return null;
	}

	/**
	 * Everything a placement needs to know about the click that caused it: which face, where on it, and
	 * who swung. b1.7.3's item hooks carry the face and nothing else, so the point on it is recovered
	 * from the player's own eye ray. See {@code com.periut.cladblocks.util.Hits}.
	 */
	public static final class Hit {
		public final net.minecraft.entity.player.PlayerEntity player;
		/** Vanilla face index of the clicked side: 0 bottom, 1 top, 2 north, 3 south, 4 west, 5 east. */
		public final int side;
		/** Where on the clicked block the ray landed, in block-local 0 to 1 coordinates. */
		public final double x;
		public final double y;
		public final double z;

		public Hit(net.minecraft.entity.player.PlayerEntity player, int side, double x, double y, double z) {
			this.player = player;
			this.side = side;
			this.x = x;
			this.y = y;
			this.z = z;
		}
	}
}
