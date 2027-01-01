package net.kroia.modutilities.testing.tests;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kroia.modutilities.gui.Gui;
import net.kroia.modutilities.gui.GuiColors;
import net.kroia.modutilities.gui.IInputProvider;
import net.kroia.modutilities.gui.InputConstants;
import net.kroia.modutilities.gui.client.ContainerView;
import net.kroia.modutilities.gui.client.GuiScreen;
import net.kroia.modutilities.gui.elements.*;
import net.kroia.modutilities.gui.elements.base.GuiElement;
import net.kroia.modutilities.testing.categories.ModUtilitiesTestCategories;
import net.kroia.testkit.TestCategory;
import net.kroia.testkit.TestResult;
import net.kroia.testkit.TestSuite;
import net.minecraft.client.KeyMapping;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** The shared screen parts (question window, settings search, colours, text box comma, close key, lang files). */
public class GuiPartsTests extends TestSuite {

    @Override
    public TestCategory getCategory() {
        return ModUtilitiesTestCategories.GUI;
    }

    @Override
    public boolean needsGame() {
        return false; // runs offline in gradlew :common:test
    }

    @Override
    public void registerTests() {
        addTest("lang_files_have_the_same_keys", this::testLangKeys);
        addTest("settings_search_matches_all_words", this::testMatches);
        addTest("settings_search_hides_and_restores", this::testSettingsSearch);
        addTest("settings_search_opens_matched_section", this::testSearchOpensSection);
        addTest("textbox_comma_becomes_point", this::testComma);
        addTest("close_key_not_while_typing", this::testCloseKey);
        addTest("inventory_keys_follow_rebinding", this::testReboundKeys);
        addTest("question_window_choices", this::testQuestionWindow);
        addTest("question_window_size", this::testQuestionWindowSize);
        addTest("button_colors_darken_per_channel", this::testColors);
        addTest("not_clickable_button_looks_disabled", this::testDisabledLook);
        addTest("tooltip_side_and_scale_defaults", this::testTooltipDefaults);
    }

    private TestResult testLangKeys() {
        Set<String> english = langKeys("en_us");
        for (String lang : new String[]{"de_de", "de_ch", "zh_cn"}) {
            Set<String> keys = langKeys(lang);
            if (!keys.equals(english)) {
                Set<String> missing = new TreeSet<>(english);
                missing.removeAll(keys);
                Set<String> extra = new TreeSet<>(keys);
                extra.removeAll(english);
                return fail(lang + " missing " + missing + ", extra " + extra);
            }
            if (lang.startsWith("de_") && langJson(lang).toString().contains("\u00DF")) {
                return fail(lang + " has a sharp s, German texts are written with ss");
            }
        }
        return pass("lang keys");
    }

    private static Set<String> langKeys(String lang) {
        return langJson(lang).keySet();
    }

