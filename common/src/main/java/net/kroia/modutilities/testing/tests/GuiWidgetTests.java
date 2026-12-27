package net.kroia.modutilities.testing.tests;

import net.kroia.modutilities.ClientPlayerUtilities;
import net.kroia.modutilities.gui.client.GuiScreen;
import net.kroia.modutilities.gui.elements.CheckBox;
import net.kroia.modutilities.gui.elements.DropDownMenu;
import net.kroia.modutilities.gui.elements.Label;
import net.kroia.modutilities.testing.categories.ModUtilitiesTestCategories;
import net.kroia.testkit.TestCategory;
import net.kroia.testkit.TestResult;
import net.kroia.testkit.TestSuite;
import net.kroia.testkit.gui.Gui;
import net.kroia.testkit.gui.GuiNode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

/** Client GUI tests of single ModUtilities widgets, driven through TestKit. */
public class GuiWidgetTests extends TestSuite {

    @Override
    public TestCategory getCategory() {
        return ModUtilitiesTestCategories.GUI;
    }

    @Override
    public Side side() {
        return Side.CLIENT;
    }

    @Override
    public void registerTests() {
        addTest("dropdown_label_click_toggles", this::testDropDownLabelClickToggles);
        addTest("checkbox_label_click_toggles", this::testCheckBoxLabelClickToggles);
        addTest("label_ellipsis_cuts_overflow", this::testLabelEllipsisCutsOverflow);
        addTest("server_registry_stack_keeps_enchantment_text", this::testServerRegistryStackText);
    }

    /** MU-209: an enchanted book built from the integrated server's registry must still name its enchantment. */
    private TestResult testServerRegistryStackText() {
        return Gui.onClient(() -> {
            MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
            if (server == null) return pass("no integrated server");
            HolderLookup.Provider registries = server.registryAccess();
            Holder<Enchantment> sharpness = registries.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS);
            ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
            book.enchant(sharpness, 1);
            book.setCount(100); // above the codec's limit of 99

            String name = Enchantment.getFullname(sharpness, 1).getString();
            String text = ClientPlayerUtilities.getItemDisplayText(book);
            if (!text.contains(name)) return fail("display text must contain '" + name + "', got '" + text + "'");
            ItemStack converted = ClientPlayerUtilities.toClientRegistry(book);
            if (!converted.is(Items.ENCHANTED_BOOK) || converted.getCount() != 100)
                return fail("item and count must stay, got " + converted);
            ItemStack plain = new ItemStack(Items.STICK);
            return assertTrue("a plain stack is returned as is", ClientPlayerUtilities.toClientRegistry(plain) == plain);
        });
    }

    @Override
    public void teardown() {
        Gui.close();
    }

    /** MU-176: a click on the drop-down's label (not the arrow) opens the menu, a second one closes it. */
    private TestResult testDropDownLabelClickToggles() {
        DropDownScreen screen = new DropDownScreen();
        Gui.open(screen);
        GuiNode label = Gui.find(n -> "Label".equals(n.type()) && "Pick one".equals(n.text()), "drop-down label 'Pick one'");
        clickOn(screen, label);
        if (!Gui.onClient(screen.menu::isExpanded)) return fail("click on the label must expand the menu");
        clickOn(screen, label);
        return assertFalse("second click on the label must collapse the menu", Gui.onClient(screen.menu::isExpanded));
    }

    /** MU-182: a click on the check box's text (not the small box) toggles it, a second one untoggles it. */
    private TestResult testCheckBoxLabelClickToggles() {
        CheckBoxScreen screen = new CheckBoxScreen();
        Gui.open(screen);
        GuiNode label = Gui.find(n -> "Label".equals(n.type()) && "Tick me".equals(n.text()), "check box label 'Tick me'");
        clickOn(screen, label);
        if (!Gui.onClient(screen.box::isChecked)) return fail("click on the text must check the box");
        clickOn(screen, label);
        return assertFalse("second click on the text must uncheck the box", Gui.onClient(screen.box::isChecked));
    }

    /**
     * MU-183: clicks the node on {@code screen}, re-opening it first if something closed it since {@link Gui#open}.
     * Real keyboard input (Escape, E) reaches the client and closes the screen: a restored window takes the focus.
     */
    private static void clickOn(Screen screen, GuiNode node) {
        if (Gui.screen() != screen) Gui.open(screen);
        Gui.click(node);
    }

    /** MU-177: with ellipsis on, overflowing text is cut to fit and ends with "..."; off, the full text is drawn. */
    private TestResult testLabelEllipsisCutsOverflow() {
        String full = "A label text that is much too long for its width";
        return Gui.onClient(() -> {
            Label label = new Label(full);
            label.setSize(60, Label.DEFAULT_HEIGHT);
            if (!full.equals(label.getDisplayedText()))
                return fail("ellipsis off: displayed text must be the full text, got '" + label.getDisplayedText() + "'");
            label.setEllipsisEnabled(true);
            String shown = label.getDisplayedText();
            int inner = label.getWidth() - 2 * label.getPadding();
            if (!shown.endsWith("...")) return fail("ellipsis on: displayed text must end with '...', got '" + shown + "'");
            if (label.getTextWidth(shown) > inner)
                return fail("ellipsis on: '" + shown + "' is " + label.getTextWidth(shown) + " px, inner width " + inner);
            return assertEquals("getText() must stay the full text", full, label.getText());
        });
    }

    private static final class DropDownScreen extends GuiScreen {
        final DropDownMenu menu = new DropDownMenu("Pick one");

        DropDownScreen() {
            super(Component.literal("Drop-down test"));
            menu.addOption("a");
            menu.addOption("b");
            addElement(menu);
        }

        @Override
        protected void updateLayout(net.kroia.modutilities.gui.Gui gui) {
            menu.setBounds(10, 10, 100, 20);
        }
    }

    private static final class CheckBoxScreen extends GuiScreen {
        final CheckBox box = new CheckBox("Tick me");

        CheckBoxScreen() {
            super(Component.literal("Check box test"));
            addElement(box);
        }

        @Override
        protected void updateLayout(net.kroia.modutilities.gui.Gui gui) {
            box.setBounds(10, 10, 120, 20);
        }
    }
}
