package com.periut.cladblocks.mixin;

import com.periut.cladblocks.camo.CreativeBreak;
import net.minecraft.client.InteractionManager;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Singleplayer's break (the multiplayer client's too, which drops nothing anyway): see {@link CreativeBreak}. */
@Mixin(InteractionManager.class)
public class CladCreativeBreakClientMixin {
	@Shadow @Final protected Minecraft minecraft;

	@Inject(method = "breakBlock", at = @At("HEAD"))
	private void cladblocks$beginBreak(int x, int y, int z, int direction, CallbackInfoReturnable<Boolean> cir) {
		CreativeBreak.begin(this.minecraft.world, this.minecraft.player, x, y, z);
	}

	@Inject(method = "breakBlock", at = @At("RETURN"))
	private void cladblocks$endBreak(int x, int y, int z, int direction, CallbackInfoReturnable<Boolean> cir) {
		CreativeBreak.end();
	}
}
