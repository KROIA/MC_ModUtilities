package net.kroia.modutilities.gui.elements.base;

import net.kroia.modutilities.NbtCompat;
import net.kroia.modutilities.ClientPlayerUtilities;
import net.kroia.modutilities.TimerMillis;
import net.kroia.modutilities.gui.IGraphics;
import net.kroia.modutilities.gui.InputConstants;
import net.kroia.modutilities.gui.Gui;
import net.kroia.modutilities.gui.GuiTexture;
import net.kroia.modutilities.gui.geometry.Point;
import net.kroia.modutilities.gui.geometry.Rectangle;
import net.kroia.modutilities.gui.layout.Layout;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
//import net.minecraft.resources.ResourceLocation; // mc<=1.21.10
import net.minecraft.resources.Identifier; // mc>=1.21.11
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * Abstract base class for every widget in the GUI framework.
 * <p>
 * Elements form a tree rooted at a {@link Gui} instance: each element has a
 * {@link #getParent() parent}, a {@link #getRootParent() root parent} (the
 * top-most non-{@code Gui} element in its branch), and a {@link #getRoot()
 * root} reference back to the owning {@link Gui}. Children are added/removed
 * with {@link #addChild(GuiElement)} and {@link #removeChild(GuiElement)};
 * top-level elements are added directly to a {@link Gui} via
 * {@link Gui#addElement(GuiElement)}.
 * <p>
 * Elements participate in a render lifecycle ({@link #init()},
 * {@link #render()}, {@link #renderBackground()}, {@link #renderTooltipInternal()},
 * {@link #renderGizmos()}) and an input lifecycle (mouse click/release/drag/scroll
 * and key/char events). Most public methods that depend on a non-null
 * {@link Gui} root null-check it (e.g. {@link #setFocused()},
 * {@link #isFocused()}, {@link #isMouseOver()}, {@link #getMouseX()},
 * {@link #getMouseY()}) and degrade gracefully when the element is detached.
 * <p>
 * Subclasses must implement {@link #render()} and {@link #layoutChanged()},
 * and should override the appropriate {@code mouse*} / {@code key*} hooks to
 * react to user input.
 *
 * @apiNote This class has no client-only dependencies and can be used on
 *          both client and server. Client-only rendering is handled through
 *          the {@link IGraphics} and {@link net.kroia.modutilities.gui.IInputProvider}
 *          abstractions.
 */
public abstract class GuiElement {

    public enum SyncCategory { NONE, INPUT, DISPLAY }

    /**
     * Anchor positions used when aligning sub-rectangles (e.g. labels, tooltip
     * text or child elements) within a parent rectangle.
     */
    public enum Alignment
    {
        CENTER,
        LEFT,
        RIGHT,
        TOP,
        BOTTOM,
        TOP_LEFT,
        TOP_RIGHT,
        BOTTOM_LEFT,
        BOTTOM_RIGHT
    }

    /**
     * Mutable bundle of settings describing the tooltip that an element shows
     * when the mouse hovers over it. Used by {@link #setHoverTooltipData(HoverTooltipData)}
     * and the corresponding {@code setHoverTooltip*} convenience setters.
     */
    public static final class HoverTooltipData
    {
        public Supplier<String> textSupplier = null;
        public boolean enableBackground = true;
        public int textColor = DEFAULT_TEXT_COLOR;
        public int backgroundColor = DEFAULT_TOOLTIP_BACKGROUND_COLOR;
        public int backgroundPadding = DEFAULT_TOOLTIP_BACKGROUND_PADDING;
        public float fontScale = 0.8f;
        public Alignment mousePositionAlignment = Alignment.TOP_LEFT;
        /**
         * When {@code true}, the horizontal side of {@link #mousePositionAlignment}
         * follows the mouse: in the left half of the screen the tooltip opens to the
         * right of the cursor, in the right half to the left. The vertical part of
         * {@link #mousePositionAlignment} is kept. Default {@code true};
         * {@link GuiElement#setHoverTooltipMousePositionAlignment} turns it off.
         */
        public boolean autoSide = true;
        /**
         * When {@code > 0}, the tooltip text is word-wrapped so its width (after
         * {@link #fontScale}) is at most this fraction of the screen width. Existing
         * {@code '\n'} line breaks are kept; words longer than a line are split.
         * Default {@link #DEFAULT_TOOLTIP_MAX_WIDTH_FRACTION}; {@code 0} turns wrapping off.
         */
        public float maxWidthFraction = DEFAULT_TOOLTIP_MAX_WIDTH_FRACTION;
    }



    public static int DEFAULT_PADDING = 1;
    public static int DEFAULT_TOOLTIP_BACKGROUND_PADDING = 2;
    public static int DEFAULT_TOOLTIP_BACKGROUND_COLOR = 0xDD555555;
    public static int DEFAULT_TEXT_COLOR = 0xFFFFFFFF;
    public static int DEFAULT_BACKGROUND_COLOR = 0xAA888888;
    public static int DEFAULT_FOCUSED_BACKGROUND_COLOR = 0xAA666666;
    public static int DEFAULT_HOVER_BACKGROUND_COLOR = 0xFFAAAAAA;
    public static int DEFAULT_OUTLINE_COLOR = 0xFF333333;
    public static int DEFAULT_HOVER_TOOLTIP_MOUSE_OFFSET = 5;
    /** Tooltips longer than this fraction of the screen width are word-wrapped onto several lines (0 = never wrap). */
    public static float DEFAULT_TOOLTIP_MAX_WIDTH_FRACTION = 0.3f;
    /** Dimming overlay drawn over a {@linkplain #setInteractive(boolean) non-interactive} element. */
    public static int DEFAULT_NON_INTERACTIVE_OVERLAY_COLOR = 0x99303030;

    private Gui root;
    private GuiElement parent = null;
    private GuiElement rootParent = null;
    private String id = null;
    private boolean dirty = false;
    private final Rectangle bounds;
    private float zPos = 0.0f;
    private final Point globalPositon = new Point(0,0);
    private final List<GuiElement> childs = new ArrayList<>();

    private boolean isEnabled = true;
    private boolean isInteractive = true;
    private boolean isOverlay = false;
    private boolean checkOverlapForRendering = true; // If true, the element will only be rendered if it is visible (overlaps with the parent)
    private int gizmoColor = 0x55FF0000;
    private int backgroundColor = DEFAULT_BACKGROUND_COLOR;
    private int outlineColor = DEFAULT_OUTLINE_COLOR;
    protected boolean enableBackground = true;
    protected boolean enableOutline = true;
    protected int outlineThickness = 1;

    protected Layout layout = null;
    private boolean isRelayoutingThis = false;

    private final TimerMillis tooltipTimer = new TimerMillis(false);
    private boolean tooltipCreateBackground = true;
    private int tooltipBackgroundColor = DEFAULT_TOOLTIP_BACKGROUND_COLOR;
    private int tooltipBackgroundPadding = DEFAULT_TOOLTIP_BACKGROUND_PADDING;
    private Alignment tooltipPositionAlingment = Alignment.TOP_LEFT;
    private int tooltipDelay = 700; // milliseconds
    private boolean tooltipTimerStarted = false;
    private int textColor = DEFAULT_TEXT_COLOR;
    private int tooltipTextColor = DEFAULT_TEXT_COLOR;
    private float textFontScale = 1.0f;
    private float tooltipFontScale = 1.0f;
    private int tooltipHoverMouseOffset = DEFAULT_HOVER_TOOLTIP_MOUSE_OFFSET;

    HoverTooltipData hoverTooltipData = new HoverTooltipData();
    public class TooltipData
    {
        public int x,y;
        public ItemStack item;
        public Component component;
        public String customString;
        public boolean createBackground = tooltipCreateBackground;
        public int backgroundColor = tooltipBackgroundColor;
        public int textColor = tooltipTextColor;
        public int backgroundPadding = tooltipBackgroundPadding;
        public Alignment alignment = tooltipPositionAlingment;
        public float fontScale = tooltipFontScale;
        /** See {@link HoverTooltipData#autoSide}. */
        public boolean autoSide = false;
        /** See {@link HoverTooltipData#maxWidthFraction}. */
        public float maxWidthFraction = DEFAULT_TOOLTIP_MAX_WIDTH_FRACTION;
    }
    private final List<TooltipData> drawTooltipLater = new ArrayList<>();



    /**
     * Creates a new element with zero size at the origin.
     */
    public GuiElement() {
        this(0, 0, 0, 0);
    }

    /**
     * Creates a new element with the given bounds.
     *
     * @param x      the x position
     * @param y      the y position
     * @param width  the width
     * @param height the height
     */
    public GuiElement(int x, int y, int width, int height) {
        bounds = new Rectangle(x,y,width, height);
        rootParent = this;
    }

    /**
     * Assigns the {@link Gui} that owns this element and propagates the same
     * root to all descendants.
     *
     * @param root the new owning GUI, or {@code null} to detach
     */
    public void setRoot(Gui root) {
        this.root = root;
        for (GuiElement child : childs) {
            child.setRoot(root);
        }
    }

    /**
     * Initializes this element and all of its descendants, then triggers a
     * layout pass so initial positions are computed.
     */
    public void init()
    {
        for (GuiElement child : childs) {
            child.init();
        }
        layoutChangedInternal();
    }

    /**
     * Assigns a {@link Layout} algorithm responsible for arranging this
     * element's children. The new layout is applied during the next layout
     * pass; pass {@code null} to disable layouting.
     *
     * @param layout the layout to use, or {@code null} to disable
     */
    public void setLayout(Layout layout)
    {
        this.layout = layout;
    }

    /**
     * @return the layout currently applied to this element, or {@code null} if
     *         none is set
     */
    public Layout getLayout()
    {
        return layout;
    }

    /**
     * @return the {@link Gui} that owns this element, or {@code null} if the
     *         element is detached
     */
    public Gui getRoot() {
        return root;
    }

    /**
     * @return this element's direct parent, or {@code null} if it is a top-level
     *         element
     */
    public GuiElement getParent() {
        return parent;
    }

    /**
     * @return the topmost element in this element's branch (the one that is
     *         directly registered with the {@link Gui})
     */
    public GuiElement getRootParent() {
        return rootParent;
    }

    /**
     * @return the font object from the owning Gui, or {@code null} if detached
     *         or running on the server
     */
    public Object getFont()
    {
        return root != null ? root.getFont() : null;
    }

    /**
     * Enables or disables this element. Disabled elements are skipped during
     * rendering and input dispatch; if the element being disabled currently
     * holds focus, focus is cleared on the root.
     *
     * @param visible {@code true} to enable, {@code false} to disable
     */
    public void setEnabled(boolean visible)
    {
        if (isEnabled != visible) markDirty();
        isEnabled = visible;
        if(!isEnabled)
        {
            if(root != null && root.getFocusedElement() == this)
                root.setFocusedElement(null);
        }
    }

    /**
     * @return {@code true} if this element is enabled
     */
    public boolean isEnabled()
    {
        return isEnabled;
    }

    /**
     * Makes this element (and its whole subtree) non-interactive while keeping it
     * visible: mouse/keyboard input is no longer dispatched to the branch and a
     * dimming overlay ({@link #DEFAULT_NON_INTERACTIVE_OVERLAY_COLOR}) is drawn on
     * top of it. Hover tooltips keep working. Unlike {@link #setEnabled(boolean)}
     * the element still renders and takes part in layout.
     *
     * @param interactive {@code false} to grey out and block input
     */
    public void setInteractive(boolean interactive)
    {
        isInteractive = interactive;
    }

    /**
     * @return {@code false} if this element was greyed out via {@link #setInteractive(boolean)}
     */
    public boolean isInteractive()
    {
        return isInteractive;
    }

    /** @return whether the dimming overlay of a disabled element is drawn over this one */
    public boolean isDrawnDisabled()
    {
        return !isInteractive;
    }

    /**
     * Marks this element as drawn on top of its siblings on purpose (a drawing layer, a popup).
     * GUI layout checks don't report it as overlapping.
     */
    public void setOverlay(boolean overlay)
    {
        isOverlay = overlay;
    }

    /**
     * @return {@code true} if this element is drawn over its siblings on purpose
     */
    public boolean isOverlay()
    {
        return isOverlay;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public boolean isDirty() { return dirty; }
    public void clearDirty() { dirty = false; }
    protected void markDirty() { dirty = true; }

    public SyncCategory getSyncCategory() { return SyncCategory.NONE; }

    public CompoundTag serializeState() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("enabled", isEnabled());
        return tag;
    }

    public void deserializeState(CompoundTag tag) {
        if (tag.contains("enabled")) {
            setEnabled(NbtCompat.getBoolean(tag, "enabled"));
        }
    }

    /**
     * Sets whether this element checks for overlap with its parent before
     * rendering. When enabled, elements that lie entirely outside their parent
     * are skipped during rendering.
     *
     * @param checkOverlapForRendering {@code true} to enable the visibility
     *                                  check
     */
    public void setCheckOverlapForRendering(boolean checkOverlapForRendering)
    {
        this.checkOverlapForRendering = checkOverlapForRendering;
    }

    /**
     * @return {@code true} if the parent-overlap visibility check is enabled
     */
    public boolean isCheckOverlapForRendering() {
        return checkOverlapForRendering;
    }

    /**
     * @return {@code true} if this element should currently be rendered
     *         (it is enabled, and either has no parent or intersects its
     *         parent's bounds when overlap checking is enabled)
     */
    public boolean isVisible()
    {
        if(!isEnabled)
            return false;
        if(parent != null && checkOverlapForRendering)
        {
            Rectangle rect1 = new Rectangle(parent.globalPositon.x, parent.globalPositon.y, parent.getWidth(), parent.getHeight());
            Rectangle rect2 = new Rectangle(globalPositon.x, globalPositon.y, bounds.width, bounds.height);
            return rect1.intersects(rect2);
        }
        return true;
    }

    /**
     * Marks this element as the focused element on its root {@link Gui}. Has
     * no effect if the element is detached.
     */
    public void setFocused()
    {
        if (root != null) root.setFocusedElement(this);
    }

    /**
     * Removes focus from this element if it currently holds it. Has no effect
     * if the element is detached or another element is focused.
     */
    public void removeFocus()
    {
        if(root != null && root.getFocusedElement() == this)
            root.setFocusedElement(null);
    }

    /**
     * @return {@code true} if this element currently holds keyboard focus on
     *         its root {@link Gui}; always {@code false} when detached
     */
    public boolean isFocused()
    {
        return root != null && root.getFocusedElement() == this;
    }
    /**
     * Sets the color used to draw the debug gizmo outline.
     *
     * @param color the packed ARGB color
     */
    public void setGizmoColor(int color)
    {
        gizmoColor = color;
    }

    /**
     * @return the packed ARGB color used for the debug gizmo outline
     */
    public int getGizmoColor()
    {
        return gizmoColor;
    }

    /**
     * Sets the background color drawn behind this element when its background
     * is enabled.
     *
     * @param color the packed ARGB color
     */
    public void setBackgroundColor(int color)
    {
        backgroundColor = color;
    }

    /**
     * @return the packed ARGB background color of this element
     */
    public int getBackgroundColor()
    {
        return backgroundColor;
    }

    /**
     * Sets the color used to draw the element's outline.
     *
     * @param outlineColor the packed ARGB outline color
     */
    public void setOutlineColor(int outlineColor) {
        this.outlineColor = outlineColor;
    }

    /**
     * @return the packed ARGB outline color of this element
     */
    public int getOutlineColor() {
        return outlineColor;
    }

    /**
     * Sets the thickness of the element's outline in GUI pixels.
     *
     * @param outlineThickness the new thickness
     */
    public void setOutlineThickness(int outlineThickness) {
        this.outlineThickness = outlineThickness;
    }

    /**
     * @return the outline thickness in GUI pixels
     */
    public int getOutlineThickness() {
        return outlineThickness;
    }

    /**
     * Sets whether the element draws its background fill.
     *
     * @param enableBackground {@code true} to draw the background
     */
    public void setEnableBackground(boolean enableBackground) {
        this.enableBackground = enableBackground;
    }

    /**
     * @return {@code true} if the background fill is enabled
     */
    public boolean isBackgroundEnabled() {
        return enableBackground;
    }

    /**
     * Sets whether the element draws its outline.
     *
     * @param enableOutline {@code true} to draw the outline
     */
    public void setEnableOutline(boolean enableOutline) {
        this.enableOutline = enableOutline;
    }

    /**
     * @return {@code true} if the outline is enabled
     */
    public boolean isOutlineEnabled() {
        return enableOutline;
    }



    // Hover Tooltip
    public void setHoverTooltipSupplier(Supplier<String> hoverTooltipSupplier)
    {
        hoverTooltipData.textSupplier = hoverTooltipSupplier;
    }
    public Supplier<String> getHoverTooltipSupplier()
    {
        return hoverTooltipData.textSupplier;
    }
    public void setHoverTooltipBackgroundColor(int tooltipBackgroundColor) {
        hoverTooltipData.backgroundColor = tooltipBackgroundColor;
    }
    public int getHoverTooltipBackgroundColor() {
        return hoverTooltipData.backgroundColor;
    }
    public void setHoverTooltipEnableBackground(boolean enableTooltipBackground) {
        hoverTooltipData.enableBackground = enableTooltipBackground;
    }
    public boolean isHoverTooltipBackgroundEnabled() {
        return hoverTooltipData.enableBackground;
    }
    public void setHoverTooltipTextColor(int tooltipTextColor) {
        hoverTooltipData.textColor = tooltipTextColor;
    }
    public int getHoverTooltipTextColor() {
        return hoverTooltipData.textColor;
    }
    public void setHoverTooltipBackgroundPadding(int tooltipBackgroundPadding) {
        hoverTooltipData.backgroundPadding = tooltipBackgroundPadding;
    }
    public int getHoverTooltipBackgroundPadding() {
        return hoverTooltipData.backgroundPadding;
    }
    public void setHoverTooltipFontScale(float tooltipFontScale) {
        hoverTooltipData.fontScale = tooltipFontScale;
    }
    public float getHoverTooltipFontScale() {
        return hoverTooltipData.fontScale;
    }
    public void setHoverTooltipMouseOffset(int offset) {
        tooltipHoverMouseOffset = offset;
    }
    public int getHoverTooltipMouseOffset() {
        return tooltipHoverMouseOffset;
    }
    public void setHoverTooltipMousePositionAlignment(Alignment alignment) {
        hoverTooltipData.mousePositionAlignment = alignment;
        hoverTooltipData.autoSide = false; // the caller picked the side
    }
    public Alignment getHoverTooltipMousePositionAlignment() {
        return hoverTooltipData.mousePositionAlignment;
    }
    public void setHoverTooltipData(HoverTooltipData data)
    {
        if(data == null)
            return;
        hoverTooltipData = data;
    }
    public HoverTooltipData getHoverTooltipData()
    {
        return hoverTooltipData;
    }





    public void setTooltipBackgroundColor(int tooltipBackgroundColor) {
        this.tooltipBackgroundColor = tooltipBackgroundColor;
    }
    public int getTooltipBackgroundColor() {
        return tooltipBackgroundColor;
    }
    public void setTooltipEnableBackground(boolean enableTooltipBackground) {
        this.tooltipCreateBackground = enableTooltipBackground;
    }
    public boolean isTooltipBackgroundEnabled() {
        return tooltipCreateBackground;
    }
    public void setTooltipBackgroundPadding(int tooltipBackgroundPadding) {
        this.tooltipBackgroundPadding = tooltipBackgroundPadding;
    }
    public int getTooltipBackgroundPadding() {
        return tooltipBackgroundPadding;
    }
    public void setTooltipPositionAlignment(Alignment alignment) {
        this.tooltipPositionAlingment = alignment;
    }
    public Alignment getTooltipPositionAlignment() {
        return tooltipPositionAlingment;
    }
    public void setHoverTooltipDelay(int tooltipDelay) {
        this.tooltipDelay = tooltipDelay;
    }
    public int getHoverTooltipDelay() {
        return tooltipDelay;
    }

    public void setTooltipFontScale(float tooltipFontScale) {
        this.tooltipFontScale = tooltipFontScale;
    }
    public float getTooltipFontScale() {
        return tooltipFontScale;
    }

    public void setTooltipTextColor(int tooltipTextColor) {
        this.tooltipTextColor = tooltipTextColor;
    }
    public int getTooltipTextColor() {
        return tooltipTextColor;
    }


    public void setTextColor(int textColor) {
        if (this.textColor != textColor) markDirty();
        this.textColor = textColor;
    }
    public int getTextColor() {
        return textColor;
    }
    public void setTextFontScale(float textFontScale) {
        this.textFontScale = textFontScale;
    }
    public float getTextFontScale() {
        return textFontScale;
    }

    /**
     * Hook for subclasses to render the element's background. The default
     * implementation draws the configured background fill and outline.
     */
    protected void renderBackground()
    {
        if(enableBackground)
            renderBackgroundColor();
        if(enableOutline)
            renderOutline();
    }

    /**
     * Renders the foreground (main visual content) of the element. Implemented
     * by every concrete subclass; the framework calls this from
     * {@link #renderInternal()} after applying the local transform.
     */
    protected abstract void render();

    /**
     * Hook for subclasses to render debug gizmos. The default implementation
     * draws the element's bounding box in {@link #gizmoColor}.
     */
    protected void renderGizmos()
    {
        // Draw debug infos to help debug the layout and so on
        drawOutline(0,0,bounds.width, bounds.height, gizmoColor);
    }
    protected void renderBackgroundColor()
    {
        drawRect(0,0,getWidth(), getHeight(),backgroundColor);
    }
    protected void renderOutline()
    {
        drawFrame(0,0,getWidth(),getHeight(), outlineColor,outlineThickness);
    }

    /**
     * Per-child render gate consulted by all three render passes
     * ({@code renderBackgroundInternal}, {@code renderInternal},
     * {@code renderGizmosInternal}) before recursing into a child.
     * <p>
     * Returns {@code true} by default so every child renders. Container
     * subclasses can override this to skip children that fall outside a
     * visible viewport (viewport culling), avoiding the cost of running
     * their render passes at all. The GPU scissor still clips pixels; this
     * merely skips the geometry-level work for fully off-screen children.
     *
     * @param child the child element about to be rendered
     * @return {@code true} to render the child, {@code false} to skip it
     */
    protected boolean shouldRenderChild(GuiElement child)
    {
        return true;
    }

    /**
     * Public read-only view of {@link #shouldRenderChild(GuiElement)}, e.g. whether a list row is
     * inside the list's scroll window (partially visible rows count as rendered).
     *
     * @param child one of this element's rendered children ({@link #getRenderedChilds()})
     * @return {@code true} if the render passes draw {@code child}
     */
    public final boolean isChildRendered(GuiElement child)
    {
        return shouldRenderChild(child);
    }

    /**
     * Framework hook that runs the background render pass for this element and
     * its descendants, applying the local transform on the pose stack. Called
     * by the parent {@link Gui} or parent element; subclasses normally do not
     * need to override this.
     */
    public void renderBackgroundInternal()
    {
        if(!isVisible())
            return;
        IGraphics graphics = root.getGraphics();
        graphics.pushPose();
        graphics.translate((float)getX(), (float)getY(), zPos);
        renderBackground();
        for (GuiElement child : childs) {
            if(!shouldRenderChild(child))
                continue;
            child.renderBackgroundInternal();
        }
        graphics.popPose();
    }

    /**
     * Framework hook that runs the foreground render pass for this element and
     * its descendants, applying the local transform on the pose stack.
     */
    public void renderInternal()
    {
        if(!isVisible())
            return;
        IGraphics graphics = root.getGraphics();
        graphics.pushPose();
        graphics.translate((float)getX(), (float)getY(), zPos);
        render();
        for (GuiElement child : childs) {
            if(!shouldRenderChild(child))
                continue;
            child.renderInternal();
        }
        if(isDrawnDisabled())
            drawRect(0, 0, getWidth(), getHeight(), DEFAULT_NON_INTERACTIVE_OVERLAY_COLOR);
        graphics.popPose();

    }
    /**
     * Framework hook that runs the tooltip render pass for this element and
     * its descendants. Handles the hover-tooltip delay timer and flushes any
     * tooltips queued via {@code drawTooltip*} calls.
     */
    public void renderTooltipInternal()
    {
        if(!isVisible())
            return;
        if(hoverTooltipData.textSupplier != null && isMouseOver())
        {
            if(!tooltipTimerStarted) {
                tooltipTimer.start(tooltipDelay);
                tooltipTimerStarted = true;
            }
            else if(tooltipTimer.isFinished())
            {
                String tooltip = hoverTooltipData.textSupplier.get();
                if(tooltip != null && !tooltip.isEmpty())
                {
                    Point pos = getMousePos();
                    TooltipData data = new TooltipData();
                    data.x = pos.x;
                    data.y = pos.y;
                    data.customString = tooltip;
                    data.createBackground = hoverTooltipData.enableBackground;
                    data.backgroundColor = hoverTooltipData.backgroundColor;
                    data.backgroundPadding = hoverTooltipData.backgroundPadding;
                    data.alignment = hoverTooltipData.mousePositionAlignment;
                    data.textColor = hoverTooltipData.textColor;
                    data.fontScale = hoverTooltipData.fontScale;
                    data.autoSide = hoverTooltipData.autoSide;
                    data.maxWidthFraction = hoverTooltipData.maxWidthFraction;
                    drawTooltip(data);
                }
            }
        }
        else {
            tooltipTimer.stop();
            tooltipTimerStarted = false;
        }

        IGraphics graphics = root.getGraphics();
        graphics.pushPose();
        graphics.translate((float)getX(), (float)getY(), 200.0F + zPos);
        for(TooltipData data : drawTooltipLater)
        {
            if(data.item != null)
                drawTooltipInternal(data.item, data.x, data.y);
            else if(data.component != null)
                drawText(data.component, data.x, data.y, data.textColor, data.fontScale);
            else if(data.customString != null) {
                int areaWidth = root.getScreenWidth();
                int areaHeight = root.getScreenHeight();
                String text = data.customString;
                if(data.maxWidthFraction > 0 && areaWidth > 0)
                    text = wrapText(text, (int)(data.maxWidthFraction * areaWidth / data.fontScale), graphics::getTextWidth);
                Alignment alignment = data.autoSide && areaWidth > 0
                        ? autoSideAlignment(data.alignment, globalPositon.x + data.x, areaWidth)
                        : data.alignment;

                Point size = getTextBounds(text, data.fontScale);
                int x = 0;
                int y = 0;
                switch(alignment)
                {
                    case CENTER:
                    case LEFT:
                        x = tooltipHoverMouseOffset;
                        break;
                    case RIGHT:
                        x = -tooltipHoverMouseOffset;
                        break;
                    case TOP:
                        y = tooltipHoverMouseOffset;
                        break;
                    case BOTTOM:
                        y = -tooltipHoverMouseOffset;
                        break;
                    case TOP_LEFT:
                        x = tooltipHoverMouseOffset;
                        y = tooltipHoverMouseOffset;
                        break;
                    case TOP_RIGHT:
                        x = -tooltipHoverMouseOffset;
                        y = tooltipHoverMouseOffset;
                        break;
                    case BOTTOM_LEFT:
                        x = tooltipHoverMouseOffset;
                        y = -tooltipHoverMouseOffset;
                        break;
                    case BOTTOM_RIGHT:
                        x = -tooltipHoverMouseOffset;
                        y = -tooltipHoverMouseOffset;
                        break;
                }

                Rectangle rect = getAlignedBounds(0,0, size.x, size.y, alignment,
                        data.x+x, data.y+y,0,0);
                // Screen bounds in this element's local space (pose is translated by globalPositon)
                if(areaWidth > 0 && areaHeight > 0)
                    clampToArea(rect, data.backgroundPadding, -globalPositon.x, -globalPositon.y, areaWidth, areaHeight);
                if(data.createBackground)
                {
                    drawRect(rect.x - data.backgroundPadding,
                            rect.y - data.backgroundPadding,
                            size.x + data.backgroundPadding * 2,
                            size.y + data.backgroundPadding * 2, data.backgroundColor);
                }
                drawText(text, rect.x, rect.y, data.textColor, data.fontScale);
            }
        }
        drawTooltipLater.clear();
        for (GuiElement child : childs) {
            child.renderTooltipInternal();
        }
        graphics.popPose();

    }
    /**
     * Framework hook that runs the gizmo (debug overlay) render pass for this
     * element and its descendants.
     */
    public void renderGizmosInternal()
    {
        if(!isVisible())
            return;
        IGraphics graphics = root.getGraphics();
        graphics.pushPose();
        graphics.translate((float)getX(), (float)getY(), zPos);
        renderGizmos();
        for (GuiElement child : childs) {
            if(!shouldRenderChild(child))
                continue;
            child.renderGizmosInternal();
        }
        graphics.popPose();
    }

    protected void enableGlobalScissor(Rectangle area)
    {
        root.enableScissor(area);
    }
    protected void enableScissor(int x, int y, int width, int height)
    {
        enableGlobalScissor(new Rectangle(globalPositon.x+x, globalPositon.y+y, width, height));
    }
    protected void enableScissor(Rectangle area)
    {
        enableGlobalScissor(new Rectangle(globalPositon.x+area.x, globalPositon.y+area.y, area.width, area.height));
    }
    protected void enableScissor()
    {
        enableGlobalScissor(new Rectangle(globalPositon.x, globalPositon.y, bounds.width, bounds.height));
    }

    protected void disableScissor()
    {
        root.disableScissor();
    }
    protected void scissorPause()
    {
        root.scissorPause();
    }
    protected void scissorResume()
    {
        root.scissorResume();
    }

    /**
     * Subclass hook called whenever the element's bounds, position, or layout
     * change. Subclasses use this to recompute internal sub-element placements.
     */
    protected abstract void layoutChanged();

    /**
     * Framework hook that runs a layout pass for this element and propagates
     * it to all descendants. Applies an attached {@link Layout} (if enabled)
     * before invoking {@link #layoutChanged()} and updates the cached global
     * positions of this branch.
     */
    public void layoutChangedInternal()
    {
        if(isRelayoutingThis)
            return;
        if(getGui() == null)
            return;
        if(layout != null) {
            if(layout.enabled)
                layout.apply(this);
        }
        isRelayoutingThis = true;
        layoutChanged();
        isRelayoutingThis = false;
        markDirty();

        for (GuiElement child : childs) {
            child.layoutChangedInternal();
        }
        if(rootParent == this)
        {
            updateTransform(0,0);
        }
        else {
            if(parent != null)
                updateTransform(parent.globalPositon.x, parent.globalPositon.y);
        }
    }
    private void updateTransform(int parentX, int parentY)
    {
        globalPositon.x = parentX + bounds.x;
        globalPositon.y = parentY + bounds.y;
        for(GuiElement child : childs)
        {
            child.updateTransform(globalPositon.x, globalPositon.y);
        }
    }

    /**
     * Subclass hook invoked when this element becomes the focused element on
     * its root {@link Gui}. The default implementation does nothing.
     */
    public void focusGained()
    {

    }

    /**
     * Subclass hook invoked when this element loses focus. The default
     * implementation does nothing.
     */
    public void focusLost()
    {

    }
    /**
     * Checks whether the given global point lies inside this element's bounds,
     * taking parent bounds into account (i.e. a point that is inside this
     * element but clipped by an ancestor returns {@code false}).
     *
     * @param globalPosX the x coordinate in global GUI space
     * @param globalPosY the y coordinate in global GUI space
     * @return {@code true} if the point is over this element and visible
     *         through all ancestors
     */
    public boolean isOver(int globalPosX, int globalPosY) {
        if(parent != null && !parent.isOver(globalPosX, globalPosY))
            return false;
        return isOverIgoreParents(globalPosX, globalPosY);
    }

    /**
     * Checks whether the given global point lies inside this element's bounds,
     * ignoring whether ancestors might clip the point.
     *
     * @param globalPosX the x coordinate in global GUI space
     * @param globalPosY the y coordinate in global GUI space
     * @return {@code true} if the point is inside this element's local bounds
     *
     * @deprecated Use {@link #isOverIgnoreParents(int, int)} instead.
     */
    @Deprecated
    public boolean isOverIgoreParents(int globalPosX, int globalPosY) {
        return (globalPosX - globalPositon.x) >= 0 && (globalPosX - globalPositon.x) < bounds.width &&
                (globalPosY - globalPositon.y) >= 0 && (globalPosY - globalPositon.y) < bounds.height;
    }

    /**
     * Checks whether the given global point lies inside this element's bounds,
     * ignoring whether ancestors might clip the point.
     *
     * @param globalPosX the x coordinate in global GUI space
     * @param globalPosY the y coordinate in global GUI space
     * @return {@code true} if the point is inside this element's local bounds
     */
    public boolean isOverIgnoreParents(int globalPosX, int globalPosY) {
        return isOverIgoreParents(globalPosX, globalPosY);
    }

    /**
     * @return {@code true} if the mouse is currently over this element (and not
     *         clipped by an ancestor); always {@code false} when the element is
     *         detached
     */
    public boolean isMouseOver() {
        if (root == null) return false;
        return isOver(root.getMousePosX(), root.getMousePosY());
    }

    /**
     * @return {@code true} if the mouse is over this element's local bounds,
     *         ignoring ancestor clipping; always {@code false} when the element
     *         is detached
     */
    public boolean isMouseOverIgnoreParents() {
        if (root == null) return false;
        return isOverIgoreParents(root.getMousePosX(), root.getMousePosY());
    }

    /**
     * Called when the mouse is clicked
     * @param button The mouse button that was clicked
     */
    protected void mouseClicked(int button) {
    }

    /**
     * Called when the mouse is clicked over the element
     * @param button The mouse button that was clicked
     * @see InputConstants#MOUSE_BUTTON_LEFT
     * @return true if the click was consumed, false otherwise
     */
    protected boolean mouseClickedOverElement(int button) {
        return false;
    }

    /**
     * Called when the mouse is dragged
     * @see InputConstants#MOUSE_BUTTON_LEFT
     * @param button The mouse button that was dragged
     * @param deltaX The change in the x position of the mouse
     * @param deltaY The change in the y position of the mouse
     * @return true if the drag was consumed, false otherwise
     */
    protected boolean mouseDragged(int button, double deltaX, double deltaY) {
        return false;
    }

    /**
     * Called when the mouse is released
     * @see InputConstants#MOUSE_BUTTON_LEFT
     * @param button The mouse button that was released
     */
    protected void mouseReleased(int button) {
    }

    /**
     * Called when the mouse is released over the element
     * @see InputConstants#MOUSE_BUTTON_LEFT
     * @param button The mouse button that was released
     * @return true if the release was consumed, false otherwise
     */
    protected boolean mouseReleasedOverElement(int button) {
        return false;
    }

    /**
     * Called when the mouse is scrolled
     * @param delta The amount of scrolling, positive for scrolling up, negative for scrolling down
     */
    protected void mouseScrolled(double delta) {
    }

    /**
     * Called when the mouse is scrolled over the element
     * @param delta The amount of scrolling, positive for scrolling up, negative for scrolling down
     * @return true if the scroll was consumed, false otherwise
     */
    protected boolean mouseScrolledOverElement(double delta) {
        return false;
    }

    /**
     * Called when a key is pressed
     * @param keyCode The key code of the pressed key
     *                @see InputConstants
     * @param scanCode The scan code of the pressed key
     * @param modifiers The modifiers that were pressed (e.g. shift, ctrl, alt)
     * @return true if the key press was consumed, false otherwise
     */
    protected boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return false;
    }

    /**
     * Called when a character is typed
     * @param codePoint The character that was typed
     * @param modifiers The modifiers that were pressed (e.g. shift, ctrl, alt)
     * @return true if the character was consumed, false otherwise
     */
    protected boolean charTyped(char codePoint, int modifiers) {
        return false;
    }


    /**
     * Checks if the the keyboard key is pressed down.
     * @see InputConstants
     *
     * @return true if the given key is pressed
     */
    protected boolean isKeyPressed(int keyCode)
    {
        if (getRoot() == null) return false;
        return getRoot().getInputProvider().isKeyDown(keyCode);
    }
    protected boolean isControlPressed()
    {
        if (getRoot() == null) return false;
        return getRoot().getInputProvider().isKeyDown(InputConstants.KEY_LEFT_CONTROL);
    }
    protected boolean isShiftPressed()
    {
        if (getRoot() == null) return false;
        return getRoot().getInputProvider().isKeyDown(InputConstants.KEY_LEFT_SHIFT);
    }
    protected boolean isAltPressed()
    {
        if (getRoot() == null) return false;
        return getRoot().getInputProvider().isKeyDown(InputConstants.KEY_LEFT_ALT);
    }
    /**
     * Polls the OS for the state of a specific mouse button.
     *
     * @param button the mouse button code (see {@link InputConstants})
     * @return {@code true} if the button is currently held;
     *         always {@code false} when the element is detached
     */
    public boolean isMouseButtonDown(int button)
    {
        if (getRoot() == null) return false;
        return getRoot().getInputProvider().isMouseButtonDown(button);
    }

    /**
     * @return {@code true} if the left mouse button is currently held;
     *         always {@code false} when the element is detached
     */
    public boolean isLeftMouseButtonDown()
    {
        if (getRoot() == null) return false;
        return getRoot().getInputProvider().isMouseButtonDown(InputConstants.MOUSE_BUTTON_LEFT);
    }

    /**
     * @return {@code true} if the right mouse button is currently held;
     *         always {@code false} when the element is detached
     */
    public boolean isRightMouseButtonDown()
    {
        if (getRoot() == null) return false;
        return getRoot().getInputProvider().isMouseButtonDown(InputConstants.MOUSE_BUTTON_RIGHT);
    }

    /**
     * @return {@code true} if the middle mouse button is currently held;
     *         always {@code false} when the element is detached
     */
    public boolean isMiddleMouseButtonDown()
    {
        if (getRoot() == null) return false;
        return getRoot().getInputProvider().isMouseButtonDown(InputConstants.MOUSE_BUTTON_MIDDLE);
    }


    public boolean mouseClickedInternal(int button, boolean isOverParent)
    {
        if(!isEnabled || !isInteractive)
            return false;
        isOverParent &= isMouseOver();
        boolean consumed = false;
        for(GuiElement child : List.copyOf(childs))
        {
            if(child.parent != this) continue; // detached by an earlier callback (MU-195)
            if(child.mouseClickedInternal(button, isOverParent && !consumed)) {
                consumed = true;
            }
        }
        mouseClicked(button);
        if (isOverParent && !consumed)
            return mouseClickedOverElement(button);
        return consumed;
    }
    public boolean mouseReleasedInternal(int button, boolean isOverParent)
    {
        if(!isEnabled || !isInteractive)
            return false;
        isOverParent &= isMouseOver();
        boolean consumed = false;
        for(GuiElement child : List.copyOf(childs))
        {
            if(child.parent != this) continue; // detached by an earlier callback (MU-195)
            if(child.mouseReleasedInternal(button, isOverParent && !consumed))
                consumed = true;
        }

        mouseReleased(button);
        if (isOverParent && !consumed)
            return mouseReleasedOverElement(button);

        return consumed;
    }
    public boolean mouseDraggedInternal(int button, double deltaX, double deltaY)
    {
        if(!isEnabled || !isInteractive)
            return false;
        for(GuiElement child : List.copyOf(childs))
        {
            if(child.parent != this) continue; // detached by an earlier callback (MU-195)
            if(child.mouseDraggedInternal(button, deltaX, deltaY))
                return true;
        }
        return mouseDragged(button, deltaX, deltaY);
    }
    public boolean mouseScrolledInternal(double delta, boolean isOverParent)
    {
        if(!isEnabled || !isInteractive)
            return false;
        isOverParent &= isMouseOver();
        boolean consumed = false;
        for(GuiElement child : List.copyOf(childs))
        {
            if(child.parent != this) continue; // detached by an earlier callback (MU-195)
            if(child.mouseScrolledInternal(delta, isOverParent && !consumed))
                consumed = true;
        }
        mouseScrolled(delta);
        if (isOverParent && !consumed)
            return mouseScrolledOverElement(delta);
        return consumed;
    }
    public boolean keyPressedInternal(int keyCode, int scanCode, int modifiers)
    {
        if(!isEnabled || !isInteractive)
            return false;
        for(GuiElement child : List.copyOf(childs))
        {
            if(child.parent != this) continue; // detached by an earlier callback (MU-195)
            if(child.keyPressedInternal(keyCode, scanCode, modifiers))
                return true;
        }
        return keyPressed(keyCode, scanCode, modifiers);
    }
    public boolean charTypedInternal(char codePoint, int modifiers)
    {
        if(!isEnabled || !isInteractive)
            return false;
        for(GuiElement child : List.copyOf(childs))
        {
            if(child.parent != this) continue; // detached by an earlier callback (MU-195)
            if(child.isEnabled() && child.charTypedInternal(codePoint, modifiers))
                return true;
        }
        return charTyped(codePoint, modifiers);
    }



    /**
     * @return the {@link IGraphics} wrapper of this element's root
     * @throws NullPointerException if this element has no root
     */
    public IGraphics getGraphics() {
        return root.getGraphics();
    }

    public void graphicsPushPose() {
        root.pushPose();
    }
    public void graphicsPopPose() {
        root.popPose();
    }
    public void graphicsTranslate(float x, float y, float z) {
        root.translate(x, y, z);
    }
    public void graphicsTranslate(float x, float y) {
        root.translate(x, y, 0);
    }
    public void graphicsScale(float x, float y, float z)
    {
        root.scale(x, y, z);
    }
    public void graphicsScale(float x, float y)
    {
        root.scale(x, y, 1.0f);
    }
    public void graphicMulPose(Quaternionf quaternion)
    {
        root.mulPose(quaternion);
    }
    public void graphicsRotateAround(Quaternionf quaternion, float x, float y, float z)
    {
        root.rotateAround(quaternion, x, y, z);
    }
    /**
     * @return the {@link Gui} root of this element, or {@code null} if detached
     */
    public Gui getGui()
    {
        return root;
    }


    /**
     * @return the mouse x position relative to this element's local origin;
     *         returns {@code 0} when the element is detached
     */
    public int getMouseX() {
        return root != null ? root.getMousePosX()-globalPositon.x : 0;
    }

    /**
     * @return the mouse y position relative to this element's local origin;
     *         returns {@code 0} when the element is detached
     */
    public int getMouseY() {
        return root != null ? root.getMousePosY()-globalPositon.y : 0;
    }

    /**
     * @return the mouse position relative to this element's local origin
     */
    public Point getMousePos()
    {
        return new Point(getMouseX(), getMouseY());
    }

    /**
     * @return the mouse x position in global GUI coordinates; returns {@code 0}
     *         when the element is detached
     */
    public int getMouseXGlobal() {
        return root != null ? root.getMousePosX() : 0;
    }

    /**
     * @return the mouse y position in global GUI coordinates; returns {@code 0}
     *         when the element is detached
     */
    public int getMouseYGlobal() {
        return root != null ? root.getMousePosY() : 0;
    }

    /**
     * @return the mouse position in global GUI coordinates
     */
    public Point getMousePosGlobal()
    {
        return new Point(getMouseXGlobal(), getMouseYGlobal());
    }

    /**
     * Moves the OS-level cursor to the given position relative to this
     * element's local origin.
     *
     * @param x the local x position
     * @param y the local y position
     */
    public void setMousePos(int x, int y)
    {
        root.moveMouseToPos(x + globalPositon.x, globalPositon.y + y);
    }

    /**
     * Moves the OS-level cursor to the given position in global GUI
     * coordinates.
     *
     * @param x the global x position
     * @param y the global y position
     */
    public void setMousePosGlobal(int x, int y)
    {
        root.moveMouseToPos(x, y);
    }

    /**
     * @return the partial tick value of the current frame from the root
     */
    public float getPartialTick() {
        return root.getPartialTick();
    }

    protected void setParent(GuiElement parent, GuiElement rootParent)
    {
        this.parent = parent;
        this.rootParent = rootParent;
        for(GuiElement child : childs)
        {
            child.setParent(this, rootParent);
        }
    }
    /**
     * Adds a child element to this element. If the child already has a parent,
     * it is first detached from that parent. The child's root and parent
     * references are updated, and a layout pass is triggered.
     *
     * @param el the child element to add
     */
    public void addChild(GuiElement el)
    {
        if(el.getParent() != null)
        {
            el.getParent().removeChild(el);
        }
        el.setRoot(root);
        el.setParent(this, rootParent);
        childs.add(el);
        layoutChangedInternal();
    }

    /**
     * Removes a child element from this element, clearing its parent and root
     * references and triggering a layout pass.
     *
     * @param el the child element to remove
     */
    public void removeChild(GuiElement el)
    {
        el.setRoot(null);
        el.setParent(null, el);
        childs.remove(el);
        layoutChangedInternal();
    }

    /**
     * Removes every child element, clearing their parent and root references
     * and triggering a layout pass.
     */
    public void removeChilds()
    {
        for(GuiElement child : childs)
        {
            child.setRoot(null);
            child.setParent(null, child);
        }
        childs.clear();
        layoutChangedInternal();
    }

    /**
     * @return the live list of children for this element
     */
    public List<GuiElement> getChilds()
    {
        return childs;
    }

    /**
     * @return a read-only view of the children this element actually draws and
     *         routes input to (the render/input/layout tree). Unlike
     *         {@link #getChilds()}, which subclasses may override to return a
     *         logical view (e.g. a list's items or an empty list for tabs),
     *         this always returns the real child list.
     */
    public List<GuiElement> getRenderedChilds()
    {
        return Collections.unmodifiableList(childs);
    }

    public List<GuiElement> getSerializableChildren() {
        return childs;
    }



    /**
     * @return this element's local x position
     */
    public int getX() {
        return bounds.x;
    }

    /**
     * @return this element's local y position
     */
    public int getY() {
        return bounds.y;
    }

    /**
     * @return this element's local z position
     */
    public float getZ() {
        return zPos;
    }

    /**
     * @return this element's local (x, y) position
     */
    public Point getPosition()
    {
        return new Point(bounds.x, bounds.y);
    }

    /**
     * @return this element's width in GUI pixels
     */
    public int getWidth() {
        return bounds.width;
    }

    /**
     * @return this element's height in GUI pixels
     */
    public int getHeight() {
        return bounds.height;
    }

    /**
     * @return this element's size as a {@link Point} (width, height)
     */
    public Point getSize()
    {
        return new Point(bounds.width, bounds.height);
    }

    /**
     * Sets the element's local x position and triggers a layout pass.
     *
     * @param x the new x position
     */
    public void setX(int x) {
        bounds.x = x;
        layoutChangedInternal();
    }

    /**
     * Sets the element's local y position and triggers a layout pass.
     *
     * @param y the new y position
     */
    public void setY(int y) {
        bounds.y = y;
        layoutChangedInternal();
    }

    /**
     * Sets the element's local z position. Does not trigger a layout pass.
     *
     * @param z the new z position
     */
    public void setZ(float z) {
        zPos = z;
    }

    /**
     * Sets the element's local position and triggers a layout pass.
     *
     * @param x the new x position
     * @param y the new y position
     */
    public void setPosition(int x, int y)
    {
        bounds.x = x;
        bounds.y = y;
        layoutChangedInternal();
    }

    /**
     * Sets the element's local position and triggers a layout pass.
     *
     * @param pos the new position
     */
    public void setPosition(Point pos)
    {
        bounds.x = pos.x;
        bounds.y = pos.y;
        layoutChangedInternal();
    }

    /**
     * Sets the element's width and triggers a layout pass.
     *
     * @param width the new width in GUI pixels
     */
    public void setWidth(int width) {
        bounds.width = width;
        layoutChangedInternal();
    }

    /**
     * Sets the element's height and triggers a layout pass.
     *
     * @param height the new height in GUI pixels
     */
    public void setHeight(int height) {
        bounds.height = height;
        layoutChangedInternal();
    }

    /**
     * Sets the element's size and triggers a layout pass.
     *
     * @param width  the new width in GUI pixels
     * @param height the new height in GUI pixels
     */
    public void setSize(int width, int height)
    {
        bounds.width = width;
        bounds.height = height;
        layoutChangedInternal();
    }

    /**
     * Sets the element's size and triggers a layout pass.
     *
     * @param size the new size as a {@link Point} (x = width, y = height)
     */
    public void setSize(Point size)
    {
        bounds.width = size.x;
        bounds.height = size.y;
        layoutChangedInternal();
    }

    /**
     * Sets the element's local bounds and triggers a layout pass.
     *
     * @param rect the new bounds
     */
    public void setBounds(Rectangle rect)
    {
        bounds.x = rect.x;
        bounds.y = rect.y;
        bounds.width = rect.width;
        bounds.height = rect.height;
        layoutChangedInternal();
    }

    /**
     * Sets the element's local bounds and triggers a layout pass.
     *
     * @param x      the new x position
     * @param y      the new y position
     * @param width  the new width in GUI pixels
     * @param height the new height in GUI pixels
     */
    public void setBounds(int x, int y, int width, int height)
    {
        bounds.x = x;
        bounds.y = y;
        bounds.width = width;
        bounds.height = height;
        layoutChangedInternal();
    }

    /**
     * @return the y coordinate of the top edge of this element (alias for
     *         {@link #getY()})
     */
    public int getTop()
    {
        return bounds.y;
    }

    /**
     * @return the y coordinate of the bottom edge of this element
     */
    public int getBottom()
    {
        return bounds.y+bounds.height;
    }

    /**
     * @return the x coordinate of the left edge of this element (alias for
     *         {@link #getX()})
     */
    public int getLeft()
    {
        return bounds.x;
    }

    /**
     * @return the x coordinate of the right edge of this element
     */
    public int getRight()
    {
        return bounds.x+bounds.width;
    }

    /**
     * @return the live local bounds rectangle of this element
     */
    public Rectangle getBounds()
    {
        return bounds;
    }

    /**
     * @return the live global position of this element (top-left corner in
     *         global GUI coordinates)
     *
     * @deprecated Use {@link #getGlobalPosition()} instead.
     */
    @Deprecated
    public Point getGlobalPositon()
    {
        return globalPositon;
    }

    /**
     * @return the live global position of this element (top-left corner in
     *         global GUI coordinates)
     */
    public Point getGlobalPosition()
    {
        return getGlobalPositon();
    }
    public Rectangle getChildFrame()
    {
        Rectangle frame = new Rectangle(0,0,0,0);
        var localChilds = getChilds();
        for (GuiElement child : localChilds) {
            Rectangle childFrame = child.getChildFrame();
            if(childFrame.x < frame.x)
                frame.x = childFrame.x;
            if(childFrame.y < frame.y)
                frame.y = childFrame.y;
            if(childFrame.x+childFrame.width > frame.x+frame.width)
                frame.width = childFrame.x+childFrame.width-frame.x;
            if(childFrame.y+childFrame.height > frame.y+frame.height)
                frame.height = childFrame.y+childFrame.height-frame.y;
        }
        return frame;
    }

    /**
     * Returns the rendered width of a single line of text using this element's
     * current text font scale.
     *
     * @param text the text to measure
     * @return the width in GUI pixels
     */
    public int getTextWidth(String text)
    {
        IGraphics g = (root != null) ? root.getGraphics() : Gui.getFallbackGraphics();
        return (int)((float)g.getTextWidth(text) * textFontScale);
    }

    /**
     * @return the line height of the default font scaled by this element's
     *         text font scale
     */
    public int getTextHeight()
    {
        IGraphics g = (root != null) ? root.getGraphics() : Gui.getFallbackGraphics();
        return (int)((float)g.getFontLineHeight() * textFontScale);
    }

    /**
     * Aligns this element's bounds within the given rectangle, preserving its
     * current size.
     *
     * @param alignment the desired alignment within the rectangle
     * @param x         the x position of the alignment rectangle
     * @param y         the y position of the alignment rectangle
     * @param width     the width of the alignment rectangle
     * @param height    the height of the alignment rectangle
     */
    public void applyAlignment(Alignment alignment, int x, int y, int width, int height) {
        var b = getBounds();
        Rectangle bounds = getAlignedBounds(b.x, b.y ,b.width ,b.height , alignment, x, y, width, height);
        setBounds(bounds);
    }


    /**
     * Takes a rectangle1 defined by "x1", "y1", "width1", "height1" and a rectangle2 defined by "x2", "y2", "width2", "height2" and then returns a rectangle
     * that is the same size as rectangle1 but moved inside rectangle2 according to the specified alignment.
     * It moves the rectangle1 inside rectangle2 so that it is aligned according to the specified alignment.
     *
     * @param x1        the x position of the rectangle being aligned
     * @param y1        the y position of the rectangle being aligned
     * @param width1    the width of the rectangle being aligned
     * @param height1   the height of the rectangle being aligned
     * @param alignment the alignment to apply within the second rectangle
     * @param x2        the x position of the alignment rectangle
     * @param y2        the y position of the alignment rectangle
     * @param width2    the width of the alignment rectangle
     * @param height2   the height of the alignment rectangle
     * @return The new bounds of the rectangle, aligned according to the specified alignment.
     */
    public static Rectangle getAlignedBounds(int x1, int y1, int width1, int height1, Alignment alignment, int x2, int y2, int width2, int height2) {
        Rectangle bounds = new Rectangle(x1, y1, width1, height1);
        int xCenter = x2+(width2 - width1) / 2;
        int yCenter = y2+(height2 - height1) / 2;
        switch (alignment) {
            case CENTER:
                bounds.x = xCenter;
                bounds.y = yCenter;
                break;
            case LEFT:
                bounds.x = x2;
                bounds.y = yCenter;
                break;
            case RIGHT:
                bounds.x = width2 - bounds.width+x2;
                bounds.y = yCenter;
                break;
            case TOP:
                bounds.x = xCenter;
                bounds.y = y2;
                break;
            case BOTTOM:
                bounds.x = xCenter;
                bounds.y = height2 - bounds.height+y2;
                break;
            case TOP_LEFT:
                bounds.x = x2;
                bounds.y = y2;
                break;
            case TOP_RIGHT:
                bounds.x = width2 - bounds.width+x2;
                bounds.y = y2;
                break;
            case BOTTOM_LEFT:
                bounds.x = x2;
                bounds.y = height2 - bounds.height+y2;
                break;
            case BOTTOM_RIGHT:
                bounds.x = width2 - bounds.width+x2;
                bounds.y = height2 - bounds.height+y2;
                break;
        }
        return bounds;
    }

    /**
     * Tooltip side for {@link HoverTooltipData#autoSide}: keeps the vertical part of
     * {@code alignment} and opens the tooltip to the right of {@code anchorX} when it
     * lies in the left half of {@code areaWidth}, to the left otherwise.
     *
     * @param alignment the configured tooltip alignment
     * @param anchorX   the anchor (mouse) x, in the same space as {@code areaWidth}
     * @param areaWidth the width of the area the anchor lies in (starting at 0)
     * @return the alignment with the horizontal part replaced
     */
    public static Alignment autoSideAlignment(Alignment alignment, int anchorX, int areaWidth) {
        boolean openLeft = anchorX > areaWidth / 2;
        return switch (alignment) {
            case TOP, TOP_LEFT, TOP_RIGHT -> openLeft ? Alignment.TOP_RIGHT : Alignment.TOP_LEFT;
            case BOTTOM, BOTTOM_LEFT, BOTTOM_RIGHT -> openLeft ? Alignment.BOTTOM_RIGHT : Alignment.BOTTOM_LEFT;
            default -> openLeft ? Alignment.RIGHT : Alignment.LEFT;
        };
    }

    /**
     * Shifts {@code rect} so that it, grown by {@code padding} on every side, lies
     * inside the given area. A box larger than the area is pinned to its top/left edge.
     *
     * @param rect       the rectangle to move (modified in place)
     * @param padding    extra margin around {@code rect} that must stay inside too
     * @param areaX      the x position of the area
     * @param areaY      the y position of the area
     * @param areaWidth  the width of the area
     * @param areaHeight the height of the area
     */
    public static void clampToArea(Rectangle rect, int padding, int areaX, int areaY, int areaWidth, int areaHeight) {
        rect.x = Math.max(areaX, Math.min(rect.x - padding, areaX + areaWidth - rect.width - 2 * padding)) + padding;
        rect.y = Math.max(areaY, Math.min(rect.y - padding, areaY + areaHeight - rect.height - 2 * padding)) + padding;
    }

    /**
     * Greedy word wrap: breaks each line of {@code text} at spaces so no line is wider
     * than {@code maxWidth}. Existing {@code '\n'} breaks are kept; a word wider than
     * {@code maxWidth} is split by character (at least one character per line).
     *
     * @param text     the text to wrap (may contain {@code '\n'})
     * @param maxWidth the maximum line width, in the units of {@code width}
     * @param width    measures a single line
     * @return the wrapped text, lines joined with {@code '\n'}
     */
    public static String wrapText(String text, int maxWidth, ToIntFunction<String> width) {
        StringBuilder out = new StringBuilder();
        String[] paragraphs = text.split("\n", -1);
        for (int p = 0; p < paragraphs.length; p++) {
            if (p > 0) out.append('\n');
            String line = null;
            for (String word : paragraphs[p].split(" ", -1)) {
                String candidate = line == null ? word : line + " " + word;
                if (width.applyAsInt(candidate) <= maxWidth) {
                    line = candidate;
                    continue;
                }
                if (line != null) out.append(line).append('\n');
                line = word;
                // ponytail: splits by UTF-16 char, so a surrogate pair or a §-format code can be cut at a forced break
                while (line.length() > 1 && width.applyAsInt(line) > maxWidth) {
                    int cut = 1;
                    while (cut < line.length() - 1 && width.applyAsInt(line.substring(0, cut + 1)) <= maxWidth) cut++;
                    out.append(line, 0, cut).append('\n');
                    line = line.substring(cut);
                }
            }
            out.append(line);
        }
        return out.toString();
    }



    public void drawText(String text, int x, int y, int color)
    {
        root.drawText(text, x,y, color, textFontScale);
    }
    public void drawText(String text, int x, int y)
    {
        drawText(text, x, y, textColor, textFontScale);
    }
    public void drawText(String text, Point pos, int color)
    {
        drawText(text, pos.x, pos.y, color, textFontScale);
    }
    public void drawText(String text, Point pos)
    {
        drawText(text, pos.x, pos.y, textColor, textFontScale);
    }
    public void drawText(Component text, int x, int y, int color)
    {
        root.drawText(text, x, y, color, textFontScale);
    }
    public void drawText(Component text, int x, int y)
    {
        drawText(text, x, y, textColor, textFontScale);
    }
    public void drawText(Component text, Point pos, int color)
    {
        drawText(text, pos.x, pos.y, color, textFontScale);
    }
    public void drawText(Component text, Point pos)
    {
        drawText(text, pos.x, pos.y, textColor, textFontScale);
    }
    public void drawText(Component text, int x, int y, int color, boolean dropShadow)
    {
        root.drawText(text, x, y, color, dropShadow, textFontScale);
    }
    public void drawText(Component text, int x, int y, boolean dropShadow)
    {
        drawText(text, x, y, textColor, dropShadow, textFontScale);
    }
    public void drawText(Component text, Point pos, int color, boolean dropShadow)
    {
        drawText(text, pos.x, pos.y, color, dropShadow, textFontScale);
    }
    public void drawText(Component text, Point pos, boolean dropShadow)
    {
        drawText(text, pos.x, pos.y, textColor, dropShadow, textFontScale);
    }
    public void drawText(String text, Point pos, Alignment posAlignment)
    {
        Point size = getTextBounds(text);
        Rectangle rect = getAlignedBounds(0,0, size.x, size.y, posAlignment,
                pos.x, pos.y,0,0);
        drawText(text, rect.x, rect.y, textColor, textFontScale);
    }
    public void drawText(String text, int x, int y, Alignment posAlignment)
    {
        Point size = getTextBounds(text);
        Rectangle rect = getAlignedBounds(0,0, size.x, size.y, posAlignment,
                x, y,0,0);
        drawText(text, rect.x, rect.y, textColor, textFontScale);
    }
    public void drawText(String text, Point pos, int color, Alignment posAlignment)
    {
        Point size = getTextBounds(text);
        Rectangle rect = getAlignedBounds(0,0, size.x, size.y, posAlignment,
                pos.x, pos.y,0,0);
        drawText(text, rect.x, rect.y, color, textFontScale);
    }
    public void drawText(String text, int x, int y, int color, Alignment posAlignment)
    {
        Point size = getTextBounds(text);
        Rectangle rect = getAlignedBounds(0,0, size.x, size.y, posAlignment,
                x, y,0,0);
        drawText(text, rect.x, rect.y, color, textFontScale);
    }
    public void drawText(Component text, Point pos, boolean dropShadow, Alignment posAlignment)
    {
        Point size = getTextBounds(text.getString());
        Rectangle rect = getAlignedBounds(0,0, size.x, size.y, posAlignment,
                pos.x, pos.y,0,0);
        drawText(text, rect.x, rect.y, textColor, dropShadow, textFontScale);
    }
    public void drawText(Component text, int x, int y, boolean dropShadow, Alignment posAlignment)
    {
        Point size = getTextBounds(text.getString());
        Rectangle rect = getAlignedBounds(0,0, size.x, size.y, posAlignment,
                x, y,0,0);
        drawText(text, rect.x, rect.y, textColor, dropShadow, textFontScale);
    }
    public void drawText(Component text, Point pos, int color, boolean dropShadow, Alignment posAlignment)
    {
        Point size = getTextBounds(text.getString());
        Rectangle rect = getAlignedBounds(0,0, size.x, size.y, posAlignment,
                pos.x, pos.y,0,0);
        drawText(text, rect.x, rect.y, color, dropShadow, textFontScale);
    }
    public void drawText(Component text, int x, int y, int color, boolean dropShadow, Alignment posAlignment)
    {
        Point size = getTextBounds(text.getString());
        Rectangle rect = getAlignedBounds(0,0, size.x, size.y, posAlignment,
                x, y,0,0);
        drawText(text, rect.x, rect.y, color, dropShadow, textFontScale);
    }


    public void drawText(String text, int x, int y, int color, float fontScale)
    {
        root.drawText(text, x,y, color, fontScale);
    }
    public void drawText(String text, int x, int y, float fontScale)
    {
        drawText(text, x, y, textColor, fontScale);
    }
    public void drawText(String text, Point pos, int color, float fontScale)
    {
        drawText(text, pos.x, pos.y, color, fontScale);
    }
    public void drawText(String text, Point pos, float fontScale)
    {
        drawText(text, pos.x, pos.y, textColor, fontScale);
    }

    public void drawText(Component text, int x, int y, int color, float fontScale)
    {
        root.drawText(text, x, y, color, fontScale);
    }
    public void drawText(Component text, int x, int y, float fontScale)
    {
        drawText(text, x, y, textColor, fontScale);
    }
    public void drawText(Component text, Point pos, int color, float fontScale)
    {
        drawText(text, pos.x, pos.y, color, fontScale);
    }
    public void drawText(Component text, Point pos, float fontScale)
    {
        drawText(text, pos.x, pos.y, textColor, fontScale);
    }
    public void drawText(Component text, int x, int y, int color, boolean dropShadow, float fontScale)
    {
        root.drawText(text, x, y, color, dropShadow, fontScale);
    }
    public void drawText(Component text, int x, int y, boolean dropShadow, float fontScale)
    {
        drawText(text, x, y, textColor, dropShadow, fontScale);
    }
    public void drawText(Component text, Point pos, int color, boolean dropShadow, float fontScale)
    {
        drawText(text, pos.x, pos.y, color, dropShadow, fontScale);
    }
    public void drawText(Component text, Point pos, boolean dropShadow, float fontScale)
    {
        drawText(text, pos.x, pos.y, textColor, dropShadow, fontScale);
    }
    public void drawText(String text, Point pos, Alignment posAlignment, float fontScale)
    {
        Point size = getTextBounds(text, fontScale);
        Rectangle rect = getAlignedBounds(0,0, size.x, size.y, posAlignment,
                pos.x, pos.y,0,0);
        drawText(text, rect.x, rect.y, fontScale);
    }
    public void drawText(String text, int x, int y, Alignment posAlignment, float fontScale)
    {
        Point size = getTextBounds(text, fontScale);
        Rectangle rect = getAlignedBounds(0,0, size.x, size.y, posAlignment,
                x, y,0,0);
        drawText(text, rect.x, rect.y, fontScale);
    }
    public void drawText(String text, Point pos, int color, Alignment posAlignment, float fontScale)
    {
        Point size = getTextBounds(text, fontScale);
        Rectangle rect = getAlignedBounds(0,0, size.x, size.y, posAlignment,
                pos.x, pos.y,0,0);
        drawText(text, rect.x, rect.y, color, fontScale);
    }
    public void drawText(String text, int x, int y, int color, Alignment posAlignment, float fontScale)
    {
        Point size = getTextBounds(text, fontScale);
        Rectangle rect = getAlignedBounds(0,0, size.x, size.y, posAlignment,
                x, y,0,0);
        drawText(text, rect.x, rect.y, color, fontScale);
    }
    public void drawText(Component text, Point pos, boolean dropShadow, Alignment posAlignment, float fontScale)
    {
        Point size = getTextBounds(text.getString(), fontScale);
        Rectangle rect = getAlignedBounds(0,0, size.x, size.y, posAlignment,
                pos.x, pos.y,0,0);
        drawText(text, rect.x, rect.y, textColor, dropShadow, fontScale);
    }
    public void drawText(Component text, int x, int y, boolean dropShadow, Alignment posAlignment, float fontScale)
    {
        Point size = getTextBounds(text.getString(), fontScale);
        Rectangle rect = getAlignedBounds(0,0, size.x, size.y, posAlignment,
                x, y,0,0);
        drawText(text, rect.x, rect.y, textColor, dropShadow, fontScale);
    }
    public void drawText(Component text, Point pos, int color, boolean dropShadow, Alignment posAlignment, float fontScale)
    {
        Point size = getTextBounds(text.getString(), fontScale);
        Rectangle rect = getAlignedBounds(0,0, size.x, size.y, posAlignment,
                pos.x, pos.y,0,0);
        drawText(text, rect.x, rect.y, color, dropShadow, fontScale);
    }
    public void drawText(Component text, int x, int y, int color, boolean dropShadow, Alignment posAlignment, float fontScale)
    {
        Point size = getTextBounds(text.getString(), fontScale);
        Rectangle rect = getAlignedBounds(0,0, size.x, size.y, posAlignment,
                x, y,0,0);
        drawText(text, rect.x, rect.y, color, dropShadow, fontScale);
    }






    public void drawLine(int x1, int y1, int x2, int y2, float thickness, int color)
    {
        root.drawLine(x1,y1,x2,y2,thickness, color);
    }
    public void drawLine(Point start, Point end, float thickness,int color)
    {
        drawLine(start.x, start.y, end.x, end.y, thickness, color);
    }
    public void drawLine(Point start, Point end, float thickness)
    {
        drawLine(start.x, start.y, end.x, end.y, thickness, 0xFFFFFFFF);
    }
    public void drawLine(Point start, Point end)
    {
        drawLine(start.x, start.y, end.x, end.y, 1, 0xFFFFFFFF);
    }

    public void drawVertexBuffer_QUADS(VertexBuffer buffer)
    {
        root.drawVertexBuffer_QUADS(buffer);
    }

    public void drawCross(int x, int y, int size, int color)
    {
        drawRect(x - size, y, size * 2 + 1, 1, color);
        drawRect(x, y - size, 1, size * 2 + 1, color);
    }

    /**
     *   ╔═
     */
    public void drawCornerTL(int x, int y, int size, int color)
    {
        drawRect(x, y, size, 1, color);
        drawRect(x , y, 1, size, color);
    }

    /**
     *   ═╗
     */
    public void drawCornerTR(int x, int y, int size, int color)
    {
        drawRect(x - size+1, y, size, 1, color);
        drawRect(x, y, 1, size, color);
    }

    /**
     *   ╚═
     */
    public void drawCornerBL(int x, int y, int size, int color)
    {
        drawRect(x, y, size, 1, color);
        drawRect(x , y-size+1, 1, size, color);
    }

    /**
     *   ═╝
     */
    public void drawCornerBR(int x, int y, int size, int color)
    {
        drawRect(x - size+1, y, size, 1, color);
        drawRect(x , y- size+1, 1, size, color);
    }



    public void drawRect(int x,int y, int width, int height, int color)
    {
        root.drawRect(x,y,width, height, color);
    }
    public void drawRect(Rectangle rect, int color)
    {
        drawRect(rect.x,rect.y, rect.width, rect.height, color);
    }

    public void drawGradient(int x, int y, int width, int height, int colorFrom, int colorTo)
    {
        root.drawGradient(x,y,width, height, colorFrom, colorTo);
    }
    public void drawGradient(Rectangle rect, int colorFrom, int colorTo)
    {
        drawGradient(rect.x,rect.y, rect.width, rect.height, colorFrom, colorTo);
    }

    public void drawOutline(int x, int y, int width, int height, int color)
    {
        root.drawOutline(x,y,width, height, color);
    }
    public void drawOutline(Rectangle rect, int color)
    {
        drawOutline(rect.x,rect.y, rect.width, rect.height, color);
    }
    public void drawItem(ItemStack item, int x, int y, int seed)
    {
        root.drawItem(item, x, y, seed);
    }
    public void drawItem(ItemStack item, int x, int y)
    {
        drawItem(item, x, y, 0);
    }
    public void drawItem(ItemStack item, Point pos)
    {
        drawItem(item, pos.x, pos.y, 0);
    }
    public void drawItem(ItemStack item, Point pos, int seed)
    {
        drawItem(item, pos.x, pos.y, seed);
    }
    public void drawItemWithDecoration(ItemStack item, int x, int y, int seed)
    {
        root.drawItemWithDecoration(item, x,y, seed);
    }
    public void drawItemWithDecoration(ItemStack item, int x, int y)
    {
        drawItemWithDecoration(item, x, y, 0);
    }
    public void drawItemWithDecoration(ItemStack item, Point pos)
    {
        drawItemWithDecoration(item, pos.x, pos.y, 0);
    }

    public void drawItemWithDecoration(ItemStack item, Point pos, int seed)
    {
        drawItemWithDecoration(item, pos.x, pos.y, seed);
    }
    public void drawItemWithDecoration(ItemStack item, int x, int y, int z, int seed)
    {
        root.drawItemWithDecoration(item, x,y, z, seed);
    }
    public void drawItemWithDecoration(ItemStack item, Point pos, int z, int seed)
    {
        drawItemWithDecoration(item, pos.x, pos.y, z, seed);
    }

    public void drawTexture(GuiTexture texture, int x, int y)
    {
        root.drawTexture(texture.getResourceLocation(), x, y, texture.getUVOffsetX(), texture.getUVOffsetY(), texture.getWidth(), texture.getHeight(), texture.getWidth(), texture.getHeight());
    }
    public void drawTexture(GuiTexture texture, int x, int y, int width, int height)
    {
        root.drawTexture(texture.getResourceLocation(), x, y, texture.getUVOffsetX(), texture.getUVOffsetY(), width, height, width, height);
    }
    //public void drawTexture(ResourceLocation atlasLocation, int x, int y, float uOffset, float vOffset, int width, int height, int textureWidth, int textureHeight) // mc<=1.21.10
    public void drawTexture(Identifier atlasLocation, int x, int y, float uOffset, float vOffset, int width, int height, int textureWidth, int textureHeight) // mc>=1.21.11
    {
        root.drawTexture(atlasLocation, x, y, uOffset, vOffset, width, height, textureWidth, textureHeight);
    }
    public void drawTextureFillArea(GuiTexture texture, int x, int y, int areaWidth, int areaHeight)
    {
        root.drawTexture(texture.getResourceLocation(), x, y, texture.getUVOffsetX(), texture.getUVOffsetY(), areaWidth, areaHeight, texture.getWidth(), texture.getHeight());
    }

    public void drawTexture(GuiTexture texture, Point pos)
    {
        drawTexture(texture, pos.x, pos.y);
    }



    private void drawTooltipInternal(Component tooltip, int x, int y)
    {
        root.drawTooltip(tooltip, x,y);
    }
    private void drawTooltipInternal(Component tooltip, Point pos) {
        drawTooltipInternal(tooltip, pos.x, pos.y);
    }

    private void drawTooltipInternal(ItemStack stack, int x, int y)
    {
        root.drawTooltip(stack, x,y);
    }
    private void drawTooltipInternal(ItemStack stack, Point pos)
    {
        drawTooltipInternal(stack, pos.x, pos.y);
    }

    private void drawTooltipInternal(String msg, int x, int y)
    {
        root.drawTooltip(msg, x,y);
    }
    private void drawTooltipInternal(String msg, Point pos)
    {
        drawTooltipInternal(msg, pos.x, pos.y);
    }
    public void drawTooltipNative(ItemStack stack, Point pos)
    {
        TooltipData data = new TooltipData();
        data.x = pos.x;
        data.y = pos.y;
        data.item = stack;
        data.createBackground = true; // Default to true, can be changed later
        drawTooltipLater.add(data);
    }


    public void drawTooltip(String tooltip, Point pos)
    {
        drawTooltip(tooltip, pos.x, pos.y);
    }
    public void drawTooltip(ItemStack stack, int x, int y)
    {
        drawTooltip(ClientPlayerUtilities.getItemDisplayText(stack), x, y);
    }
    public void drawTooltip(ItemStack stack, Point pos)
    {
        drawTooltip(stack, pos.x, pos.y);
    }

    public void drawTooltip(Component component, int x, int y)
    {
        TooltipData data = new TooltipData();
        data.x = x;
        data.y = y;
        data.component = component;
        drawTooltipLater.add(data);
    }
    public void drawTooltip(Component component, Point pos)
    {
        drawTooltip(component, pos.x, pos.y);
    }
    public void drawTooltip(String tooltip, int x, int y)
    {
        TooltipData data = new TooltipData();
        data.x = x;
        data.y = y;
        data.customString = tooltip;
        data.createBackground = true; // Default to true, can be changed later
        drawTooltipLater.add(data);
    }
    public void drawTooltip(String tooltip, int x, int y, boolean createBackground)
    {
        TooltipData data = new TooltipData();
        data.x = x;
        data.y = y;
        data.customString = tooltip;
        data.createBackground = createBackground;
        drawTooltipLater.add(data);
    }
    public void drawTooltip(String tooltip, int x, int y, int backgroundColor, int backgroundPadding, Alignment alignment)
    {
        TooltipData data = new TooltipData();
        data.x = x;
        data.y = y;
        data.customString = tooltip;
        data.createBackground = true;
        data.backgroundColor = backgroundColor;
        data.backgroundPadding = backgroundPadding;
        data.alignment = alignment;
        drawTooltipLater.add(data);
    }
    public void drawTooltip(ItemStack stack, int x, int y, int textColor)
    {
        drawTooltip(ClientPlayerUtilities.getItemDisplayText(stack), x, y);
    }
    public void drawTooltip(ItemStack stack, Point pos, int textColor)
    {
        drawTooltip(stack, pos.x, pos.y);
    }
    public void drawTooltip(Component component, int x, int y, int textColor)
    {
        TooltipData data = new TooltipData();
        data.x = x;
        data.y = y;
        data.component = component;
        data.textColor = textColor;
        drawTooltipLater.add(data);
    }
    public void drawTooltip(Component component, Point pos, int textColor)
    {
        drawTooltip(component, pos.x, pos.y, textColor);
    }
    public void drawTooltip(String tooltip, int x, int y, int textColor)
    {
        TooltipData data = new TooltipData();
        data.x = x;
        data.y = y;
        data.customString = tooltip;
        data.createBackground = true; // Default to true, can be changed later
        data.textColor = textColor;
        drawTooltipLater.add(data);
    }
    public void drawTooltip(String tooltip, int x, int y, boolean createBackground, int textColor)
    {
        TooltipData data = new TooltipData();
        data.x = x;
        data.y = y;
        data.customString = tooltip;
        data.createBackground = createBackground;
        data.textColor = textColor;
        drawTooltipLater.add(data);
    }
    public void drawTooltip(String tooltip, int x, int y, int backgroundColor, int backgroundPadding, Alignment alignment, int textColor)
    {
        TooltipData data = new TooltipData();
        data.x = x;
        data.y = y;
        data.customString = tooltip;
        data.createBackground = true;
        data.backgroundColor = backgroundColor;
        data.backgroundPadding = backgroundPadding;
        data.alignment = alignment;
        data.textColor = textColor;
        drawTooltipLater.add(data);
    }
    public void drawTooltip(ItemStack stack, int x, int y, float fontScale)
    {
        drawTooltip(ClientPlayerUtilities.getItemDisplayText(stack), x, y, fontScale);
    }
    public void drawTooltip(ItemStack stack, Point pos, float fontScale)
    {
        drawTooltip(stack, pos.x, pos.y, fontScale);
    }
    public void drawTooltip(Component component, int x, int y, float fontScale)
    {
        TooltipData data = new TooltipData();
        data.x = x;
        data.y = y;
        data.component = component;
        data.fontScale = fontScale;
        drawTooltipLater.add(data);
    }
    public void drawTooltip(Component component, Point pos, float fontScale)
    {
        drawTooltip(component, pos.x, pos.y, fontScale);
    }
    public void drawTooltip(String tooltip, int x, int y, float fontScale)
    {
        TooltipData data = new TooltipData();
        data.x = x;
        data.y = y;
        data.customString = tooltip;
        data.createBackground = true; // Default to true, can be changed later
        data.fontScale = fontScale;
        drawTooltipLater.add(data);
    }
    public void drawTooltip(String tooltip, int x, int y, boolean createBackground, float fontScale)
    {
        TooltipData data = new TooltipData();
        data.x = x;
        data.y = y;
        data.customString = tooltip;
        data.createBackground = createBackground;
        data.fontScale = fontScale;
        drawTooltipLater.add(data);
    }
    public void drawTooltip(String tooltip, int x, int y, int backgroundColor, int backgroundPadding, Alignment alignment, float fontScale)
    {
        TooltipData data = new TooltipData();
        data.x = x;
        data.y = y;
        data.customString = tooltip;
        data.createBackground = true;
        data.backgroundColor = backgroundColor;
        data.backgroundPadding = backgroundPadding;
        data.alignment = alignment;
        data.fontScale = fontScale;
        drawTooltipLater.add(data);
    }
    public void drawTooltip(ItemStack stack, int x, int y, int textColor, float fontScale)
    {
        drawTooltip(ClientPlayerUtilities.getItemDisplayText(stack), x, y, fontScale);
    }
    public void drawTooltip(ItemStack stack, Point pos, int textColor, float fontScale)
    {
        drawTooltip(stack, pos.x, pos.y, fontScale);
    }
    public void drawTooltip(Component component, int x, int y, int textColor, float fontScale)
    {
        TooltipData data = new TooltipData();
        data.x = x;
        data.y = y;
        data.component = component;
        data.textColor = textColor;
        data.fontScale = fontScale;
        drawTooltipLater.add(data);
    }
    public void drawTooltip(Component component, Point pos, int textColor, float fontScale)
    {
        drawTooltip(component, pos.x, pos.y, textColor, fontScale);
    }
    public void drawTooltip(String tooltip, int x, int y, int textColor, float fontScale)
    {
        TooltipData data = new TooltipData();
        data.x = x;
        data.y = y;
        data.customString = tooltip;
        data.createBackground = true; // Default to true, can be changed later
        data.textColor = textColor;
        data.fontScale = fontScale;
        drawTooltipLater.add(data);
    }
    public void drawTooltip(String tooltip, int x, int y, boolean createBackground, int textColor, float fontScale)
    {
        TooltipData data = new TooltipData();
        data.x = x;
        data.y = y;
        data.customString = tooltip;
        data.createBackground = createBackground;
        data.textColor = textColor;
        data.fontScale = fontScale;
        drawTooltipLater.add(data);
    }
    public void drawTooltip(String tooltip, int x, int y, int backgroundColor, int backgroundPadding, Alignment alignment, int textColor, float fontScale)
    {
        TooltipData data = new TooltipData();
        data.x = x;
        data.y = y;
        data.customString = tooltip;
        data.createBackground = true;
        data.backgroundColor = backgroundColor;
        data.backgroundPadding = backgroundPadding;
        data.alignment = alignment;
        data.textColor = textColor;
        data.fontScale = fontScale;
        drawTooltipLater.add(data);
    }
    public final void drawTooltip(TooltipData data)
    {
        drawTooltipLater.add(data);
    }





    public Point getTextBounds(String text)
    {
        var lines = text.split("\n");
        int maxWidth = 0;
        for (String line : lines) {
            int width = getTextWidth(line);
            if (width > maxWidth)
                maxWidth = width;
        }
        int height = getTextHeight() * lines.length;
        return new Point(maxWidth, height);
    }
    public Point getTextBounds(String text, float fontScale)
    {
        var lines = text.split("\n");
        int maxWidth = 0;
        IGraphics g = root != null ? root.getGraphics() : null;
        for (String line : lines) {
            int width = g != null ? g.getTextWidth(line) : 0;
            if (width > maxWidth)
                maxWidth = width;
        }
        int lineHeight = g != null ? g.getFontLineHeight() : 9;
        int height = (int)((float)(lineHeight * lines.length) * fontScale);
        return new Point((int)((float)maxWidth*fontScale), height);
    }


    public void drawFrame(int x, int y, int width, int height, int color, int thickness)
    {
        // Horizontal
        drawRect(x, y, width, thickness, color);
        drawRect(x, y+height-thickness, width, thickness, color);

        // Vertical
        drawRect(x, y+thickness, thickness, height-2*thickness, color);
        drawRect(x+width-thickness, y+thickness, thickness, height-2*thickness, color);
    }
    public void drawFrame(Rectangle rect, int color, int thickness)
    {
        drawFrame(rect.x, rect.y, rect.width, rect.height, color, thickness);
    }
    /**
     * @return the display scale factor from the owning Gui, or {@code 1.0} if
     *         detached
     */
    public double getGuiScale()
    {
        return root != null ? root.getDisplayScaleFactor() : 1.0;
    }

    /**
     * Plays a local sound. Delegates to {@link Gui#playLocalSound} which
     * calls through to a client-injected sound player callback. On the
     * server this is a no-op.
     *
     * @param sound  the sound event
     * @param volume volume multiplier
     * @param pitch  pitch multiplier
     */
    public void playLocalSound(SoundEvent sound, float volume, float pitch)
    {
        if(root != null)
            root.playLocalSound(sound, volume, pitch);
    }
    public void playLocalSound(SoundEvent sound, float volume)
    {
        playLocalSound(sound, volume, 1.0F);
    }
    public void playLocalSound(SoundEvent sound)
    {
        playLocalSound(sound, 1.0F, 1.0F);
    }

    public static float map(float value, float start1, float stop1, float start2, float stop2)
    {
        return start2 + (stop2 - start2) * ((value - start1) / (stop1 - start1));
    }
}
