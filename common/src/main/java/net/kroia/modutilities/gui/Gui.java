package net.kroia.modutilities.gui;

import net.kroia.modutilities.NbtCompat;
import net.kroia.modutilities.gui.elements.DropDownMenu;
import net.kroia.modutilities.gui.elements.base.GuiElement;
import net.kroia.modutilities.gui.elements.base.VertexBuffer;
import net.kroia.modutilities.gui.geometry.Rectangle;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
//import net.minecraft.resources.ResourceLocation; // mc<=1.21.10
import net.minecraft.resources.Identifier; // mc>=1.21.11
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import java.util.ArrayList;
import java.util.List;

/**
 * Root logical container of the project's GUI framework.
 * <p>
 * A {@code Gui} is not a Minecraft screen itself; instead it owns a
 * collection of top-level {@link GuiElement}s and forwards lifecycle, render,
 * and input events from a hosting screen to those elements. It also tracks
 * shared global state such as mouse position, GUI scale, scissor rect,
 * focused element and z-ordering for the various render passes.
 * <p>
 * This class has <b>no client-only dependencies</b>. It can be instantiated
 * on both the client and the server. On the client, a hosting screen
 * (e.g. GuiScreen or GuiContainerScreen) injects a {@code ClientGraphics}
 * and {@code ClientInputProvider}; on the server, the default no-op
 * {@link IGraphics} and {@link IInputProvider} are used.
 */
public class Gui {

    protected int backgroundZ = 0;
    protected int foregroundZ = 1;
    protected int tooltipZ = 200;
    protected int gizmoZ = 300;

    /**
     * Functional interface for playing a local sound.
     */
    @FunctionalInterface
    public interface SoundPlayer {
        void play(SoundEvent sound, float volume, float pitch);
    }

    private static final IGraphics HEADLESS_GRAPHICS = new IGraphics() {};
    private static IGraphics fallbackGraphics = HEADLESS_GRAPHICS;
    private static Thread fallbackGraphicsThread;

    /**
     * Sets a static fallback graphics backend used by elements that are not
     * yet attached to a Gui (e.g. during construction). On the client, this
     * should be set once at startup with a font-aware backend so that
     * {@link net.kroia.modutilities.gui.elements.base.GuiElement#getTextWidth}
     * works before the element is added to a Gui.
     */
    public static void setFallbackGraphics(IGraphics graphics) {
        if (graphics != null) {
            fallbackGraphics = graphics;
            fallbackGraphicsThread = Thread.currentThread();
        }
    }

    /**
     * The installed backend is only handed to the thread that installed it (the client render thread).
     * Other threads, e.g. the integrated server building display GUIs while loading chunks, get the
     * headless estimates a dedicated server uses: the client Font is not thread safe and bakes glyphs
     * on the GPU, which throws off the render thread.
     */
    public static IGraphics getFallbackGraphics() {
        return Thread.currentThread() == fallbackGraphicsThread ? fallbackGraphics : HEADLESS_GRAPHICS;
    }

    protected IGraphics graphics;
    protected IInputProvider inputProvider;
    protected Object font;
    protected SoundPlayer soundPlayer;
    protected int mousePosX, mousePosY;
    private int screenWidth, screenHeight; // hosting screen size, same units as storeMousePos input; 0 = unknown

    private float requestedGuiScale = 1.0f; // Scale requested via setGuiScale, default is 1.0 (no scaling)
    private float guiScale = 1.0f; // Effective (pixel-snapped) scale used for rendering and input
    private float invGuiScale = 1.0f; // Inverse of the effective scale
    private double displayScaleFactor = 1.0; // Minecraft GUI scale, set by hosting screen
    private float baseGuiScale = 1.0f; // Host-wide factor (user "GUI scale" setting), multiplied with requestedGuiScale
    private int offscreenScissorScale = 0; // >0: use raw GL scissor with this scale instead of GuiGraphics
    private int offscreenFramebufferHeight = 0;

    protected float partialTick;
    private Rectangle globalScissorArea = null;

    protected GuiElement focusedElement = null;

    private final List<GuiElement> elements = new ArrayList<>();
    private DropDownMenu openDropDown = null; // expanded menu whose list receives clicks first

    /**
     * Registers or clears the expanded {@link DropDownMenu} whose open list gets clicks before
     * any other element. Called by {@link DropDownMenu#setExpanded(boolean)}.
     *
     * @param menu the menu that expanded or collapsed
     * @param open {@code true} if it expanded
     */
    public void setOpenDropDown(DropDownMenu menu, boolean open)
    {
        if(open)
            openDropDown = menu;
        else if(openDropDown == menu)
            openDropDown = null;
    }

    /**
     * @return the expanded {@link DropDownMenu} registered via {@link #setOpenDropDown}, or {@code null}
     */
    public DropDownMenu getOpenDropDown()
    {
        return openDropDown;
    }

    private final List<GuiStructuralChange> structuralChanges = new ArrayList<>();
    private boolean trackStructuralChanges = false;
    private int structureVersion = 0;

    /**
     * Creates a new GUI root with no-op graphics and input backends.
     * <p>
     * On the client, call {@link #setGraphicsBackend(IGraphics)} and
     * {@link #setInputProvider(IInputProvider)} to inject the real backends.
     */
    public Gui()
    {
        this.graphics = new IGraphics() {};
        this.inputProvider = new IInputProvider() {};
    }

    /**
     * Replaces the rendering backend used by this GUI.
     * <p>
     * On the client the hosting screen injects a ClientGraphics; on the
     * server (or in headless tests) a no-op {@link IGraphics} can be used.
     *
     * @param graphics the new rendering backend
     */
    public void setGraphicsBackend(IGraphics graphics)
    {
        this.graphics = graphics;
    }

    /**
     * Returns the input provider used by this GUI and its elements.
     *
     * @return the current {@link IInputProvider}
     */
    public IInputProvider getInputProvider()
    {
        return this.inputProvider;
    }

    /**
     * Replaces the input provider used by this GUI.
     * <p>
     * On the client the hosting screen injects a ClientInputProvider;
     * on the server (or in headless tests) a no-op {@link IInputProvider} can
     * be used.
     *
     * @param provider the new input provider
     */
    public void setInputProvider(IInputProvider provider)
    {
        this.inputProvider = provider;
    }

