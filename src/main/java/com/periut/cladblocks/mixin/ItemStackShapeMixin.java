package com.periut.cladblocks.mixin;

import com.periut.cladblocks.picker.ShapePicker;
import com.periut.retroapi.component.RetroComponents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A held block with a shape picked (see {@link ShapePicker}) places as that shape. Hooked on the stack
 * rather than on BlockItem so it covers every block item subclass; every other stack runs untouched.
 */
@Mixin(ItemStack.class)
public class ItemStackShapeMixin {

	@Inject(method = "useOnBlock(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/world/World;IIII)Z",
		at = @At("HEAD"), cancellable = true)
	private void cladblocks$placeAsShape(PlayerEntity player, World world, int x, int y, int z, int side,
			CallbackInfoReturnable<Boolean> cir) {
		ItemStack self = (ItemStack) (Object) this;
		if (player != null && RetroComponents.has(self, ShapePicker.SHAPE) && ShapePicker.isMaterial(self)) {
			cir.setReturnValue(ShapePicker.place(self, player, world, x, y, z, side));
		}
	}
}
