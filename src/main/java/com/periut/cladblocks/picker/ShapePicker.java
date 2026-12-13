package com.periut.cladblocks.picker;

import com.periut.cladblocks.CladBlocks;
import com.periut.cladblocks.api.CladShapeProvider;
import com.periut.retroapi.component.RetroComponentType;
import com.periut.retroapi.component.RetroComponents;
import com.periut.retroapi.event.ServerTick;
import com.periut.retroapi.gamemode.RetroGameMode;
import com.periut.retroapi.gamemode.RetroGameModes;
import com.periut.retroapi.registry.BlockRegistration;
import com.periut.retroapi.registry.ItemRegistration;
import com.periut.retroapi.registry.RetroRegistry;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Function;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.world.World;
import net.ornithemc.osl.core.api.util.NamespacedIdentifier;
import net.ornithemc.osl.networking.api.ChannelRegistry;
import net.ornithemc.osl.networking.api.server.ServerPlayNetworking;

/**
 * The shape picker's common half: which frames a held block can go into, the choice stored on the held
 * stack, and placing a block through that choice.
 *
 * <p>The choice is a component on the held block stack naming a frame ({@link #SHAPE}, the frame item's
 * identifier and damage). The stack stays the same block with the same name; only its icon and what a
 * right-click places change. Placing spends one block and one matching frame from the inventory; with
 * no such frame left the choice is dropped and the player told why.
 */
public final class ShapePicker {

	/** The frame a held block stack places as, "item identifier/damage". Absent: places as itself. */
	public static final RetroComponentType<String> SHAPE =
		RetroComponents.register(CladBlocks.id("shape"), "", RetroComponentType.STRING);

	/** Client to server: (hotbar slot, frame key or "" for the plain block). */
	public static final NamespacedIdentifier CHANNEL = CladBlocks.id("pick_shape");

	private static final List<CladShapeProvider> PROVIDERS = new ArrayList<>();
	private static final Map<Item, String> ITEM_NAMES = new IdentityHashMap<>();
	private static final Map<String, Item> ITEMS_BY_NAME = new HashMap<>();
	/** Picks from clients, applied on the server thread: OSL hands them over on the connection's. */
	private static final Queue<Runnable> PENDING = new ConcurrentLinkedQueue<>();

	private ShapePicker() {}

	public static void init() {
		PROVIDERS.add(new CladShapes());
		for (CladShapeProvider provider : FabricLoader.getInstance()
				.getEntrypoints("cladblocks:shapes", CladShapeProvider.class)) {
			PROVIDERS.add(provider);
		}
		ChannelRegistry.register(CHANNEL, false, true);
		ServerPlayNetworking.registerLegacyListener(CHANNEL, (ctx, data) -> receive((Object) ctx.player(), data));
		ServerTick.EVENT.register(world -> {
			for (Runnable pick; (pick = PENDING.poll()) != null; ) {
				pick.run();
			}
		});
	}

	// --- frames -------------------------------------------------------------------------------

	/** The provider whose empty frame this stack is, or null. */
	public static CladShapeProvider providerOf(ItemStack stack) {
		if (stack == null || stack.count <= 0 || stack.getItem() == null) {
			return null;
		}
		for (CladShapeProvider provider : PROVIDERS) {
			if (provider.isFrame(stack)) {
				return provider;
			}
		}
		return null;
	}

	/** The id-independent key of a frame stack: "item identifier/damage". */
	public static synchronized String keyOf(ItemStack frame) {
		Item item = frame.getItem();
		String name = ITEM_NAMES.get(item);
		if (name == null) {
			ItemRegistration reg = RetroRegistry.getItemRegistration(item);
			if (reg != null) {
				name = reg.getId().toString();
			} else {
				for (BlockRegistration block : RetroRegistry.getBlocks()) {
					if (block.getBlockItem() == item) {
						name = block.getId().toString();
						break;
					}
				}
			}
			if (name == null) {
				name = "#" + item.id;
			}
			ITEM_NAMES.put(item, name);
		}
		return name + "/" + frame.getDamage();
	}

