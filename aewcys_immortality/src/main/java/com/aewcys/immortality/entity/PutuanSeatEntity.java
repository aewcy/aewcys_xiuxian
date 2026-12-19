package com.aewcys.immortality.entity;

import com.aewcys.immortality.registry.AewcysImmortalityRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Lightweight invisible seat entity anchored to a Putuan block so cultivators sit flush on the cushion.
 */
public class PutuanSeatEntity extends Entity {
    public PutuanSeatEntity(EntityType<? extends PutuanSeatEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setInvisible(true);
        this.setInvulnerable(true);
    }

    public PutuanSeatEntity(EntityType<? extends PutuanSeatEntity> type, Level level, BlockPos pos, float yRot) {
        this(type, level);
        this.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        this.setYRot(yRot);
        this.yRotO = yRot;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide()) {
            BlockPos cushionPos = BlockPos.containing(this.getX(), this.getY() + 0.1, this.getZ());
            boolean hasValidBlock = this.level().getBlockState(cushionPos).is(AewcysImmortalityRegistries.PUTUAN_BLOCK.get());
            boolean orphan = this.getPassengers().isEmpty() && this.tickCount > 1;
            if (!hasValidBlock || orphan) {
                this.ejectPassengers();
                this.discard();
            }
        }
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (!this.level().isClientSide() && this.getPassengers().isEmpty()) {
            this.discard();
        }
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity entity, EntityDimensions dimensions, float partialTick) {
        // Player VEHICLE attachment is 0.60 below feet; 0.06 anchors seated thighs flush onto the 0.08-tall cushion.
        return new Vec3(0.0, 0.06, 0.0);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        return new Vec3(this.getX(), Math.floor(this.getY()) + 0.10, this.getZ());
    }

    @Override
    public boolean dismountsUnderwater() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return false;
    }
}
