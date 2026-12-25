package de.cech12.brickhopper.gametest.tests;

import de.cech12.brickhopper.Constants;
import de.cech12.brickhopper.blockentity.BrickHopperBlockEntity;
import de.cech12.brickhopper.gametest.KnownIssues;
import de.cech12.brickhopper.gametest.Platforms;
import de.cech12.brickhopper.gametest.TestUtils;
import de.cech12.brickhopper.gametest.BrickHopperGameTests;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.loot.LootTable;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;

/**
 * Saving and loading the hopper, its container methods, item components and loot tables.
 */
public final class PersistenceTests {

    private static final BlockPos HOPPER = TestUtils.HOPPER_POS;
    /** Loot table of the test data that always gives one apple. */
    private static final ResourceKey<LootTable> APPLES = ResourceKey.create(Registries.LOOT_TABLE, Constants.id("gametest/apples"));

    private PersistenceTests() {}

    public static void register(BrickHopperGameTests.TestCollector tests) {
        tests.add("persistence/content_name_and_cooldown_are_saved", PersistenceTests::contentNameAndCooldownAreSaved);
        tests.add("persistence/new_hopper_has_no_cooldown", PersistenceTests::newHopperHasNoCooldown);
        tests.add("persistence/loot_table_is_saved_and_unpacked", PersistenceTests::lootTableIsSavedAndUnpacked);
        tests.add("persistence/loot_table_is_unpacked_by_operation", PersistenceTests::lootTableIsUnpackedByOperation);
        tests.add("persistence/container_methods", PersistenceTests::containerMethods);
        tests.add("persistence/slots_are_independent", PersistenceTests::slotsAreIndependent);
        tests.add("persistence/all_items_can_be_replaced", PersistenceTests::allItemsCanBeReplaced);
        tests.add("persistence/content_can_be_cleared", PersistenceTests::contentCanBeCleared);
        tests.add("persistence/content_is_stored_in_item", PersistenceTests::contentIsStoredInItem);
        tests.add("persistence/content_is_restored_from_item", PersistenceTests::contentIsRestoredFromItem);
    }

    private static BrickHopperBlockEntity saveAndLoad(GameTestHelper helper, BrickHopperBlockEntity hopper) {
        var registries = helper.getLevel().registryAccess();
        CompoundTag tag = hopper.saveWithFullMetadata(registries);
        BlockEntity loaded = BlockEntity.loadStatic(hopper.getBlockPos(), hopper.getBlockState(), tag, registries);
        helper.assertTrue(loaded instanceof BrickHopperBlockEntity, "the saved hopper cannot be loaded: " + tag);
        return (BrickHopperBlockEntity) loaded;
    }

    /** Regression <a href="https://github.com/cech12/WoodenHopper/issues/7">#7</a>: nothing is lost when the world is saved and loaded. */
    public static void contentNameAndCooldownAreSaved(GameTestHelper helper) {
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        ItemStack named = new ItemStack(Items.APPLE, 42);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Named Apple"));
        for (int slot = 0; slot < TestUtils.SLOTS; slot++) {
            hopper.setItem(slot, named.copyWithCount(42 - slot));
        }
        hopper.setTransferCooldown(7);
        CompoundTag tag = hopper.saveWithFullMetadata(helper.getLevel().registryAccess());
        tag.putString("CustomName", "My Hopper");
        BrickHopperBlockEntity loaded = (BrickHopperBlockEntity) BlockEntity.loadStatic(hopper.getBlockPos(), hopper.getBlockState(), tag, helper.getLevel().registryAccess());
        loaded = saveAndLoadDetached(helper, loaded);
        for (int slot = 0; slot < TestUtils.SLOTS; slot++) {
            helper.assertTrue(ItemStack.matches(loaded.getItem(slot), named.copyWithCount(42 - slot)), "content of slot " + slot + " after loading: " + loaded.getItem(slot));
        }
        CompoundTag saved = loaded.saveCustomOnly(helper.getLevel().registryAccess());
        helper.assertValueEqual(saved.getIntOr("TransferCooldown", -99), 7, "cooldown after loading");
        helper.assertValueEqual(loaded.getDisplayName(), Component.literal("My Hopper"), "name after loading");
        BrickHopperBlockEntity empty = TestUtils.placeHopper(helper, HOPPER.north(), net.minecraft.core.Direction.DOWN);
        helper.assertTrue(saveAndLoad(helper, empty).isEmpty(), "an empty hopper is not empty after loading");
        helper.succeed();
    }

