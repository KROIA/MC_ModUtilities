package net.kroia.modutilities.layered.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.kroia.modutilities.layered.ItemLayer;
import net.kroia.modutilities.layered.LayeredLook;
import net.kroia.modutilities.layered.LayeredLookRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource; // mc<=1.21.8
//import net.minecraft.client.renderer.SubmitNodeCollector; // mc>=1.21.9
import net.minecraft.client.renderer.RenderType; // mc<=1.21.10
//import net.minecraft.client.renderer.rendertype.RenderType; // mc>=1.21.11
//import net.minecraft.client.renderer.rendertype.RenderTypes; // mc>=1.21.11
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.item.ItemStackRenderState; // mc>=1.21.4
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation; // mc<=1.21.10
//import net.minecraft.resources.Identifier; // mc>=1.21.11
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * The one shared renderer for items with a {@link LayeredLook}. The loader hooks (Fabric
 * {@code BuiltinItemRendererRegistry}, NeoForge {@code IClientItemExtensions}) call
 * {@link #render} for every item registered through {@link LayeredLookRegistry#registerBase}.
 *
 * <p>Drawn in order: the card sprite of the base item (front + back quad plus per-pixel edge extrusion, like a
 * vanilla flat item, 1/16 thick, centered), then each layer as a tinted front/back decal (game items too, the back one rotated 180 degrees about Y;
 * the back copies are placed mirrored in x so both sides show the same picture) at the
 * canvas of the card (see {@link #canvas}). Generalizes BankSystem's two-layer share renderer to N layers.
 */
public final class LayeredItemRenderer {
    private LayeredItemRenderer() {}

    private static final float Z_BACK = 7.5f / 16.0f;
    private static final float Z_FRONT = 8.5f / 16.0f;
    /** Decal lift per layer off the card face, avoids z-fighting. */
    private static final float DECAL_EPS = 0.0005f;
    /** Z thickness of a flat or unrotated block item layer; small so that later layers always sit in front of it. */
    private static final float ITEM_DEPTH = 0.002f;
    /** Per-sprite canvas box, see {@link #canvas}. */
    private static final Map<TextureAtlasSprite, float[]> CANVAS = new WeakHashMap<>();

    /** Per-sprite card geometry; weak keys so a resource reload (new sprite instances) frees stale entries. */
    private static final Map<TextureAtlasSprite, List<Quad>> CARD_GEOMETRY = new WeakHashMap<>();

    /** One quad: 4x xyz positions, 4x uv in sprite-local 0..1 space, one normal. */
    private record Quad(float[] pos, float[] uv, float nx, float ny, float nz) {}

    /**
     * Loader entry point. The pose already holds the display transform and the vanilla {@code translate(-0.5)},
     * geometry lives in [0..1] model space.
     *
     * @param stack   the stack to draw; items not registered as base are ignored
     * @param ctx     display context (unused, all contexts look the same)
     * @param pose    pose stack
     * @param buffers buffer source
     * @param light   packed light
     * @param overlay packed overlay
     */
    public static void render(ItemStack stack, ItemDisplayContext ctx, PoseStack pose,
                              MultiBufferSource buffers, int light, int overlay) { // mc<=1.21.8
                              //SubmitNodeCollector buffers, int light, int overlay) { // mc>=1.21.9
        LayeredLookRegistry.BaseItem base = LayeredLookRegistry.getBase(stack.getItem());
        if (base == null) return;
        Function<ResourceLocation, TextureAtlasSprite> atlas = atlas(); // mc<=1.21.10
        //Function<Identifier, TextureAtlasSprite> atlas = atlas(); // mc>=1.21.11

        LayeredLook look = LayeredLookRegistry.resolveLook(stack);
        ResourceLocation cardLoc = base.cardSpriteResolver() == null ? null : base.cardSpriteResolver().apply(stack); // mc<=1.21.10
        //Identifier cardLoc = base.cardSpriteResolver() == null ? null : base.cardSpriteResolver().apply(stack); // mc>=1.21.11
        TextureAtlasSprite card = atlas.apply(cardLoc != null ? cardLoc : base.cardSprite());
        int cardTint = look.cardTint() | 0xFF000000;
        List<Quad> cardQuads = CARD_GEOMETRY.computeIfAbsent(card, LayeredItemRenderer::buildCardGeometry);
        draw(buffers, cardType(), pose, (p, vc) -> {
            for (Quad q : cardQuads) emit(vc, p, q, card, cardTint, light, overlay);
        });

        List<ItemLayer> layers = look.layers();
        float[] cv = base.canvas() != null ? base.canvas() : canvas(card);
        float cx0 = cv[0], cx1 = cv[2], cyTop = 1f - cv[1], cyBot = 1f - cv[3]; // model space, y up
        float cw = cx1 - cx0, ch = cyTop - cyBot;
        float zCursor = Z_FRONT; // layers stack in z: each starts in front of everything the previous ones occupy
        for (int i = 0; i < layers.size(); i++) {
            ItemLayer layer = layers.get(i);
            Item gameItem = layer.itemOrNull();
            LayeredLookRegistry.Symbol sym = gameItem == null ? LayeredLookRegistry.getSymbol(layer.symbol()) : null;
            if (gameItem == null && sym == null) continue; // empty or unknown: draw nothing
            // area of the layer inside the canvas: whole box, or one of 9 positions of a half size box
            float[] area = ItemLayer.area(cv, layer.small(), layer.slot());
            float aw = area[2] - area[0], ah = area[3] - area[1], ax = area[0], ayBot = 1f - area[3];
            zCursor += DECAL_EPS;
            if (gameItem != null) {
                float lcx = ax + aw / 2f, lcy = ayBot + ah / 2f, lsize = Math.min(aw, ah);
                renderItemLayer(gameItem, layer, pose, buffers, light, overlay, ItemLayer.mirrorX(cv, lcx), lcy, lsize, zCursor, true);
                zCursor += renderItemLayer(gameItem, layer, pose, buffers, light, overlay, lcx, lcy, lsize, zCursor, false);
                continue;
            }
            float x0 = ax, x1 = ax + aw, y0 = ayBot, y1 = ayBot + ah;
            float bx0 = ItemLayer.mirrorX(cv, x1), bx1 = ItemLayer.mirrorX(cv, x0); // seen from behind: same place as in front
            float zf = zCursor, zb = Z_BACK + Z_FRONT - zf; // mirror of the front z stack
            int tint = layer.tint() | 0xFF000000; // cutout shader: force opaque
            TextureAtlasSprite sprite = null; // null = dynamic symbol, raw UV 0..1
            RenderType type;
            if (sym.isDynamic()) {
                //if (Minecraft.getInstance().getTextureManager().getTexture(sym.texture(), null) == null) continue; // not registered yet // mc<=1.21.3
                type = dynamicType(sym.texture());
            } else {
                sprite = atlas.apply(sym.sprite());
                type = cardType();
            }
            TextureAtlasSprite sp = sprite; // effectively final for the lambda
            Quad front = new Quad(new float[]{x0, y0, zf, x1, y0, zf, x1, y1, zf, x0, y1, zf},
                    new float[]{0, 1, 1, 1, 1, 0, 0, 0}, 0, 0, 1);
            Quad rear = new Quad(new float[]{bx0, y0, zb, bx0, y1, zb, bx1, y1, zb, bx1, y0, zb},
                    new float[]{1, 1, 1, 0, 0, 0, 0, 1}, 0, 0, -1); // u flipped: not mirrored from behind
            draw(buffers, type, pose, (p, vc) -> {
                emit(vc, p, front, sp, tint, light, overlay);
                emit(vc, p, rear, sp, tint, light, overlay);
            });
        }
    }

    /**
     * Draws a game item centered at (cx, cy) (model space) with edge length {@code size}.
     * Block items (3D GUI models) get their GUI display transform cancelled so they face forward and are squashed
     * flat in z; flat items keep the plain GUI look. A block layer with a rotation ({@link ItemLayer#isRotated}) is
     * instead rotated around its center by rx/ry/rz and scaled so that its projection fits the area exactly (it never
     * leaves the area), then squashed in z (after the rotation) to {@link #ITEM_DEPTH} so it lies
     * pressed onto the card and does not stick out in hand, on the ground or in item frames (MU-203). The normals keep
     * the unsquashed rotation, so the face shading still looks like the full cube.
     *
     * @param zBase model-space z where the layer's back may start (everything below belongs to earlier layers)
     * @param back  true = the copy for the back of the item: placed at the mirrored z ({@code Z_BACK + Z_FRONT - z}, so
     *              it extends toward -z) and rotated 180 degrees about Y through its center, so it shows the same picture
     * @return the z depth the layer occupies, so the next layer starts behind it in depth order
     */
    private static float renderItemLayer(Item item, ItemLayer layer, PoseStack pose,
                                        MultiBufferSource buffers, int light, int overlay, // mc<=1.21.8
                                        //SubmitNodeCollector buffers, int light, int overlay, // mc>=1.21.9
                                        float cx, float cy, float size, float zBase, boolean back) {
        ItemStack s = new ItemStack(item);
        //net.minecraft.client.renderer.entity.ItemRenderer ir = Minecraft.getInstance().getItemRenderer(); // mc<=1.21.3
        //net.minecraft.client.resources.model.BakedModel model = ir.getModel(s, Minecraft.getInstance().level, null, 0); // mc<=1.21.3
        //boolean block = model.isGui3d(); // mc<=1.21.3
        ItemStackRenderState st = resolve(s); // mc>=1.21.4 (new state per layer and side: 1.21.9+ defers it by reference)
        boolean block = st.usesBlockLight(); // mc>=1.21.4
        boolean rotated = block && layer.isRotated();
        float depth;
        org.joml.Matrix3f flatNormal = null; // normal matrix of the unsquashed transform (rotated blocks only)
        float depth0 = ITEM_DEPTH; // both branches use it
        pose.pushPose();
        pose.translate(cx, cy, back ? Z_BACK + Z_FRONT - zBase - depth0 / 2f : zBase + depth0 / 2f); // rests on the previous layer
        if (back) pose.mulPose(new org.joml.Quaternionf().rotationY((float) Math.PI)); // mc<=26.2
        //if (back) pose.rotate(new org.joml.Quaternionf().rotationY((float) Math.PI)); // mc>=26.3
        if (rotated) {
            org.joml.Quaternionf q = new org.joml.Quaternionf().rotationXYZ((float) Math.toRadians(layer.rx()),
                    (float) Math.toRadians(layer.ry()), (float) Math.toRadians(layer.rz()));
            org.joml.Matrix3f m = new org.joml.Matrix3f().rotation(q);
            // extent of the unit cube along each axis after the rotation = sum of |row| (cube spans -0.5..0.5)
            float ex = Math.abs(m.m00) + Math.abs(m.m10) + Math.abs(m.m20);
            float ey = Math.abs(m.m01) + Math.abs(m.m11) + Math.abs(m.m21);
            float ez = Math.abs(m.m02) + Math.abs(m.m12) + Math.abs(m.m22);
            float k = size / Math.max(ex, ey);
            depth = ITEM_DEPTH;
            // caller's normal matrix (hand, frame, camera) times the rotation, without the z squash
            flatNormal = new org.joml.Matrix3f(pose.last().normal()).rotate(q);
            pose.scale(k, k, depth / ez); // PoseStack post-multiplies: this squashes z of the already rotated vertices
            pose.mulPose(q); // mc<=26.2
            //pose.rotate(q); // mc>=26.3
        } else {
            float zScale = ITEM_DEPTH; // flat slab: front face only is visible anyway
            depth = zScale;
            pose.scale(size, size, zScale);
        }
        // 1.21.4+ resolves the model with display context NONE (identity transform), so there is no GUI transform to cancel
        //if (block) { // cancel the GUI transform (iso rotation, scale, offset) so the front face looks at the viewer // mc<=1.21.3
            //net.minecraft.client.renderer.block.model.ItemTransform t = model.getTransforms().gui; // mc<=1.21.3
            //pose.scale(1f / t.scale.x(), 1f / t.scale.y(), 1f / t.scale.z()); // mc<=1.21.3
            //pose.mulPose(new org.joml.Quaternionf().rotationXYZ(t.rotation.x() * ((float) Math.PI / 180f), // mc<=1.21.3
                    //t.rotation.y() * ((float) Math.PI / 180f), t.rotation.z() * ((float) Math.PI / 180f)).conjugate()); // mc<=1.21.3
            //pose.translate(-t.translation.x(), -t.translation.y(), -t.translation.z()); // mc<=1.21.3
            //if (flatNormal != null) { // normal of scale(1/s) is scale(s); the renderer renormalizes // mc<=1.21.3
                //flatNormal.scale(t.scale.x(), t.scale.y(), t.scale.z()); // mc<=1.21.3
                //flatNormal.rotate(new org.joml.Quaternionf().rotationXYZ(t.rotation.x() * ((float) Math.PI / 180f), // mc<=1.21.3
                        //t.rotation.y() * ((float) Math.PI / 180f), t.rotation.z() * ((float) Math.PI / 180f)).conjugate()); // mc<=1.21.3
            //} // mc<=1.21.3
        //} // mc<=1.21.3
        if (flatNormal != null) pose.last().normal().set(flatNormal);
        //ir.renderStatic(s, ItemDisplayContext.GUI, light, overlay, pose, buffers, Minecraft.getInstance().level, 0); // mc<=1.21.3
        st.render(pose, buffers, light, overlay); // mc>=1.21.4 mc<=1.21.8
        //st.submit(pose, buffers, light, overlay, 0); // mc>=1.21.9
        pose.popPose();
        return depth;
    }

    /**
     * @param item a game item
     * @return true if the item has a 3D GUI model (blocks), i.e. its layer can be rotated. Client only.
     */
    public static boolean isGui3d(Item item) {
        //Minecraft mc = Minecraft.getInstance(); // mc<=1.21.3
        //return mc.getItemRenderer().getModel(new ItemStack(item), mc.level, null, 0).isGui3d(); // mc<=1.21.3
        return resolve(new ItemStack(item)).usesBlockLight(); // mc>=1.21.4
    }

    /** Resolves the model of a nested game item without display transform, into a fresh render state. */
    private static ItemStackRenderState resolve(ItemStack s) { // mc>=1.21.4
        ItemStackRenderState st = new ItemStackRenderState(); // mc>=1.21.4
        Minecraft mc = Minecraft.getInstance(); // mc>=1.21.4
        //mc.getItemModelResolver().updateForTopItem(st, s, ItemDisplayContext.NONE, false, mc.level, null, 0); // mc>=1.21.4 mc<=1.21.4
        mc.getItemModelResolver().updateForTopItem(st, s, ItemDisplayContext.NONE, mc.level, null, 0); // mc>=1.21.5
        return st; // mc>=1.21.4
    } // mc>=1.21.4

    /** Atlas the card and symbol sprites are looked up in. */
    private static Function<ResourceLocation, TextureAtlasSprite> atlas() { // mc<=1.21.10
    //private static Function<Identifier, TextureAtlasSprite> atlas() { // mc>=1.21.11
        return Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS); // mc<=1.21.8
        //return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.BLOCKS)::getSprite; // mc>=1.21.9 mc<=1.21.10
        //return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.ITEMS)::getSprite; // mc>=1.21.11
    }

    /**
     * @param id sprite id as registered for a card or symbol
     * @return the sprite the renderer draws for it, the missing texture if its atlas has none. Client only.
     */
    public static TextureAtlasSprite sprite(ResourceLocation id) { // mc<=1.21.10
    //public static TextureAtlasSprite sprite(Identifier id) { // mc>=1.21.11
        return atlas().apply(id);
    }

    private static RenderType cardType() {
        return Sheets.cutoutBlockSheet(); // mc<=1.21.10
        //return RenderTypes.entityCutout(TextureAtlas.LOCATION_ITEMS); // mc>=1.21.11 mc<=1.21.11
        //return RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_ITEMS); // mc>=26.1 mc<=26.1
        //return Sheets.cutoutItemSheet(); // mc>=26.2
    }

    private static RenderType dynamicType(ResourceLocation tex) { // mc<=1.21.10
    //private static RenderType dynamicType(Identifier tex) { // mc>=1.21.11
        return RenderType.entityCutoutNoCull(tex); // mc<=1.21.10
        //return RenderTypes.entityCutoutNoCull(tex); // mc>=1.21.11 mc<=1.21.11
        //return RenderTypes.entityCutout(tex); // mc>=26.1
    }

    /** Runs {@code geometry} with the vertex consumer of {@code type}, drawn with the current pose of {@code pose}. */
    private static void draw(MultiBufferSource buffers, RenderType type, PoseStack pose, // mc<=1.21.8
                             BiConsumer<PoseStack.Pose, VertexConsumer> geometry) { // mc<=1.21.8
        geometry.accept(pose.last(), buffers.getBuffer(type)); // mc<=1.21.8
    } // mc<=1.21.8
    //private static void draw(SubmitNodeCollector buffers, RenderType type, PoseStack pose, // mc>=1.21.9
                             //BiConsumer<PoseStack.Pose, VertexConsumer> geometry) { // mc>=1.21.9
        //buffers.submitCustomGeometry(pose, type, geometry::accept); // mc>=1.21.9
    //} // mc>=1.21.9

    /**
     * The canvas of a base item: bounding box of the non-transparent pixels of its card texture, computed once per
     * sprite. Resolution independent (16, 32, ... px give the same fractions). Client only.
     *
     * @param base the registered base item
     * @return {@code {left, top, right, bottom}} as fractions 0..1 of the item's 16 GUI units, y from the top;
     *         the base item's canvas override if set, the full square if the texture is empty
     */
    public static float[] canvas(LayeredLookRegistry.BaseItem base) {
        if (base.canvas() != null) return base.canvas();
        return canvas(atlas().apply(base.cardSprite()));
    }

    private static float[] canvas(TextureAtlasSprite sprite) {
        return CANVAS.computeIfAbsent(sprite, sp -> {
            float[] full = {0, 0, 1, 1};
            try {
                SpriteContents c = sp.contents();
                int w = c.width(), h = c.height(), minX = w, minY = h, maxX = -1, maxY = -1;
                for (int y = 0; y < h; y++)
                    for (int x = 0; x < w; x++)
                        if (!c.isTransparent(0, x, y)) {
                            minX = Math.min(minX, x); maxX = Math.max(maxX, x);
                            minY = Math.min(minY, y); maxY = Math.max(maxY, y);
                        }
                if (maxX < 0) return full;
                return new float[]{(float) minX / w, (float) minY / h, (float) (maxX + 1) / w, (float) (maxY + 1) / h};
            } catch (RuntimeException e) { // unreadable texture: whole item
                return full;
            }
        });
    }

    /** @param sprite atlas sprite the quad's 0..1 UVs are mapped into, or {@code null} for a standalone texture (raw UV) */
    private static void emit(VertexConsumer vc, PoseStack.Pose pose, Quad q, @Nullable TextureAtlasSprite sprite,
                             int argb, int light, int overlay) {
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        for (int i = 0; i < 4; i++) {
            vc.addVertex(pose, q.pos[3 * i], q.pos[3 * i + 1], q.pos[3 * i + 2])
                    .setColor(r, g, b, 0xFF)
                    .setUv(sprite == null ? q.uv[2 * i] : sprite.getU(q.uv[2 * i]), sprite == null ? q.uv[2 * i + 1] : sprite.getV(q.uv[2 * i + 1]))
                    .setOverlay(overlay)
                    .setLight(light)
                    .setNormal(pose, q.nx, q.ny, q.nz);
        }
    }

    /** Front/back faces plus an edge quad wherever an opaque pixel borders a transparent one (runs merged). */
    private static List<Quad> buildCardGeometry(TextureAtlasSprite sprite) {
        SpriteContents contents = sprite.contents();
        int w = contents.width(), h = contents.height();
        boolean[][] op = new boolean[h][w];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                op[y][x] = !contents.isTransparent(0, x, y);
        List<Quad> quads = new ArrayList<>();
        quads.add(new Quad(new float[]{0, 0, Z_FRONT, 1, 0, Z_FRONT, 1, 1, Z_FRONT, 0, 1, Z_FRONT},
                new float[]{0, 1, 1, 1, 1, 0, 0, 0}, 0, 0, 1));
        quads.add(new Quad(new float[]{0, 0, Z_BACK, 0, 1, Z_BACK, 1, 1, Z_BACK, 1, 0, Z_BACK},
                new float[]{0, 1, 0, 0, 1, 0, 1, 1}, 0, 0, -1));
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; ) { // top edges (+y)
                if (op[y][x] && (y == 0 || !op[y - 1][x])) {
                    int x0 = x;
                    while (x < w && op[y][x] && (y == 0 || !op[y - 1][x])) x++;
                    float ym = 1f - (float) y / h, xs0 = (float) x0 / w, xs1 = (float) x / w, v = (y + 0.5f) / h;
                    quads.add(new Quad(new float[]{xs0, ym, Z_FRONT, xs1, ym, Z_FRONT, xs1, ym, Z_BACK, xs0, ym, Z_BACK},
                            new float[]{xs0, v, xs1, v, xs1, v, xs0, v}, 0, 1, 0));
                } else x++;
            }
            for (int x = 0; x < w; ) { // bottom edges (-y)
                if (op[y][x] && (y == h - 1 || !op[y + 1][x])) {
                    int x0 = x;
                    while (x < w && op[y][x] && (y == h - 1 || !op[y + 1][x])) x++;
                    float ym = 1f - (float) (y + 1) / h, xs0 = (float) x0 / w, xs1 = (float) x / w, v = (y + 0.5f) / h;
                    quads.add(new Quad(new float[]{xs0, ym, Z_BACK, xs1, ym, Z_BACK, xs1, ym, Z_FRONT, xs0, ym, Z_FRONT},
                            new float[]{xs0, v, xs1, v, xs1, v, xs0, v}, 0, -1, 0));
                } else x++;
            }
        }
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; ) { // left edges (-x)
                if (op[y][x] && (x == 0 || !op[y][x - 1])) {
                    int y0 = y;
                    while (y < h && op[y][x] && (x == 0 || !op[y][x - 1])) y++;
                    float xm = (float) x / w, yLo = 1f - (float) y / h, yHi = 1f - (float) y0 / h;
                    float u = (x + 0.5f) / w, vLo = (float) y / h, vHi = (float) y0 / h;
                    quads.add(new Quad(new float[]{xm, yLo, Z_BACK, xm, yLo, Z_FRONT, xm, yHi, Z_FRONT, xm, yHi, Z_BACK},
                            new float[]{u, vLo, u, vLo, u, vHi, u, vHi}, -1, 0, 0));
                } else y++;
            }
            for (int y = 0; y < h; ) { // right edges (+x)
                if (op[y][x] && (x == w - 1 || !op[y][x + 1])) {
                    int y0 = y;
                    while (y < h && op[y][x] && (x == w - 1 || !op[y][x + 1])) y++;
                    float xm = (float) (x + 1) / w, yLo = 1f - (float) y / h, yHi = 1f - (float) y0 / h;
                    float u = (x + 0.5f) / w, vLo = (float) y / h, vHi = (float) y0 / h;
                    quads.add(new Quad(new float[]{xm, yLo, Z_BACK, xm, yHi, Z_BACK, xm, yHi, Z_FRONT, xm, yLo, Z_FRONT},
                            new float[]{u, vLo, u, vHi, u, vHi, u, vLo}, 1, 0, 0));
                } else y++;
            }
        }
        return quads;
    }
}
