package com.periut.cladblocks;

import com.periut.cladblocks.block.CladBlock;
import com.periut.cladblocks.block.CladBlockItem;
import com.periut.cladblocks.block.CladDoorBlock;
import com.periut.cladblocks.block.CladFenceBlock;
import com.periut.cladblocks.block.CladPaneBlock;
import com.periut.cladblocks.block.CladProperties;
import com.periut.cladblocks.block.CladSlabBlock;
import com.periut.cladblocks.block.CladStairsBlock;
import com.periut.cladblocks.block.CladTrapdoorBlock;
import com.periut.cladblocks.block.CladVerticalSlabBlock;
import com.periut.cladblocks.block.CladWallBlock;
import com.periut.cladblocks.camo.Camo;
import com.periut.cladblocks.camo.CladInteraction;
import com.periut.cladblocks.picker.ShapePicker;
import com.periut.retroapi.entrypoint.RetroModInitializer;
import com.periut.retroapi.itemgroup.RetroItemGroups;
import com.periut.retroapi.itemgroup.VanillaItemGroups;
import com.periut.retroapi.register.block.RetroBlockAccess;
import com.periut.retroapi.register.block.RetroTexture;
import com.periut.retroapi.register.block.RetroTextures;
import com.periut.retroapi.register.recipe.RetroRecipes;
import com.periut.retroapi.register.recipe.event.RecipeRegistrationCallback;
import com.periut.retroapi.register.rendertype.RenderType;
import com.periut.retroapi.tag.RetroTool;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.ornithemc.osl.core.api.util.NamespacedIdentifier;
import net.ornithemc.osl.core.api.util.NamespacedIdentifiers;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Clad Blocks: a set of shapes made of sticks that take on the look of whatever block you right-click
 * them with.
 *
 * <p>The point of a framed block is that the shape and the material are separate decisions. Beta gives
 * you stairs in two materials and slabs in one, so building anything with a shape in a material that was
 * never paired up means picking whichever pair is least wrong. Here every shape is available in every
 * block, including the ones beta has no shape for at all: a vertical slab, a wall, a pane of anything.
 *
 * <p>What it costs to store is the whole reason it can exist at all. The shape lives in block state; the
 * cladding is one 16 bit number per position in RetroAPI's block data, which is saved with the chunk and
 * sent with it, and which nothing ticks. A wall of ten thousand clad blocks is ten thousand map entries,
 * not ten thousand objects walked every tick.
 */
public class CladBlocks implements RetroModInitializer {

	public static final String MOD_ID = "cladblocks";
	public static final Logger LOGGER = LogManager.getLogger("Clad Blocks");

	/** The render type most clad blocks use. Registered here, given its renderer on the client. */
	public static final NamespacedIdentifier CLAD_RENDER_TYPE = id("clad");

	/**
	 * The same renderer, for the two shapes whose item form is a flat sprite rather than a small 3D
	 * block: the door and the pane. It is a second render type only because that is the granularity
	 * beta's {@code isSideLit} works at - it is asked about a render type, never about a block - so
	 * blocks that want different answers cannot share one.
	 *
	 * <p>Vanilla draws its own door and pane (and ladder, and torch) flat for the reason that applies
	 * here too: a three pixel thick panel is unreadable at inventory size, and a door is a shape you
	 * recognise from its outline, not from a perspective view of its edge.
	 */
	public static final NamespacedIdentifier CLAD_FLAT_RENDER_TYPE = id("clad_flat");

	public static Block STAIRS;
	public static Block SLAB;
	public static Block VERTICAL_SLAB;
	public static Block WALL;
	public static Block FENCE;
	public static Block TRAPDOOR;
	public static Block PANE;
	public static Block DOOR;

	private static RetroTexture frameTexture;

	/** "Clad Stairs" and so on, by block: names the server can use too (it has no language file). */
	private static final java.util.Map<Block, String> NAMES = new java.util.IdentityHashMap<>();

	public static NamespacedIdentifier id(String path) {
		return NamespacedIdentifiers.from(MOD_ID, path);
	}

	/** The bare frame sprite, drawn wherever a clad block has nothing to wear. */
	public static int frameSprite() {
		return frameTexture == null ? 0 : frameTexture.id;
	}

