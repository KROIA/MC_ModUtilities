package net.kroia.modutilities.layered;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.List;

/**
 * Data component value of a custom looking item: an ordered list of up to {@link #MAX_LAYERS}
 * {@link ItemLayer}s drawn bottom (index 0) to top on the base item registered in
 * {@link LayeredLookRegistry}. The list is immutable.
 *
 * @param layers   the layers, bottom first; copied defensively, never null
 * @param cardTint ARGB tint of the base item's card sprite (alpha forced opaque); white = untinted
 */
public record LayeredLook(List<ItemLayer> layers, int cardTint) {
    /** Card tint of an untinted look. */
    public static final int WHITE = 0xFFFFFFFF;
    /** Maximum number of layers. */
    public static final int MAX_LAYERS = 4;
    /** Look without layers (plain base item). */
    public static final LayeredLook EMPTY = new LayeredLook(List.of());

    private static final Codec<LayeredLook> LIST_CODEC = ItemLayer.CODEC.listOf(0, MAX_LAYERS)
            .xmap(LayeredLook::new, LayeredLook::layers);
    private static final Codec<LayeredLook> OBJECT_CODEC = RecordCodecBuilder.create(i -> i.group(
            ItemLayer.CODEC.listOf(0, MAX_LAYERS).fieldOf("layers").forGetter(LayeredLook::layers),
            Codec.INT.optionalFieldOf("card_tint", WHITE).forGetter(LayeredLook::cardTint)).apply(i, LayeredLook::new));

    /**
     * Persistent codec. Reads the plain layer list or {@code {"layers":[...],"card_tint":int}}; writes the plain list
     * while the card is untinted (so older saved looks stay byte-identical). More than {@link #MAX_LAYERS} layers are rejected.
     */
    public static final Codec<LayeredLook> CODEC = Codec.either(LIST_CODEC, OBJECT_CODEC)
            .xmap(e -> e.map(l -> l, l -> l), l -> l.cardTint() == WHITE ? Either.left(l) : Either.right(l));

    /** Network codec (sent automatically with the item stack, no extra packet needed). */
    public static final StreamCodec<RegistryFriendlyByteBuf, LayeredLook> STREAM_CODEC =
            StreamCodec.composite(ItemLayer.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_LAYERS)), LayeredLook::layers,
                    ByteBufCodecs.INT, LayeredLook::cardTint, LayeredLook::new);

    /** Look with an untinted card. */
    public LayeredLook(List<ItemLayer> layers) {
        this(layers, WHITE);
    }

    /** Copies the list, cuts it at {@link #MAX_LAYERS} and forces the card tint opaque. */
    public LayeredLook {
        layers = List.copyOf(layers.size() > MAX_LAYERS ? layers.subList(0, MAX_LAYERS) : layers);
        cardTint |= 0xFF000000;
    }
}