    private static JsonObject langJson(String lang) {
        var stream = Objects.requireNonNull(GuiPartsTests.class.getResourceAsStream("/assets/modutilities/lang/" + lang + ".json"), lang);
        return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private TestResult testMatches() {
        String text = "Autosave interval Minutes between saves Server 15";
        if (!SettingsList.matches("AUTO serv", text) || !SettingsList.matches("15", text) || !SettingsList.matches("  ", text))
            return fail("should match");
        if (SettingsList.matches("autosave client", text))
            return fail("every word must match");
        return pass("matching");
    }

    private static GuiElement row() {
        Frame frame = new Frame();
        frame.setHeight(20);
        return frame;
    }

    private TestResult testSettingsSearch() {
        SettingsList list = new SettingsList();
        ExpandablePanel server = list.addCategory("Server");
        ExpandablePanel integrations = list.addCategory("Integrations");
        String[] value = {"15"};
        GuiElement autosave = row();
        GuiElement logging = row();
        list.addRow(server, autosave, () -> "Autosave interval " + value[0]);
        list.addRow(server, logging, () -> "Logging");
        FeatureToggleSection discord = new FeatureToggleSection("Discord");
        list.addRow(integrations, discord, () -> "Discord");
        Label description = new Label("description");
        discord.addChild(description);
        GuiElement webhook = row();
        list.addRow(discord, webhook, () -> "Webhook");
        new Gui().addElement(list);
        list.setBounds(0, 0, 300, 200);
        server.setExpanded(false);
        List<GuiElement> categories = list.getListView().getChilds();

        list.setSearch("webhook");
        if (!categories.equals(List.of(integrations)) || !integrations.isExpanded() || !discord.isExpanded()
                || !discord.getChilds().equals(List.of(description, webhook)))
            return fail("only the way to the matching row must show, open: " + categories.size());
        list.setSearch("server 15");
        if (!categories.equals(List.of(server)) || !server.isExpanded() || !server.getChilds().equals(List.of(autosave)))
            return fail("category name and value must find the row");
        value[0] = "99";
        if (!server.getChilds().equals(List.of(autosave)))
            return fail("an edited value must not hide its row before the search changes");
        list.setSearch("nothing like this");
        if (!categories.isEmpty())
            return fail("nothing should be listed");
        list.setSearch("");
        if (!categories.equals(List.of(server, integrations)) || server.isExpanded() || !integrations.isExpanded()
                || discord.isExpanded() || !server.getChilds().equals(List.of(autosave, logging))
                || !discord.getChilds().equals(List.of(description, webhook)))
            return fail("clearing must restore rows and the former open state");
        if (integrations.getHeight() <= integrations.getHeaderHeight() || server.getHeight() != server.getHeaderHeight())
            return fail("heights after restore: " + server.getHeight() + " " + integrations.getHeight());
        return pass("search and collapse");
    }

    private TestResult testSearchOpensSection() {
        SettingsList list = new SettingsList();
        ExpandablePanel category = list.addCategory("Market");
        FeatureToggleSection section = new FeatureToggleSection("Investment trade");
        GuiElement content = row(); // no row of its own, found through the section's text
        section.addChild(content);
        list.addRow(category, section, () -> "Investment trade lever");
        new Gui().addElement(list);
        list.setBounds(0, 0, 300, 200);

        list.setSearch("lever");
        if (!section.isExpanded() || !section.getChilds().equals(List.of(content)) || section.getHeight() <= section.getHeaderHeight())
            return fail("a matching section must open and show its content");
        if (section.isFeatureEnabled())
            return fail("opening must not switch the feature on");
        list.setSearch("");
        if (section.isExpanded() || !section.getChilds().equals(List.of(content)) || section.getHeight() != section.getHeaderHeight())
            return fail("clearing must close the section again");
        return pass("matched section opens");
    }

    private static Gui typingInto(TextBox box, String clipboard) {
        Gui gui = new Gui();
        gui.setInputProvider(new IInputProvider() {
            @Override public String getClipboard() { return clipboard; }
            @Override public boolean isKeyDown(int key) { return key == InputConstants.KEY_LEFT_CONTROL; }
        });
        gui.addElement(box);
        gui.setFocusedElement(box);
        return gui;
    }

    private TestResult testComma() {
        TextBox decimal = new TextBox();
        decimal.setMatchRegex(TextBox.createRegex_onlyNumerical(true, false, 10, 2));
        Gui gui = typingInto(decimal, "");
        for (char c : "12,5".toCharArray()) gui.charTyped(c, 0);
        if (!decimal.getText().equals("12.5"))
            return fail("typed comma: " + decimal.getText());
        TextBox pasted = new TextBox();
        pasted.setMatchRegex(TextBox.createRegex_onlyNumerical(true, true, 10, 2));
        typingInto(pasted, "-3,25").keyPressed(InputConstants.KEY_V, 'v', 0);
        if (!pasted.getText().equals("-3.25"))
            return fail("pasted comma: " + pasted.getText());
        TextBox free = new TextBox();
        typingInto(free, "").charTyped(',', 0);
        TextBox whole = new TextBox();
        whole.setMatchRegex(TextBox.createRegex_onlyNumerical(true, false, 10, 0));
        typingInto(whole, "").charTyped(',', 0);
        if (!free.getText().equals(",") || !whole.getText().isEmpty())
            return fail("other boxes changed: '" + free.getText() + "' '" + whole.getText() + "'");
        return pass("comma");
    }

    private static final int UNUSED_KEY = 314; // F25: no vanilla mapping and no keyboard has it

    private TestResult testCloseKey() {
        // A mapping registers itself for its key, so take a key no vanilla mapping uses.
        KeyMapping inventory = new KeyMapping("test.modutilities.inventory", UNUSED_KEY, "key.categories.misc"); // mc<=1.21.8
        //KeyMapping inventory = new KeyMapping("test.modutilities.inventory", UNUSED_KEY, KeyMapping.Category.MISC); // mc>=1.21.9
        TextBox box = new TextBox();
        Gui gui = typingInto(box, "");
        if (GuiScreen.isCloseKey(gui, inventory, UNUSED_KEY, 0))
            return fail("must not close while a text box has the focus");
        gui.setFocusedElement(null);
        if (!GuiScreen.isCloseKey(gui, inventory, UNUSED_KEY, 0))
            return fail("the bound inventory key must close");
        if (GuiScreen.isCloseKey(gui, inventory, InputConstants.KEY_E, 0))
            return fail("E must not close when the inventory is on another key");
        return pass("close key");
    }

    private TestResult testReboundKeys() {
        KeyMapping key = new KeyMapping("test.modutilities.rebound", UNUSED_KEY, "key.categories.misc"); // mc<=1.21.8
        //KeyMapping key = new KeyMapping("test.modutilities.rebound", UNUSED_KEY, KeyMapping.Category.MISC); // mc>=1.21.9
        key.setKey(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(UNUSED_KEY - 1)); // mc<=26.2
        //key.setKey(com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD.getOrCreate(UNUSED_KEY - 1)); // mc>=26.3
        if (!ContainerView.isActiveAndMatches(key, UNUSED_KEY - 1, 0) || ContainerView.isActiveAndMatches(key, UNUSED_KEY, 0))
            return fail("only the rebound key must match");
        key.setKey(com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_RIGHT));
        if (!ContainerView.isActiveAndMatches(key, InputConstants.MOUSE_BUTTON_RIGHT)
                || ContainerView.isActiveAndMatches(key, InputConstants.MOUSE_BUTTON_LEFT)
                || ContainerView.isActiveAndMatches(key, UNUSED_KEY, 0))
            return fail("only the rebound mouse button must match");
        return pass("rebound keys");
    }

