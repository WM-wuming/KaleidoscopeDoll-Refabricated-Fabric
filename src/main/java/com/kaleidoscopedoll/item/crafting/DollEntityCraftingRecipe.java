package com.kaleidoscopedoll.item.crafting;

import com.kaleidoscopedoll.init.ModRecipes;
import com.kaleidoscopedoll.item.CustomDollItem;
import com.kaleidoscopedoll.item.DollEntityItem;
import com.kaleidoscopedoll.item.DollItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.apache.commons.lang3.StringUtils;

public class DollEntityCraftingRecipe extends CustomRecipe {
    public DollEntityCraftingRecipe() {
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        boolean hasDollItem = false;
        boolean hasSlimeBall = false;
        int itemCount = 0;

        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (!stack.isEmpty()) {
                itemCount++;
                if (isDoll(stack)) {
                    hasDollItem = true;
                } else if (stack.is(Items.SLIME_BALL)) {
                    hasSlimeBall = true;
                } else {
                    return false;
                }
            }
        }

        return itemCount == 2 && hasDollItem && hasSlimeBall;
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (isDoll(stack)) return deployableDoll(stack);
        }
        return ItemStack.EMPTY;
    }

    private static boolean isDoll(ItemStack stack) {
        return stack.getItem() instanceof DollItem
                || (stack.getItem() instanceof CustomDollItem
                && StringUtils.isNotBlank(CustomDollItem.getModelId(stack)));
    }

    private static ItemStack deployableDoll(ItemStack stack) {
        if (stack.getItem() instanceof DollItem dollItem) {
            return DollEntityItem.createItemWithBlockState(dollItem.getBlock().defaultBlockState());
        }
        return DollEntityItem.createItemWithCustomDollId(CustomDollItem.getModelId(stack));
    }

    @Override
    public RecipeSerializer<? extends CustomRecipe> getSerializer() {
        return ModRecipes.DOLL_ENTITY_CRAFTING;
    }
}
