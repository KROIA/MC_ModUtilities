package net.kroia.modutilities.testing.tests;

import net.kroia.modutilities.layered.ItemLayer;
import net.kroia.modutilities.layered.LayeredLook;
import net.kroia.modutilities.layered.LayeredLookRegistry;
import net.kroia.modutilities.testing.categories.ModUtilitiesTestCategories;
import net.kroia.testkit.TestCategory;
import net.kroia.testkit.TestResult;
import net.kroia.testkit.TestSuite;

import java.util.List;

/** {@link LayeredLookRegistry} checks that need registries (item stacks, data component). */
public class LayeredLookGameTests extends TestSuite {
    @Override
    public TestCategory getCategory() {
        return ModUtilitiesTestCategories.PERSISTENCE;
    }

    @Override
    public boolean needsGame() {
        return true;
    }

    @Override
    public void registerTests() {
        addTest("layered_registry_resolver_precedence", this::resolverPrecedence);
        addTest("layered_editor_buttons_below_card_strip", this::buttonsBelowStrip);
        addTest("layered_look_survives_stack_save_and_sync", this::stackSaveAndSync);
        addTest("layered_sprites_resolve_in_renderer_atlas", this::spritesInRendererAtlas);
    }

    /** A sprite missing from the renderer's atlas is drawn with the missing texture (MU-212). */
    private TestResult spritesInRendererAtlas() {
        if (!net.kroia.modutilities.UtilitiesPlatform.isClient()) return pass("client only");
        //var stick = net.minecraft.resources.ResourceLocation.withDefaultNamespace("item/stick"); // mc<=1.21.10
        var stick = net.minecraft.resources.Identifier.withDefaultNamespace("item/stick"); // mc>=1.21.11
        var ids = new java.util.ArrayList<>(List.of(stick)); // vanilla item, so MU alone checks the atlas too
        for (var base : LayeredLookRegistry.bases()) ids.add(base.cardSprite());
        for (var symbol : LayeredLookRegistry.allSymbols()) if (!symbol.isDynamic()) ids.add(symbol.sprite());
        for (var id : ids) {
            TestResult r = assertEquals("sprite " + id, id,
                    net.kroia.modutilities.layered.client.LayeredItemRenderer.sprite(id).contents().name());
            if (!r.passed()) return r;
        }
        return pass(ids.size() + " sprites resolved");
    }

    /** A crafted icon must still be there after a restart (item codec) and on other players' screens (stream codec). */
    private TestResult stackSaveAndSync() {
        net.minecraft.core.RegistryAccess access = net.kroia.modutilities.UtilitiesPlatform.getRegistryAccess();
        if (access == null) return fail("no registry access");
        LayeredLook look = new LayeredLook(List.of(
                ItemLayer.ofItem("minecraft:furnace").withRotation(30, 45, 0).withSmall(true).withSlot(2),
                new ItemLayer("a:b", 0xFF112233)), 0xFF336699);
        net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK);
        LayeredLookRegistry.setLook(stack, look);

        var ops = access.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        net.minecraft.nbt.Tag saved = net.minecraft.world.item.ItemStack.CODEC.encodeStart(ops, stack).getOrThrow();
        TestResult r = assertEquals("look after save and load", look,
                LayeredLookRegistry.getLook(net.minecraft.world.item.ItemStack.CODEC.parse(ops, saved).getOrThrow()));
        if (!r.passed()) return r;

        net.minecraft.network.RegistryFriendlyByteBuf buf = new net.minecraft.network.RegistryFriendlyByteBuf(
                io.netty.buffer.Unpooled.buffer(), access);
        net.minecraft.world.item.ItemStack.STREAM_CODEC.encode(buf, stack);
        return assertEquals("look after network sync", look,
                LayeredLookRegistry.getLook(net.minecraft.world.item.ItemStack.STREAM_CODEC.decode(buf)));
    }

    private TestResult buttonsBelowStrip() {
        // the editor is a client class
        if (!net.kroia.modutilities.UtilitiesPlatform.isClient()) return pass("client only");
        int strip = net.kroia.modutilities.layered.client.LayeredLookEditor.HEIGHT;
        TestResult r = assertTrue("OK/Cancel below the 30 px card strip",
                net.kroia.modutilities.layered.client.LayeredLookEditor.buttonRowY(true) >= strip + 30);
        if (!r.passed()) return r;
        return assertEquals("layout without the strip unchanged", 148,
                net.kroia.modutilities.layered.client.LayeredLookEditor.buttonRowY(false));
    }

    private TestResult resolverPrecedence() {
        net.minecraft.world.item.Item item = net.minecraft.world.item.Items.STICK;
        LayeredLook resolved = new LayeredLook(List.of(new ItemLayer("a:resolved", 0xFFFFFFFF)), 0xFF112233);
        LayeredLook stored = new LayeredLook(List.of(new ItemLayer("a:stored", 0xFFFFFFFF)));
        //LayeredLookRegistry.registerBase(() -> item, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("mutest", "item/card"), // mc<=1.21.10
        LayeredLookRegistry.registerBase(() -> item, net.minecraft.resources.Identifier.fromNamespaceAndPath("mutest", "item/card"), // mc>=1.21.11
                s -> resolved, null);
        try {
            net.minecraft.world.item.ItemStack plain = new net.minecraft.world.item.ItemStack(item);
            TestResult r = assertEquals("resolver wins over the empty stack look", resolved, LayeredLookRegistry.resolveLook(plain));
            if (!r.passed()) return r;
            net.minecraft.world.item.ItemStack explicit = new net.minecraft.world.item.ItemStack(item);
            LayeredLookRegistry.setLook(explicit, stored);
            return assertEquals("a look stored on the stack (editor preview) wins", stored, LayeredLookRegistry.resolveLook(explicit));
        } finally {
            LayeredLookRegistry.unregisterBase(item);
        }
    }
}
