package net.kroia.modutilities.gui.screens;

import net.kroia.modutilities.ItemUtilities;
import net.kroia.modutilities.gui.Gui;
import net.kroia.modutilities.gui.client.GuiScreen;
import net.kroia.modutilities.gui.elements.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class ItemSelectionScreen extends GuiScreen {

    private static final Component TITLE = Component.translatable("gui.modutilities.item_selection.title");
    private static final Component CANCEL_BUTTON = Component.translatable("gui.modutilities.cancel");

    private static final int menuWidth = 200;
    private final Button backButton;
    private final Screen parentScreen;
    private final ItemSelectionView itemSelectionView;



    public ItemSelectionScreen(Screen parentScreen, Consumer<ItemStack> onItemSelected) {
        this(parentScreen, ItemUtilities.getAllItems(), onItemSelected);
    }
    public ItemSelectionScreen(Screen parentScreen, List<ItemStack> allowedItemsIDs, Consumer<ItemStack> onItemSelected) {
        super(TITLE);
        this.parentScreen = parentScreen;

        itemSelectionView = new ItemSelectionView(allowedItemsIDs, (s) -> {
            onItemSelected.accept(s);
            net.kroia.modutilities.gui.client.ClientCompat.setScreen(parentScreen);
        });
        backButton = new Button(CANCEL_BUTTON.getString());
        backButton.setOnFallingEdge(() -> net.kroia.modutilities.gui.client.ClientCompat.setScreen(parentScreen));

        addElement(itemSelectionView);
        addElement(backButton);
    }

    @Override
    protected void updateLayout(Gui gui) {

        int width = getWidth();
        itemSelectionView.setBounds((width - menuWidth) / 2, 10, menuWidth, getHeight()-40);
        backButton.setBounds((width - menuWidth) / 2, getHeight() - 30, menuWidth, 20);
    }
    /** Esc and the close key do what Cancel does. */
    @Override
    public void onClose() {
        net.kroia.modutilities.gui.client.ClientCompat.setScreen(parentScreen);
    }
    public void sortItems() {
        itemSelectionView.sortItems();
    }
    public ItemSelectionView getItemSelectionView() {
        return itemSelectionView;
    }


}
