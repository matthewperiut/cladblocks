package com.periut.cladblocks.client;

import com.periut.cladblocks.CladBlocks;
import com.periut.cladblocks.api.CladShapeProvider;
import com.periut.cladblocks.block.CladBlockItem;
import com.periut.cladblocks.picker.ShapePicker;
import com.periut.retroapi.client.input.RetroKeyBindings;
import com.periut.retroapi.client.input.RetroKeyClaims;
import com.periut.retroapi.client.render.RetroItemRenderer;
import com.periut.retroapi.client.render.RetroItemRenderers;
import com.periut.retroapi.component.RetroComponents;
import com.periut.retroapi.event.client.ClientTick;
import com.periut.retroapi.registry.event.IdRemapCallback;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.platform.Lighting;
import net.minecraft.client.resource.language.TranslationStorage;
import net.minecraft.client.util.ScreenScaler;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.ornithemc.osl.keybinds.api.KeybindEvents;
import net.ornithemc.osl.keybinds.api.KeybindRegistry;
import net.ornithemc.osl.networking.api.client.ClientPlayNetworking;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

/**
 * The shape picker's client half: the strip above the hotbar while sneaking with a block, the arrow keys
 * and wheel that move through it, and drawing a block stack that has a shape picked as that shape.
 */
public final class ShapePickerClient extends DrawContext {

	/** Cladding the clad item draw ({@code CladItemRenderMixin}) should use; 0 draws the bare frame. */
	public static int itemCamo;

	private static final ShapePickerClient HUD = new ShapePickerClient();
	private static final ItemRenderer ITEMS = new ItemRenderer();
	private static final Map<String, ItemStack> FILLED = new HashMap<>();
	private static boolean materialRenderers;
	private static boolean leftDown;
	private static boolean rightDown;
	/** Shape left / right besides the arrow keys: Shift+Z and Shift+X by default, rebindable. */
	private static KeyBinding leftKey;
	private static KeyBinding rightKey;
	/** Whether the picker's own Z / X press is held, so other mods (Rei's Minimap) leave the key alone. */
	private static boolean leftKeyHeld;
	private static boolean rightKeyHeld;

	private ShapePickerClient() {}

	public static void init() {
		// OSL takes keybinds only in its event, which fires as the options load (before options.txt is read).
		KeybindEvents.REGISTER_KEYBINDS.register(() -> {
			leftKey = RetroKeyBindings.requireShift(KeybindRegistry.register("key.cladblocks.shape_left", Keyboard.KEY_Z, "key.categories.cladblocks"));
			rightKey = RetroKeyBindings.requireShift(KeybindRegistry.register("key.cladblocks.shape_right", Keyboard.KEY_X, "key.categories.cladblocks"));
		});
		RetroKeyClaims.register(key -> key > 0 && (leftKeyHeld && key == leftKey.code || rightKeyHeld && key == rightKey.code)); // held implies bound
		// A filled clad stack draws its shape in the cladding.
		RetroItemRenderer filledClad = new RetroItemRenderer() {
			@Override
			public void render(Context context, ItemStack stack, net.minecraft.client.render.block.BlockRenderManager blocks) {
				Block block = Block.BLOCKS[((BlockItem) stack.getItem()).blockId];
				itemCamo = RetroComponents.get(stack, CladBlockItem.CAMO);
				try {
					blocks.render(block, 0, 1.0F);
				} finally {
					itemCamo = 0;
				}
			}

			@Override
			public boolean handles(Context context, ItemStack stack) {
				return RetroComponents.has(stack, CladBlockItem.CAMO);
			}
		};
		for (Item item : Item.ITEMS) {
			if (item instanceof CladBlockItem clad) {
				boolean door = CladBlocks.DOOR != null && clad.blockId == CladBlocks.DOOR.id;
				RetroItemRenderers.register(item, door ? new CladDoorIcon(filledClad) : filledClad);
			}
		}
		// The cached filled stacks hold numeric item ids, which opening another world or joining a server can
		// move: a stale entry then draws as whatever now has that id (another shape, or a plain cube).
		// (A server's table is applied on the network thread, hence the lock.)
		IdRemapCallback.EVENT.register(remap -> {
			synchronized (FILLED) {
				FILLED.clear();
			}
		});
		// Block items get theirs once every mod has registered its items (and its own renderers, which win).
		ClientTick.EVENT.register(mc -> {
			if (!materialRenderers) {
				materialRenderers = true;
				registerMaterialRenderers();
			}
		});
	}

