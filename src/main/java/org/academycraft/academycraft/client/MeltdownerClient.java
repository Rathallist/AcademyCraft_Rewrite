package org.academycraft.academycraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import org.academycraft.academycraft.sound.ModSounds;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * Client-only Meltdowner hooks. Only ever called from client-side branches of common entity code
 * ({@code level().isClientSide}), so this class never loads on a dedicated server.
 */
@EventBusSubscriber(modid = org.academycraft.academycraft.Academycraft.MODID, value = Dist.CLIENT)
public final class MeltdownerClient {

    private MeltdownerClient() {
    }

    /** Light Shield appeared: the original's {@code md.shield_loop} hum, following the caster, alive exactly as long as the shield. */
    public static void onShieldAppear(Entity shield, Entity owner) {
        Minecraft.getInstance().getSoundManager().play(new BoundLoop(shield, owner));
    }

    /**
     * Hard Electron Construct in first person: vanilla still draws the bare arm (the event is NOT cancelled); this adds
     * the glowing electron arm over it ({@link org.academycraft.academycraft.client.renderer.ConstructArmLayer#renderGlow}).
     * Never call PlayerRenderer.renderRightHand/LeftHand from here: they fire RenderArmEvent themselves (infinite
     * recursion -> StackOverflowError, crash 2026-11-18). The model is posed exactly like vanilla's renderHand does.
     */
    @SubscribeEvent
    public static void onRenderArm(net.neoforged.neoforge.client.event.RenderArmEvent event) {
        net.minecraft.client.player.AbstractClientPlayer player = event.getPlayer();
        if (event.getArm() != player.getMainArm()
                || !org.academycraft.academycraft.ability.vanilla.meltdowner.skill.HardElectronConstructSkill.armInUse(player)
                || !(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player)
                instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer renderer)) {
            return;
        }
        var model = renderer.getModel();
        model.attackTime = 0.0F;
        model.crouching = false;
        model.swimAmount = 0.0F;
        model.setupAnim(player, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        boolean right = event.getArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
        var arm = right ? model.rightArm : model.leftArm;
        arm.xRot = 0.0F;
        org.academycraft.academycraft.client.renderer.ConstructArmLayer.renderGlow(arm, event.getPoseStack(),
                event.getMultiBufferSource(), player.tickCount + player.getId());
    }

    /** A looping sound that follows {@code owner} and stops on its own once {@code anchor} is removed. */
    private static final class BoundLoop extends AbstractTickableSoundInstance {

        private final Entity anchor;
        private final Entity owner;

        BoundLoop(Entity anchor, Entity owner) {
            super(ModSounds.MD_SHIELD_LOOP.get(), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.anchor = anchor;
            this.owner = owner;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.5f;
            this.x = owner.getX();
            this.y = owner.getY();
            this.z = owner.getZ();
        }

        @Override
        public void tick() {
            if (anchor.isRemoved() || !owner.isAlive()) {
                stop();
                return;
            }
            this.x = owner.getX();
            this.y = owner.getY();
            this.z = owner.getZ();
        }
    }
}
