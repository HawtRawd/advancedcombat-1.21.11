package net.hawtrawd.mixin;

import net.hawtrawd.AdvancedCombat;
import net.hawtrawd.combat.CombatState;
import net.hawtrawd.combat.PlayerClass;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityKnockbackMixin {

    // Target the 'knockback' method.
    // ordinal = 0 grabs the first 'double' parameter, which is the knockback strength.
    @ModifyVariable(method = "knockback", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private double applyHeavyKnockbackResistance(double originalStrength) {

        // Check if the entity being knocked back is a Player
        if ((Object) this instanceof Player player) {

            CombatState state = player.getAttached(AdvancedCombat.COMBAT_STATE);

            // If they are a HEAVY class, make them stand their ground!
            if (state != null && state.playerClass == PlayerClass.HEAVY) {

                // Cut the knockback distance in half (50% reduction)
                return originalStrength * 0.5;
            }
        }

        // If not a Heavy, return the normal knockback strength
        return originalStrength;
    }
}