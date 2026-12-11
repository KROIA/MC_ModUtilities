package net.kroia.modutilities.layered.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.kroia.modutilities.layered.ItemLayer;
import net.kroia.modutilities.layered.LayeredLook;
import net.kroia.modutilities.layered.LayeredLookRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;

/**
 * The one shared renderer for items with a {@link LayeredLook}. The loader hooks (Fabric
 * {@code BuiltinItemRendererRegistry}, NeoForge {@code IClientItemExtensions}) call
 * {@link #render} for every item registered through {@link LayeredLookRegistry#registerBase}.
 *
 * <p>Drawn in order: the card sprite of the base item (front + back quad plus per-pixel edge extrusion, like a
 * vanilla flat item, 1/16 thick, centered), then each layer as a tinted front/back decal at the
 * {@link LayeredLookRegistry.LayerSlot} of its index. Generalizes BankSystem's two-layer share renderer to N layers.
 */
public final class LayeredItemRenderer {
    private LayeredItemRenderer() {}

    private static final float Z_BACK = 7.5f / 16.0f;
    private static final float Z_FRONT = 8.5f / 16.0f;
    /** Decal lift per layer off the card face, avoids z-fighting. */
    private static final float DECAL_EPS = 0.002f;
    /** Card grid the {@link LayeredLookRegistry.LayerSlot} coordinates refer to. */
    private static final float GRID = 32f;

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
                              MultiBufferSource buffers, int light, int overlay) {
        LayeredLookRegistry.BaseItem base = LayeredLookRegistry.getBase(stack.getItem());
        if (base == null) return;
        Function<ResourceLocation, TextureAtlasSprite> atlas =
                Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
        VertexConsumer vc = buffers.getBuffer(Sheets.cutoutBlockSheet());
        PoseStack.Pose p = pose.last();

        TextureAtlasSprite card = atlas.apply(base.cardSprite());
        for (Quad q : CARD_GEOMETRY.computeIfAbsent(card, LayeredItemRenderer::buildCardGeometry)) {
            emit(vc, p, q, card, 0xFFFFFFFF, light, overlay);
        }

        List<ItemLayer> layers = LayeredLookRegistry.getLook(stack).layers();
        for (int i = 0; i < layers.size(); i++) {
            LayeredLookRegistry.Symbol sym = LayeredLookRegistry.getSymbol(layers.get(i).symbol());
            if (sym == null) continue; // empty or unknown id: draw nothing
            LayeredLookRegistry.LayerSlot s = base.slots().get(i);
            ItemLayer layer = layers.get(i);
            float sz = s.size(), lx = s.x(), ly = s.y();
            if (layer.small()) { // half size, moved to one of 3x3 positions inside the full slot
                sz = s.size() / 2f;
                lx += (layer.slot() % 3) * sz / 2f;
                ly += (layer.slot() / 3) * sz / 2f;
            }
            float x0 = lx / GRID, size = sz / GRID, y0 = 1f - (ly + sz) / GRID;
            float x1 = x0 + size, y1 = y0 + size, eps = (i + 1) * DECAL_EPS;
            float zf = Z_FRONT + eps, zb = Z_BACK - eps;
            int tint = layers.get(i).tint() | 0xFF000000; // cutout shader: force opaque
            TextureAtlasSprite sprite = atlas.apply(sym.sprite());
            emit(vc, p, new Quad(new float[]{x0, y0, zf, x1, y0, zf, x1, y1, zf, x0, y1, zf},
                    new float[]{0, 1, 1, 1, 1, 0, 0, 0}, 0, 0, 1), sprite, tint, light, overlay);
            emit(vc, p, new Quad(new float[]{x0, y0, zb, x0, y1, zb, x1, y1, zb, x1, y0, zb},
                    new float[]{0, 1, 0, 0, 1, 0, 1, 1}, 0, 0, -1), sprite, tint, light, overlay);
        }
    }

    private static void emit(VertexConsumer vc, PoseStack.Pose pose, Quad q, TextureAtlasSprite sprite,
                             int argb, int light, int overlay) {
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        for (int i = 0; i < 4; i++) {
            vc.addVertex(pose, q.pos[3 * i], q.pos[3 * i + 1], q.pos[3 * i + 2])
                    .setColor(r, g, b, 0xFF)
                    .setUv(sprite.getU(q.uv[2 * i]), sprite.getV(q.uv[2 * i + 1]))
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
