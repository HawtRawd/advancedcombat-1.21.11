package net.hawtrawd.mixin;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.hawtrawd.AdvancedCombat;
import net.hawtrawd.combat.CombatState;
import net.hawtrawd.network.CombatSyncPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class PlayerAttackMixin {
    @Shadow
    public abstract @Nullable GameType gameMode();

    @Inject(method = "attack(Lnet/minecraft/world/entity/Entity;)V",     at = @At("HEAD"), cancellable = true)
    private void onAttack(Entity target, CallbackInfo ci){
        System.out.println("mixin fired");
        Player player = (Player) (Object) this;
        // Ensure we are on the logical server
        if (!player.level().isClientSide()) {
            CombatState state = player.getAttached(AdvancedCombat.COMBAT_STATE);

            // If the state is missing, we can't do combat logic
            if (state == null) {
                state = new CombatState(); // This uses your default 100 stamina constructor
                player.setAttached(AdvancedCombat.COMBAT_STATE, state);
            }

            float attackCost = 20.0f;

            // --- ATTACK SUCCESSFUL ---
            // Deduct stamina
            if (state != null) {
                boolean isCreative = player.isCreative();
                // NEW: If Barrage is active, the attacks are completely free!
                if (state.barrageTimer > 0) {
                    // Let the attack go through normally without deducting stamina
                }
                // OTHERWISE: Charge normal stamina for the attack
                else if (state.stamina >= attackCost) {
                    if(!isCreative)
                        state.stamina -= 20.0f;
                    state.comboCount++;
                    if (state.critState == 0) {
                        boolean inZone = state.zoneTimer > 0;
                        float baseChance = inZone ? 0.025f : 0.0000001f;
                        float maxChance = inZone ? 0.30f : 0.15f;

                        // Cap the combo factor at 1.0 (50 hits)
                        float comboFactor = Math.min(1.0f, state.comboCount / 50.0f);

                        // The exponential curve
                        float chance = baseChance + (maxChance - baseChance) * (float)Math.pow(comboFactor, 3);

                        // Roll the dice! (Math.random() returns 0.0 to 1.0)
                        if (Math.random() <= chance) {
                            // START THE QTE!
                            state.critState = 1; // "Get Ready"

                            // Random delay between 10 and 40 ticks (0.5s to 2.0s)
                            state.critTimer = 10 + (int)(Math.random() * 30);
                            state.critTargetId = target.getId(); // Remember the victim!

                            player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 0.5f);
                            player.setAttached(AdvancedCombat.COMBAT_STATE, state);
                            ServerPlayNetworking.send((net.minecraft.server.level.ServerPlayer) player, new CombatSyncPayload(state.stamina, state.comboCount, state.comboTimer, state.specialCooldownTimer, state.playerClass.name(), state.zoneTimer, state.critState));
                        }
                    }
                    state.comboTimer = 60;
                    player.setAttached(AdvancedCombat.COMBAT_STATE, state);
                    ServerPlayNetworking.send((ServerPlayer) player, new CombatSyncPayload(state.stamina, state.comboCount, state.comboTimer,
                            state.specialCooldownTimer, state.playerClass.name(), state.zoneTimer, state.critState));
                } else {
                    ci.cancel();
                    return;
                    // Not enough stamina, cancel attack
                }

            }

            // Sync to the specific player's client immediately
            if (player instanceof ServerPlayer serverPlayer) {
                ServerPlayNetworking.send(serverPlayer, new CombatSyncPayload(state.stamina, state.comboCount, state.comboTimer,
                        state.specialCooldownTimer, state.playerClass.name(), state.zoneTimer, state.critState));
            }
            System.out.println("mixin launched");
        }
    }
}
