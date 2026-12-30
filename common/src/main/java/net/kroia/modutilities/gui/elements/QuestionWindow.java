package net.kroia.modutilities.gui.elements;

import net.kroia.modutilities.gui.GuiColors;
import net.kroia.modutilities.gui.elements.base.GuiElement;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The box of a question or info window: title, wrapping message and a right-aligned button row
 * {@code [action] [option] [cancel]}. It grows with its text and stays inside the given area
 * ({@link #fit}); a message that is too long for the area scrolls.
 * Use it through {@link net.kroia.modutilities.gui.screens.QuestionScreen}.
 */
public class QuestionWindow extends GuiElement {
    public static final int DEFAULT_WIDTH = 300;
    private static final int PADDING = 5, MARGIN = 4, GAP = 10, BUTTON_HEIGHT = 20, TITLE_HEIGHT = 16, MIN_BUTTON_WIDTH = 50;

    /** The message, drawn line by line and wrapped to its width. */
    private static final class Message extends GuiElement {
        private final String text;
        private List<String> lines = List.of();

        private Message(String text) {
            this.text = text;
            setEnableBackground(false);
            setEnableOutline(false);
        }

        private void wrap(int width) {
            lines = List.of(wrapText(text, width, this::getTextWidth).split("\n", -1));
            setSize(width, lines.size() * (getTextHeight() + 1));
        }

        @Override
        protected void render() {
            for (int i = 0; i < lines.size(); i++)
                drawText(lines.get(i), 0, i * (getTextHeight() + 1));
        }

        @Override
        protected void layoutChanged() {}
    }

    private final Label titleLabel;
    private final Message message;
    private final VerticalListView messageList = new VerticalListView();
    private final Button actionButton;
    private Button optionButton = null;
    private Button cancelButton = null;
    private Runnable onCancel = () -> {};
    private Consumer<Runnable> dispatcher = Runnable::run;
    private int preferredWidth = DEFAULT_WIDTH;
    private int areaWidth = 0, areaHeight = 0;

    /**
     * @param cancelLabel label of the right button, which runs {@link #cancel()}; {@code null} for no such button
     */
    public QuestionWindow(String title, String text, String actionLabel, Runnable onAction, String cancelLabel) {
        super();
        setBackgroundColor(0xF0505050);
        titleLabel = new Label(title);
        message = new Message(text);
        messageList.setEnableBackground(false);
        messageList.setEnableOutline(false);
        messageList.addChild(message);
        addChild(titleLabel);
        addChild(messageList);
        actionButton = new Button(actionLabel, () -> dispatcher.accept(onAction));
        addChild(actionButton);
        if (cancelLabel != null) {
            cancelButton = new Button(cancelLabel, this::cancel);
            addChild(cancelButton);
        }
    }

    /** Adds a second action between the action and the cancel button. */
    public void setOption(String label, Runnable onOption) {
        optionButton = new Button(label, () -> dispatcher.accept(onOption));
        addChild(optionButton);
        refit();
    }

    /** What the cancel button, Esc and the close key do (besides leaving the window). */
    public void setOnCancel(Runnable onCancel) {
        this.onCancel = onCancel != null ? onCancel : () -> {};
    }

    /** Runs the cancel path, as the cancel button does. */
    public void cancel() {
        dispatcher.accept(onCancel);
    }

    /** Every choice is handed to this instead of being run directly (the screen leaves first). */
    public void setDispatcher(Consumer<Runnable> dispatcher) {
        this.dispatcher = dispatcher;
    }

    /** Red action button and frame, for actions that destroy or pay out. */
    public void setDanger() {
        GuiColors.setButtonColor(actionButton, GuiColors.DANGER);
        setOutlineColor(GuiColors.DANGER);
    }

    /** Greys out the button; its hover text says why. */
    public static void disable(Button button, String reason) {
        button.setInteractive(false);
        button.setHoverTooltipSupplier(() -> reason);
    }

    public Button getActionButton() { return actionButton; }
    /** @return the second action button, or {@code null} */
    public Button getOptionButton() { return optionButton; }
    /** @return the cancel button, or {@code null} */
    public Button getCancelButton() { return cancelButton; }

    /** Width the window takes if its area allows it (default {@link #DEFAULT_WIDTH}); more if the buttons need it. */
    public void setPreferredWidth(int preferredWidth) {
        this.preferredWidth = preferredWidth;
        refit();
    }

    /** Sizes the window to its content and centres it in an area of the given size. */
    public void fit(int areaWidth, int areaHeight) {
        this.areaWidth = areaWidth;
        this.areaHeight = areaHeight;
        List<Button> buttons = new ArrayList<>(3);
        buttons.add(actionButton);
        if (optionButton != null) buttons.add(optionButton);
        if (cancelButton != null) buttons.add(cancelButton);

        int buttonWidth = MIN_BUTTON_WIDTH;
        for (Button button : buttons)
            buttonWidth = Math.max(buttonWidth, getTextWidth(button.getText()) + 10);
        int gaps = (buttons.size() - 1) * GAP;
        int width = Math.max(preferredWidth, buttons.size() * buttonWidth + gaps + 2 * PADDING);
        width = Math.max(width, getTextWidth(titleLabel.getText()) + 2 * PADDING + 4);
        width = Math.max(1, Math.min(width, areaWidth - 2 * MARGIN));
        buttonWidth = Math.min(buttonWidth, (width - 2 * PADDING - gaps) / buttons.size());

        int listWidth = width - 2 * PADDING;
        message.wrap(listWidth - 10);
        int chrome = PADDING + TITLE_HEIGHT + PADDING + BUTTON_HEIGHT + PADDING;
        int textHeight = message.getHeight() + 4;
        int height = Math.max(1, Math.min(chrome + textHeight, areaHeight - 2 * MARGIN));
        int listHeight = Math.max(1, Math.min(textHeight, height - chrome));
        messageList.setScrollbarThickness(listHeight < textHeight ? 5 : 0);

        setBounds((areaWidth - width) / 2, (areaHeight - height) / 2, width, height);
        titleLabel.setBounds(PADDING, PADDING, width - 2 * PADDING, TITLE_HEIGHT);
        messageList.setBounds(PADDING, PADDING + TITLE_HEIGHT, listWidth, listHeight);
        int x = width - PADDING;
        for (int i = buttons.size() - 1; i >= 0; i--) {
            x -= buttonWidth;
            buttons.get(i).setBounds(x, height - PADDING - BUTTON_HEIGHT, buttonWidth, BUTTON_HEIGHT);
            x -= GAP;
        }
    }

    private void refit() {
        if (areaWidth > 0)
            fit(areaWidth, areaHeight);
    }

    /** Convenience for the general button words of ModUtilities ({@code gui.modutilities.<key>}). */
    public static String word(String key) {
        return Component.translatable("gui.modutilities." + key).getString();
    }

    @Override
    protected void render() {}

    @Override
    protected void layoutChanged() {}
}
