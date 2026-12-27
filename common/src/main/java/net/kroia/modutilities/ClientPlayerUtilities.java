package net.kroia.modutilities;

import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;
import java.util.stream.Collectors;

import net.minecraft.client.Minecraft;

/**
 * Client-side helpers for working with the local player.
 * <p>
 * This class is client-only and must only
 * be referenced from client code; loading it on a dedicated server will fail.
 *
 * @apiNote Use {@link ServerPlayerUtilities} for the server-side counterpart.
 */
public class ClientPlayerUtilities {


    /**
     * In singleplayer, stacks of server origin (e.g. a shared item list) hold registry entries such as enchantments
     * of the integrated server's registries. Vanilla compares them by identity with the client's and leaves their
     * tooltip lines out (NeoForge compares by key). Returns a copy bound to the client's registries.
     *
     * @param stack the stack to convert
     * @return the copy, or {@code stack} itself if there is nothing to convert or it can't be converted
     */
    public static ItemStack toClientRegistry(ItemStack stack)
    {
        Minecraft minecraft = Minecraft.getInstance();
        MinecraftServer server = minecraft.getSingleplayerServer();
        if(server == null || minecraft.level == null || stack.isEmpty() || stack.getComponentsPatch().isEmpty())
        {
            return stack;
        }
        try
        {
            // count 1: the codec rejects counts above 99. result() is empty on errors, partial results are dropped.
            ItemStack copy = ItemStack.CODEC
                    .encodeStart(server.registryAccess().createSerializationContext(NbtOps.INSTANCE), stack.copyWithCount(1))
                    .result()
                    .flatMap(tag -> ItemStack.CODEC.parse(minecraft.level.registryAccess().createSerializationContext(NbtOps.INSTANCE), tag).result())
                    .orElse(null);
            if(copy == null)
            {
                return stack; // e.g. already bound to the client's registries
            }
            copy.setCount(stack.getCount());
            return copy;
        }
        catch(RuntimeException e)
        {
            return stack; // no log: called every frame while hovering
        }
    }

    /**
     * Builds a human-readable display string for the given stack, including its full tooltip
     * lines as they would appear in the inventory UI.
     * <p>
     * If the local player is not yet available or the stack has no tooltip lines, falls back to
     * just the item's hover name.
     *
     * @param itemStack the stack to render
     * @return the multi-line tooltip text, or the hover name if no tooltip is available
     */
    public static String getItemDisplayText(ItemStack itemStack)
    {
        Player player = Minecraft.getInstance().player;
        if(player == null)
        {
            return itemStack.getHoverName().getString();
        }
        Item.TooltipContext context = Item.TooltipContext.of(Minecraft.getInstance().level);
        List<Component> tooltip = toClientRegistry(itemStack).getTooltipLines(context, Minecraft.getInstance().player, TooltipFlag.Default.NORMAL);

        List<String> tooltipStrings = tooltip.stream()
                .map(Component::getString)
                .collect(Collectors.toList());

        String fullTooltip = String.join("\n", tooltipStrings);
        return fullTooltip.isEmpty() ? itemStack.getHoverName().getString() : fullTooltip;
    }

    /**
     * Prints a message to the local player's chat, or to standard output if no player is
     * currently available (e.g. the player is on the title screen).
     *
     * @param message the message to display
     */
    public static void printToConsole(String message) {
        if (Minecraft.getInstance().player != null) {
            PlayerCompat.sendMessage(Minecraft.getInstance().player, Component.literal(message), false);
        } else {
            ModUtilitiesMod.LOGGER.info(message);
        }
    }
}
