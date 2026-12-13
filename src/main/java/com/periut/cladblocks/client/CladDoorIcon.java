package com.periut.cladblocks.client;

import com.periut.cladblocks.CladBlocks;
import com.periut.cladblocks.block.CladBlockItem;
import com.periut.cladblocks.camo.Camo;
import com.periut.retroapi.client.model.RetroAtlas;
import com.periut.retroapi.client.render.RetroItemRenderer;
import com.periut.retroapi.component.RetroComponents;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.item.ItemStack;
import org.lwjgl.opengl.GL11;

/**
 * The clad door's slot icon: a door, two blocks tall and one wide, drawn flat the way vanilla's door
 * item reads. Two of the block's own sprites stacked, 8 by 16 in the middle of the slot: the cladding's
 * (a bare door is left to its flat item sprite). Every other context (hand, dropped) is left to
 * {@code fallback}, or to the item's flat sprite when that is null.
 */
final class CladDoorIcon implements RetroItemRenderer {

	private final RetroItemRenderer fallback;

	CladDoorIcon(RetroItemRenderer fallback) {
		this.fallback = fallback;
	}

	@Override
	public boolean handles(Context context, ItemStack stack) {
		// A bare door (no cladding) is left to its own item sprite, everywhere.
		return context == Context.GUI && RetroComponents.has(stack, CladBlockItem.CAMO)
			|| fallback != null && fallback.handles(context, stack);
	}

	@Override
	public void render(Context context, ItemStack stack, BlockRenderManager blocks) {
		if (context != Context.GUI) {
			fallback.render(context, stack, blocks);
			return;
		}
		int camo = RetroComponents.get(stack, CladBlockItem.CAMO);
		int sprite = Camo.sprite(camo, 2);
		// The two halves join up as the door would in the world (glass, sandstone).
		net.minecraft.block.Block worn = Camo.blockOf(camo);
		int lower = com.periut.retroapi.client.ctm.RetroCtm.columnSprite(worn, Camo.metaOf(camo), 2, sprite, 2, 0);
		int upper = com.periut.retroapi.client.ctm.RetroCtm.columnSprite(worn, Camo.metaOf(camo), 2, sprite, 2, 1);

		GL11.glPushMatrix();
		// RetroAPI hands over in its isometric block frame, set up from the slot's corner as
		// T(x-2, y+3, -3) S(10) T(1, .5, 1) S(1, 1, -1) Rx(210) Ry(45) Ry(-90). Undo it, in reverse, to
		// stand at the slot's top-left corner in plain GUI pixels.
		GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
		GL11.glRotatef(-45.0F, 0.0F, 1.0F, 0.0F);
		GL11.glRotatef(-210.0F, 1.0F, 0.0F, 0.0F);
		GL11.glScalef(1.0F, 1.0F, -1.0F);
		GL11.glTranslatef(-1.0F, -0.5F, -1.0F);
		GL11.glScalef(0.1F, 0.1F, 0.1F);
		GL11.glTranslatef(2.0F, -3.0F, 3.0F);

		boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_LIGHTING);
		GL11.glDisable(GL11.GL_CULL_FACE);
		Tessellator t = Tessellator.INSTANCE;
		t.startQuads();
		half(t, upper, 0);
		half(t, lower, 8);
		t.draw();
		if (lighting) {
			GL11.glEnable(GL11.GL_LIGHTING);
		}
		GL11.glPopMatrix();
	}

	/** One block's sprite, squeezed into an 8 by 8 square at {@code top}. */
	private static void half(Tessellator t, int sprite, int top) {
		double u0 = RetroAtlas.terrainU(sprite, 0);
		double u1 = RetroAtlas.terrainU(sprite, 16);
		double v0 = RetroAtlas.terrainV(sprite, 0);
		double v1 = RetroAtlas.terrainV(sprite, 16);
		t.vertex(4, top + 8, 0, u0, v1);
		t.vertex(12, top + 8, 0, u1, v1);
		t.vertex(12, top, 0, u1, v0);
		t.vertex(4, top, 0, u0, v0);
	}
}
