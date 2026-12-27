package de.cech12.brickhopper.client;

import de.cech12.brickhopper.Constants;
import de.cech12.brickhopper.inventory.BrickHopperContainer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.NotNull;

public class BrickHopperScreen extends AbstractContainerScreen<BrickHopperContainer> {
    public static final MenuScreens.ScreenConstructor<BrickHopperContainer, BrickHopperScreen> CONSTRUCTOR = BrickHopperScreen::new;

    /** The Identifier containing the gui texture for the hopper */
    private static final Identifier HOPPER_GUI_TEXTURE = Constants.id("textures/gui/container/brick_hopper.png");

    public BrickHopperScreen(BrickHopperContainer screenContainer, Inventory inv, Component titleIn) {
        super(screenContainer, inv, titleIn, 176, 133);
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    public void extractBackground(@NotNull GuiGraphicsExtractor guiGraphics) {
        int i = (this.width - this.imageWidth) / 2;
        int j = (this.height - this.imageHeight) / 2;
        guiGraphics.blit(GuiPipeline.TEXTURED, HOPPER_GUI_TEXTURE, i, j, 0, 0, this.imageWidth, this.imageHeight, 256, 256);
    }
}
