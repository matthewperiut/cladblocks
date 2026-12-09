package com.periut.cladblocks.picker;

import com.periut.cladblocks.CladBlocks;
import com.periut.cladblocks.api.CladShapeProvider;
import com.periut.cladblocks.block.CladBlockItem;
import com.periut.cladblocks.camo.Camo;
import com.periut.retroapi.component.RetroComponents;
import net.minecraft.block.Block;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/** Clad Blocks' own frames for the shape picker: every clad block, filled with anything that can clad it. */
final class CladShapes implements CladShapeProvider {

	@Override
	public boolean isFrame(ItemStack stack) {
		return stack.getItem() instanceof CladBlockItem && !RetroComponents.has(stack, CladBlockItem.CAMO);
	}

	@Override
	public List<ItemStack> allFrames() {
		List<ItemStack> out = new ArrayList<>();
		for (Block block : new Block[] {CladBlocks.STAIRS, CladBlocks.SLAB, CladBlocks.VERTICAL_SLAB, CladBlocks.WALL,
				CladBlocks.FENCE, CladBlocks.PANE, CladBlocks.TRAPDOOR, CladBlocks.DOOR}) {
			Item item = block == null ? null : Item.ITEMS[block.id];
			if (item instanceof CladBlockItem) {
				out.add(new ItemStack(item, 1, 0));
			}
		}
		return out;
	}

	@Override
	public boolean accepts(ItemStack frame, ItemStack material) {
		return Camo.fromStack(material) != 0;
	}

	@Override
	public ItemStack filled(ItemStack frame, ItemStack material) {
		ItemStack stack = new ItemStack(frame.itemId, 1, frame.getDamage());
		RetroComponents.set(stack, CladBlockItem.CAMO, Camo.fromStack(material));
		return stack;
	}

	@Override
	public boolean completeBlock(ItemStack filled, PlayerEntity player, World world, int x, int y, int z, int side) {
		return CladBlockItem.completeAsBlock(filled, player, world, x, y, z, side);
	}

	@Override
	public String frameName(ItemStack frame) {
		Block block = frame.getItem() instanceof CladBlockItem item ? Block.BLOCKS[item.blockId] : null;
		return CladBlocks.displayName(block);
	}
}
