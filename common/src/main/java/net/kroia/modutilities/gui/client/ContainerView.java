package net.kroia.modutilities.gui.client;

import com.google.common.collect.Sets;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.datafixers.util.Pair;
import net.kroia.modutilities.gui.Gui;
import net.kroia.modutilities.gui.GuiTexture;
import net.kroia.modutilities.gui.elements.base.GuiElement;
import net.minecraft.ChatFormatting;
//import net.minecraft.Util; // mc<=1.21.10
import net.minecraft.util.Util; // mc>=1.21.11
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
//import net.minecraft.client.renderer.RenderType; // mc<=1.21.10
import net.minecraft.client.renderer.rendertype.RenderType; import net.minecraft.client.renderer.rendertype.RenderTypes; // mc>=1.21.11
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
//import net.minecraft.resources.ResourceLocation; // mc<=1.21.10
import net.minecraft.resources.Identifier; // mc>=1.21.11
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
//import net.minecraft.world.inventory.ClickType; // mc<=1.21.11
import net.minecraft.world.inventory.ContainerInput; // mc>=26.1
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.Iterator;
import java.util.List;
import java.util.Set;

import static net.minecraft.client.gui.screens.Screen.getTooltipFromItem;


/**
 * GUI element wrapper around a Minecraft {@link AbstractContainerMenu} that
 * reproduces vanilla container-screen behavior (slot rendering, click handling,
 * quick-craft drag distribution, snap-back animation, etc.) inside a
 * {@link GuiElement}.
 * <p>
 * This class is intended as the base for custom inventory/container screens.
 * Subclasses typically only need to provide a background texture and the
 * server-synced menu instance; this class handles input, item-stack rendering,
 * and tooltips. It also exposes hooks such as {@link #containerTick()},
 * {@link #renderLabels(int, int)}, and {@link #renderTooltip(int, int)} for
 * customization.
 *
 * @param <T> the concrete {@link AbstractContainerMenu} type backing this view
 *
 * @apiNote {@link #tick()} is null-safe with respect to {@code minecraft.player}
 *          so it can be invoked while the player is unavailable (e.g., during
 *          screen transitions) without throwing.
 */
public class ContainerView<T extends AbstractContainerMenu> extends GuiElement implements MenuAccess<T> {

    private static final float SNAPBACK_SPEED = 100.0F;
    private static final int QUICKDROP_DELAY = 500;
    public static final int SLOT_ITEM_BLIT_OFFSET = 100;
    private static final int HOVER_ITEM_BLIT_OFFSET = 200;
    protected int titleLabelX;
    protected int titleLabelY;
    protected int inventoryLabelX;
    protected int inventoryLabelY;
    protected final T menu;
    protected final Component playerInventoryTitle;
    protected final Component title;

    protected Slot hoveredSlot;

    private Slot clickedSlot;

    private Slot snapbackEnd;

    private Slot quickdropSlot;

    private Slot lastClickSlot;
    private boolean isSplittingStack;
    private ItemStack draggingItem;
    private int snapbackStartX;
    private int snapbackStartY;
    private long snapbackTime;
    private ItemStack snapbackItem;
    private long quickdropTime;
    protected final Set<Slot> quickCraftSlots;
    protected boolean isQuickCrafting;
    private int quickCraftingType;
    private int quickCraftingButton;
    private boolean skipNextRelease;
    private int quickCraftingRemainder;
    private long lastClickTime;
    private int lastClickButton;
    private boolean doubleclick;
    private ItemStack lastQuickMoved;
    protected int slotColor;

    protected Minecraft minecraft = Minecraft.getInstance();

    public final GuiTexture background_texture;

    private Runnable onCloseEvent;

    /**
     * Creates a new {@code ContainerView} for the given menu, sized to match
     * the supplied background texture.
     *
     * @param pMenu              the synced container menu to render and interact with
     * @param pPlayerInventory   the local player's inventory, used for the player-section title
     * @param pTitle             the title text rendered at the top of the screen
     * @param pBackgroundTexture the background texture; its dimensions also define the element size
     */
    public ContainerView(T pMenu, Inventory pPlayerInventory, Component pTitle, GuiTexture pBackgroundTexture) {
        super(0, 0, pBackgroundTexture.getWidth(), pBackgroundTexture.getHeight());
        this.background_texture = pBackgroundTexture;
        this.title = pTitle;
        this.draggingItem = ItemStack.EMPTY;
        this.snapbackItem = ItemStack.EMPTY;
        this.quickCraftSlots = Sets.newHashSet();
        this.lastQuickMoved = ItemStack.EMPTY;
        this.slotColor = -2130706433;
        this.menu = pMenu;
        this.playerInventoryTitle = pPlayerInventory.getDisplayName();
        this.skipNextRelease = true;
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = 8;

    }

