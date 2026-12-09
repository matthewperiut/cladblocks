package com.periut.cladblocks.mixin;

import com.periut.cladblocks.client.ShapePickerClient;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the shape picker over the rest of the HUD. */
@Mixin(InGameHud.class)
public class ShapePickerHudMixin {

	@Inject(method = "render(FZII)V", at = @At("TAIL"))
	private void cladblocks$renderShapePicker(float tickDelta, boolean screenOpen, int mouseX, int mouseY, CallbackInfo ci) {
		ShapePickerClient.render();
	}
}