    private static BrickHopperBlockEntity saveAndLoadDetached(GameTestHelper helper, BrickHopperBlockEntity hopper) {
        helper.assertTrue(hopper != null, "the saved hopper cannot be loaded");
        return saveAndLoad(helper, hopper);
    }

    /** A new hopper and one saved without cooldown (old worlds, /setblock) start without cooldown. */
    public static void newHopperHasNoCooldown(GameTestHelper helper) {
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        helper.assertTrue(TestUtils.cooldown(hopper) <= 0, "cooldown of a new hopper: " + TestUtils.cooldown(hopper));
        helper.assertTrue(hopper.mayNotTransfer(), "a new hopper has a custom cooldown");
        hopper.setTransferCooldown(500);
        helper.assertFalse(hopper.mayNotTransfer(), "a longer cooldown is no custom cooldown");
        helper.assertValueEqual(hopper.getDisplayName(), Component.translatable("block.brickhopper.brick_hopper"), "default name");
        helper.succeed();
    }

    /** A hopper with a loot table (structures, commands) keeps it when saved and creates the loot on first access. */
    public static void lootTableIsSavedAndUnpacked(GameTestHelper helper) {
        List<java.util.function.Function<BrickHopperBlockEntity, ItemStack>> accesses = List.of(
                hopper -> hopper.getItem(0),
                hopper -> hopper.removeItem(0, 1),
                hopper -> hopper.removeItemNoUpdate(0));
        for (var access : accesses) {
            TestUtils.clear(helper, HOPPER);
            BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
            hopper.setLootTable(APPLES, 1234);
            BrickHopperBlockEntity loaded = saveAndLoad(helper, hopper);
            helper.assertValueEqual(loaded.getLootTable(), APPLES, "loot table after loading");
            helper.assertValueEqual(loaded.getLootTableSeed(), 1234L, "loot table seed after loading");
            // with several slots the apple is in a random slot, so all other slots are filled by the access itself
            ItemStack stack = access.apply(hopper);
            helper.assertTrue(hopper.getLootTable() == null, "the loot table was not unpacked");
            int apples = TestUtils.count(hopper, Items.APPLE) + (accesses.indexOf(access) > 0 ? stack.getCount() : 0);
            helper.assertValueEqual(apples, 1, "apples of the loot table");
        }
        helper.succeed();
    }

    /** The loot of a hopper with a loot table is pushed out like normal content. */
    public static void lootTableIsUnpackedByOperation(GameTestHelper helper) {
        Container destination = TestUtils.placeContainer(helper, HOPPER.below(), Blocks.BARREL);
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        hopper.setLootTable(APPLES, 1);
        TestUtils.operate(hopper);
        TestUtils.assertCount(helper, destination, Items.APPLE, 1, "the destination");
        helper.assertTrue(hopper.isEmpty(), "the hopper is not empty");
        helper.succeed();
    }

    /** Vanilla container methods that other mods and vanilla code use. */
    public static void containerMethods(GameTestHelper helper) {
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        for (int slot = 0; slot < TestUtils.SLOTS; slot++) {
            helper.assertTrue(hopper.removeItem(slot, 1).isEmpty(), "removed something from an empty slot");
            helper.assertTrue(hopper.removeItemNoUpdate(slot).isEmpty(), "removed something from an empty slot");
            hopper.setItem(slot, new ItemStack(Items.APPLE, 10));
            helper.assertFalse(hopper.isEmpty(), "a filled hopper is empty");
            ItemStack removed = hopper.removeItem(slot, 4);
            helper.assertTrue(removed.is(Items.APPLE) && removed.getCount() == 4, "removed " + removed);
            TestUtils.assertCount(helper, hopper, Items.APPLE, 6, "the hopper");
            removed = hopper.removeItem(slot, 100);
            helper.assertValueEqual(removed.getCount(), 6, "removed items");
            helper.assertTrue(hopper.isEmpty(), "the hopper is not empty");
            hopper.setItem(slot, new ItemStack(Items.APPLE, 10));
            helper.assertValueEqual(hopper.removeItemNoUpdate(slot).getCount(), 10, "removed items");
            helper.assertTrue(hopper.isEmpty(), "the hopper is not empty");
        }
        // like vanilla, too big stacks (only possible with commands or other mods) are limited
        ItemStack tooBig = new ItemStack(Items.APPLE);
        tooBig.setCount(100);
        hopper.setItem(0, tooBig);
        KnownIssues.run(helper, "KI-7: too big stacks are not limited", Set.of(Platforms.FABRIC, Platforms.FORGE), () ->
                TestUtils.assertCount(helper, hopper, Items.APPLE, 64, "the hopper"));
    }

