package com.periut.cladblocks.mixin;

import com.periut.cladblocks.client.CladPick;
import com.periut.retroapi.gamemode.RetroGameMode;
import com.periut.retroapi.gamemode.RetroGameModes;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.hit.HitResultType;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Middle click on a clad block picks what builds it again (see {@link CladPick}). Runs before RetroAPI's
 * creative pick (priority 900), which knows only the block id and so would give the bare frame.
 */
@Mixin(value = Minecraft.class, priority = 900)
public class CladPickBlockMixin {
	@Shadow public ClientPlayerEntity player;
	@Shadow public World world;
	@Shadow public HitResult crosshairTarget;

	@Inject(method = "handlePickBlock", at = @At("HEAD"), cancellable = true)
	private void cladblocks$pickClad(CallbackInfo ci) {
		HitResult hit = this.crosshairTarget;
		if (this.player == null || this.world == null || hit == null || hit.type != HitResultType.BLOCK) {
			return;
		}
		ItemStack frame = CladPick.frameAt(this.world, hit.blockX, hit.blockY, hit.blockZ);
		if (frame == null) {
			return;
		}
		ItemStack shaped = CladPick.shapedAt(this.world, hit.blockX, hit.blockY, hit.blockZ);
		boolean creative = RetroGameModes.get(this.player) == RetroGameMode.CREATIVE;
		if (CladPick.pick(this.player.inventory, shaped, frame, creative)) {
			ci.cancel();
		}
	}
}
