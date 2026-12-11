package net.kroia.modutilities.layered;

import com.mojang.serialization.Codec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.List;

/**
 * Data component value of a custom looking item: an ordered list of up to {@link #MAX_LAYERS}
 * {@link ItemLayer}s drawn bottom (index 0) to top on the base item registered in
 * {@link LayeredLookRegistry}. The list is immutable.
 *
 * @param layers the layers, bottom first; copied defensively, never null
 */
public record LayeredLook(List<ItemLayer> layers) {
    /** Maximum number of layers. */
    public static final int MAX_LAYERS = 4;
    /** Look without layers (plain base item). */
    public static final LayeredLook EMPTY = new LayeredLook(List.of());

    /** Persistent codec; lists longer than {@link #MAX_LAYERS} are rejected. */
    public static final Codec<LayeredLook> CODEC = ItemLayer.CODEC.listOf(0, MAX_LAYERS)
            .xmap(LayeredLook::new, LayeredLook::layers);

    /** Network codec (sent automatically with the item stack, no extra packet needed). */
    public static final StreamCodec<RegistryFriendlyByteBuf, LayeredLook> STREAM_CODEC =
            ItemLayer.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_LAYERS)).map(LayeredLook::new, LayeredLook::layers);

    /** Copies the list and cuts it at {@link #MAX_LAYERS}. */
    public LayeredLook {
        layers = List.copyOf(layers.size() > MAX_LAYERS ? layers.subList(0, MAX_LAYERS) : layers);
    }
}
