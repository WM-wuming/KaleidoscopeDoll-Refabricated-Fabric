package com.kaleidoscopedoll.mixin;

import com.kaleidoscopedoll.entity.WindChargeDollCarrier;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.hurtingprojectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.AbstractWindCharge;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 风弹玩偶：getItem 返回携带的玩偶物品堆，供客户端渲染成飞行玩偶
 */
@Mixin(AbstractWindCharge.class)
public abstract class AbstractWindChargeMixin extends AbstractHurtingProjectile implements WindChargeDollCarrier {
    // Register during class initialization, before Entity sizes its data builder.
    @Unique
    private static final EntityDataAccessor<ItemStack> kaleidoscopeDoll$DOLL_ITEM =
            SynchedEntityData.defineId(AbstractWindCharge.class, EntityDataSerializers.ITEM_STACK);

    protected AbstractWindChargeMixin(EntityType<? extends AbstractHurtingProjectile> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(kaleidoscopeDoll$DOLL_ITEM, ItemStack.EMPTY);
    }

    @Inject(method = "getItem", at = @At("HEAD"), cancellable = true)
    private void kaleidoscopeDoll$getDollItem(CallbackInfoReturnable<ItemStack> cir) {
        ItemStack doll = this.kaleidoscopeDoll$getDollItem();
        if (!doll.isEmpty()) {
            cir.setReturnValue(doll);
        }
    }

    @Override
    public void kaleidoscopeDoll$setDollItem(ItemStack stack) {
        this.getEntityData().set(kaleidoscopeDoll$DOLL_ITEM, stack);
    }

    @Override
    public ItemStack kaleidoscopeDoll$getDollItem() {
        return this.getEntityData().get(kaleidoscopeDoll$DOLL_ITEM);
    }
}
