package com.kaleidoscopedoll.gametest;

import com.kaleidoscopedoll.block.DollMachineBlock;
import com.kaleidoscopedoll.block.entity.CustomDollBlockEntity;
import com.kaleidoscopedoll.data.custom.CustomDollConfigPacks;
import com.kaleidoscopedoll.data.custom.DollPack;
import com.kaleidoscopedoll.data.custom.ServerCustomDollLoader;
import com.kaleidoscopedoll.data.custom.TransferableDollPack;
import com.kaleidoscopedoll.datagen.TagItem;
import com.kaleidoscopedoll.entity.DollEntity;
import com.kaleidoscopedoll.init.ModBlocks;
import com.kaleidoscopedoll.init.ModDataComponent;
import com.kaleidoscopedoll.init.ModItems;
import com.kaleidoscopedoll.inventory.ComputerMenu;
import com.kaleidoscopedoll.item.CustomDollItem;
import com.kaleidoscopedoll.item.DollEntityItem;
import com.kaleidoscopedoll.item.DollItem;
import com.kaleidoscopedoll.item.GiftBoxItem;
import com.kaleidoscopedoll.item.crafting.DollFunctionRecipe;
import com.kaleidoscopedoll.network.DollPackEncryption;
import com.kaleidoscopedoll.network.DollPackPackets;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public final class DollPortTests {
    private static final String CUSTOM_ID = "geometry.port_smoke";
    private static final String PACK_METADATA = "{\"name\":\"Port smoke\",\"description\":\"Custom doll test pack\"}";

    @GameTest
    public void computerChargesOnlyDeliveredDolls(GameTestHelper test) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var inventory = player.getInventory();
        var menu = new ComputerMenu(1, inventory);
        var input = menu.getSlot(0);
        var output = menu.getSlot(1);
        Item wool = firstItem(TagItem.COMPUTER_TOKENS);
        ItemStack doll = firstItem(TagItem.PLAYER_DOLLS).getDefaultInstance();

        check(!menu.clickDollButton(doll, true), "Computer redeemed a doll without wool");
        input.set(new ItemStack(wool, 6));
        check(!menu.clickDollButton(new ItemStack(Items.DIRT), true), "Computer accepted an unrelated item");
        check(menu.clickDollButton(doll, false) && output.getItem().is(doll.getItem())
                && input.getItem().getCount() == 6, "Preview charged wool or failed to show the doll");
        check(menu.clickDollButton(doll, true), "Batch redemption failed");
        check(inventory.getItem(0).is(doll.getItem()) && inventory.getItem(0).getCount() == 6,
                "Batch did not deliver six dolls");
        check(!input.hasItem() && !output.hasItem(), "Paid batch left wool or a free preview");
        test.succeed();
    }

    @GameTest(maxTicks = 90)
    public void lotteryProducesOneFilledGiftBox(GameTestHelper test) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var level = test.getLevel();
        var relative = new BlockPos(3, 2, 3);
        var lower = test.absolutePos(relative);
        var upper = lower.above();
        test.setBlock(relative.below(), Blocks.STONE);
        test.setBlock(relative, ModBlocks.DOLL_MACHINE);
        ModBlocks.DOLL_MACHINE.setPlacedBy(level, lower, level.getBlockState(lower), player, ItemStack.EMPTY);
        check(level.getBlockState(upper).is(ModBlocks.DOLL_MACHINE), "Machine did not place its upper half");

        var token = new ItemStack(firstItem(TagItem.TIER_0_MACHINE_TOKENS), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, token);
        var hit = new BlockHitResult(Vec3.atCenterOf(upper), Direction.NORTH, upper, false);
        level.getBlockState(upper).useItemOn(token, level, player, InteractionHand.MAIN_HAND, hit);
        check(token.getCount() == 1 && DollMachineBlock.isRunning(level.getBlockState(lower))
                && DollMachineBlock.isRunning(level.getBlockState(upper)),
                "Starting from the upper half did not consume one token and start both halves");
        level.getBlockState(upper).useItemOn(token, level, player, InteractionHand.MAIN_HAND, hit);
        check(token.getCount() == 1, "Running lottery consumed another token");

        test.runAfterDelay(65, () -> {
            check(!DollMachineBlock.isRunning(level.getBlockState(lower))
                    && !DollMachineBlock.isRunning(level.getBlockState(upper)), "Lottery failed to reset");
            var boxes = level.getEntitiesOfClass(ItemEntity.class, new AABB(lower).inflate(2),
                    entity -> entity.getItem().is(ModItems.GREEN_DOLL_GIFT_BOX));
            check(boxes.size() == 1, "Lottery did not spawn exactly one tier-zero gift box");
            check(GiftBoxItem.getDollFromBox(level, boxes.get(0).getItem()).is(TagItem.TIER_0_DOLLS),
                    "Lottery gift box lost its prize or contains the wrong tier");
            test.succeed();
        });
    }

    @GameTest(maxTicks = 95)
    public void sneakingDrawsTheWholeStackWithOneLongerLottery(GameTestHelper test) {
        test.runAfterDelay(4, () -> {
            var player = test.makeMockServerPlayerInLevel();
            var level = test.getLevel();
            var relative = new BlockPos(3, 2, 3);
            var lower = test.absolutePos(relative);
            var upper = lower.above();
            test.setBlock(relative.below(), Blocks.STONE);
            test.setBlock(relative, ModBlocks.DOLL_MACHINE);
            ModBlocks.DOLL_MACHINE.setPlacedBy(level, lower, level.getBlockState(lower), player, ItemStack.EMPTY);
            var hit = new BlockHitResult(Vec3.atCenterOf(upper), Direction.NORTH, upper, false);

            int draws = 12; // The top-tier bag holds four dolls, so this exercises refills too.
            var tokens = new ItemStack(firstItem(TagItem.TIER_2_MACHINE_TOKENS), draws);
            player.setItemInHand(InteractionHand.MAIN_HAND, tokens);
            player.setShiftKeyDown(true);
            player.gameMode.useItemOn(player, level, tokens, InteractionHand.MAIN_HAND, hit);
            check(player.getItemInHand(InteractionHand.MAIN_HAND).isEmpty()
                            && DollMachineBlock.isRunning(level.getBlockState(lower))
                            && DollMachineBlock.isRunning(level.getBlockState(upper)),
                    "Sneak-use did not reserve the entire token stack and start both halves");

            var extra = new ItemStack(firstItem(TagItem.TIER_1_MACHINE_TOKENS), 3);
            player.setItemInHand(InteractionHand.MAIN_HAND, extra);
            player.gameMode.useItemOn(player, level, extra, InteractionHand.MAIN_HAND, hit);
            check(extra.getCount() == 3, "A running batch accepted more tokens");

            var area = new AABB(lower).inflate(2);
            test.runAfterDelay(65, () -> check(DollMachineBlock.isRunning(level.getBlockState(lower))
                            && level.getEntitiesOfClass(ItemEntity.class, area).isEmpty(),
                    "The batch did not run longer than a single draw"));
            test.runAfterDelay(76, () -> {
                check(!DollMachineBlock.isRunning(level.getBlockState(lower))
                        && !DollMachineBlock.isRunning(level.getBlockState(upper)), "The batch failed to reset both halves");
                var boxes = level.getEntitiesOfClass(ItemEntity.class, area);
                check(boxes.stream().mapToInt(box -> box.getItem().getCount()).sum() == draws
                                && boxes.stream().allMatch(box -> box.getItem().is(ModItems.PURPLE_DOLL_GIFT_BOX)
                                && GiftBoxItem.getDollFromBox(level, box.getItem()).is(TagItem.TIER_2_DOLLS)),
                        "The batch did not award one filled gift box of the correct tier per token");
                test.succeed();
            });
        });
    }

    @GameTest
    public void giftBoxesDeliverTheirPrizeInHandAndAsBlocks(GameTestHelper test) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var level = test.getLevel();
        var prize = firstItem(TagItem.TIER_0_DOLLS);
        var gift = ModItems.GREEN_DOLL_GIFT_BOX.getDefaultInstance();
        GiftBoxItem.setDoll(prize.getDefaultInstance(), gift);
        player.setItemInHand(InteractionHand.MAIN_HAND, gift.copy());
        gift.getItem().use(level, player, InteractionHand.MAIN_HAND);
        check(player.getInventory().getItem(0).is(prize), "Opening a gift box did not exchange it for its stored prize");

        var relative = new BlockPos(2, 2, 2);
        var support = test.absolutePos(relative);
        test.setBlock(relative, Blocks.STONE);
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, gift);
        var hit = new BlockHitResult(Vec3.atCenterOf(support), Direction.UP, support, false);
        gift.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        var placed = support.above();
        check(level.getBlockState(placed).is(ModBlocks.GREEN_DOLL_GIFT_BOX), "Sneak-use did not place a gift box");
        level.destroyBlock(placed, true);
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(placed).inflate(1));
        check(drops.size() == 1 && drops.get(0).getItem().is(prize), "Breaking a placed gift box did not drop only the stored prize");
        test.succeed();
    }

    @GameTest
    public void dollItemRetainsVanillaAndCustomData(GameTestHelper test) {
        Item item = firstItem(TagItem.PLAYER_DOLLS);
        check(item instanceof DollItem, "Computer doll tag does not contain a block doll");
        var block = ((DollItem) item).getBlock();
        var stack = DollEntityItem.createItemWithBlockState(block.defaultBlockState());
        check(DollEntityItem.getBlockFromItemStack(stack.copy()) == block, "Doll item lost its block state");
        var custom = DollEntityItem.createItemWithCustomDollId(CUSTOM_ID);
        check(CUSTOM_ID.equals(DollEntityItem.getCustomDollIdFromItemStack(custom.copy())), "Doll item lost its custom id");

        for (var function : DollFunctionRecipe.FUNCTION_ITEMS) {
            var result = DollFunctionRecipe.assembleResult(item.getDefaultInstance(), function.getDefaultInstance());
            check(result.is(function) && DollFunctionRecipe.isDollFunctionItem(result.copy()),
                    "Functional recipe lost the item or doll model: " + function);
            if (function == Items.TOTEM_OF_UNDYING) {
                check(DollFunctionRecipe.isDollTotem(result), "The functional totem lost the doll activation marker");
            }
        }
        test.succeed();
    }

    @GameTest
    public void breezeAndDollWindChargesKeepTheCorrectItem(GameTestHelper test) {
        // The same tests run on legacy targets that do not have wind charges.
        var breezeChargeType = BuiltInRegistries.ENTITY_TYPE.stream()
                .filter(type -> BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath().equals("breeze_wind_charge"))
                .findFirst().orElse(null);
        if (breezeChargeType == null) {
            test.succeed();
            return;
        }

        var pos = new BlockPos(2, 2, 2);
        var breezeCharge = test.spawn(breezeChargeType, pos);
        check(breezeCharge instanceof ItemSupplier supplier && supplier.getItem().isEmpty(),
                "A breeze's wind charge unexpectedly carried a doll");

        var windCharge = DollFunctionRecipe.FUNCTION_ITEMS.stream()
                .filter(item -> BuiltInRegistries.ITEM.getKey(item).getPath().equals("wind_charge"))
                .findFirst().orElseThrow();
        var doll = firstItem(TagItem.PLAYER_DOLLS).getDefaultInstance();
        var stack = DollFunctionRecipe.assembleResult(doll, windCharge.getDefaultInstance());
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var origin = Vec3.atCenterOf(test.absolutePos(pos));
        player.setPos(origin.x, origin.y, origin.z);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        windCharge.use(test.getLevel(), player, InteractionHand.MAIN_HAND);

        var thrown = test.getLevel().getEntitiesOfClass(Entity.class, new AABB(origin, origin).inflate(3),
                entity -> entity instanceof ItemSupplier && BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType())
                        .getPath().equals("wind_charge"));
        check(thrown.size() == 1, "Using a doll wind charge did not spawn exactly one wind charge");
        var charge = thrown.get(0);
        var data = charge.getEntityData().getNonDefaultValues();
        check(data != null && !data.isEmpty(), "The thrown doll item was absent from the entity's sync data");

        var replica = test.spawn(charge.getType(), pos);
        replica.getEntityData().assignValues(data);
        check(replica instanceof ItemSupplier supplier && supplier.getItem().getCount() == 1
                        && DollFunctionRecipe.isDollFunctionItem(supplier.getItem()),
                "Syncing a doll wind charge did not preserve the doll item");
        test.succeed();
    }

    @GameTest
    public void ordinaryDollCanBeWornButDoesNotEquipOnUse(GameTestHelper test) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var level = test.getLevel();
        var hand = InteractionHand.MAIN_HAND;
        var doll = (BlockItem) firstItem(TagItem.PLAYER_DOLLS);
        var stack = new ItemStack(doll);
        player.setItemInHand(hand, stack);
        check(player.inventoryMenu.getSlot(5).mayPlace(stack), "The head slot rejected a manually equipped doll");

        check(stack.use(level, player, hand).consumesAction(), "A held doll did not handle right-click");
        check(player.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && player.getItemInHand(hand).is(doll),
                "Using a held doll equipped it in an empty head slot");

        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        check(stack.use(level, player, hand).consumesAction(), "A held doll did not handle right-click while wearing a helmet");
        check(player.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET) && player.getItemInHand(hand).is(doll),
                "Using a held doll replaced the player's helmet");

        var relative = new BlockPos(2, 2, 2);
        var support = test.absolutePos(relative);
        test.setBlock(relative, Blocks.STONE);
        var hit = new BlockHitResult(Vec3.atCenterOf(support), Direction.UP, support, false);
        stack.useOn(new UseOnContext(player, hand, hit));
        check(level.getBlockState(support.above()).is(doll.getBlock()), "Using a doll on a block did not place it");
        test.succeed();
    }

    @GameTest
    public void anvilAttachesADollOnlyToHeadgear(GameTestHelper test) {
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var menu = new AnvilMenu(1, player.getInventory());
        var doll = firstItem(TagItem.PLAYER_DOLLS);
        menu.getSlot(0).set(Items.IRON_CHESTPLATE.getDefaultInstance());
        menu.getSlot(1).set(doll.getDefaultInstance());
        check(!menu.getSlot(2).hasItem(), "An anvil attached a doll to a chestplate");

        menu.getSlot(0).set(Items.IRON_HELMET.getDefaultInstance());
        var result = menu.getSlot(2).getItem();
        check(result.is(Items.IRON_HELMET) && menu.getCost() == 1
                        && BuiltInRegistries.ITEM.getKey(doll).getPath().equals(result.get(ModDataComponent.DOLL_ON_HELMET)),
                "The anvil did not preserve the helmet and attach the doll for one level");
        test.succeed();
    }

    @GameTest
    public void describedFoldersAndZipsCanBeRegisteredAndRedeemed(GameTestHelper test) {
        try {
            Files.createDirectories(CustomDollConfigPacks.ROOT);
            var folder = Files.createTempDirectory(CustomDollConfigPacks.ROOT, "\u73a9\u5076 Smoke ");
            String folderId = folder.getFileName().toString();
            var models = Files.createDirectory(folder.resolve("models"));
            var model = models.resolve(CUSTOM_ID + ".json");
            var metadata = folder.resolve(DollPack.MANIFEST);
            var javaModel = models.resolve("geometry.java_model.json");
            var mismatchedModel = models.resolve("geometry.mismatch.json");
            var zipFile = Files.createTempFile(CustomDollConfigPacks.ROOT, "port-smoke-", ".zip");
            var noMetadataZip = Files.createTempFile(CustomDollConfigPacks.ROOT, "port-no-description-", ".zip");
            try {
                Files.writeString(metadata, PACK_METADATA);
                Files.writeString(model, geometry(CUSTOM_ID));
                Files.writeString(javaModel, "{\"parent\":\"minecraft:block/stone\"}");
                Files.writeString(mismatchedModel, geometry("geometry.wrong_id"));
                try (var zip = new ZipOutputStream(Files.newOutputStream(zipFile))) {
                    entry(zip, DollPack.MANIFEST, PACK_METADATA);
                    entry(zip, "models/geometry.zipped.json", geometry("geometry.zipped"));
                    entry(zip, "assets/port_smoke/models/block/doll/fixture.json", "{}");
                }
                try (var zip = new ZipOutputStream(Files.newOutputStream(noMetadataZip))) {
                    entry(zip, "models/geometry.undescribed.json", geometry("geometry.undescribed"));
                }
                try (var zip = new ZipFile(zipFile.toFile())) {
                    TransferableDollPack.validate(zip);
                    throw new IllegalStateException("Raw config ZIP was accepted as a sync archive");
                } catch (IOException expected) {
                    // Only the filtered sync archive should be accepted on the wire.
                }
                try (var pack = DollPack.open(zipFile)) {
                    check(pack.metadata().name().equals("Port smoke"), "ZIP pack lost its description metadata");
                    TransferableDollPack.validate(pack.archive(1024 * 1024));
                }
                ServerCustomDollLoader.init();
                check(ServerCustomDollLoader.getModels().containsAll(Set.of(CUSTOM_ID, "geometry.zipped")),
                        "Server did not register both the folder and ZIP models");
                check(ServerCustomDollLoader.getModels().stream().noneMatch(Set.of(
                        "geometry.undescribed", "geometry.java_model", "geometry.mismatch", "geometry.wrong_id", "java:port_smoke:fixture")::contains),
                        "Server registered an obsolete or invalid model");

                var player = test.makeMockPlayer(GameType.SURVIVAL);
                var server = test.getLevel().getServer();
                var dispatcher = server.getCommands().getDispatcher();
                var output = new ArrayList<String>();
                var feedback = new CommandSource() {
                    public void sendSystemMessage(Component message) { output.add(message.getString()); }
                    public boolean acceptsSuccess() { return true; }
                    public boolean acceptsFailure() { return true; }
                    public boolean shouldInformAdmins() { return false; }
                };
                var admin = server.createCommandSourceStack().withSource(feedback);
                var guest = admin.withPermission(net.minecraft.server.permissions.PermissionSet.NO_PERMISSIONS);
                String command = "kaleidoscope_doll packs ";
                check(dispatcher.execute(command + "list", guest) >= 2
                                && output.stream().anyMatch(message -> message.contains(folderId)),
                        "Non-operator could not list custom doll packs");
                String partial = command + "info \u73a9\u5076 ";
                check(dispatcher.getCompletionSuggestions(dispatcher.parse(partial, guest)).join().getList().stream()
                                .anyMatch(suggestion -> suggestion.getText().equals(folderId)),
                        "Command did not complete a pack ID with spaces and non-ASCII characters");
                output.clear();
                check(dispatcher.execute(command + "info " + folderId, guest) == 1
                                && output.stream().anyMatch(message -> message.contains("Custom doll test pack")),
                        "Pack info did not show the manifest description");
                try {
                    dispatcher.execute(command + "disable " + folderId, guest);
                    throw new IllegalStateException("Non-operator was able to disable a pack");
                } catch (CommandSyntaxException expected) {
                    // Protected commands are not available to non-operators.
                }
                check(dispatcher.execute(command + "disable " + folderId, admin) == 1
                                && !ServerCustomDollLoader.getModels().contains(CUSTOM_ID)
                                && ServerCustomDollLoader.getModels().contains("geometry.zipped"),
                        "Disabling a folder pack did not immediately remove only its models");
                ServerCustomDollLoader.init();
                check(!ServerCustomDollLoader.getPacks().get(folderId).enabled()
                                && dispatcher.execute(command + "info " + folderId, guest) == 1,
                        "Reload lost the disabled state or the pack description");
                check(dispatcher.execute(command + "enable " + folderId, admin) == 1
                                && ServerCustomDollLoader.getModels().contains(CUSTOM_ID),
                        "Enabling the folder pack did not restore its model");
                check(dispatcher.execute(command + "disable missing-pack", admin) == 0,
                        "Unknown pack IDs should not change pack state");

                var inventory = player.getInventory();
                var menu = new ComputerMenu(1, inventory);
                var doll = ModItems.CUSTOM_DOLL.getDefaultInstance();
                menu.getSlot(0).set(new ItemStack(firstItem(TagItem.COMPUTER_TOKENS), 2));
                CustomDollItem.setModelId(doll, "geometry.unregistered");
                check(!menu.clickDollButton(doll, true), "Computer accepted an unregistered model");
                CustomDollItem.setModelId(doll, "geometry.zipped");
                check(menu.clickDollButton(doll, true) && inventory.getItem(0).getCount() == 2
                        && "geometry.zipped".equals(CustomDollItem.getModelId(inventory.getItem(0))),
                        "Computer did not deliver two copies preserving the registered custom id");
                verifyCraftAndDeploy(test, inventory.getItem(0).copy());
            } finally {
                ServerCustomDollLoader.setPackEnabled(folderId, true);
                Files.deleteIfExists(zipFile);
                Files.deleteIfExists(noMetadataZip);
                Files.deleteIfExists(metadata);
                Files.deleteIfExists(mismatchedModel);
                Files.deleteIfExists(javaModel);
                Files.deleteIfExists(model);
                Files.deleteIfExists(models);
                Files.deleteIfExists(folder);
                ServerCustomDollLoader.init();
            }
            test.succeed();
        } catch (IOException | CommandSyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void verifyCraftAndDeploy(GameTestHelper test, ItemStack doll) {
        var player = test.makeMockServerPlayerInLevel();
        var level = test.getLevel();
        var relative = new BlockPos(1, 2, 1);
        var table = test.absolutePos(relative);
        test.setBlock(relative, Blocks.CRAFTING_TABLE);
        var menu = new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(level, table));
        menu.getSlot(1).set(Items.SLIME_BALL.getDefaultInstance());
        menu.getSlot(2).set(ModItems.CUSTOM_DOLL.getDefaultInstance());
        check(!menu.getSlot(0).hasItem(), "A blank custom doll was accepted by the recipe");

        menu.getSlot(2).set(doll);
        ItemStack crafted = menu.quickMoveStack(player, 0);
        String id = CustomDollItem.getModelId(doll);
        check(crafted.is(ModItems.DOLL_ENTITY_ITEM) && id.equals(DollEntityItem.getCustomDollIdFromItemStack(crafted)),
                "Crafting a deployable doll did not preserve its model ID");
        check(!menu.getSlot(1).hasItem() && menu.getSlot(2).getItem().getCount() == 1,
                "Crafting did not consume one slime ball and one block doll");

        player.setItemInHand(InteractionHand.MAIN_HAND, crafted);
        var hit = new BlockHitResult(Vec3.atCenterOf(table), Direction.UP, table, false);
        crafted.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        var deployed = level.getEntitiesOfClass(DollEntity.class, new AABB(table.above()).inflate(0.5));
        check(deployed.size() == 1 && id.equals(deployed.get(0).getCustomDollId()),
                "Deploying the crafted doll did not spawn an entity with its model ID");
    }

    private static String geometry(String id) {
        return """
                {"format_version":"1.21.0","minecraft:geometry":[{"description":{"identifier":"%s",
                "texture_width":16,"texture_height":16,"visible_bounds_width":1,"visible_bounds_height":1,
                "visible_bounds_offset":[0,0,0]},"bones":[]}]}
                """.formatted(id);
    }

    @GameTest
    public void packModelsAndLootLoadWithoutModelDeclarations(GameTestHelper test) {
        var entries = List.of(
                "models/geometry.prize.json", "models/geometry.plain.json", "models/geometry.empty.json",
                "loot_table/geometry.prize.json", "loot_table/geometry.empty.json");
        try {
            Files.createDirectories(CustomDollConfigPacks.ROOT);
            Path folder = Files.createTempDirectory(CustomDollConfigPacks.ROOT, "folder-smoke-");
            Path metadata = folder.resolve(DollPack.MANIFEST);
            var zipFile = Files.createTempFile(CustomDollConfigPacks.ROOT, "loot-smoke-", ".zip");
            try {
                Files.writeString(metadata, PACK_METADATA);
                Files.createDirectories(folder.resolve("models"));
                Files.createDirectories(folder.resolve("loot_table"));
                Files.writeString(folder.resolve(entries.get(0)), geometry("geometry.prize"));
                Files.writeString(folder.resolve(entries.get(1)), geometry("geometry.plain"));
                Files.writeString(folder.resolve(entries.get(2)), geometry("geometry.empty"));
                // Nested tables read "name" before 1.20.5 and "value" from 1.20.5 onward.
                Files.writeString(folder.resolve(entries.get(3)), """
                        {"pools":[{"rolls":1,"bonus_rolls":0,"entries":[{"type":"minecraft:item","name":"minecraft:diamond"}]},
                                  {"rolls":1,"bonus_rolls":0,"entries":[{"type":"minecraft:loot_table","name":"minecraft:blocks/dirt","value":"minecraft:blocks/dirt"}]}]}
                        """);
                Files.writeString(folder.resolve(entries.get(4)), "{\"pools\":[]}");
                byte[] archive;
                try (var pack = DollPack.open(folder)) {
                    archive = pack.archive(1024 * 1024);
                    check(Arrays.equals(archive, pack.archive(archive.length)), "Folder archive was not deterministic");
                    try {
                        pack.archive(archive.length - 1);
                        throw new IllegalStateException("Folder archive exceeded the server size limit");
                    } catch (IOException expected) {
                        // The limit includes the ZIP directory, not only the compressed entries.
                    }
                }
                TransferableDollPack.validate(archive);
                try (var zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(archive))) {
                    var paths = new java.util.HashSet<String>();
                    for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) paths.add(entry.getName());
                    String root = CustomDollConfigPacks.ASSET_ROOT + "models/geometry.";
                    check(paths.equals(Set.of(root + "prize.json", root + "plain.json", root + "empty.json")),
                            "Folder archive contained something other than client models: " + paths);
                }

                ServerCustomDollLoader.init();
                String base = "geometry.";
                check(ServerCustomDollLoader.getModels().containsAll(List.of(base + "prize", base + "plain", base + "empty")),
                        "Server did not register models directly");
                var pos = new BlockPos(1, 2, 1);
                test.setBlock(pos, ModBlocks.CUSTOM_DOLL);
                var absolute = test.absolutePos(pos);
                var level = test.getLevel();
                var blockEntity = (CustomDollBlockEntity) level.getBlockEntity(absolute);
                var state = level.getBlockState(absolute);
                blockEntity.setModelId(base + "prize");
                var replacement = Block.getDrops(state, level, absolute, blockEntity);
                check(replacement.size() == 2 && replacement.get(0).is(Items.DIAMOND) && replacement.get(1).is(Items.DIRT),
                        "Block did not replace the doll with the direct and referenced loot table contents");
                blockEntity.setModelId(base + "plain");
                var fallback = Block.getDrops(state, level, absolute, blockEntity);
                check(fallback.size() == 1 && fallback.get(0).is(ModItems.CUSTOM_DOLL)
                        && (base + "plain").equals(CustomDollItem.getModelId(fallback.get(0))),
                        "Block did not preserve its original doll drop without a table");
                blockEntity.setModelId(base + "empty");
                check(Block.getDrops(state, level, absolute, blockEntity).isEmpty(),
                        "An empty loot table unexpectedly dropped the original doll");

                Vec3 location = Vec3.atCenterOf(test.absolutePos(new BlockPos(3, 2, 3)));
                var doll = new DollEntity(level, location.x, location.y, location.z, 0);
                doll.setCustomDollId(base + "prize");
                doll.setHoldItem(new ItemStack(Items.APPLE));
                level.addFreshEntity(doll);
                var player = test.makeMockPlayer(GameType.SURVIVAL);
                doll.hurt(level.damageSources().playerAttack(player), 1);
                var items = level.getEntitiesOfClass(ItemEntity.class, new AABB(location, location).inflate(1));
                check(items.size() == 3 && items.stream().map(item -> item.getItem().getItem()).collect(java.util.stream.Collectors.toSet())
                        .equals(Set.of(Items.DIAMOND, Items.DIRT, Items.APPLE)),
                        "Entity did not drop the loot results and keep its held item drop");

                try (var zip = new ZipOutputStream(Files.newOutputStream(zipFile))) {
                    entry(zip, "Wrapped pack/" + DollPack.MANIFEST, PACK_METADATA);
                    entry(zip, "Wrapped pack/" + entries.get(0), geometry("geometry.prize"));
                    entry(zip, "Wrapped pack/" + entries.get(3), """
                            {"pools":[{"rolls":1,"bonus_rolls":0,"entries":[{"type":"minecraft:item","name":"minecraft:emerald"}]}]}
                            """);
                }
                Files.deleteIfExists(metadata);
                ServerCustomDollLoader.init();
                check(!ServerCustomDollLoader.getModels().contains(base + "plain"),
                        "Directory without pack metadata was not unloaded");
                blockEntity.setModelId(base + "prize");
                var reloaded = Block.getDrops(state, level, absolute, blockEntity);
                check(reloaded.size() == 1 && reloaded.get(0).is(Items.EMERALD),
                        "The wrapped ZIP loot did not replace the previous folder loot");
                String zipId = zipFile.getFileName().toString();
                check(ServerCustomDollLoader.setPackEnabled(zipId, false)
                                && !ServerCustomDollLoader.getModels().contains(base + "prize"),
                        "Disabling the ZIP did not remove its model");
                var disabled = Block.getDrops(state, level, absolute, blockEntity);
                check(disabled.size() == 1 && disabled.get(0).is(ModItems.CUSTOM_DOLL),
                        "Disabling the ZIP did not restore the original doll drop");
                check(ServerCustomDollLoader.setPackEnabled(zipId, true)
                                && Block.getDrops(state, level, absolute, blockEntity).get(0).is(Items.EMERALD),
                        "Enabling the ZIP did not restore its loot table");
            } finally {
                ServerCustomDollLoader.setPackEnabled(zipFile.getFileName().toString(), true);
                Files.deleteIfExists(zipFile);
                Files.deleteIfExists(metadata);
                for (String entry : entries) Files.deleteIfExists(folder.resolve(entry));
                Files.deleteIfExists(folder.resolve("loot_table"));
                Files.deleteIfExists(folder.resolve("models"));
                Files.deleteIfExists(folder);
                ServerCustomDollLoader.init();
            }
            test.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @GameTest
    public void dollTransferAuthenticatesEncryptedArchives(GameTestHelper test) {
        try {
            byte[] archive = "doll archive".getBytes(StandardCharsets.UTF_8);
            byte[] key = DollPackEncryption.newKey();
            byte[] sealed = DollPackEncryption.seal(archive, key);
            var packs = List.of(DollPackPackets.PackInfo.of(archive));
            var encrypted = new DollPackPackets.Offer(1, packs, key);
            var plain = new DollPackPackets.Offer(1, packs, new byte[0]);
            check(encrypted.isWithinLimits() && encrypted.transferSize(0) == sealed.length, "Invalid encrypted transfer size");
            check(plain.isWithinLimits() && plain.transferSize(0) == archive.length, "Invalid unencrypted transfer size");
            check(!new DollPackPackets.Offer(1, packs, new byte[16]).isWithinLimits(), "Accepted an invalid key size");
            check(Arrays.equals(archive, DollPackEncryption.open(sealed, key)), "Could not decrypt the archive");
            check(!Arrays.equals(sealed, DollPackEncryption.seal(archive, key)), "Encryption reused a nonce");
            check(rejectsArchive(sealed, DollPackEncryption.newKey()), "A different server key decrypted the archive");
            sealed[sealed.length - 1] ^= 1;
            check(rejectsArchive(sealed, key), "Accepted tampered ciphertext");
            test.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean rejectsArchive(byte[] data, byte[] key) {
        try {
            DollPackEncryption.open(data, key);
            return false;
        } catch (IOException expected) {
            return true;
        }
    }

    private static Item firstItem(TagKey<Item> tag) {
        var values = BuiltInRegistries.ITEM.getTagOrEmpty(tag).iterator();
        check(values.hasNext(), "Required item tag is empty: " + tag);
        return values.next().value();
    }

    private static void entry(ZipOutputStream zip, String path, String text) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