	@Override
	public void initRetro() {
		frameTexture = RetroTextures.getOrAddBlockTexture(id("frame"));

		// Registered on both sides so a dedicated server can resolve the id a block reports; the
		// renderer itself is attached client-side. The placeholder draws nothing, and never runs.
		RenderType.register(CLAD_RENDER_TYPE, ctx -> false);
		RenderType.registerFlatItem(CLAD_FLAT_RENDER_TYPE, ctx -> false);

		// Touch the camo type so it is registered before any world loads: the sidecar needs to know a
		// data key holds block references in order to save it by name rather than by id.
		LOGGER.debug("Cladding stored as {}", Camo.TYPE);

		STAIRS = register(new CladStairsBlock(RetroBlockAccess.AUTO_ID), "clad_stairs", CLAD_RENDER_TYPE,
			CladProperties.FACING, CladProperties.HALF);
		SLAB = register(new CladSlabBlock(RetroBlockAccess.AUTO_ID), "clad_slab", CLAD_RENDER_TYPE,
			CladProperties.SLAB_TYPE);
		VERTICAL_SLAB = register(new CladVerticalSlabBlock(RetroBlockAccess.AUTO_ID), "clad_vertical_slab",
			CLAD_RENDER_TYPE, CladProperties.FACING, CladProperties.DOUBLED);
		WALL = register(new CladWallBlock(RetroBlockAccess.AUTO_ID), "clad_wall", CLAD_RENDER_TYPE);
		FENCE = register(new CladFenceBlock(RetroBlockAccess.AUTO_ID), "clad_fence", CLAD_RENDER_TYPE);
		PANE = register(new CladPaneBlock(RetroBlockAccess.AUTO_ID), "clad_pane", CLAD_FLAT_RENDER_TYPE);
		flatItemSprite(PANE, "clad_pane");
		TRAPDOOR = register(new CladTrapdoorBlock(RetroBlockAccess.AUTO_ID), "clad_trapdoor", CLAD_RENDER_TYPE,
			CladProperties.FACING, CladProperties.HALF, CladProperties.OPEN);
		// DOOR_HALF last on purpose: the first property declared varies slowest, so putting the half in
		// the lowest bit keeps it readable from the vanilla metadata nibble alone. The break path hands
		// a block its nibble and nothing else, and the half is what decides which of the two drops.
		DOOR = register(new CladDoorBlock(RetroBlockAccess.AUTO_ID), "clad_door", CLAD_FLAT_RENDER_TYPE,
			CladProperties.FACING, CladProperties.HINGE, CladProperties.OPEN, CladProperties.DOOR_HALF);
		flatItemSprite(DOOR, "clad_door");

		CladInteraction.register();
		ShapePicker.init();
		RecipeRegistrationCallback.EVENT.register(CladBlocks::registerRecipes);

		// Creative-tab placement in the vanilla tabs (no tab of our own).
		RetroItemGroups.addAfter(VanillaItemGroups.BUILDING_BLOCKS, MOD_ID, () -> new ItemStack(Block.COBBLESTONE_STAIRS),
			entries -> entries.add(STAIRS));
		RetroItemGroups.addAfter(VanillaItemGroups.BUILDING_BLOCKS, MOD_ID, () -> new ItemStack(Block.SLAB, 1, 3),
			entries -> {
				entries.add(SLAB);
				entries.add(VERTICAL_SLAB);
			});
		RetroItemGroups.addAfter(VanillaItemGroups.BUILDING_BLOCKS, MOD_ID, () -> new ItemStack(Block.FENCE),
			entries -> {
				entries.add(FENCE);
				entries.add(WALL);
			});
		RetroItemGroups.addAfter(VanillaItemGroups.BUILDING_BLOCKS, MOD_ID, () -> new ItemStack(Block.GLASS),
			entries -> entries.add(PANE));
		RetroItemGroups.addAfter(VanillaItemGroups.FUNCTIONAL, MOD_ID, () -> new ItemStack(Block.TRAPDOOR),
			entries -> entries.add(TRAPDOOR));
		RetroItemGroups.addAfter(VanillaItemGroups.FUNCTIONAL, MOD_ID, () -> new ItemStack(Item.WOODEN_DOOR),
			entries -> entries.add(DOOR));

		LOGGER.info("Clad Blocks ready: 8 shapes, any block");
	}

