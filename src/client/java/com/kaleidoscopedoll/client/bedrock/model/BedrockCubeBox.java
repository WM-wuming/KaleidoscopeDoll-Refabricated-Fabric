package com.kaleidoscopedoll.client.bedrock.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public class BedrockCubeBox implements BedrockCube {
    protected static final Vector3f[] VERTICES = new Vector3f[8];
    protected static final Vector3f EDGE_X = new Vector3f();
    protected static final Vector3f EDGE_Y = new Vector3f();
    protected static final Vector3f EDGE_Z = new Vector3f();
    protected static final int[][] UV_ORDER_NO_MIRROR = new int[][]{
            {1, 2, 6, 7},
            {2, 3, 7, 6},
            {1, 2, 7, 8},
            {4, 5, 7, 8},
            {0, 1, 7, 8},
            {2, 4, 7, 8},
    };
    protected static final int[][] UV_ORDER_MIRRORED = new int[][]{
            {2, 1, 6, 7},
            {3, 2, 7, 6},
            {2, 1, 7, 8},
            {5, 4, 7, 8},
            {4, 2, 7, 8},
            {1, 0, 7, 8},
    };
    protected final float width;
    protected final float height;
    protected final float depth;
    protected final float x;
    protected final float y;
    protected final float z;
    private final float[][] faces = new float[NUM_CUBE_FACES][];

    static {
        for (int i = 0; i < VERTICES.length; i++) {
            VERTICES[i] = new Vector3f();
        }
    }

    public BedrockCubeBox(float texOffX, float texOffY, float x, float y, float z, float width, float height, float depth, float delta, boolean mirror, float texWidth, float texHeight) {
        this.x = (x - delta) / 16.0f;
        this.y = (y - delta) / 16.0f;
        this.z = (z - delta) / 16.0f;
        this.width = (width + delta * 2) / 16.0f;
        this.height = (height + delta * 2) / 16.0f;
        this.depth = (depth + delta * 2) / 16.0f;

        float dx = Mth.floor(width);
        float dy = Mth.floor(height);
        float dz = Mth.floor(depth);

        float scaleU = 1.0f / texWidth;
        float scaleV = 1.0f / texHeight;

        float[] uvs = {
                scaleU * texOffX, scaleU * (texOffX + dz), scaleU * (texOffX + dz + dx),
                scaleU * (texOffX + dz + dx + dx), scaleU * (texOffX + dz + dx + dz),
                scaleU * (texOffX + dz + dx + dz + dx), scaleV * texOffY,
                scaleV * (texOffY + dz), scaleV * (texOffY + dz + dy)
        };
        int[][] order = mirror ? UV_ORDER_MIRRORED : UV_ORDER_NO_MIRROR;
        for (int i = 0; i < NUM_CUBE_FACES; i++) {
            float left = uvs[order[i][0]], right = uvs[order[i][1]];
            float top = uvs[order[i][2]], bottom = uvs[order[i][3]];
            faces[i] = new float[]{right, top, left, top, left, bottom, right, bottom};
        }
    }

    protected void prepareVertices(Matrix4f pose) {
        EDGE_X.set(pose.m00(), pose.m01(), pose.m02()).mul(width);
        EDGE_Y.set(pose.m10(), pose.m11(), pose.m12()).mul(height);
        EDGE_Z.set(pose.m20(), pose.m21(), pose.m22()).mul(depth);
        VERTICES[VERTEX_X1_Y1_Z1].set(x, y, z).mulPosition(pose);
        VERTICES[VERTEX_X1_Y1_Z1].add(EDGE_X, VERTICES[VERTEX_X2_Y1_Z1]);
        VERTICES[VERTEX_X2_Y1_Z1].add(EDGE_Y, VERTICES[VERTEX_X2_Y2_Z1]);
        VERTICES[VERTEX_X1_Y1_Z1].add(EDGE_Y, VERTICES[VERTEX_X1_Y2_Z1]);
        VERTICES[VERTEX_X1_Y1_Z1].add(EDGE_Z, VERTICES[VERTEX_X1_Y1_Z2]);
        VERTICES[VERTEX_X2_Y1_Z1].add(EDGE_Z, VERTICES[VERTEX_X2_Y1_Z2]);
        VERTICES[VERTEX_X2_Y2_Z1].add(EDGE_Z, VERTICES[VERTEX_X2_Y2_Z2]);
        VERTICES[VERTEX_X1_Y2_Z1].add(EDGE_Z, VERTICES[VERTEX_X1_Y2_Z2]);
    }

    @Override
    public void compile(PoseStack.Pose pose, Vector3f[] normals, VertexConsumer consumer, int lightmap, int overlay, float r, float g, float b, float a) {
        Matrix4f matrix4f = pose.pose();
        prepareVertices(matrix4f);

        for (int i = 0; i < NUM_CUBE_FACES; i++) {
            BedrockCube.emitFace(consumer, VERTICES, i, normals[i], faces[i], lightmap, overlay, r, g, b, a);
        }
    }
}