    /** Every slot has its own content: it is saved, removed and stored in the item components without changing other slots. */
    public static void slotsAreIndependent(GameTestHelper helper) {
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        ItemStack apples = new ItemStack(Items.APPLE, 5);
        ItemStack sticks = new ItemStack(Items.STICK, 6);
        hopper.setItem(0, apples.copy());
        hopper.setItem(2, sticks.copy());
        TestUtils.assertSlots(helper, saveAndLoad(helper, hopper), apples, ItemStack.EMPTY, sticks);
        ItemContainerContents contents = hopper.collectComponents().getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        NonNullList<ItemStack> stored = NonNullList.withSize(TestUtils.SLOTS, ItemStack.EMPTY);
        contents.copyInto(stored);
        TestUtils.assertSlots(helper, new SimpleContainer(stored.toArray(ItemStack[]::new)), apples, ItemStack.EMPTY, sticks);
        hopper.removeItem(2, 1);
        TestUtils.assertSlots(helper, hopper, apples, ItemStack.EMPTY, sticks.copyWithCount(5));
        hopper.removeItemNoUpdate(0);
        TestUtils.assertSlots(helper, hopper, ItemStack.EMPTY, ItemStack.EMPTY, sticks.copyWithCount(5));
        helper.succeed();
    }

    /**
     * Replacing all items at once ({@code setItems}) keeps every stack in its slot. Vanilla only calls this method for
     * chests, so it can only be reached by other mods (the method is protected, so the test uses reflection).
     */
    public static void allItemsCanBeReplaced(GameTestHelper helper) {
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        ItemStack apples = new ItemStack(Items.APPLE, 5);
        ItemStack sticks = new ItemStack(Items.STICK, 6);
        NonNullList<ItemStack> items = NonNullList.of(ItemStack.EMPTY, apples.copy(), sticks.copy(), ItemStack.EMPTY);
        try {
            Method setItems = hopper.getClass().getDeclaredMethod("setItems", NonNullList.class);
            setItems.setAccessible(true);
            setItems.invoke(hopper, items);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("test setup broken: cannot call setItems", e);
        }
        helper.assertTrue(ItemStack.matches(hopper.getItem(0), apples), "first slot: " + hopper.getItem(0));
        KnownIssues.run(helper, "KI-11: setItems puts the first stack into every slot", Set.of(Platforms.NEOFORGE), () ->
                TestUtils.assertSlots(helper, hopper, apples, sticks, ItemStack.EMPTY));
    }

    /** The content can be cleared, which /clone, /setblock and structures do before they replace the block. */
    public static void contentCanBeCleared(GameTestHelper helper) {
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        hopper.setItem(0, new ItemStack(Items.APPLE, 10));
        KnownIssues.run(helper, "KI-3: the content is not cleared", Set.of(Platforms.FORGE, Platforms.NEOFORGE), () -> {
            hopper.clearContent();
            TestUtils.assertCount(helper, hopper, Items.APPLE, 0, "the cleared hopper");
        });
    }

    /** The content is part of the item components of the block entity (used e.g. by pick block with data). */
    public static void contentIsStoredInItem(GameTestHelper helper) {
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        hopper.setItem(0, new ItemStack(Items.APPLE, 10));
        ItemContainerContents contents = hopper.collectComponents().getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        ItemStack first = contents.copyOne();
        helper.assertTrue(first.is(Items.APPLE) && first.getCount() == 10, "content of the item: " + first);
        helper.succeed();
    }

    /** A hopper item with content (component minecraft:container, pick block with data or /give) places a filled hopper. */
    public static void contentIsRestoredFromItem(GameTestHelper helper) {
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        ItemStack stack = new ItemStack(TestUtils.hopperItem());
        stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.APPLE, 10))));
        KnownIssues.run(helper, "KI-4: the content of the item is lost", Set.of(Platforms.FORGE, Platforms.NEOFORGE), () -> {
            hopper.applyComponentsFromItemStack(stack);
            TestUtils.assertCount(helper, hopper, Items.APPLE, 10, "the placed hopper");
        });
    }

}
