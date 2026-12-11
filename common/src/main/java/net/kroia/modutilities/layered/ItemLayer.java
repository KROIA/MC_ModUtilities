package net.kroia.modutilities.layered;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * One layer of a {@link LayeredLook}: a symbol drawn on top of the base item's card.
 *
 * @param symbol symbol id as registered through {@link LayeredLookRegistry#registerSymbols}
 *               (e.g. {@code "banksystem:leaf"}); an empty string draws nothing
 * @param tint   ARGB tint multiplied onto the symbol texture (alpha is ignored, always drawn opaque)
 * @param small  true = half size variant of the symbol, placed at {@code slot}; false = fills the layer slot
 * @param slot   position of the small variant inside the layer slot, 0..8 row by row from the top-left
 *               ({@link #SLOT_CENTER} = 4); ignored while {@code small} is false
 */
public record ItemLayer(String symbol, int tint, boolean small, int slot) {
    /** Longest accepted symbol id, guards against oversized network/NBT data. */
    public static final int MAX_SYMBOL_LENGTH = 64;
    /** Slot index of the center of the 3x3 slot grid. */
    public static final int SLOT_CENTER = 4;

    /** Persistent (NBT/JSON) codec; {@code small} and {@code slot} are omitted while at their defaults (large, center). */
    public static final Codec<ItemLayer> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.string(0, MAX_SYMBOL_LENGTH).fieldOf("symbol").forGetter(ItemLayer::symbol),
            Codec.INT.fieldOf("tint").forGetter(ItemLayer::tint),
            Codec.BOOL.optionalFieldOf("small", false).forGetter(ItemLayer::small),
            Codec.intRange(0, 8).optionalFieldOf("slot", SLOT_CENTER).forGetter(ItemLayer::slot)
    ).apply(i, ItemLayer::new));

    /** Network codec. */
    public static final StreamCodec<RegistryFriendlyByteBuf, ItemLayer> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(MAX_SYMBOL_LENGTH), ItemLayer::symbol,
            ByteBufCodecs.INT, ItemLayer::tint,
            ByteBufCodecs.BOOL, ItemLayer::small,
            ByteBufCodecs.VAR_INT, ItemLayer::slot,
            ItemLayer::new);

    /** Large layer (fills its slot). */
    public ItemLayer(String symbol, int tint) { this(symbol, tint, false, SLOT_CENTER); }

    /** Clamps the slot into 0..8. */
    public ItemLayer {
        slot = Math.max(0, Math.min(8, slot));
    }

    /** @return a copy with another symbol, keeping tint, size and slot */
    public ItemLayer withSymbol(String s) { return new ItemLayer(s, tint, small, slot); }
    /** @return a copy with another tint */
    public ItemLayer withTint(int t) { return new ItemLayer(symbol, t, small, slot); }
    /** @return a copy with the small variant switched on or off */
    public ItemLayer withSmall(boolean v) { return new ItemLayer(symbol, tint, v, slot); }
    /** @return a copy at another slot */
    public ItemLayer withSlot(int s) { return new ItemLayer(symbol, tint, small, s); }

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