    private static void click(Button button) {
        button.syncClickCount(button.getClickCount() + 1); // a real click needs the sound registry
    }

    private TestResult testQuestionWindow() {
        List<String> calls = new ArrayList<>();
        QuestionWindow window = new QuestionWindow("Title", "Message", "Delete", () -> calls.add("action"), "Cancel");
        window.setOption("Give", () -> calls.add("option"));
        window.setOnCancel(() -> calls.add("cancel"));
        window.setDispatcher(callback -> { calls.add("leave"); callback.run(); });
        Gui gui = new Gui();
        gui.addElement(window);
        window.fit(800, 600);
        Button action = window.getActionButton(), option = window.getOptionButton(), cancel = window.getCancelButton();
        if (!(action.getRight() < option.getLeft() && option.getRight() < cancel.getLeft()
                && cancel.getRight() == window.getWidth() - 5 && action.getWidth() >= 50))
            return fail("button order or place");
        click(action);
        click(option);
        click(cancel);
        window.cancel(); // Esc and the close key
        if (!calls.equals(List.of("leave", "action", "leave", "option", "leave", "cancel", "leave", "cancel")))
            return fail("calls: " + calls);
        calls.clear();
        QuestionWindow.disable(action, "no permission");
        var pos = action.getGlobalPosition();
        gui.mouseClicked(pos.x + 2, pos.y + 2, InputConstants.MOUSE_BUTTON_LEFT);
        if (!calls.isEmpty() || !action.getHoverTooltipSupplier().get().equals("no permission"))
            return fail("a disabled button must do nothing and tell why: " + calls);
        return pass("question window choices");
    }

    private TestResult testQuestionWindowSize() {
        QuestionWindow small = new QuestionWindow("Title", "short", "OK", () -> {}, null);
        QuestionWindow big = new QuestionWindow("Title", "a long message ".repeat(30), "OK", () -> {}, null);
        QuestionWindow tiny = new QuestionWindow("Title", "a long message ".repeat(200), "Yes please", () -> {}, "Cancel");
        for (QuestionWindow window : List.of(small, big, tiny))
            new Gui().addElement(window);
        small.fit(800, 600);
        big.fit(800, 600);
        tiny.fit(160, 100);
        if (big.getHeight() <= small.getHeight())
            return fail("must grow with the text");
        if (tiny.getLeft() < 0 || tiny.getTop() < 0 || tiny.getRight() > 160 || tiny.getBottom() > 100)
            return fail("must stay inside a small window");
        if (tiny.getActionButton().getLeft() < 0 || tiny.getCancelButton().getBottom() > tiny.getHeight())
            return fail("buttons must stay inside the frame");
        return pass("question window size");
    }

    private TestResult testColors() {
        EmptyButton button = new EmptyButton();
        int normal = button.getBackgroundColor(), hover = button.getHoverColor(), pressed = button.getPressedColor();
        GuiColors.setButtonColor(button, 0xFF70E815);
        if (button.getHoverColor() != 0xFF59B910 || button.getPressedColor() != 0xFF438B0C)
            return fail(Integer.toHexString(button.getHoverColor()) + " " + Integer.toHexString(button.getPressedColor()));
        GuiColors.setButtonColor(button, GuiColors.DANGER);
        if (button.getHoverColor() != GuiColors.DANGER_HOVER || button.getPressedColor() != GuiColors.DANGER_PRESSED)
            return fail("danger shades");
        GuiColors.setButtonColor(button, 0);
        if (button.getBackgroundColor() != normal || button.getHoverColor() != hover || button.getPressedColor() != pressed)
            return fail("0 must restore the default colours");
        return pass("colours");
    }

    private TestResult testDisabledLook() {
        Button button = new Button("x");
        if (button.isDrawnDisabled())
            return fail("a normal button is not dimmed");
        button.setClickable(false);
        if (!button.isDrawnDisabled())
            return fail("a not-clickable button must be dimmed");
        Frame parent = new Frame();
        parent.addChild(button);
        parent.setInteractive(false);
        if (button.isDrawnDisabled())
            return fail("must not be dimmed twice below a non-interactive parent");
        return pass("disabled look");
    }

    private TestResult testTooltipDefaults() {
        Label label = new Label("x");
        if (!label.getHoverTooltipData().autoSide || label.getHoverTooltipFontScale() != 0.8f)
            return fail("defaults");
        label.setHoverTooltipMousePositionAlignment(GuiElement.Alignment.TOP_RIGHT);
        if (label.getHoverTooltipData().autoSide)
            return fail("a side picked by the caller must stay");
        return pass("tooltip defaults");
    }
}
