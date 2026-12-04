package net.kroia.modutilities.gui.client;

// mc>=1.21.6: GuiGraphics no longer draws; it records into a GuiRenderState that a GuiRenderer turns
// into draw calls at the end of the frame. Offscreen GUI rendering (DisplayBlocks, RecipeImageExporter)
// therefore needs its own GuiRenderState + GuiRenderer. The vanilla GuiRenderer sizes its projection,
// scissor and item atlas from the window; GuiRendererWindowMixin substitutes the offscreen target size
// while render(...) runs. The whole file only exists on 1.21.6+; on older versions every line is commented out.

//import com.mojang.blaze3d.pipeline.RenderTarget; // mc>=1.21.6
//import com.mojang.blaze3d.systems.RenderSystem; // mc>=1.21.6
//import net.minecraft.client.Minecraft; // mc>=1.21.6
//import net.minecraft.client.gui.GuiGraphics; // mc>=1.21.6 mc<=1.21.11
//import net.minecraft.client.gui.GuiGraphicsExtractor; // mc>=26.1
//import net.minecraft.client.gui.render.GuiRenderer; // mc>=1.21.6
//import net.minecraft.client.gui.render.state.GuiRenderState; // mc>=1.21.6 mc<=1.21.11
//import net.minecraft.client.renderer.state.gui.GuiRenderState; // mc>=26.1
//import net.minecraft.client.renderer.MultiBufferSource; // mc>=1.21.6 mc<=26.1
//import net.minecraft.client.renderer.fog.FogRenderer; // mc>=1.21.6 mc<=26.1

//import java.util.List; // mc>=1.21.6

/**
 * Renders a GUI frame into a {@link RenderTarget} instead of the screen. Usage per frame:
 * {@code GuiGraphics g = begin();} draw into {@code g}, then {@code render(g, target, scale)}.
 * {@code scale} is pixels per GUI unit; the GUI area is {@code target.width / scale} x {@code target.height / scale}.
 */
