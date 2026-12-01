package org.academycraft.academycraft.mixin.client;

import net.minecraft.client.player.LocalPlayer;
import org.academycraft.academycraft.ability.WallGravityFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Magnetic Movement: vanilla pushes the local player out of blocks by probing points around its feet position as if
 * it stood upright. On a wall the feet anchor sits ON the wall face, so those points are inside the wall and the
 * player was shoved 0.1 block off it every tick -> contact lost -> dropped after the time-to-live (user log
 * 2026-11-15: box minX -6.0 -> -5.9 one tick after every attach). The rotated hitbox already keeps the body out of
 * blocks, so skip the push while walking on a surface.
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {

    @Inject(method = "moveTowardsClosestSpace", at = @At("HEAD"), cancellable = true)
    private void academycraft$noPushOutOnWalls(double x, double z, CallbackInfo ci) {
        if (WallGravityFrame.face((LocalPlayer) (Object) this) != null) {
            ci.cancel();
        }
    }
}