    private boolean isSameInventory(Slot pSlot, Slot pOtherSlot) {
        return pSlot != null && pOtherSlot != null && pSlot.container == pOtherSlot.container;
    }
    /** @return whether the mapping is bound to this keyboard key, default binding or not */
    public static boolean isActiveAndMatches(KeyMapping key, int keySym, int scanCode) {
        return InputCompat.matchesKey(key, keySym, scanCode);
    }
    /** @return whether the mapping is bound to this mouse button, default binding or not */
    public static boolean isActiveAndMatches(KeyMapping key, int mouseButton) {
        return InputCompat.matchesMouse(key, mouseButton);
    }

    @Override
    public void init() {
        super.init();
    }
    @Override
    public void renderBackground() {
        drawTexture(background_texture.getResourceLocation(), 0, 0, 0,0, getWidth(), getHeight(),
                background_texture.getWidth(), background_texture.getHeight());
    }

    @Override
    public void render() {
        int i = 0;
        int j = 0;
        //RenderSystem.disableDepthTest(); // mc<=1.21.4 (1.21.5: depth state belongs to the RenderPipeline)
        this.hoveredSlot = null;
        int pMouseX = getMouseX();
        int pMouseY = getMouseY();

        int j2;
        int k2;
        for(int k = 0; k < this.menu.slots.size(); ++k) {
            Slot slot = (Slot)this.menu.slots.get(k);
            if (slot.isActive()) {
                this.renderSlot(slot);
            }

            if (this.isHovering(slot, (double)pMouseX, (double)pMouseY) && slot.isActive()) {
                this.hoveredSlot = slot;
                j2 = slot.x;
                k2 = slot.y;
                if (this.hoveredSlot.isHighlightable()) {
                    renderSlotHighlight(j2, k2, 0, this.getSlotColor(k));
                }
            }
        }

        this.renderLabels(pMouseX, pMouseY);
        ItemStack itemstack = this.draggingItem.isEmpty() ? this.menu.getCarried() : this.draggingItem;
        if (!itemstack.isEmpty()) {
            //int l1 = true;
            j2 = this.draggingItem.isEmpty() ? 8 : 16;
            String s = null;
            if (!this.draggingItem.isEmpty() && this.isSplittingStack) {
                itemstack = itemstack.copyWithCount(Mth.ceil((float)itemstack.getCount() / 2.0F));
            } else if (this.isQuickCrafting && this.quickCraftSlots.size() > 1) {
                itemstack = itemstack.copyWithCount(this.quickCraftingRemainder);
                if (itemstack.isEmpty()) {
                    s = ChatFormatting.YELLOW + "0";
                }
            }

            this.renderFloatingItem(itemstack, pMouseX - i - 8, pMouseY - j - j2);
        }

        if (!this.snapbackItem.isEmpty()) {
            float f = (float)(Util.getMillis() - this.snapbackTime) / 100.0F;
            if (f >= 1.0F) {
                f = 1.0F;
                this.snapbackItem = ItemStack.EMPTY;
            }

            j2 = this.snapbackEnd.x - this.snapbackStartX;
            k2 = this.snapbackEnd.y - this.snapbackStartY;
            int j1 = this.snapbackStartX + (int)((float)j2 * f);
            int k1 = this.snapbackStartY + (int)((float)k2 * f);
            this.renderFloatingItem(this.snapbackItem, j1, k1);
        }
        //RenderSystem.enableDepthTest(); // mc<=1.21.4
        renderTooltip(pMouseX, pMouseY);
    }

    @Override
    protected void layoutChanged() {
        this.inventoryLabelY = (int)((float)getHeight()*0.433f);
    }

    /**
     * Registers a runnable invoked when this view is closed via {@link #onClose()}.
     *
     * @param pOnCloseEvent a callback to run on close, or {@code null} to clear
     */
    public void setOnCloseEvent(Runnable pOnCloseEvent) {
        onCloseEvent = pOnCloseEvent;
    }

    /**
     * Renders a default white-ish highlight overlay on top of a slot at the
     * given pixel coordinates.
     *
     * @param pX          slot x-coordinate in element-local space
     * @param pY          slot y-coordinate in element-local space
     * @param pBlitOffset the Z offset to render the highlight at
     */
    public void renderSlotHighlight(int pX, int pY, int pBlitOffset) {
        renderSlotHighlight(pX, pY, pBlitOffset, -2130706433);
    }

