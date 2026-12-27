package net.kroia.modutilities.testing.tests;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.kroia.modutilities.layered.ItemLayer;
import net.kroia.modutilities.layered.LayeredLook;
import net.kroia.modutilities.layered.LayeredLookRegistry;
import net.kroia.modutilities.testing.categories.ModUtilitiesTestCategories;
import net.kroia.testkit.TestCategory;
import net.kroia.testkit.TestResult;
import net.kroia.testkit.TestSuite;

import java.util.List;

/** Codec checks for {@link LayeredLook}: round trip, layer cap. */
public class LayeredLookTests extends TestSuite {
    @Override
    public TestCategory getCategory() {
        return ModUtilitiesTestCategories.PERSISTENCE;
    }

    @Override
    public boolean needsGame() {
        return false;
    }

    @Override
    public void registerTests() {
        addTest("layered_look_codec_roundtrip", this::roundtrip);
        addTest("layered_look_codec_rejects_more_than_max_layers", this::rejectsTooMany);
        addTest("layered_look_constructor_caps_layers", this::constructorCaps);
        addTest("layered_look_small_slot_roundtrip_and_legacy", this::smallRoundtrip);
        addTest("layered_item_layer_roundtrip_and_legacy", this::itemLayer);
        addTest("layered_layer_rotation_roundtrip_wrap_and_omitted_at_zero", this::rotation);
        addTest("layered_layer_move_slot_clamps_per_axis", this::moveSlot);
        addTest("layered_layer_area_with_canvas_override", this::canvasArea);
        addTest("layered_layer_back_side_mirrors_inside_canvas", this::backSide);
        addTest("layered_look_card_tint_codec_white_stays_list", this::cardTintCodec);
        addTest("layered_look_card_tint_stream_roundtrip", this::cardTintStream);
        addTest("layered_registry_dynamic_symbols_register_unregister", this::dynamicSymbols);
        addTest("layered_editor_ok_cancel_labels", this::okCancelLabels);
        addTest("layered_layer_stream_roundtrip_all_fields", this::layerStreamAllFields);
    }

    /** The layer's network codec is hand written: every field has its own value, so a swapped read shows. */
    private TestResult layerStreamAllFields() {
        net.minecraft.network.RegistryFriendlyByteBuf buf = new net.minecraft.network.RegistryFriendlyByteBuf(
                io.netty.buffer.Unpooled.buffer(), net.minecraft.core.RegistryAccess.EMPTY);
        LayeredLook look = new LayeredLook(List.of(
                new ItemLayer("a:symbol", "a:item", 0xFF112233, true, 7, 15, 30, 45),
                new ItemLayer("b:symbol", 0x80445566)), 0xFF336699);
        LayeredLook.STREAM_CODEC.encode(buf, look);
        TestResult r = assertEquals("every layer field survives the network", look, LayeredLook.STREAM_CODEC.decode(buf));
        if (!r.passed()) return r;
        return assertEquals("nothing left unread", 0, buf.readableBytes());
    }

