package net.kroia.modutilities.sandbox;

import net.kroia.modutilities.PlayerCompat;
import com.google.gson.JsonElement;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import dev.architectury.event.events.common.CommandRegistrationEvent;
import net.kroia.modutilities.gui.display.client.DisplayRenderProfiler;
import net.kroia.modutilities.JsonUtilities;
import net.kroia.modutilities.ModUtilitiesMod;
import net.kroia.modutilities.PermissionCompat;
import net.kroia.modutilities.ServerPlayerUtilities;
import net.kroia.modutilities.UtilitiesPlatform;
import net.kroia.modutilities.networking.NetworkPacketManager;
import net.kroia.modutilities.networking.client_server.streaming.StreamSystem;
import net.kroia.modutilities.setting.parser.ItemStackJsonParser;
import net.kroia.testkit.TestCommandRegistration;
import net.kroia.testkit.TestRegistry;
import net.kroia.testkit.TestSuite;
import net.kroia.modutilities.testing.tests.CreativeTabTests;
import net.kroia.modutilities.testing.tests.EventTests;
import net.kroia.modutilities.testing.tests.GuiLogicTests;
import net.kroia.modutilities.testing.tests.ParserTests;
import net.kroia.modutilities.testing.tests.LayeredLookGameTests;
import net.kroia.modutilities.testing.tests.LayeredLookTests;
import net.kroia.modutilities.testing.tests.PersistenceTests;
import net.kroia.modutilities.testing.tests.NetworkingTests;
import net.kroia.modutilities.testing.tests.SettingsTests;
import net.kroia.modutilities.testing.tests.StreamingTests;
import net.kroia.modutilities.testing.tests.UtilityTests;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

public class Sandbox {
    public static class SandboxNetwork extends NetworkPacketManager
    {

        public static final SineStream SINUS_STREAM = (SineStream) StreamSystem.register(new SineStream());

        public SandboxNetwork() {
            super(ModUtilitiesMod.MOD_ID);
            setupClientReceiverPackets();
            setupServerReceiverPackets();
            setupServerServerPackets();
            this.setupARRS(); // Setup the Asynchronous Request Response System (ARRS)
            this.setupStreamSystem();

            SandboxOpenGuiPacket.network = this; // Set the network instance for the SandboxOpenGuiPacket
        }

        @Override
        public void setupClientReceiverPackets() {
            registerS2C(SandboxOpenGuiPacket.TYPE, SandboxOpenGuiPacket.STREAM_CODEC, SandboxOpenGuiPacket.HANDLER);
            registerS2C(SimpleDataPacketToClient.TYPE, SimpleDataPacketToClient.STREAM_CODEC);
        }

        @Override
        public void setupServerReceiverPackets() {

        }

        @Override
        public void setupServerServerPackets()
        {

        }
    }

