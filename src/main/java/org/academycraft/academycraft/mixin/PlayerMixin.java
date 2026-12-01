package org.academycraft.academycraft.mixin;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.academycraft.academycraft.ability.WallGravityFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Magnetic Movement: vanilla picks the player's pose by testing whether that pose's UPRIGHT box fits at the position.
 * On a wall the feet anchor sits on the wall face, so the upright box never fits and the player was forced into the
 * crawling (swimming) pose -- tiny box, eye 0.4 off the wall (user 2026-11-15: "camera in the wall", "swimming pose
 * upside down"). Test the ROTATED box instead while walking on a surface.
 */
@Mixin(Player.class)
public abstract class PlayerMixin {

    @Inject(method = "canPlayerFitWithinBlocksAndEntitiesWhen", at = @At("HEAD"), cancellable = true)
    private void academycraft$wallGravityPoseFit(Pose pose, CallbackInfoReturnable<Boolean> cir) {
        Player self = (Player) (Object) this;
        Direction face = WallGravityFrame.face(self);
        if (face != null) {
            cir.setReturnValue(self.level().noCollision(self,
                    WallGravityFrame.box(self.getDimensions(pose), face, self.position()).deflate(1.0E-7)));
        }
    }
}