    /**
     * Sets the font object used for text rendering measurements.
     * <p>
     * On the client, the hosting screen passes {@code Minecraft.getInstance().font}.
     * On the server, this remains {@code null} and text drawing methods no-op.
     *
     * @param font the font (client: {@code net.minecraft.client.gui.Font}),
     *             or {@code null} for server-side usage
     */
    public void setFont(Object font)
    {
        this.font = font;
    }

    /**
     * Returns the font object stored in this GUI.
     * <p>
     * On the server this returns {@code null}. Client code that needs the
     * real {@code Font} type should cast the return value.
     *
     * @return the font object, or {@code null} if not set
     */
    public Object getFont()
    {
        return this.font;
    }

    /**
     * Sets the Minecraft GUI display scale factor used by
     * {@link #moveMouseToPos(int, int)} to convert from GUI coordinates to
     * window-pixel coordinates.
     *
     * @param factor the Minecraft GUI scale (1.0, 2.0, 3.0, ...)
     */
    public void setDisplayScaleFactor(double factor)
    {
        this.displayScaleFactor = factor;
        updateEffectiveGuiScale();
    }

    /**
     * @return the Minecraft GUI display scale factor
     */
    public double getDisplayScaleFactor()
    {
        return this.displayScaleFactor;
    }

    /**
     * Initializes every top-level element. Called by the parent screen during
     * its {@code init()} pass.
     */
    public void init()
    {
        for(GuiElement element : elements)
        {
            element.init();
        }
    }

    /**
     * Returns the effective GUI scale factor applied to this root (1.0 means no
     * scaling). This is the value actually used for rendering, mouse conversion
     * and {@code getWidth()/getHeight()} of the hosting screen, so it is the one
     * to use when converting GUI coordinates to screen coordinates. It can differ
     * slightly from the value passed to {@link #setGuiScale(float)} because it is
     * snapped to whole screen pixels (see {@link #snapGuiScale(float, double)}).
     *
     * @return the effective (pixel-snapped) GUI scale factor
     */
    public float getGuiScale() {
        return guiScale;
    }

    /**
     * @return the GUI scale factor as passed to {@link #setGuiScale(float)},
     *         before pixel snapping
     */
    public float getRequestedGuiScale() {
        return requestedGuiScale;
    }

    /**
     * Snaps a requested GUI scale so that one GUI unit covers a whole number of
     * screen pixels: {@code round(requested * displayScaleFactor) / displayScaleFactor},
     * with at least one pixel per unit.
     * <p>
     * WHY: with a fractional pixel ratio (e.g. 0.8 x GUI scale 3 = 2.4 px per
     * unit) the NEAREST-sampled item sprites and GUI textures render texels as an
     * uneven mix of 2 and 3 px columns, which looks pixelated/distorted. A scale
     * of exactly 1.0 (or an invalid display factor) is returned unchanged.
     * <p>
     * Rounding to nearest never makes a requested scale {@code <= 1} larger than
     * 1.0, so such a screen always keeps at least the GUI-unit area vanilla
     * screens are designed for.
     *
     * @param requested          the requested GUI scale ({@code > 0})
     * @param displayScaleFactor the Minecraft GUI scale (window pixels per GUI unit)
     * @return the effective GUI scale
     */
    public static float snapGuiScale(float requested, double displayScaleFactor) {
        if(requested == 1.0f || !(displayScaleFactor > 0.0))
            return requested;
        long pixels = Math.max(1L, Math.round(requested * displayScaleFactor));
        return (float)(pixels / displayScaleFactor);
    }

    /**
     * Window pixels per GUI unit for a library "GUI scale" setting:
     * {@code 0} (auto) = {@code maxPixelScale}, {@code < 0} = {@code mcPixelScale} (follow Minecraft),
     * {@code N > 0} = {@code min(N, maxPixelScale)}. Never less than 1.
     *
     * @param setting       the library GUI scale setting
     * @param maxPixelScale the largest scale that still fits the window, i.e. what Minecraft's own
     *                      "auto" GUI scale picks for it
     * @param mcPixelScale  the Minecraft GUI scale
     * @return window pixels per GUI unit
     */
    public static int pixelGuiScale(int setting, int maxPixelScale, int mcPixelScale) {
        int max = Math.max(1, maxPixelScale);
        if(setting < 0)
            return Math.max(1, mcPixelScale);
        return setting == 0 ? max : Math.min(setting, max);
    }

    /**
     * Base factor that turns a library "GUI scale" setting into a factor relative to
     * the Minecraft GUI scale: {@code pixelGuiScale(setting, maxPixelScale, -) / displayScaleFactor}.
     * <p>
     * {@code maxPixelScale} is the largest scale Minecraft's own "auto" GUI scale
     * would pick for the window, so a large fixed scale on a small window never
     * makes the screen smaller than vanilla screens are designed for.
     *
     * @param setting            {@code 0} = auto, the largest scale that fits the window;
     *                           {@code < 0} = follow Minecraft (returns {@code 1.0});
     *                           {@code N > 0} = N window pixels per GUI unit, capped to fit
     * @param maxPixelScale      the largest scale that still fits the window ({@code >= 1})
     * @param displayScaleFactor the Minecraft GUI scale (window pixels per GUI unit)
     * @return the base factor to pass to {@link #setBaseGuiScale(float)}
     */
    public static float fixedBaseGuiScale(int setting, int maxPixelScale, double displayScaleFactor) {
        if(setting < 0 || !(displayScaleFactor > 0.0))
            return 1.0f;
        return (float)(pixelGuiScale(setting, maxPixelScale, 1) / displayScaleFactor);
    }

    /**
     * Steps a library "GUI scale" setting by {@code delta} pixels per GUI unit, starting
     * from the scale it currently resolves to (see {@link #pixelGuiScale(int, int, int)}).
     *
     * @return the new fixed setting, clamped to {@code 1..maxPixelScale}
     */
    public static int stepGuiScaleSetting(int setting, int delta, int maxPixelScale, int mcPixelScale) {
        int stepped = pixelGuiScale(setting, maxPixelScale, mcPixelScale) + delta;
        return Math.max(1, Math.min(Math.max(1, maxPixelScale), stepped));
    }

