package net.hawtrawd;

import net.fabricmc.api.ModInitializer;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.hawtrawd.combat.PlayerClass;
import net.hawtrawd.network.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.hawtrawd.combat.CombatState;
import net.hawtrawd.network.CombatSyncPayload;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.List;

public class AdvancedCombat implements ModInitializer {
	public static final String MOD_ID = "advancedcombat";

	// This logger is used to write text to the console and the log file.
	// It is considered best practice to use your mod id as the logger's name.
	// That way, it's clear which mod wrote info, warnings, and errors.
	public static final AttachmentType<CombatState> COMBAT_STATE = AttachmentRegistry.<CombatState>builder()
			.persistent(CombatState.CODEC) // Saves to hard drive
			.copyOnDeath()                 // Transfers to new body when you respawn
			.buildAndRegister(Identifier.fromNamespaceAndPath("advancedcombat", "combat_state"));
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		// Notice this is playS2C (Server to Client) instead of playC2S!
		PayloadTypeRegistry.playS2C().register(ImpactFramePayload.TYPE, ImpactFramePayload.CODEC);
		PayloadTypeRegistry.playS2C().register(CombatSyncPayload.TYPE, CombatSyncPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(ClassChoicePayload.TYPE, ClassChoicePayload.CODEC);
		PayloadTypeRegistry.playC2S().register(DashPayload.TYPE, DashPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(CritClickPayload.TYPE, CritClickPayload.CODEC);
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				CombatState state = player.getAttached(COMBAT_STATE);
				if (state == null) {
					state = new CombatState();
					player.setAttached(AdvancedCombat.COMBAT_STATE, state);
				}

				boolean isDirty = false;

				if(state.stamina < 500.0f) {
					state.stamina += 0.5f;
					if (state.stamina > 500.0f){
						state.stamina = 500.0f;
					}
					isDirty = true;
				}

				if(state.comboTimer > 0){
					state.comboTimer--;
					if (state.comboTimer <= 0){
						state.comboCount = 0;
						isDirty = true;
					}
				}

				// --- SPECIAL ATTACK TIMERS ---
				if (state.barrageTimer > 0) {
					state.barrageTimer--;
					isDirty = true;
				}

				// Count down the universal special cooldown!
				if (state.specialCooldownTimer > 0) {
					state.specialCooldownTimer--;
					isDirty = true;
				}

				// --- IN THE ZONE BUFFS ---
				if (state.zoneTimer > 0) {
					state.zoneTimer--;
					// Double Stamina Regen!
					if (state.stamina < 500.0f) {
						state.stamina += 0.5f;
					}
					// --- IN THE ZONE AURA VFX ---
					// We use modulo 2 so it only spawns a particle every other tick (10 times a second)
					// This keeps it looking cool without lagging out the server or blinding the player!
					if (state.zoneTimer % 2 == 0) {
						((net.minecraft.server.level.ServerLevel) player.level()).sendParticles(
								net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,
								// Randomize the X/Y/Z slightly so it envelops their whole body
								player.getX() + (Math.random() - 0.5),
								player.getY() + (Math.random() * 2.0),
								player.getZ() + (Math.random() - 0.5),
								1, 0.0, 0.0, 0.0, 0.0 // 1 particle, zero speed so it lingers
						);
					}
					if (state.zoneTimer == 0) {
						syncZoneAttributes(player, false);
					}
					isDirty = true;
				}

				// --- CRITICAL QTE LOGIC ---
				if (state.critState == 1) { // GET READY...
					state.critTimer--;
					if (state.critTimer <= 0) {
						// LIGHTS OUT!
						state.critState = 2;
						state.critTimer = 7; // 10 ticks (0.5s) to react!

						// High pitched ping to yell at the player to click!
						player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.NOTE_BLOCK_PLING.value(), net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 2.0f);
						isDirty = true;
					}
				}
				else if (state.critState == 2) { // CLICK NOW!
					state.critTimer--;
					if (state.critTimer <= 0) {
						// FAILED! Too slow.
						state.critState = 0;
						state.comboCount = 0; // Break combo
						state.zoneTimer = 0;  // Kick them out of the zone

						player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§cMissed the critical opening! Combo broken."));
						player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.GLASS_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 0.5f);
						syncZoneAttributes(player, false);
						isDirty = true;
					}
				}

