package org.academycraft.academycraft.entity.npc;

import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.academycraft.academycraft.contract.Affiliation;
import org.academycraft.academycraft.contract.DeskService;

/**
 * A clerk behind a front desk (user request, Phase 5a feedback): talking to them opens a dialog
 * ({@link DeskService}). Roles: {@link Role#PROGRAM} -- school/institute reception: aptitude screening and the offer
 * to join that building's {@link #affiliation()}; {@link Role#INFO} -- the Endymion information desk: city info on
 * request. Stays behind the desk.
 */
public class DeskClerkEntity extends CityNpcEntity {

    /** Saved by name: append new roles. SURGEON = institute implant surgeon (Phase 5c, implant.SurgeryService). */
    /** BROKER (Dark Side, semi-ruin hideout): invulnerable to everything but /kill -- the only join point around. */
    public enum Role { PROGRAM, INFO, SHOP, SURGEON, BROKER }

    private static final String[] SKINS = {"researcher_0"};

    private Role role = Role.INFO;
    @Nullable
    private Affiliation affiliation;

    public DeskClerkEntity(EntityType<? extends DeskClerkEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 0.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    public Role role() {
        return role;
    }

    @Nullable
    public Affiliation affiliation() {
        return affiliation;
    }

    public void setup(Role role, @Nullable Affiliation affiliation) {
        this.role = role;
        this.affiliation = affiliation;
    }

    @Override
    protected String[] skins() {
        return SKINS;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8f, 1f));
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!level().isClientSide && player instanceof ServerPlayer sp) {
            if (role == Role.SHOP) {
                org.academycraft.academycraft.contract.ShopService.openClerk(sp, this);
            } else {
                DeskService.open(sp, this);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (role == Role.BROKER && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false; // stray mech slams / players can't remove the hideout's broker
        }
        return super.hurt(source, amount);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("DeskRole", role.name());
        if (affiliation != null) {
            tag.putString("DeskAffiliation", affiliation.name());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        try {
            role = Role.valueOf(tag.getString("DeskRole"));
        } catch (IllegalArgumentException e) {
            role = Role.INFO;
        }
        try {
            affiliation = tag.contains("DeskAffiliation") ? Affiliation.valueOf(tag.getString("DeskAffiliation")) : null;
        } catch (IllegalArgumentException e) {
            affiliation = null;
        }
    }
}
