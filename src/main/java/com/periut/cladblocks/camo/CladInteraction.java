package com.periut.cladblocks.camo;

import com.periut.cladblocks.block.CladBlock;
import com.periut.retroapi.register.block.event.BlockUseCallback;
import com.periut.retroapi.world.event.BlockSetCallback;
import com.periut.retroapi.sound.api.RetroWorldSounds;
import net.minecraft.block.Block;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * How a block gets dressed, and gives its clothes back.
 *
 * <p>One gesture, and it is the one a player will try first: hold a block and right-click to put it on.
 * Nothing else changes, so a clad door still opens when you click it with a pickaxe or a torch or nothing
 * at all.
 *
 * <p>Cladding is a one-time decision. A frame that is already wearing something ignores the gesture
 * entirely: no swap, no strip, nothing consumed. Changing your mind means breaking the block, which hands
 * back the frame and the cladding both, so nothing is ever lost by having to.
 */
public final class CladInteraction {

	private CladInteraction() {}

	public static void register() {
		BlockUseCallback.EVENT.register(CladInteraction::onUse);
		BlockSetCallback.EVENT.register(CladInteraction::onBlockReplaced);
	}

	/**
	 * Right-click on a clad block. Runs before the block's own {@code onUse}, and only claims the click
	 * when it is actually a cladding gesture, so the door and the trapdoor keep theirs.
	 */
	private static BlockUseCallback.Result onUse(PlayerEntity player, World world, ItemStack held,
			int x, int y, int z, int face) {
		int id = world.getBlockId(x, y, z);
		if (id <= 0 || id >= Block.BLOCKS.length || !(Block.BLOCKS[id] instanceof CladBlock clad)) {
			return BlockUseCallback.Result.PASS;
		}

		int[] anchor = clad.camoAnchor(world, x, y, z);
		int ax = anchor[0];
		int ay = anchor[1];
		int az = anchor[2];
		// Already dressed: the click is not ours. Passing rather than claiming it matters, because the
		// block's own onUse still needs to see it, so a clad door you have finished building still opens
		// when you right-click it holding a stack of dirt.
		if (Camo.get(world, ax, ay, az) != 0) {
			return BlockUseCallback.Result.PASS;
		}

		int wanted = Camo.fromStack(held);
		if (wanted == 0) {
			return BlockUseCallback.Result.PASS;
		}
		if (!clad.canClad(world, ax, ay, az)) {
			return BlockUseCallback.Result.PASS;
		}

		if (!world.isRemote) {
			Camo.set(world, ax, ay, az, wanted);
			held.count--;
			if (held.count <= 0) {
				player.inventory.main[player.inventory.selectedSlot] = null;
			}
		} else {
			// A dedicated server's client: show the cladding now when RetroNetwork will confirm it (the server's
			// block data sync) or put the bare frame back. The stack is the server's to take.
			PredictBridge.predict(world, ax, ay, az, () -> Camo.set(world, ax, ay, az, wanted));
		}
		// The material's place sound, as placing that block would make. Both sides run this: the acting client
		// plays it at the click and the server sends it to everyone else (never back to the actor).
		Block worn = Camo.blockOf(wanted);
		if (worn != null && worn.soundGroup != null) {
			RetroWorldSounds.playFromServer(world, player, ax + 0.5, ay + 0.5, az + 0.5, worn.soundGroup.getSound(),
				(worn.soundGroup.volume + 1.0F) / 2.0F, worn.soundGroup.pitch * 0.8F);
		}
		return BlockUseCallback.Result.SUCCESS;
	}

	/**
	 * A clad block leaving the world takes its cladding with it, and gives it back.
	 *
	 * <p>Hooked on the block set rather than on a break: this fires before the position is touched, which
	 * is the only moment the cladding is still readable, and it covers every way a block can go, mined,
	 * exploded, replaced, not just the one a player caused.
	 */
	private static boolean onBlockReplaced(World world, int x, int y, int z, int newId, int meta) {
		if (world.isRemote) {
			return false;
		}
		int oldId = world.getBlockId(x, y, z);
		if (oldId == newId || oldId <= 0 || oldId >= Block.BLOCKS.length) {
			return false;
		}
		if (!(Block.BLOCKS[oldId] instanceof CladBlock clad)) {
			return false;
		}
		// The door keeps one cladding for two blocks; only the half that owns it drops it.
		int[] anchor = clad.camoAnchor(world, x, y, z);
		if (anchor[0] != x || anchor[1] != y || anchor[2] != z) {
			return false;
		}
		// A creative player's break gives nothing back (CreativeBreak); the cladding goes with the block.
		ItemStack worn = CreativeBreak.covers(world, x, y, z) ? null : Camo.dropFor(Camo.get(world, x, y, z));
		if (worn != null) {
			drop(world, x, y, z, worn);
		}
		return false;
	}

	private static void drop(World world, int x, int y, int z, ItemStack stack) {
		float jitter = world.random.nextFloat() * 0.7F + 0.15F;
		ItemEntity entity = new ItemEntity(world, x + jitter, y + jitter, z + jitter, stack);
		entity.pickupDelay = 10;
		world.spawnEntity(entity);
	}
}