    private static final class SandboxCommand
    {
        public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
            dispatcher.register(
                    Commands.literal("modutilities")
                            .requires(source -> PermissionCompat.hasPermission(source, 2)) // Requires OP permission level
                            .then(Commands.literal("openTestScreen")
                                    .executes(context -> {
                                        ServerPlayer player = context.getSource().getPlayerOrException();
                                        SandboxOpenGuiPacket.send(player, SandboxOpenGuiPacket.GuiType.TEST_SCREEN);
                                        return 1;
                                    }))
                            .then(Commands.literal("openItemPerfScreen")
                                    .executes(context -> {
                                        ServerPlayer player = context.getSource().getPlayerOrException();
                                        SandboxOpenGuiPacket.send(player, SandboxOpenGuiPacket.GuiType.ITEM_PERF_SCREEN);
                                        return 1;
                                    }))
                            .then(Commands.literal("saveItemInHand")
                                    .executes(context -> {
                                        ServerPlayer player = context.getSource().getPlayerOrException();
                                        ItemStack itemInHand = player.getMainHandItem();
                                        if(itemInHand == null || itemInHand.isEmpty()) {
                                            return 0;
                                        }
                                        ItemStackJsonParser parser = new ItemStackJsonParser();
                                        JsonElement stackJson = parser.toJson(itemInHand);
                                        ModUtilitiesMod.LOGGER.info("Saved item in hand: " + stackJson.toString());
                                        player.sendSystemMessage(Component.literal("Saved item in hand: " + stackJson.toString()));
                                        // save to file
                                        try {
                                            Files.writeString(Path.of("saved_item.json"), JsonUtilities.toPrettyString(stackJson));
                                        } catch (Exception e) {
                                            ModUtilitiesMod.LOGGER.error("Failed to save JSON to file: " + "saved_item.json", e);
                                            return 0;
                                        }
                                        return 1;
                                    }))
                            .then(Commands.literal("loadItemToHand")
                                    .executes(context -> {
                                        ServerPlayer player = context.getSource().getPlayerOrException();
                                        ItemStackJsonParser parser = new ItemStackJsonParser();

                                        // Load from file
                                        File file = new File("saved_item.json");
                                        if (!file.exists()) {
                                            player.sendSystemMessage(Component.literal("No saved item found."));
                                            return 0;
                                        }
                                        try {
                                            String jsonContent = Files.readString(file.toPath());
                                            JsonElement jsonElement = JsonUtilities.fromString(jsonContent);
                                            ItemStack itemStack = parser.fromJson(jsonElement);
                                            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, itemStack);
                                            player.sendSystemMessage(Component.literal("Loaded item to hand: " + itemStack.toString()));
                                        } catch (Exception e) {
                                            ModUtilitiesMod.LOGGER.error("Failed to load item from JSON file", e);
                                            player.sendSystemMessage(Component.literal("Failed to load item from JSON file: " + e.getMessage()));
                                            return 0;
                                        }

                                        return 1;
                                    }))
                            .then(Commands.literal("openExample")
                                    .then(Commands.literal("form")
                                            .executes(ctx -> sendOpenExample(ctx, SandboxOpenGuiPacket.GuiType.EXAMPLE_FORM)))
                                    .then(Commands.literal("dialog")
                                            .executes(ctx -> sendOpenExample(ctx, SandboxOpenGuiPacket.GuiType.EXAMPLE_DIALOG)))
                                    .then(Commands.literal("settings")
                                            .executes(ctx -> sendOpenExample(ctx, SandboxOpenGuiPacket.GuiType.EXAMPLE_SETTINGS)))
                                    .then(Commands.literal("tabs")
                                            .executes(ctx -> sendOpenExample(ctx, SandboxOpenGuiPacket.GuiType.EXAMPLE_TABS)))
                                    .then(Commands.literal("dashboard")
                                            .executes(ctx -> sendOpenExample(ctx, SandboxOpenGuiPacket.GuiType.EXAMPLE_DASHBOARD)))
                                    .then(Commands.literal("itemSelection")
                                            .executes(ctx -> sendOpenExample(ctx, SandboxOpenGuiPacket.GuiType.EXAMPLE_ITEM_SELECTION)))
                                    .then(Commands.literal("playerBrowser")
                                            .executes(ctx -> sendOpenExample(ctx, SandboxOpenGuiPacket.GuiType.EXAMPLE_PLAYER_BROWSER)))
                                    .then(Commands.literal("displayShowcase")
                                            .executes(ctx -> sendOpenExample(ctx, SandboxOpenGuiPacket.GuiType.DISPLAY_SHOWCASE))))
                            .then(Commands.literal("giveDisplayBlock")
                                    .executes(context -> {
                                        ServerPlayer player = context.getSource().getPlayerOrException();
                                        ItemStack displayBlock = new ItemStack(SandboxRegistration.DISPLAY_DEMO_BLOCK.get());
                                        PlayerCompat.giveOrDrop(player, displayBlock);
                                        player.sendSystemMessage(Component.literal("Gave DisplayBlock demo block"));
                                        return 1;
                                    }))
                            .then(Commands.literal("giveDisplayPerfBlock")
                                    .executes(context -> {
                                        ServerPlayer player = context.getSource().getPlayerOrException();
                                        ItemStack perfBlock = new ItemStack(SandboxRegistration.DISPLAY_DEMO_PERF_BLOCK.get());
                                        PlayerCompat.giveOrDrop(player, perfBlock);
                                        player.sendSystemMessage(Component.literal("Gave DisplayBlock (Perf) demo block"));
                                        return 1;
                                    }))
                            .then(Commands.literal("giveDisplayPanel")
                                    .executes(context -> {
                                        ServerPlayer player = context.getSource().getPlayerOrException();
                                        ItemStack displayPanel = new ItemStack(SandboxRegistration.DISPLAY_DEMO_PANEL_BLOCK.get());
                                        PlayerCompat.giveOrDrop(player, displayPanel);
                                        player.sendSystemMessage(Component.literal("Gave DisplayPanel demo block"));
                                        return 1;
                                    }))
                            .then(Commands.literal("giveBackPanel")
                                    .executes(context -> {
                                        ServerPlayer player = context.getSource().getPlayerOrException();
                                        ItemStack backPanel = new ItemStack(SandboxRegistration.DISPLAY_DEMO_BACK_PANEL_BLOCK.get());
                                        PlayerCompat.giveOrDrop(player, backPanel);
                                        player.sendSystemMessage(Component.literal("Gave BackPanel demo block"));
                                        return 1;
                                    }))
                            .then(Commands.literal("giveChartDemo")
                                    .executes(context -> {
                                        ServerPlayer player = context.getSource().getPlayerOrException();
                                        ItemStack chartBlock = new ItemStack(SandboxRegistration.CHART_DEMO_BLOCK.get());
                                        PlayerCompat.giveOrDrop(player, chartBlock);
                                        player.sendSystemMessage(Component.literal("Gave ChartDemo block"));
                                        return 1;
                                    }))
                            .then(Commands.literal("testInventoryMerge")
                                    .executes(context -> {
                                        ServerPlayer player = context.getSource().getPlayerOrException();
                                        Inventory inv = player.getInventory();

                                        // 1. Find the first empty main-inventory slot.
                                        int namedSlot = -1;
                                        for (int i = 0; i < inv.getContainerSize(); i++) {
                                            if (!ServerPlayerUtilities.isMainInventorySlot(i))
                                                continue;
                                            if (inv.getItem(i).isEmpty()) {
                                                namedSlot = i;
                                                break;
                                            }
                                        }
                                        if (namedSlot < 0) {
                                            player.sendSystemMessage(Component.literal("Test failed: no empty inventory slot available"));
                                            return 0;
                                        }

                                        // 2. Place a named golden apple in that slot.
                                        ItemStack namedItem = new ItemStack(Items.GOLDEN_APPLE, 1);
                                        namedItem.set(DataComponents.CUSTOM_NAME, Component.literal("TEST_NAMED"));
                                        inv.setItem(namedSlot, namedItem);

                                        // 3. Call the helper with a plain golden apple (no custom name).
                                        ItemStack plainItem = new ItemStack(Items.GOLDEN_APPLE, 1);
                                        ServerPlayerUtilities.addToPlayerInventory(player, plainItem);

                                        // 4. Read back the state.
                                        ItemStack namedAfter = inv.getItem(namedSlot);
                                        int namedCount = namedAfter.getCount();
                                        int plainSlot = -1;
                                        for (int i = 0; i < inv.getContainerSize(); i++) {
                                            if (!ServerPlayerUtilities.isMainInventorySlot(i))
                                                continue;
                                            if (i == namedSlot)
                                                continue;
                                            ItemStack s = inv.getItem(i);
                                            if (s.is(Items.GOLDEN_APPLE) && !s.has(DataComponents.CUSTOM_NAME)) {
                                                plainSlot = i;
                                                break;
                                            }
                                        }

                                        // 5. Report result.
                                        if (namedCount == 1 && plainSlot >= 0) {
                                            player.sendSystemMessage(Component.literal(
                                                    "[OK] FIX WORKS: named golden apple in slot " + namedSlot
                                                            + " (count 1), plain golden apple in slot " + plainSlot
                                                            + " - no merge (component-aware)"));
                                            return 1;
                                        } else if (namedCount == 2 && plainSlot == -1) {
                                            player.sendSystemMessage(Component.literal(
                                                    "[FAIL] FIX FAILED: named apple slot " + namedSlot
                                                            + " now has count 2 - plain apple was merged, components ignored"));
                                            return 0;
                                        } else {
                                            player.sendSystemMessage(Component.literal(
                                                    "[?] INCONCLUSIVE: namedSlot=" + namedSlot
                                                            + " count=" + namedCount
                                                            + ", plainSlot=" + plainSlot
                                                            + " - inspect inventory manually"));
                                            return 0;
                                        }
                                    }))
                            .then(Commands.literal("displayProfiler")
                                    .executes(context -> {
                                        boolean nowEnabled = !DisplayRenderProfiler.isEnabled();
                                        DisplayRenderProfiler.setEnabled(nowEnabled);
                                        context.getSource().sendSuccess(
                                                () -> Component.literal("Display profiler " + (nowEnabled ? "enabled" : "disabled")),
                                                false);
                                        return 1;
                                    }))
            );
        }

        private static int sendOpenExample(CommandContext<CommandSourceStack> ctx, SandboxOpenGuiPacket.GuiType type) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            SandboxOpenGuiPacket.send(player, type);
            return 1;
        }
    }

    public static SandboxNetwork network = null;

    /*public static final Supplier<RegistrarManager> MANAGER = Suppliers.memoize(() -> RegistrarManager.get(ModUtilitiesMod.MOD_ID));
    public static final Registrar<MenuType<?>> MENUS = MANAGER.get().get(Registries.MENU);








    public static final Registrar<Item> ITEMS = MANAGER.get().get(Registries.ITEM);
    public static <T extends Item> RegistrySupplier<T> registerItem(String name, Supplier<T> item)
    {
        return ITEMS.register(new ResourceLocation(ModUtilitiesMod.MOD_ID, name), item);
    }
    public static <T extends Block> RegistrySupplier<Item> registerBlockItem(String name, RegistrySupplier<T> block)
    {
        //return registerItem(name, () -> new BlockItem(block.get(), new Item.Properties().tab(BankSystemCreativeModeTab.BANK_SYSTEM_TAB))); // 1.19.3 or below
        return registerItem(name, () -> new BlockItem(block.get(), new Item.Properties().arch$tab(MY_TAB)));
    }


    private static final Registrar<Block> BLOCKS = MANAGER.get().get(Registries.BLOCK);
    public static final RegistrySupplier<Block> MY_BLOCK = registerBlock("my_block", MyBlock::new);
    public static <T extends Block> RegistrySupplier<T> registerBlock(String name, Supplier<T> block)
    {
        RegistrySupplier<T> toReturn = BLOCKS.register(new ResourceLocation(ModUtilitiesMod.MOD_ID, name), block);
        registerBlockItem(name, toReturn);
        return toReturn;
    }








    public static final Registrar<BlockEntityType<?>> BLOCK_ENTITIES = MANAGER.get().get(Registries.BLOCK_ENTITY_TYPE);
    public static final RegistrySupplier<BlockEntityType<?>> BANK_TERMINAL_BLOCK_ENTITY =
            registerBlockEntity("my_block_entity",
                    () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(MyBlockEntity::new, MY_BLOCK.get()).build(null));
    public static <T extends BlockEntityType<?>> RegistrySupplier<T> registerBlockEntity(String name, Supplier<T> item)
    {
        //BankSystemMod.LOGGER.info("Registering block entity: " + name);
        return BLOCK_ENTITIES.register(new ResourceLocation(ModUtilitiesMod.MOD_ID, name), item);
    }




    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(ModUtilitiesMod.MOD_ID, Registries.CREATIVE_MODE_TAB);

    public static final RegistrySupplier<CreativeModeTab> MY_TAB = TABS.register(
            "bank_system_tab", // Tab ID
            () -> {
                return CreativeTabRegistry.create(
                        Component.translatable("itemGroup."+ModUtilitiesMod.MOD_ID+".bank_system_tab"), // Tab Name
                        () -> new ItemStack(MY_BLOCK.get()) // Icon
                );}
    );

    public static void initClient()
    {
        var menu = MY_CONTAINER_MENU.get();
        MenuRegistry.registerScreenFactory(menu, TestScreen::new);
    }

    public static final RegistrySupplier<MenuType<MyContainerMenu>> MY_CONTAINER_MENU =
            MENUS.register(new ResourceLocation(ModUtilitiesMod.MOD_ID, "my_container_menu"), () -> MenuRegistry.ofExtended(MyContainerMenu::new));*/


    public static void init()
    {
        // Register sandbox blocks, items, and block entities
        SandboxRegistration.register();

        // Placeholder examples: TAB %modutilities_sandbox_time% / %modutilities_sandbox_player%,
        // Placeholder API %modutilities:sandbox_time% / %modutilities:sandbox_player%
        net.kroia.modutilities.placeholder.PlaceholderRegistry.registerServer(ModUtilitiesMod.MOD_ID, "sandbox_time", 1000,
                () -> String.valueOf(System.currentTimeMillis() / 1000));
        net.kroia.modutilities.placeholder.PlaceholderRegistry.registerPlayer(ModUtilitiesMod.MOD_ID, "sandbox_player", 1000,
                player -> net.kroia.modutilities.PlayerCompat.profileName(player.getGameProfile()));
        net.kroia.modutilities.gui.GuiElementRegistry.register(
                "sandbox_line_chart", SandboxLineChart.class, SandboxLineChart::new);

        // Register client-side renderers and input handlers (only on physical client)
        if (UtilitiesPlatform.isClient()) {
            SandboxRegistration.registerClient();
            dev.architectury.event.events.client.ClientTickEvent.CLIENT_POST.register(mc -> {
                DisplayInputHandler.clientTick();
            });
        }

        registerTests(true);

        CommandRegistrationEvent.EVENT.register((dispatcher, registryAccess, environment) -> {
            SandboxCommand.register(dispatcher);
            boolean isSlave = false; // TODO: detect from MultiServerManager if available
            TestCommandRegistration.register(dispatcher, "modutilities", "ModUtilities", "modutilities", isSlave);
        });
        network = new SandboxNetwork();
        //TABS.register();


    }


    /**
     * Registers ModUtilities' test suites. {@code inGame = false} is the offline JUnit run ({@code OfflineTestsTest}):
     * no client suites, and none whose constructor needs the mod loader.
     */
    public static void registerTests(boolean inGame)
    {
        if (!TestRegistry.ENABLE_TESTS) return;
        TestRegistry.register(new EventTests());
        if (inGame && UtilitiesPlatform.isClient()) {
            TestRegistry.register(new CreativeTabTests());
            TestRegistry.register(new GuiLogicTests());
            TestRegistry.register(new net.kroia.modutilities.testing.tests.GuiLocatorTests());
            TestRegistry.register(new net.kroia.modutilities.testing.tests.GuiWidgetTests());
        }
        if (!inGame || UtilitiesPlatform.isClient()) // gui classes: not on a dedicated server
            TestRegistry.register(new net.kroia.modutilities.testing.tests.GuiPartsTests());
        TestRegistry.register(new ParserTests());
        TestRegistry.register(new LayeredLookTests());
        TestRegistry.register(new LayeredLookGameTests());
        TestRegistry.register(new PersistenceTests());
        TestRegistry.register(new SettingsTests());
        TestRegistry.register(new NetworkingTests());
        TestRegistry.register(new StreamingTests());
        TestRegistry.register(new UtilityTests());
        TestRegistry.register(new net.kroia.modutilities.testing.tests.MasterDownTests());
        if (inGame) { // constructors reach LuckPermsBridge -> @ExpectPlatform ModChecker, which throws without a loader
            TestRegistry.register(new net.kroia.modutilities.testing.tests.LuckPermsBridgeTests());
            TestRegistry.register(new net.kroia.modutilities.testing.tests.LuckPermsRemovedTests());
        }
        TestRegistry.register(new net.kroia.modutilities.testing.tests.DiscordTests());
        TestRegistry.register(new net.kroia.modutilities.testing.tests.CommandTests());
        if (inGame) { // fabric source set only (Patbox Placeholder API); absent on NeoForge
            try {
                TestRegistry.register((TestSuite) Class.forName("net.kroia.modutilities.testing.fabric.PlaceholderApiTests")
                        .getDeclaredConstructor().newInstance());
            } catch (ClassNotFoundException ignored) {
            } catch (ReflectiveOperationException e) {
                ModUtilitiesMod.LOGGER.error("PlaceholderApiTests failed to load", e);
            }
        }
    }
}
