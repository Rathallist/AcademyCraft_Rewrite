package org.academycraft.academycraft.item;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.vanilla.teleporter.Teleporter;
import org.academycraft.academycraft.city.CityCrimes;
import org.academycraft.academycraft.contract.CameraService;
import org.academycraft.academycraft.entity.robot.SecurityCameraEntity;

/**
 * Camera Hacking Tool (user 2026-12-01; sold only on the Dark Side GROUP market): HOLD right-click on a camera that
 * isn't yours for 3 s (keep looking at it, within 6 blocks) to link it to your Data Terminal's Cameras app. A
 * Data-Wiped camera can't be hacked until it recovers. If another camera or a guard sees the hack, it's a (minor)
 * crime. 32 uses.
 */
public class CameraHackingToolItem extends Item {

    public static final int HACK_TICKS = 60, SEVERITY = 3;
    private static final double REACH = 6;
    /** Camera each player is hacking (entity id), server side. */
    private static final Map<UUID, Integer> TARGET = new ConcurrentHashMap<>();

    public CameraHackingToolItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!(target instanceof SecurityCameraEntity cam)) {
            return InteractionResult.PASS;
        }
        if (player.getUUID().equals(cam.getOwner())) {
            return InteractionResult.PASS; // your own camera: just right-click it
        }
        if (player instanceof ServerPlayer sp) {
            if (cam.isWiped()) {
                sp.displayClientMessage(Component.translatable("camera.academycraft.hack.scrambled").withStyle(ChatFormatting.RED), true);
                return InteractionResult.FAIL;
            }
            if (sp.getData(ModAttachments.CAMERA_LINK_DATA).has(cam.getUUID())) {
                sp.displayClientMessage(Component.translatable("camera.academycraft.hack.already").withStyle(ChatFormatting.GRAY), true);
                return InteractionResult.FAIL;
            }
            TARGET.put(sp.getUUID(), cam.getId());
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return HACK_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.SPYGLASS;
    }

    private static SecurityCameraEntity target(ServerPlayer player) {
        Integer id = TARGET.get(player.getUUID());
        Entity e = id == null ? null : player.level().getEntity(id);
        return e instanceof SecurityCameraEntity cam && cam.isAlive() ? cam : null;
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        SecurityCameraEntity cam = target(player);
        Entity looked = Teleporter.lookEntity(player, REACH, e -> e instanceof SecurityCameraEntity);
        if (cam == null || looked != cam || cam.isWiped()) {
            TARGET.remove(player.getUUID());
            player.releaseUsingItem();
            player.displayClientMessage(Component.translatable("camera.academycraft.hack.interrupted").withStyle(ChatFormatting.RED), true);
            return;
        }
        int done = HACK_TICKS - remaining;
        if (done % 10 == 0) {
            player.displayClientMessage(Component.translatable("camera.academycraft.hack.progress", done * 100 / HACK_TICKS)
                    .withStyle(ChatFormatting.DARK_PURPLE), true);
            level.playSound(null, cam.getX(), cam.getY(), cam.getZ(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.2f, 1.8f);
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof ServerPlayer player) {
            SecurityCameraEntity cam = target(player);
            TARGET.remove(player.getUUID());
            if (cam != null && !cam.isWiped()) {
                CameraService.link(player, cam, true);
                // Another camera / a guard seeing it is a crime (the hacked camera itself is the "victim": it doesn't count).
                CityCrimes.report(player, CityCrimes.Crime.HACK_CAMERA, cam.blockPosition(), SEVERITY, cam, true);
                stack.hurtAndBreak(1, player, player.getUsedItemHand() == InteractionHand.OFF_HAND ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND);
            }
        }
        return stack;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (entity instanceof ServerPlayer player) {
            TARGET.remove(player.getUUID());
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.academycraft.camera_hacking_tool.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
