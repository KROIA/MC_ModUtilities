package net.kroia.modutilities.gui.elements;

import net.kroia.modutilities.gui.elements.base.GuiElement;
import net.kroia.modutilities.gui.elements.base.VertexBuffer;

import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Pie chart: one coloured slice per value, the slice angle is proportional to the value.
 * <p>
 * Slices start at 12 o'clock and run clockwise in the order they were added. They are drawn as
 * triangle fans through the quad vertex buffer ({@link #drawVertexBuffer_QUADS(VertexBuffer)}); slices
 * touch edge to edge by default; {@link #setSliceGap(float)} can add a gap (the element background shows through). The chart is a circle centred in the element, its diameter is the smaller element side.
 * <ul>
 *   <li>No slices, or all values {@code <= 0}: a flat disc in the {@linkplain #setEmptyColor(int) empty colour}.</li>
 *   <li>One slice: a full disc without gap.</li>
 *   <li>Slices with value {@code <= 0} (or NaN) are kept in the index space but are not drawn and never hit.</li>
 * </ul>
 * The slice under the mouse is available through {@link #getHoveredSlice()} (it is also drawn brighter)
 * and {@link #setOnHoveredSliceChanged(IntConsumer)}; use {@link #setHoverTooltipSupplier} on the chart
 * for a tooltip. The legend is not part of this element.
 */
public class PieChart extends GuiElement {

    /**
     * One slice of the chart.
     *
     * @param value the size of the slice; slices with {@code value <= 0} are not drawn
     * @param color packed ARGB colour of the slice; the alpha byte makes the slice lighter (see through)
     * @param icon  optional item drawn at the centre of the slice (skipped for very thin slices); {@link ItemStack#EMPTY} = none
     * @param hatched draws a stripe pattern over the slice (e.g. for a short position)
     */
    public record Slice(double value, int color, ItemStack icon, boolean hatched) {
        /** Plain slice without icon and pattern. @param value size @param color packed ARGB (alpha = opacity) */
        public Slice(double value, int color) {
            this(value, color, ItemStack.EMPTY, false);
        }
    }

    private static final double TWO_PI = Math.PI * 2;
    /** Maximum angle of one triangle of the arc approximation. */
    private static final double MAX_STEP = TWO_PI / 64;

    private final List<Slice> slices = new ArrayList<>();
    private final VertexBuffer buffer = new VertexBuffer();
    private float sliceGap = 0f;
    private int highlighted = -1;
    private int emptyColor = 0xFF3A3A3A;
    private int hovered = -1;
    private IntConsumer onHoveredSliceChanged;

    /** Creates an empty pie chart of 100x100. */
    public PieChart() {
        super(0, 0, 100, 100);
        setEnableBackground(false);
        setEnableOutline(false);
    }

    /**
     * Replaces all slices.
     *
     * @param newSlices the slices in drawing order (clockwise from 12 o'clock); {@code null} clears the chart
     */
    public void setSlices(List<Slice> newSlices) {
        slices.clear();
        if (newSlices != null)
            slices.addAll(newSlices);
        markDirty();
    }

    /**
     * Appends one slice.
     *
     * @param value size of the slice
     * @param color packed ARGB colour
     */
    public void addSlice(double value, int color) {
        slices.add(new Slice(value, color));
        markDirty();
    }

    /** Removes all slices (the chart shows the empty state). */
    public void clearSlices() {
        slices.clear();
        markDirty();
    }

    /** @return a copy of the current slices */
    public List<Slice> getSlices() {
        return new ArrayList<>(slices);
    }

    /**
     * Sets the gap between neighbouring slices.
     *
     * @param pixels gap width in GUI pixels (0 = no gap)
     */
    public void setSliceGap(float pixels) {
        this.sliceGap = Math.max(0, pixels);
    }

    /**
     * Highlights one slice (drawn clearly brighter than the mouse-hover shade), e.g. while the mouse is over
     * the matching row of a list next to the chart.
     *
     * @param index slice index, {@code -1} = no highlight
     */
    public void setHighlightedSlice(int index) {
        this.highlighted = index;
    }

    /** @return the highlighted slice index, {@code -1} if none */
    public int getHighlightedSlice() {
        return highlighted;
    }

    /** Distance from the centre, as a fraction of the radius, at which slice icons are drawn. */
    private static final double ICON_DIST = 0.62;
    /** Icon edge length in pixels. */
    private static final double ICON_SIZE = 16;

    /**
     * Smallest slice angle at which the icons of two neighbouring slices cannot overlap and the icon still
     * fits in the slice. Icon centres sit at {@code d = r * 0.62}; two neighbours are at least {@code angle}
     * apart (mid angle to mid angle), their centres {@code 2 d sin(angle/2)} apart. Two 16 px squares never
     * overlap when the centres are at least the diagonal {@code 16 * sqrt(2)} apart (this also covers
     * "fits inside the slice", which needs only 18 px of chord).
     *
     * @param radius pie radius in pixels
     * @return minimum slice angle in radians, {@code 2 pi} (never) if the pie is too small
     */
    public static double minIconAngle(double radius) {
        double d = radius * ICON_DIST;
        double x = ICON_SIZE * Math.sqrt(2) / (2 * d);
        return x >= 1 ? TWO_PI : 2 * Math.asin(x);
    }

    /** @param color packed ARGB colour of the disc shown when there is nothing to draw */
    public void setEmptyColor(int color) {
        this.emptyColor = color;
    }

    /**
     * @param callback called with the slice index under the mouse whenever it changes, {@code -1} if the
     *                 mouse leaves all slices; may be {@code null}
     */
    public void setOnHoveredSliceChanged(IntConsumer callback) {
        this.onHoveredSliceChanged = callback;
    }

    /** @return index of the slice under the mouse, {@code -1} if none (as of the last frame) */
    public int getHoveredSlice() {
        return hovered;
    }

    /**
     * @param index slice index
     * @return the share of the slice in the total, 0..1 ({@code 0} for ignored slices or an empty chart)
     */
    public double getSliceFraction(int index) {
        double total = total(slices);
        if (total <= 0 || index < 0 || index >= slices.size()) return 0;
        double v = slices.get(index).value();
        return v > 0 ? v / total : 0;
    }

    // ---- testable math -------------------------------------------------------------------------

    private static boolean counts(double v) {
        return v > 0 && !Double.isInfinite(v);
    }

    private static double total(List<Slice> list) {
        double t = 0;
        for (Slice s : list)
            if (counts(s.value())) t += s.value();
        return t;
    }

    /**
     * Cumulative slice boundaries as fractions of a full turn: slice i spans
     * {@code [result[i], result[i+1]]}. Ignored slices have zero width. The last entry is 1 (or all 0
     * if nothing counts).
     *
     * @param values slice values
     * @return array of length {@code values.length + 1}
     */
    public static double[] sliceBoundaries(double[] values) {
        double[] b = new double[values.length + 1];
        double t = 0;
        for (double v : values) if (counts(v)) t += v;
        if (t <= 0) return b;
        double acc = 0;
        for (int i = 0; i < values.length; i++) {
            if (counts(values[i])) acc += values[i];
            b[i + 1] = acc / t;
        }
        b[values.length] = 1;
        return b;
    }

    /**
     * Hit test.
     *
     * @param values slice values
     * @param dx     x offset from the centre (right = positive)
     * @param dy     y offset from the centre (down = positive, screen coordinates)
     * @param radius pie radius
     * @return index of the slice at that point, {@code -1} outside the disc or on an ignored slice
     */
    public static int sliceAt(double[] values, double dx, double dy, double radius) {
        if (dx * dx + dy * dy > radius * radius) return -1;
        double[] b = sliceBoundaries(values);
        if (b[values.length] <= 0) return -1;
        double turn = Math.atan2(dx, -dy) / TWO_PI; // 0 at 12 o'clock, clockwise
        if (turn < 0) turn += 1;
        for (int i = 0; i < values.length; i++)
            if (counts(values[i]) && turn >= b[i] && turn < b[i + 1]) return i;
        return -1;
    }

    // ---- rendering -----------------------------------------------------------------------------

    private double[] values() {
        double[] v = new double[slices.size()];
        for (int i = 0; i < v.length; i++) v[i] = slices.get(i).value();
        return v;
    }

    private double radius() {
        return Math.min(getWidth(), getHeight()) / 2.0;
    }

    @Override
    protected void layoutChanged() {
    }

    @Override
    protected void render() {
        double r = radius();
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        double[] v = values();
        int now = isMouseOver() ? sliceAt(v, getMouseX() - cx, getMouseY() - cy, r) : -1;
        if (now != hovered) {
            hovered = now;
            if (onHoveredSliceChanged != null) onHoveredSliceChanged.accept(now);
        }
        double[] b = sliceBoundaries(v);
        if (b[v.length] <= 0) { // empty state
            fan(cx, cy, r, 0, TWO_PI, emptyColor);
            return;
        }
        int drawn = 0, last = -1;
        for (int i = 0; i < v.length; i++)
            if (counts(v[i])) { drawn++; last = i; }
        if (drawn == 1) { // single slice: whole disc, no gap
            fan(cx, cy, r, 0, TWO_PI, shade(slices.get(last).color(), last == hovered, last == highlighted));
            if (slices.get(last).hatched()) hatch(cx, cy, r, 0, TWO_PI);
            drawIcons(cx, cy, r, b, v);
            return;
        }
        double inset = sliceGap > 0 ? Math.asin(Math.min(1, (sliceGap / 2) / Math.max(1, r))) : 0;
        for (int i = 0; i < v.length; i++) {
            if (!counts(v[i])) continue;
            double a0 = b[i] * TWO_PI + inset, a1 = b[i + 1] * TWO_PI - inset;
            if (a1 > a0) {
                fan(cx, cy, r, a0, a1, shade(slices.get(i).color(), i == hovered, i == highlighted));
                if (slices.get(i).hatched()) hatch(cx, cy, r, a0, a1);
            }
        }
        drawIcons(cx, cy, r, b, v);
    }

    /** Dark stripes (alternating wedges of about 6 degrees) over a slice. */
    private void hatch(float cx, float cy, double r, double a0, double a1) {
        double step = Math.toRadians(6);
        int n = Math.max(1, (int) Math.ceil((a1 - a0) / step));
        for (int k = 1; k < n; k += 2)
            fan(cx, cy, r, a0 + (a1 - a0) * k / n, a0 + (a1 - a0) * (k + 1) / n, 0x66000000);
    }

    /** Draws the icon of every slice that has one and is wide enough, at the slice centre. */
    private void drawIcons(float cx, float cy, double r, double[] b, double[] v) {
        for (int i = 0; i < v.length; i++) {
            Slice s = slices.get(i);
            if (!counts(v[i]) || s.icon() == null || s.icon().isEmpty()) continue;
            double mid = (b[i] + b[i + 1]) / 2 * TWO_PI;
            boolean whole = b[i + 1] - b[i] > 0.999;
            double dist = whole ? 0 : r * 0.62;
            if (!whole && (b[i + 1] - b[i]) * TWO_PI < minIconAngle(r)) continue; // neighbouring icons could overlap
            drawItem(s.icon(), Math.round(cx + (float) (Math.sin(mid) * dist)) - 8, Math.round(cy - (float) (Math.cos(mid) * dist)) - 8);
        }
    }

    /** Triangle fan from the centre; angles clockwise from 12 o'clock. A triangle is a quad with a repeated vertex. */
    private void fan(float cx, float cy, double r, double a0, double a1, int color) {
        buffer.clear();
        int steps = Math.max(1, (int) Math.ceil((a1 - a0) / MAX_STEP));
        for (int s = 0; s < steps; s++) {
            double s0 = a0 + (a1 - a0) * s / steps, s1 = a0 + (a1 - a0) * (s + 1) / steps;
            buffer.addVertex(cx, cy, color);
            buffer.addVertex(cx + (float) (Math.sin(s0) * r), cy - (float) (Math.cos(s0) * r), color);
            buffer.addVertex(cx + (float) (Math.sin(s1) * r), cy - (float) (Math.cos(s1) * r), color);
            buffer.addVertex(cx + (float) (Math.sin(s1) * r), cy - (float) (Math.cos(s1) * r), color);
        }
        drawVertexBuffer_QUADS(buffer);
    }

    /** Brightens the colour of the hovered slice. */
    private static int shade(int argb, boolean hover, boolean highlight) {
        if (!hover && !highlight) return argb;
        int add = highlight ? 75 : 40;
        int a = argb >>> 24, r = (argb >> 16) & 255, g = (argb >> 8) & 255, bl = argb & 255;
        r = Math.min(255, r + add);
        g = Math.min(255, g + add);
        bl = Math.min(255, bl + add);
        return (a << 24) | (r << 16) | (g << 8) | bl;
    }
}