	/** Every block item without a renderer of its own draws as its picked shape when it has one. */
	private static void registerMaterialRenderers() {
		RetroItemRenderer asShape = new RetroItemRenderer() {
			@Override
			public void render(Context context, ItemStack stack, net.minecraft.client.render.block.BlockRenderManager blocks) {
				ItemStack filled = filled(stack);
				RetroItemRenderer inner = RetroItemRenderers.get(filled, context);
				if (inner != null) {
					inner.render(context, filled, blocks);
				}
			}

			@Override
			public boolean handles(Context context, ItemStack stack) {
				ItemStack filled = filled(stack);
				return filled != null && RetroItemRenderers.get(filled, context) != null;
			}
		};
		for (Item item : Item.ITEMS) {
			if (!(item instanceof BlockItem blockItem) || item instanceof CladBlockItem) {
				continue;
			}
			int id = blockItem.blockId;
			if (id <= 0 || id >= Block.BLOCKS.length || Block.BLOCKS[id] == null || !Block.BLOCKS[id].isFullCube()) {
				continue;
			}
			ItemStack probe = new ItemStack(item, 1, 0);
			boolean taken = false;
			for (RetroItemRenderer.Context context : RetroItemRenderer.Context.values()) {
				taken |= RetroItemRenderers.get(probe, context) != null;
			}
			if (!taken) {
				RetroItemRenderers.register(item, asShape);
			}
		}
	}

	/** The filled frame a block stack with a picked shape draws as (cached), or null. */
	private static ItemStack filled(ItemStack stack) {
		if (stack == null || !RetroComponents.has(stack, ShapePicker.SHAPE)) {
			return null;
		}
		String cacheKey = RetroComponents.get(stack, ShapePicker.SHAPE) + "|" + stack.itemId + ":" + stack.getDamage();
		synchronized (FILLED) {
			if (!FILLED.containsKey(cacheKey)) {
				FILLED.put(cacheKey, ShapePicker.filledFor(stack));
			}
			return FILLED.get(cacheKey);
		}
	}

	// --- the picker ---------------------------------------------------------------------------

	/**
	 * What the picker shows right now: option keys (null = the plain block) and their frames (the plain
	 * block itself for null). Icons are only built for the boxes on screen: in creative the list is long.
	 */
	private record State(Minecraft mc, ItemStack held, List<String> keys, List<ItemStack> frames, int selected) {

		ItemStack icon(int index) {
			ItemStack frame = frames.get(index);
			if (keys.get(index) == null) {
				return frame;
			}
			CladShapeProvider provider = ShapePicker.providerOf(frame);
			return provider == null ? frame : provider.filled(frame, held);
		}
	}

	private static Minecraft mc() {
		Object game = FabricLoader.getInstance().getGameInstance();
		return game instanceof Minecraft mc ? mc : null;
	}

	private static State state() {
		Minecraft mc = mc();
		if (mc == null || mc.player == null || mc.world == null || mc.currentScreen != null || !mc.player.isSneaking()) {
			return null;
		}
		ItemStack held = mc.player.inventory.getSelectedItem();
		Map<String, ItemStack> options = ShapePicker.options(mc.player, held);
		if (options.isEmpty()) {
			return null;
		}
		List<String> keys = new ArrayList<>();
		List<ItemStack> frames = new ArrayList<>();
		ItemStack plain = held.copy();
		plain.count = 1;
		RetroComponents.remove(plain, ShapePicker.SHAPE);
		keys.add(null);
		frames.add(plain);
		for (Map.Entry<String, ItemStack> option : options.entrySet()) {
			keys.add(option.getKey());
			frames.add(option.getValue());
		}
		int selected = RetroComponents.has(held, ShapePicker.SHAPE)
			? Math.max(0, keys.indexOf(RetroComponents.get(held, ShapePicker.SHAPE))) : 0;
		return new State(mc, held, keys, frames, selected);
	}

	private static void move(State state, int direction) {
		int n = state.keys.size();
		String key = state.keys.get(Math.floorMod(state.selected + direction, n));
		Minecraft mc = state.mc;
		int slot = mc.player.inventory.selectedSlot;
		ShapePicker.choose(mc.player, slot, key);
		if (mc.world.isRemote && ClientPlayNetworking.isPlayReady(ShapePicker.CHANNEL)) {
			byte[] data = ShapePicker.encode(slot, key);
			if (data != null) {
				ClientPlayNetworking.send(ShapePicker.CHANNEL, data);
			}
		}
	}

	/** The mouse wheel, while the picker is up: moves through it instead of the hotbar. */
	public static boolean onScroll(int wheel) {
		State state = state();
		if (state == null || wheel == 0) {
			return false;
		}
		move(state, wheel > 0 ? -1 : 1);
		return true;
	}

