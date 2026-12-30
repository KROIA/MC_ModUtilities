package net.kroia.modutilities.gui.screens;

import net.kroia.modutilities.gui.elements.QuestionWindow;
import net.minecraft.client.gui.screens.Screen;

/** A message with one OK button. OK, Esc and the close key return to the parent and run {@code onOk}. */
public class InfoScreen extends QuestionScreen {

    public InfoScreen(Screen parent, String title, String message) {
        this(parent, title, message, () -> {});
    }

    public InfoScreen(Screen parent, String title, String message, Runnable onOk) {
        super(parent, title, new QuestionWindow(title, message, QuestionWindow.word("ok"), onOk, null));
        window.setOnCancel(onOk);
    }
}
