package com.periut.cladblocks.api;

import java.util.List;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * A kind of empty frame the shape picker can offer: hold a full block, sneak, and every frame in your
 * inventory that could be filled with it shows up as an option. Picking one makes the held block place
 * as that frame already filled with it, spending one block and one frame per placement.
 *
 * <p>Clad Blocks provides its own shapes. Other mods add theirs with a {@code "cladblocks:shapes"}
 * entrypoint (fabric.mod.json) whose class implements this interface; it is only loaded when Clad
 * Blocks is installed, so a soft dependency is enough.
 *
 * <p>Everything here runs on both sides, so nothing may touch client-only classes.
 */
public interface CladShapeProvider {

	/** Whether this stack is an empty frame of this provider. One picker option per item + damage. */
	boolean isFrame(ItemStack stack);

	/** Whether {@code frame} can be filled with the block in {@code material} (a block item stack). */
	boolean accepts(ItemStack frame, ItemStack material);

	/**
	 * A one-item stack of {@code frame} already filled with {@code material}. Placing it with its item's
	 * {@code useOnBlock} must place the filled shape; it is also what the picker and the held stack draw.
	 */
	ItemStack filled(ItemStack frame, ItemStack material);

	/**
	 * One empty frame of every kind this provider has, in the order the picker should list them. A player in
	 * creative is offered all of these whether or not they carry one, and places them without spending any.
	 * The default offers none, so an older provider only shows frames from the inventory.
	 */
	default List<ItemStack> allFrames() {
		return List.of();
	}

	/** The frame's name, safe on a dedicated server ("Clad Stairs", "Panel Frame"). */
	String frameName(ItemStack frame);

	/**
	 * A chance to finish a half-block of the same material into the plain block instead of placing
	 * {@code filled} (two stone-brick slabs make a stone brick). Done on the server; the client only
	 * answers whether it applies. The frame in the standing half goes back to the player, and the
	 * caller spends the held block and no frame.
	 *
	 * @return true when the click completed a block
	 */
	default boolean completeBlock(ItemStack filled, PlayerEntity player, World world, int x, int y, int z, int side) {
		return false;
	}
}
