package net.kroia.modutilities.layered;

import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.kroia.modutilities.ModUtilitiesMod;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation; // mc<=1.21.10
//import net.minecraft.resources.Identifier; // mc>=1.21.11
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Central registry of the layered item look. Mods use it to
 * <ul>
 *   <li>register base items that carry a {@link LayeredLook} ({@link #registerBase}), and</li>
 *   <li>register symbol texture sets ({@link #registerSymbols}) that layers can reference.</li>
 * </ul>
 * Both calls belong into the mod's common init (before the client starts). Up to Minecraft 1.21.3 the base item's
 * model must be {@code "parent": "minecraft:builtin/entity"}; the loader hooks of ModUtilities attach the shared
 * renderer ({@link net.kroia.modutilities.layered.client.LayeredItemRenderer}) to every registered base item.
 * From 1.21.4 the item definition {@code assets/<ns>/items/<item>.json} selects the renderer instead:
 * {@code {"model":{"type":"minecraft:special","base":"<ns>:item/<base>","model":{"type":"modutilities:layered"}}}};
 * the base model must not be {@code builtin/entity}.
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
     * @param cardSprite item-atlas sprite (blocks atlas up to 1.21.10) of the card (e.g. {@code mymod:item/blank_card}); transparent texels
     *                   become the item's silhouette
     * @param slots      per-layer placement, at least {@link LayeredLook#MAX_LAYERS} entries
     * @param lookResolver       optional per-stack look (see {@link #resolveLook}); called every frame on the render
     *                           thread, so it must be cheap and non-blocking; a {@code null} result draws the plain card
     * @param cardSpriteResolver optional per-stack card sprite; same threading rules; {@code null} result uses {@code cardSprite}
     * @param canvas     optional drawing area override {@code {left, top, right, bottom}} as 0..1 fractions of the
     *                   card sprite (y from the top); {@code null} = bounding box of the opaque card pixels
     */
    public record BaseItem(Supplier<? extends Item> item, ResourceLocation cardSprite, List<LayerSlot> slots, // mc<=1.21.10
    //public record BaseItem(Supplier<? extends Item> item, Identifier cardSprite, List<LayerSlot> slots, // mc>=1.21.11
                           @Nullable Function<ItemStack, LayeredLook> lookResolver,
                           @Nullable Function<ItemStack, ResourceLocation> cardSpriteResolver, // mc<=1.21.10
                           //@Nullable Function<ItemStack, Identifier> cardSpriteResolver, // mc>=1.21.11
                           @Nullable float[] canvas) {
        /** Base item without resolvers (look comes from the stack component). */
        public BaseItem(Supplier<? extends Item> item, ResourceLocation cardSprite, List<LayerSlot> slots) { // mc<=1.21.10
        //public BaseItem(Supplier<? extends Item> item, Identifier cardSprite, List<LayerSlot> slots) { // mc>=1.21.11
            this(item, cardSprite, slots, null, null, null);
        }

        /** Base item with resolvers and the computed canvas. */
        public BaseItem(Supplier<? extends Item> item, ResourceLocation cardSprite, List<LayerSlot> slots, // mc<=1.21.10
        //public BaseItem(Supplier<? extends Item> item, Identifier cardSprite, List<LayerSlot> slots, // mc>=1.21.11
                        @Nullable Function<ItemStack, LayeredLook> lookResolver,
                        @Nullable Function<ItemStack, ResourceLocation> cardSpriteResolver) { // mc<=1.21.10
                        //@Nullable Function<ItemStack, Identifier> cardSpriteResolver) { // mc>=1.21.11
            this(item, cardSprite, slots, lookResolver, cardSpriteResolver, null);
        }
    }

    /**
     * A selectable symbol.
     *
     * @param id      layer symbol id (what {@link ItemLayer#symbol()} stores), {@code namespace:name}
     * @param sprite  item-atlas sprite (blocks atlas up to 1.21.10) used by the item renderer ({@code namespace:item/<folder>/<name>})
     * @param texture file texture used by the editor grid ({@code namespace:textures/item/<folder>/<name>.png});
     *                for a dynamic symbol the location of a registered {@code DynamicTexture}, also drawn by the renderer
     */
    public record Symbol(String id, ResourceLocation sprite, ResourceLocation texture) { // mc<=1.21.10
    //public record Symbol(String id, Identifier sprite, Identifier texture) { // mc>=1.21.11
        /** @return true for a runtime symbol ({@link #registerDynamicSymbol}): no atlas sprite, drawn from {@link #texture()} */
        public boolean isDynamic() {
            return sprite == null;
        }
    }

    private static final List<BaseItem> BASES = new ArrayList<>();
    private static final Map<String, Symbol> SYMBOLS = new LinkedHashMap<>();
    /**
     * Bumped by every symbol registration change; part of the item-model argument of the 1.21.4+ renderer so cached GUI icons
     * are redrawn. ponytail: the card sprite resolved per stack is not in that key (a resolver switching sprites without a
     * stack change keeps a stale icon until the next resource reload); add it if a dependent needs that.
     */
    private static volatile int symbolVersion;

    /** @return counter that changes whenever a symbol is registered or removed */
    public static int symbolVersion() {
        return symbolVersion;
    }

    /** Registers the data component; called once by {@link ModUtilitiesMod#init()}. */
    public static void init() {
        COMPONENTS.register();
    }

    /**
     * Registers a base item with the {@link #DEFAULT_SLOTS}.
     *
     * @param item       supplier of the item
     * @param cardSprite item-atlas sprite (blocks atlas up to 1.21.10) of the card
     */
    public static void registerBase(Supplier<? extends Item> item, ResourceLocation cardSprite) { // mc<=1.21.10
    //public static void registerBase(Supplier<? extends Item> item, Identifier cardSprite) { // mc>=1.21.11
        registerBase(item, cardSprite, DEFAULT_SLOTS);
    }

    /**
     * Registers a base item with custom layer placement.
     *
     * @param item       supplier of the item
     * @param cardSprite item-atlas sprite (blocks atlas up to 1.21.10) of the card
     * @param slots      placement per layer index; shorter lists are padded with {@link #DEFAULT_SLOTS}
     */
    public static synchronized void registerBase(Supplier<? extends Item> item, ResourceLocation cardSprite, List<LayerSlot> slots) { // mc<=1.21.10
    //public static synchronized void registerBase(Supplier<? extends Item> item, Identifier cardSprite, List<LayerSlot> slots) { // mc>=1.21.11
        List<LayerSlot> padded = new ArrayList<>(slots);
        while (padded.size() < LayeredLook.MAX_LAYERS) padded.add(DEFAULT_SLOTS.get(padded.size()));
        BASES.add(new BaseItem(item, cardSprite, List.copyOf(padded)));
    }

    /**
     * Registers a base item whose look and/or card sprite is resolved per stack (default slots).
     *
     * @param item               supplier of the item
     * @param cardSprite         default card sprite
     * @param lookResolver       per-stack look, or {@code null} to use the stack component; ignored for a stack that
     *                           carries the component itself (editor previews)
     * @param cardSpriteResolver per-stack card sprite, or {@code null}
     */
    public static synchronized void registerBase(Supplier<? extends Item> item, ResourceLocation cardSprite, // mc<=1.21.10
    //public static synchronized void registerBase(Supplier<? extends Item> item, Identifier cardSprite, // mc>=1.21.11
                                                 @Nullable Function<ItemStack, LayeredLook> lookResolver,
                                                 @Nullable Function<ItemStack, ResourceLocation> cardSpriteResolver) { // mc<=1.21.10
                                                 //@Nullable Function<ItemStack, Identifier> cardSpriteResolver) { // mc>=1.21.11
        BASES.add(new BaseItem(item, cardSprite, DEFAULT_SLOTS, lookResolver, cardSpriteResolver, null));
    }

    /**
     * Like the resolver overload, with a fixed drawing area instead of the computed opaque box.
     *
     * @param canvas {@code {left, top, right, bottom}} as 0..1 fractions of the card sprite (y from the top), or {@code null}
     */
    public static synchronized void registerBase(Supplier<? extends Item> item, ResourceLocation cardSprite, // mc<=1.21.10
    //public static synchronized void registerBase(Supplier<? extends Item> item, Identifier cardSprite, // mc>=1.21.11
                                                 @Nullable Function<ItemStack, LayeredLook> lookResolver,
                                                 @Nullable Function<ItemStack, ResourceLocation> cardSpriteResolver, // mc<=1.21.10
                                                 //@Nullable Function<ItemStack, Identifier> cardSpriteResolver, // mc>=1.21.11
                                                 @Nullable float[] canvas) {
        BASES.add(new BaseItem(item, cardSprite, DEFAULT_SLOTS, lookResolver, cardSpriteResolver, canvas));
    }

    /**
     * Registers (or replaces) a runtime symbol drawn from a {@code DynamicTexture}. Safe to call at runtime from
     * the client thread; a texture not yet in the TextureManager draws nothing.
     *
     * @param id             symbol id, {@code namespace:name}
     * @param dynamicTexture location the owning mod registered the texture under
     */
    public static synchronized void registerDynamicSymbol(String id, ResourceLocation dynamicTexture) { // mc<=1.21.10
    //public static synchronized void registerDynamicSymbol(String id, Identifier dynamicTexture) { // mc>=1.21.11
        symbolVersion++;
        SYMBOLS.put(id, new Symbol(id, null, dynamicTexture));
    }

    /** Removes the symbol with this id (static or dynamic); unknown ids are ignored. */
    public static synchronized void unregisterSymbol(String id) {
        symbolVersion++;
        SYMBOLS.remove(id);
    }

    /** Removes all dynamic symbols whose id starts with {@code namespace + ":"}; static symbols stay. */
    public static synchronized void unregisterSymbols(String namespace) {
        symbolVersion++;
        SYMBOLS.values().removeIf(s -> s.isDynamic() && s.id().startsWith(namespace + ":"));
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
        symbolVersion++;
        for (String n : names) {
            SYMBOLS.put(namespace + ":" + n, new Symbol(namespace + ":" + n,
                    ResourceLocation.fromNamespaceAndPath(namespace, "item/" + folder + "/" + n), // mc<=1.21.10
                    //Identifier.fromNamespaceAndPath(namespace, "item/" + folder + "/" + n), // mc>=1.21.11
                    ResourceLocation.fromNamespaceAndPath(namespace, "textures/item/" + folder + "/" + n + ".png"))); // mc<=1.21.10
                    //Identifier.fromNamespaceAndPath(namespace, "textures/item/" + folder + "/" + n + ".png"))); // mc>=1.21.11
        }
    }

    /** Removes the registration of {@code item}; unknown items are ignored. */
    public static synchronized void unregisterBase(Item item) {
        BASES.removeIf(b -> b.item().get() == item);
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

    /** @return symbols of the given namespaces: namespace order as given, registration order inside each */
    public static synchronized List<Symbol> symbols(Collection<String> namespaces) {
        List<Symbol> out = new ArrayList<>();
        for (String ns : namespaces) out.addAll(symbols(ns));
        return Collections.unmodifiableList(out);
    }

    /** @return every registered symbol, in registration order */
    public static synchronized List<Symbol> allSymbols() {
        return List.copyOf(SYMBOLS.values());
    }

    /**
     * @return the look to draw for {@code stack}: the base item's {@code lookResolver} result, unless the stack carries
     *         the look component itself (then that wins, so editor previews show the edited look); falls back to
     *         {@link #getLook} when there is no resolver or it returns {@code null}
     */
    public static LayeredLook resolveLook(ItemStack stack) {
        if (!stack.has(COMPONENT.get())) {
            BaseItem base = getBase(stack.getItem());
            if (base != null && base.lookResolver() != null) {
                LayeredLook l = base.lookResolver().apply(stack);
                if (l != null) return l;
            }
        }
        return getLook(stack);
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
