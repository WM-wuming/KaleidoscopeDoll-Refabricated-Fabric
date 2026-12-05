package com.kaleidoscopedoll.item;

import com.kaleidoscopedoll.init.DollSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.function.Consumer;

public class DollItem extends BlockItem {
    private final String langKey;

    public DollItem(Block block, String langKey, Item.Properties properties) {
        super(block, properties);
        this.langKey = "tooltip.kaleidoscope_doll.doll." + langKey;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level instanceof ServerLevel serverLevel) {
            SoundEvent sound = DollSounds.getDollSound(BuiltInRegistries.BLOCK.getKey(getBlock()).getPath());
            float pitch = 0.75F + serverLevel.getRandom().nextFloat() * 0.5F;
            serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 1.0F, pitch);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable("block.kaleidoscope_doll.doll");
    }

    /**
     * 玩偶介绍的语言键（tooltip.kaleidoscope_doll.doll.xxx），
     * 供实体玩偶物品复用显示同一行介绍
     */
    public String tooltipKey() {
        return this.langKey;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> list, TooltipFlag flag) {
        list.accept(Component.translatable(this.langKey).withStyle(ChatFormatting.DARK_GRAY));
    }
}
