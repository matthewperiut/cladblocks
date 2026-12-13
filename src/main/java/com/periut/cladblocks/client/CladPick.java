package com.periut.cladblocks.client;

import com.periut.cladblocks.block.CladBlock;
import com.periut.cladblocks.camo.Camo;
import com.periut.cladblocks.picker.ShapePicker;
import com.periut.retroapi.component.ComponentMerge;
import com.periut.retroapi.gamemode.GameModeNetworking;
import net.minecraft.block.Block;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * Middle click on a clad block. Creative picks what builds it again: a clad shape gives its cladding block
 * with that shape picked (a sandstone stair gives sandstone set to place stairs, see
 * {@link ShapePicker#shapedStack}); a bare one gives its frame. Survival selects that stack, or else the
 * bare frame, when the inventory holds one.
 *
 * <p>The stack is put in the hotbar on this client at once and sent to the server with its components
 * (RetroAPI's creative slot packet), which stores the same stack, so its slot echo changes nothing.
 */
public final class CladPick {

	private CladPick() {}

	/** The bare frame of the clad block at a position, or null when it is not one. */
	public static ItemStack frameAt(World world, int x, int y, int z) {
		int id = world.getBlockId(x, y, z);
		if (id <= 0 || id >= Block.BLOCKS.length || !(Block.BLOCKS[id] instanceof CladBlock) || Item.ITEMS[id] == null) {
			return null;
		}
		return new ItemStack(Item.ITEMS[id], 1, 0);
	}

	/** The cladding-with-shape stack for a clad position, or null when it is bare. */
	public static ItemStack shapedAt(World world, int x, int y, int z) {
		ItemStack frame = frameAt(world, x, y, z);
		if (frame == null) {
			return null;
		}
		CladBlock clad = (CladBlock) Block.BLOCKS[world.getBlockId(x, y, z)];
		int[] a = clad.camoAnchor(world, x, y, z);
		int camo = Camo.get(world, a[0], a[1], a[2]);
		return camo == 0 ? null : ShapePicker.shapedStack(frame, Camo.blockOf(camo), Camo.metaOf(camo));
	}

	/**
	 * Picks {@code wanted} (or, when null or in survival without one, {@code frame}). Returns false when nothing
	 * was done and vanilla's pick should run.
	 */
	public static boolean pick(PlayerInventory inv, ItemStack wanted, ItemStack frame, boolean creative) {
		ItemStack first = wanted != null ? wanted : frame;
		if (first == null) {
			return false;
		}
		int found = find(inv, first);
		if (found < 0 && wanted != null && !creative) {
			first = frame;
			found = frame == null ? -1 : find(inv, frame);
		}
		if (found >= 0 && found < 9) {
			inv.selectedSlot = found;
			return true;
		}
		if (!creative) {
			return false; // not in the hotbar: vanilla's pick (RetroTweaks reaches the whole inventory)
		}
		if (found >= 9) {
			ItemStack held = inv.main[inv.selectedSlot];
			inv.main[inv.selectedSlot] = inv.main[found];
			inv.main[found] = held;
			GameModeNetworking.setCreativeSlot(inv.selectedSlot, inv.main[inv.selectedSlot]);
			GameModeNetworking.setCreativeSlot(found, held);
			return true;
		}
		int slot = inv.selectedSlot;
		for (int s = 0; s < 9; s++) {
			if (inv.main[s] == null) {
				slot = s;
				break;
			}
		}
		inv.main[slot] = first;
		inv.selectedSlot = slot;
		GameModeNetworking.setCreativeSlot(slot, first);
		return true;
	}

	/** The first slot holding exactly this stack (item, damage and components), or -1. */
	public static int find(PlayerInventory inv, ItemStack stack) {
		for (int slot = 0; slot < inv.main.length; slot++) {
			ItemStack c = inv.main[slot];
			if (c != null && c.itemId == stack.itemId && c.getDamage() == stack.getDamage()
					&& ComponentMerge.sameComponents(c, stack)) {
				return slot;
			}
		}
		return -1;
	}
}