    /**
     * Sets the host-wide base factor that is multiplied with the value passed to
     * {@link #setGuiScale(float)} before pixel snapping. Hosting screens use it for
     * the user's library "GUI scale" setting (see {@link #fixedBaseGuiScale(int, int, double)});
     * {@code 1.0} (default) keeps the Minecraft GUI scale.
     *
     * @param baseGuiScale the base factor; values {@code <= 0} are corrected to {@code 1.0}
     */
    public void setBaseGuiScale(float baseGuiScale) {
        this.baseGuiScale = baseGuiScale > 0.0f ? baseGuiScale : 1.0f;
        updateEffectiveGuiScale();
    }

    /**
     * @return the host-wide base factor, see {@link #setBaseGuiScale(float)}
     */
    public float getBaseGuiScale() {
        return baseGuiScale;
    }

    private void updateEffectiveGuiScale() {
        this.guiScale = snapGuiScale(requestedGuiScale * baseGuiScale, displayScaleFactor);
        this.invGuiScale = 1.0f / this.guiScale;
    }

    /**
     * @return the inverse of the effective GUI scale factor, useful for
     *         converting from window pixel space to GUI element space
     */
    public float getInvGuiScale() {
        return invGuiScale;
    }

    /**
     * Sets the GUI scale factor used when rendering and translating mouse
     * coordinates.
     * <p>
     * Values that are zero or negative are treated as invalid and silently
     * replaced with {@code 1.0}. The effective scale ({@link #getGuiScale()}) is
     * the requested value snapped to whole screen pixels for the current display
     * scale factor; it is recomputed whenever either value changes.
     *
     * @param guiScale the new scale factor; values {@code <= 0} are corrected
     *                 to {@code 1.0}
     */
    public void setGuiScale(float guiScale) {
        if(guiScale <= 0.0f) {
            guiScale = 1.0f;
        }
        this.requestedGuiScale = guiScale;
        updateEffectiveGuiScale();
    }

    public void setOffscreenScissorMode(int renderScale, int framebufferHeight) {
        this.offscreenScissorScale = renderScale;
        this.offscreenFramebufferHeight = framebufferHeight;
    }

    public void clearOffscreenScissorMode() {
        this.offscreenScissorScale = 0;
        this.offscreenFramebufferHeight = 0;
    }

    /**
     * @return the {@link IGraphics} wrapper through which all drawing is performed
     */
    public IGraphics getGraphics()
    {
        return this.graphics;
    }

    /**
     * @return the current mouse x position in GUI element coordinates (after
     *         applying the GUI scale)
     */
    public int getMousePosX()
    {
        return this.mousePosX;
    }

    /**
     * @return the current mouse y position in GUI element coordinates (after
     *         applying the GUI scale)
     */
    public int getMousePosY()
    {
        return this.mousePosY;
    }

    /**
     * @return the partial tick value for the current frame
     */
    public float getPartialTick()
    {
        return this.partialTick;
    }

    /**
     * @return the z position used for the background render pass
     */
    public int getBackgroundRenderZPos()
    {
        return backgroundZ;
    }

    /**
     * @return the z position used for the foreground (main) render pass
     */
    public int getForegroundRenderZPos()
    {
        return foregroundZ;
    }

    /**
     * @return the z position used for the tooltip render pass
     */
    public int getTooltipRenderZPos()
    {
        return tooltipZ;
    }

    /**
     * @return the z position used for the gizmo (debug overlay) render pass
     */
    public int getGizmoRenderZPos()
    {
        return gizmoZ;
    }

    /**
     * Sets the z position used for the background render pass.
     *
     * @param z the new z position
     */
    public void setBackgroundRenderZPos(int z)
    {
        this.backgroundZ = z;
    }

    /**
     * Sets the z position used for the foreground render pass.
     *
     * @param z the new z position
     */
    public void setForegroundRenderZPos(int z)
    {
        this.foregroundZ = z;
    }

    /**
     * Sets the z position used for the tooltip render pass.
     *
     * @param z the new z position
     */
    public void setTooltipRenderZPos(int z)
    {
        this.tooltipZ = z;
    }

    /**
     * Sets the z position used for the gizmo render pass.
     *
     * @param z the new z position
     */
    public void setGizmoRenderZPos(int z)
    {
        this.gizmoZ = z;
    }

    /**
     * Reports whether the hosting screen has finished its initialization.
     * <p>
     * This method is overridden by client screen subclasses. The base
     * implementation returns {@code false}.
     *
     * @return {@code true} if the hosting screen is initialized
     */
    public boolean isInitialized()
    {
        return false;
    }

    /**
     * Registers a top-level element with this GUI and assigns this {@code Gui}
     * as its root.
     *
     * @param element the element to add
     */
    public void addElement(GuiElement element)
    {
        element.setRoot(this);
        elements.add(element);
        structureVersion++;
        if (trackStructuralChanges) {
            structuralChanges.add(new GuiStructuralChange(
                    GuiStructuralChange.Type.ADDED, null, elements.size() - 1,
                    serializeElement(element)));
        }
    }

    /**
     * Removes a top-level element from this GUI and clears its root reference.
     *
     * @param element the element to remove
     */
    public void removeElement(GuiElement element)
    {
        if (trackStructuralChanges) {
            int index = elements.indexOf(element);
            if (index >= 0) {
                CompoundTag data = new CompoundTag();
                String elementId = element.getId();
                if (elementId != null) data.putString("id", elementId);
                data.putInt("removedIndex", index);
                structuralChanges.add(new GuiStructuralChange(
                        GuiStructuralChange.Type.REMOVED, null, index, data));
            }
        }
        element.setRoot(null);
        elements.remove(element);
        structureVersion++;
    }

    /**
     * Removes every top-level element from this GUI and clears their root
     * references.
     */
    public void removeAllElements()
    {
        if (!elements.isEmpty()) {
            for (GuiElement element : elements) {
                element.setRoot(null);
            }
            elements.clear();
            structureVersion++;
        }
    }

    /**
     * @return the live list of top-level elements registered with this GUI
     */
    public List<GuiElement> getElements()
    {
        return elements;
    }

    public boolean hasAnyDirty() {
        for (GuiElement element : elements) {
            if (hasAnyDirtyRecursive(element)) return true;
        }
        return false;
    }

    public void clearAllDirty() {
        for (GuiElement element : elements) {
            clearAllDirtyRecursive(element);
        }
    }

    // -------------------------------------------------------------------------
    // Structural change tracking
    // -------------------------------------------------------------------------

    public int getStructureVersion() {
        return structureVersion;
    }

