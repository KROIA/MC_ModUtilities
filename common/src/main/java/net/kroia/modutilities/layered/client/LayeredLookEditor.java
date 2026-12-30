package net.kroia.modutilities.layered.client;

import net.kroia.modutilities.gui.elements.Button;
import net.kroia.modutilities.gui.elements.CheckBox;
import net.kroia.modutilities.gui.elements.EmptyButton;
import net.kroia.modutilities.gui.elements.ItemSelectionView;
import net.kroia.modutilities.gui.elements.Frame;
import net.kroia.modutilities.gui.elements.TabElement;
import net.kroia.modutilities.gui.elements.TextBox;
import net.kroia.modutilities.gui.elements.base.GuiElement;
import net.kroia.modutilities.layered.ItemLayer;
import net.kroia.modutilities.layered.LayeredLook;
import net.kroia.modutilities.layered.LayeredLookRegistry;
import net.kroia.modutilities.layered.LayeredLookRegistry.Symbol;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Editor widget for a {@link LayeredLook}: preview of the base item, a layer list (add, remove, move up/down,
 * at most {@link LayeredLook#MAX_LAYERS}), a symbol grid for the selected layer, tint swatches plus a hex field,
 * an optional card colour strip
 * and OK/Cancel in the last row. An optional extra tab supplied by the caller is shown next to the layer tab;
 * OK/Cancel stay visible on both tabs, unless the extra tab finishes the editor itself (see {@link ExtraTab}).
 * A button switches the symbol grid to an item picker, so a layer can show a game item instead of a symbol
 * (see {@link ItemLayer}). The preview draws the same canvas box as the renderer (faint outline).
 * Every control has a hover tooltip (lang keys {@code gui.modutilities.layered.*}).
 *
 * <p>Fixed size: {@link #WIDTH} x {@link #HEIGHT} (plus the tab bar when an extra tab is given, see
 * {@link #getPreferredHeight()}). Use {@link LayeredLookEditorScreen} to show it as a screen.
 */
public class LayeredLookEditor extends GuiElement {
    /** Width of the editor in pixels. */
    public static final int WIDTH = 300;
    /** Height of the layer tab in pixels. */
    public static final int HEIGHT = 170;
    private static final int TAB_BAR = 20;
    /** Extra height of the card colour strip, present only with {@code showCardTint}. With the tab bar the editor
     *  is then 240 px high, the smallest screen height Minecraft scales to: do not grow it. */
    private static final int CARD_ROW = 50;

    /**
     * Caller supplied tab.
     *
     * @param title     tab title
     * @param content   tab content, sized to the area above OK/Cancel (full tab height with {@code ownFinish})
     * @param ownFinish true if the tab has its own button that finishes the editor: OK/Cancel then stay on the
     *                  layer tab only and the content gets the full height
     */
    public record ExtraTab(String title, GuiElement content, boolean ownFinish) {
        /** A tab without its own finishing button: OK/Cancel stay visible on it. */
        public ExtraTab(String title, GuiElement content) {
            this(title, content, false);
        }
    }

    private static final int[] PALETTE = {
            0xFFFFFFFF, 0xFFD0D0D0, 0xFF808080, 0xFF303030, 0xFFE03030, 0xFFE07020, 0xFFE0D020, 0xFF80D020,
            0xFF20A020, 0xFF20C0A0, 0xFF20A0E0, 0xFF2040E0, 0xFF8020E0, 0xFFE020C0, 0xFFE08090, 0xFF804020};

    /** @return a copy of the 16 colours of the tint swatches (ARGB) */
    public static int[] palette() {
        return PALETTE.clone();
    }

    private final Item baseItem;
    private final List<Symbol> symbols;
    private final List<ItemLayer> layers = new ArrayList<>();
    private int selected = 0;
    private final boolean hasExtra;
    private final boolean showCardTint;
    private int cardTint;
    private TextBox cardHexBox;

    private final Frame mainPanel;
    private final Preview preview = new Preview();
    private final List<Cell> rows = new ArrayList<>();
    private final Button addButton, removeButton, upButton, downButton;
    private final SymbolGrid grid;
    private final ItemSelectionView itemPicker;
    private final Button modeButton;
    private boolean itemMode = false;
    private final TextBox hexBox = new TextBox(COL_B, 128, 56);
    private final Cell hexSwatch;
    private final CheckBox smallBox;
    private final List<Cell> slotButtons = new ArrayList<>();
    /** Rotation controls (3 axes x [-, label, +] plus reset), visible only for 3D item layers. */
    private final List<Cell> rotCells = new ArrayList<>();
    private static final String[] AXES = {"X", "Y", "Z"};
    /** Rotation step of the +/- buttons in degrees. */
    private static final int ROT_STEP = 15;
    /** Left edge of the right column (symbols, colours, tint, buttons). */
    private static final int COL_B = 106;
    /** Width of the right column. */
    private static final int COL_B_W = WIDTH - COL_B - 6;

    /**
     * Creates the editor with the card colour strip.
     *
     * @param baseItem base item to preview; should be registered with {@link LayeredLookRegistry#registerBase}
     * @param initial  layers to start with (copied)
     * @param symbols  symbols the user can choose from, e.g. {@link LayeredLookRegistry#symbols(String)}
     * @param extra    optional extra tab, or {@code null}
     * @param onOk     called with the edited look when OK is pressed
     * @param onCancel called when Cancel is pressed
     */
    public LayeredLookEditor(Item baseItem, LayeredLook initial, List<Symbol> symbols, @Nullable ExtraTab extra,
                             Consumer<LayeredLook> onOk, Runnable onCancel) {
        this(baseItem, initial, symbols, extra, true, onOk, onCancel);
    }

    /**
     * Creates the editor with or without the card colour strip.
     *
     * @param baseItem     base item to preview; should be registered with {@link LayeredLookRegistry#registerBase}
     * @param initial      look to start with (layers copied, card tint kept)
     * @param symbols      symbols the user can choose from, e.g. {@link LayeredLookRegistry#symbols(java.util.Collection)}
     * @param extra        optional extra tab, or {@code null}
     * @param showCardTint true to let the user edit {@link LayeredLook#cardTint()} (adds {@link #CARD_ROW} px of height);
     *                     false keeps the tint of {@code initial} unchanged
     * @param onOk         called with the edited look when OK is pressed
     * @param onCancel     called when Cancel is pressed
     */
    public LayeredLookEditor(Item baseItem, LayeredLook initial, List<Symbol> symbols, @Nullable ExtraTab extra,
                             boolean showCardTint, Consumer<LayeredLook> onOk, Runnable onCancel) {
        this.showCardTint = showCardTint;
        this.cardTint = initial.cardTint();
        mainPanel = new Frame(0, 0, WIDTH, HEIGHT + (showCardTint ? CARD_ROW : 0));
        this.baseItem = baseItem;
        this.symbols = symbols;
        this.hasExtra = extra != null;
        layers.addAll(initial.layers());
        if (layers.isEmpty()) layers.add(new ItemLayer("", 0xFFFFFFFF));

        mainPanel.setEnableBackground(false);
        mainPanel.setEnableOutline(false);
        preview.setBounds(6, 6, 48, 48);
        mainPanel.addChild(preview);

        for (int i = 0; i < LayeredLook.MAX_LAYERS; i++) {
            final int idx = i;
            Cell row = new Cell(c -> paintRow(c, idx), () -> select(idx), () -> rowTip(idx));
            row.setBounds(6, 60 + i * 15, 94, 14);
            rows.add(row);
            mainPanel.addChild(row);
        }
        addButton = mkButton("+", 6, 122, "add", this::addLayer);
        removeButton = mkButton("-", 28, 122, "remove", this::removeLayer);
        upButton = mkButton("\u2191", 50, 122, "up", () -> moveLayer(-1));
        downButton = mkButton("\u2193", 72, 122, "down", () -> moveLayer(1));

        grid = new SymbolGrid(symbols, this::pickSymbol, () -> layers.get(selected).symbol());
        grid.setBounds(COL_B, 8, COL_B_W, 80);
        grid.setHoverTooltipSupplier(grid::tooltip);
        mainPanel.addChild(grid);

        itemPicker = new ItemSelectionView(this::pickItem);
        itemPicker.setBounds(COL_B, 8, COL_B_W, 80);
        itemPicker.setEnabled(false);
        mainPanel.addChild(itemPicker);

        SwatchRow swatches = new SwatchRow(PALETTE, this::pickTint);
        swatches.setBounds(COL_B, 92, COL_B_W, 30);
        swatches.setHoverTooltipSupplier(() -> tip("swatch"));
        mainPanel.addChild(swatches);

        hexBox.setMaxChars(7); // "#RRGGBB": 56 px is wide enough for all 7 characters
        hexBox.setMatchRegex("#?[0-9a-fA-F]{0,6}");
        hexBox.setOnTextChanged(this::hexTyped);
        hexBox.setHoverTooltipSupplier(() -> tip("hex"));
        mainPanel.addChild(hexBox);
        hexSwatch = new Cell(c -> {
            c.drawRect(0, 0, c.getWidth(), c.getHeight(), 0xFF000000);
            c.drawRect(1, 1, c.getWidth() - 2, c.getHeight() - 2, layers.get(selected).tint() | 0xFF000000);
        }, null, () -> tip("tint_preview"));
        hexSwatch.setBounds(COL_B + 62, 128, 15, 15); // same height and row as the hex box
        mainPanel.addChild(hexSwatch);

        modeButton = new Button("", () -> { itemMode = !itemMode; refresh(); });
        modeButton.setBounds(COL_B + 84, 128, COL_B_W - 84, 15);
        modeButton.setHoverTooltipSupplier(() -> tip("mode"));
        mainPanel.addChild(modeButton);

        if (showCardTint) {
            Cell label = new Cell(c -> c.drawText(Component.translatable("gui.modutilities.layered.card_tint").getString(), 0, 12, 0xFFFFFFFF),
                    null, () -> tip("card_tint"));
            // "Card colour" is wider in some languages (German): the swatches move right to make room for it
            int swatchX = Math.max(70, 6 + Minecraft.getInstance().font.width(
                    Component.translatable("gui.modutilities.layered.card_tint").getString()) + 6);
            label.setBounds(6, HEIGHT, swatchX - 8, 30);
            mainPanel.addChild(label);
            SwatchRow cardSwatches = new SwatchRow(PALETTE, this::pickCardTint);
            cardSwatches.setBounds(swatchX, HEIGHT, 8 * 17 - 3, 30);
            cardSwatches.setHoverTooltipSupplier(() -> tip("card_tint"));
            mainPanel.addChild(cardSwatches);
            cardHexBox = new TextBox(swatchX + 140, HEIGHT, 56);
            cardHexBox.setMaxChars(7);
            cardHexBox.setMatchRegex("#?[0-9a-fA-F]{0,6}");
            cardHexBox.setOnTextChanged(this::cardHexTyped);
            cardHexBox.setHoverTooltipSupplier(() -> tip("card_tint"));
            mainPanel.addChild(cardHexBox);
            Cell cardPreview = new Cell(c -> {
                c.drawRect(0, 0, c.getWidth(), c.getHeight(), 0xFF000000);
                c.drawRect(1, 1, c.getWidth() - 2, c.getHeight() - 2, cardTint | 0xFF000000);
            }, null, () -> tip("card_tint"));
            cardPreview.setBounds(swatchX + 200, HEIGHT, 15, 15);
            mainPanel.addChild(cardPreview);
        }

        // small variant: checkbox + 3x3 position buttons right of the preview
        for (int slot = 0; slot < 9; slot++) {
            final int dx = slot % 3 - 1, dy = slot / 3 - 1;
            Cell c = new Cell(cell -> paintSlotButton(cell, dx, dy), () -> moveSmall(dx, dy), () -> tip("slot"));
            c.setBounds(60 + (slot % 3) * 11, 6 + (slot / 3) * 11, 10, 10);
            slotButtons.add(c);
            mainPanel.addChild(c);
        }
        smallBox = new CheckBox(58, 41, 42, 12, Component.translatable("gui.modutilities.layered.small").getString(),
                this::setSmall);
        smallBox.setHoverTooltipSupplier(() -> tip("small"));
        mainPanel.addChild(smallBox);

        // rotation of 3D item layers: per axis [-] label [+], below it a reset button, under the layer buttons
        for (int a = 0; a < 3; a++) {
            final int axis = a;
            int x = 6 + a * 32;
            rotCells.add(addRot(new Cell(c -> paintRotButton(c, "-"), () -> rotate(axis, -ROT_STEP), () -> tip("rot_minus")), x, 144, 9));
            rotCells.add(addRot(new Cell(c -> paintRotLabel(c, axis), null, () -> rotTip(axis)), x + 10, 144, 11));
            rotCells.add(addRot(new Cell(c -> paintRotButton(c, "+"), () -> rotate(axis, ROT_STEP), () -> tip("rot_plus")), x + 22, 144, 9));
        }
        rotCells.add(addRot(new Cell(c -> paintRotButton(c, Component.translatable("gui.modutilities.layered.rot_reset").getString()),
                () -> setRotation(0, 0, 0), () -> tip("rot_reset")), 6, 157, 94));

        boolean ownFinish = hasExtra && extra.ownFinish();
        if (hasExtra) {
            TabElement tabs = new TabElement();
            tabs.addTab(Component.translatable("gui.modutilities.layered.tab_layers").getString(), mainPanel);
            // unless the tab finishes on its own, the wrapper keeps the caller's content above the OK/Cancel row
            Frame extraPanel = new Frame() {
                @Override protected void layoutChanged() {
                    extra.content().setBounds(0, 0, getWidth(), buttonRowY(showCardTint) - 2);
                }
            };
            extraPanel.setEnableBackground(false);
            extraPanel.setEnableOutline(false);
            if (!ownFinish) extraPanel.addChild(extra.content());
            tabs.addTab(extra.title(), ownFinish ? extra.content() : extraPanel);
            addChild(tabs);
        } else {
            addChild(mainPanel);
        }
        // OK/Cancel belong to the editor (added last: drawn above the tab area), or to the layer tab with ownFinish
        GuiElement buttonParent = ownFinish ? mainPanel : this;
        int btnX = COL_B + (COL_B_W - 166) / 2;
        int btnY = (hasExtra && !ownFinish ? TAB_BAR : 0) + buttonRowY(showCardTint);
        footerButton(buttonParent, Component.translatable("gui.modutilities.ok").getString(), btnX, btnY, 90, "ok",
                () -> onOk.accept(currentLook()));
        footerButton(buttonParent, Component.translatable("gui.modutilities.cancel").getString(), btnX + 96, btnY, 70, "cancel", onCancel);
        setEnableBackground(false);
        setEnableOutline(false);
        setSize(WIDTH, getPreferredHeight());
        refresh();
    }

    /**
     * @param showCardTint true if the card colour strip (30 px, at y = {@link #HEIGHT}) is shown
     * @return y of the OK/Cancel row, counted from the top of the tab content: the last row, below the strip if there is one
     */
    public static int buttonRowY(boolean showCardTint) {
        return showCardTint ? HEIGHT + 31 : HEIGHT - 22;
    }

    /** @return the height this editor needs: {@link #HEIGHT}, plus the tab bar if an extra tab exists */
    public int getPreferredHeight() {
        return HEIGHT + (showCardTint ? CARD_ROW : 0) + (hasExtra ? TAB_BAR : 0);
    }

    /** @return the look as currently edited (layers without a symbol are dropped) */
    public LayeredLook currentLook() {
        List<ItemLayer> out = new ArrayList<>();
        for (ItemLayer l : layers) if (!l.isEmpty()) out.add(l);
        return new LayeredLook(out, cardTint);
    }

    // ---- editing actions ----

    private void select(int idx) {
        if (idx < layers.size()) {
            selected = idx;
            itemMode = !layers.get(idx).item().isEmpty(); // default to the mode matching the layer; the toggle still switches freely
            refresh();
        }
    }

    private void addLayer() {
        if (layers.size() >= LayeredLook.MAX_LAYERS) return;
        layers.add(new ItemLayer("", 0xFFFFFFFF));
        selected = layers.size() - 1;
        refresh();
    }

    private void removeLayer() {
        if (layers.size() <= 1) { layers.set(0, new ItemLayer("", 0xFFFFFFFF)); refresh(); return; }
        layers.remove(selected);
        selected = Math.min(selected, layers.size() - 1);
        refresh();
    }

    private void moveLayer(int dir) {
        int to = selected + dir;
        if (to < 0 || to >= layers.size()) return;
        ItemLayer l = layers.remove(selected);
        layers.add(to, l);
        selected = to;
        refresh();
    }

    private void pickSymbol(Symbol s) {
        layers.set(selected, layers.get(selected).withSymbol(s.id()));
        refresh();
    }

    private void pickItem(ItemStack s) {
        if (s.isEmpty()) return;
        layers.set(selected, layers.get(selected).withItem(BuiltInRegistries.ITEM.getKey(s.getItem()).toString()));
        refresh();
    }

    private void pickTint(int argb) {
        layers.set(selected, layers.get(selected).withTint(argb | 0xFF000000));
        refresh();
    }

    private void pickCardTint(int argb) {
        cardTint = argb | 0xFF000000;
        refresh();
    }

    private void cardHexTyped(String text) {
        String h = text.startsWith("#") ? text.substring(1) : text;
        if (h.length() != 6) return;
        cardTint = 0xFF000000 | Integer.parseInt(h, 16);
        updatePreview();
    }

    private void hexTyped(String text) {
        String h = text.startsWith("#") ? text.substring(1) : text;
        if (h.length() != 6) return; // incomplete: keep the tint until the code is complete
        layers.set(selected, layers.get(selected).withTint(0xFF000000 | Integer.parseInt(h, 16)));
        updatePreview(); // do not rewrite the hex box while the user types
    }

    private void setSmall(boolean small) {
        layers.set(selected, layers.get(selected).withSmall(small));
        refresh();
    }

    /** @return true if the layer is a game item with a 3D model, the only layers that can be rotated */
    private static boolean rotatable(ItemLayer l) {
        Item i = l.itemOrNull();
        return i != null && LayeredItemRenderer.isGui3d(i);
    }

    private Cell addRot(Cell c, int x, int y, int w) {
        c.setBounds(x, y, w, 11);
        mainPanel.addChild(c);
        return c;
    }

    /** Adds {@code delta} degrees to one axis (0 = x, 1 = y, 2 = z) of the selected layer; wraps at 360. */
    private void rotate(int axis, int delta) {
        ItemLayer l = layers.get(selected);
        setRotation(l.rx() + (axis == 0 ? delta : 0), l.ry() + (axis == 1 ? delta : 0), l.rz() + (axis == 2 ? delta : 0));
    }

    private void setRotation(int x, int y, int z) {
        layers.set(selected, layers.get(selected).withRotation(x, y, z));
        updatePreview();
    }

    private int angle(int axis) {
        ItemLayer l = layers.get(selected);
        return axis == 0 ? l.rx() : axis == 1 ? l.ry() : l.rz();
    }

    private String rotTip(int axis) {
        return AXES[axis] + ": " + angle(axis) + "\u00B0";
    }

    private void paintRotButton(Cell c, String text) {
        c.drawRect(0, 0, c.getWidth(), c.getHeight(), c.isMouseOver() ? 0xFF666666 : 0xFF444444);
        c.drawText(text, (c.getWidth() - Minecraft.getInstance().font.width(text)) / 2, 2, 0xFFFFFFFF);
    }

    private void paintRotLabel(Cell c, int axis) {
        boolean turned = angle(axis) != 0;
        c.drawRect(0, 0, c.getWidth(), c.getHeight(), 0xFF2A2A2A);
        c.drawText(AXES[axis], (c.getWidth() - 6) / 2, 2, turned ? 0xFFFFD060 : 0xFFAAAAAA);
    }

    private void moveSmall(int dx, int dy) {
        ItemLayer l = layers.get(selected);
        if (l.small()) layers.set(selected, l.withSlot(ItemLayer.moveSlot(l.slot(), dx, dy)));
        refresh();
    }

    /** Draws a position button: frame, an arrow towards (dx, dy) or a dot for the center; greyed while not small. */
    private void paintSlotButton(Cell c, int dx, int dy) {
        boolean on = layers.get(selected).small();
        int bg = !on ? 0xFF2A2A2A : (c.isMouseOver() ? 0xFF666666 : 0xFF444444);
        int fg = on ? 0xFFFFFFFF : 0xFF666666;
        int w = c.getWidth(), h = c.getHeight();
        c.drawRect(0, 0, w, h, bg);
        int cx = w / 2, cy = h / 2;
        if (dx == 0 && dy == 0) { c.drawRect(cx - 1, cy - 1, 2, 2, fg); return; }
        // arrow: shaft from the middle towards the direction, head of two pixels either side of the tip
        int tx = cx + dx * 3, ty = cy + dy * 3;
        for (int k = -2; k <= 3; k++) c.drawRect(cx + dx * k, cy + dy * k, 1, 1, fg);
        if (dx != 0 && dy != 0) { // diagonal: the shaft is the diagonal, head = two pixels along the axes
            c.drawRect(tx - dx * 2, ty, 1, 1, fg); c.drawRect(tx - dx, ty, 1, 1, fg);
            c.drawRect(tx, ty - dy * 2, 1, 1, fg); c.drawRect(tx, ty - dy, 1, 1, fg);
        } else if (dx != 0) {
            c.drawRect(tx - dx, ty - 1, 1, 1, fg); c.drawRect(tx - dx, ty + 1, 1, 1, fg);
        } else {
            c.drawRect(tx - 1, ty - dy, 1, 1, fg); c.drawRect(tx + 1, ty - dy, 1, 1, fg);
        }
    }

    /** Syncs preview, buttons and hex field with the model. */
    private void refresh() {
        for (int i = 0; i < rows.size(); i++) rows.get(i).setEnabled(i < layers.size());
        addButton.setEnabled(layers.size() < LayeredLook.MAX_LAYERS);
        upButton.setEnabled(selected > 0);
        downButton.setEnabled(selected < layers.size() - 1);
        grid.setEnabled(!itemMode);
        itemPicker.setEnabled(itemMode);
        modeButton.setText(Component.translatable("gui.modutilities.layered." + (itemMode ? "mode_symbols" : "mode_items")).getString());
        smallBox.setChecked(layers.get(selected).small());
        for (Cell c : slotButtons) c.setEnabled(layers.get(selected).small());
        boolean rot = rotatable(layers.get(selected));
        for (Cell c : rotCells) c.setEnabled(rot);
        hexBox.setText(String.format("#%06X", layers.get(selected).tint() & 0xFFFFFF));
        if (cardHexBox != null) cardHexBox.setText(String.format("#%06X", cardTint & 0xFFFFFF));
        updatePreview();
    }

    private void updatePreview() {
        ItemStack stack = new ItemStack(baseItem);
        LayeredLookRegistry.setLook(stack, currentLook());
        preview.stack = stack;
        LayeredLookRegistry.BaseItem base = LayeredLookRegistry.getBase(baseItem);
        if (base != null) preview.canvas = LayeredItemRenderer.canvas(base);
    }

    // ---- widgets ----

    private Button mkButton(String text, int x, int y, String tipKey, Runnable action) {
        Button b = new Button(text);
        b.setBounds(x, y, 20, 18);
        b.setOnFallingEdge(action);
        b.setHoverTooltipSupplier(() -> tip(tipKey));
        mainPanel.addChild(b);
        return b;
    }

    private void footerButton(GuiElement parent, String text, int x, int y, int w, String tipKey, Runnable action) {
        Button b = new Button(text);
        b.setBounds(x, y, w, 18);
        b.setOnFallingEdge(action);
        b.setHoverTooltipSupplier(() -> tip(tipKey));
        parent.addChild(b);
    }

    private static String tip(String key) {
        return Component.translatable("gui.modutilities.layered." + key + ".tooltip").getString();
    }

    /** Row tooltip: the full layer name (the row text is ellipsized) above the usual hint. */
    private String rowTip(int idx) {
        if (idx >= layers.size()) return tip("layer_row");
        ItemLayer l = layers.get(idx);
        String shown = l.item().isEmpty() ? l.symbol() : l.item();
        return shown.isEmpty() ? tip("layer_row") : shown + "\n" + tip("layer_row");
    }

    private void paintRow(Cell c, int idx) {
        if (idx >= layers.size()) return;
        ItemLayer l = layers.get(idx);
        int bg = idx == selected ? 0xFF5577AA : (c.isMouseOver() ? 0xFF666666 : 0xFF444444);
        c.drawRect(0, 0, c.getWidth(), c.getHeight(), bg);
        String shown = l.item().isEmpty() ? l.symbol() : l.item();
        String name = shown.isEmpty() ? Component.translatable("gui.modutilities.layered.empty").getString()
                : shown.substring(shown.indexOf(':') + 1);
        String full = (idx + 1) + ": " + name;
        var font = Minecraft.getInstance().font;
        int maxW = c.getWidth() - 6 - (l.item().isEmpty() ? 12 : 0); // leave room for the tint swatch of symbol layers
        String shownText = full;
        if (font.width(full) > maxW) shownText = font.plainSubstrByWidth(full, maxW - font.width("...")) + "...";
        c.drawText(shownText, 3, 3, 0xFFFFFFFF);
        if (l.item().isEmpty()) c.drawRect(c.getWidth() - 12, 3, 8, 8, l.tint() | 0xFF000000);
    }

    /** Large preview of the edited stack (3x item scale) with a faint outline of the layer canvas. */
    private static final class Preview extends GuiElement {
        ItemStack stack = ItemStack.EMPTY;
        float[] canvas = {0, 0, 1, 1};
        Preview() { setHoverTooltipSupplier(() -> tip("preview")); }
        @Override protected void render() {
            var g = getGraphics();
            g.pushPose();
            g.translate(0, 0, 0);
            g.scale(3, 3, 1);
            drawItem(stack, 0, 0);
            g.popPose();
            int w = getWidth(), h = getHeight();
            drawFrame((int) (canvas[0] * w), (int) (canvas[1] * h), (int) ((canvas[2] - canvas[0]) * w),
                    (int) ((canvas[3] - canvas[1]) * h), 0x40FFFFFF, 1);
        }
        @Override protected void layoutChanged() {}
    }

    /** Small clickable, self painting cell. */
    private static final class Cell extends EmptyButton {
        private final Consumer<Cell> painter;
        Cell(Consumer<Cell> painter, @Nullable Runnable onClick, Supplier<String> tooltip) {
            this.painter = painter;
            isClickable = onClick != null;
            if (onClick != null) setOnFallingEdge(onClick);
            setHoverTooltipSupplier(tooltip);
        }
        @Override protected void renderBackground() { painter.accept(this); }
    }

    /** Scrollable grid of symbol textures (16x16 each) with hover names. */
    private static final class SymbolGrid extends GuiElement {
        private static final int CELL = 21; // 20 px cell + 1 px gap; the 16 px texture sits 2 px inside (1 px frame margin on every side)
        private final List<Symbol> symbols;
        private final Consumer<Symbol> onPick;
        private final Supplier<String> current;
        private int scrollRow = 0;

        SymbolGrid(List<Symbol> symbols, Consumer<Symbol> onPick, Supplier<String> current) {
            this.symbols = symbols; this.onPick = onPick; this.current = current;
        }
        private int cols() { return Math.max(1, getWidth() / CELL); }
        private int visibleRows() { return Math.max(1, (getHeight() - TOP) / CELL); }
        private int maxScroll() { return Math.max(0, (symbols.size() + cols() - 1) / cols() - visibleRows()); }
        /** Left margin that centers the used columns in the view. */
        private int left() { return (getWidth() - cols() * CELL + 1) / 2; }
        private static final int TOP = 2;
        private int indexAt(int mx, int my) {
            mx -= left(); my -= TOP;
            int c = mx / CELL, r = my / CELL;
            if (mx < 0 || my < 0 || c >= cols() || r >= visibleRows()) return -1;
            int i = (r + scrollRow) * cols() + c;
            return i < symbols.size() ? i : -1;
        }
        String tooltip() {
            int i = indexAt(getMouseX(), getMouseY());
            return i < 0 ? null : symbols.get(i).id();
        }
        @Override protected void render() {
            int cols = cols(), rowsShown = visibleRows();
            for (int r = 0; r < rowsShown; r++) for (int c = 0; c < cols; c++) {
                int i = (r + scrollRow) * cols + c;
                if (i >= symbols.size()) return;
                Symbol s = symbols.get(i);
                boolean sel = s.id().equals(current.get());
                boolean hov = indexAt(getMouseX(), getMouseY()) == i;
                int x = left() + c * CELL, y = TOP + r * CELL;
                drawRect(x, y, CELL - 1, CELL - 1, sel ? 0xFF5577AA : (hov ? 0xFF666666 : 0xFF333333));
                int tw = s.isDynamic() ? textureSize(s.texture()) : 16;
                if (tw == 16) {
                    drawTexture(s.texture(), x + 2, y + 2, 0, 0, 16, 16, 16, 16);
                } else { // dynamic texture of another size: scale it into the 16 px cell
                    var g = getGraphics();
                    g.pushPose();
                    g.translate(x + 2, y + 2, 0);
                    g.scale(16f / tw, 16f / tw, 1);
                    drawTexture(s.texture(), 0, 0, 0, 0, tw, tw, tw, tw);
                    g.popPose();
                }
            }
        }
        /** Edge length of a registered dynamic texture; 16 while it is missing or not a DynamicTexture. */
        private static int textureSize(net.minecraft.resources.ResourceLocation loc) { // mc<=1.21.10
        //private static int textureSize(net.minecraft.resources.Identifier loc) { // mc>=1.21.11
            var tex = Minecraft.getInstance().getTextureManager().getTexture(loc);
            if (tex instanceof net.minecraft.client.renderer.texture.DynamicTexture dt && dt.getPixels() != null) {
                return Math.max(1, dt.getPixels().getWidth());
            }
            return 16;
        }
        @Override protected boolean mouseClickedOverElement(int button) {
            int i = indexAt(getMouseX(), getMouseY());
            if (i < 0) return false;
            onPick.accept(symbols.get(i));
            return true;
        }
        @Override protected boolean mouseScrolledOverElement(double delta) {
            scrollRow = Math.max(0, Math.min(maxScroll(), scrollRow - (int) Math.signum(delta)));
            return true;
        }
        @Override protected void layoutChanged() {}
    }

    /** Grid of colour swatches, 8 per row, 14 px cells. */
    private static final class SwatchRow extends GuiElement {
        private final int[] colors;
        private final Consumer<Integer> onPick;
        SwatchRow(int[] colors, Consumer<Integer> onPick) { this.colors = colors; this.onPick = onPick; }
        private int indexAt(int mx, int my) {
            mx -= left();
            if (mx < 0 || my < 0) return -1;
            int i = (my / 15) * 8 + mx / 17;
            return mx / 17 < 8 && i < colors.length ? i : -1;
        }
        /** Left margin that centers the 8 columns (8 * 17 - 3 px wide) in the view. */
        private int left() { return (getWidth() - (8 * 17 - 3)) / 2; }
        @Override protected void render() {
            for (int i = 0; i < colors.length; i++) {
                int x = left() + (i % 8) * 17, y = (i / 8) * 15;
                drawRect(x, y, 14, 14, indexAt(getMouseX(), getMouseY()) == i ? 0xFFFFFFFF : 0xFF000000);
                drawRect(x + 1, y + 1, 12, 12, colors[i]);
            }
        }
        @Override protected boolean mouseClickedOverElement(int button) {
            int i = indexAt(getMouseX(), getMouseY());
            if (i < 0) return false;
            onPick.accept(colors[i]);
            return true;
        }
        @Override protected void layoutChanged() {}
    }

    @Override protected void render() {}

    @Override protected void layoutChanged() {
        getChilds().get(0).setBounds(0, 0, getWidth(), getHeight()); // tabs or layer panel; OK/Cancel keep their place
    }
}
