package net.hawtrawd;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.hawtrawd.combat.CombatState;
import net.hawtrawd.combat.PlayerClass;
import net.hawtrawd.network.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public class AdvancedCombatClient implements ClientModInitializer {

	private static boolean hasOpenedMenu = false;
	private static boolean wasCustomBlocking = false; // Add this!
	private static boolean wasAttackPressed = false;
	public static int impactFrameTimer = 0;
	@Override
	public void onInitializeClient() {

		KeyMapping specialKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.advancedcombat.special",
				GLFW.GLFW_KEY_C, // 'C' for Special
				KeyMapping.Category.GAMEPLAY
		));
		ClientPlayNetworking.registerGlobalReceiver(ImpactFramePayload.TYPE, (payload, context) -> {
			context.client().execute(() -> {
				// Set the screen flash for exactly 3 ticks!
				impactFrameTimer = 3;
			});
		});
		HudRenderCallback.EVENT.register(new CombatHudOverlay());
		ClientPlayNetworking.registerGlobalReceiver(CombatSyncPayload.TYPE, (payload, context) -> {
			// We must execute this on the main client thread to avoid crashing
			context.client().execute(() -> {
				if (context.client().player != null) {
					// Get the client's local combat state
					CombatState state = context.client().player.getAttached(AdvancedCombat.COMBAT_STATE);
					if (state == null) {
						state = new CombatState();
					}
					// Update the HUD's values with the true Server values!
					state.stamina = payload.stamina();
					state.comboCount = payload.comboCount();
					state.comboTimer = payload.comboTimer();
					state.playerClass = PlayerClass.valueOf(payload.className());
					state.specialCooldownTimer = payload.specialCooldown();
					state.zoneTimer = payload.zoneTimer();
					state.critState = payload.critState();

					context.client().player.setAttached(AdvancedCombat.COMBAT_STATE, state);
				}
			});
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (impactFrameTimer > 0) {
				impactFrameTimer--;
			}
			CombatState state = null;
            if (client.player != null && client.level != null) {

                state = client.player.getAttached(AdvancedCombat.COMBAT_STATE);

                // If we don't have a state yet from the server, create a dummy one
                if (state == null) {
                    state = new CombatState();
                    client.player.setAttached(AdvancedCombat.COMBAT_STATE, state);
                }

                // Now we can safely check if the class is NONE!
                if (state.playerClass == PlayerClass.NONE) {
                    if (!hasOpenedMenu) {
                        hasOpenedMenu = true;
                        client.setScreen(new ClassSelectionScreen());
                    }
                } else {
                    hasOpenedMenu = false;
                }
            }
            if (client.player != null && state != null && state.playerClass == PlayerClass.ALL_ROUNDER) {

                // Check if they are sneaking (Shift) and holding Use (RMB)
                boolean isSneaking = client.player.isCrouching();
                boolean isUsing = client.options.keyUse.isDown();
                boolean isGuardingNow = isSneaking && isUsing;

                // Did the state change this exact tick?
                if (isGuardingNow != wasCustomBlocking) {
                    wasCustomBlocking = isGuardingNow;

                    // Tell the server we raised (or lowered) our guard!
                    ClientPlayNetworking.send(new BlockStatePayload(isGuardingNow));
                }
            }
			if (client.player != null && specialKey.consumeClick()) {
				state = client.player.getAttached(AdvancedCombat.COMBAT_STATE);
				// Just send the packet to the server, the server does the math!
				if (state != null) {
					ClientPlayNetworking.send(new SpecialAttackPayload());
				}
			}
			// Listen for raw Left Clicks without breaking vanilla block breaking
			boolean isAttacking = client.options.keyAttack.isDown();
			if (isAttacking && !wasAttackPressed) {
				state = client.player.getAttached(AdvancedCombat.COMBAT_STATE);

				// If the QTE is currently active, send the click to the server!
				if (state != null && state.critState > 0) {
					ClientPlayNetworking.send(new CritClickPayload());
				}
			}
			wasAttackPressed = isAttacking;
        });
		KeyMapping dashKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.advancedcombat.dash", // The translation key
				GLFW.GLFW_KEY_R,           // Default key
				KeyMapping.Category.MOVEMENT // Category in the controls menu
		));

		// 2. Listen for the key press inside your existing ClientTickEvents loop
		// (You can put this right below your class selection GUI check!)
		ClientTickEvents.END_CLIENT_TICK.register(client -> {

			// ... (Your existing GUI lock code is here) ...

			// The Dash Logic
			if (client.player != null && dashKey.consumeClick()) {
				CombatState state = client.player.getAttached(AdvancedCombat.COMBAT_STATE);

				if (state != null && state.playerClass == PlayerClass.LIGHT && state.stamina >= 30.0f) {
					state.stamina -= 30.0f;

					// 1. Get raw WASD input
					float forward = client.player.input.getMoveVector().y; // W = 1, S = -1
					float strafe = client.player.input.getMoveVector().x;     // A = 1, D = -1

					// If standing completely still, default to dashing forward
					if (forward == 0 && strafe == 0) {
						forward = 1.0f;
					}

					// 2. Convert camera rotation (yaw) to radians
					float yaw = client.player.getYRot() * ((float) Math.PI / 180.0F);

					// 3. MATH: Calculate X and Z based on input and camera angle
					double dashX = strafe * Math.cos(yaw) - forward * Math.sin(yaw);
					double dashZ = forward * Math.cos(yaw) + strafe * Math.sin(yaw);

					// 4. Normalize the vector (so diagonal dashing isn't faster) and apply speed
					double dashPower = 1.8; // Bumped up slightly since we removed the hop
					Vec3 dashVec = new Vec3(dashX, 0.0, dashZ).normalize().scale(dashPower);

					// 5. Apply movement!
					// We keep their current Y movement so if they dash while falling, they don't magically float.
					client.player.setDeltaMovement(dashVec.x, client.player.getDeltaMovement().y, dashVec.z);
					ClientPlayNetworking.send(new DashPayload());
				}
			}
		});
	}
}