//public final class OffscreenGuiRenderer implements AutoCloseable { // mc>=1.21.6

    /** Window metrics GuiRendererWindowMixin reports while an offscreen render is running, or null. */
    //public record Size(int width, int height, int guiScale) {} // mc>=1.21.6
    //private static Size activeSize; // mc>=1.21.6

    /** @return the offscreen size to report instead of the window's, or null when rendering normally. */
    //public static Size activeSize() { // mc>=1.21.6
        //return activeSize; // mc>=1.21.6
    //} // mc>=1.21.6

    /** True while the constructor builds its GuiRenderer; read by FabricSpecialGuiElementRegistryMixin. */
    //private static boolean constructing; // mc>=1.21.6 mc<=1.21.8
    //public static boolean isConstructing() { // mc>=1.21.6 mc<=1.21.8
        //return constructing; // mc>=1.21.6 mc<=1.21.8
    //} // mc>=1.21.6 mc<=1.21.8

    //private final GuiRenderState state = new GuiRenderState(); // mc>=1.21.6
    //private final GuiRenderer renderer; // mc>=1.21.6
    //private final FogRenderer fogRenderer = new FogRenderer(); // mc>=1.21.6 mc<=26.1
    // mc>=1.21.9: GUI item rendering goes through a submit-node collector + feature dispatcher. Own instances,
    // so an offscreen render during world rendering never flushes the level's submitted nodes.
    //private final net.minecraft.client.renderer.SubmitNodeStorage submitNodes = new net.minecraft.client.renderer.SubmitNodeStorage(); // mc>=1.21.9 mc<=26.1
    //private final net.minecraft.client.renderer.feature.FeatureRenderDispatcher featureDispatcher; // mc>=1.21.9

    /** @param bufferSource buffer source used for item rendering into the item atlas */
    //public OffscreenGuiRenderer(MultiBufferSource.BufferSource bufferSource) { // mc>=1.21.6 mc<=26.1
    //public OffscreenGuiRenderer() { // (26.2: no buffer sources; items render through the feature dispatcher) // mc>=26.2
        //constructing = true; // mc>=1.21.6 mc<=1.21.8
        //try { // mc>=1.21.6 mc<=1.21.8
            //renderer = new GuiRenderer(state, bufferSource, List.of()); // mc>=1.21.6 mc<=1.21.8
        //} finally { // mc>=1.21.6 mc<=1.21.8
            //constructing = false; // mc>=1.21.6 mc<=1.21.8
        //} // mc>=1.21.6 mc<=1.21.8
        //Minecraft mc = Minecraft.getInstance(); // mc>=1.21.9
        //featureDispatcher = new net.minecraft.client.renderer.feature.FeatureRenderDispatcher(submitNodes, mc.getBlockRenderer(), bufferSource, // mc>=1.21.9 mc<=1.21.11
        //featureDispatcher = new net.minecraft.client.renderer.feature.FeatureRenderDispatcher(submitNodes, mc.getModelManager(), bufferSource, // mc>=26.1 mc<=26.1
                //mc.getAtlasManager(), mc.renderBuffers().outlineBufferSource(), mc.renderBuffers().crumblingBufferSource(), mc.font); // mc>=1.21.9 mc<=1.21.11
                //mc.getAtlasManager(), mc.renderBuffers().outlineBufferSource(), mc.renderBuffers().crumblingBufferSource(), mc.font, mc.gameRenderer.getGameRenderState()); // mc>=26.1 mc<=26.1
        //renderer = new GuiRenderer(state, bufferSource, submitNodes, featureDispatcher, List.of()); // mc>=1.21.9 mc<=26.1
         // 26.2+: own dispatcher (own prepared frame) on the vanilla buffers; vanilla recycles the staged buffer each frame.
        //featureDispatcher = new net.minecraft.client.renderer.feature.FeatureRenderDispatcher(mc.gameRenderer.renderBuffers(), // mc>=26.2
                //mc.getModelManager(), mc.getAtlasManager(), mc.font, mc.gameRenderer.gameRenderState()); // mc>=26.2
        //renderer = new GuiRenderer(state, featureDispatcher, List.of()); // mc>=26.2
    //} // mc>=1.21.6

    /** Starts a new frame and returns the GuiGraphics that records into it. */
    //public GuiGraphics begin() { // mc>=1.21.6 mc<=1.21.11
    //public GuiGraphicsExtractor begin() { // mc>=26.1
        //state.reset(); // mc>=1.21.6
        //return new GuiGraphics(Minecraft.getInstance(), state); // mc>=1.21.6 mc<=1.21.10
        //return new GuiGraphics(Minecraft.getInstance(), state, 0, 0); // mc>=1.21.11 mc<=1.21.11 (mouse position is unused offscreen)
        //return new GuiGraphicsExtractor(Minecraft.getInstance(), state, 0, 0); // mc>=26.1 (mouse position is unused offscreen)
    //} // mc>=1.21.6

    /**
     * Renders everything recorded since {@link #begin()} into {@code target}. Does not clear the target.
     * Restores the main render target, projection and fog afterwards.
     */
    //public void render(GuiGraphics graphics, RenderTarget target, int guiScale) { // mc>=1.21.6 mc<=1.21.11
    //public void render(GuiGraphicsExtractor graphics, RenderTarget target, int guiScale) { // mc>=26.1
        //Minecraft mc = Minecraft.getInstance(); // mc>=1.21.6
        //graphics.renderDeferredTooltip(); // mc>=1.21.6 mc<=1.21.8
        //graphics.renderDeferredElements(); // mc>=1.21.9 mc<=1.21.11 (tooltip + deferred outlines)
        //graphics.extractDeferredElements(0, 0, 0f); // mc>=26.1 (tooltip + deferred outlines)
        //RenderTarget prevTarget = ClientCompat.mainRenderTarget(); // mc>=1.21.6
        //var prevFog = RenderSystem.getShaderFog(); // mc>=1.21.6
        //RenderSystem.backupProjectionMatrix(); // mc>=1.21.6
        //activeSize = new Size(target.width, target.height, Math.max(1, guiScale)); // mc>=1.21.6
        //ClientCompat.setMainRenderTarget(target); // mc>=1.21.6
        //try { // mc>=1.21.6
            //renderer.render(fogRenderer.getBuffer(FogRenderer.FogMode.NONE)); // mc>=1.21.6 mc<=26.1
            //renderer.render(); // (GUI pass sets up its own fog) // mc>=26.2
            //renderer.incrementFrameNumber(); // mc>=1.21.6 mc<=1.21.11
            //renderer.endFrame(); // mc>=26.1
        //} finally { // mc>=1.21.6
            //ClientCompat.setMainRenderTarget(prevTarget); // mc>=1.21.6
            //activeSize = null; // mc>=1.21.6
            //RenderSystem.restoreProjectionMatrix(); // mc>=1.21.6
            //if (prevFog != null) RenderSystem.setShaderFog(prevFog); // mc>=1.21.6
            // GUI item rendering switched the shared lighting to ITEMS_FLAT/ITEMS_3D; the world (hand, entities) renders after us.
            //mc.gameRenderer.getLighting().setupFor(com.mojang.blaze3d.platform.Lighting.Entry.LEVEL); // mc>=1.21.6 mc<=26.1
            //mc.gameRenderer.lighting().setupFor(com.mojang.blaze3d.platform.Lighting.Entry.LEVEL); // mc>=26.2
        //} // mc>=1.21.6
    //} // mc>=1.21.6

    //@Override // mc>=1.21.6
    //public void close() { // mc>=1.21.6
        //renderer.close(); // mc>=1.21.6
        //fogRenderer.close(); // mc>=1.21.6 mc<=26.1
        //featureDispatcher.close(); // mc>=1.21.9
    //} // mc>=1.21.6
//} // mc>=1.21.6
