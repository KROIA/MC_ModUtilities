package net.kroia.modutilities.gui.elements;

import net.kroia.modutilities.gui.elements.base.GuiElement;
import net.kroia.modutilities.gui.elements.base.ListView;
import net.kroia.modutilities.gui.elements.base.VertexBuffer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/**
 * Header row with sortable columns for a scrollable {@link ListView} (typically a
 * {@link VerticalListView}). Place it directly above the list view with the same width.
 * <ul>
 *   <li>A click on a column title sorts by that column (ascending); a second click on the same title
 *       reverses the order. An arrow after the title shows the sorted column and direction.</li>
 *   <li>The header only holds the sort state and orders the data; the rows stay the screen's own elements.
 *       On a sort change {@link #setOnSortChanged(Runnable)} fires: the screen calls
 *       {@link #refill(ListView, List, Function)} (or {@link #sort(List)} and rebuilds itself).</li>
 *   <li>Rows align with the columns by using {@link #getColumnX(int)} / {@link #getColumnWidth(int)}.</li>
 *   <li>An optional {@linkplain #setPinnedRow(Object) pinned row} always comes first, independent of the sort.</li>
 * </ul>
 * Not part: filtering and column resizing.
 *
 * @param <T> the row data type the column comparators work on
 */
public class SortableListHeader<T> extends GuiElement {

    /**
     * Definition of one column.
     *
     * @param <T> row data type
     */
    public static class Column<T> {
        final String title;
        final int width;
        final float weight;
        final Alignment alignment;
        final Comparator<T> comparator;
        String tooltip;

        private Column(String title, int width, float weight, Alignment alignment, Comparator<T> comparator) {
            this.title = title;
            this.width = width;
            this.weight = weight;
            this.alignment = alignment;
            this.comparator = comparator;
        }

        /**
         * Column with a fixed width.
         *
         * @param title      header text
         * @param width      width in GUI pixels
         * @param alignment  {@link Alignment#LEFT}, {@link Alignment#CENTER} or {@link Alignment#RIGHT} of the header text
         * @param comparator ascending order of the rows for this column; {@code null} = column is not sortable
         */
        public static <T> Column<T> fixed(String title, int width, Alignment alignment, Comparator<T> comparator) {
            return new Column<>(title, Math.max(0, width), 0, alignment, comparator);
        }

        /**
         * Column that shares the width left over by the fixed columns, proportionally to {@code weight}.
         *
         * @param title      header text
         * @param weight     share of the remaining width (&gt; 0)
         * @param alignment  alignment of the header text
         * @param comparator ascending order of the rows; {@code null} = not sortable
         */
        public static <T> Column<T> flexible(String title, float weight, Alignment alignment, Comparator<T> comparator) {
            return new Column<>(title, 0, Math.max(0.0001f, weight), alignment, comparator);
        }

        /**
         * @param tooltip text shown when hovering the header cell; {@code null} = none
         * @return this column
         */
        public Column<T> tooltip(String tooltip) {
            this.tooltip = tooltip;
            return this;
        }
    }

    public static final int DEFAULT_HEIGHT = 15;
    private static final int ARROW_SIZE = 5;
    private static final int CELL_PADDING = 3;

    private final List<Column<T>> columns = new ArrayList<>();
    private final VertexBuffer arrow = new VertexBuffer();
    private int sortColumn = -1;
    private boolean ascending = true;
    private T pinnedRow = null;
    private Runnable onSortChanged;
    private int hoverColor = 0x30FFFFFF;

    /** Creates a header with no columns, 100 wide and {@link #DEFAULT_HEIGHT} high. */
    public SortableListHeader() {
        super(0, 0, 100, DEFAULT_HEIGHT);
        setEnableOutline(false);
        setHoverTooltipSupplier(() -> {
            int i = columnAt(columnWidths(columns, getWidth()), getMouseX());
            return i < 0 ? null : columns.get(i).tooltip;
        });
    }

    // ---- configuration -------------------------------------------------------------------------

    /**
     * Replaces the columns. The sort state is reset to "unsorted".
     *
     * @param newColumns column definitions, left to right
     */
    public void setColumns(List<Column<T>> newColumns) {
        columns.clear();
        columns.addAll(newColumns);
        sortColumn = -1;
        ascending = true;
    }

    /** @return the columns (read-only view) */
    public List<Column<T>> getColumns() {
        return java.util.Collections.unmodifiableList(columns);
    }

    /** @param callback called after the user changed the sort by a click (not by {@link #setSort}); may be {@code null} */
    public void setOnSortChanged(Runnable callback) {
        this.onSortChanged = callback;
    }

    /**
     * Sets the sort without firing the callback (the default sort of a screen).
     *
     * @param column    column index, {@code -1} for unsorted (rows keep their given order)
     * @param ascending direction
     */
    public void setSort(int column, boolean ascending) {
        this.sortColumn = column >= 0 && column < columns.size() ? column : -1;
        this.ascending = ascending;
    }

    /** @return the sorted column index, {@code -1} if unsorted */
    public int getSortColumn() {
        return sortColumn;
    }

    /** @return {@code true} for ascending order */
    public boolean isAscending() {
        return ascending;
    }

    /**
     * Pinned row (e.g. a "Total" row): {@link #sort(List)} always puts it first, whatever the sort.
     *
     * @param row the row data, {@code null} for none
     */
    public void setPinnedRow(T row) {
        this.pinnedRow = row;
    }

    /** @return the pinned row or {@code null} */
    public T getPinnedRow() {
        return pinnedRow;
    }

    // ---- sorting -------------------------------------------------------------------------------

