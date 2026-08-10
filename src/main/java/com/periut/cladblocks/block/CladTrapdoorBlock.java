package com.periut.cladblocks.block;

import com.periut.cladblocks.block.CladProperties.Half;
import com.periut.cladblocks.shape.Boxes;
import com.periut.retroapi.state.RetroBlockState;
import com.periut.retroapi.state.RetroFacing;
import com.periut.retroapi.state.RetroStates;
import com.periut.retroapi.voxelshapes.VoxelBox;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * A trapdoor that can hang from a ceiling as well as sit on a floor.
 *
 * <p>Beta's trapdoor is always at the bottom of its block, so a hatch in a ceiling has a three pixel step
 * you cannot see. The {@code half} property is the fix, and placement reads which face you clicked and
 * where on it, exactly as the stairs and slabs do.
 *
 * <p>Closed it is a plate against the floor or ceiling; open it stands against the wall it hangs from,
 * which is the side you clicked to place it.
 */
public class CladTrapdoorBlock extends CladBlock {

	private static final RetroFacing[] FACINGS = RetroFacing.values();
	private static final double THICKNESS = 3;

	public CladTrapdoorBlock(int id) {
		super(id, Material.WOOD);
		VoxelBox[][] table = new VoxelBox[FACINGS.length * 4][];
		for (RetroFacing facing : FACINGS) {
			VoxelBox bottom = Boxes.px(0, 0, 0, 16, THICKNESS, 16);
			VoxelBox top = Boxes.flipY(bottom);
			// Open, the leaf swings up against the block it hangs from, which is the one on the
			// side its facing names.
			VoxelBox standing = Boxes.plate(facing, THICKNESS);
			table[key(facing, Half.BOTTOM, false)] = new VoxelBox[]{bottom};
			table[key(facing, Half.TOP, false)] = new VoxelBox[]{top};
			table[key(facing, Half.BOTTOM, true)] = new VoxelBox[]{standing};
			table[key(facing, Half.TOP, true)] = new VoxelBox[]{standing};
		}
		shapes(table);
	}

	private static int key(RetroFacing facing, Half half, boolean open) {
		return facing.ordinal() * 4 + half.ordinal() * 2 + (open ? 1 : 0);
	}

	@Override
	public int shapeKey(BlockView world, int x, int y, int z) {
		RetroBlockState state = stateAt(world, x, y, z);
		return key(state.get(CladProperties.FACING), state.get(CladProperties.HALF),
			state.get(CladProperties.OPEN));
	}

	@Override
	public int itemShapeKey() {
		return key(RetroFacing.NORTH, Half.BOTTOM, false);
	}

	/**
	 * Which wall the trapdoor hangs from.
	 *
	 * <p>The face you click is the face of the block you clicked, so the trapdoor lands in the space on
	 * the OTHER side of it and the wall it hangs from is behind it. Clicking a block's north face puts
	 * the trapdoor to the north of that block, with the block on its south side, so it hangs south and
	 * swings open to the north. Reading the clicked side as the facing directly, rather than its
	 * opposite, hangs every trapdoor off the wrong edge and swings it the wrong way.
	 *
	 * <p>Clicking a floor or ceiling leaves nothing to hang from, so it takes the wall behind the player.
	 */
	public static RetroFacing placementFacing(int side, float placerYaw) {
		switch (side) {
			case 2: return RetroFacing.SOUTH;
			case 3: return RetroFacing.NORTH;
			case 4: return RetroFacing.EAST;
			case 5: return RetroFacing.WEST;
			default: return RetroFacing.fromYaw(placerYaw).opposite();
		}
	}

	/** Which half of its block the trapdoor sits in: the far half of the face you clicked. */
	public static Half placementHalf(int side, double hitY) {
		if (side == 0) {
			return Half.TOP;
		}
		if (side == 1) {
			return Half.BOTTOM;
		}
		return hitY > 0.5 ? Half.TOP : Half.BOTTOM;
	}

	@Override
	protected RetroBlockState placementState(World world, int x, int y, int z, Hit hit) {
		return RetroStates.getDefault(this)
			.with(CladProperties.FACING, placementFacing(hit.side, hit.player.yaw))
			.with(CladProperties.HALF, placementHalf(hit.side, hit.y));
	}

	@Override
	public boolean onUse(World world, int x, int y, int z, PlayerEntity player) {
		RetroBlockState state = RetroStates.get(world, x, y, z);
		if (state == null || state.getBlock() != this) {
			return true;
		}
		boolean open = !state.get(CladProperties.OPEN);
		RetroStates.set(world, x, y, z, state.with(CladProperties.OPEN, open));
		world.playSound(x + 0.5, y + 0.5, z + 0.5, "random.door_open", 1.0F, world.random.nextFloat() * 0.1F + 0.9F);
		return true;
	}
}
