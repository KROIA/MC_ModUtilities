package net.kroia.modutilities.gui.screens;

import net.kroia.modutilities.gui.Gui;
import net.kroia.modutilities.gui.GuiColors;
import net.kroia.modutilities.gui.client.ClientCompat;
import net.kroia.modutilities.gui.client.GuiContainerScreen;
import net.kroia.modutilities.gui.client.GuiScreen;
import net.kroia.modutilities.gui.elements.QuestionWindow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * A question window: the action word on the left, "Cancel" on the right. Every choice first returns to the
 * parent screen and then runs its callback, both after the current input event. Esc and the close key are
 * "Cancel". The window has the GUI scale of the parent. Show it with {@code ClientCompat.setScreen(...)}.
 */
public class QuestionScreen extends GuiScreen {
    private final Screen screenBelow;
    protected final QuestionWindow window;

    /**
     * @param parent      any screen, also a container screen; {@code null} closes to the game
     * @param actionLabel the word for what happens ("Delete", "Pay")
     */
    public QuestionScreen(Screen parent, String title, String message, String actionLabel, Runnable onAction) {
        this(parent, title, new QuestionWindow(title, message, actionLabel, onAction, QuestionWindow.word("cancel")));
    }

    protected QuestionScreen(Screen parent, String title, QuestionWindow window) {
        super(Component.literal(title));
        this.screenBelow = parent;
        this.window = window;
        if (parent instanceof GuiScreen screen)
            setGuiScale(screen.getGui().getRequestedGuiScale());
        else if (parent instanceof GuiContainerScreen<?> screen)
            setGuiScale(screen.getGui().getRequestedGuiScale());
        window.setDispatcher(callback -> runLater(() -> {
            ClientCompat.setScreen(screenBelow);
            callback.run();
        }));
        addElement(window);
    }

    /**
     * "Unsaved changes": Save (green, left) and Discard (red, right). Esc returns to the parent without
     * running either.
     */
    public static QuestionScreen unsavedChanges(Screen parent, Runnable onDiscard, Runnable onSave) {
        String title = QuestionWindow.word("unsaved_changes.title");
        QuestionWindow window = new QuestionWindow(title, QuestionWindow.word("unsaved_changes.message"),
                QuestionWindow.word("save"), onSave, null);
        window.setOption(QuestionWindow.word("discard"), onDiscard);
        GuiColors.setButtonColor(window.getActionButton(), GuiColors.POSITIVE);
        GuiColors.setButtonColor(window.getOptionButton(), GuiColors.DANGER);
        return new QuestionScreen(parent, title, window);
    }

    /** Red action button, for actions that destroy or pay out. */
    public QuestionScreen danger() {
        window.setDanger();
        return this;
    }

    /** A second action between the action and Cancel. */
    public QuestionScreen option(String label, Runnable onOption) {
        window.setOption(label, onOption);
        return this;
    }

    /** Runs on Cancel, Esc and the close key. */
    public QuestionScreen onCancel(Runnable onCancel) {
        window.setOnCancel(onCancel);
        return this;
    }

    public QuestionScreen disableAction(String reason) {
        QuestionWindow.disable(window.getActionButton(), reason);
        return this;
    }

    /** Call after {@link #option}. */
    public QuestionScreen disableOption(String reason) {
        QuestionWindow.disable(window.getOptionButton(), reason);
        return this;
    }

    /** Wider window for long texts (default {@link QuestionWindow#DEFAULT_WIDTH}); it never exceeds the screen. */
    public QuestionScreen width(int width) {
        window.setPreferredWidth(width);
        return this;
    }

    /** The screen the window returns to, may be null; mods use it to forward updates to the screen below while a question is open. */
    public Screen getParent() {
        return screenBelow;
    }

    public QuestionWindow getWindow() {
        return window;
    }

    @Override
    protected void updateLayout(Gui gui) {
        window.fit(getWidth(), getHeight());
    }

    @Override
    public void onClose() {
        window.cancel();
    }

    private static void runLater(Runnable task) {
        Minecraft.getInstance().tell(task); // mc<=1.21.1
        //Minecraft.getInstance().schedule(task); // mc>=1.21.2
    }
}