    /**
     * Simulates a click on a header cell: new column = ascending, same column = reverse. Not sortable
     * columns are ignored. Fires the change callback.
     *
     * @param column column index
     */
    public void clickColumn(int column) {
        if (column < 0 || column >= columns.size() || columns.get(column).comparator == null) return;
        if (column == sortColumn) ascending = !ascending;
        else {
            sortColumn = column;
            ascending = true;
        }
        if (onSortChanged != null) onSortChanged.run();
    }

    /**
     * Orders rows by the current sort. The pinned row (if set) is first; it is removed from {@code rows}
     * by identity so it does not appear twice. Ties keep their given order (stable, also when reversed).
     * Unsorted: the rows keep their order.
     *
     * @param rows the data rows (not modified)
     * @return a new list: pinned row, then the sorted rows
     */
    public List<T> sort(List<T> rows) {
        List<T> out = new ArrayList<>(rows.size() + 1);
        if (pinnedRow != null) out.add(pinnedRow);
        for (T r : rows)
            if (r != pinnedRow) out.add(r);
        int from = pinnedRow != null ? 1 : 0;
        if (sortColumn >= 0 && columns.get(sortColumn).comparator != null) {
            Comparator<T> c = columns.get(sortColumn).comparator;
            out.subList(from, out.size()).sort(ascending ? c : c.reversed());
        }
        return out;
    }

    /**
     * Rebuilds a list view in sorted order; the row elements come from {@code rowFactory}.
     *
     * @param list       the list view below this header
     * @param rows       the data rows
     * @param rowFactory creates the (own) element of a row, e.g. a frame with labels, buttons, icons
     */
    public void refill(ListView list, List<T> rows, Function<T, GuiElement> rowFactory) {
        list.removeChilds();
        for (T row : sort(rows))
            list.addChild(rowFactory.apply(row));
    }

    // ---- column geometry -----------------------------------------------------------------------

    /**
     * Column widths for a total width: fixed columns first, the rest is split by weight (last flexible
     * column takes the rounding remainder). Never negative.
     *
     * @param columns the columns
     * @param total   total width
     * @return width of each column
     */
    public static <T> int[] columnWidths(List<Column<T>> columns, int total) {
        int[] w = new int[columns.size()];
        int fixed = 0, last = -1;
        float weights = 0;
        for (int i = 0; i < w.length; i++) {
            Column<T> c = columns.get(i);
            if (c.weight > 0) { weights += c.weight; last = i; }
            else fixed += c.width;
        }
        int rest = Math.max(0, total - fixed), used = 0;
        for (int i = 0; i < w.length; i++) {
            Column<T> c = columns.get(i);
            if (c.weight <= 0) w[i] = c.width;
            else if (i == last) w[i] = rest - used;
            else { w[i] = (int) (rest * c.weight / weights); used += w[i]; }
        }
        return w;
    }

    /**
     * @param widths column widths as from {@link #columnWidths}
     * @param x      x position
     * @return index of the column at x, {@code -1} if none
     */
    public static int columnAt(int[] widths, int x) {
        int left = 0;
        for (int i = 0; i < widths.length; i++) {
            if (x >= left && x < left + widths[i]) return i;
            left += widths[i];
        }
        return -1;
    }

    /** @return x of the left edge of the column, relative to the header */
    public int getColumnX(int column) {
        int[] w = columnWidths(columns, getWidth());
        int x = 0;
        for (int i = 0; i < column && i < w.length; i++) x += w[i];
        return x;
    }

    /** @return the width of the column at the current header width */
    public int getColumnWidth(int column) {
        return columnWidths(columns, getWidth())[column];
    }

    // ---- input / rendering ---------------------------------------------------------------------

    @Override
    protected boolean mouseClickedOverElement(int button) {
        if (button != 0) return false;
        int i = columnAt(columnWidths(columns, getWidth()), getMouseX());
        if (i < 0 || columns.get(i).comparator == null) return false;
        clickColumn(i);
        return true;
    }

    @Override
    protected void layoutChanged() {
    }

    @Override
    protected void render() {
        int[] w = columnWidths(columns, getWidth());
        int hover = isMouseOver() ? columnAt(w, getMouseX()) : -1;
        int x = 0, th = getTextHeight(), ty = (getHeight() - th) / 2;
        int textColor = getTextColor();
        for (int i = 0; i < w.length; i++) {
            Column<T> c = columns.get(i);
            if (i == hover && c.comparator != null) drawRect(x, 0, w[i], getHeight(), hoverColor);
            boolean active = i == sortColumn;
            int tw = getTextWidth(c.title);
            int content = tw + (active ? ARROW_SIZE + CELL_PADDING : 0);
            int tx = switch (c.alignment) {
                case RIGHT -> x + w[i] - CELL_PADDING - content;
                case CENTER -> x + (w[i] - content) / 2;
                default -> x + CELL_PADDING;
            };
            drawText(c.title, tx, ty, textColor);
            if (active) drawArrow(tx + tw + CELL_PADDING, getHeight() / 2, textColor);
            x += w[i];
        }
    }

    /** Small triangle: pointing up = ascending, down = descending. A triangle is a quad with a repeated vertex. */
    private void drawArrow(int x, int cy, int color) {
        arrow.clear();
        float h = ARROW_SIZE / 2f, tip = ascending ? cy - h : cy + h, base = ascending ? cy + h : cy - h;
        arrow.addVertex(x, base, color);
        arrow.addVertex(x + ARROW_SIZE, base, color);
        arrow.addVertex(x + ARROW_SIZE / 2f, tip, color);
        arrow.addVertex(x + ARROW_SIZE / 2f, tip, color);
        drawVertexBuffer_QUADS(arrow);
    }
}
