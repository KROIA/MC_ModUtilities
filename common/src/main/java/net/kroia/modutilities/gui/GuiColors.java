package net.kroia.modutilities.gui;

import net.kroia.modutilities.ColorUtilities;
import net.kroia.modutilities.gui.elements.EmptyButton;
import net.kroia.modutilities.gui.elements.base.GuiElement;

/** The named colours (ARGB) of the mods' screens: one meaning, one colour. */
public final class GuiColors {
    private GuiColors() {}

    public static final int ERROR_TEXT = 0xFFFF5555;
    public static final int SUCCESS_TEXT = 0xFF55FF55;
    public static final int WARNING_TEXT = 0xFFFFAA00;
    public static final int DISABLED_TEXT = 0xFF808080;
    public static final int SECONDARY_TEXT = 0xFFEDEDED;
    /** Selected toggle, tab, range button or list row. */
    public static final int SELECTED = 0xFF4A6FA5;
    /** Save button while there are unsaved changes, nothing else. */
    public static final int UNSAVED = 0xFFD99A26;
    public static final int DANGER = 0xFFC0392B;
    public static final int DANGER_HOVER = 0xFFA33025;
    public static final int DANGER_PRESSED = 0xFF86281E;
    /** The main action of a form, at most one per screen. */
    public static final int POSITIVE = 0xFF2D8A4E;
    public static final int POSITIVE_HOVER = 0xFF238B40;
    public static final int POSITIVE_PRESSED = 0xFF1A6B30;
    public static final int RESTART_REQUIRED = 0xFFFFAA30;
    public static final int GROUP_HEADING = 0xFFFFD966;

    /**
     * Recolours a button including its hover and pressed shades, which are darker per colour channel.
     *
     * @param color the background colour, or {@code 0} to restore the default button colours
     */
    public static void setButtonColor(EmptyButton button, int color) {
        int base = color != 0 ? color : ColorUtilities.setBrightness(GuiElement.DEFAULT_BACKGROUND_COLOR, 0.8f);
        button.setBackgroundColor(base);
        button.setHoverColor(color == DANGER ? DANGER_HOVER : color == POSITIVE ? POSITIVE_HOVER
                : ColorUtilities.setBrightness(base, 0.8f));
        button.setPressedColor(color == DANGER ? DANGER_PRESSED : color == POSITIVE ? POSITIVE_PRESSED
                : ColorUtilities.setBrightness(base, 0.6f));
    }
}
