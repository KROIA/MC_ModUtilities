package net.kroia.modutilities.layered.client;

import net.kroia.modutilities.gui.elements.Button;
import net.kroia.modutilities.gui.elements.EmptyButton;
import net.kroia.modutilities.gui.elements.Frame;
import net.kroia.modutilities.gui.elements.TabElement;
import net.kroia.modutilities.gui.elements.TextBox;
import net.kroia.modutilities.gui.elements.base.GuiElement;
import net.kroia.modutilities.layered.ItemLayer;
import net.kroia.modutilities.layered.LayeredLook;
import net.kroia.modutilities.layered.LayeredLookRegistry;
import net.kroia.modutilities.layered.LayeredLookRegistry.Symbol;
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
 * at most {@link LayeredLook#MAX_LAYERS}), a symbol grid for the selected layer, tint swatches plus a hex field
 * and OK/Cancel. An optional extra tab supplied by the caller is shown next to the layer tab.
 * Every control has a hover tooltip (lang keys {@code gui.modutilities.layered.*}).
 *
 * <p>Fixed size: {@link #WIDTH} x {@link #HEIGHT} (plus the tab bar when an extra tab is given, see
 * {@link #getPreferredHeight()}). Use {@link LayeredLookEditorScreen} to show it as a screen.
 */
public class LayeredLookEditor extends GuiElement {
    /** Width of the editor in pixels. */
    public static final int WIDTH = 240;
    /** Height of the layer tab in pixels. */
    public static final int HEIGHT = 170;
    private static final int TAB_BAR = 20;

    /** Caller supplied tab. @param title tab title @param content tab content, sized by the tab element */
    public record ExtraTab(String title, GuiElement content) {}

    private static final int[] PALETTE = {
            0xFFFFFFFF, 0xFFD0D0D0, 0xFF808080, 0xFF303030, 0xFFE03030, 0xFFE07020, 0xFFE0D020, 0xFF80D020,
            0xFF20A020, 0xFF20C0A0, 0xFF20A0E0, 0xFF2040E0, 0xFF8020E0, 0xFFE020C0, 0xFFE08090, 0xFF804020};

    private final Item baseItem;
    private final List<Symbol> symbols;
    private final List<ItemLayer> layers = new ArrayList<>();
    private int selected = 0;
    private final boolean hasExtra;

    private final Frame mainPanel = new Frame(0, 0, WIDTH, HEIGHT);
    private final Preview preview = new Preview();
    private final List<Cell> rows = new ArrayList<>();
    private final Button addButton, removeButton, upButton, downButton, okButton, cancelButton;
    private final SymbolGrid grid;
    private final TextBox hexBox = new TextBox(96, 128, 56);
    private final Cell hexSwatch;

    /**
     * Creates the editor.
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
            Cell row = new Cell(c -> paintRow(c, idx), () -> select(idx), () -> tip("layer_row"));
            row.setBounds(6, 60 + i * 15, 84, 14);
            rows.add(row);
            mainPanel.addChild(row);
        }
        addButton = mkButton("+", 6, 122, "add", this::addLayer);
        removeButton = mkButton("-", 28, 122, "remove", this::removeLayer);
        upButton = mkButton("\u2191", 50, 122, "up", () -> moveLayer(-1));
        downButton = mkButton("\u2193", 72, 122, "down", () -> moveLayer(1));

        grid = new SymbolGrid(symbols, this::pickSymbol, () -> layers.get(selected).symbol());
        grid.setBounds(96, 6, 138, 82);
        grid.setHoverTooltipSupplier(grid::tooltip);
        mainPanel.addChild(grid);

        SwatchRow swatches = new SwatchRow(PALETTE, this::pickTint);
        swatches.setBounds(96, 92, 138, 30);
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
        hexSwatch.setBounds(158, 130, 14, 14);
        mainPanel.addChild(hexSwatch);

        okButton = mkButton(Component.translatable("gui.modutilities.ok").getString(), 96, 148, "ok",
                () -> onOk.accept(currentLook()));
        okButton.setSize(60, 18);
        cancelButton = mkButton(Component.translatable("gui.modutilities.cancel").getString(), 162, 148, "cancel", onCancel);
        cancelButton.setSize(60, 18);

        if (hasExtra) {
            TabElement tabs = new TabElement();
            tabs.addTab(Component.translatable("gui.modutilities.layered.tab_layers").getString(), mainPanel);
            tabs.addTab(extra.title(), extra.content());
            addChild(tabs);
        } else {
            addChild(mainPanel);
        }
        setEnableBackground(false);
        setEnableOutline(false);
        setSize(WIDTH, getPreferredHeight());
        refresh();
    }

    /** @return the height this editor needs: {@link #HEIGHT}, plus the tab bar if an extra tab exists */
    public int getPreferredHeight() {
        return HEIGHT + (hasExtra ? TAB_BAR : 0);
    }

    /** @return the look as currently edited (layers without a symbol are dropped) */
    public LayeredLook currentLook() {
        List<ItemLayer> out = new ArrayList<>();
        for (ItemLayer l : layers) if (!l.symbol().isEmpty()) out.add(l);
        return new LayeredLook(out);
    }

    // ---- editing actions ----

    private void select(int idx) {
        if (idx < layers.size()) { selected = idx; refresh(); }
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
        layers.set(selected, new ItemLayer(s.id(), layers.get(selected).tint()));
        refresh();
    }

    private void pickTint(int argb) {
        layers.set(selected, new ItemLayer(layers.get(selected).symbol(), argb | 0xFF000000));
        refresh();
    }

    private void hexTyped(String text) {
        String h = text.startsWith("#") ? text.substring(1) : text;
        if (h.length() != 6) return; // incomplete: keep the tint until the code is complete
        layers.set(selected, new ItemLayer(layers.get(selected).symbol(), 0xFF000000 | Integer.parseInt(h, 16)));
        updatePreview(); // do not rewrite the hex box while the user types
    }

    /** Syncs preview, buttons and hex field with the model. */
    private void refresh() {
        for (int i = 0; i < rows.size(); i++) rows.get(i).setEnabled(i < layers.size());
        addButton.setEnabled(layers.size() < LayeredLook.MAX_LAYERS);
        upButton.setEnabled(selected > 0);
        downButton.setEnabled(selected < layers.size() - 1);
        hexBox.setText(String.format("#%06X", layers.get(selected).tint() & 0xFFFFFF));
        updatePreview();
    }

    private void updatePreview() {
        ItemStack stack = new ItemStack(baseItem);
        LayeredLookRegistry.setLook(stack, currentLook());
        preview.stack = stack;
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

    private static String tip(String key) {
        return Component.translatable("gui.modutilities.layered." + key + ".tooltip").getString();
    }

    private void paintRow(Cell c, int idx) {
        if (idx >= layers.size()) return;
        ItemLayer l = layers.get(idx);
        int bg = idx == selected ? 0xFF5577AA : (c.isMouseOver() ? 0xFF666666 : 0xFF444444);
        c.drawRect(0, 0, c.getWidth(), c.getHeight(), bg);
        String name = l.symbol().isEmpty() ? Component.translatable("gui.modutilities.layered.empty").getString()
                : l.symbol().substring(l.symbol().indexOf(':') + 1);
        c.drawText((idx + 1) + ": " + name, 3, 3, 0xFFFFFFFF);
        c.drawRect(c.getWidth() - 12, 3, 8, 8, l.tint() | 0xFF000000);
    }

    /** Large preview of the edited stack (3x item scale). */
    private static final class Preview extends GuiElement {
        ItemStack stack = ItemStack.EMPTY;
        Preview() { setHoverTooltipSupplier(() -> tip("preview")); }
        @Override protected void render() {
            var g = getGraphics();
            g.pushPose();
            g.translate(0, 0, 0);
            g.scale(3, 3, 1);
            drawItem(stack, 0, 0);
            g.popPose();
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
        private static final int CELL = 18;
        private final List<Symbol> symbols;
        private final Consumer<Symbol> onPick;
        private final Supplier<String> current;
        private int scrollRow = 0;

        SymbolGrid(List<Symbol> symbols, Consumer<Symbol> onPick, Supplier<String> current) {
            this.symbols = symbols; this.onPick = onPick; this.current = current;
        }
        private int cols() { return Math.max(1, getWidth() / CELL); }
        private int visibleRows() { return Math.max(1, getHeight() / CELL); }
        private int maxScroll() { return Math.max(0, (symbols.size() + cols() - 1) / cols() - visibleRows()); }
        private int indexAt(int mx, int my) {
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
                drawRect(c * CELL, r * CELL, CELL - 1, CELL - 1, sel ? 0xFF5577AA : (hov ? 0xFF666666 : 0xFF333333));
                drawTexture(s.texture(), c * CELL + 1, r * CELL + 1, 0, 0, 16, 16, 16, 16);
            }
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
            if (mx < 0 || my < 0) return -1;
            int i = (my / 15) * 8 + mx / 17;
            return mx / 17 < 8 && i < colors.length ? i : -1;
        }
        @Override protected void render() {
            for (int i = 0; i < colors.length; i++) {
                int x = (i % 8) * 17, y = (i / 8) * 15;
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
        for (GuiElement c : getChilds()) c.setBounds(0, 0, getWidth(), getHeight());
    }
}
