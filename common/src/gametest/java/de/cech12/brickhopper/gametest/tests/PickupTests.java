package de.cech12.brickhopper.gametest.tests;

import de.cech12.brickhopper.blockentity.BrickHopperBlockEntity;
import de.cech12.brickhopper.gametest.KnownIssues;
import de.cech12.brickhopper.gametest.Platforms;
import de.cech12.brickhopper.gametest.TestUtils;
import de.cech12.brickhopper.gametest.BrickHopperGameTests;
import de.cech12.brickhopper.platform.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

/**
 * Picking up item entities that lie above the hopper or fall into it.
 */
public final class PickupTests {

    private static final BlockPos HOPPER = TestUtils.HOPPER_POS;

    private PickupTests() {}

    public static void register(BrickHopperGameTests.TestCollector tests) {
        tests.add("pickup/picks_up_whole_stack", PickupTests::picksUpWholeStack);
        tests.add("pickup/picks_up_only_what_fits", PickupTests::picksUpOnlyWhatFits);
        tests.add("pickup/distributes_stack_over_slots", PickupTests::distributesStackOverSlots);
        tests.add("pickup/partly_picked_up_stack_updates_comparator", PickupTests::partlyPickedUpStackUpdatesComparator);
        tests.add("pickup/ignores_items_without_space", PickupTests::ignoresItemsWithoutSpace);
        tests.add("pickup/not_through_full_blocks", PickupTests::notThroughFullBlocks);
        tests.add("pickup/through_blocks_that_do_not_block_hoppers", PickupTests::throughBlocksThatDoNotBlockHoppers);
        tests.add("pickup/not_with_container_above", PickupTests::notWithContainerAbove);
        tests.add("pickup/items_falling_into_the_hopper", PickupTests::itemsFallingIntoTheHopper);
        tests.add("pickup/touching_entities", PickupTests::touchingEntities);
        tests.add("pickup/dropped_items_in_real_time", PickupTests::droppedItemsInRealTime);
    }

    /** A whole item stack that lies on the hopper is picked up in one operation. */
    public static void picksUpWholeStack(GameTestHelper helper) {
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        ItemEntity item = TestUtils.spawnItemAbove(helper, HOPPER, new ItemStack(Items.APPLE, 40));
        TestUtils.operate(hopper);
        TestUtils.assertCount(helper, hopper, Items.APPLE, 40, "the hopper");
        helper.assertTrue(item.isRemoved(), "the picked up item entity still exists");
        helper.assertValueEqual(TestUtils.cooldown(hopper), Services.CONFIG.getCooldown(), "cooldown after picking up an item");
        helper.succeed();
    }

    /** If only a part of the stack fits into the hopper, the rest stays in the world. */
    public static void picksUpOnlyWhatFits(GameTestHelper helper) {
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        TestUtils.fill(hopper, new ItemStack(Items.APPLE, 64));
        hopper.setItem(0, new ItemStack(Items.APPLE, 60));
        ItemEntity item = TestUtils.spawnItemAbove(helper, HOPPER, new ItemStack(Items.APPLE, 10));
        TestUtils.operate(hopper);
        TestUtils.assertCount(helper, hopper, Items.APPLE, 64 * TestUtils.SLOTS, "the hopper");
        helper.assertTrue(item.isAlive(), "the item entity with the rest was removed");
        helper.assertValueEqual(item.getItem().getCount(), 6, "remaining items in the world");
        item.discard();
        helper.succeed();
    }

    /** A stack that does not fit into one slot is distributed over several slots, slots with other items are skipped. */
    public static void distributesStackOverSlots(GameTestHelper helper) {
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        hopper.setItem(0, new ItemStack(Items.APPLE, 60));
        hopper.setItem(1, new ItemStack(Items.STICK));
        ItemEntity item = TestUtils.spawnItemAbove(helper, HOPPER, new ItemStack(Items.APPLE, 10));
        TestUtils.operate(hopper);
        helper.assertTrue(item.isRemoved(), "the picked up item entity still exists");
        TestUtils.assertSlots(helper, hopper, new ItemStack(Items.APPLE, 64), new ItemStack(Items.STICK), new ItemStack(Items.APPLE, 6));
        helper.succeed();
    }

