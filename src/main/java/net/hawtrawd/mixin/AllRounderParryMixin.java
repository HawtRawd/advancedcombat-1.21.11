package net.hawtrawd.mixin;

import net.hawtrawd.AdvancedCombat;
import net.hawtrawd.combat.CombatState;
import net.hawtrawd.combat.PlayerClass;
import net.hawtrawd.network.CombatSyncPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class AllRounderParryMixin {

    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void onHurtServer(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player player) {
            CombatState state = player.getAttached(AdvancedCombat.COMBAT_STATE);

            if (state == null || state.playerClass != PlayerClass.ALL_ROUNDER) return;

            if (player.isBlocking() || state.isCustomBlocking) {
                long currentTime = level.getGameTime();
                long timeSinceBlock = currentTime - state.lastBlockTime;

                // --- THE PARRY WINDOW (10 ticks = 0.5 seconds) ---
                if (timeSinceBlock <= 10) {

                    // 1. Buff the Defender
                    player.addEffect(new MobEffectInstance(MobEffects.SPEED, 40, 0)); // Speed I for 2s
                    state.stamina = Math.min(100f, state.stamina + 15f); // Recover 15 stamina
                    player.setAttached(AdvancedCombat.COMBAT_STATE, state);

                    // 2. Punish the Attacker
                    Entity rawAttacker = source.getEntity();
                    Entity directAttacker = source.getDirectEntity();
                    if (rawAttacker instanceof LivingEntity attacker && rawAttacker == directAttacker) {

                        // Give everyone Slowness V (amplifier 4) for 1.5s (30 ticks)
                        attacker.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 4));

                        if (attacker instanceof ServerPlayer attackingPlayer) {
                            // It's a Player! Drain their stamina.
                            CombatState attackerState = attackingPlayer.getAttached(AdvancedCombat.COMBAT_STATE);
                            if (attackerState != null) {
                                attackerState.preParryStamina = attackerState.stamina;
                                attackerState.stamina = 0f;
                                attackerState.parryStunTimer = 30; // Start the 1.5s stun timer

                                attackingPlayer.setAttached(AdvancedCombat.COMBAT_STATE, attackerState);
                                ServerPlayNetworking.send(attackingPlayer, new CombatSyncPayload(attackerState.stamina, attackerState.comboCount, attackerState.comboTimer,  attackerState.specialCooldownTimer, attackerState.playerClass.name(), attackerState.zoneTimer, attackerState.critState));
                            }
                        } else {
                            // It's a Mob! Give them Weakness V so they hit like a wet noodle.
                            attacker.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30, 4));
                        }
                    }
                    // --- 3. PARRY VFX & SFX ---
                    // A sharp, metallic clash (Anvil placed at 2.0 pitch sounds like a heavy sword block)
                    level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.ANVIL_PLACE, net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 2.0f);

                    // A secondary "swoosh" of magic to signify the stamina recovery
                    level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_SWEEP, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.5f);

                    // A violent burst of cyan "Enchanted Hit" sparks
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.ENCHANTED_HIT, player.getX(), player.getY() + 1.0, player.getZ(), 40, 0.5, 0.5, 0.5, 0.3);

                    // A secondary burst of white crit particles for the flash
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, player.getX(), player.getY() + 1.0, player.getZ(), 15, 0.4, 0.4, 0.4, 0.5);
                    // -----------------------------

                    // 3. Perfect Parry: Cancel all damage and knockback!
                    cir.setReturnValue(false);
                    return;
                }

                // --- NORMAL BLOCK (Missed the parry window) ---
                if (state.stamina >= 10f) {
                    state.stamina -= 10f; // Tax them 10 stamina for blocking
                    player.setAttached(AdvancedCombat.COMBAT_STATE, state);
                    // (We don't cancel here. Vanilla shield mechanics will block the damage, but we successfully drained their stamina!)
                }
            }
        }
    }
}