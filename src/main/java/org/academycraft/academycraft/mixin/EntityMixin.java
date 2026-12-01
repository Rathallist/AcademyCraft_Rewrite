package org.academycraft.academycraft.mixin;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.ability.WallGravityFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Magnetic Movement: rotated hitbox + eye for a player walking on a wall / ceiling (ability.WallGravityFrame). */
@Mixin(Entity.class)
public abstract class EntityMixin {

    @Inject(method = "makeBoundingBox", at = @At("HEAD"), cancellable = true)
    private void academycraft$wallGravityBox(CallbackInfoReturnable<AABB> cir) {
        Entity self = (Entity) (Object) this;
        Direction face = WallGravityFrame.face(self);
        if (face != null) {
            cir.setReturnValue(WallGravityFrame.box(self, face, self.position()));
        }
    }

    /** Look direction inside the gravity frame (aiming, block picking, attacks follow the rotated view). */
    @Inject(method = "calculateViewVector", at = @At("RETURN"), cancellable = true)
    private void academycraft$wallGravityLook(float xRot, float yRot, CallbackInfoReturnable<Vec3> cir) {
        Direction face = WallGravityFrame.face((Entity) (Object) this);
        if (face != null) {
            cir.setReturnValue(WallGravityFrame.toWorld(face, cir.getReturnValue()));
        }
    }

    @Inject(method = "getEyePosition()Lnet/minecraft/world/phys/Vec3;", at = @At("HEAD"), cancellable = true)
    private void academycraft$wallGravityEye(CallbackInfoReturnable<Vec3> cir) {
        Entity self = (Entity) (Object) this;
        Direction face = WallGravityFrame.face(self);
        if (face != null) {
            cir.setReturnValue(WallGravityFrame.eye(self, face, self.position()));
        }
    }

    @Inject(method = "getEyePosition(F)Lnet/minecraft/world/phys/Vec3;", at = @At("HEAD"), cancellable = true)
    private void academycraft$wallGravityEyePartial(float partialTick, CallbackInfoReturnable<Vec3> cir) {
        Entity self = (Entity) (Object) this;
        Direction face = WallGravityFrame.face(self);
        if (face != null) {
            Vec3 pos = new Vec3(Mth.lerp(partialTick, self.xo, self.getX()), Mth.lerp(partialTick, self.yo, self.getY()),
                    Mth.lerp(partialTick, self.zo, self.getZ()));
            cir.setReturnValue(WallGravityFrame.eye(self, face, pos));
        }
    }
}