    public void resetStructureVersion() {
        structureVersion = 0;
        structuralChanges.clear();
    }

    public void setTrackStructuralChanges(boolean track) {
        this.trackStructuralChanges = track;
        if (!track) structuralChanges.clear();
    }

    public boolean isTrackingStructuralChanges() {
        return trackStructuralChanges;
    }

    public boolean hasStructuralChanges() {
        return !structuralChanges.isEmpty();
    }

    public List<GuiStructuralChange> getAndClearStructuralChanges() {
        List<GuiStructuralChange> changes = new ArrayList<>(structuralChanges);
        structuralChanges.clear();
        return changes;
    }

    public void applyStructuralChanges(List<GuiStructuralChange> changes) {
        for (GuiStructuralChange change : changes) {
            switch (change.getType()) {
                case ADDED -> {
                    GuiElement element = deserializeElement(change.getElementData());
                    if (element != null) {
                        if (change.getParentId() == null) {
                            addElement(element);
                        }
                    }
                }
                case REMOVED -> {
                    int index = change.getIndex();
                    if (change.getParentId() == null && index >= 0 && index < elements.size()) {
                        removeElement(elements.get(index));
                    }
                }
            }
        }
    }

    private static boolean hasAnyDirtyRecursive(GuiElement element) {
        if (element.isDirty()) return true;
        for (GuiElement child : element.getChilds()) {
            if (hasAnyDirtyRecursive(child)) return true;
        }
        return false;
    }

    private static void clearAllDirtyRecursive(GuiElement element) {
        element.clearDirty();
        for (GuiElement child : element.getChilds()) {
            clearAllDirtyRecursive(child);
        }
    }

