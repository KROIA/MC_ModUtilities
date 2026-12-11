package net.kroia.modutilities.layered;

import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.kroia.modutilities.ModUtilitiesMod;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Central registry of the layered item look. Mods use it to
 * <ul>
 *   <li>register base items that carry a {@link LayeredLook} ({@link #registerBase}), and</li>
 *   <li>register symbol texture sets ({@link #registerSymbols}) that layers can reference.</li>
 * </ul>
 * Both calls belong into the mod's common init (before the client starts). The base item's model must be
 * {@code "parent": "minecraft:builtin/entity"}; the loader hooks of ModUtilities attach the shared
 * renderer ({@link net.kroia.modutilities.layered.client.LayeredItemRenderer}) to every registered base item.
 * The look is stored in the data component {@link #COMPONENT}, which is saved and synced with the stack.
 */
public final class LayeredLookRegistry {
    private LayeredLookRegistry() {}

    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(ModUtilitiesMod.MOD_ID, Registries.DATA_COMPONENT_TYPE);

    /** The data component {@code modutilities:layered_look} holding the {@link LayeredLook} of a stack. */
    public static final RegistrySupplier<DataComponentType<LayeredLook>> COMPONENT = COMPONENTS.register("layered_look",
            () -> DataComponentType.<LayeredLook>builder().persistent(LayeredLook.CODEC)
                    .networkSynchronized(LayeredLook.STREAM_CODEC).build());

    /**
     * Legacy placement, now ignored: layers are drawn into the canvas (opaque bounding box of the card sprite).
     * Where a layer was drawn on the card, in pixels of a 32x32 card grid (origin top left).
     *
     * @param x    left edge
     * @param y    top edge
     * @param size edge length of the (square) symbol
     */
    public record LayerSlot(float x, float y, float size) {}

    /** Default slots: layer 0 large on the upper half, layer 1 half size centered on it (BankSystem's bg/fg look); layers 2/3 repeat them. */
    public static final List<LayerSlot> DEFAULT_SLOTS = List.of(
            new LayerSlot(8, 6, 16), new LayerSlot(12, 10, 8), new LayerSlot(8, 6, 16), new LayerSlot(12, 10, 8));

    /**
     * A base item that uses the layered look.
     *
     * @param item       supplier of the item (resolved lazily, after registration)
     * @param cardSprite blocks-atlas sprite of the card (e.g. {@code mymod:item/blank_card}); transparent texels
     *                   become the item's silhouette
     * @param slots      per-layer placement, at least {@link LayeredLook#MAX_LAYERS} entries
     */
    public record BaseItem(Supplier<? extends Item> item, ResourceLocation cardSprite, List<LayerSlot> slots) {}

    /**
     * A selectable symbol.
     *
     * @param id      layer symbol id (what {@link ItemLayer#symbol()} stores), {@code namespace:name}
     * @param sprite  blocks-atlas sprite used by the item renderer ({@code namespace:item/<folder>/<name>})
     * @param texture file texture used by the editor grid ({@code namespace:textures/item/<folder>/<name>.png})
     */
    public record Symbol(String id, ResourceLocation sprite, ResourceLocation texture) {}

    private static final List<BaseItem> BASES = new ArrayList<>();
    private static final Map<String, Symbol> SYMBOLS = new LinkedHashMap<>();

    /** Registers the data component; called once by {@link ModUtilitiesMod#init()}. */
    public static void init() {
        COMPONENTS.register();
    }

    /**
     * Registers a base item with the {@link #DEFAULT_SLOTS}.
     *
     * @param item       supplier of the item
     * @param cardSprite blocks-atlas sprite of the card
     */
    public static void registerBase(Supplier<? extends Item> item, ResourceLocation cardSprite) {
        registerBase(item, cardSprite, DEFAULT_SLOTS);
    }

    /**
     * Registers a base item with custom layer placement.
     *
     * @param item       supplier of the item
     * @param cardSprite blocks-atlas sprite of the card
     * @param slots      placement per layer index; shorter lists are padded with {@link #DEFAULT_SLOTS}
     */
    public static synchronized void registerBase(Supplier<? extends Item> item, ResourceLocation cardSprite, List<LayerSlot> slots) {
        List<LayerSlot> padded = new ArrayList<>(slots);
        while (padded.size() < LayeredLook.MAX_LAYERS) padded.add(DEFAULT_SLOTS.get(padded.size()));
        BASES.add(new BaseItem(item, cardSprite, List.copyOf(padded)));
    }

    /**
     * Registers 16x16 symbol textures. For every name the texture file must exist at
     * {@code assets/<namespace>/textures/item/<folder>/<name>.png} (the vanilla item directory is stitched into
     * the blocks atlas automatically).
     *
     * @param namespace mod id owning the textures; also the prefix of the symbol ids
     * @param folder    sub folder below {@code textures/item/}
     * @param names     symbol names, in display order
     */
    public static synchronized void registerSymbols(String namespace, String folder, List<String> names) {
        for (String n : names) {
            SYMBOLS.put(namespace + ":" + n, new Symbol(namespace + ":" + n,
                    ResourceLocation.fromNamespaceAndPath(namespace, "item/" + folder + "/" + n),
                    ResourceLocation.fromNamespaceAndPath(namespace, "textures/item/" + folder + "/" + n + ".png")));
        }
    }

    /** @return snapshot of all registered base items */
    public static synchronized List<BaseItem> bases() {
        return List.copyOf(BASES);
    }

    /** @return the registration of {@code item}, or {@code null} if it is not a layered base item */
    public static synchronized BaseItem getBase(Item item) {
        for (BaseItem b : BASES) if (b.item().get() == item) return b;
        return null;
    }

    /** @return the symbol with the given id, or {@code null} if unknown */
    public static synchronized Symbol getSymbol(String id) {
        return SYMBOLS.get(id);
    }

    /** @return all symbols whose id starts with {@code namespace + ":"}, in registration order */
    public static synchronized List<Symbol> symbols(String namespace) {
        List<Symbol> out = new ArrayList<>();
        for (Symbol s : SYMBOLS.values()) if (s.id().startsWith(namespace + ":")) out.add(s);
        return Collections.unmodifiableList(out);
    }

    /** @return the look stored on {@code stack}, {@link LayeredLook#EMPTY} if none */
    public static LayeredLook getLook(ItemStack stack) {
        return stack.getOrDefault(COMPONENT.get(), LayeredLook.EMPTY);
    }

    /** Stores {@code look} on {@code stack}. */
    public static void setLook(ItemStack stack, LayeredLook look) {
        stack.set(COMPONENT.get(), look);
    }
}
