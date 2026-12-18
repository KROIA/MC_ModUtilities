package net.kroia.modutilities.layered.client;

//import com.mojang.blaze3d.vertex.PoseStack; // mc>=1.21.4
//import com.mojang.serialization.MapCodec; // mc>=1.21.4
//import net.kroia.modutilities.ModUtilitiesMod; // mc>=1.21.4
//import net.kroia.modutilities.layered.LayeredLook; // mc>=1.21.4
//import net.kroia.modutilities.layered.LayeredLookRegistry; // mc>=1.21.4
//import net.minecraft.client.model.geom.EntityModelSet; // mc>=1.21.4 mc<=1.21.8
//import net.minecraft.client.renderer.MultiBufferSource; // mc>=1.21.4 mc<=1.21.8
//import net.minecraft.client.renderer.SubmitNodeCollector; // mc>=1.21.9
//import net.minecraft.client.renderer.special.SpecialModelRenderer; // mc>=1.21.4
//import net.minecraft.client.renderer.special.SpecialModelRenderers; // mc>=1.21.4
//import net.minecraft.resources.ResourceLocation; // mc>=1.21.4 mc<=1.21.10
//import net.minecraft.resources.Identifier; // mc>=1.21.11
//import net.minecraft.util.ExtraCodecs; // mc>=1.21.4
//import net.minecraft.world.item.ItemDisplayContext; // mc>=1.21.4
//import net.minecraft.world.item.ItemStack; // mc>=1.21.4
//import org.jetbrains.annotations.Nullable; // mc>=1.21.4

//import java.lang.reflect.Field; // mc>=1.21.4
//import java.lang.reflect.Modifier; // mc>=1.21.4

/**
 * MC 1.21.4+ only (the whole file is inactive on older versions). Item-model "special" renderer of the layered
 * look, replacing the removed BlockEntityWithoutLevelRenderer / BuiltinItemRendererRegistry path. A mod references it
 * from {@code assets/<ns>/items/<item>.json} as {@code "type": "modutilities:layered"} (see {@link net.kroia.modutilities.layered.LayeredLookRegistry});
 * drawing is delegated to {@link LayeredItemRenderer}.
 */
