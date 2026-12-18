package net.kroia.fabric;

import net.fabricmc.api.ClientModInitializer;
//import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents; // mc<=1.21.3
//import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry; // mc<=1.21.3
//import net.kroia.modutilities.layered.LayeredLookRegistry; // mc<=1.21.3
//import net.kroia.modutilities.layered.client.LayeredItemRenderer; // mc<=1.21.3
import net.kroia.modutilities.layered.client.LayeredSpecialRenderer; // mc>=1.21.4

/** Fabric client hook: attaches the shared layered item renderer to every registered base item. */
public final class ModUtilitiesFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // CLIENT_STARTED: all mods have initialized, so every base item is registered and its supplier resolves.
        //ClientLifecycleEvents.CLIENT_STARTED.register(client -> { // mc<=1.21.3
            //for (LayeredLookRegistry.BaseItem b : LayeredLookRegistry.bases()) // mc<=1.21.3
                //BuiltinItemRendererRegistry.INSTANCE.register(b.item().get(), LayeredItemRenderer::render); // mc<=1.21.3
        //}); // mc<=1.21.3
        LayeredSpecialRenderer.registerViaVanillaMapper(); // mc>=1.21.4
    }
}
