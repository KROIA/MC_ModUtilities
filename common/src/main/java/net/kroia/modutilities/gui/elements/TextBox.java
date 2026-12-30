package net.kroia.modutilities.gui.elements;

import net.kroia.modutilities.NbtCompat;
import net.kroia.modutilities.ColorUtilities;
import net.kroia.modutilities.gui.InputConstants;
import net.kroia.modutilities.gui.elements.base.GuiElement;
import net.minecraft.nbt.CompoundTag;

import java.awt.event.InputEvent;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * A single-line text input field with cursor, text selection, and clipboard support.
 * <p>
 * Supports the following keyboard shortcuts while focused:
 * <ul>
 *     <li><b>Ctrl+A</b> - select all</li>
 *     <li><b>Ctrl+C</b> - copy selection</li>
 *     <li><b>Ctrl+X</b> - cut selection</li>
 *     <li><b>Ctrl+V</b> - paste from clipboard</li>
 *     <li><b>Ctrl+Left/Right</b> - move cursor by word</li>
 *     <li><b>Shift+Left/Right</b> - extend selection</li>
 *     <li><b>Backspace/Delete</b> - delete previous/next char (with Ctrl: by word)</li>
 *     <li><b>Enter / Esc</b> - lose focus</li>
 * </ul>
 * Input can be restricted via a regex passed to {@link #setMatchRegex(String)}; convenience
 * helpers like {@link #createRegex_onlyNumerical(boolean, boolean, int, int)} generate common patterns.
 *
 * @apiNote The maximum character count enforced by {@link #setMaxChars(int)} is checked
 * against {@link #getText()}'s length and against the regex.
 */
public class TextBox extends GuiElement {

    /** Default maximum number of decimal places used by {@link #setText(double)}. */
    public static final int DEFAULT_DECIMAL_PLACES = 4;

    String text = "";

    //boolean allowAllChars = true;
    //boolean allowNumbers = true;
    //boolean allowDecimal = true;
    //boolean allowNegativeNumbers = true;
    //boolean allowLetters = true;
    private String matchRegex;

    private final Label textLabel;
    private int maxChars = 20;
    //private int maxDecimalChar = 20;
    private int cursorColor = 0xFFFFFFFF;
    private int selectionColor = 0xAA222222;
    private int viewScrollX = 0;
    private int backgroundColor;
    private int hoverBackgroundColor;
    private int focusedBackgroundColor;
    private int currentCursorPos = 0;
    private int cursorBlinkCounter = 0;
    private boolean cursorVisible = false;
    private static final int BLINK_TICKS = 45;

    private int labelPadding = 2;

    private int selectionCursonIdxStart = -1;
    private int selectionCursonIdxEnd = -1;

    Consumer<String> textChangedFromUser = null;
    /**
     * Creates a text box at the given position with the given width.
     * The height defaults to {@link Label#DEFAULT_HEIGHT}.
     * @param x the x-coordinate (relative to the parent)
     * @param y the y-coordinate (relative to the parent)
     * @param width the width in pixels
     */
    public TextBox(int x, int y, int width) {
        super(x, y, width, Label.DEFAULT_HEIGHT);
        matchRegex = ".*";

        backgroundColor = ColorUtilities.setBrightness(DEFAULT_BACKGROUND_COLOR, 0.8f);
        hoverBackgroundColor = ColorUtilities.setBrightness(backgroundColor, 0.8f);
        focusedBackgroundColor = ColorUtilities.setBrightness(backgroundColor, 0.6f);
        setOutlineColor(ColorUtilities.setBrightness(backgroundColor, 0.4f));

        textLabel = new Label("");
        textLabel.setBounds(labelPadding, 0, width-2*labelPadding, Label.DEFAULT_HEIGHT);
        textLabel.setAlignment(Alignment.LEFT);

        addChild(textLabel);
        textLabel.setText(text);
    }
    /**
     * Creates a text box with default position (0,0) and a width of 100 pixels.
     */
    public TextBox() {
        this(0,0,100);
    }

    //public void setAllowNumbers(boolean allowNumbers, boolean allowDecimal) {
    //    this.allowNumbers = allowNumbers;
    //    this.allowDecimal = allowDecimal;
    //}

    /**
     * Sets the regex pattern that input strings must fully match in order to be accepted.
     * Both typing a character and pasting are validated against this pattern.
     * Use {@link #createRegex_onlyNumerical(boolean, boolean, int, int)} or
     * {@link #createRegex_noNumbers()} for common patterns, or {@code ".*"} to allow anything.
     * @param matchRegex the regular expression
     */
    public void setMatchRegex(String matchRegex) {
        this.matchRegex = matchRegex;
    }
    /**
     * @return the current regex used to validate input
     */
    public String getMatchRegex() {
        return matchRegex;
    }
    /**
     * Builds a regex that matches numerical input with optional sign and decimal places.
     * The regex permits intermediate states such as a lone {@code "-"} or a trailing {@code "."} to
     * keep typing fluid.
     * @param allowPositive whether positive (unsigned) numbers are allowed
     * @param allowNegative whether negative numbers (with leading {@code -}) are allowed
     * @param maxDigits the maximum digits before the decimal point, or {@code 0} for unlimited
     * @param maxDecimalDigits the maximum digits after the decimal point ({@code 0} disables decimals)
     * @return the regex string suitable for {@link #setMatchRegex(String)}
     */
    public static String createRegex_onlyNumerical(boolean allowPositive, boolean allowNegative, int maxDigits, int maxDecimalDigits)
    {
        // Build the sign part
        String sign;
        if (allowPositive && allowNegative) {
            sign = "-?";
        } else if (allowNegative) {
            sign = "-";
        } else {
            sign = "";
        }

        // Build the digits part — use {0,} instead of {1,} to allow mid-typing e.g. "-"
        String digits = maxDigits > 0 ? "\\d{0," + maxDigits + "}" : "\\d*";

        // Build the decimal part — digits after "." are optional to allow mid-typing e.g. "123."
        String decimal = maxDecimalDigits > 0 ? "(\\.\\d{0," + maxDecimalDigits + "})?" : "";

        // Combine into final regex
        return "^" + sign + digits + decimal + "$";
    }
    /**
     * @return a regex that rejects any input containing digit characters
     */
    public static String createRegex_noNumbers()
    {
        return "^[^\\d]+$";
    }


    /**
     * Sets the horizontal alignment of the text within the text box.
     * @param alignment the alignment (e.g. {@link Alignment#LEFT}, {@link Alignment#RIGHT})
     */
    public void setAlignment(Alignment alignment) {
        this.textLabel.setAlignment(alignment);
    }
    /*public boolean isAllowingNumbers() {
        return allowNumbers;
    }
    public boolean isAllowingDecimal() {
        return allowDecimal;
    }
    public void setAllowNegativeNumbers(boolean allowNegativeNumbers) {
        this.allowNegativeNumbers = allowNegativeNumbers;
    }
    public boolean isAllowingNegativeNumbers() {
        return allowNegativeNumbers;
    }
    public void setAllowAllChars(boolean allowAllChars) {
        this.allowAllChars = allowAllChars;
    }
    public boolean isAllowAllChars() {
        return allowAllChars;
    }
    public void setMaxDecimalChar(int maxDecimalChar) {
        this.maxDecimalChar = maxDecimalChar;
    }
    public int getMaxDecimalChar() {
        return maxDecimalChar;
    }
    public void setAllowLetters(boolean allowLetters) {
        this.allowLetters = allowLetters;
    }
    public boolean isAllowingLetters() {
        return allowLetters;
    }*/
    /**
     * Sets the color of the blinking text cursor.
     * @param cursorColor the ARGB color
     */
    public void setCursorColor(int cursorColor) {
        this.cursorColor = cursorColor;
    }
    /**
     * @return the ARGB color of the blinking text cursor
     */
    public int getCursorColor() {
        return cursorColor;
    }
    @Override
    public void setBackgroundColor(int backgroundColor) {
        this.backgroundColor = backgroundColor;
    }
    @Override
    public int getBackgroundColor() {
        return this.backgroundColor;
    }
    /**
     * Sets the background color shown when the mouse is hovering over the unfocused text box.
     * @param hoverBackgroundColor the ARGB color
     */
    public void setHoverBackgroundColor(int hoverBackgroundColor) {
        this.hoverBackgroundColor = hoverBackgroundColor;
    }
    /**
     * @return the ARGB color shown when hovering over the unfocused text box
     */
    public int getHoverBackgroundColor() {
        return hoverBackgroundColor;
    }
    /**
     * Sets the background color shown while the text box has keyboard focus.
     * @param focusedBackgroundColor the ARGB color
     */
    public void setFocusedBackgroundColor(int focusedBackgroundColor) {
        this.focusedBackgroundColor = focusedBackgroundColor;
    }
    /**
     * @return the ARGB color shown while the text box has keyboard focus
     */
    public int getFocusedBackgroundColor() {
        return focusedBackgroundColor;
    }

    /**
     * Sets a callback invoked when the user changes the text (typing, paste, delete, cut).
     * Programmatic changes via {@link #setText(String)} do <i>not</i> trigger this callback.
     * @param textChangedFromUser the consumer receiving the new text, or {@code null} to clear
     */
    public void setOnTextChanged(Consumer<String> textChangedFromUser) {
        this.textChangedFromUser = textChangedFromUser;
    }

    @Override
    public void setTextColor(int color) {
        textLabel.setTextColor(color);
    }
    @Override
    public int getTextColor() {
        return textLabel.getTextColor();
    }
    @Override
    public void setTextFontScale(float scale) {
        textLabel.setTextFontScale(scale);
    }
    @Override
    public float getTextFontScale() {
        return textLabel.getTextFontScale();
    }

    /**
     * @return the current text content of the text box
     */
    public String getText() {
        return text;
    }
    /**
     * Parses the current text as a {@code double}.
     * @return the parsed value, or {@code 0} if the text is not a valid number
     */
    public double getDouble() {
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
    /**
     * Parses the current text as an {@code int}.
     * @return the parsed value, or {@code 0} if the text is not a valid integer
     */
    public int getInt() {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
    /**
     * Parses the current text as a {@code long}.
     * @return the parsed value, or {@code 0} if the text is not a valid long
     */
    public long getLong() {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * Replaces the text content with the given string.
     * The cursor is clamped to remain within the new text bounds.
     * @param text the new text content
     * @apiNote This bypasses regex validation and does not fire the text-changed callback.
     * Any active selection is cleared, unless the text is unchanged: then cursor and selection stay, so a
     * screen that refreshes a field with the same value doesn't drop what the user just selected.
     */
    public void setText(String text) {
        if(this.text.equals(text))
            return;
        markDirty();
        this.text = text;
        currentCursorPos = Math.min(text.length(), currentCursorPos);
        selectionCursonIdxStart = -1;
        selectionCursonIdxEnd = -1;
        updateTextLabel();
    }

    @Override
    public List<GuiElement> getSerializableChildren() {
        return List.of();
    }

    @Override
    public SyncCategory getSyncCategory() { return SyncCategory.INPUT; }

    @Override
    public CompoundTag serializeState() {
        CompoundTag tag = super.serializeState();
        tag.putString("text", text);
        return tag;
    }

    @Override
    public void deserializeState(CompoundTag tag) {
        super.deserializeState(tag);
        if(tag.contains("text"))
            setText(NbtCompat.getString(tag, "text"));
    }
    /**
     * Sets the text to the given double value, rounded to at most {@link #DEFAULT_DECIMAL_PLACES}
     * decimal places with trailing zeros stripped (e.g. {@code 0.3f} shows as "0.3", {@code 5.0} as "5").
     * @param value the value
     */
    public void setText(double value) {
        setText(value, DEFAULT_DECIMAL_PLACES);
    }
    /**
     * Sets the text to the given double value, rounded half-up to at most {@code maxDecimalPlaces}
     * decimal places, with trailing zeros stripped and in plain notation (no exponent).
     * NaN and infinite values fall back to {@link String#valueOf(double)}.
     * @param value the value
     * @param maxDecimalPlaces the maximum number of decimal places to show
     */
    public void setText(double value, int maxDecimalPlaces) {
        if(Double.isNaN(value) || Double.isInfinite(value)) {
            setText(String.valueOf(value));
            return;
        }
        setText(BigDecimal.valueOf(value).setScale(maxDecimalPlaces, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString());
    }
    /**
     * Sets the text to the given double value formatted with {@link String#format} using {@link Locale#ROOT},
     * so the decimal separator is always '.'.
     * @param value the value
     * @param format the format string, e.g. {@code "%.2f"}
     */
    public void setText(double value, String format) {
        setText(String.format(Locale.ROOT, format, value));
    }
    /**
     * Sets the text to the string representation of the given int value.
     * @param value the value
     */
    public void setText(int value) {
       // setAllowNumbers(true, false);
        setText(String.valueOf(value));
    }
    /**
     * Sets the text to the string representation of the given long value.
     * @param value the value
     */
    public void setText(long value) {
        //setAllowNumbers(true, false);
        setText(String.valueOf(value));
    }
    /**
     * Sets the maximum number of characters the user can input.
     * Strings longer than this length are rejected by the regex/length validator.
     * @param maxChars the maximum length
     */
    public void setMaxChars(int maxChars) {
        this.maxChars = maxChars;
    }
    /**
     * @return the maximum number of characters the user can input
     */
    public int getMaxChars() {
        return maxChars;
    }

    @Override
    protected void renderBackground()
    {
        super.setBackgroundColor(isFocused()?focusedBackgroundColor:(isMouseOver()?hoverBackgroundColor:backgroundColor));
        super.renderBackground();

        if(isFocused()) ensureCursorVisible();

        if(selectionCursonIdxStart > -1 && selectionCursonIdxEnd > -1)
        {
            int startX = getCursorXPos(selectionCursonIdxStart) - viewScrollX;
            int endX = getCursorXPos(selectionCursonIdxEnd) - viewScrollX;
            int clipX = textLabel.getX() + textLabel.getPadding();
            int clipW = textLabel.getWidth() - 2*textLabel.getPadding();
            enableScissor(clipX, textLabel.getTop(), clipW, textLabel.getHeight());
            drawRect(startX, textLabel.getTop(), endX-startX, textLabel.getHeight(), selectionColor);
            disableScissor();
        }
    }
    @Override
    protected void render() {


        // Draw cursor
        if(isFocused())
        {
            cursorBlinkCounter++;
            if(cursorBlinkCounter >= BLINK_TICKS)
            {
                cursorBlinkCounter = 0;
                cursorVisible = !cursorVisible;
            }
            if(cursorVisible) {
                int cursorX = getCursorXPos(currentCursorPos) - viewScrollX;
                int textH = getTextHeight();
                int cy = textLabel.getTop() + (textLabel.getHeight() - textH) / 2;
                int clipX = textLabel.getX() + textLabel.getPadding();
                int clipW = textLabel.getWidth() - 2*textLabel.getPadding();
                enableScissor(clipX, textLabel.getTop(), clipW, textLabel.getHeight());
                drawRect(cursorX, cy, 1, textH, cursorColor);
                disableScissor();
            }
        }
    }

    private void ensureCursorVisible() {
        int innerW = textLabel.getWidth() - 2*textLabel.getPadding();
        if (innerW <= 0) { viewScrollX = 0; textLabel.setManualScrollOffsetX(0); return; }
        int textWidth = textLabel.getTextWidth(text);
        int cursorPixelX = textLabel.getTextWidth(text.substring(0, Math.min(currentCursorPos, text.length())));
        int margin = 2;
        if (cursorPixelX - viewScrollX < margin)
            viewScrollX = Math.max(0, cursorPixelX - margin);
        else if (cursorPixelX - viewScrollX > innerW - margin)
            viewScrollX = cursorPixelX - innerW + margin;
        int maxScroll = Math.max(0, textWidth - innerW);
        viewScrollX = Math.max(0, Math.min(maxScroll, viewScrollX));
        textLabel.setManualScrollOffsetX(viewScrollX);
    }
    private int getCursorXPos(int cursorPos)
    {
        int cursorX;
        if(cursorPos >= text.length())
            cursorX = textLabel.getTextWidth(text);
        else
            cursorX = textLabel.getTextWidth(text.substring(0, cursorPos));
        if(textLabel.getAlignment() == Alignment.RIGHT)
        {
            int textWidth = textLabel.getTextWidth(text);
            cursorX = textLabel.getWidth() - textWidth + cursorX;
        }
        else
            cursorX += textLabel.getX();
        return cursorX;
    }

    @Override
    protected void layoutChanged() {
        textLabel.setBounds(labelPadding, labelPadding, getWidth()-2*labelPadding, getHeight()-2*labelPadding);
    }

    @Override
    public boolean mouseClickedOverElement(int button)
    {
        // Capture the label's current scroll offset BEFORE focusing (which freezes it).
        int scrollOffset = textLabel.getCurrentScrollOffsetX();
        setFocused();
        textLabel.setAutoScrollEnabled(false);
        // Get cursor position
        double mouseX = getMouseX();
        int cursorPos = 0;
        if(textLabel.getAlignment() == Alignment.RIGHT)
        {
            int textWidth = textLabel.getTextWidth(text);
            mouseX -= textLabel.getWidth()-textWidth;
        }
        else
            mouseX -= textLabel.getX();
        mouseX += scrollOffset;

        for (int i = 0; i < text.length(); i++) {
            String subString = text.substring(0, i);
            int textWidth = textLabel.getTextWidth(subString);
            if (textWidth >= mouseX) {
                break;
            }
            cursorPos++;
        }

        currentCursorPos = cursorPos;
        return true;
    }

    @Override
    public void focusGained() {
        if (getRoot() != null) getRoot().getInputProvider().setTextInputFocus(this, true);
    }
    @Override
    public void focusLost() {
        if (getRoot() != null) getRoot().getInputProvider().setTextInputFocus(this, false);
        cursorVisible = false;
        viewScrollX = 0;
        textLabel.setManualScrollOffsetX(0);
        textLabel.setAutoScrollEnabled(true);
    }

    @Override
    protected void mouseClicked(int button) {
        if(!isMouseOver())
        {
            removeFocus();
        }
        else
        {
            selectionCursonIdxStart = -1;
            selectionCursonIdxEnd = -1;
        }
    }

    @Override
    protected boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if(!isFocused())
            return false;

        boolean isShiftDown = isKeyPressed(InputConstants.KEY_LEFT_SHIFT);
        boolean isControlDown = isKeyPressed(InputConstants.KEY_LEFT_CONTROL);



        switch(InputConstants.shortcutKey(keyCode, scanCode))
        {
            case InputConstants.KEY_A:
            {
                if(isControlDown) {
                    // select all
                    selectionCursonIdxStart = 0;
                    selectionCursonIdxEnd = text.length();
                    return true;
                }
                return false;
            }
            case InputConstants.KEY_C:
            {
                if(isControlDown && hasValidSelection())
                {
                    int s = Math.min(selectionCursonIdxStart, selectionCursonIdxEnd);
                    int e = Math.max(selectionCursonIdxStart, selectionCursonIdxEnd);
                    String subString = text.substring(s, e);
                    // put substring into clipboard
                    if (getRoot() != null) getRoot().getInputProvider().setClipboard(subString);
                    return true;
                }
                return false;
            }
            case InputConstants.KEY_X:
            {
                if(isControlDown && hasValidSelection())
                {
                    int s = Math.min(selectionCursonIdxStart, selectionCursonIdxEnd);
                    int e = Math.max(selectionCursonIdxStart, selectionCursonIdxEnd);
                    String subString = text.substring(s, e);
                    text = text.substring(0, s) +  text.substring(e);
                    // put substring into clipboard
                    if (getRoot() != null) getRoot().getInputProvider().setClipboard(subString);
                    selectionCursonIdxStart = -1;
                    selectionCursonIdxEnd = -1;
                    updateTextLabel();
                    emitTextChanged();
                    return true;
                }
                return false;
            }
            case InputConstants.KEY_V:
            {
                if(isControlDown)
                {
                    String clipboard = commaToPoint(getRoot() != null ? getRoot().getInputProvider().getClipboard() : "");
                    String newText = text;
                    int currentCursorPosTmp = currentCursorPos;
                    if(hasValidSelection())
                    {
                        int s = Math.min(selectionCursonIdxStart, selectionCursonIdxEnd);
                        int e = Math.max(selectionCursonIdxStart, selectionCursonIdxEnd);
                        newText = text.substring(0, s) + text.substring(e);
                        currentCursorPosTmp =  s;
                    }
                    String textToCursorTmp = newText.substring(0, currentCursorPosTmp);
                    String textAfterCursorTmp = newText.substring(currentCursorPosTmp);
                    newText = textToCursorTmp + clipboard + textAfterCursorTmp;
                    if(!strIsAllowed(newText))
                        return false;

                    boolean hasChanged = false;
                    if(hasValidSelection())
                    {
                        int s = Math.min(selectionCursonIdxStart, selectionCursonIdxEnd);
                        int e = Math.max(selectionCursonIdxStart, selectionCursonIdxEnd);
                        // overwrite the current selection
                        // remove selected text section
                        text = text.substring(0, s) + text.substring(e);
                        currentCursorPos = s;
                        selectionCursonIdxStart = -1;
                        selectionCursonIdxEnd = -1;
                        hasChanged = true;
                    }


                    // Insert text
                    if(!clipboard.isEmpty()) {
                        String textToCursor = text.substring(0, currentCursorPos);
                        String textAfterCursor = text.substring(currentCursorPos);
                        text = textToCursor + clipboard + textAfterCursor;
                        currentCursorPos += clipboard.length();
                        hasChanged = true;
                    }
                    if(hasChanged) {
                        selectionCursonIdxStart = -1;
                        selectionCursonIdxEnd = -1;
                        updateTextLabel();
                        emitTextChanged();
                        return true;
                    }
                }
                return false;
            }
            case InputConstants.KEY_BACKSPACE:
            {
                // Check if CTRL is pressed, if so, remove last word
                if(isControlDown)
                {
                    String textToCursor = text.substring(0, currentCursorPos);
                    String textAfterCursor = text.substring(currentCursorPos);
                    int lastSpace = textToCursor.length()-1;
                    // Find first char that is not a space
                    while(lastSpace > 0 && textToCursor.charAt(lastSpace) == ' ')
                    {
                        lastSpace--;
                    }
                    // Find next space
                    lastSpace = textToCursor.lastIndexOf(' ', lastSpace);
                    if(lastSpace != -1)
                    {
                        textToCursor = textToCursor.substring(0, lastSpace+1);
                        currentCursorPos = textToCursor.length();
                        text = textToCursor + textAfterCursor;
                        updateTextLabel();
                        emitTextChanged();
                        return true;
                    }
                    else
                    {
                        textToCursor = "";
                        text = textToCursor + textAfterCursor;
                        currentCursorPos = 0;
                        updateTextLabel();
                        emitTextChanged();
                        return true;
                    }
                }
                else if(hasValidSelection())
                {
                    int s = Math.min(selectionCursonIdxStart, selectionCursonIdxEnd);
                    int e = Math.max(selectionCursonIdxStart, selectionCursonIdxEnd);
                    // remove selected text section
                    text = text.substring(0, s) + text.substring(e);
                    currentCursorPos = s;
                    selectionCursonIdxStart = -1;
                    selectionCursonIdxEnd = -1;
                    updateTextLabel();
                    emitTextChanged();
                    return true;
                }
                else
                {
                    String textToCursor = text.substring(0, currentCursorPos);
                    String textAfterCursor = text.substring(currentCursorPos);
                    if(!textToCursor.isEmpty())
                    {
                        textToCursor = textToCursor.substring(0, textToCursor.length() - 1);
                        currentCursorPos = textToCursor.length();
                        text = textToCursor + textAfterCursor;
                        updateTextLabel();
                        emitTextChanged();
                        return true;
                    }
                }
                return false;
            }
            case InputConstants.KEY_DELETE:
            {
                // Check if CTRL is pressed, if so, remove next word
                if(isControlDown)
                {
                    String textToCursor = text.substring(0, currentCursorPos);
                    String textAfterCursor = text.substring(currentCursorPos);
                    int nextSpace = 0;
                    // Find first char that is not a space
                    while(nextSpace < textAfterCursor.length() && textAfterCursor.charAt(nextSpace) == ' ')
                    {
                        nextSpace++;
                    }
                    // Find next space
                    nextSpace = textAfterCursor.indexOf(' ', nextSpace);

                    if(nextSpace != -1)
                    {
                        textAfterCursor = textAfterCursor.substring(nextSpace);
                        text = textToCursor + textAfterCursor;
                        updateTextLabel();
                        emitTextChanged();
                        return true;
                    }
                    else
                    {
                        textAfterCursor = "";
                        text = textToCursor + textAfterCursor;
                        updateTextLabel();
                        emitTextChanged();
                        return true;
                    }
                }
                else if(hasValidSelection())
                {
                    int s = Math.min(selectionCursonIdxStart, selectionCursonIdxEnd);
                    int e = Math.max(selectionCursonIdxStart, selectionCursonIdxEnd);
                    // remove selected text section
                    String newText = text.substring(0, s) + text.substring(e);
                    text = newText;
                    currentCursorPos = s;
                    selectionCursonIdxStart = -1;
                    selectionCursonIdxEnd = -1;
                    updateTextLabel();
                    emitTextChanged();
                    return true;
                }
                else
                {
                    String textToCursor = text.substring(0, currentCursorPos);
                    String textAfterCursor = text.substring(currentCursorPos);
                    if(!textAfterCursor.isEmpty())
                    {
                        textAfterCursor = textAfterCursor.substring(1);
                        text = textToCursor + textAfterCursor;
                        updateTextLabel();
                        emitTextChanged();
                        return true;
                    }
                }
                return false;
            }
            case InputConstants.KEY_LEFT:
            {
                if(currentCursorPos > 0)
                {
                    if(isControlDown && !isShiftDown)
                    {
                        String textToCursor = text.substring(0, currentCursorPos);
                        int lastSpace = textToCursor.length()-1;
                        // Find first char that is not a space
                        while(lastSpace > 0 && textToCursor.charAt(lastSpace) == ' ')
                        {
                            lastSpace--;
                        }
                        // Find next space
                        lastSpace = textToCursor.lastIndexOf(' ', lastSpace);


                        if(lastSpace != -1)
                        {
                            currentCursorPos = lastSpace+1;
                        }
                        else
                        {
                            currentCursorPos = 0;
                        }
                        selectionCursonIdxStart = -1;
                        selectionCursonIdxEnd = -1;
                    }
                    else if(isShiftDown && !isControlDown)
                    {
                        if(selectionCursonIdxEnd == -1)
                        {
                            selectionCursonIdxEnd =  currentCursorPos;
                        }
                        currentCursorPos--;
                        selectionCursonIdxStart = currentCursorPos;
                    }
                    else if(isShiftDown)
                    {
                        if(selectionCursonIdxEnd == -1)
                        {
                            selectionCursonIdxEnd =  currentCursorPos;
                        }
                        String textToCursor = text.substring(0, currentCursorPos);
                        int lastSpace = textToCursor.length()-1;
                        // Find first char that is not a space
                        while(lastSpace > 0 && textToCursor.charAt(lastSpace) == ' ')
                        {
                            lastSpace--;
                        }
                        // Find next space
                        lastSpace = textToCursor.lastIndexOf(' ', lastSpace);


                        if(lastSpace != -1)
                        {
                            currentCursorPos = lastSpace+1;
                        }
                        else
                        {
                            currentCursorPos = 0;
                        }
                        selectionCursonIdxStart = currentCursorPos;
                    }
                    else {
                        selectionCursonIdxStart = -1;
                        selectionCursonIdxEnd = -1;
                        currentCursorPos--;
                    }
                }
                return true;
            }
            case InputConstants.KEY_RIGHT:
            {
                if(currentCursorPos < text.length())
                {
                    if(isControlDown && !isShiftDown)
                    {
                        String textAfterCursor = text.substring(currentCursorPos);
                        int nextSpace = 0;
                        // Find first char that is not a space
                        while(nextSpace < textAfterCursor.length() && textAfterCursor.charAt(nextSpace) == ' ')
                        {
                            nextSpace++;
                        }
                        // Find next space
                        nextSpace = textAfterCursor.indexOf(' ', nextSpace);

                        if(nextSpace != -1)
                        {
                            currentCursorPos += nextSpace;
                        }
                        else
                        {
                            currentCursorPos = text.length();
                        }
                        selectionCursonIdxStart = -1;
                        selectionCursonIdxEnd = -1;
                    }
                    else if(isShiftDown && !isControlDown)
                    {
                        if(selectionCursonIdxStart == -1)
                        {
                            selectionCursonIdxStart =  currentCursorPos;
                        }
                        currentCursorPos++;
                        selectionCursonIdxEnd = Math.min(currentCursorPos, text.length());
                    }
                    else if(isShiftDown)
                    {
                        String textAfterCursor = text.substring(currentCursorPos);
                        int nextSpace = 0;
                        // Find first char that is not a space
                        while(nextSpace < textAfterCursor.length() && textAfterCursor.charAt(nextSpace) == ' ')
                        {
                            nextSpace++;
                        }
                        // Find next space
                        nextSpace = textAfterCursor.indexOf(' ', nextSpace);
                        if(selectionCursonIdxStart == -1)
                        {
                            selectionCursonIdxStart =  currentCursorPos;
                        }
                        if(nextSpace != -1)
                        {
                            currentCursorPos += nextSpace;
                        }
                        else
                        {
                            currentCursorPos = text.length();
                        }
                        selectionCursonIdxEnd = Math.min(currentCursorPos, text.length());
                    }
                    else {
                        selectionCursonIdxStart = -1;
                        selectionCursonIdxEnd = -1;
                        currentCursorPos++;
                    }
                }
                return true;
            }
            case InputConstants.KEY_ENTER:
            case InputConstants.KEY_KP_ENTER:
            case InputConstants.KEY_ESCAPE:
            {
                selectionCursonIdxEnd = -1;
                selectionCursonIdxStart = -1;
                removeFocus();
                return true;
            }
        }

        return true;
    }

    @Override
    protected boolean charTyped(char codePoint, int modifiers) {
        if(!isFocused())
            return false;

        if(codePoint == ',' && isDecimalRule())
            codePoint = '.';
        if(canConsume(codePoint))
        {
            if(hasValidSelection())
            {
                int s = Math.min(selectionCursonIdxStart, selectionCursonIdxEnd);
                int e = Math.max(selectionCursonIdxStart, selectionCursonIdxEnd);
                // remove selected text section
                text = text.substring(0, s) + text.substring(e);
                currentCursorPos = s;
                selectionCursonIdxStart = -1;
                selectionCursonIdxEnd = -1;
                //updateTextLabel();
                //emitTextChanged();
            }

            //if(text.length() >= maxChars)
            //    return false;
            // Insert character at cursor position
            text = text.substring(0, currentCursorPos) + codePoint + text.substring(currentCursorPos);
            currentCursorPos++;
            currentCursorPos = Math.min(currentCursorPos, text.length());
            updateTextLabel();
            emitTextChanged();
            return true;
        }
        return false;
    }
    /** A rule that takes decimal numbers but no letters and no comma. */
    private boolean isDecimalRule() {
        return ("1.5".matches(matchRegex) || "-1.5".matches(matchRegex))
                && !"1,5".matches(matchRegex) && !"a".matches(matchRegex);
    }
    /** In a decimal box a comma means the decimal point. */
    private String commaToPoint(String input) {
        return isDecimalRule() ? input.replace(',', '.') : input;
    }
    private boolean hasValidSelection() {
        if (selectionCursonIdxStart < 0 || selectionCursonIdxEnd < 0) return false;
        int len = text.length();
        return selectionCursonIdxStart <= len && selectionCursonIdxEnd <= len;
    }
    private void updateTextLabel()
    {
        textLabel.setText(text);
    }
    private void emitTextChanged()
    {
        if(textChangedFromUser != null)
            textChangedFromUser.accept(getText());
    }

    private boolean strIsAllowed(String str)
    {
        if(str.length() > maxChars)
            return false;
        return str.matches(matchRegex);
    }
    private boolean canConsume(char codePoint)
    {
        // MU-188: typing over a selection replaces it, so check the text as it will be after the replacement
        String base = text;
        int pos = currentCursorPos;
        if(hasValidSelection())
        {
            int s = Math.min(selectionCursonIdxStart, selectionCursonIdxEnd);
            int e = Math.max(selectionCursonIdxStart, selectionCursonIdxEnd);
            base = text.substring(0, s) + text.substring(e);
            pos = s;
        }
        String newText = base.substring(0, pos) + codePoint + base.substring(pos);
        return strIsAllowed(newText);

       /* if(text.length() >= maxChars)
            return false;
        if(allowAllChars)
            return true;
        if(allowLetters && Character.isLetter(codePoint)) {
            return true; // Allow letters
        }

        if(allowNumbers)
        {
            if(!allowDecimal && codePoint == '.')
                return false; // Disallow decimal point if not allowed
            if((!allowNegativeNumbers || currentCursorPos > 0) && codePoint == '-')
                return false; // Disallow negative sign if not allowed
            //boolean isDigit = Character.isDigit(codePoint);
            String newStr = text.substring(0, currentCursorPos) + codePoint + text.substring(currentCursorPos);
            int decimalIndex = newStr.indexOf('.');
            //String leftPart = newStr;
            String rightPart = "";
            if(decimalIndex != -1)
            {
                //leftPart = newStr.substring(0, decimalIndex);
                rightPart = newStr.substring(decimalIndex + 1);
            }

            // Check if the right part has more than maxDecimalChar digits
            if(rightPart.length() > maxDecimalChar)
                return false; // Disallow more than maxDecimalChar digits in the right part

            boolean isDigit = Character.isDigit(codePoint);
            if(isDigit)
            {
                if(rightPart.indexOf('.') != -1)
                    return false; // Disallow multiple decimal points

                return true; // Allow digits
            }

            else if(allowDecimal && codePoint == '.')
            {
                // Allow decimal point only if it is at the position of the cursor
                return text.indexOf('.') == -1;
            }
            else if(allowNegativeNumbers && codePoint == '-' && currentCursorPos == 0)
            {
                return text.indexOf('-') == -1; // Allow negative sign only at the beginning and only once
            }
        }
        return false; // Disallow all other characters*/
    }
}