    public CompoundTag serializeTree() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("structureVersion", structureVersion);
        ListTag elementsTag = new ListTag();
        for (GuiElement element : elements) {
            CompoundTag elementTag = serializeElement(element);
            if (elementTag != null) elementsTag.add(elementTag);
        }
        tag.put("elements", elementsTag);
        return tag;
    }

    public void deserializeTree(CompoundTag tag) {
        boolean wasTracking = trackStructuralChanges;
        trackStructuralChanges = false;

        for (GuiElement element : elements) {
            element.setRoot(null);
        }
        elements.clear();

        if (!tag.contains("elements")) {
            if (tag.contains("structureVersion")) {
                structureVersion = NbtCompat.getInt(tag, "structureVersion");
            }
            trackStructuralChanges = wasTracking;
            return;
        }

        ListTag elementsTag = NbtCompat.getList(tag, "elements", 10);
        for (int i = 0; i < elementsTag.size(); i++) {
            GuiElement element = deserializeElement(NbtCompat.getCompound(elementsTag, i));
            if (element != null) {
                element.setRoot(this);
                elements.add(element);
            }
        }

        if (tag.contains("structureVersion")) {
            structureVersion = NbtCompat.getInt(tag, "structureVersion");
        }
        trackStructuralChanges = wasTracking;
    }

    private static CompoundTag serializeElement(GuiElement element) {
        String typeKey = GuiElementRegistry.getTypeKey(element);
        if (typeKey == null) return null;

        CompoundTag tag = new CompoundTag();
        tag.putString("type", typeKey);
        if (element.getId() != null) tag.putString("id", element.getId());

        tag.putInt("x", element.getX());
        tag.putInt("y", element.getY());
        tag.putInt("w", element.getWidth());
        tag.putInt("h", element.getHeight());

        tag.put("state", element.serializeState());

        List<GuiElement> children = element.getSerializableChildren();
        if (!children.isEmpty()) {
            ListTag childrenTag = new ListTag();
            for (GuiElement child : children) {
                CompoundTag childTag = serializeElement(child);
                if (childTag != null) childrenTag.add(childTag);
            }
            if (!childrenTag.isEmpty()) tag.put("children", childrenTag);
        }

        return tag;
    }

    private static GuiElement deserializeElement(CompoundTag tag) {
        String typeKey = NbtCompat.getString(tag, "type");
        GuiElement element = GuiElementRegistry.create(typeKey);
        if (element == null) return null;

        if (tag.contains("id")) element.setId(NbtCompat.getString(tag, "id"));

        element.setPosition(NbtCompat.getInt(tag, "x"), NbtCompat.getInt(tag, "y"));
        element.setSize(NbtCompat.getInt(tag, "w"), NbtCompat.getInt(tag, "h"));

        if (tag.contains("state")) {
            element.deserializeState(NbtCompat.getCompound(tag, "state"));
        }

        if (tag.contains("children")) {
            ListTag childrenTag = NbtCompat.getList(tag, "children", 10);
            for (int i = 0; i < childrenTag.size(); i++) {
                GuiElement child = deserializeElement(NbtCompat.getCompound(childrenTag, i));
                if (child != null) element.addChild(child);
            }
        }

        return element;
    }

    /**
     * Updates which element holds keyboard focus. The previously focused element
     * receives a {@code focusLost} callback and the new one receives
     * {@code focusGained}; passing {@code null} clears focus.
     *
     * @param element the new focused element, or {@code null} to clear focus
     */
    public void setFocusedElement(GuiElement element)
    {
        if(element == this.focusedElement)
            return;
        if(this.focusedElement != null)
            this.focusedElement.focusLost();
        this.focusedElement = element;
        if(this.focusedElement != null)
            this.focusedElement.focusGained();
    }

    /**
     * @return the element that currently holds keyboard focus, or {@code null}
     *         if no element is focused
     */
    public GuiElement getFocusedElement()
    {
        return this.focusedElement;
    }

    /**
     * Stores the current mouse position, converting from window-pixel
     * coordinates to GUI element coordinates using the inverse GUI scale.
     *
     * @param x the mouse x position in window pixels
     * @param y the mouse y position in window pixels
     */
    public void storeMousePos(int x, int y)
    {
        this.mousePosX = (int)((float)x*invGuiScale);
        this.mousePosY = (int)((float)y*invGuiScale);
    }

    /**
     * Stores the current mouse position, converting from window-pixel
     * coordinates to GUI element coordinates using the inverse GUI scale.
     *
     * @param x the mouse x position in window pixels
     * @param y the mouse y position in window pixels
     */
    public void storeMousePos(double x, double y)
    {
        this.mousePosX = (int)(x*(double)invGuiScale);
        this.mousePosY = (int)(y*(double)invGuiScale);
    }

    /**
     * Stores the hosting screen size (same units as {@link #storeMousePos(int, int)})
     * so tooltips can stay inside it. Hosting screens call this every frame.
     *
     * @param width  the screen width
     * @param height the screen height
     */
    public void storeScreenSize(int width, int height)
    {
        this.screenWidth = width;
        this.screenHeight = height;
    }

    /**
     * @return the hosting screen width in GUI element coordinates, or {@code 0}
     *         if the host never reported it
     */
    public int getScreenWidth()
    {
        return (int)((float)screenWidth*invGuiScale);
    }

    /**
     * @return the hosting screen height in GUI element coordinates, or {@code 0}
     *         if the host never reported it
     */
    public int getScreenHeight()
    {
        return (int)((float)screenHeight*invGuiScale);
    }

    /**
     * Moves the OS-level cursor to the given GUI-coordinate position, factoring
     * in both the display scale factor and this {@code Gui}'s additional scale.
     *
     * @param x the desired x position in GUI element coordinates
     * @param y the desired y position in GUI element coordinates
     */
    public void moveMouseToPos(int x, int y)
    {
        double newX = x * displayScaleFactor * guiScale;
        double newY = y * displayScaleFactor * guiScale;
        inputProvider.setCursorPos(newX, newY);
    }

    /**
     * Sets the partial tick value for the current frame so that elements can
     * interpolate animations.
     *
     * @param partialTick the partial tick value
     */
    public void setPartialTick(float partialTick)
    {
        this.partialTick = partialTick;
    }
    /**
     * Runs the background render pass for every top-level element, applying the
     * configured background z position and GUI scale.
     */
    public void renderBackground()
    {
        pushPose();
        translate(0, 0, backgroundZ); // Ensure background is rendered below everything else
        scale(guiScale, guiScale, 1.0f);
        for(GuiElement element : elements)
        {
            element.renderBackgroundInternal();
        }
        popPose();
    }

    /**
     * Runs the foreground render pass for every top-level element.
     */
    public void render()
    {
        pushPose();
        translate(0, 0, foregroundZ); // Ensure foreground is rendered above background
        scale(guiScale, guiScale, 1.0f);
        for(GuiElement element : elements)
        {
            element.renderInternal();
        }
        popPose();
    }

    /**
     * Runs the tooltip render pass for every top-level element.
     */
    public void renderTooltip()
    {
        pushPose();
        translate(0, 0, tooltipZ); // Ensure tooltip is rendered on top
        scale(guiScale, guiScale, 1.0f);
        for(GuiElement element : elements)
        {
            element.renderTooltipInternal();
        }
        popPose();
    }

    /**
     * Runs the gizmo (debug overlay) render pass for every top-level element.
     */
    public void renderGizmos()
    {
        pushPose();
        translate(0, 0, gizmoZ); // Ensure tooltip is rendered on top
        scale(guiScale, guiScale, 1.0f);
        for(GuiElement element : elements)
        {
            element.renderGizmosInternal();
        }
        popPose();
    }

    /**
     * Dispatches a mouse-click event to the top-level elements, updating the
     * stored mouse position before delivery.
     *
     * @param mouseX the mouse x position in window pixels
     * @param mouseY the mouse y position in window pixels
     * @param button the mouse button code
     * @return {@code true} if any element consumed the event
     */
    public boolean mouseClicked(double mouseX, double mouseY, int button)
    {
        storeMousePos(mouseX, mouseY);
        // An open drop-down list overlays elements that may come earlier in dispatch order: it gets
        // the click first, the rest only sees a click elsewhere (focus loss etc.).
        // ponytail: only DropDownMenu is treated as an overlay; general z-ordered hit-testing is still open (task #107)
        DropDownMenu open = openDropDown;
        if(open != null && open.getRoot() == this && open.clickOpenList(button))
        {
            for(GuiElement element : List.copyOf(elements))
                element.mouseClickedInternal(button, false);
            return true;
        }
        for(GuiElement element : List.copyOf(elements))
        {
            if(element.mouseClickedInternal(button, true))
                return true;
        }
        return false;
    }

    /**
     * Dispatches a mouse-drag event to the top-level elements.
     *
     * @param mouseX the current mouse x position in window pixels
     * @param mouseY the current mouse y position in window pixels
     * @param button the mouse button code held during the drag
     * @param deltaX the change in x since the previous event
     * @param deltaY the change in y since the previous event
     * @return {@code true} if any element consumed the event
     */
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY)
    {
        storeMousePos(mouseX, mouseY);
        for(GuiElement element : List.copyOf(elements))
        {
            if(element.mouseDraggedInternal(button, deltaX, deltaY))
                return true;
        }
        return false;
    }

    /**
     * Dispatches a mouse-release event to the top-level elements.
     *
     * @param mouseX the mouse x position in window pixels
     * @param mouseY the mouse y position in window pixels
     * @param button the mouse button code that was released
     * @return {@code true} if any element consumed the event
     */
    public boolean mouseReleased(double mouseX, double mouseY, int button)
    {
        storeMousePos(mouseX, mouseY);
        for(GuiElement element : List.copyOf(elements))
        {
            if(element.mouseReleasedInternal(button,true))
                return true;
        }
        return false;
    }

    /**
     * Dispatches a mouse-scroll event to the top-level elements.
     *
     * @param mouseX the mouse x position in window pixels
     * @param mouseY the mouse y position in window pixels
     * @param delta  the scroll delta
     * @return {@code true} if any element consumed the event
     */
    public boolean mouseScrolled(double mouseX, double mouseY, double delta)
    {
        storeMousePos(mouseX, mouseY);
        for(GuiElement element : List.copyOf(elements))
        {
            if(element.mouseScrolledInternal(delta,true))
                return true;
        }
        return false;
    }

    /**
     * Dispatches a key-press event to the top-level elements.
     *
     * @param keyCode   the key code
     * @param scanCode  the platform-specific scan code
     * @param modifiers a bitmask of active modifier keys
     * @return {@code true} if any element consumed the event
     */
    public boolean keyPressed(int keyCode, int scanCode, int modifiers)
    {
        for(GuiElement element : List.copyOf(elements))
        {
            if(element.keyPressedInternal(keyCode, scanCode, modifiers))
                return true;
        }
        return false;
    }

    /**
     * Dispatches a character-typed event to the top-level elements.
     *
     * @param codePoint the typed character
     * @param modifiers a bitmask of active modifier keys
     * @return {@code true} if any element consumed the event
     */
    public boolean charTyped(char codePoint, int modifiers)
    {
        for(GuiElement element : List.copyOf(elements))
        {
            if(element.charTypedInternal(codePoint, modifiers))
                return true;
        }
        return false;
    }



    // Drawing primitives

    /**
     * Draws multi-line text using {@code "\n"} as the line separator.
     *
     * @param text  the text to draw (may contain newline characters)
     * @param x     the x position
     * @param y     the y position of the first line
     * @param color the packed ARGB text color
     */
    public void drawText(String text, int x, int y, int color)
    {
        // Split text by new line
        String[] lines = text.split("\n");
        int lineHeight = graphics.getFontLineHeight();
        for(int i = 0; i < lines.length; i++)
        {
            graphics.drawString(font, lines[i], x, y + i*lineHeight, color);
        }
    }

    /**
     * Draws multi-line text with optional drop shadow.
     *
     * @param text       the text to draw (may contain newline characters)
     * @param x          the x position
     * @param y          the y position of the first line
     * @param color      the packed ARGB text color
     * @param dropShadow if {@code true}, a drop shadow is rendered behind each line
     */
    public void drawText(String text, int x, int y, int color, boolean dropShadow)
    {
        // Split text by new line
        String[] lines = text.split("\n");
        int lineHeight = graphics.getFontLineHeight();
        for(int i = 0; i < lines.length; i++)
        {
            graphics.drawString(font, lines[i], x, y + i*lineHeight, color, dropShadow);
        }
    }
    /**
     * Draws a multi-line {@link Component} using {@code "\n"} as the line
     * separator. The component is converted to its plain string form for layout.
     *
     * @param text  the component to draw
     * @param x     the x position
     * @param y     the y position of the first line
     * @param color the packed ARGB text color
     */
    public void drawText(Component text, int x, int y, int color)
    {
        // Split text by new line
        String[] lines = text.getString().split("\n");
        int lineHeight = graphics.getFontLineHeight();
        for(int i = 0; i < lines.length; i++)
        {
            graphics.drawString(font, lines[i], x, y + i*lineHeight, color);
        }
    }

    /**
     * Draws a multi-line {@link Component} with optional drop shadow.
     *
     * @param text       the component to draw
     * @param x          the x position
     * @param y          the y position of the first line
     * @param color      the packed ARGB text color
     * @param dropShadow if {@code true}, a drop shadow is rendered behind each line
     */
    public void drawText(Component text, int x, int y, int color, boolean dropShadow)
    {
        // Split text by new line
        String[] lines = text.getString().split("\n");
        int lineHeight = graphics.getFontLineHeight();
        for(int i = 0; i < lines.length; i++)
        {
            graphics.drawString(font, lines[i], x, y + i*lineHeight, color, dropShadow);
        }
    }
    /**
     * Draws multi-line text scaled by the given font scale.
     *
     * @param text      the text to draw
     * @param x         the x position
     * @param y         the y position
     * @param color     the packed ARGB text color
     * @param fontScale the additional scale applied to the font size
     */
    public void drawText(String text, int x, int y, int color, float fontScale)
    {
        pushPose();
        translate(x, y, 0.f);
        scale(fontScale, fontScale, 1.f);
        // Split text by new line
        String[] lines = text.split("\n");
        int lineHeight = graphics.getFontLineHeight();
        for(int i = 0; i < lines.length; i++)
        {
            graphics.drawString(font, lines[i], 0, i*lineHeight, color);
        }
        popPose();
    }
    /**
     * Draws multi-line text scaled by the given font scale, with optional drop
     * shadow.
     *
     * @param text       the text to draw
     * @param x          the x position
     * @param y          the y position
     * @param color      the packed ARGB text color
     * @param dropShadow if {@code true}, a drop shadow is rendered behind each line
     * @param fontScale  the additional scale applied to the font size
     */
    public void drawText(String text, int x, int y, int color, boolean dropShadow, float fontScale)
    {
        pushPose();
        translate(x, y, 0.f);
        scale(fontScale, fontScale, 1.f);
        // Split text by new line
        String[] lines = text.split("\n");
        int lineHeight = graphics.getFontLineHeight();
        for(int i = 0; i < lines.length; i++)
        {
            graphics.drawString(font, lines[i], 0, i*lineHeight, color, dropShadow);
        }
        popPose();
    }

    /**
     * Draws a multi-line {@link Component} scaled by the given font scale.
     *
     * @param text      the component to draw
     * @param x         the x position
     * @param y         the y position
     * @param color     the packed ARGB text color
     * @param fontScale the additional scale applied to the font size
     */
    public void drawText(Component text, int x, int y, int color, float fontScale)
    {
        pushPose();
        translate(x, y, 0.f);
        scale(fontScale, fontScale, 1.f);
        // Split text by new line
        String[] lines = text.getString().split("\n");
        int lineHeight = graphics.getFontLineHeight();
        for(int i = 0; i < lines.length; i++)
        {
            graphics.drawString(font, lines[i], 0, i*lineHeight, color);
        }
        popPose();
    }
    /**
     * Draws a multi-line {@link Component} scaled by the given font scale, with
     * optional drop shadow.
     *
     * @param text       the component to draw
     * @param x          the x position
     * @param y          the y position
     * @param color      the packed ARGB text color
     * @param dropShadow if {@code true}, a drop shadow is rendered behind each line
     * @param fontScale  the additional scale applied to the font size
     */
    public void drawText(Component text, int x, int y, int color, boolean dropShadow, float fontScale)
    {
        pushPose();
        translate(x, y, 0.f);
        scale(fontScale, fontScale, 1.f);
        // Split text by new line
        String[] lines = text.getString().split("\n");
        int lineHeight = graphics.getFontLineHeight();
        for(int i = 0; i < lines.length; i++)
        {
            graphics.drawString(font, lines[i], 0, i*lineHeight, color, dropShadow);
        }
        popPose();
    }


    /**
     * Draws a single line segment of a given thickness between two points.
     * Delegates to {@link IGraphics#drawLine(int, int, int, int, float, int)}.
     *
     * @param x1        the start x coordinate
     * @param y1        the start y coordinate
     * @param x2        the end x coordinate
     * @param y2        the end y coordinate
     * @param thickness the line thickness in GUI pixels
     * @param color     the packed ARGB color
     */
    public void drawLine(int x1, int y1, int x2, int y2, float thickness,  int color)
    {
        graphics.drawLine(x1, y1, x2, y2, thickness, color);
    }

    /**
     * Renders the contents of a {@link VertexBuffer} as quads in a single batch.
     * Delegates to {@link IGraphics#drawVertexBuffer_QUADS(VertexBuffer)}.
     *
     * @param buffer the vertex buffer to render
     */
    public void drawVertexBuffer_QUADS(VertexBuffer buffer) {
        graphics.drawVertexBuffer_QUADS(buffer);
    }

    /**
     * Fills a rectangle of the given size with a solid color.
     *
     * @param x      the x position
     * @param y      the y position
     * @param width  the rectangle width
     * @param height the rectangle height
     * @param color  the packed ARGB fill color
     */
    public void drawRect(int x,int y, int width, int height, int color)
    {
        graphics.fill(x,y,width+x,height+y,color);
    }

    /**
     * Fills a rectangle with a vertical color gradient.
     *
     * @param x         the x position
     * @param y         the y position
     * @param width     the rectangle width
     * @param height    the rectangle height
     * @param colorFrom the packed ARGB color at the top
     * @param colorTo   the packed ARGB color at the bottom
     */
    public void drawGradient(int x, int y, int width, int height, int colorFrom, int colorTo)
    {
        graphics.fillGradient(x,y,width+x,height+y,colorFrom,colorTo);
    }

    /**
     * Renders a 1px outline around the given rectangle.
     *
     * @param x      the x position
     * @param y      the y position
     * @param width  the rectangle width
     * @param height the rectangle height
     * @param color  the packed ARGB outline color
     */
    public void drawOutline(int x, int y, int width, int height, int color)
    {
        graphics.renderOutline(x,y,width,height,color);
    }

    /**
     * Draws a tooltip at the given location, transparently pausing the active
     * scissor rectangle (if any) so the tooltip is not clipped.
     *
     * @param tooltip the tooltip text component
     * @param x       the x position
     * @param y       the y position
     */
    public void drawTooltip(Component tooltip, int x, int y)
    {
        if(isScissorEnabled())
        {
            scissorPause();
            graphics.renderTooltip(font, tooltip, x,y);
            scissorResume();
            return;
        }
        graphics.renderTooltip(font, tooltip, x,y);
    }
    /**
     * Draws a multi-line string tooltip, treating {@code "\n"} as the line
     * separator. The active scissor rectangle is paused while drawing.
     *
     * @param tooltip the tooltip text (may contain newlines)
     * @param x       the x position
     * @param y       the y position
     */
    public void drawTooltip(String tooltip, int x, int y)
    {
        List<Component> tooltipList = new ArrayList<>();
        // split by newline
        String[] lines = tooltip.split("\n");
        for(String line : lines)
        {
            tooltipList.add(Component.nullToEmpty(line));
        }
        if(isScissorEnabled())
        {
            scissorPause();
            graphics.renderTooltip(font, tooltipList, x,y);
            scissorResume();
            return;
        }
        graphics.renderTooltip(font, tooltipList, x,y);
    }

    /**
     * Draws an item tooltip at the given location. The active scissor rectangle
     * is paused while drawing so the tooltip is not clipped.
     *
     * @param stack the item stack whose tooltip should be drawn
     * @param x     the x position
     * @param y     the y position
     */
    public void drawTooltip(ItemStack stack, int x, int y)
    {
        if(isScissorEnabled())
        {
            scissorPause();
            graphics.renderTooltip(font, stack, x,y);
            scissorResume();
            return;
        }
        graphics.renderTooltip(font, stack, x,y);
    }

    /**
     * Renders an item stack and its standard decorations using the given seed
     * for animated effects.
     *
     * @param item the item stack to render
     * @param x    the x position
     * @param y    the y position
     * @param seed the seed used for animated effects
     */
    public void drawItem(ItemStack item, int x, int y, int seed)
    {
        graphics.renderItem(item, font, x, y, seed);
    }

    /**
     * Renders an item stack along with its decorations and an explicit count
     * label drawn above the standard decorations when the stack contains more
     * than one item.
     *
     * @param item the item stack to render
     * @param x    the x position
     * @param y    the y position
     * @param seed the seed used for animated effects
     */
    public void drawItemWithDecoration(ItemStack item, int x, int y, int seed)
    {
        graphics.renderItem(item, font, x, y, seed);
        int count = item.getCount();
        if(count > 1)
        {
            // Render item count
            String s = String.valueOf(count);
            pushPose();
            graphics.translate(0.0D, 0.0D, (double)(200));
            drawText(s, x + 19 - 2 - graphics.getTextWidth(s), y + 6 + 3, 16777215);
            popPose();
        }
    }
    /**
     * Renders an item stack with decorations at an explicit z position.
     *
     * @param item the item stack to render
     * @param x    the x position
     * @param y    the y position
     * @param z    the z (depth) offset
     * @param seed the seed used for animated effects
     */
    public void drawItemWithDecoration(ItemStack item, int x, int y, int z, int seed)
    {
        pushPose();
        graphics.translate(0.0D, 0.0D, (double)(z));
        graphics.renderItem(item, font, x, y, seed);
        int count = item.getCount();
        if(count > 1)
        {
            // Render item count
            String s = String.valueOf(count);
            pushPose();
            graphics.translate(0.0D, 0.0D, (double)(200));
            drawText(s, x + 19 - 2 - graphics.getTextWidth(s), y + 6 + 3, 16777215);
            popPose();
        }
        popPose();
    }

    /**
     * Draws a sub-region of a texture, assuming the texture dimensions equal the
     * requested {@code width} and {@code height}.
     *
     * @param texture the texture resource location
     * @param x       the destination x coordinate
     * @param y       the destination y coordinate
     * @param uOffset the u (horizontal) texture offset
     * @param vOffset the v (vertical) texture offset
     * @param width   the rendered width
     * @param height  the rendered height
     */
    //public void drawTexture(ResourceLocation texture, int x, int y,  int uOffset, int vOffset, int width, int height) // mc<=1.21.10
    public void drawTexture(Identifier texture, int x, int y,  int uOffset, int vOffset, int width, int height) // mc>=1.21.11
    {
        graphics.blit(texture, x, y, uOffset, vOffset, width, height);
    }

    /**
     * Draws a sub-region of a texture using floating-point UV offsets and
     * explicit total texture dimensions.
     *
     * @param atlasLocation the texture resource location
     * @param x             the destination x coordinate
     * @param y             the destination y coordinate
     * @param uOffset       the u (horizontal) texture offset
     * @param vOffset       the v (vertical) texture offset
     * @param width         the rendered width
     * @param height        the rendered height
     * @param textureWidth  the total texture width
     * @param textureHeight the total texture height
     */
    //public void drawTexture(ResourceLocation atlasLocation, int x, int y, float uOffset, float vOffset, int width, int height, int textureWidth, int textureHeight) // mc<=1.21.10
    public void drawTexture(Identifier atlasLocation, int x, int y, float uOffset, float vOffset, int width, int height, int textureWidth, int textureHeight) // mc>=1.21.11
    {
        graphics.blit(atlasLocation, x, y, uOffset, vOffset, width, height, textureWidth, textureHeight);
    }

    /**
     * Convenience wrapper around {@link ResourceLocation#fromNamespaceAndPath(String, String)}
     * for use within mod code.
     *
     * @param modID the mod namespace
     * @param path  the resource path under that namespace
     * @return a resource location for the given namespace and path
     */
    //public static ResourceLocation createResourceLocation(String modID, String path) // mc<=1.21.10
    public static Identifier createResourceLocation(String modID, String path) // mc>=1.21.11
    {
        //return ResourceLocation.fromNamespaceAndPath(modID, path); // mc<=1.21.10
        return Identifier.fromNamespaceAndPath(modID, path); // mc>=1.21.11
    }

    /**
     * Enables a scissor rectangle in GUI coordinates. The provided rectangle is
     * scaled into window coordinates internally.
     *
     * @param rect the scissor area in GUI coordinates
     */
    public void enableScissor(Rectangle rect)
    {
        globalScissorArea = rect;
        if (offscreenScissorScale > 0) {
            int s = offscreenScissorScale;
            int glX = rect.x * s;
            int glY = offscreenFramebufferHeight - (rect.y + rect.height) * s;
            int glW = rect.width * s;
            int glH = rect.height * s;
            org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
            org.lwjgl.opengl.GL11.glScissor(glX, glY, glW, glH);
            return;
        }
        int x1 = (int)((float)rect.x * guiScale);
        int y1 = (int)((float)rect.y * guiScale);
        int x2 = (int)(((float)rect.x+(float)rect.width)*guiScale);
        int y2 = (int)(((float)rect.y+(float)rect.height)*guiScale);

        graphics.enableScissor(x1,y1,x2,y2);
    }

    /**
     * Disables the active scissor rectangle, if any.
     */
    public void disableScissor()
    {
        globalScissorArea = null;
        if (offscreenScissorScale > 0) {
            org.lwjgl.opengl.GL11.glDisable(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
            return;
        }
        graphics.disableScissor();
    }

    /**
     * @return {@code true} if a scissor rectangle is currently active
     */
    public boolean isScissorEnabled()
    {
        return globalScissorArea != null;
    }

    /**
     * @return the active scissor area in GUI coordinates, or {@code null} if no
     *         scissor is currently enabled
     */
    public Rectangle getScissorArea()
    {
        return globalScissorArea;
    }

    /**
     * Temporarily disables scissor without forgetting the current scissor area;
     * pair with {@link #scissorResume()} to restore it.
     */
    public void scissorPause()
    {
        if (offscreenScissorScale > 0) {
            org.lwjgl.opengl.GL11.glDisable(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
            return;
        }
        graphics.disableScissor();
    }

    /**
     * Re-enables the scissor area saved by a previous {@link #scissorPause()}
     * call. Has no effect if no scissor area is currently set.
     */
    public void scissorResume()
    {
        if(globalScissorArea != null)
        {
            enableScissor(globalScissorArea);
        }
    }

    /**
     * Translates the current pose by the given offsets.
     *
     * @param x the x translation
     * @param y the y translation
     * @param z the z translation
     */
    public void translate(float x, float y, float z)
    {
        graphics.translate(x, y, z);
    }

    /**
     * Translates the current pose by the given offsets.
     *
     * @param x the x translation
     * @param y the y translation
     * @param z the z translation
     */
    public void translate(double x, double y, double z)
    {
        graphics.translate(x, y, z);
    }

    /**
     * Scales the current pose by the given per-axis factors.
     *
     * @param x the x scale factor
     * @param y the y scale factor
     * @param z the z scale factor
     */
    public void scale(float x, float y, float z)
    {
        graphics.scale(x, y, z);
    }

    /**
     * Multiplies the current pose by the given rotation.
     *
     * @param quaternion the rotation to apply
     */
    public void mulPose(Quaternionf quaternion)
    {
        graphics.mulPose(quaternion);
    }

    /**
     * Rotates the current pose around the given pivot point.
     *
     * @param quaternion the rotation to apply
     * @param x          the x coordinate of the pivot
     * @param y          the y coordinate of the pivot
     * @param z          the z coordinate of the pivot
     */
    public void rotateAround(Quaternionf quaternion, float x, float y, float z)
    {
        graphics.rotateAround(quaternion, x, y, z);
    }

    /**
     * Pushes a copy of the current pose onto the pose stack.
     */
    public void pushPose()
    {
        graphics.pushPose();
    }

    /**
     * Pops the most recently pushed pose, reverting to the previous state.
     */
    public void popPose()
    {
        graphics.popPose();
    }

    /**
     * Sets the sound player callback used by GUI elements to play local sounds.
     * <p>
     * On the client, the hosting screen injects a callback that uses
     * {@code Minecraft.getInstance().level.playLocalSound(...)}. On the server
     * this remains {@code null} and sound requests are silently ignored.
     *
     * @param soundPlayer the sound player callback, or {@code null} to disable
     */
    public void setSoundPlayer(SoundPlayer soundPlayer)
    {
        this.soundPlayer = soundPlayer;
    }

    /**
     * Plays a local sound using the configured sound player callback.
     * Has no effect if no sound player has been set (server-side).
     *
     * @param sound  the sound event to play
     * @param volume the volume multiplier
     * @param pitch  the pitch multiplier
     */
    public void playLocalSound(SoundEvent sound, float volume, float pitch)
    {
        if(soundPlayer != null)
            soundPlayer.play(sound, volume, pitch);
    }

}