    /**
     * Renders a tinted highlight overlay on top of a slot at the given pixel
     * coordinates.
     *
     * @param x          slot x-coordinate in element-local space
     * @param y          slot y-coordinate in element-local space
     * @param blitOffset the Z offset to render the highlight at
     * @param color      the highlight color in {@code 0xAARRGGBB} format
     */
    public void renderSlotHighlight(int x, int y, int blitOffset, int color) {
        if(getRoot() != null && getRoot().getGraphics() instanceof net.kroia.modutilities.gui.client.ClientGraphics cg) {
            //cg.fillGradient(RenderType.guiOverlay(), x, y, x + 16, y + 16, color, color, blitOffset); // mc<=1.21.5
        cg.fillGradient(x, y, x + 16, y + 16, color, color); // mc>=1.21.6 (no overlay RenderType/z; drawn after the item, so on top)
        }
    }

    protected void renderTooltip(int pX, int pY) {
        if (this.menu.getCarried().isEmpty() && this.hoveredSlot != null && this.hoveredSlot.hasItem()) {
            ItemStack itemstack = this.hoveredSlot.getItem();
            drawTooltip(itemstack, pX, pY);
        }

    }

    protected List<Component> getTooltipFromContainerItem(ItemStack pStack) {
        return getTooltipFromItem(minecraft, pStack);
    }

    private void renderFloatingItem(ItemStack pStack, int pX, int pY) {
        graphicsPushPose();
        graphicsTranslate(0.0F, 0.0F, 232.0F);
        drawItemWithDecoration(pStack, pX, pY);
        graphicsPopPose();
    }

    protected void renderLabels(int pMouseX, int pMouseY) {
        drawText(this.title, this.titleLabelX, this.titleLabelY, 4210752, false);
        drawText(this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 4210752, false);
    }

    //protected abstract void renderBg(GuiGraphics var1, float var2, int var3, int var4);

    private void renderSlot(Slot pSlot) {
        int i = pSlot.x;
        int j = pSlot.y;
        ItemStack itemstack = pSlot.getItem();
        boolean flag = false;
        boolean flag1 = pSlot == this.clickedSlot && !this.draggingItem.isEmpty() && !this.isSplittingStack;
        ItemStack itemstack1 = this.menu.getCarried();
        String s = null;
        if (pSlot == this.clickedSlot && !this.draggingItem.isEmpty() && this.isSplittingStack && !itemstack.isEmpty()) {
            itemstack = itemstack.copyWithCount(itemstack.getCount() / 2);
        } else if (this.isQuickCrafting && this.quickCraftSlots.contains(pSlot) && !itemstack1.isEmpty()) {
            if (this.quickCraftSlots.size() == 1) {
                return;
            }

            if (AbstractContainerMenu.canItemQuickReplace(pSlot, itemstack1, true) && this.menu.canDragTo(pSlot)) {
                flag = true;
                int k = Math.min(itemstack1.getMaxStackSize(), pSlot.getMaxStackSize(itemstack1));
                int l = pSlot.getItem().isEmpty() ? 0 : pSlot.getItem().getCount();
                //int i1 = AbstractContainerMenu.getQuickCraftPlaceCount(this.quickCraftSlots, this.quickCraftingType, itemstack1) + l; // mc<=1.21.11
                int i1 = AbstractContainerMenu.getQuickCraftPlaceCount(this.quickCraftSlots.size(), this.quickCraftingType, itemstack1) + l; // mc>=26.1
                if (i1 > k) {
                    i1 = k;
                    String var10000 = ChatFormatting.YELLOW.toString();
                    s = var10000 + k;
                }

                itemstack = itemstack1.copyWithCount(i1);
            } else {
                this.quickCraftSlots.remove(pSlot);
                this.recalculateQuickCraftRemaining();
            }
        }

        graphicsPushPose();
        graphicsTranslate(0.0F, 0.0F, 100.0F);
        if (itemstack.isEmpty() && pSlot.isActive()) {
            //Pair<ResourceLocation, ResourceLocation> pair = pSlot.getNoItemIcon(); // mc<=1.21.3
            //if (pair != null) { // mc<=1.21.3
            //    TextureAtlasSprite textureatlassprite = (TextureAtlasSprite)minecraft.getTextureAtlas((ResourceLocation)pair.getFirst()).apply((ResourceLocation)pair.getSecond()); // mc<=1.21.3
            //ResourceLocation noItemIcon = pSlot.getNoItemIcon(); // mc>=1.21.4 mc<=1.21.10
            Identifier noItemIcon = pSlot.getNoItemIcon(); // mc>=1.21.11
            if (noItemIcon != null) { // mc>=1.21.4
                //TextureAtlasSprite textureatlassprite = minecraft.getGuiSprites().getSprite(noItemIcon); // mc>=1.21.4 mc<=1.21.8
                TextureAtlasSprite textureatlassprite = minecraft.getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.GUI).getSprite(noItemIcon); // mc>=1.21.9
                if(getRoot() != null && getRoot().getGraphics() instanceof net.kroia.modutilities.gui.client.ClientGraphics cg) {
                    cg.blit(i, j, 0, 16, 16, textureatlassprite);
                }
                flag1 = true;
            }
        }