	/** Called at the end of the HUD render: reads the arrow keys and draws the strip. */
	public static void render() {
		State state = state();
		// A Z / X press that began with the picker up stays the picker's until released, even if Shift is
		// let go first: the minimap must not see it as a fresh press then.
		leftKeyHeld = down(leftKey) && (state != null || leftKeyHeld);
		rightKeyHeld = down(rightKey) && (state != null || rightKeyHeld);
		boolean left = state != null && (Keyboard.isKeyDown(Keyboard.KEY_LEFT) || leftKeyHeld);
		boolean right = state != null && (Keyboard.isKeyDown(Keyboard.KEY_RIGHT) || rightKeyHeld);
		if (left && !leftDown) {
			move(state, -1);
		}
		if (right && !rightDown) {
			move(state, 1);
		}
		leftDown = left;
		rightDown = right;
		if (state != null && (left || right)) {
			state = state();
		}
		if (state != null) {
			HUD.draw(state);
		}
	}

	private static boolean down(KeyBinding key) {
		return key != null && key.code > 0 && key.code < Keyboard.KEYBOARD_SIZE && Keyboard.isKeyDown(key.code);
	}

	private static String keyName(KeyBinding key) {
		String name = key == null || key.code <= 0 ? null : Keyboard.getKeyName(key.code);
		return name == null ? "?" : name;
	}

	private static final int BOX = 22;

	private void draw(State state) {
		Minecraft mc = state.mc;
		ScreenScaler scaler = new ScreenScaler(mc.options, mc.displayWidth, mc.displayHeight);
		int width = scaler.getScaledWidth();
		int height = scaler.getScaledHeight();
		TextRenderer font = mc.textRenderer;
		int n = state.keys.size();
		int left = width / 2 - BOX * 3 / 2;
		int top = height - 105;

		// Three boxes, the choice in the middle; with fewer than three options the strip does not wrap.
		int[] shown = new int[3];
		for (int i = 0; i < 3; i++) {
			int index = state.selected + i - 1;
			shown[i] = n >= 3 ? Math.floorMod(index, n) : index >= 0 && index < n ? index : -1;
		}

		GL11.glDisable(GL11.GL_DEPTH_TEST);
		for (int i = 0; i < 3; i++) {
			int x = left + i * BOX;
			fill(x, top, x + BOX, top + BOX, 0x90000000);
			int border = i == 1 ? 0xFFFFFFFF : 0xFF707070;
			fill(x, top, x + BOX, top + 1, border);
			fill(x, top + BOX - 1, x + BOX, top + BOX, border);
			fill(x, top, x + 1, top + BOX, border);
			fill(x + BOX - 1, top, x + BOX, top + BOX, border);
		}
		GL11.glEnable(GL11.GL_DEPTH_TEST);

		GL11.glEnable(32826 /* GL_RESCALE_NORMAL */);
		GL11.glPushMatrix();
		GL11.glRotatef(120.0F, 1.0F, 0.0F, 0.0F);
		Lighting.turnOn();
		GL11.glPopMatrix();
		for (int i = 0; i < 3; i++) {
			if (shown[i] >= 0) {
				ItemStack icon = state.icon(shown[i]);
				if (icon != null) {
					ITEMS.renderGuiItem(font, mc.textureManager, icon, left + i * BOX + 3, top + 3);
				}
			}
		}
		Lighting.turnOff();
		GL11.glDisable(32826);
		GL11.glDisable(GL11.GL_LIGHTING);

		GL11.glDisable(GL11.GL_DEPTH_TEST);
		int mid = top + BOX / 2 - 4;
		font.drawWithShadow("<", left - 10, mid, 0xFFFFFF);
		font.drawWithShadow(">", left + BOX * 3 + 5, mid, 0xFFFFFF);
		String label = label(state);
		if (n > 3) {
			// A long list (creative offers every frame) needs a sense of where in it you are.
			label += " (" + (state.selected + 1) + "/" + n + ")";
		}
		drawCenteredTextWithShadow(font, label, width / 2, top + BOX + 3, 0xFFFFFF);
		drawCenteredTextWithShadow(font, "[<-] [->] keys (or) scroll", width / 2, top + BOX + 13, 0xA0A0A0);
		drawCenteredTextWithShadow(font, "(or) [" + keyName(leftKey) + "] <-  -> [" + keyName(rightKey) + "]", width / 2,
			top + BOX + 23, 0xA0A0A0);
		GL11.glEnable(GL11.GL_DEPTH_TEST);
	}

	private static String label(State state) {
		String key = state.keys.get(state.selected);
		if (key != null) {
			return ShapePicker.frameName(key);
		}
		ItemStack plain = state.frames.get(0);
		String name = TranslationStorage.getInstance().getClientTranslation(plain.getTranslationKey()).trim();
		return name.isEmpty() ? "Block" : name;
	}
}