    /** A comparator next to the hopper notices that a part of a stack was picked up (so the chunk is saved, too). */
    public static void partlyPickedUpStackUpdatesComparator(GameTestHelper helper) {
        BlockPos comparatorPos = HOPPER.north();
        helper.setBlock(comparatorPos.below(), Blocks.STONE);
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        Direction toHopper = Direction.getNearest(helper.absolutePos(HOPPER).subtract(helper.absolutePos(comparatorPos)), Direction.NORTH);
        helper.setBlock(comparatorPos, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, toHopper));
        // after placing the comparator, so it is updated. Only the first slot has space: later changes with setItem would
        // update the comparator and hide the missing update of the pickup.
        TestUtils.fill(hopper, new ItemStack(Items.APPLE, 64));
        hopper.setItem(0, new ItemStack(Items.APPLE, 1));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertValueEqual(comparatorSignal(helper, comparatorPos), 10, "test setup broken: comparator signal of a hopper with two full slots"))
                .thenExecute(() -> {
                    ItemEntity item = TestUtils.spawnItemAbove(helper, HOPPER, new ItemStack(Items.APPLE, 64));
                    TestUtils.operate(hopper);
                    TestUtils.assertCount(helper, hopper, Items.APPLE, 64 * TestUtils.SLOTS, "the hopper");
                    item.discard();
                })
                .thenIdle(10)
                .thenExecute(() -> KnownIssues.run(helper, "KI-5: partly picked up stacks do not mark the hopper as changed", Set.of(Platforms.FORGE, Platforms.NEOFORGE),
                        () -> helper.assertValueEqual(comparatorSignal(helper, comparatorPos), 15, "comparator signal of a full hopper")));
    }

    private static int comparatorSignal(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockEntity(pos, ComparatorBlockEntity.class).getOutputSignal();
    }

    /** Items stay in the world if the hopper is full or contains another item. */
    public static void ignoresItemsWithoutSpace(GameTestHelper helper) {
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        ItemEntity item = TestUtils.spawnItemAbove(helper, HOPPER, new ItemStack(Items.APPLE, 10));
        for (ItemStack content : java.util.List.of(new ItemStack(Items.APPLE, 64), new ItemStack(Items.STICK))) {
            TestUtils.fill(hopper, content);
            TestUtils.operate(hopper);
            helper.assertValueEqual(item.getItem().getCount(), 10, "items in the world above a hopper with " + content);
            TestUtils.assertCount(helper, hopper, content.getItem(), content.getCount() * TestUtils.SLOTS, "the hopper");
            helper.assertValueEqual(TestUtils.cooldown(hopper), 0, "cooldown after an operation without effect");
        }
        item.discard();
        helper.succeed();
    }

    /** Items inside or on top of a full block above the hopper are not picked up. */
    public static void notThroughFullBlocks(GameTestHelper helper) {
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        helper.setBlock(HOPPER.above(), Blocks.STONE);
        ItemEntity item = TestUtils.spawnItemAbove(helper, HOPPER, new ItemStack(Items.APPLE));
        TestUtils.operate(hopper);
        helper.assertTrue(hopper.isEmpty() && item.isAlive(), "an item was picked up through a full block");
        helper.setBlock(HOPPER.above(), Blocks.STONE_SLAB);
        TestUtils.operate(hopper);
        TestUtils.assertCount(helper, hopper, Items.APPLE, 1, "the hopper below a slab");
        helper.succeed();
    }

    /** Full blocks of the tag minecraft:does_not_block_hoppers (beehives) do not block the hopper. */
    public static void throughBlocksThatDoNotBlockHoppers(GameTestHelper helper) {
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        helper.setBlock(HOPPER.above(), Blocks.BEEHIVE);
        TestUtils.spawnItemAbove(helper, HOPPER, new ItemStack(Items.HONEYCOMB, 3));
        TestUtils.operate(hopper);
        TestUtils.assertCount(helper, hopper, Items.HONEYCOMB, 3, "the hopper below a beehive");
        helper.succeed();
    }

    /** With a container above, only the container is used (like vanilla). */
    public static void notWithContainerAbove(GameTestHelper helper) {
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        TestUtils.placeContainer(helper, HOPPER.above(), Blocks.CHEST);
        ItemEntity item = TestUtils.spawnItemAbove(helper, HOPPER, new ItemStack(Items.APPLE));
        TestUtils.operate(hopper);
        helper.assertTrue(hopper.isEmpty() && item.isAlive(), "an item was picked up although a chest is above the hopper");
        item.discard();
        helper.succeed();
    }

    private static void touch(GameTestHelper helper, Entity entity, BlockPos pos) {
        BlockPos absolute = helper.absolutePos(pos);
        TestUtils.hopperState(Direction.DOWN).entityInside(helper.getLevel(), absolute, entity, InsideBlockEffectApplier.NOOP, true);
    }

    /** Items that fall into the bowl of the hopper are picked up on touch, but not during the cooldown. */
    public static void itemsFallingIntoTheHopper(GameTestHelper helper) {
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        ItemEntity item = TestUtils.spawnItemAbove(helper, HOPPER, new ItemStack(Items.APPLE, 5));
        Vec3 inside = helper.absoluteVec(Vec3.atLowerCornerWithOffset(HOPPER, 0.5, 0.7, 0.5));
        item.setPos(inside);
        hopper.setTransferCooldown(5);
        touch(helper, item, HOPPER);
        helper.assertTrue(hopper.isEmpty() && item.isAlive(), "an item was picked up during the cooldown");
        hopper.setTransferCooldown(0);
        touch(helper, item, HOPPER);
        TestUtils.assertCount(helper, hopper, Items.APPLE, 5, "the hopper");
        helper.assertTrue(item.isRemoved(), "the picked up item entity still exists");
        helper.succeed();
    }

    /** Negative cases: other entities, empty items, items outside the bowl and a missing block entity change nothing. */
    public static void touchingEntities(GameTestHelper helper) {
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper);
        hopper.setTransferCooldown(0);
        Entity armorStand = helper.spawn(EntityTypes.ARMOR_STAND, Vec3.atBottomCenterOf(HOPPER.above()));
        touch(helper, armorStand, HOPPER);
        ItemEntity empty = new ItemEntity(helper.getLevel(), armorStand.getX(), armorStand.getY(), armorStand.getZ(), ItemStack.EMPTY);
        touch(helper, empty, HOPPER);
        Vec3 below = helper.absoluteVec(Vec3.atBottomCenterOf(HOPPER));
        ItemEntity atTheBottom = new ItemEntity(helper.getLevel(), below.x, below.y, below.z, new ItemStack(Items.APPLE));
        touch(helper, atTheBottom, HOPPER);
        touch(helper, atTheBottom, HOPPER.below()); // no hopper block entity there
        helper.assertTrue(hopper.isEmpty(), "the hopper picked up something: " + hopper.getItem(0));
        helper.assertValueEqual(TestUtils.cooldown(hopper), 0, "cooldown");
        armorStand.discard();
        helper.succeed();
    }

    /** An item that is dropped from above ends up in the hopper without any help. */
    public static void droppedItemsInRealTime(GameTestHelper helper) {
        BrickHopperBlockEntity hopper = TestUtils.placeHopper(helper, HOPPER.below(), Direction.DOWN);
        ItemEntity item = TestUtils.spawnItemAbove(helper, HOPPER, new ItemStack(Items.APPLE, 7));
        helper.succeedWhen(() -> {
            TestUtils.assertCount(helper, hopper, Items.APPLE, 7, "the hopper");
            helper.assertTrue(item.isRemoved(), "the picked up item entity still exists");
        });
    }

}
