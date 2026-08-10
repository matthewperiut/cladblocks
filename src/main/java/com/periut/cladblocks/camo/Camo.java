package com.periut.cladblocks.camo;

import com.periut.cladblocks.CladBlocks;
import com.periut.cladblocks.block.CladBlock;
import com.periut.retroapi.storage.RetroBlockData;
import com.periut.retroapi.storage.RetroBlockDataType;
import net.minecraft.block.Block;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.material.Material;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * The cladding itself: which block a clad block is wearing, and everything that follows from that.
 *
 * <p>The value is a RetroAPI block reference stored per position - a block id and a metadata value, and
 * nothing else. That is the whole state of a clad block's appearance, which is why this can be a 16-bit
 * number in a sparse map rather than a block entity: a wall of ten thousand clad blocks costs ten
 * thousand map entries and no per-tick work at all.
 *
 * <p>Zero means bare. That falls out of the storage contract (an unset position reads 0) and is also the
 * truth: block id 0 is air, and a clad block wearing air is a clad block wearing nothing.
 */
public final class Camo {

	/**
	 * The data type. Registered as a block <em>reference</em>, not a raw int: a runtime block id belongs
	 * to the installed mod set, so saving one verbatim would mean a build silently re-clads itself the
	 * first time someone adds a mod. RetroAPI writes these through a per-chunk string palette instead.
	 */
	public static final RetroBlockDataType TYPE = RetroBlockData.registerBlockRef(CladBlocks.id("camo"));

	private Camo() {}

	// --- reading ------------------------------------------------------------------------------

	/** The packed reference at a position, or 0 when the block there is bare. */
	public static int get(BlockView world, int x, int y, int z) {
		return RetroBlockData.get(world, x, y, z, TYPE);
	}

	/** The block a position is clad in, or null when it is bare. */
	public static Block blockOf(int value) {
		int id = RetroBlockData.blockRefId(value);
		if (id <= 0 || id >= Block.BLOCKS.length) {
			return null;
		}
		return Block.BLOCKS[id];
	}

	/** The metadata of the block a position is clad in (wool colour, log species, ...). */
	public static int metaOf(int value) {
		return RetroBlockData.blockRefMeta(value);
	}

	/**
	 * The sprite to draw on one face of a clad block. Falls back to the bare frame sprite, so a single
	 * call covers both the clad and the un-clad case.
	 *
	 * <p>Deliberately {@code getTexture(face, meta)} and not {@code getTextureId(world, x, y, z, face)}:
	 * the second asks the camo block what it looks like <em>at this position</em>, and a grass block
	 * asked that question at a stair's position starts inspecting the stair's neighbours. The static form
	 * is the block's own idea of itself, which is what cladding means.
	 */
	public static int sprite(int value, int face) {
		Block block = blockOf(value);
		if (block == null) {
			return CladBlocks.frameSprite();
		}
		return block.getTexture(face, metaOf(value));
	}

	// --- writing ------------------------------------------------------------------------------

	/**
	 * Clads a position. The position is re-rendered and, on a dedicated server, the change is sent to
	 * everyone who can see it; RetroAPI's data store does both.
	 */
	public static void set(World world, int x, int y, int z, int value) {
		RetroBlockData.set(world, x, y, z, TYPE, value);
	}

	/** Packs a block and metadata into a stored reference. */
	public static int encode(Block block, int meta) {
		return RetroBlockData.encodeBlockRef(block.id, meta);
	}

	// --- what may be worn ---------------------------------------------------------------------

	/**
	 * Whether a stack can be used as cladding, and the reference it would produce - 0 for "no".
	 *
	 * <p>The rule is one question: does this block know how to be a plain cube? Everything drawn as a
	 * standard block has a texture per face and nothing else, which is exactly what a clad block can
	 * repeat over its own geometry. A torch, a fence or a chest does not - its look lives in a renderer
	 * and a block entity, neither of which survives being copied onto someone else's boxes.
	 *
	 * <p>Glass, leaves and ice all pass, and are the interesting cases: clad blocks draw in the terrain
	 * pass, which alpha-tests, so a see-through camo stays see-through.
	 */
	public static int fromStack(ItemStack stack) {
		if (stack == null || stack.count <= 0) {
			return 0;
		}
		Item item = stack.getItem();
		if (!(item instanceof BlockItem blockItem)) {
			return 0;
		}
		int blockId = blockItem.blockId;
		if (blockId <= 0 || blockId >= Block.BLOCKS.length) {
			return 0;
		}
		Block block = Block.BLOCKS[blockId];
		if (!isCladdable(block)) {
			return 0;
		}
		return encode(block, stack.getDamage() & 0xF);
	}

	/** Whether a block may be worn as cladding. See {@link #fromStack} for why the rule is what it is. */
	public static boolean isCladdable(Block block) {
		if (block == null || block instanceof CladBlock) {
			return false;
		}
		if (block instanceof BlockWithEntity || Block.BLOCKS_WITH_ENTITY[block.id]) {
			return false;
		}
		Material material = block.material;
		if (material == Material.WATER || material == Material.LAVA || material == Material.AIR) {
			return false;
		}
		// isFullCube, not getRenderType() == 0: the render type is a client-only method, and this test runs
		// on the server every time someone right-clicks a frame. isFullCube is the same question asked of
		// data the server has, and asked more tightly - it is render type 0 minus the blocks that use the
		// standard renderer on a shape that is not a cube (trapdoor, farmland, snow layer, button, half
		// slab), none of which a clad block could repeat over its own geometry anyway.
		return block.isFullCube();
	}

	/** The stack a clad position gives back when its cladding is removed. Null when it is bare. */
	public static ItemStack dropFor(int value) {
		Block block = blockOf(value);
		if (block == null) {
			return null;
		}
		return new ItemStack(block.id, 1, metaOf(value));
	}
}
