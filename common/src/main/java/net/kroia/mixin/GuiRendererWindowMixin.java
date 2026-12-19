package net.kroia.mixin;

// mc>=1.21.6 only (GuiRenderer was added in 1.21.6); registered in modutilities.mixins.json of the 1.21.6+ branches.

//import com.mojang.blaze3d.platform.Window; // mc>=1.21.6 mc<=1.21.11
//import net.minecraft.client.renderer.state.WindowRenderState; // mc>=26.1
//import org.objectweb.asm.Opcodes; // mc>=26.1
//import net.kroia.modutilities.gui.client.OffscreenGuiRenderer; // mc>=1.21.6
//import net.minecraft.client.gui.render.GuiRenderer; // mc>=1.21.6
//import org.spongepowered.asm.mixin.Mixin; // mc>=1.21.6
//import org.spongepowered.asm.mixin.injection.At; // mc>=1.21.6
//import org.spongepowered.asm.mixin.injection.Redirect; // mc>=1.21.6
//import org.spongepowered.asm.mixin.Unique; // mc>=26.3
//import org.spongepowered.asm.mixin.injection.Inject; // mc>=26.3
//import org.spongepowered.asm.mixin.injection.callback.CallbackInfo; // mc>=26.3
//import com.mojang.renderpearl.api.commands.RenderPass; // mc>=26.3
//import net.minecraft.client.Minecraft; // mc>=26.3
//import net.minecraft.client.gui.navigation.ScreenRectangle; // mc>=26.3

/**
 * While {@link OffscreenGuiRenderer} renders, makes the vanilla GuiRenderer size its projection, scissor and
 * item atlas from the offscreen target instead of the window. No effect on normal screen rendering.
 */
//@Mixin(GuiRenderer.class) // mc>=1.21.6
//public class GuiRendererWindowMixin { // mc>=1.21.6
    //@Redirect(method = "*", require = 0, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;getWidth()I")) // mc>=1.21.6 mc<=1.21.11
    //private int modutilities$offscreenWidth(Window window) { // mc>=1.21.6 mc<=1.21.11
        //OffscreenGuiRenderer.Size size = OffscreenGuiRenderer.activeSize(); // mc>=1.21.6 mc<=1.21.11
        //return size != null ? size.width() : window.getWidth(); // mc>=1.21.6 mc<=1.21.11
    //} // mc>=1.21.6 mc<=1.21.11

    //@Redirect(method = "*", require = 0, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;getHeight()I")) // mc>=1.21.6 mc<=1.21.11
    //private int modutilities$offscreenHeight(Window window) { // mc>=1.21.6 mc<=1.21.11
        //OffscreenGuiRenderer.Size size = OffscreenGuiRenderer.activeSize(); // mc>=1.21.6 mc<=1.21.11
        //return size != null ? size.height() : window.getHeight(); // mc>=1.21.6 mc<=1.21.11
    //} // mc>=1.21.6 mc<=1.21.11

    //@Redirect(method = "*", require = 0, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;getGuiScale()I")) // mc>=1.21.6 mc<=1.21.11
    //private int modutilities$offscreenGuiScale(Window window) { // mc>=1.21.6 mc<=1.21.11
        //OffscreenGuiRenderer.Size size = OffscreenGuiRenderer.activeSize(); // mc>=1.21.6 mc<=1.21.11
        //return size != null ? size.guiScale() : window.getGuiScale(); // mc>=1.21.6 mc<=1.21.11
    //} // mc>=1.21.6 mc<=1.21.11
    //@Redirect(method = "*", require = 0, at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/state/WindowRenderState;width:I", opcode = Opcodes.GETFIELD)) // mc>=26.1
    //private int modutilities$offscreenWidthField(WindowRenderState window) { // mc>=26.1
        //OffscreenGuiRenderer.Size size = OffscreenGuiRenderer.activeSize(); // mc>=26.1
        //return size != null ? size.width() : window.width; // mc>=26.1
    //} // mc>=26.1

    //@Redirect(method = "*", require = 0, at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/state/WindowRenderState;height:I", opcode = Opcodes.GETFIELD)) // mc>=26.1
    //private int modutilities$offscreenHeightField(WindowRenderState window) { // mc>=26.1
        //OffscreenGuiRenderer.Size size = OffscreenGuiRenderer.activeSize(); // mc>=26.1
        //return size != null ? size.height() : window.height; // mc>=26.1
    //} // mc>=26.1

    //@Redirect(method = "*", require = 0, at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/state/WindowRenderState;guiScale:I", opcode = Opcodes.GETFIELD)) // mc>=26.1
    //private int modutilities$offscreenGuiScaleField(WindowRenderState window) { // mc>=26.1
        //OffscreenGuiRenderer.Size size = OffscreenGuiRenderer.activeSize(); // mc>=26.1
        //return size != null ? size.guiScale() : window.guiScale; // mc>=26.1
    //} // mc>=26.1

    // MU-204: 26.3 throws "Scissor size must be >0" when a scissor clamped to the target is empty (an element lying
    // outside the window). Vanilla only checks the unclamped rect. Skip the draw instead of clipping to nothing.
    //@Unique private boolean modutilities$skipDraw; // mc>=26.3

    //@Inject(method = "executeDraw", at = @At("HEAD")) // mc>=26.3
    //private void modutilities$resetSkip(CallbackInfo ci) { // mc>=26.3
        //modutilities$skipDraw = false; // mc>=26.3
    //} // mc>=26.3

    //@Inject(method = "enableScissor", at = @At("HEAD"), cancellable = true) // mc>=26.3
    //private void modutilities$emptyScissor(ScreenRectangle rect, RenderPass pass, CallbackInfo ci) { // mc>=26.3
        //WindowRenderState window = Minecraft.getInstance().gameRenderer.gameRenderState().windowRenderState; // mc>=26.3
        //OffscreenGuiRenderer.Size size = OffscreenGuiRenderer.activeSize(); // mc>=26.3
        //int scale = size != null ? size.guiScale() : window.guiScale; // mc>=26.3
        //int width = size != null ? size.width() : window.width; // mc>=26.3
        //int height = size != null ? size.height() : window.height; // mc>=26.3
        //int w = Math.min(rect.right() * scale, width) - rect.left() * scale; // mc>=26.3
        //int h = Math.min(rect.bottom() * scale, height) - rect.top() * scale; // mc>=26.3
        //if (w <= 0 || h <= 0) { // mc>=26.3
            //modutilities$skipDraw = true; // mc>=26.3
            //ci.cancel(); // mc>=26.3
        //} // mc>=26.3
    //} // mc>=26.3

    //@Redirect(method = "executeDraw", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/RenderPass;drawIndexed(IIIII)V")) // mc>=26.3
    //private void modutilities$skipEmptyDraw(RenderPass pass, int a, int b, int c, int d, int e) { // mc>=26.3
        //if (!modutilities$skipDraw) pass.drawIndexed(a, b, c, d, e); // mc>=26.3
    //} // mc>=26.3
//} // mc>=1.21.6
