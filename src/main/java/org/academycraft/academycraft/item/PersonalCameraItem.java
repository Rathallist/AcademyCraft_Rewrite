package org.academycraft.academycraft.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import org.academycraft.academycraft.entity.ModEntityTypes;
import org.academycraft.academycraft.entity.robot.SecurityCameraEntity;

/**
 * Personal Camera (user 2026-12-01): your own surveillance camera -- made at the Fabricator (schematic) or bought at
 * the Robotics Lab shop. Use it on the SIDE of a block to mount it there (same model as city cameras); it's yours: it
 * never reports crimes. Right-click it to link it to your Data Terminal (Cameras app); sneak + right-click to take it
 * back.
 */
public class PersonalCameraItem extends Item {

    public PersonalCameraItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Direction face = ctx.getClickedFace();
        if (!face.getAxis().isHorizontal()) {
            return InteractionResult.FAIL;
        }
        BlockPos cell = ctx.getClickedPos().relative(face);
        if (!ctx.getLevel().getBlockState(cell).canBeReplaced()) {
            return InteractionResult.FAIL;
        }
        if (ctx.getLevel() instanceof ServerLevel level && ctx.getPlayer() != null) {
            SecurityCameraEntity cam = ModEntityTypes.SECURITY_CAMERA.get().create(level);
            if (cam == null) {
                return InteractionResult.FAIL;
            }
            cam.moveTo(cell.getX() + 0.5, cell.getY() + SecurityCameraEntity.MOUNT_HEIGHT, cell.getZ() + 0.5, 0, 0);
            cam.finalizeSpawn(level, level.getCurrentDifficultyAt(cell), MobSpawnType.MOB_SUMMONED, null);
            cam.mount(face.getOpposite());
            cam.setOwner(ctx.getPlayer().getUUID());
            level.addFreshEntity(cam);
            if (!ctx.getPlayer().getAbilities().instabuild) {
                ctx.getItemInHand().shrink(1);
            }
        }
        return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.academycraft.personal_camera.tooltip").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