    private TestResult okCancelLabels() {
        for (String lang : new String[]{"en_us", "de_de", "de_ch", "zh_cn"}) {
            String path = "/assets/modutilities/lang/" + lang + ".json";
            com.google.gson.JsonObject json;
            try (java.io.InputStream in = LayeredLookTests.class.getResourceAsStream(path)) {
                if (in == null) return assertTrue("missing language file " + path, false);
                json = com.google.gson.JsonParser.parseReader(
                        new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (java.io.IOException e) {
                return assertTrue("cannot read " + path + ": " + e, false);
            }
            JsonElement ok = json.get("gui.modutilities.ok"), cancel = json.get("gui.modutilities.cancel");
            TestResult r = assertTrue(lang + ": ok button must read OK", ok != null && "OK".equals(ok.getAsString()));
            if (!r.passed()) return r;
            r = assertTrue(lang + ": cancel label must not be blank", cancel != null && !cancel.getAsString().isBlank());
            if (!r.passed()) return r;
        }
        return assertTrue("ok and cancel labels present", true);
    }

    private TestResult backSide() {
        float[] canvas = {0.25f, 0f, 0.875f, 1f}; // off center, so mirroring about the item center would differ
        TestResult r = assertTrue("left edge goes to the right edge", ItemLayer.mirrorX(canvas, 0.25f) == 0.875f);
        if (!r.passed()) return r;
        return assertTrue("a layer at the right goes to the left", ItemLayer.mirrorX(canvas, 0.75f) == 0.375f);
    }

    private TestResult canvasArea() {
        float[] canvas = {8 / 32f, 6 / 32f, 24 / 32f, 22 / 32f}; // BankSystem share card on a 32 px grid
        float[] large = ItemLayer.area(canvas, false, 0);
        float[] small = ItemLayer.area(canvas, true, ItemLayer.SLOT_CENTER);
        float[] expLarge = {8, 6, 24, 22}, expSmall = {12, 10, 20, 18};
        for (int i = 0; i < 4; i++) {
            TestResult r = assertTrue("large px edge " + i, Math.abs(large[i] * 32 - expLarge[i]) < 1e-3f);
            if (!r.passed()) return r;
            r = assertTrue("small centre px edge " + i, Math.abs(small[i] * 32 - expSmall[i]) < 1e-3f);
            if (!r.passed()) return r;
        }
        return assertTrue("full canvas without override", java.util.Arrays.equals(new float[]{0, 0, 1, 1}, ItemLayer.area(new float[]{0, 0, 1, 1}, false, 0)));
    }

    private TestResult cardTintCodec() {
        List<ItemLayer> layers = List.of(new ItemLayer("banksystem:leaf", 0xFF112233));
        JsonElement white = LayeredLook.CODEC.encodeStart(JsonOps.INSTANCE, new LayeredLook(layers)).getOrThrow();
        TestResult r = assertTrue("white card is written as the plain list", white.isJsonArray());
        if (!r.passed()) return r;
        LayeredLook tinted = new LayeredLook(layers, 0xFF336699);
        JsonElement obj = LayeredLook.CODEC.encodeStart(JsonOps.INSTANCE, tinted).getOrThrow();
        r = assertTrue("tinted card is written as an object", obj.isJsonObject());
        if (!r.passed()) return r;
        r = assertEquals("tinted look must survive", tinted, LayeredLook.CODEC.parse(JsonOps.INSTANCE, obj).getOrThrow());
        if (!r.passed()) return r;
        LayeredLook old = LayeredLook.CODEC.parse(JsonOps.INSTANCE, white).getOrThrow();
        r = assertEquals("old list reads as white card", LayeredLook.WHITE, old.cardTint());
        if (!r.passed()) return r;
        JsonElement noTint = com.google.gson.JsonParser.parseString("{\"layers\":[]}");
        r = assertEquals("object without card_tint is white", LayeredLook.WHITE,
                LayeredLook.CODEC.parse(JsonOps.INSTANCE, noTint).getOrThrow().cardTint());
        if (!r.passed()) return r;
        return assertEquals("alpha is forced opaque", 0xFF336699, new LayeredLook(layers, 0x00336699).cardTint());
    }

    private TestResult cardTintStream() {
        net.minecraft.network.RegistryFriendlyByteBuf buf = new net.minecraft.network.RegistryFriendlyByteBuf(
                io.netty.buffer.Unpooled.buffer(), net.minecraft.core.RegistryAccess.EMPTY);
        LayeredLook look = new LayeredLook(List.of(new ItemLayer("a:b", 0xFF112233)), 0xFF336699);
        LayeredLook.STREAM_CODEC.encode(buf, look);
        return assertEquals("stream codec keeps the card tint", look, LayeredLook.STREAM_CODEC.decode(buf));
    }

    private TestResult dynamicSymbols() {
        //net.minecraft.resources.ResourceLocation tex = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mutest", "dyn/a"); // mc<=1.21.10
        net.minecraft.resources.Identifier tex = net.minecraft.resources.Identifier.fromNamespaceAndPath("mutest", "dyn/a"); // mc>=1.21.11
        LayeredLookRegistry.registerDynamicSymbol("mutest:a", tex);
        LayeredLookRegistry.registerDynamicSymbol("mutest:b", tex);
        try {
            LayeredLookRegistry.Symbol s = LayeredLookRegistry.getSymbol("mutest:a");
            TestResult r = assertTrue("dynamic symbol has no sprite", s != null && s.isDynamic() && s.texture().equals(tex));
            if (!r.passed()) return r;
            r = assertEquals("symbols(namespaces) and allSymbols see it", 2,
                    LayeredLookRegistry.symbols(List.of("mutest", "nothing")).size());
            if (!r.passed()) return r;
            r = assertTrue("allSymbols contains it", LayeredLookRegistry.allSymbols().contains(s));
            if (!r.passed()) return r;
            LayeredLookRegistry.unregisterSymbol("mutest:a");
            r = assertTrue("unregisterSymbol removes it", LayeredLookRegistry.getSymbol("mutest:a") == null
                    && LayeredLookRegistry.getSymbol("mutest:b") != null);
            if (!r.passed()) return r;
            LayeredLookRegistry.unregisterSymbols("mutest");
            return assertTrue("unregisterSymbols(namespace) removes the rest", LayeredLookRegistry.symbols("mutest").isEmpty());
        } finally {
            LayeredLookRegistry.unregisterSymbols("mutest");
        }
    }

    private TestResult rotation() {
        ItemLayer l = ItemLayer.ofItem("minecraft:furnace").withRotation(30, -15, 375);
        TestResult r = assertTrue("angles wrap to 0..359", l.rx() == 30 && l.ry() == 345 && l.rz() == 15);
        if (!r.passed()) return r;
        JsonElement json = ItemLayer.CODEC.encodeStart(JsonOps.INSTANCE, l).getOrThrow();
        r = assertEquals("rotation must survive", l, ItemLayer.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        if (!r.passed()) return r;
        JsonElement flat = ItemLayer.CODEC.encodeStart(JsonOps.INSTANCE, ItemLayer.ofItem("minecraft:furnace")).getOrThrow();
        String s = flat.toString();
        return assertTrue("rotation 0 is omitted", !s.contains("rx") && !s.contains("ry") && !s.contains("rz"));
    }

    private TestResult roundtrip() {
        LayeredLook look = new LayeredLook(List.of(new ItemLayer("banksystem:leaf", 0xFF112233), new ItemLayer("", 0xFFFFFFFF)));
        JsonElement json = LayeredLook.CODEC.encodeStart(JsonOps.INSTANCE, look).getOrThrow();
        LayeredLook back = LayeredLook.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        return assertEquals("look must survive encode/decode", look, back);
    }

    private TestResult rejectsTooMany() {
        JsonElement json = LayeredLook.CODEC.encodeStart(JsonOps.INSTANCE, LayeredLook.EMPTY).getOrThrow();
        com.google.gson.JsonArray arr = new com.google.gson.JsonArray();
        for (int i = 0; i <= LayeredLook.MAX_LAYERS; i++) {
            arr.add(ItemLayer.CODEC.encodeStart(JsonOps.INSTANCE, new ItemLayer("a:b", i)).getOrThrow());
        }
        return assertTrue("5 layers must not decode", LayeredLook.CODEC.parse(JsonOps.INSTANCE, arr).result().isEmpty());
    }

    private TestResult constructorCaps() {
        List<ItemLayer> five = java.util.Collections.nCopies(LayeredLook.MAX_LAYERS + 1, new ItemLayer("a:b", 0));
        return assertEquals("constructor keeps at most MAX_LAYERS", LayeredLook.MAX_LAYERS, new LayeredLook(five).layers().size());
    }

    private TestResult smallRoundtrip() {
        LayeredLook look = new LayeredLook(List.of(new ItemLayer("a:b", 0xFF112233, true, 2)));
        JsonElement json = LayeredLook.CODEC.encodeStart(JsonOps.INSTANCE, look).getOrThrow();
        TestResult r = assertEquals("small + slot must survive", look, LayeredLook.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        if (!r.passed()) return r;
        JsonElement old = LayeredLook.CODEC.encodeStart(JsonOps.INSTANCE, new LayeredLook(List.of(new ItemLayer("a:b", 1)))).getOrThrow();
        TestResult r2 = assertTrue("large layers must not write small/slot", !old.toString().contains("small") && !old.toString().contains("slot"));
        if (!r2.passed()) return r2;
        JsonElement legacy = com.google.gson.JsonParser.parseString("[{\"symbol\":\"a:b\",\"tint\":-1}]");
        LayeredLook parsed = LayeredLook.CODEC.parse(JsonOps.INSTANCE, legacy).getOrThrow();
        return assertTrue("old JSON reads as large", !parsed.layers().get(0).small());
    }

    private TestResult itemLayer() {
        ItemLayer item = ItemLayer.ofItem("minecraft:diamond").withSmall(true).withSlot(2);
        LayeredLook look = new LayeredLook(List.of(new ItemLayer("a:b", 0xFF112233), item));
        JsonElement json = LayeredLook.CODEC.encodeStart(JsonOps.INSTANCE, look).getOrThrow();
        TestResult r = assertEquals("item layer must survive", look, LayeredLook.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        if (!r.passed()) return r;
        r = assertTrue("symbol layers must not write item", !json.getAsJsonArray().get(0).toString().contains("item"));
        if (!r.passed()) return r;
        JsonElement hand = com.google.gson.JsonParser.parseString("[{\"item\":\"minecraft:diamond\"}]");
        LayeredLook parsed = LayeredLook.CODEC.parse(JsonOps.INSTANCE, hand).getOrThrow();
        return assertEquals("hand written item layer", "minecraft:diamond", parsed.layers().get(0).item());
    }

    private TestResult moveSlot() {
        int center = ItemLayer.SLOT_CENTER;
        TestResult r = assertEquals("top-left from bottom-right ends in the center", center, ItemLayer.moveSlot(8, -1, -1));
        if (!r.passed()) return r;
        r = assertEquals("top-left from top-center moves one left", 0, ItemLayer.moveSlot(1, -1, -1));
        if (!r.passed()) return r;
        r = assertEquals("top-left stays", 0, ItemLayer.moveSlot(0, -1, -1));
        if (!r.passed()) return r;
        return assertEquals("center button", center, ItemLayer.moveSlot(6, 0, 0));
    }
}
