package com.periut.cladblocks.mixin;

import com.periut.cladblocks.client.ShapePickerClient;
import net.minecraft.entity.player.PlayerInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While the shape picker is up, the mouse wheel moves through it and leaves the hotbar slot alone. */
@Mixin(PlayerInventory.class)
public class ShapePickerScrollMixin {

	@Inject(method = "scrollInHotbar(I)V", at = @At("HEAD"), cancellable = true)
	private void cladblocks$scrollShapePicker(int direction, CallbackInfo ci) {
		if (ShapePickerClient.onScroll(direction)) {
			ci.cancel();
		}
	}
}