	/** A one-item stack of the frame a key names, or null when that item is not installed. */
	public static synchronized ItemStack frameOf(String key) {
		int slash = key == null ? -1 : key.lastIndexOf('/');
		if (slash <= 0) {
			return null;
		}
		String name = key.substring(0, slash);
		int damage;
		try {
			damage = Integer.parseInt(key.substring(slash + 1));
		} catch (NumberFormatException e) {
			return null;
		}
		Item item = ITEMS_BY_NAME.get(name);
		if (item == null && !ITEMS_BY_NAME.containsKey(name)) {
			if (name.startsWith("#")) {
				try {
					int id = Integer.parseInt(name.substring(1));
					item = id > 0 && id < Item.ITEMS.length ? Item.ITEMS[id] : null;
				} catch (NumberFormatException ignored) {
				}
			} else {
				item = RetroRegistry.getItemByStringId(name);
			}
			ITEMS_BY_NAME.put(name, item);
		}
		return item == null ? null : new ItemStack(item, 1, damage);
	}

	/** Whether a held stack is a block at all; the providers decide which blocks they take. */
	public static boolean isMaterial(ItemStack held) {
		return held != null && held.count > 0 && held.getItem() instanceof BlockItem && providerOf(held) == null;
	}

	/** Creative: every frame is on offer and none is spent. Both sides know a player's mode (RetroAPI). */
	public static boolean creative(PlayerEntity player) {
		return player != null && RetroGameModes.get(player) == RetroGameMode.CREATIVE;
	}

	/**
	 * The frames in a player's inventory that can take the held block, one per kind, in inventory order
	 * (hotbar first). Keyed by {@link #keyOf}. In creative, every frame of every provider instead, see
	 * {@link #allOptions}.
	 */
	public static Map<String, ItemStack> options(PlayerEntity player, ItemStack held) {
		Map<String, ItemStack> out = new LinkedHashMap<>();
		if (!isMaterial(held)) {
			return out;
		}
		if (creative(player)) {
			return allOptions(held);
		}
		List<ItemStack> stacks = new ArrayList<>();
		for (ItemStack stack : player.inventory.main) {
			stacks.add(stack);
		}
		Inventory backpack = backpack(player);
		for (int i = 0; backpack != null && i < backpack.size(); i++) {
			stacks.add(backpack.getStack(i));
		}
		for (ItemStack stack : stacks) {
			CladShapeProvider provider = providerOf(stack);
			if (provider == null) {
				continue;
			}
			String key = keyOf(stack);
			if (!out.containsKey(key) && provider.accepts(stack, held)) {
				out.put(key, stack);
			}
		}
		return out;
	}

	/**
	 * The storage of the backpack the player wears (Simple Backpack), searched after the main inventory, or
	 * null. Reached through Fabric's object share so there is no dependency on that mod.
	 */
	@SuppressWarnings("unchecked")
	private static Inventory backpack(PlayerEntity player) {
		if (!FabricLoader.getInstance().isModLoaded("simplebackpack")) {
			return null;
		}
		Object f = FabricLoader.getInstance().getObjectShare().get("simplebackpack:storage");
		return f instanceof Function ? ((Function<PlayerEntity, Inventory>) f).apply(player) : null;
	}

	/**
	 * Every frame of every provider that can take the held block. The strip shows the plain block between
	 * the last option and the first (it wraps), so Clad Blocks' own shapes are split around that spot, the
	 * first half after it and the rest before it, with the other providers' frames further out.
	 */
	private static Map<String, ItemStack> allOptions(ItemStack held) {
		List<ItemStack> clad = new ArrayList<>();
		List<ItemStack> others = new ArrayList<>();
		for (CladShapeProvider provider : PROVIDERS) {
			for (ItemStack frame : provider.allFrames()) {
				if (frame != null && frame.getItem() != null && providerOf(frame) == provider && provider.accepts(frame, held)) {
					(provider == PROVIDERS.get(0) ? clad : others).add(frame);
				}
			}
		}
		int half = (clad.size() + 1) / 2;
		List<ItemStack> ordered = new ArrayList<>(clad.subList(0, half));
		ordered.addAll(others);
		ordered.addAll(clad.subList(half, clad.size()));
		Map<String, ItemStack> out = new LinkedHashMap<>();
		for (ItemStack frame : ordered) {
			out.putIfAbsent(keyOf(frame), frame);
		}
		return out;
	}

