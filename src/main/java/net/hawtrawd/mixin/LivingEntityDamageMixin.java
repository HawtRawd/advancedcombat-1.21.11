package net.hawtrawd.mixin;

import net.hawtrawd.AdvancedCombat;
import net.hawtrawd.combat.CombatState;
import net.hawtrawd.combat.PlayerClass;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityDamageMixin {

    // We target the "hurtServer" method, which handles damage on the server in 1.21+
    // argsOnly = true and ordinal = 0 means "grab the first float parameter in this method" (which is the damage amount)
    @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float applyDamageModifiers(float originalDamage, ServerLevel level, DamageSource source) {

        Entity rawAttacker = source.getEntity();
        if (rawAttacker instanceof Player attackerPlayer) {
            CombatState attackerState = attackerPlayer.getAttached(AdvancedCombat.COMBAT_STATE);

            if (attackerState != null && attackerState.barrageTimer > 0) {
                // Strip the enemy's invincibility frames completely so they can be spammed!
                ((LivingEntity)(Object)this).invulnerableTime = 0;

                // Reduce the damage by 15% per hit as requested
                originalDamage *= 0.85f;
            }
            if (attackerPlayer instanceof ServerPlayer serverPlayer) {
                // Formats the damage to 2 decimal places and sends it to the Action Bar (true)
                String debugText = String.format("§c⚔ Damage Dealt: %.2f", originalDamage);
                serverPlayer.displayClientMessage(Component.literal(debugText), true);
            }
        }

        // Check if the entity getting hurt is a Player
        if ((Object) this instanceof Player player) {

            // Get their combat state safely
            CombatState state = player.getAttached(AdvancedCombat.COMBAT_STATE);

            // If they are a HEAVY class, reduce the damage!
            if (state != null && state.playerClass == PlayerClass.HEAVY) {

                // Flat 20% damage reduction
                float reducedDamage = originalDamage * 0.8f;

                // (Optional Debug: Print to console so you know it worked!)
                // System.out.println("Heavy passive triggered! Reduced " + originalDamage + " damage to " + reducedDamage);

                return reducedDamage;
            }
        }

        // If not a Heavy player, just return the normal damage
        return originalDamage;
    }
}