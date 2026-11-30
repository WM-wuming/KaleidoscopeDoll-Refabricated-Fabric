package com.kaleidoscopedoll.entity;

import net.minecraft.world.item.ItemStack;

/**
 * 风弹玩偶：风弹实体携带的玩偶物品堆（同步到客户端，用于渲染成飞行玩偶）
 */
public interface WindChargeDollCarrier {
    void kaleidoscopeDoll$setDollItem(ItemStack stack);

    ItemStack kaleidoscopeDoll$getDollItem();
}
