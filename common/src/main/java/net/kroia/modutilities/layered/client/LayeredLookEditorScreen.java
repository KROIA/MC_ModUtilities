package net.kroia.modutilities.layered.client;

import net.kroia.modutilities.gui.Gui;
import net.kroia.modutilities.gui.client.ClientCompat;
import net.kroia.modutilities.gui.client.GuiScreen;
import net.kroia.modutilities.layered.LayeredLook;
import net.kroia.modutilities.layered.LayeredLookRegistry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * Screen wrapper around {@link LayeredLookEditor}: centers the editor and returns to the parent screen on
 * OK or Cancel.
 */
public class LayeredLookEditorScreen extends GuiScreen {
    private final LayeredLookEditor editor;

    /**
     * Opens the icon editor with the card colour strip.
     *
     * @param parent   screen to return to
     * @param baseItem base item to preview
     * @param initial  initial layers
     * @param symbols  selectable symbols
     * @param extra    optional extra tab, or {@code null}
     * @param onOk     receives the edited look on OK (called before returning to the parent)
     */
    public LayeredLookEditorScreen(Screen parent, Item baseItem, LayeredLook initial,
                                   List<LayeredLookRegistry.Symbol> symbols,
                                   @Nullable LayeredLookEditor.ExtraTab extra, Consumer<LayeredLook> onOk) {
        this(parent, baseItem, initial, symbols, extra, true, onOk);
    }

    /**
     * Opens the icon editor with or without the card colour strip.
     *
     * @param showCardTint true to let the user edit the card colour of the look
     * @see #LayeredLookEditorScreen(Screen, Item, LayeredLook, List, LayeredLookEditor.ExtraTab, Consumer)
     */
    public LayeredLookEditorScreen(Screen parent, Item baseItem, LayeredLook initial,
                                   List<LayeredLookRegistry.Symbol> symbols,
                                   @Nullable LayeredLookEditor.ExtraTab extra, boolean showCardTint, Consumer<LayeredLook> onOk) {
        super(Component.translatable("gui.modutilities.layered.title"), parent); // parent: ESC returns to the opener
        editor = new LayeredLookEditor(baseItem, initial, symbols, extra, showCardTint,
                look -> { onOk.accept(look); ClientCompat.setScreen(parent); },
                () -> ClientCompat.setScreen(parent));
        addElement(editor);
    }

    @Override
    protected void updateLayout(Gui gui) {
        int h = editor.getPreferredHeight();
        editor.setBounds((getWidth() - LayeredLookEditor.WIDTH) / 2, (getHeight() - h) / 2, LayeredLookEditor.WIDTH, h);
    }
}
