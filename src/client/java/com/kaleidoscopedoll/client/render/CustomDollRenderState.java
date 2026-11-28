package com.kaleidoscopedoll.client.render;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.core.Direction;

public class CustomDollRenderState extends BlockEntityRenderState {
    public String modelId = "";
    public Direction facing = Direction.NORTH;
}
