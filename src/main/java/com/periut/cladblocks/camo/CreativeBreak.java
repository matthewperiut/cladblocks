package com.periut.cladblocks.camo;

import com.periut.cladblocks.block.CladBlock;
import com.periut.retroapi.gamemode.RetroGameMode;
import com.periut.retroapi.gamemode.RetroGameModes;
import net.minecraft.block.Block;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;

/**
 * A creative player breaking a clad block gets nothing back, as with any other block.
 *
 * <p>RetroAPI cancels {@code Block.afterBreak} in creative, but a clad block gives things back by two
 * other routes: its cladding leaves on the block set itself ({@link CladInteraction}), and a door's lower
 * half drops the door from {@code neighborUpdate} when its upper half is the one broken. Both happen
 * inside the player's break call ({@code InteractionManager.breakBlock} in singleplayer,
 * {@code ServerPlayerInteractionManager.tryBreakBlock} on a server), so that call marks the block for its
 * duration and those two routes ask before dropping.
 *
 * <p>Only the broken position and the one holding its cladding (a door's lower half) are marked, so
 * anything else the break disturbs (a neighbour losing its support, a chest beside it) drops as usual.
 * One break at a time per side: singleplayer runs it on the client thread, a server on its own.
 */
public final class CreativeBreak {

	private static World world;
	private static int x, y, z;
	private static int ax, ay, az;

	private CreativeBreak() {}

	/** Start of a player's break of (x, y, z). Marks it when the player is in creative and it is clad. */
	public static void begin(World w, PlayerEntity player, int bx, int by, int bz) {
		world = null;
		if (w == null || player == null || !RetroGameModes.is(player, RetroGameMode.CREATIVE)) {
			return;
		}
		int id = w.getBlockId(bx, by, bz);
		if (id <= 0 || id >= Block.BLOCKS.length || !(Block.BLOCKS[id] instanceof CladBlock clad)) {
			return;
		}
		int[] anchor = clad.camoAnchor(w, bx, by, bz);
		world = w;
		x = bx; y = by; z = bz;
		ax = anchor[0]; ay = anchor[1]; az = anchor[2];
	}

	/** End of the break: drops count again. */
	public static void end() {
		world = null;
	}

	/** Whether (px, py, pz) is part of a clad block a creative player is breaking right now. */
	public static boolean covers(World w, int px, int py, int pz) {
		return world != null && w == world
			&& (px == x && py == y && pz == z || px == ax && py == ay && pz == az);
	}
}
