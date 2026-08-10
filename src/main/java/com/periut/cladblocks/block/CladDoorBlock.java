package com.periut.cladblocks.block;

import com.periut.cladblocks.block.CladProperties.DoorHalf;
import com.periut.cladblocks.block.CladProperties.Hinge;
import com.periut.cladblocks.shape.Boxes;
import com.periut.retroapi.state.RetroBlockState;
import com.periut.retroapi.state.RetroFacing;
import com.periut.retroapi.state.RetroStates;
import com.periut.retroapi.voxelshapes.VoxelBox;
import net.minecraft.block.Block;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.block.material.Material;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * A two block door with a hinge on the side you asked for, so a pair of them opens as double doors.
 *
 * <p>Beta's door has no hinge property: every door hangs the same way, and a double doorway opens like a
 * pair of shutters going the same direction. The hinge is decided at placement from where on the block
 * you clicked, and from any door already standing next to it, which is what makes two doors placed side
 * by side mirror each other.
 *
 * <p>The cladding for both halves lives on the lower one. Two halves are one door, and one door should
 * take one block to clad and give one block back when it breaks.
 */
public class CladDoorBlock extends CladBlock {

	private static final RetroFacing[] FACINGS = RetroFacing.values();
	private static final double THICKNESS = 3;

	public CladDoorBlock(int id) {
		super(id, Material.WOOD);
		VoxelBox[][] table = new VoxelBox[FACINGS.length * 4][];
		for (RetroFacing facing : FACINGS) {
			for (Hinge hinge : Hinge.values()) {
				// Closed, the panel fills the doorway on the near side, the one the placer stood on.
				table[key(facing, hinge, false)] =
					new VoxelBox[]{Boxes.plate(facing.opposite(), THICKNESS)};
				// Open, it has swung ninety degrees about its hinge and lies against that edge.
				table[key(facing, hinge, true)] =
					new VoxelBox[]{Boxes.plate(hingeSide(facing, hinge), THICKNESS)};
			}
		}
		shapes(table);
	}

	private static int key(RetroFacing facing, Hinge hinge, boolean open) {
		return facing.ordinal() * 4 + hinge.ordinal() * 2 + (open ? 1 : 0);
	}

	/** The edge the door turns on, as seen from in front of it. */
	private static RetroFacing hingeSide(RetroFacing facing, Hinge hinge) {
		return hinge == Hinge.LEFT ? facing.rotateLeft() : facing.rotateRight();
	}

	@Override
	public int shapeKey(BlockView world, int x, int y, int z) {
		RetroBlockState state = stateAt(world, x, y, z);
		return key(state.get(CladProperties.FACING), state.get(CladProperties.HINGE),
			state.get(CladProperties.OPEN));
	}

	@Override
	public int itemShapeKey() {
		return key(RetroFacing.NORTH, Hinge.LEFT, false);
	}

	// --- the two halves are one door ----------------------------------------------------------

	/** True when this position holds the upper half of a door. */
	public boolean isUpper(BlockView world, int x, int y, int z) {
		return stateAt(world, x, y, z).get(CladProperties.DOOR_HALF) == DoorHalf.UPPER;
	}

	@Override
	public int[] camoAnchor(BlockView world, int x, int y, int z) {
		return isUpper(world, x, y, z) ? new int[]{x, y - 1, z} : new int[]{x, y, z};
	}

	@Override
	public boolean onUse(World world, int x, int y, int z, PlayerEntity player) {
		int lowerY = isUpper(world, x, y, z) ? y - 1 : y;
		toggle(world, x, lowerY, z);
		return true;
	}

	/** Swings both halves of a door together, and makes the noise. */
	public void toggle(World world, int x, int lowerY, int z) {
		RetroBlockState lower = RetroStates.get(world, x, lowerY, z);
		if (lower == null || lower.getBlock() != this) {
			return;
		}
		boolean open = !lower.get(CladProperties.OPEN);
		RetroStates.set(world, x, lowerY, z, lower.with(CladProperties.OPEN, open));

		RetroBlockState upper = RetroStates.get(world, x, lowerY + 1, z);
		if (upper != null && upper.getBlock() == this) {
			RetroStates.set(world, x, lowerY + 1, z, upper.with(CladProperties.OPEN, open));
		}
		world.playSound(x + 0.5, lowerY + 0.5, z + 0.5, "random.door_open", 1.0F,
			world.random.nextFloat() * 0.1F + 0.9F);
	}

	/**
	 * A half door is not a door. When one half goes, so does the other, and the pair drops a single
	 * item from the lower position.
	 */
	@Override
	public void neighborUpdate(World world, int x, int y, int z, int neighborId) {
		RetroBlockState state = RetroStates.get(world, x, y, z);
		if (state == null || state.getBlock() != this) {
			return;
		}
		if (state.get(CladProperties.DOOR_HALF) == DoorHalf.UPPER) {
			// The upper half is scenery; it goes quietly when its lower half does, and the lower half
			// is what drops the item.
			if (world.getBlockId(x, y - 1, z) != this.id) {
				world.setBlock(x, y, z, 0);
			}
			return;
		}

		boolean topGone = world.getBlockId(x, y + 1, z) != this.id;
		int belowId = world.getBlockId(x, y - 1, z);
		Block below = (belowId > 0 && belowId < Block.BLOCKS.length) ? Block.BLOCKS[belowId] : null;
		boolean unsupported = below == null || !below.material.isSolid();

		if (topGone || unsupported) {
			int meta = state.getIndex();
			world.setBlock(x, y, z, 0);
			// Always drop, whichever half the player actually hit. Only the lower half is worth an item,
			// so when the upper one is broken it drops nothing and this is the door's only chance to be
			// given back. Breaking the lower half directly cannot double up: that removes this block, so
			// this method never runs for it, and the drop comes from the ordinary break path instead.
			dropStacks(world, x, y, z, meta, 1.0F);
		}
	}