//public final class LayeredSpecialRenderer implements SpecialModelRenderer<LayeredSpecialRenderer.Arg> { // mc>=1.21.4

    //public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(ModUtilitiesMod.MOD_ID, "layered"); // mc>=1.21.4 mc<=1.21.10
    //public static final Identifier ID = Identifier.fromNamespaceAndPath(ModUtilitiesMod.MOD_ID, "layered"); // mc>=1.21.11

    /**
     * What the item model extracts from a stack. The look and the symbol version are part of it so the GUI item atlas
     * (1.21.6+), which caches icons by this argument, redraws when a look or a runtime symbol changes.
     */
    //public record Arg(ItemStack stack, LayeredLook look, int symbolVersion) {} // mc>=1.21.4

    //public record Unbaked() implements SpecialModelRenderer.Unbaked { // mc>=1.21.4 mc<=1.21.11
    //public record Unbaked() implements SpecialModelRenderer.Unbaked<Arg> { // mc>=26.1
        //public static final MapCodec<Unbaked> MAP_CODEC = MapCodec.unit(new Unbaked()); // mc>=1.21.4

        //@Override // mc>=1.21.4
        //public SpecialModelRenderer<?> bake(EntityModelSet modelSet) { // mc>=1.21.4 mc<=1.21.8
        //public SpecialModelRenderer<?> bake(SpecialModelRenderer.BakingContext context) { // mc>=1.21.9 mc<=1.21.11
        //public SpecialModelRenderer<Arg> bake(SpecialModelRenderer.BakingContext context) { // mc>=26.1
            //return new LayeredSpecialRenderer(); // mc>=1.21.4
        //} // mc>=1.21.4

        //@Override // mc>=1.21.4
        //public MapCodec<? extends SpecialModelRenderer.Unbaked> type() { // mc>=1.21.4 mc<=1.21.11
        //public MapCodec<? extends SpecialModelRenderer.Unbaked<Arg>> type() { // mc>=26.1
            //return MAP_CODEC; // mc>=1.21.4
        //} // mc>=1.21.4
    //} // mc>=1.21.4

    //@Override // mc>=1.21.4 mc<=1.21.8
    //public void render(@Nullable Arg arg, ItemDisplayContext context, PoseStack poseStack, // mc>=1.21.4 mc<=1.21.8
                       //MultiBufferSource buffers, int light, int overlay, boolean hasFoil) { // mc>=1.21.4 mc<=1.21.8
        //if (arg != null) // mc>=1.21.4 mc<=1.21.8
            //LayeredItemRenderer.render(arg.stack(), context, poseStack, buffers, light, overlay); // mc>=1.21.4 mc<=1.21.8
    //} // mc>=1.21.4 mc<=1.21.8

    //@Override // mc>=1.21.9
    //public void submit(@Nullable Arg arg, ItemDisplayContext context, PoseStack poseStack, // mc>=1.21.9 mc<=1.21.11
    //public void submit(@Nullable Arg arg, PoseStack poseStack, // mc>=26.1
                       //SubmitNodeCollector collector, int light, int overlay, boolean hasFoil, int outlineColor) { // mc>=1.21.9
        //if (arg != null) // mc>=1.21.9
            //LayeredItemRenderer.render(arg.stack(), context, poseStack, collector, light, overlay); // mc>=1.21.9 mc<=1.21.11
            //LayeredItemRenderer.render(arg.stack(), ItemDisplayContext.NONE, poseStack, collector, light, overlay); // mc>=26.1
    //} // mc>=1.21.9

    // Card box with margin in z: layers stack in front of and behind the card, a few thousandths each.
    //@Override // mc>=1.21.6 mc<=1.21.10
    //public void getExtents(java.util.Set<org.joml.Vector3f> extents) { for (float x : new float[]{0f, 1f}) for (float y : new float[]{0f, 1f}) for (float z : new float[]{7f / 16f, 9f / 16f}) extents.add(new org.joml.Vector3f(x, y, z)); } // mc>=1.21.6 mc<=1.21.10
    //@Override // mc>=1.21.11
    //public void getExtents(java.util.function.Consumer<org.joml.Vector3fc> extents) { for (float x : new float[]{0f, 1f}) for (float y : new float[]{0f, 1f}) for (float z : new float[]{7f / 16f, 9f / 16f}) extents.accept(new org.joml.Vector3f(x, y, z)); } // mc>=1.21.11

    //@Override // mc>=1.21.4
    //public Arg extractArgument(ItemStack stack) { // mc>=1.21.4
        //return new Arg(stack, LayeredLookRegistry.resolveLook(stack), LayeredLookRegistry.symbolVersion()); // mc>=1.21.4
    //} // mc>=1.21.4

    /**
     * Fabric has no API for special item renderer types, so the type is added to the vanilla id mapper directly.
     * The field is located by type, so it works with any mappings. Must run before the first resource reload (client
     * init). NeoForge uses RegisterSpecialModelRendererEvent instead.
     */
    //@SuppressWarnings("unchecked") // mc>=1.21.4
    //public static void registerViaVanillaMapper() { // mc>=1.21.4
        //try { // mc>=1.21.4
            //for (Field field : SpecialModelRenderers.class.getDeclaredFields()) { // mc>=1.21.4
                //if (Modifier.isStatic(field.getModifiers()) && field.getType() == ExtraCodecs.LateBoundIdMapper.class) { // mc>=1.21.4
                    //field.setAccessible(true); // mc>=1.21.4
                    //((ExtraCodecs.LateBoundIdMapper<ResourceLocation, MapCodec<? extends SpecialModelRenderer.Unbaked>>) field.get(null)) // mc>=1.21.4 mc<=1.21.10
                    //((ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends SpecialModelRenderer.Unbaked>>) field.get(null)) // mc>=1.21.11
                            //.put(ID, Unbaked.MAP_CODEC); // mc>=1.21.4
                    //return; // mc>=1.21.4
                //} // mc>=1.21.4
            //} // mc>=1.21.4
            //ModUtilitiesMod.LOGGER.error("[Layered] special renderer id mapper not found"); // mc>=1.21.4
        //} catch (ReflectiveOperationException | RuntimeException e) { // mc>=1.21.4
            //ModUtilitiesMod.LOGGER.error("[Layered] special renderer registration failed", e); // mc>=1.21.4
        //} // mc>=1.21.4
    //} // mc>=1.21.4
//} // mc>=1.21.4