	private static Block register(CladBlock block, String name, NamespacedIdentifier renderType,
			com.periut.retroapi.state.RetroProperty<?>... properties) {
		RetroBlockAccess access = RetroBlockAccess.of(block)
			.sounds(Block.WOOD_SOUND_GROUP)
			.strength(2.0F, 5.0F)
			.nonOpaque();
		if (properties.length > 0) {
			// Blocks with nothing to remember (walls, fences, panes: every one of those reads its shape
			// off its neighbours) keep RetroAPI's implicit meta property rather than declaring an empty
			// state definition.
			access = access.states(properties);
		}
		Block registered = access
			.renderType(renderType)
			// Beta doubles the dropped-item scale for anything that is not a full cube, which is a rule
			// about torches and flowers and is simply wrong for these: every one of them would land on
			// the ground at twice the size of the block it is clad in, and clip through the floor.
			.compactDroppedItem()
			.mineable(RetroTool.AXE)
			.alwaysDrops()
			.register(id(name), CladBlockItem::new);

		StringBuilder title = new StringBuilder();
		for (String word : name.split("_")) {
			title.append(title.length() == 0 ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
		}
		NAMES.put(registered, title.toString());

		// Deliberately not the builder's .texture(...): that allocates a fresh atlas slot per call, and
		// all eight of these blocks want the same sprite. One slot, eight blocks pointed at it, and
		// tracked so it still resolves if StationAPI restitches the atlas somewhere else.
		registered.textureId = frameTexture.id;
		RetroTextures.trackBlock(registered, frameTexture);
		return registered;
	}

	/** A clad block's English name ("Clad Stairs"), or "clad block" for anything else. */
	public static String displayName(Block block) {
		String name = block == null ? null : NAMES.get(block);
		return name == null ? "clad block" : name;
	}

	/**
	 * Gives a block's item its own 2D sprite, for the two that are drawn flat.
	 *
	 * <p>An ordinary item texture, {@code textures/item/{name}.png}, drawn from the item atlas like any
	 * other icon. Blocks have to ask for that, through {@link RetroTextures#setItemSprite}: left alone,
	 * RetroAPI reads a modded block's icon off the terrain atlas, which is right for a modded torch or
	 * ladder whose icon is a sprite from its own side, and wrong for these, whose icon is a drawing of
	 * the shape and belongs in a file of its own.
	 */
	private static void flatItemSprite(Block block, String name) {
		Item item = Item.ITEMS[block.id];
		if (item == null) {
			LOGGER.warn("No item for {}; its flat sprite has nothing to attach to", name);
			return;
		}
		RetroTextures.setItemSprite(item, RetroTextures.getOrAddItemTexture(id(name)));
	}

	/**
	 * Sticks, and only sticks. A frame is a shape with no material in it yet, so it is made from the one
	 * thing in the game that is already a piece of a shape.
	 *
	 * <p>The vanilla pattern is used wherever it is free, because a builder who knows the stair recipe
	 * should not have to learn a second one. Two of them are not free: beta already crafts a
	 * <em>fence</em> out of six sticks in two rows, and a <em>ladder</em> out of the seven stick H, so
	 * the clad wall and the clad trapdoor take neighboring patterns instead. The clad door had to move
	 * too, because its vanilla pattern is the vertical slab's, and the vertical slab's pattern is the
	 * one shape here that has never had a recipe to be given a different one.
	 *
	 * <p>Every shape below is distinct from every other, so no two of these ever compete for a grid.
	 */
	private static void registerRecipes() {
		// Stairs, the vanilla pattern, both ways up the diagonal.
		RetroRecipes.addShaped(new ItemStack(STAIRS, 6),
			"S  ",
			"SS ",
			"SSS", 'S', Item.STICK);
		RetroRecipes.addShaped(new ItemStack(STAIRS, 6),
			"  S",
			" SS",
			"SSS", 'S', Item.STICK);

		// Slab, the vanilla pattern.
		RetroRecipes.addShaped(new ItemStack(SLAB, 6),
			"SSS", 'S', Item.STICK);

		// Vertical slab: the same three-by-two, stood on its end. Either side of the grid, because
		// which side you laid it out on is not a decision anyone should have to get right.
		RetroRecipes.addShaped(new ItemStack(VERTICAL_SLAB, 6),
			"SS ",
			"SS ",
			"SS ", 'S', Item.STICK);
		RetroRecipes.addShaped(new ItemStack(VERTICAL_SLAB, 6),
			" SS",
			" SS",
			" SS", 'S', Item.STICK);

		// Wall: filled solid, since beta's fence already owns six sticks in two rows.
		RetroRecipes.addShaped(new ItemStack(WALL, 6),
			"SSS",
			"SSS",
			"SSS", 'S', Item.STICK);

		// Fence: two posts over a rail.
		RetroRecipes.addShaped(new ItemStack(FENCE, 2),
			"S S",
			"SSS", 'S', Item.STICK);

		// Pane: two mullions and the gap between them.
		RetroRecipes.addShaped(new ItemStack(PANE, 16),
			"S S",
			"S S", 'S', Item.STICK);

		// Trapdoor: a braced hatch. Beta's ladder is the seven stick H, so this is the cross instead.
		RetroRecipes.addShaped(new ItemStack(TRAPDOOR, 2),
			" S ",
			"SSS",
			" S ", 'S', Item.STICK);

		// Door: a frame with a doorway in it.
		RetroRecipes.addShaped(new ItemStack(DOOR, 1),
			"SSS",
			"S S",
			"SSS", 'S', Item.STICK);
	}
}
