package net.kroia.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.kroia.modutilities.layered.LayeredLookRegistry;
import net.kroia.modutilities.layered.client.LayeredItemRenderer;

/** Fabric client hook: attaches the shared layered item renderer to every registered base item. */
public final class ModUtilitiesFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // CLIENT_STARTED: all mods have initialized, so every base item is registered and its supplier resolves.
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            for (LayeredLookRegistry.BaseItem b : LayeredLookRegistry.bases())
                BuiltinItemRendererRegistry.INSTANCE.register(b.item().get(), LayeredItemRenderer::render);
        });
    }
}
