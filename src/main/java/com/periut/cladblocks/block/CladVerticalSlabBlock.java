package com.periut.cladblocks.block;

import com.periut.cladblocks.shape.Boxes;
import com.periut.retroapi.state.RetroBlockState;
import com.periut.retroapi.state.RetroFacing;
import com.periut.retroapi.state.RetroStates;
import com.periut.retroapi.voxelshapes.VoxelBox;
import net.minecraft.block.material.Material;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * A slab stood on its edge: half a block, split down the middle instead of across.
 *
 * <p>The one shape here with no vanilla ancestor at any version. It fills the gap a horizontal slab
 * leaves, which is every wall that wants to be half a block thick, and it behaves the way you would guess
 * from the horizontal one: it takes the side of the block you clicked, and a second one facing the other
 * way fills the block out.
 */
public class CladVerticalSlabBlock extends CladBlock {

	private static final RetroFacing[] FACINGS = RetroFacing.values();

	public CladVerticalSlabBlock(int id) {
		super(id, Material.WOOD);
		VoxelBox[][] table = new VoxelBox[FACINGS.length * 2][];
		for (RetroFacing facing : FACINGS) {
			table[key(facing, false)] = new VoxelBox[]{Boxes.half(facing, 0, 16)};
			table[key(facing, true)] = new VoxelBox[]{Boxes.FULL};
		}
		shapes(table);
	}

	private static int key(RetroFacing facing, boolean doubled) {
		return facing.ordinal() * 2 + (doubled ? 1 : 0);
	}

	@Override
	public int shapeKey(BlockView world, int x, int y, int z) {
		RetroBlockState state = stateAt(world, x, y, z);
		return key(state.get(CladProperties.FACING), state.get(CladProperties.DOUBLED));
	}

	@Override
	public int itemShapeKey() {
		return key(RetroFacing.WEST, false);
	}

	/**
	 * Which side a vertical slab takes when placed. Clicking the side of a block puts the slab against
	 * it; clicking a top or bottom face has no side to speak of, so it takes the near half of the block
	 * from where you clicked, the way a horizontal slab reads the height of a hit.
	 */
	public static RetroFacing placementFacing(int side, double hitX, double hitZ) {
		switch (side) {
			case 2: return RetroFacing.SOUTH;
			case 3: return RetroFacing.NORTH;
			case 4: return RetroFacing.EAST;
			case 5: return RetroFacing.WEST;
			default:
				double fromX = Math.min(hitX, 1.0 - hitX);
				double fromZ = Math.min(hitZ, 1.0 - hitZ);
				if (fromX < fromZ) {
					return hitX < 0.5 ? RetroFacing.WEST : RetroFacing.EAST;
				}
				return hitZ < 0.5 ? RetroFacing.NORTH : RetroFacing.SOUTH;
		}
	}

	/** A second vertical slab facing the other way fills the first out, as two horizontal ones do. */
	@Override
	public boolean wouldAbsorb(World world, int x, int y, int z, Hit hit) {
		RetroBlockState state = RetroStates.get(world, x, y, z);
		if (state == null || state.getBlock() != this || state.get(CladProperties.DOUBLED)) {
			return false;
		}
		RetroFacing facing = state.get(CladProperties.FACING);
		// The slab's own inner face (the side looking into the empty half) is where the missing half goes.
		if (hit.side >= 2 && placementFacing(hit.side, hit.x, hit.z) == facing) {
			return true;
		}
		return facing == placementFacing(hit.side, hit.x, hit.z).opposite();
	}

	/** A vertical slab placed into this space takes the half this one leaves free. */
	@Override
	public boolean wouldFill(World world, int x, int y, int z, Hit hit) {
		RetroBlockState state = RetroStates.get(world, x, y, z);
		if (state == null || state.getBlock() != this || state.get(CladProperties.DOUBLED)) {
			return false;
		}
		return placementFacing(hit.side, hit.x, hit.z) == state.get(CladProperties.FACING).opposite();
	}

	@Override
	public void fill(World world, int x, int y, int z) {
		RetroBlockState state = RetroStates.get(world, x, y, z);
		RetroStates.set(world, x, y, z, state.with(CladProperties.DOUBLED, Boolean.TRUE));
	}

	@Override
	public boolean absorbPlacement(World world, int x, int y, int z, Hit hit) {
		if (!wouldAbsorb(world, x, y, z, hit)) {
			return false;
		}
		RetroBlockState state = RetroStates.get(world, x, y, z);
		RetroStates.set(world, x, y, z, state.with(CladProperties.DOUBLED, Boolean.TRUE));
		return true;
	}

	@Override
	protected RetroBlockState placementState(World world, int x, int y, int z, Hit hit) {
		return RetroStates.getDefault(this)
			.with(CladProperties.FACING, placementFacing(hit.side, hit.x, hit.z));
	}

	/** A whole block is two slabs, and gives both back. */
	@Override
	public void dropStacks(World world, int x, int y, int z, int meta, float chance) {
		super.dropStacks(world, x, y, z, meta, chance);
		if (RetroStates.fromIndex(this, meta).get(CladProperties.DOUBLED)) {
			super.dropStacks(world, x, y, z, meta, chance);
		}
	}
}