				if(isDirty){
					player.setAttached(COMBAT_STATE, state);
					ServerPlayNetworking.send(player, new CombatSyncPayload(state.stamina, state.comboCount, state.comboTimer,
							state.specialCooldownTimer, state.playerClass.name(), state.zoneTimer, state.critState));
				}

			}
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				CombatState state = player.getAttached(COMBAT_STATE);
				if (state == null) continue;
				boolean isDirty = false;

				// --- 1. HANDLE PARRY STUN TIMER ---
				if (state.parryStunTimer > 0) {
					state.parryStunTimer--;
					state.stamina = 0f; // Lock stamina at 0 while stunned
					isDirty = true;

					// Did the stun just finish? Give it back!
					if (state.parryStunTimer == 0) {
						state.stamina = state.preParryStamina;
					}
				}
				// Only regenerate stamina if they ARE NOT stunned
				else if (state.stamina < 100.0f) {
					state.stamina += 0.5f;
					if (state.stamina > 100.0f) state.stamina = 100.0f;
					isDirty = true;
				}

				// ... (Your combo timer logic goes here) ...

				// --- 2. ALL-ROUNDER BLOCKING PENALTY ---
				if (state.playerClass == PlayerClass.ALL_ROUNDER && (player.isBlocking() || state.isCustomBlocking)) {
					// Apply Slowness V for just 2 ticks at a time so it vanishes instantly when they lower the shield
					player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 2, 4, false, false, false));
				}

				if (state.isSlamming) {
					// Completely prevent vanilla fall damage from building up while slamming!
					player.fallDistance = 0.0f;

					if (state.slamTimer > 0) {
						state.slamTimer--;
					}
					// Wait until they touch the ground (or water)
					else if (player.onGround() || player.isInWater()) {

						state.isSlamming = false;
						isDirty = true;

						// 1. Take a teeny tiny bit of self damage (1.0 = half a heart)
						DamageSource recoilSource = new DamageSource(
								player.level().registryAccess()
										.getOrThrow(SLAM_RECOIL_KEY)
						);

						// 2. Take the teeny tiny bit of self damage using the custom source!
						player.hurtServer((net.minecraft.server.level.ServerLevel) player.level(), recoilSource, 1.0f);

						// 2. The AoE Math! Get all living entities within a 4-block radius
						AABB splashBox = player.getBoundingBox().inflate(4.0);
						List<LivingEntity> targets = player.level().getEntitiesOfClass(LivingEntity.class, splashBox);

						for (LivingEntity target : targets) {
							if (target != player) { // Don't hit yourself!

								double distance = player.distanceTo(target);

								// Double check true spherical distance, not just the square bounding box
								if (distance <= 4.0) {
									// SCALABLE DAMAGE: 15 damage at point-blank, scales down to 3 damage at the outer edge
									float damage = (float) (15.0 - (distance * 3.0));

									target.hurtServer((net.minecraft.server.level.ServerLevel) player.level(), player.damageSources().playerAttack(player), damage);

									// Launch enemies into the air for cinematic effect!
									target.setDeltaMovement(target.getDeltaMovement().add(0.0, 0.6, 0.0));
									target.hurtMarked = true;
								}
							}
						}

						// 3. Play visual explosion and sound!
						player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(), net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
						((net.minecraft.server.level.ServerLevel)player.level()).sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION, player.getX(), player.getY(), player.getZ(), 3, 1.0, 0.0, 1.0, 0.0);
					}
				}

				// Save and Sync
				if (isDirty) {
					player.setAttached(COMBAT_STATE, state);
					ServerPlayNetworking.send(player, new CombatSyncPayload(state.stamina, state.comboCount, state.comboTimer,
							state.specialCooldownTimer, state.playerClass.name(), state.zoneTimer, state.critState));
				}

			}
		});
		ServerPlayNetworking.registerGlobalReceiver(CritClickPayload.TYPE, (payload, context) -> {
			context.server().execute(() -> {
				ServerPlayer player = context.player();
				CombatState state = player.getAttached(COMBAT_STATE);

				if (state != null && state.critState > 0) {
					if (state.critState == 1) {
						// JUMPED THE START! Pressed LMB too early.
						state.critState = 0;
						state.comboCount = 0;
						state.zoneTimer = 0;
						syncZoneAttributes(player, false);
						player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§cAttacked too early! Combo broken."));
					}
					else if (state.critState == 2) {
						// SUCCESS! PERFECT TIMING!
						state.critState = 0;
						state.zoneTimer = 2400; // 120 seconds in the zone!
						syncZoneAttributes(player, true);
						ServerPlayNetworking.send(player, new ImpactFramePayload());
						// Execute the target!
						net.minecraft.world.entity.Entity target = player.level().getEntity(state.critTargetId);
						if (target instanceof LivingEntity livingTarget) {
							// Massive 30 damage, completely ignores I-Frames
							livingTarget.invulnerableTime = 0;
							livingTarget.hurt(player.damageSources().playerAttack(player), 30.0f);

							// Massive Knockback
							livingTarget.setDeltaMovement(livingTarget.getDeltaMovement().add(player.getLookAngle().scale(1.5)).add(0, 0.5, 0));
							livingTarget.hurtMarked = true;

							net.minecraft.server.level.ServerLevel serverLevel = (net.minecraft.server.level.ServerLevel) player.level();

							// 1. A localized Warden shockwave right on the target's chest
							DustParticleOptions crimsonDust = new DustParticleOptions(0xFF0000, 2.5f);

							// Let's add a secondary color for depth! Pure Black dust, Scale 3.0x
							DustParticleOptions blackDust = new DustParticleOptions(0, 3.0f);

							// Send 70 particles of each color flying outward
							serverLevel.sendParticles(crimsonDust, livingTarget.getX(), livingTarget.getY() + 1.0, livingTarget.getZ(), 70, 0.5, 0.5, 0.5, 0.5);
							serverLevel.sendParticles(blackDust, livingTarget.getX(), livingTarget.getY() + 1.0, livingTarget.getZ(), 70, 0.5, 0.5, 0.5, 0.5);
							serverLevel.sendParticles(ParticleTypes.EXPLOSION, livingTarget.getX(), livingTarget.getY() + 1.0, livingTarget.getZ(), 20, 0.3, 0.5, 0.3, 0.1);

							// 3. The Sound: A devastating, echoing thunder crack mixed with the classic crit sound
							serverLevel.playSound(null, livingTarget.blockPosition(), SoundEvents.DRAGON_FIREBALL_EXPLODE, net.minecraft.sounds.SoundSource.PLAYERS, 1.5f, 0.8f);
							serverLevel.playSound(null, livingTarget.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), net.minecraft.sounds.SoundSource.PLAYERS, 1.5f, 0.8f);
							serverLevel.playSound(null, livingTarget.blockPosition(), net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_CRIT, net.minecraft.sounds.SoundSource.PLAYERS, 1.5f, 0.8f);
							// ------------------------------
							player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_CRIT, net.minecraft.sounds.SoundSource.PLAYERS, 1.5f, 0.8f);
						}
					}

					player.setAttached(COMBAT_STATE, state);
					ServerPlayNetworking.send(player, new CombatSyncPayload(state.stamina, state.comboCount, state.comboTimer, state.specialCooldownTimer, state.playerClass.name(), state.zoneTimer, state.critState));
				}
			});
		});
		ServerPlayNetworking.registerGlobalReceiver(ClassChoicePayload.TYPE, (payload, context) -> {
			// Execute on the main server thread safely
			context.server().execute(() -> {
				ServerPlayer player = context.player();

				// Get their combat state
				CombatState state = player.getAttached(COMBAT_STATE);
				if (state == null) {
					state = new CombatState();
				}

				// Convert the String from the packet into our PlayerClass Enum
				try {
					state.playerClass = PlayerClass.valueOf(payload.chosenClass());

					// Save it!
					player.setAttached(COMBAT_STATE, state);
					syncClassAttributes(player, state.playerClass, false);
					ServerPlayNetworking.send(player, new CombatSyncPayload(state.stamina, state.comboCount, state.comboTimer,
							state.specialCooldownTimer, state.playerClass.name(), state.zoneTimer, state.critState));
					// Send a chat message to confirm it worked
					player.sendSystemMessage(Component.literal("You have chosen the path of the " + state.playerClass.name() + "!").withColor(0x00FF00));

				} catch (IllegalArgumentException e) {
					System.out.println("Invalid class choice received: " + payload.chosenClass());
				}
			});
		});
		// 1. Register the Payload
		PayloadTypeRegistry.playC2S().register(BlockStatePayload.TYPE, BlockStatePayload.CODEC);

		// 2. The Receiver
		ServerPlayNetworking.registerGlobalReceiver(BlockStatePayload.TYPE, (payload, context) -> {
			context.server().execute(() -> {
				ServerPlayer player = context.player();
				CombatState state = player.getAttached(COMBAT_STATE);

				if (state != null && state.playerClass == PlayerClass.ALL_ROUNDER) {
					state.isCustomBlocking = payload.isBlocking();

					// If they just raised their guard, record the exact millisecond!
					if (payload.isBlocking()) {
						state.lastBlockTime = player.level().getGameTime();
					}

					player.setAttached(COMBAT_STATE, state);
				}
			});
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.player;
			CombatState state = player.getAttached(COMBAT_STATE);

			if (state == null) {
				state = new CombatState();
				player.setAttached(COMBAT_STATE, state);
			}

			// Sync it immediately so the GUI stays closed!
			ServerPlayNetworking.send(player, new CombatSyncPayload(state.stamina, state.comboCount, state.comboTimer,
					state.specialCooldownTimer, state.playerClass.name(), state.zoneTimer, state.critState));
			syncClassAttributes(player, state.playerClass, false);
			syncZoneAttributes(player, state.zoneTimer > 0);
		});

		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			CombatState state = newPlayer.getAttached(COMBAT_STATE);
			if (state != null) {
				// Remind the client's HUD who they are after they wake up in bed!
				ServerPlayNetworking.send(newPlayer, new CombatSyncPayload(state.stamina, state.comboCount, state.comboTimer,
						state.specialCooldownTimer, state.playerClass.name(), state.zoneTimer, state.critState));
				syncClassAttributes(newPlayer, state.playerClass, false);
				syncZoneAttributes(newPlayer, state.zoneTimer > 0);
			}
		});

		PayloadTypeRegistry.playC2S().register(SpecialAttackPayload.TYPE, SpecialAttackPayload.CODEC);

		// 2. Receiver
		ServerPlayNetworking.registerGlobalReceiver(SpecialAttackPayload.TYPE, (payload, context) -> {
			context.server().execute(() -> {
				ServerPlayer player = context.player();
				CombatState state = player.getAttached(COMBAT_STATE);

				if (state != null) {

					// LIGHT CLASS: BARRAGE
					// Check that they have 40 stamina AND the cooldown is ready (0)
					if (state.playerClass == PlayerClass.LIGHT && state.stamina >= 40.0f && state.specialCooldownTimer == 0) {
						state.stamina -= 100.0f;
						state.barrageTimer = 60; // 3 seconds of free attacks

						// Set the Cooldown! (300 ticks = 15 seconds)
						state.specialCooldownTimer = 300;

						player.setAttached(COMBAT_STATE, state);
						ServerPlayNetworking.send(player, new CombatSyncPayload(state.stamina, state.comboCount, state.comboTimer,
								state.specialCooldownTimer, state.playerClass.name(), state.zoneTimer, state.critState));

						// Optional: Play a sound effect so the player knows it activated!
						player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.WITHER_SHOOT, net.minecraft.sounds.SoundSource.PLAYERS, 0.5f, 2.0f);
					}
					else if (state.playerClass == PlayerClass.HEAVY && state.stamina >= 40.0f && state.specialCooldownTimer == 0 && !state.isSlamming) {
						state.stamina -= 100.0f;
						state.specialCooldownTimer = 300; // 15 second cooldown

						// Set the slam flags
						state.isSlamming = true;
						state.slamTimer = 10; // 0.5 seconds before we check for ground impact

						// LAUNCH THE PLAYER! (Adds 1.5 velocity straight up)
						player.setDeltaMovement(player.getDeltaMovement().add(0.0, 1.5, 0.0));
						player.hurtMarked = true; // Forces the server to send the new velocity to the client

						// Play a launch sound
						player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.IRON_GOLEM_ATTACK, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 0.5f);

						player.setAttached(COMBAT_STATE, state);
						ServerPlayNetworking.send(player, new CombatSyncPayload(state.stamina, state.comboCount, state.comboTimer,
								state.specialCooldownTimer, state.playerClass.name(), state.zoneTimer, state.critState));
					}
				}
			});
		});

		// 1. Register the Dash Payload


		// 2. The Server Receiver
		ServerPlayNetworking.registerGlobalReceiver(DashPayload.TYPE, (payload, context) -> {
			context.server().execute(() -> {
				ServerPlayer player = context.player();
				CombatState state = player.getAttached(COMBAT_STATE);

				if (state != null && state.playerClass == PlayerClass.LIGHT) {
					// Check if they are trying to cheat the server
					if (state.stamina >= 75.0f) {
						// Deduct stamina
						state.stamina -= 75.0f;

						// Reset combo timer to keep them in combat
						state.comboTimer = 60;
						// --- SHADOW STEP VFX & SFX ---
						net.minecraft.server.level.ServerLevel serverLevel = (net.minecraft.server.level.ServerLevel) player.level();

						// Burst of 25 pitch-black ink particles and 15 large smoke particles
						serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.SQUID_INK, player.getX(), player.getY() + 1.0, player.getZ(), 25, 0.4, 0.5, 0.4, 0.0);
						serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 1.0, player.getZ(), 15, 0.4, 0.5, 0.4, 0.05);

						// Play a high-pitched Enderman teleport sound (volume 0.6, pitch 1.8)
						serverLevel.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.ENDERMAN_TELEPORT, net.minecraft.sounds.SoundSource.PLAYERS, 0.6f, 1.8f);
						// -----------------------------

						player.setAttached(COMBAT_STATE, state);

						// Sync the new stamina to their HUD
						ServerPlayNetworking.send(player, new CombatSyncPayload(state.stamina, state.comboCount, state.comboTimer,
								state.specialCooldownTimer, state.playerClass.name(), state.zoneTimer, state.critState));

						// Optional: Add some exhaustion (hunger drain)
					}
				}
			});
		});

		LOGGER.info("Hello Fabric world!");
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {

			// Creates the base command: /combatclass
			dispatcher.register(Commands.literal("combatclass")
					.requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) // Requires OP privileges

					// Adds the "reset" argument: /combatclass reset
					.then(Commands.literal("reset")
							.executes(context -> {
								// Get the player who typed the command
								ServerPlayer player = context.getSource().getPlayerOrException();

								CombatState state = player.getAttached(COMBAT_STATE);
								if (state == null) state = new CombatState();

								// Reset them to NONE
								state.playerClass = PlayerClass.NONE;
								player.setAttached(COMBAT_STATE, state);
								syncClassAttributes(player, state.playerClass, false);

								// Sync it immediately so the GUI pops open!
								ServerPlayNetworking.send(player, new CombatSyncPayload(state.stamina, state.comboCount, state.comboTimer,
										state.specialCooldownTimer, state.playerClass.name(), state.zoneTimer, state.critState));

								// Send a success message in chat
								context.getSource().sendSuccess(() -> Component.literal("Combat class reset! Choose a new path.").withColor(0xFFFF00), false);

								return 1; // Command success code
							})
					)
			);
		});
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {

			// Creates the base command: /combatclass
			dispatcher.register(Commands.literal("combatclass")
					.requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) // Requires OP privileges

					// Adds the "reset" argument: /combatclass reset
					.then(Commands.literal("check")
							.executes(context -> {
								// Get the player who typed the command
								ServerPlayer player = context.getSource().getPlayerOrException();

								CombatState state = player.getAttached(COMBAT_STATE);
								if (state == null) state = new CombatState();

								// Send a success message in chat
								CombatState finalState = state;
								context.getSource().sendSuccess(() -> Component.literal("Current combat class:" +
										finalState.playerClass.name()).withColor(0xFFFF00), false);

								return 1; // Command success code
							})
					)
			);
		});
	}
	public static final Identifier CLASS_DAMAGE_ID = Identifier.fromNamespaceAndPath("advancedcombat", "class_damage");
	public static final ResourceKey<DamageType> SLAM_RECOIL_KEY = ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath("advancedcombat", "slam_recoil"));
	public static final Identifier CLASS_SPEED_ID = Identifier.fromNamespaceAndPath("advancedcombat", "class_speed");

	public static void syncClassAttributes(ServerPlayer player, PlayerClass pClass, boolean isInTheZone) {
		AttributeInstance damageAttr = player.getAttribute(Attributes.ATTACK_DAMAGE);
		AttributeInstance speedAttr = player.getAttribute(Attributes.ATTACK_SPEED);

		if (damageAttr != null && speedAttr != null) {
			// 1. Always remove old modifiers first so they don't stack infinitely!
			damageAttr.removeModifier(CLASS_DAMAGE_ID);
			speedAttr.removeModifier(CLASS_SPEED_ID);
			// 2. Apply the new stats
			if (pClass == PlayerClass.HEAVY) {
				// HEAVY: +50% Damage, -40% Attack Speed (Longer Cooldown)
				damageAttr.addTransientModifier(new AttributeModifier(CLASS_DAMAGE_ID, 0.5, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
				speedAttr.addTransientModifier(new AttributeModifier(CLASS_SPEED_ID, -0.4, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
			}
			else if (pClass == PlayerClass.LIGHT) {
				// LIGHT: -30% Damage, +50% Attack Speed (Shorter Cooldown)
				damageAttr.addTransientModifier(new AttributeModifier(CLASS_DAMAGE_ID, -0.3, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
				speedAttr.addTransientModifier(new AttributeModifier(CLASS_SPEED_ID, 0.5, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
			}
			// ALL-ROUNDER and NONE just use vanilla stats, so we leave them empty!
		}
	}
	public static final Identifier ZONE_DAMAGE_ID = Identifier.fromNamespaceAndPath("advancedcombat", "zone_damage");
	public static final Identifier ZONE_SPEED_ID = Identifier.fromNamespaceAndPath("advancedcombat", "zone_speed");
	public static final Identifier ZONE_MOVESPEED_ID = Identifier.fromNamespaceAndPath("advancedcombat", "zone_movespeed");
	public static void syncZoneAttributes(ServerPlayer player, boolean inZone) {
		AttributeInstance damageAttr = player.getAttribute(Attributes.ATTACK_DAMAGE);
		AttributeInstance attackSpeedAttr = player.getAttribute(Attributes.ATTACK_SPEED);
		AttributeInstance moveSpeedAttr = player.getAttribute(Attributes.MOVEMENT_SPEED);

		if (damageAttr != null && attackSpeedAttr != null && moveSpeedAttr != null) {
			// 1. Always wipe the old modifiers first
			damageAttr.removeModifier(ZONE_DAMAGE_ID);
			attackSpeedAttr.removeModifier(ZONE_SPEED_ID);
			moveSpeedAttr.removeModifier(ZONE_MOVESPEED_ID);

			// 2. If they are in the zone, apply the buffs!
			if (inZone) {
				damageAttr.addTransientModifier(new AttributeModifier(ZONE_DAMAGE_ID, 0.15, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
				attackSpeedAttr.addTransientModifier(new AttributeModifier(ZONE_SPEED_ID, 0.15, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
				moveSpeedAttr.addTransientModifier(new AttributeModifier(ZONE_MOVESPEED_ID, 0.10, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
			}
		}
	}
}