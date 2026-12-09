package com.periut.cladblocks.block;

import com.periut.cladblocks.block.CladProperties.SlabType;
import com.periut.cladblocks.shape.Boxes;
import com.periut.retroapi.state.RetroBlockState;
import com.periut.retroapi.state.RetroStates;
import com.periut.retroapi.voxelshapes.VoxelBox;
import net.minecraft.block.material.Material;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * A slab that knows which half of the block it is in, and that two of them make a whole one.
 *
 * <p>Beta's slab only ever sits on the floor; a ceiling slab is one of those things you notice the
 * absence of the moment you try to build with it. Placement reads where on the face you clicked, so a
 * slab put on the underside of an overhang stays up there.
 */
public class CladSlabBlock extends CladBlock {

	public CladSlabBlock(int id) {
		super(id, Material.WOOD);
		shapes(new VoxelBox[][]{
			{Boxes.px(0, 0, 0, 16, 8, 16)},   // BOTTOM
			{Boxes.px(0, 8, 0, 16, 16, 16)},  // TOP
			{Boxes.FULL},                     // DOUBLE
		});
	}

	@Override
	public int shapeKey(BlockView world, int x, int y, int z) {
		return stateAt(world, x, y, z).get(CladProperties.SLAB_TYPE).ordinal();
	}

	@Override
	public int itemShapeKey() {
		return SlabType.BOTTOM.ordinal();
	}

	/** The type a slab takes when placed against a face at a given height. */
	public static SlabType placementType(int side, double hitY) {
		if (side == 1) {
			return SlabType.BOTTOM;
		}
		if (side == 0) {
			return SlabType.TOP;
		}
		return hitY > 0.5 ? SlabType.TOP : SlabType.BOTTOM;
	}

	/**
	 * A second slab fills out the first rather than starting a new one in the block beyond, the vanilla
	 * rule. It keeps whatever the first was clad in, so a half slab already dressed as stone becomes a
	 * whole one dressed as stone.
	 */
	@Override
	public boolean wouldAbsorb(World world, int x, int y, int z, Hit hit) {
		RetroBlockState state = RetroStates.get(world, x, y, z);
		if (state == null || state.getBlock() != this) {
			return false;
		}
		SlabType here = state.get(CladProperties.SLAB_TYPE);
		// The slab's own inner face (the top of a floor slab, the underside of a ceiling one) is where the
		// missing half goes, whatever placementType would make of a click there.
		if (here == SlabType.BOTTOM && hit.side == 1 || here == SlabType.TOP && hit.side == 0) {
			return true;
		}
		return here != SlabType.DOUBLE && here != placementType(hit.side, hit.y);
	}

	/** A slab placed into this space takes the half this one leaves free. */
	@Override
	public boolean wouldFill(World world, int x, int y, int z, Hit hit) {
		RetroBlockState state = RetroStates.get(world, x, y, z);
		if (state == null || state.getBlock() != this) {
			return false;
		}
		SlabType here = state.get(CladProperties.SLAB_TYPE);
		SlabType placed = placementType(hit.side, hit.y);
		return here == SlabType.BOTTOM && placed == SlabType.TOP || here == SlabType.TOP && placed == SlabType.BOTTOM;
	}

	@Override
	public void fill(World world, int x, int y, int z) {
		RetroBlockState state = RetroStates.get(world, x, y, z);
		RetroStates.set(world, x, y, z, state.with(CladProperties.SLAB_TYPE, SlabType.DOUBLE));
	}

	@Override
	public boolean absorbPlacement(World world, int x, int y, int z, Hit hit) {
		if (!wouldAbsorb(world, x, y, z, hit)) {
			return false;
		}
		RetroBlockState state = RetroStates.get(world, x, y, z);
		RetroStates.set(world, x, y, z, state.with(CladProperties.SLAB_TYPE, SlabType.DOUBLE));
		return true;
	}

	@Override
	protected RetroBlockState placementState(World world, int x, int y, int z, Hit hit) {
		return RetroStates.getDefault(this)
			.with(CladProperties.SLAB_TYPE, placementType(hit.side, hit.y));
	}

	/** A whole block is two slabs, and gives both back. */
	@Override
	public void dropStacks(World world, int x, int y, int z, int meta, float chance) {
		super.dropStacks(world, x, y, z, meta, chance);
		if (RetroStates.fromIndex(this, meta).get(CladProperties.SLAB_TYPE) == SlabType.DOUBLE) {
			super.dropStacks(world, x, y, z, meta, chance);
		}
	}
}
