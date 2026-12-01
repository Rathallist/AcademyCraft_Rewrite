package org.academycraft.academycraft.mixin.client;

import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.ability.WallGravityFrame;
import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Magnetic Movement: the "head inside a block" overlay is decided around position + eye height STRAIGHT UP. On a
 * wall that point is inside the wall (user screenshot 2026-11-15: black screen everywhere except within 2 blocks of
 * the wall's top edge). Check around the ROTATED eye instead (same 8-point sampling as vanilla).
 */
@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererMixin {

    @Inject(method = "getOverlayBlock", at = @At("HEAD"), cancellable = true)
    private static void academycraft$wallGravityOverlay(Player player, CallbackInfoReturnable<Pair<BlockState, BlockPos>> cir) {
        Direction face = WallGravityFrame.face(player);
        if (face == null) {
            return;
        }
        Vec3 eye = player.getEyePosition();
        double r = player.getBbWidth() * 0.4;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 8; i++) {
            double dx = ((i & 1) - 0.5) * 2 * r, dy = (((i >> 1) & 1) - 0.5) * 0.1, dz = (((i >> 2) & 1) - 0.5) * 2 * r;
            pos.set(eye.x + dx, eye.y + dy, eye.z + dz);
            BlockState st = player.level().getBlockState(pos);
            if (st.getRenderShape() != RenderShape.INVISIBLE && st.isViewBlocking(player.level(), pos)) {
                cir.setReturnValue(Pair.of(st, pos.immutable()));
                return;
            }
        }
        cir.setReturnValue(null);
    }
}
