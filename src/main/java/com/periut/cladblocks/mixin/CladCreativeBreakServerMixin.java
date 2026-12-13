package com.periut.cladblocks.mixin;

import com.periut.cladblocks.camo.CreativeBreak;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerInteractionManager;
import net.minecraft.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A dedicated server's break: see {@link CreativeBreak}. */
@Mixin(ServerPlayerInteractionManager.class)
public class CladCreativeBreakServerMixin {
	@Shadow private ServerWorld world;
	@Shadow public PlayerEntity player;

	@Inject(method = "tryBreakBlock", at = @At("HEAD"))
	private void cladblocks$beginBreak(int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
		CreativeBreak.begin(this.world, this.player, x, y, z);
	}

	@Inject(method = "tryBreakBlock", at = @At("RETURN"))
	private void cladblocks$endBreak(int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
		CreativeBreak.end();
	}
}
