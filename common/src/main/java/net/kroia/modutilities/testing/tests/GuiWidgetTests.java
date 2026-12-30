package net.kroia.modutilities.testing.tests;

import net.kroia.modutilities.ClientPlayerUtilities;
import net.kroia.modutilities.ItemUtilities;
import net.kroia.modutilities.gui.elements.TextBox;
import net.kroia.modutilities.layered.ItemLayer;
import net.kroia.modutilities.layered.LayeredLook;
import net.kroia.modutilities.layered.client.LayeredLookEditor;
import net.kroia.modutilities.layered.client.LayeredLookEditorScreen;
import net.kroia.modutilities.gui.elements.Frame;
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
import net.kroia.testkit.gui.Keys;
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

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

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
        addTest("stack_serialization_uses_the_threads_registry", this::testStackSerializationRegistry);
        addTest("textbox_selection_survives_refresh_and_is_typed_over", this::testTextBoxSelection);
        addTest("layered_editor_ok_returns_edit_cancel_discards", this::testIconEditorOkCancel);
        addTest("layered_editor_ok_cancel_on_every_tab", this::testIconEditorButtonsOnEveryTab);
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

    /** Singleplayer: a client stack keeps its enchantment through serializeItemStack and comes back as a client stack. */
    private TestResult testStackSerializationRegistry() {
        return Gui.onClient(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.getSingleplayerServer() == null || mc.level == null) return pass("no integrated server");
            Holder<Enchantment> sharpness = mc.level.registryAccess()
                    .lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS);
            ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
            book.enchant(sharpness, 1);

            ItemStack loaded = ItemUtilities.deserializeItemStack(ItemUtilities.serializeItemStack(book));
            var stored = loaded.get(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS);
            if (stored == null || stored.isEmpty()) return fail("enchantment lost: " + loaded);
            return assertTrue("the enchantment must be the client registry's own holder",
                    stored.keySet().iterator().next() == sharpness);
        });
    }

    /** MU-189 and typing over a selection: a refresh with the same value keeps the selection, typing replaces it. */
    private TestResult testTextBoxSelection() {
        TextBoxScreen screen = new TextBoxScreen();
        Gui.open(screen);
        GuiNode box = Gui.find(n -> "TextBox".equals(n.type()), "text box");
        clickOn(screen, box);
        Gui.key(Keys.A);
        Gui.onClient(() -> screen.box.setText("12345"));
        Gui.type("9");
        return assertEquals("typed character replaces the selected text", "9", Gui.onClient(screen.box::getText));
    }

    /** Icon editor: OK hands over the edited look and returns to the opener, Cancel returns without it. */
    private TestResult testIconEditorOkCancel() {
        ItemLayer first = new ItemLayer("mutest:first", 0xFF112233), second = new ItemLayer("mutest:second", 0xFF445566);
        LayeredLook initial = new LayeredLook(List.of(first, second), 0xFF336699);
        TextBoxScreen parent = new TextBoxScreen();
        AtomicReference<LayeredLook> result = new AtomicReference<>();

        for (String button : new String[]{"cancel", "ok"}) {
            String label = Component.translatable("gui.modutilities." + button).getString();
            LayeredLookEditorScreen editor = Gui.onClient(() -> new LayeredLookEditorScreen(
                    parent, Items.STICK, initial, List.of(), null, result::set));
            Gui.open(editor);
            clickOn(editor, Gui.find(n -> "Button".equals(n.type()) && "-".equals(n.text()), "remove layer button"));
            clickOn(editor, Gui.find(n -> "Button".equals(n.type()) && label.equals(n.text()), button + " button"));
            if (Gui.screen() != parent) return fail(button + " must return to the opening screen");
            if ("cancel".equals(button) && result.get() != null) return fail("Cancel must not hand over a look");
        }
        return assertEquals("OK hands over the edit: first layer removed, card colour kept",
                new LayeredLook(List.of(second), 0xFF336699), result.get());
    }

    /**
     * With an extra tab OK/Cancel stay visible on both tabs, inside the window and below the caller's content.
     * A tab with its own finishing button keeps them on the layer tab and gets the full height.
     */
    private TestResult testIconEditorButtonsOnEveryTab() {
        TextBoxScreen parent = new TextBoxScreen();
        for (int variant = 0; variant < 4; variant++) {
            boolean card = variant % 2 == 1, ownFinish = variant >= 2;
            String at = ", card=" + card + ", ownFinish=" + ownFinish;
            Frame content = new Frame();
            LayeredLookEditorScreen editor = Gui.onClient(() -> new LayeredLookEditorScreen(
                    parent, Items.STICK, LayeredLook.EMPTY, List.of(), new LayeredLookEditor.ExtraTab("Extra", content, ownFinish),
                    card, look -> {}));
            Gui.open(editor);
            GuiNode root = Gui.find(n -> n.handle() instanceof LayeredLookEditor, "look editor");
            if (root.y() < 0 || root.y() + root.height() > Gui.onClient(() -> editor.height))
                return fail("editor does not fit the window" + at);
            for (String tab : new String[]{"Icon", "Extra"}) {
                String title = "Icon".equals(tab)
                        ? Component.translatable("gui.modutilities.layered.tab_layers").getString() : tab;
                clickOn(editor, Gui.find(n -> "Label".equals(n.type()) && title.equals(n.text()), tab + " tab title"));
                if (ownFinish && "Extra".equals(tab)) {
                    GuiNode area = Gui.find(n -> n.handle() == content, "extra tab content");
                    if (area.y() + area.height() != root.y() + root.height()) return fail("content must get the full height" + at);
                }
                for (String button : new String[]{"ok", "cancel"}) {
                    String label = Component.translatable("gui.modutilities." + button).getString();
                    if (ownFinish && "Extra".equals(tab)) {
                        if (!Gui.findAll(n -> n.visible() && "Button".equals(n.type()) && label.equals(n.text())).isEmpty())
                            return fail(button + " must stay on the layer tab" + at);
                        continue;
                    }
                    GuiNode node = Gui.find(n -> n.visible() && "Button".equals(n.type()) && label.equals(n.text()),
                            button + " button on tab " + tab);
                    if (node.y() < root.y() || node.y() + node.height() > root.y() + root.height())
                        return fail(button + " outside the editor on tab " + tab + at);
                    if ("Extra".equals(tab)) {
                        GuiNode area = Gui.find(n -> n.handle() == content, "extra tab content");
                        if (area.y() + area.height() > node.y()) return fail(button + " covers the tab content" + at);
                    }
                }
            }
            if (ownFinish) clickOn(editor, Gui.find(n -> "Label".equals(n.type())
                    && Component.translatable("gui.modutilities.layered.tab_layers").getString().equals(n.text()), "layer tab title"));
            String cancel = Component.translatable("gui.modutilities.cancel").getString();
            clickOn(editor, Gui.find(n -> "Button".equals(n.type()) && cancel.equals(n.text()), "cancel button"));
            if (Gui.screen() != parent) return fail("Cancel must return to the opener" + at);
        }
        return pass("OK/Cancel placement");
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

    private static final class TextBoxScreen extends GuiScreen {
        // Ctrl is polled from the real keyboard, a synthetic key event's modifiers don't set it
        final TextBox box = new TextBox() {
            @Override
            protected boolean isKeyPressed(int key) {
                return key == net.kroia.modutilities.gui.InputConstants.KEY_LEFT_CONTROL || super.isKeyPressed(key);
            }
        };

        TextBoxScreen() {
            super(Component.literal("Text box test"));
            box.setText("12345");
            addElement(box);
        }

        @Override
        protected void updateLayout(net.kroia.modutilities.gui.Gui gui) {
            box.setBounds(10, 10, 120, 20);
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