	/** The name a frame key goes by, for the picker and for chat. */
	public static String frameName(String key) {
		ItemStack frame = frameOf(key);
		CladShapeProvider provider = providerOf(frame);
		return provider == null ? "frame" : provider.frameName(frame);
	}

	/** The filled stack a held stack with a choice stands for, or null when it cannot be built. */
	public static ItemStack filledFor(ItemStack held) {
		if (held == null || !RetroComponents.has(held, SHAPE)) {
			return null;
		}
		ItemStack frame = frameOf(RetroComponents.get(held, SHAPE));
		CladShapeProvider provider = providerOf(frame);
		if (provider == null || !provider.accepts(frame, held)) {
			return null;
		}
		return provider.filled(frame, held);
	}

	/**
	 * What pick-block gives for a placed shape clad in {@code material}: that block's stack with this frame
	 * picked, the same stack a player holds to build it (a sandstone stair picks as sandstone set to place
	 * stairs). Null when the frame is not a picker frame or does not take that block: pick the bare frame then.
	 */
	public static ItemStack shapedStack(ItemStack frame, Block material, int meta) {
		if (frame == null || material == null || material.id <= 0 || material.id >= Item.ITEMS.length) {
			return null;
		}
		Item item = Item.ITEMS[material.id];
		if (!(item instanceof BlockItem)) {
			return null;
		}
		ItemStack stack = new ItemStack(item, 1, item.hasSubtypes() ? meta : 0);
		CladShapeProvider provider = providerOf(frame);
		if (provider == null || !provider.accepts(frame, stack)) {
			return null;
		}
		RetroComponents.set(stack, SHAPE, keyOf(frame));
		return stack;
	}

	// --- choosing -----------------------------------------------------------------------------

	/**
	 * Sets (or with a null/empty key clears) the choice on the stack in a hotbar slot. Refused unless the
	 * stack is a block that frame takes and the player has one. Returns whether the stack changed.
	 */
	public static boolean choose(PlayerEntity player, int slot, String key) {
		if (slot < 0 || slot >= 9) {
			return false;
		}
		ItemStack held = player.inventory.main[slot];
		if (!isMaterial(held)) {
			return false;
		}
		if (key == null || key.isEmpty()) {
			if (!RetroComponents.has(held, SHAPE)) {
				return false;
			}
			RetroComponents.remove(held, SHAPE);
			return true;
		}
		if (!options(player, held).containsKey(key)) {
			return false;
		}
		RetroComponents.set(held, SHAPE, key);
		return true;
	}

