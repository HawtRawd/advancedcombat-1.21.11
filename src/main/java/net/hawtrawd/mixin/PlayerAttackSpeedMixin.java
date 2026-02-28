package net.hawtrawd.mixin;

import net.hawtrawd.AdvancedCombat;
import net.hawtrawd.combat.CombatState;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerAttackSpeedMixin {

    @Inject(method = "getAttackStrengthScale", at = @At("HEAD"), cancellable = true)
    private void alwaysFullPower(float adjustTicks, CallbackInfoReturnable<Float> cir) {
        CombatState state = ((Player)(Object)this).getAttached(AdvancedCombat.COMBAT_STATE);
        if (state != null && state.barrageTimer > 0) {
            cir.setReturnValue(1.0f); // Forces the game to think the sword is fully recharged!
        }
    }
}