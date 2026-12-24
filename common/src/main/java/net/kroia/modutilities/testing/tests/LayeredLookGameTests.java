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
