package net.hawtrawd;

import net.hawtrawd.network.ClassChoicePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class ClassSelectionScreen extends Screen {

    public ClassSelectionScreen() {
        // The title of the screen (for screen readers and internal tracking)
        super(Component.literal("Choose Your Combat Class"));
    }

    @Override
    protected void init() {
        super.init();

        int buttonWidth = 120;
        int buttonHeight = 20;
        int centerX = this.width / 2 - (buttonWidth / 2);
        int startY = this.height / 2 - 40;

        // HEAVY BUTTON
        this.addRenderableWidget(Button.builder(Component.literal("Heavy (Tank/Slam)"), button -> {
            chooseClass("HEAVY");
        }).bounds(centerX, startY, buttonWidth, buttonHeight).build());

        // ALL-ROUNDER BUTTON
        this.addRenderableWidget(Button.builder(Component.literal("All-Rounder (Parry)"), button -> {
            chooseClass("ALL_ROUNDER");
        }).bounds(centerX, startY + 30, buttonWidth, buttonHeight).build());

        // LIGHT BUTTON
        this.addRenderableWidget(Button.builder(Component.literal("Light (Dash/Barrage)"), button -> {
            chooseClass("LIGHT");
        }).bounds(centerX, startY + 60, buttonWidth, buttonHeight).build());
    }

    private void chooseClass(String className) {
        // Send the packet to the server
        ClientPlayNetworking.send(new ClassChoicePayload(className));

        // Close the screen so the player can play
        if (this.minecraft != null) {
            this.minecraft.setScreen(null);
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // Draw the title text at the top
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, this.height / 2 - 80, 0xFFFFFF);

    }

    // Force the player to pick a class! They cannot press ESC to close this menu.
    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