        if (!flag1) {
            if (flag) {
                drawRect(i, j, 16, 16, -2130706433);
            }
            drawItemWithDecoration(itemstack, i, j);
        }

        graphicsPopPose();
    }

    private void recalculateQuickCraftRemaining() {
        ItemStack itemstack = this.menu.getCarried();
        if (!itemstack.isEmpty() && this.isQuickCrafting) {
            if (this.quickCraftingType == 2) {
                this.quickCraftingRemainder = itemstack.getMaxStackSize();
            } else {
                this.quickCraftingRemainder = itemstack.getCount();

                int i;
                int k;
                for(Iterator var2 = this.quickCraftSlots.iterator(); var2.hasNext(); this.quickCraftingRemainder -= k - i) {
                    Slot slot = (Slot)var2.next();
                    ItemStack itemstack1 = slot.getItem();
                    i = itemstack1.isEmpty() ? 0 : itemstack1.getCount();
                    int j = Math.min(itemstack.getMaxStackSize(), slot.getMaxStackSize(itemstack));
                    //k = Math.min(AbstractContainerMenu.getQuickCraftPlaceCount(this.quickCraftSlots, this.quickCraftingType, itemstack) + i, j); // mc<=1.21.11
                    k = Math.min(AbstractContainerMenu.getQuickCraftPlaceCount(this.quickCraftSlots.size(), this.quickCraftingType, itemstack) + i, j); // mc>=26.1
                }
            }
        }

    }

    private Slot findSlot(double pMouseX, double pMouseY) {
        for(int i = 0; i < this.menu.slots.size(); ++i) {
            Slot slot = this.menu.slots.get(i);
            if (this.isHovering(slot, pMouseX, pMouseY) && slot.isActive()) {
                return slot;
            }
        }

        return null;
    }

    @Override
    public boolean mouseClickedOverElement(int rawButton) {
        int pButton = InputCompat.containerClickButton(rawButton);
        int pMouseX = getMouseX();
        int pMouseY = getMouseY();
        boolean flag = isActiveAndMatches(minecraft.options.keyPickItem, rawButton);
        Slot slot = this.findSlot(pMouseX, pMouseY);
        long i = Util.getMillis();
        this.doubleclick = this.lastClickSlot == slot && i - this.lastClickTime < 250L && this.lastClickButton == pButton;
        this.skipNextRelease = false;
        if (pButton != 0 && pButton != 1 && !flag) {
            this.checkHotbarMouseClicked(rawButton);
        } else {
            int j = 0;
            int k = 0;
            boolean flag1 = this.hasClickedOutside(pMouseX, pMouseY, j, k, pButton);
            if (slot != null) {
                flag1 = false;
            }

            int l = -1;
            if (slot != null) {
                l = slot.index;
            }

            if (flag1) {
                l = -999;
            }

            if (InputCompat.touchscreen() && flag1 && this.menu.getCarried().isEmpty()) {
                this.onClose();
                return true;
            }

            if (l != -1) {
                if (InputCompat.touchscreen()) {
                    if (slot != null && slot.hasItem()) {
                        this.clickedSlot = slot;
                        this.draggingItem = ItemStack.EMPTY;
                        this.isSplittingStack = pButton == 1;
                    } else {
                        this.clickedSlot = null;
                    }
                } else if (!this.isQuickCrafting) {
                    if (this.menu.getCarried().isEmpty()) {
                        if (isActiveAndMatches(minecraft.options.keyPickItem, rawButton)) {
                            //this.slotClicked(slot, l, pButton, ClickType.CLONE); // mc<=1.21.11
                            this.slotClicked(slot, l, pButton, ContainerInput.CLONE); // mc>=26.1
                        } else {
                            boolean flag2 = l != -999 && (InputCompat.isKeyDown(InputConstants.KEY_LSHIFT) || InputCompat.isKeyDown(InputConstants.KEY_RSHIFT));
                            //ClickType clicktype = ClickType.PICKUP; // mc<=1.21.11
                            ContainerInput clicktype = ContainerInput.PICKUP; // mc>=26.1
                            if (flag2) {
                                this.lastQuickMoved = slot.hasItem() ? slot.getItem().copy() : ItemStack.EMPTY;
                                //clicktype = ClickType.QUICK_MOVE; // mc<=1.21.11
                                clicktype = ContainerInput.QUICK_MOVE; // mc>=26.1
                            } else if (l == -999) {
                                //clicktype = ClickType.THROW; // mc<=1.21.11
                                clicktype = ContainerInput.THROW; // mc>=26.1
                            }

                            this.slotClicked(slot, l, pButton, clicktype);
                        }

                        this.skipNextRelease = true;
                    } else {
                        this.isQuickCrafting = true;
                        this.quickCraftingButton = pButton;
                        this.quickCraftSlots.clear();
                        if (pButton == 0) {
                            this.quickCraftingType = 0;
                        } else if (pButton == 1) {
                            this.quickCraftingType = 1;
                        } else if (isActiveAndMatches(minecraft.options.keyPickItem, rawButton)) {
                            this.quickCraftingType = 2;
                        }
                    }
                }
            }
        }

        this.lastClickSlot = slot;
        this.lastClickTime = i;
        this.lastClickButton = pButton;
        return true;

    }

    private void checkHotbarMouseClicked(int pKeyCode) {
        if (this.hoveredSlot != null && this.menu.getCarried().isEmpty()) {
            if (InputCompat.matchesMouse(minecraft.options.keySwapOffhand, pKeyCode)) {
                //this.slotClicked(this.hoveredSlot, this.hoveredSlot.index, 40, ClickType.SWAP); // mc<=1.21.11
                this.slotClicked(this.hoveredSlot, this.hoveredSlot.index, 40, ContainerInput.SWAP); // mc>=26.1
                return;
            }

            for(int i = 0; i < 9; ++i) {
                if (InputCompat.matchesMouse(minecraft.options.keyHotbarSlots[i], pKeyCode)) {
                    //this.slotClicked(this.hoveredSlot, this.hoveredSlot.index, i, ClickType.SWAP); // mc<=1.21.11
                    this.slotClicked(this.hoveredSlot, this.hoveredSlot.index, i, ContainerInput.SWAP); // mc>=26.1
                }
            }
        }

    }

    protected boolean hasClickedOutside(double pMouseX, double pMouseY, int pGuiLeft, int pGuiTop, int pMouseButton) {
        return pMouseX < (double)pGuiLeft || pMouseY < (double)pGuiTop || pMouseX >= (double)(pGuiLeft + background_texture.getWidth()) || pMouseY >= (double)(pGuiTop + background_texture.getHeight());
    }


    @Override
    public boolean mouseDragged(int rawButton, double pDragX, double pDragY) {
        int pButton = InputCompat.containerClickButton(rawButton);
        int pMouseX = getMouseX();
        int pMouseY = getMouseY();
        Slot slot = this.findSlot(pMouseX, pMouseY);
        ItemStack itemstack = this.menu.getCarried();
        if (this.clickedSlot != null && InputCompat.touchscreen()) {
            if (pButton == 0 || pButton == 1) {
                if (this.draggingItem.isEmpty()) {
                    if (slot != this.clickedSlot && !this.clickedSlot.getItem().isEmpty()) {
                        this.draggingItem = this.clickedSlot.getItem().copy();
                    }
                } else if (this.draggingItem.getCount() > 1 && slot != null && AbstractContainerMenu.canItemQuickReplace(slot, this.draggingItem, false)) {
                    long i = Util.getMillis();
                    if (this.quickdropSlot == slot) {
                        if (i - this.quickdropTime > 500L) {
                            //this.slotClicked(this.clickedSlot, this.clickedSlot.index, 0, ClickType.PICKUP); // mc<=1.21.11
                            this.slotClicked(this.clickedSlot, this.clickedSlot.index, 0, ContainerInput.PICKUP); // mc>=26.1
                            //this.slotClicked(slot, slot.index, 1, ClickType.PICKUP); // mc<=1.21.11
                            this.slotClicked(slot, slot.index, 1, ContainerInput.PICKUP); // mc>=26.1
                            //this.slotClicked(this.clickedSlot, this.clickedSlot.index, 0, ClickType.PICKUP); // mc<=1.21.11
                            this.slotClicked(this.clickedSlot, this.clickedSlot.index, 0, ContainerInput.PICKUP); // mc>=26.1
                            this.quickdropTime = i + 750L;
                            this.draggingItem.shrink(1);
                        }
                    } else {
                        this.quickdropSlot = slot;
                        this.quickdropTime = i;
                    }
                }
            }
        } else if (this.isQuickCrafting && slot != null && !itemstack.isEmpty() && (itemstack.getCount() > this.quickCraftSlots.size() || this.quickCraftingType == 2) && AbstractContainerMenu.canItemQuickReplace(slot, itemstack, true) && slot.mayPlace(itemstack) && this.menu.canDragTo(slot)) {
            this.quickCraftSlots.add(slot);
            this.recalculateQuickCraftRemaining();
        }

        return true;
    }

    @Override
    public void mouseReleased(int rawButton) {
        int pButton = InputCompat.containerClickButton(rawButton);
        int pMouseX = getMouseX();
        int pMouseY = getMouseY();
        Slot slot = this.findSlot(pMouseX, pMouseY);
        int i = 0;
        int j = 0;
        boolean flag = this.hasClickedOutside(pMouseX, pMouseY, i, j, pButton);
        if (slot != null) {
            flag = false;
        }

        int k = -1;
        if (slot != null) {
            k = slot.index;
        }

        if (flag) {
            k = -999;
        }

        Slot slot1;
        Iterator var14;
        if (this.doubleclick && slot != null && pButton == 0 && this.menu.canTakeItemForPickAll(ItemStack.EMPTY, slot)) {
            if (InputCompat.hasShiftDown()) {
                if (!this.lastQuickMoved.isEmpty()) {
                    var14 = this.menu.slots.iterator();

                    while(var14.hasNext()) {
                        slot1 = (Slot)var14.next();
                        if (slot1 != null &&
                                slot1.mayPickup(minecraft.player) &&
                                slot1.hasItem() &&
                                isSameInventory(slot1, slot) &&
                                AbstractContainerMenu.canItemQuickReplace(slot1, this.lastQuickMoved, true)) {
                            //this.slotClicked(slot1, slot1.index, pButton, ClickType.QUICK_MOVE); // mc<=1.21.11
                            this.slotClicked(slot1, slot1.index, pButton, ContainerInput.QUICK_MOVE); // mc>=26.1
                        }
                    }
                }
            } else {
                //this.slotClicked(slot, k, pButton, ClickType.PICKUP_ALL); // mc<=1.21.11
                this.slotClicked(slot, k, pButton, ContainerInput.PICKUP_ALL); // mc>=26.1
            }

            this.doubleclick = false;
            this.lastClickTime = 0L;
        } else {
            if (this.isQuickCrafting && this.quickCraftingButton != pButton) {
                this.isQuickCrafting = false;
                this.quickCraftSlots.clear();
                this.skipNextRelease = true;
                //return true;
                return;
            }

            if (this.skipNextRelease) {
                this.skipNextRelease = false;
                //return true;
                return;
            }

            boolean flag1;
            if (this.clickedSlot != null && InputCompat.touchscreen()) {
                if (pButton == 0 || pButton == 1) {
                    if (this.draggingItem.isEmpty() && slot != this.clickedSlot) {
                        this.draggingItem = this.clickedSlot.getItem();
                    }

                    flag1 = AbstractContainerMenu.canItemQuickReplace(slot, this.draggingItem, false);
                    if (k != -1 && !this.draggingItem.isEmpty() && flag1) {
                        //this.slotClicked(this.clickedSlot, this.clickedSlot.index, pButton, ClickType.PICKUP); // mc<=1.21.11
                        this.slotClicked(this.clickedSlot, this.clickedSlot.index, pButton, ContainerInput.PICKUP); // mc>=26.1
                        //this.slotClicked(slot, k, 0, ClickType.PICKUP); // mc<=1.21.11
                        this.slotClicked(slot, k, 0, ContainerInput.PICKUP); // mc>=26.1
                        if (this.menu.getCarried().isEmpty()) {
                            this.snapbackItem = ItemStack.EMPTY;
                        } else {
                            //this.slotClicked(this.clickedSlot, this.clickedSlot.index, pButton, ClickType.PICKUP); // mc<=1.21.11
                            this.slotClicked(this.clickedSlot, this.clickedSlot.index, pButton, ContainerInput.PICKUP); // mc>=26.1
                            this.snapbackStartX = Mth.floor(pMouseX - (double)i);
                            this.snapbackStartY = Mth.floor(pMouseY - (double)j);
                            this.snapbackEnd = this.clickedSlot;
                            this.snapbackItem = this.draggingItem;
                            this.snapbackTime = Util.getMillis();
                        }
                    } else if (!this.draggingItem.isEmpty()) {
                        this.snapbackStartX = Mth.floor(pMouseX - (double)i);
                        this.snapbackStartY = Mth.floor(pMouseY - (double)j);
                        this.snapbackEnd = this.clickedSlot;
                        this.snapbackItem = this.draggingItem;
                        this.snapbackTime = Util.getMillis();
                    }

                    this.clearDraggingState();
                }
            } else if (this.isQuickCrafting && !this.quickCraftSlots.isEmpty()) {
                //this.slotClicked(null, -999, AbstractContainerMenu.getQuickcraftMask(0, this.quickCraftingType), ClickType.QUICK_CRAFT); // mc<=1.21.11
                this.slotClicked(null, -999, AbstractContainerMenu.getQuickcraftMask(0, this.quickCraftingType), ContainerInput.QUICK_CRAFT); // mc>=26.1
                var14 = this.quickCraftSlots.iterator();

                while(var14.hasNext()) {
                    slot1 = (Slot)var14.next();
                    //this.slotClicked(slot1, slot1.index, AbstractContainerMenu.getQuickcraftMask(1, this.quickCraftingType), ClickType.QUICK_CRAFT); // mc<=1.21.11
                    this.slotClicked(slot1, slot1.index, AbstractContainerMenu.getQuickcraftMask(1, this.quickCraftingType), ContainerInput.QUICK_CRAFT); // mc>=26.1
                }

                //this.slotClicked(null, -999, AbstractContainerMenu.getQuickcraftMask(2, this.quickCraftingType), ClickType.QUICK_CRAFT); // mc<=1.21.11
                this.slotClicked(null, -999, AbstractContainerMenu.getQuickcraftMask(2, this.quickCraftingType), ContainerInput.QUICK_CRAFT); // mc>=26.1
            } else if (!this.menu.getCarried().isEmpty()) {
                if (isActiveAndMatches(minecraft.options.keyPickItem,rawButton)) {
                    //this.slotClicked(slot, k, pButton, ClickType.CLONE); // mc<=1.21.11
                    this.slotClicked(slot, k, pButton, ContainerInput.CLONE); // mc>=26.1
                } else {
                    flag1 = k != -999 && (InputCompat.isKeyDown(InputConstants.KEY_LSHIFT) || InputCompat.isKeyDown(InputConstants.KEY_RSHIFT));
                    if (flag1) {
                        this.lastQuickMoved = slot != null && slot.hasItem() ? slot.getItem().copy() : ItemStack.EMPTY;
                    }

                    //this.slotClicked(slot, k, pButton, flag1 ? ClickType.QUICK_MOVE : ClickType.PICKUP); // mc<=1.21.11
                    this.slotClicked(slot, k, pButton, flag1 ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP); // mc>=26.1
                }
            }
        }

        if (this.menu.getCarried().isEmpty()) {
            this.lastClickTime = 0L;
        }

        this.isQuickCrafting = false;
        //return true;
    }

    /**
     * Clears any in-progress touch-screen drag state, resetting the dragging
     * item stack and the originally clicked slot.
     */
    public void clearDraggingState() {
        this.draggingItem = ItemStack.EMPTY;
        this.clickedSlot = null;
    }

    private boolean isHovering(Slot pSlot, double pMouseX, double pMouseY) {
        return this.isHovering(pSlot.x, pSlot.y, 16, 16, pMouseX, pMouseY);
    }

    protected boolean isHovering(int pX, int pY, int pWidth, int pHeight, double pMouseX, double pMouseY) {
        int i = 0;
        int j = 0;
        pMouseX -= i;
        pMouseY -= j;
        return pMouseX >= (double)(pX - 1) && pMouseX < (double)(pX + pWidth + 1) && pMouseY >= (double)(pY - 1) && pMouseY < (double)(pY + pHeight + 1);
    }

    //protected void slotClicked(Slot pSlot, int pSlotId, int pMouseButton, ClickType pType) { // mc<=1.21.11
    protected void slotClicked(Slot pSlot, int pSlotId, int pMouseButton, ContainerInput pType) { // mc>=26.1
        if (pSlot != null) {
            pSlotId = pSlot.index;
        }

        //minecraft.gameMode.handleInventoryMouseClick(this.menu.containerId, pSlotId, pMouseButton, pType, // mc<=1.21.11
        minecraft.gameMode.handleContainerInput(this.menu.containerId, pSlotId, pMouseButton, pType, // mc>=26.1
                minecraft.player);
    }

    /**
     * Handles keyboard input for the view.
     * <p>
     * Closes the screen when the inventory key is pressed, picks/clones items
     * via the configured pick key, throws items via the drop key, and forwards
     * hotbar swap keys to the menu. Does nothing while an element has focus:
     * the key belongs to the text being typed.
     *
     * @param pKeyCode   the key code
     * @param pScanCode  the scan code (26.3+: the layout key code)
     * @param pModifiers active key modifiers bitmask
     * @return {@code true} if the key was consumed
     */
    public boolean keyPressed(int pKeyCode, int pScanCode, int pModifiers) {
        if (super.keyPressed(pKeyCode, pScanCode, pModifiers)) {
            return true;
        } else if (getGui() != null && getGui().getFocusedElement() != null) {
            return false;
        } else if (isActiveAndMatches(this.minecraft.options.keyInventory, pKeyCode, pScanCode)) {
            if (getGui() != null)
                this.onClose();
            return true;
        } else {
            boolean handled = this.checkHotbarKeyPressed(pKeyCode, pScanCode);
            if (this.hoveredSlot != null && this.hoveredSlot.hasItem()) {
                if (isActiveAndMatches(this.minecraft.options.keyPickItem, pKeyCode, pScanCode)) {
                    //this.slotClicked(this.hoveredSlot, this.hoveredSlot.index, 0, ClickType.CLONE); // mc<=1.21.11
                    this.slotClicked(this.hoveredSlot, this.hoveredSlot.index, 0, ContainerInput.CLONE); // mc>=26.1
                    handled = true;
                } else if (isActiveAndMatches(this.minecraft.options.keyDrop, pKeyCode, pScanCode)) {
                    //this.slotClicked(this.hoveredSlot, this.hoveredSlot.index, InputCompat.hasControlDown() ? 1 : 0, ClickType.THROW); // mc<=1.21.11
                    this.slotClicked(this.hoveredSlot, this.hoveredSlot.index, InputCompat.hasControlDown() ? 1 : 0, ContainerInput.THROW); // mc>=26.1
                    handled = true;
                }
            } else if (isActiveAndMatches(this.minecraft.options.keyDrop, pKeyCode, pScanCode)) {
                handled = true;
            }

            return handled;
        }
    }

    protected boolean checkHotbarKeyPressed(int pKeyCode, int pScanCode) {
        if (this.menu.getCarried().isEmpty() && this.hoveredSlot != null) {
            if (isActiveAndMatches(this.minecraft.options.keySwapOffhand, pKeyCode, pScanCode)) {
                //this.slotClicked(this.hoveredSlot, this.hoveredSlot.index, 40, ClickType.SWAP); // mc<=1.21.11
                this.slotClicked(this.hoveredSlot, this.hoveredSlot.index, 40, ContainerInput.SWAP); // mc>=26.1
                return true;
            }

            for(int i = 0; i < 9; ++i) {
                if (isActiveAndMatches(this.minecraft.options.keyHotbarSlots[i],pKeyCode, pScanCode)) {
                    //this.slotClicked(this.hoveredSlot, this.hoveredSlot.index, i, ClickType.SWAP); // mc<=1.21.11
                    this.slotClicked(this.hoveredSlot, this.hoveredSlot.index, i, ContainerInput.SWAP); // mc>=26.1
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * Notifies the underlying menu that this view has been removed/closed.
     * Safe to call when the player is unavailable.
     */
    public void removed() {
        if (this.minecraft.player != null) {
            this.menu.removed(this.minecraft.player);
        }

    }

    /**
     * @return {@code false}; container views never pause the game
     */
    public boolean isPauseScreen() {
        return false;
    }

    /**
     * Per-frame tick callback. Delegates to {@link #containerTick()} when the
     * player is alive and not removed, and closes the container otherwise.
     * <p>
     * Safe to call when {@code minecraft.player} is {@code null}; the call
     * becomes a no-op in that case.
     */
    public final void tick() {
        if (this.minecraft == null || this.minecraft.player == null) {
            return;
        }
        if (this.minecraft.player.isAlive() && !this.minecraft.player.isRemoved()) {
            this.containerTick();
        } else {
            this.minecraft.player.closeContainer();
        }
    }

    /**
     * Override hook invoked by {@link #tick()} every frame while the player is
     * present and alive. The default implementation does nothing.
     */
    protected void containerTick() {
    }

    /**
     * @return the {@link AbstractContainerMenu} backing this view
     */
    public T getMenu() {
        return this.menu;
    }

    /**
     * @return the currently hovered {@link Slot}, or {@code null} if none
     */
    public @org.jetbrains.annotations.Nullable Slot getSlotUnderMouse() {
        return this.hoveredSlot;
    }

    /**
     * Returns the highlight color used for the slot at the given index.
     * Subclasses may override to color individual slots differently.
     *
     * @param index the slot index in the menu's slot list
     * @return the highlight color in {@code 0xAARRGGBB} format
     */
    public int getSlotColor(int index) {
        return this.slotColor;
    }

    /**
     * Closes this container view, invoking the registered close callback (if
     * any) and instructing the local player to close the underlying container.
     */
    public void onClose() {
        if(onCloseEvent != null)
            onCloseEvent.run();
        if(this.minecraft.player != null)
            this.minecraft.player.closeContainer();
    }
}
