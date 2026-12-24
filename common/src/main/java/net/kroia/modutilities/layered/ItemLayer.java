package net.kroia.modutilities.layered;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation; // mc<=1.21.10
//import net.minecraft.resources.Identifier; // mc>=1.21.11
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * One layer of a {@link LayeredLook}: a symbol or a game item drawn on top of the base item's card, inside the
 * card's canvas (bounding box of its opaque pixels, see
 * {@link net.kroia.modutilities.layered.client.LayeredItemRenderer#canvas}).
 *
 * <p>A layer shows either a symbol or a game item. If {@code item} is set it wins and {@code symbol} is ignored.
 * Item layers ignore {@code tint} (the item keeps its own colors), keep the item's aspect ratio and are centered
 * in their area; symbols are stretched to fill it.
 *
 * @param symbol symbol id as registered through {@link LayeredLookRegistry#registerSymbols}
 *               (e.g. {@code "banksystem:leaf"}); an empty string draws nothing
 * @param item   registry name of a game item (e.g. {@code "minecraft:diamond"}) drawn instead of the symbol;
 *               empty = a symbol layer
 * @param tint   ARGB tint multiplied onto the symbol texture (alpha is ignored, always drawn opaque)
 * @param small  true = half size variant of the symbol, placed at {@code slot}; false = fills the layer slot
 * @param slot   position of the small variant inside the layer slot, 0..8 row by row from the top-left
 *               ({@link #SLOT_CENTER} = 4); ignored while {@code small} is false
 * @param rx     rotation around the x axis in degrees 0..359 (3D item layers only, 0 = front-facing flat look)
 * @param ry     rotation around the y axis in degrees 0..359 (3D item layers only)
 * @param rz     rotation around the z axis in degrees 0..359 (3D item layers only)
 */
public record ItemLayer(String symbol, String item, int tint, boolean small, int slot, int rx, int ry, int rz) {
    /** Longest accepted symbol id, guards against oversized network/NBT data. */
    public static final int MAX_SYMBOL_LENGTH = 64;
    /** Slot index of the center of the 3x3 slot grid. */
    public static final int SLOT_CENTER = 4;

    /** Persistent (NBT/JSON) codec; {@code small} and {@code slot} are omitted while at their defaults (large, center). */
    public static final Codec<ItemLayer> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.string(0, MAX_SYMBOL_LENGTH).optionalFieldOf("symbol", "").forGetter(ItemLayer::symbol),
            Codec.string(0, MAX_SYMBOL_LENGTH).optionalFieldOf("item", "").forGetter(ItemLayer::item),
            Codec.INT.optionalFieldOf("tint", 0xFFFFFFFF).forGetter(ItemLayer::tint),
            Codec.BOOL.optionalFieldOf("small", false).forGetter(ItemLayer::small),
            Codec.intRange(0, 8).optionalFieldOf("slot", SLOT_CENTER).forGetter(ItemLayer::slot),
            Codec.INT.optionalFieldOf("rx", 0).forGetter(ItemLayer::rx),
            Codec.INT.optionalFieldOf("ry", 0).forGetter(ItemLayer::ry),
            Codec.INT.optionalFieldOf("rz", 0).forGetter(ItemLayer::rz)
    ).apply(i, ItemLayer::new));

    /** Network codec. */
    public static final StreamCodec<RegistryFriendlyByteBuf, ItemLayer> STREAM_CODEC = new StreamCodec<>() {
        // hand written: StreamCodec.composite supports at most 6 fields
        private final StreamCodec<io.netty.buffer.ByteBuf, String> str = ByteBufCodecs.stringUtf8(MAX_SYMBOL_LENGTH);
        @Override public ItemLayer decode(RegistryFriendlyByteBuf b) {
            return new ItemLayer(str.decode(b), str.decode(b), b.readInt(), b.readBoolean(), b.readVarInt(),
                    b.readVarInt(), b.readVarInt(), b.readVarInt());
        }
        @Override public void encode(RegistryFriendlyByteBuf b, ItemLayer l) {
            str.encode(b, l.symbol); str.encode(b, l.item);
            b.writeInt(l.tint); b.writeBoolean(l.small); b.writeVarInt(l.slot);
            b.writeVarInt(l.rx); b.writeVarInt(l.ry); b.writeVarInt(l.rz);
        }
    };

    /** Layer without rotation. */
    public ItemLayer(String symbol, String item, int tint, boolean small, int slot) { this(symbol, item, tint, small, slot, 0, 0, 0); }

    /** Large symbol layer (fills the canvas). */
    public ItemLayer(String symbol, int tint) { this(symbol, "", tint, false, SLOT_CENTER); }

    /** Symbol layer with size and slot. */
    public ItemLayer(String symbol, int tint, boolean small, int slot) { this(symbol, "", tint, small, slot); }

    /** @return a large game item layer */
    public static ItemLayer ofItem(String itemName) { return new ItemLayer("", itemName, 0xFFFFFFFF, false, SLOT_CENTER); }

    /** @return true if the layer draws nothing (neither symbol nor item) */
    public boolean isEmpty() { return symbol.isEmpty() && item.isEmpty(); }

    /** @return the game item of an item layer, or {@code null} if this is no item layer or the name is unknown */
    public Item itemOrNull() {
        if (item.isEmpty()) return null;
        ResourceLocation id = ResourceLocation.tryParse(item); // mc<=1.21.10
        //Identifier id = Identifier.tryParse(item); // mc>=1.21.11
        if (id == null) return null;
        Item i = BuiltInRegistries.ITEM.get(id); // mc<=1.21.1
        //Item i = BuiltInRegistries.ITEM.getValue(id); // mc>=1.21.2
        return i == Items.AIR ? null : i;
    }

    /** Clamps the slot into 0..8. */
    public ItemLayer {
        slot = Math.max(0, Math.min(8, slot));
        rx = Math.floorMod(rx, 360);
        ry = Math.floorMod(ry, 360);
        rz = Math.floorMod(rz, 360);
    }

    /** @return true if any rotation axis is non-zero */
    public boolean isRotated() { return rx != 0 || ry != 0 || rz != 0; }
    /** @return a copy with another rotation in degrees (wrapped to 0..359) */
    public ItemLayer withRotation(int x, int y, int z) { return new ItemLayer(symbol, item, tint, small, slot, x, y, z); }

    /** @return a copy with another symbol, keeping tint, size and slot */
    public ItemLayer withSymbol(String s) { return new ItemLayer(s, "", tint, small, slot, 0, 0, 0); }
    /** @return a copy showing the game item (registry name) instead of a symbol */
    public ItemLayer withItem(String name) { return new ItemLayer("", name, tint, small, slot, 0, 0, 0); }
    /** @return a copy with another tint */
    public ItemLayer withTint(int t) { return new ItemLayer(symbol, item, t, small, slot, rx, ry, rz); }
    /** @return a copy with the small variant switched on or off */
    public ItemLayer withSmall(boolean v) { return new ItemLayer(symbol, item, tint, v, slot, rx, ry, rz); }
    /** @return a copy at another slot */
    public ItemLayer withSlot(int s) { return new ItemLayer(symbol, item, tint, small, s, rx, ry, rz); }

    /**
     * Where a layer is drawn inside a canvas: the whole canvas, or one of the 9 positions of a half size box.
     *
     * @param canvas {@code {left, top, right, bottom}} fractions, y from the top
     * @param small  half size variant
     * @param slot   0..8 (row * 3 + column), used only when small
     * @return {@code {left, top, right, bottom}} in the same fractions
     */
    public static float[] area(float[] canvas, boolean small, int slot) {
        float l = canvas[0], t = canvas[1], w = canvas[2] - l, h = canvas[3] - t;
        if (!small) return new float[]{l, t, l + w, t + h};
        float aw = w / 2f, ah = h / 2f, x = l + (slot % 3) * aw / 2f, y = t + (slot / 3) * ah / 2f;
        return new float[]{x, y, x + aw, y + ah};
    }


    /**
     * Mirrors a horizontal position inside the canvas, for the back side of an item: seen from behind, +x is on the
     * viewer's left, so a back copy at the mirrored position appears where the front copy does.
     *
     * @param canvas {@code {left, top, right, bottom}}
     * @param x      horizontal position in the same units as the canvas
     * @return {@code left + right - x}
     */
    public static float mirrorX(float[] canvas, float x) {
        return canvas[0] + canvas[2] - x;
    }

    /**
     * Moves a slot of the 3x3 grid one step, each axis clamped on its own (top-left from bottom-right ends in the center,
     * top-left from top-center only moves left, top-left stays).
     *
     * @param slot current slot 0..8 (row * 3 + column, row 0 on top)
     * @param dx   -1 left, 0 stay, +1 right
     * @param dy   -1 up, 0 stay, +1 down
     * @return the new slot; {@code dx == 0 && dy == 0} is the center button and returns {@link #SLOT_CENTER}
     */
    public static int moveSlot(int slot, int dx, int dy) {
        if (dx == 0 && dy == 0) return SLOT_CENTER;
        int col = Math.max(0, Math.min(2, slot % 3 + dx));
        int row = Math.max(0, Math.min(2, slot / 3 + dy));
        return row * 3 + col;
    }
}
