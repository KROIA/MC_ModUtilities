package net.kroia.modutilities.neoforge;

//import com.mojang.blaze3d.vertex.PoseStack; // mc<=1.21.3
import net.kroia.modutilities.ModUtilitiesMod;
//import net.kroia.modutilities.layered.LayeredLookRegistry; // mc<=1.21.3
//import net.kroia.modutilities.layered.client.LayeredItemRenderer; // mc<=1.21.3
import net.kroia.modutilities.layered.client.LayeredSpecialRenderer; // mc>=1.21.4
//import net.minecraft.client.Minecraft; // mc<=1.21.3
//import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer; // mc<=1.21.3
//import net.minecraft.client.renderer.MultiBufferSource; // mc<=1.21.3
//import net.minecraft.world.item.ItemDisplayContext; // mc<=1.21.3
//import net.minecraft.world.item.ItemStack; // mc<=1.21.3
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
//import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions; // mc<=1.21.3
//import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent; // mc<=1.21.3
import net.neoforged.neoforge.client.event.RegisterSpecialModelRendererEvent; // mc>=1.21.4

/** NeoForge client hook: attaches the shared layered item renderer to every registered base item. */
@EventBusSubscriber(modid = ModUtilitiesMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT) // mc<=1.21.5
//@EventBusSubscriber(modid = ModUtilitiesMod.MOD_ID, value = Dist.CLIENT) // mc>=1.21.6
public final class ModUtilitiesNeoForgeClient {
    private ModUtilitiesNeoForgeClient() {}

    //@SubscribeEvent // mc<=1.21.3
    //public static void onRegisterClientExtensions(RegisterClientExtensionsEvent event) { // mc<=1.21.3
        //IClientItemExtensions ext = new IClientItemExtensions() { // mc<=1.21.3
            //private BlockEntityWithoutLevelRenderer renderer; // lazy: Minecraft singleton must be constructed // mc<=1.21.3
            //@Override // mc<=1.21.3
            //public BlockEntityWithoutLevelRenderer getCustomRenderer() { // mc<=1.21.3
                //if (renderer == null) { // mc<=1.21.3
                    //Minecraft mc = Minecraft.getInstance(); // mc<=1.21.3
                    //renderer = new BlockEntityWithoutLevelRenderer(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels()) { // mc<=1.21.3
                        //@Override // mc<=1.21.3
                        //public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack pose, // mc<=1.21.3
                                                 //MultiBufferSource buffers, int light, int overlay) { // mc<=1.21.3
                            //LayeredItemRenderer.render(stack, ctx, pose, buffers, light, overlay); // mc<=1.21.3
                        //} // mc<=1.21.3
                    //}; // mc<=1.21.3
                //} // mc<=1.21.3
                //return renderer; // mc<=1.21.3
            //} // mc<=1.21.3
        //}; // mc<=1.21.3
        //for (LayeredLookRegistry.BaseItem b : LayeredLookRegistry.bases()) // mc<=1.21.3
            //event.registerItem(ext, b.item().get()); // mc<=1.21.3
    //} // mc<=1.21.3

    @SubscribeEvent // mc>=1.21.4
    public static void onRegisterSpecialModelRenderers(RegisterSpecialModelRendererEvent event) { // mc>=1.21.4
        event.register(LayeredSpecialRenderer.ID, LayeredSpecialRenderer.Unbaked.MAP_CODEC); // mc>=1.21.4
    } // mc>=1.21.4
}
