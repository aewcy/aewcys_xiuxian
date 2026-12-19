package com.aewcys.alchemy.block;

import com.aewcys.alchemy.AewcysAlchemyMod;
import com.aewcys.alchemy.block.entity.BillboardFlowerBlockEntity;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Sunflower-style spirit herb block:
 * - Static crossed pixel-art stem & leaves baked into the block model (fast & shaded).
 * - Crisp pixel-art flower head rendered by {@link com.aewcys.alchemy.client.BillboardFlowerRenderer}
 *   that smoothly rotates horizontally to face the player's camera with an upward sunflower tilt.
 */
public class BillboardFlowerBlock extends SpiritHerbBlock implements EntityBlock {
    private final String herbId;
    private final ResourceLocation headTexture;
    private final ResourceLocation centuryHeadTexture;
    private final float headYStage0;
    private final float headYStage1;
    private final float headYStage2;
    private final float scaleStage0;
    private final float scaleStage1;
    private final float scaleStage2;
    private final float tiltDegrees;

    public BillboardFlowerBlock(
            Properties properties,
            SpiritHerbSpec spec,
            String herbId,
            float headYStage0,
            float headYStage1,
            float headYStage2,
            float scaleStage0,
            float scaleStage1,
            float scaleStage2,
            float tiltDegrees
    ) {
        super(properties, spec);
        this.herbId = herbId;
        this.headTexture = ResourceLocation.fromNamespaceAndPath(
                AewcysAlchemyMod.MODID, "textures/entity/flower/" + herbId + "_head.png");
        this.centuryHeadTexture = ResourceLocation.fromNamespaceAndPath(
                AewcysAlchemyMod.MODID, "textures/entity/flower/" + herbId + "_head_century.png");
        this.headYStage0 = headYStage0;
        this.headYStage1 = headYStage1;
        this.headYStage2 = headYStage2;
        this.scaleStage0 = scaleStage0;
        this.scaleStage1 = scaleStage1;
        this.scaleStage2 = scaleStage2;
        this.tiltDegrees = tiltDegrees;
    }

    @Override
    protected MapCodec<? extends BushBlock> codec() {
        return simpleCodec(props -> new BillboardFlowerBlock(
                props, this.spec, this.herbId,
                this.headYStage0, this.headYStage1, this.headYStage2,
                this.scaleStage0, this.scaleStage1, this.scaleStage2, this.tiltDegrees));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BillboardFlowerBlockEntity(pos, state);
    }

    public ResourceLocation getHeadTexture(boolean century) {
        return century ? centuryHeadTexture : headTexture;
    }

    public ResourceLocation getHeadTexture(BlockState state, boolean century) {
        return getHeadTexture(century);
    }

    public float getHeadY(int age) {
        if (age <= 0) {
            return headYStage0;
        }
        return age >= MAX_AGE ? headYStage2 : headYStage1;
    }

    public float getHeadScale(int age) {
        if (age <= 0) {
            return scaleStage0;
        }
        return age >= MAX_AGE ? scaleStage2 : scaleStage1;
    }

    public float getHeadScale(BlockState state, int age) {
        return getHeadScale(age);
    }

    public float getTiltDegrees() {
        return tiltDegrees;
    }
}
