package net.hawtrawd;

import com.llamalad7.mixinextras.lib.apache.commons.ObjectUtils;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.hawtrawd.combat.CombatState;
import net.hawtrawd.combat.PlayerClass;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

public class CombatHudOverlay implements HudRenderCallback {

    @Override
    public void onHudRender(GuiGraphics guiGraphics, DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();

        if(client.player == null) return;

        // Ask for the state, but DON'T force Fabric to create it
        CombatState state = client.player.getAttached(AdvancedCombat.COMBAT_STATE);

        // If the server hasn't given us our stats yet, just fake it for the HUD
        if (state == null) {
            state = new CombatState(); // Uses your default constructor (100 stamina)
        }

        int width = client.getWindow().getGuiScaledWidth();
        int height = client.getWindow().getGuiScaledHeight();

        int x = width - 100;
        int y = height - 40;

        int centerX = client.getWindow().getGuiScaledWidth() / 2;
        int centerY = client.getWindow().getGuiScaledHeight() / 2;

        if(state.stamina < 20.0f)
            guiGraphics.drawString(client.font, "Stamina: " + (float)state.stamina, x, y, 0xFFFF0000);
        else
            guiGraphics.drawString(client.font, "Stamina: " + (float)state.stamina, x, y, 0xFF00FF00);
        if (state.playerClass != net.hawtrawd.combat.PlayerClass.NONE) {
            guiGraphics.drawString(client.font, "Class: " + state.playerClass.name(), x, y - 30, 0xFFFFFFFF);
        }
        if (state.comboCount > 0){
            guiGraphics.drawString(client.font, "Combo: " + state.comboCount, x, y - 15, 0xFFFFBB00, true);
        }
        if (state.specialCooldownTimer > 0 && state.playerClass != PlayerClass.ALL_ROUNDER)
            guiGraphics.drawString(client.font, "Special: NOT READY ", x, y + 15, 0xFFFFFF00, true);
        else guiGraphics.drawString(client.font, "Special: READY ", x, y + 15, 0xFF00FFFF, true);
        if (state.critState == 1) {
            guiGraphics.drawCenteredString(client.font, "§eGET READY...", centerX, centerY - 40, 0xFF971220);
        } else if (state.critState == 2) {
            guiGraphics.drawCenteredString(client.font, "§c⚡ CLICK NOW! ⚡", centerX, centerY - 40, 0xFFFFEA00);
        }
        // Draw the Zone Buff
        if (state.zoneTimer > 0) {
            // Drawing this right above your stamina bar!
            guiGraphics.drawString(client.font, "§b❄ IN THE ZONE ❄", x, y - 45, 0xFFFFFFFF);
        }
        // --- IMPACT FRAMES ---
        if (net.hawtrawd.AdvancedCombatClient.impactFrameTimer > 0) {
            int screenWidth = client.getWindow().getGuiScaledWidth();
            int screenHeight = client.getWindow().getGuiScaledHeight();

            // Alternates colors: Tick 3 (White), Tick 2 (Black), Tick 1 (White)
            int flashColor = (net.hawtrawd.AdvancedCombatClient.impactFrameTimer % 2 == 0) ? 0xFF000000 : 0xFFFFFFFF;

            // Fills the entire screen with the solid color!
            guiGraphics.fill(0, 0, screenWidth, screenHeight, flashColor);
        }
    }
}