	/** Only the lower half is worth an item; the upper is the same door seen from higher up. */
	@Override
	public void dropStacks(World world, int x, int y, int z, int meta, float chance) {
		if (RetroStates.fromIndex(this, meta).get(CladProperties.DOOR_HALF) == DoorHalf.UPPER) {
			return;
		}
		super.dropStacks(world, x, y, z, meta, chance);
	}

	// --- placement ----------------------------------------------------------------------------

	/**
	 * A door is two blocks and goes up as one. If the upper block is not free, nothing is placed at all,
	 * rather than leaving half a door standing until the next neighbour update tears it down.
	 */
	@Override
	public boolean placeAt(World world, int x, int y, int z, Hit hit) {
		if (!canStandAt(world, x, y, z)) {
			return false;
		}
		RetroFacing facing = RetroFacing.fromYaw(hit.player.yaw).opposite();
		Hinge hinge = placementHinge(world, x, y, z, facing, hit.x, hit.z);

		RetroBlockState lower = RetroStates.getDefault(this)
			.with(CladProperties.FACING, facing)
			.with(CladProperties.HINGE, hinge)
			.with(CladProperties.DOOR_HALF, DoorHalf.LOWER);

		// Both halves go in with their state already set and NOTHING notified, then the neighbours are
		// told once, about a door that is already whole.
		//
		// Placing them the obvious way does not work, and fails by silently placing nothing at all. Any
		// setBlock or state write notifies the neighbours, and the block one above is a neighbour: it
		// would run neighborUpdate while its own state was still the default, whose half is LOWER, so it
		// would look for its partner ABOVE itself, find air, conclude the door was broken and remove
		// itself. The real lower half then loses its top on the next update and follows it. A door needs
		// to exist completely before anything is allowed to ask whether it is complete.
		RetroStates.placeWithoutNotifyingNeighbors(world, x, y, z, lower);
		RetroStates.placeWithoutNotifyingNeighbors(world, x, y + 1, z,
			lower.with(CladProperties.DOOR_HALF, DoorHalf.UPPER));

		if (world.getBlockId(x, y, z) != this.id || world.getBlockId(x, y + 1, z) != this.id) {
			return false;
		}
		world.notifyNeighbors(x, y, z, this.id);
		world.notifyNeighbors(x, y + 1, z, this.id);
		return true;
	}

	/** Whether a door can stand here: two free blocks on something solid. */
	public boolean canStandAt(World world, int x, int y, int z) {
		if (y < 1 || y > 126) {
			return false;
		}
		if (!isReplaceable(world, x, y, z) || !isReplaceable(world, x, y + 1, z)) {
			return false;
		}
		int belowId = world.getBlockId(x, y - 1, z);
		if (belowId <= 0 || belowId >= Block.BLOCKS.length) {
			return false;
		}
		Block below = Block.BLOCKS[belowId];
		return below != null && below.material.isSolid();
	}

	private static boolean isReplaceable(World world, int x, int y, int z) {
		int id = world.getBlockId(x, y, z);
		if (id == 0) {
			return true;
		}
		Block block = Block.BLOCKS[id];
		return block != null && block.material.isReplaceable();
	}

	/**
	 * Which way a door hangs. A door already standing beside this one, on the same axis and facing the
	 * same way, takes the other hinge so the two open outward together; otherwise the hinge goes on the
	 * side of the doorway you clicked nearest.
	 */
	public Hinge placementHinge(World world, int x, int y, int z, RetroFacing facing, double hitX, double hitZ) {
		RetroFacing left = facing.rotateLeft();
		RetroFacing right = facing.rotateRight();

		Hinge beside = hingeOfDoorAt(world, x + left.offsetX(), y, z + left.offsetZ(), facing);
		if (beside == Hinge.RIGHT) {
			return Hinge.LEFT;
		}
		beside = hingeOfDoorAt(world, x + right.offsetX(), y, z + right.offsetZ(), facing);
		if (beside == Hinge.LEFT) {
			return Hinge.RIGHT;
		}

		// Which side of the doorway the click landed on, measured across the door rather than through it.
		double across = (facing == RetroFacing.NORTH || facing == RetroFacing.SOUTH) ? hitX : hitZ;
		boolean nearLeft = (left == RetroFacing.WEST || left == RetroFacing.NORTH) == (across < 0.5);
		return nearLeft ? Hinge.LEFT : Hinge.RIGHT;
	}

	private Hinge hingeOfDoorAt(World world, int x, int y, int z, RetroFacing facing) {
		if (world.getBlockId(x, y, z) != this.id) {
			return null;
		}
		RetroBlockState state = RetroStates.get(world, x, y, z);
		if (state == null || state.getBlock() != this || state.get(CladProperties.FACING) != facing) {
			return null;
		}
		return state.get(CladProperties.HINGE);
	}
}
