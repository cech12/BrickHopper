package de.cech12.brickhopper.client;

import de.cech12.brickhopper.Constants;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

public class FabricBrickHopperClientMod implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        Registry.register(BuiltInClientRegistries.MENU_SCREEN, BuiltInRegistries.MENU.getKey(Constants.BRICK_HOPPER_MENU_TYPE.get()), BrickHopperScreen.CONSTRUCTOR);
    }

}