	/** Client to server, as bytes. */
	public static byte[] encode(int slot, String key) {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(bytes)) {
			out.writeByte(slot);
			out.writeUTF(key == null ? "" : key);
		} catch (IOException e) {
			return null;
		}
		return bytes.toByteArray();
	}

	private static void receive(Object sender, byte[] data) {
		if (!(sender instanceof PlayerEntity player)) {
			return;
		}
		int slot;
		String key;
		try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
			slot = in.readByte();
			key = in.readUTF();
		} catch (IOException e) {
			return;
		}
		if (slot < 0 || slot >= 9) {
			return;
		}
		PENDING.add(() -> {
			choose(player, slot, key);
			// The client already changed its own copy. Only when the server ended up somewhere else (it
			// refused) is the slot sent back to put it right; echoing every accepted pick would race a player
			// scrolling fast. Components travel with slot packets (RetroAPI).
			ItemStack held = player.inventory.main[slot];
			String now = held != null && RetroComponents.has(held, SHAPE) ? RetroComponents.get(held, SHAPE) : "";
			if (!now.equals(key)) {
				resync(player, slot);
			}
		});
	}

	/** Makes the server send a hotbar slot to its player on the next content update, components and all. */
	private static void resync(PlayerEntity player, int slot) {
		if (player.world == null || player.world.isRemote) {
			return;
		}
		ScreenHandler handler = player.playerScreenHandler;
		int index = 36 + slot; // PlayerScreenHandler: result, 4 crafting, 4 armor, 27 main, then the hotbar
		if (handler == null || slot < 0 || slot >= 9 || index >= handler.trackedStacks.size()) {
			return;
		}
		handler.trackedStacks.set(index, null);
		handler.sendContentUpdates();
	}

	/** Makes the server resend a player's whole inventory on the next content update. */
	private static void resyncAll(PlayerEntity player) {
		ScreenHandler handler = player.playerScreenHandler;
		if (handler == null || player.world == null || player.world.isRemote) {
			return;
		}
		for (int i = 0; i < handler.trackedStacks.size(); i++) {
			handler.trackedStacks.set(i, null);
		}
		handler.sendContentUpdates();
	}

	// --- placing ------------------------------------------------------------------------------

	/**
	 * Right-click with a held block that has a choice. Places the filled frame, then spends one block and
	 * one frame; with no frame of that kind left, drops the choice and says so instead. In creative no frame
	 * is needed or spent (and RetroAPI puts the held block's count back).
	 */
	public static boolean place(ItemStack held, PlayerEntity player, World world, int x, int y, int z, int side) {
		String key = RetroComponents.get(held, SHAPE);
		// Finishing a matching half slab into the plain block spends the held block only, so no frame is
		// needed for it (the one in the standing half comes back instead).
		ItemStack completing = filledFor(held);
		CladShapeProvider completer = completing == null ? null : providerOf(frameOf(key));
		if (completer != null && completer.completeBlock(completing, player, world, x, y, z, side)) {
			held.count--;
			if (!world.isRemote) {
				// The frame given back landed in some other slot, and the click handler marks the whole
				// inventory as sent without sending it. Resend it once the handler is done.
				PENDING.add(() -> resyncAll(player));
			}
			return true;
		}
		boolean creative = creative(player);
		int frameSlot = -1;
		ItemStack[] main = player.inventory.main;
		for (int i = 0; !creative && i < main.length; i++) {
			ItemStack stack = main[i];
			if (stack != null && stack != held && providerOf(stack) != null && keyOf(stack).equals(key)) {
				frameSlot = i;
				break;
			}
		}
		Inventory backpack = null;
		int backpackSlot = -1;
		if (!creative && frameSlot < 0 && (backpack = backpack(player)) != null) {
			for (int i = 0; i < backpack.size(); i++) {
				ItemStack stack = backpack.getStack(i);
				if (stack != null && providerOf(stack) != null && keyOf(stack).equals(key)) {
					backpackSlot = i;
					break;
				}
			}
		}
		ItemStack frame = creative ? frameOf(key) : frameSlot >= 0 ? main[frameSlot]
			: backpackSlot >= 0 ? backpack.getStack(backpackSlot) : null;
		CladShapeProvider provider = providerOf(frame);
		if (provider == null || !provider.accepts(frame, held)) {
			RetroComponents.remove(held, SHAPE);
			if (!world.isRemote) {
				player.sendMessage("You don't have a " + frameName(key) + " for this");
				resync(player, player.inventory.selectedSlot);
			}
			return false;
		}

		ItemStack filled = provider.filled(frame, held);
		if (filled == null || filled.getItem() == null
				|| !filled.getItem().useOnBlock(filled, player, world, x, y, z, side)) {
			return false;
		}
		held.count--;
		if (creative) {
			return true;
		}
		frame.count--;
		if (backpackSlot >= 0) {
			backpack.setStack(backpackSlot, frame.count > 0 ? frame : null);
		} else if (frame.count <= 0) {
			main[frameSlot] = null;
		}
		return true;
	}
}
