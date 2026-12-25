package de.cech12.brickhopper.gametest.tests;

import de.cech12.brickhopper.Constants;
import de.cech12.brickhopper.gametest.TestUtils;
import de.cech12.brickhopper.gametest.BrickHopperGameTests;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.criterion.InventoryChangeTrigger;
import net.minecraft.advancements.criterion.RecipeUnlockedTrigger;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.List;

/**
 * Crafting recipe of the hopper and its recipe advancement.
 */
public final class RecipeTests {

    private static final ResourceKey<Recipe<?>> RECIPE = ResourceKey.create(Registries.RECIPE, Constants.id(TestUtils.HOPPER));

    private RecipeTests() {}

    public static void register(BrickHopperGameTests.TestCollector tests) {
        tests.add("recipe/crafted_from_bricks_and_wooden_chest", RecipeTests::craftedFromBricksAndWoodenChest);
        tests.add("recipe/not_crafted_from_other_items", RecipeTests::notCraftedFromOtherItems);
        tests.add("recipe/is_in_redstone_category", RecipeTests::isInRedstoneCategory);
        tests.add("recipe/unlocked_by_having_a_brick", RecipeTests::unlockedByHavingABrick);
    }

    /** The pattern of the vanilla hopper with the given ingredients. */
    private static CraftingInput pattern(Item side, Item middle) {
        ItemStack s = new ItemStack(side);
        ItemStack e = ItemStack.EMPTY;
        return CraftingInput.of(3, 3, List.of(s, e, s, s, new ItemStack(middle), s, e, s, e));
    }

    private static ItemStack craft(GameTestHelper helper, CraftingInput input) {
        return helper.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .map(recipe -> recipe.value().assemble(input, helper.getLevel().registryAccess())).orElse(ItemStack.EMPTY);
    }

    /** Regression 1.20.4-2.2.0.1, 1.21.1-3.2.0.0: bricks and every wooden chest work on every loader. */
    public static void craftedFromBricksAndWoodenChest(GameTestHelper helper) {
        for (Item chest : List.of(Items.CHEST, Items.TRAPPED_CHEST)) {
            ItemStack result = craft(helper, pattern(Items.BRICK, chest));
            helper.assertTrue(result.is(TestUtils.hopperItem()) && result.getCount() == 1, "bricks and " + chest + " craft " + result);
        }
        helper.succeed();
    }

    /** The recipe does not accept other items, and the vanilla hopper recipe still works. */
    public static void notCraftedFromOtherItems(GameTestHelper helper) {
        for (CraftingInput input : List.of(pattern(Items.BRICK, Items.ENDER_CHEST), pattern(Items.BRICK, Items.BARREL),
                pattern(Items.NETHER_BRICK, Items.CHEST), pattern(Items.BRICKS, Items.CHEST), pattern(Items.IRON_INGOT, Items.CHEST))) {
            ItemStack result = craft(helper, input);
            helper.assertFalse(result.is(TestUtils.hopperItem()), "a hopper is crafted from " + input.items());
        }
        helper.assertTrue(craft(helper, pattern(Items.IRON_INGOT, Items.CHEST)).is(Items.HOPPER), "the vanilla hopper cannot be crafted");
        helper.succeed();
    }

    /** The recipe is listed in the redstone category of the recipe book. */
    public static void isInRedstoneCategory(GameTestHelper helper) {
        var recipe = helper.getLevel().recipeAccess().byKey(RECIPE);
        helper.assertTrue(recipe.isPresent() && recipe.get().value() instanceof CraftingRecipe, "the recipe is missing");
        helper.assertValueEqual(((CraftingRecipe) recipe.orElseThrow().value()).category(), CraftingBookCategory.REDSTONE, "recipe category");
        helper.succeed();
    }

    /** Regression 1.20.4-2.2.1.0: the recipe is unlocked by having a brick (not by any item) or by knowing the recipe already. */
    public static void unlockedByHavingABrick(GameTestHelper helper) {
        AdvancementHolder advancement = helper.getLevel().getServer().getAdvancements().get(Constants.id("recipes/redstone/" + TestUtils.HOPPER));
        helper.assertTrue(advancement != null, "the recipe advancement is missing");
        helper.assertTrue(advancement.value().rewards().recipes().contains(RECIPE), "the advancement does not unlock the recipe");
        var hasBrick = advancement.value().criteria().get("has_brick");
        helper.assertTrue(hasBrick != null && hasBrick.triggerInstance() instanceof InventoryChangeTrigger.TriggerInstance, "no has_brick criterion");
        var items = ((InventoryChangeTrigger.TriggerInstance) hasBrick.triggerInstance()).items();
        helper.assertTrue(items.size() == 1 && items.getFirst().test(new ItemStack(Items.BRICK))
                && !items.getFirst().test(new ItemStack(Items.NETHER_BRICK)), "has_brick does not check for bricks");
        var hasTheRecipe = advancement.value().criteria().get("has_the_recipe");
        var recipe = helper.getLevel().recipeAccess().byKey(RECIPE);
        helper.assertTrue(recipe.isPresent(), "the recipe is missing");
        helper.assertTrue(hasTheRecipe != null && hasTheRecipe.triggerInstance() instanceof RecipeUnlockedTrigger.TriggerInstance unlocked
                && unlocked.matches(recipe.get()), "has_the_recipe does not check for the recipe");
        var requirements = advancement.value().requirements();
        helper.assertTrue(requirements.test("has_brick"::equals), "not completed by has_brick alone: " + requirements);
        helper.assertTrue(requirements.test("has_the_recipe"::equals), "not completed by has_the_recipe alone: " + requirements);
        helper.assertFalse(requirements.test(criterion -> false), "completed without any criterion: " + requirements);
        helper.succeed();
    }

}
