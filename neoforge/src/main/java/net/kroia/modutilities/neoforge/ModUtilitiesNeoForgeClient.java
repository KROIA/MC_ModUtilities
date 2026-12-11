package net.kroia.modutilities.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import net.kroia.modutilities.ModUtilitiesMod;
import net.kroia.modutilities.layered.LayeredLookRegistry;
import net.kroia.modutilities.layered.client.LayeredItemRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/** NeoForge client hook: attaches the shared layered item renderer to every registered base item. */
@EventBusSubscriber(modid = ModUtilitiesMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ModUtilitiesNeoForgeClient {
    private ModUtilitiesNeoForgeClient() {}

    @SubscribeEvent
    public static void onRegisterClientExtensions(RegisterClientExtensionsEvent event) {
        IClientItemExtensions ext = new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer; // lazy: Minecraft singleton must be constructed
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    Minecraft mc = Minecraft.getInstance();
                    renderer = new BlockEntityWithoutLevelRenderer(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels()) {
                        @Override
                        public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack pose,
                                                 MultiBufferSource buffers, int light, int overlay) {
                            LayeredItemRenderer.render(stack, ctx, pose, buffers, light, overlay);
                        }
                    };
                }
                return renderer;
            }
        };
        for (LayeredLookRegistry.BaseItem b : LayeredLookRegistry.bases())
            event.registerItem(ext, b.item().get());
    }
}
