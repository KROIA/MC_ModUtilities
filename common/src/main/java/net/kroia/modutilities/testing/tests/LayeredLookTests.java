package net.kroia.modutilities.testing.tests;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.kroia.modutilities.layered.ItemLayer;
import net.kroia.modutilities.layered.LayeredLook;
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
}
