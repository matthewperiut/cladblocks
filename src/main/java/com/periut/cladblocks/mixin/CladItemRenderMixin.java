package com.periut.cladblocks.mixin;

import com.periut.cladblocks.CladBlocks;
import com.periut.cladblocks.block.CladBlock;
import com.periut.cladblocks.camo.Camo;
import com.periut.cladblocks.client.CladRenderer;
import com.periut.cladblocks.client.ShapePickerClient;
import com.periut.retroapi.voxelshapes.VoxelBox;
import net.minecraft.block.Block;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.block.BlockRenderManager;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws a clad block in an inventory slot, a hand or a dropped stack as its actual shape.
 *
 * <p>Beta only ever draws an item-form block as one cuboid, and RetroAPI's custom render types inherit
 * that, which would leave all eight clad blocks looking like the same cube of sticks in the crafting
 * output. Since the shapes are already prebuilt, drawing the real one costs a loop.
 *
 * <p>The priority is deliberate: two mixins want the head of this method, and whichever runs first and
 * cancels wins. A lower number runs earlier, so this claims the clad blocks and RetroAPI's own cube path
 * keeps everything else.
 */
@Mixin(value = BlockRenderManager.class, priority = 100)
public class CladItemRenderMixin {

	private static final float[][] NORMALS = {
		{0.0F, -1.0F, 0.0F},
		{0.0F, 1.0F, 0.0F},
		{0.0F, 0.0F, -1.0F},
		{0.0F, 0.0F, 1.0F},
		{-1.0F, 0.0F, 0.0F},
		{1.0F, 0.0F, 0.0F},
	};

	@Inject(method = "render(Lnet/minecraft/block/Block;IF)V", at = @At("HEAD"), cancellable = true)
	private void cladblocks$renderItemShape(Block block, int meta, float brightness, CallbackInfo ci) {
		if (!(block instanceof CladBlock clad)) {
			return;
		}
		BlockRenderManager self = (BlockRenderManager) (Object) this;
		Tessellator tessellator = Tessellator.INSTANCE;
		// Bare, unless a filled stack (the shape picker's) is being drawn.
		int camo = ShapePickerClient.itemCamo;

		VoxelBox[] boxes = clad.itemRenderBoxes();
		GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
		for (VoxelBox box : boxes) {
			CladRenderer.setBounds(block, box);
			for (int face = 0; face < 6; face++) {
				if (!CladRenderer.itemFaceVisible(boxes, box, face)) {
					continue;
				}
				tessellator.startQuads();
				tessellator.normal(NORMALS[face][0], NORMALS[face][1], NORMALS[face][2]);
				cladblocks$face(self, block, face, camo == 0 ? CladBlocks.frameSprite() : Camo.sprite(camo, face));
				tessellator.draw();
			}
		}
		GL11.glTranslatef(0.5F, 0.5F, 0.5F);

		// The bounds are shared state on the block; hand back the one the item form advertises.
		block.setupRenderBoundingBox();
		ci.cancel();
	}

	/**
	 * Beta's face methods are named for a compass that does not match the face indices anyone else uses,
	 * so the mapping is spelled out rather than guessed at: 0 bottom, 1 top, 2 north, 3 south, 4 west,
	 * 5 east.
	 */
	private void cladblocks$face(BlockRenderManager renderer, Block block, int face, int sprite) {
		switch (face) {
			case 0: renderer.renderBottomFace(block, 0.0, 0.0, 0.0, sprite); break;
			case 1: renderer.renderTopFace(block, 0.0, 0.0, 0.0, sprite); break;
			case 2: renderer.renderEastFace(block, 0.0, 0.0, 0.0, sprite); break;
			case 3: renderer.renderWestFace(block, 0.0, 0.0, 0.0, sprite); break;
			case 4: renderer.renderNorthFace(block, 0.0, 0.0, 0.0, sprite); break;
			default: renderer.renderSouthFace(block, 0.0, 0.0, 0.0, sprite); break;
		}
	}
}
