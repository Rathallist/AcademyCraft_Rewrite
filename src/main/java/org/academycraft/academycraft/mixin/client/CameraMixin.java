package org.academycraft.academycraft.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.ability.WallGravityFrame;
import org.academycraft.academycraft.client.WallGravityController;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Magnetic Movement camera (ability.WallGravityFrame):
 * <ul>
 *   <li>ROTATION: the eased gravity frame (WallGravityController.viewFrame) is multiplied straight into the camera's
 *   quaternion and direction vectors. Going through yaw/pitch/roll angles failed at gimbal lock -- which on a wall is
 *   the normal case (looking ahead while climbing = looking straight up in world terms): the view came out twisted
 *   90 degrees around the look direction.</li>
 *   <li>POSITION: the ROTATED eye (out from the wall / down from the ceiling); third person keeps vanilla's zoom
 *   offset, turned by the same frame and re-based on the rotated eye.</li>
 * </ul>
 */
@Mixin(Camera.class)
public abstract class CameraMixin {

    @Shadow
    private float eyeHeight;
    @Shadow
    private float eyeHeightOld;
    @Shadow
    @Final
    private Quaternionf rotation;
    @Shadow
    @Final
    private Vector3f forwards;
    @Shadow
    @Final
    private Vector3f up;
    @Shadow
    @Final
    private Vector3f left;

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    public abstract Vec3 getPosition();

    @Inject(method = "setup", at = @At("TAIL"))
    private void academycraft$wallGravityCamera(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick,
                                                CallbackInfo ci) {
        if (entity == null) {
            return;
        }
        Quaternionf frame = WallGravityController.viewFrame();
        boolean turned = frame.angle() > 1.0E-4f;
        Direction face = WallGravityFrame.face(entity);
        if (!turned && face == null) {
            return;
        }
        Vec3 vanillaEye = new Vec3(Mth.lerp(partialTick, entity.xo, entity.getX()),
                Mth.lerp(partialTick, entity.yo, entity.getY()) + Mth.lerp(partialTick, eyeHeightOld, eyeHeight),
                Mth.lerp(partialTick, entity.zo, entity.getZ()));
        Vec3 offset = getPosition().subtract(vanillaEye); // third-person zoom (zero in first person)
        if (turned) {
            rotation.premul(frame);
            forwards.set(0, 0, -1).rotate(rotation);
            up.set(0, 1, 0).rotate(rotation);
            left.set(-1, 0, 0).rotate(rotation);
            Vector3f o = new Vector3f((float) offset.x, (float) offset.y, (float) offset.z).rotate(frame);
            offset = new Vec3(o.x, o.y, o.z);
        }
        Vec3 eye = face != null ? entity.getEyePosition(partialTick) : vanillaEye;
        Vec3 p = detached ? eye.add(offset) : eye;
        setPosition(p.x, p.y, p.z);
    }

    @Shadow
    private boolean detached;

    /**
     * Teleporter Asport camera remote view (client.AsportClient): the view sits at the linked camera's lens (rotation
     * stays the player's, so the mouse aims from there) and counts as detached, so your own body is drawn and your
     * first-person hand isn't. Runs after the wall-gravity hook (declared later).
     */
    @Inject(method = "setup", at = @At("TAIL"))
    private void academycraft$asportCameraView(BlockGetter level, Entity entity, boolean detachedArg, boolean mirrored, float partialTick,
                                              CallbackInfo ci) {
        Vec3 view = org.academycraft.academycraft.client.AsportClient.viewPos(partialTick);
        if (view != null) {
            setPosition(view.x, view.y, view.z);
            this.detached = true;
        }
    }
}
