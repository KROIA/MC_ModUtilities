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
 */
public record ItemLayer(String symbol, int tint) {
    /** Longest accepted symbol id, guards against oversized network/NBT data. */
    public static final int MAX_SYMBOL_LENGTH = 64;

    /** Persistent (NBT/JSON) codec. */
    public static final Codec<ItemLayer> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.string(0, MAX_SYMBOL_LENGTH).fieldOf("symbol").forGetter(ItemLayer::symbol),
            Codec.INT.fieldOf("tint").forGetter(ItemLayer::tint)
    ).apply(i, ItemLayer::new));

    /** Network codec. */
    public static final StreamCodec<RegistryFriendlyByteBuf, ItemLayer> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(MAX_SYMBOL_LENGTH), ItemLayer::symbol,
            ByteBufCodecs.INT, ItemLayer::tint,
            ItemLayer::new);
}
