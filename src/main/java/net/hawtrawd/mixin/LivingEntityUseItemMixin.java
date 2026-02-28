package net.hawtrawd.mixin;

import net.hawtrawd.AdvancedCombat;
import net.hawtrawd.combat.CombatState;
import net.hawtrawd.combat.PlayerClass;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntityUseItemMixin {

    // Triggers the moment any entity starts using an item (like a shield)
    @Inject(method = "startUsingItem", at = @At("HEAD"))
    private void onStartUsingItem(InteractionHand hand, CallbackInfo ci) {
        if ((Object) this instanceof Player player && !player.level().isClientSide()) {

            CombatState state = player.getAttached(AdvancedCombat.COMBAT_STATE);

            // Only the All-Rounder needs to track this
            if (state != null && state.playerClass == PlayerClass.ALL_ROUNDER) {
                state.lastBlockTime = player.level().getGameTime();
                player.setAttached(AdvancedCombat.COMBAT_STATE, state);
            }
        }
    }
}