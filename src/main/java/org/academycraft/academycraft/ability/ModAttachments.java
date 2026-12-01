package org.academycraft.academycraft.ability;

import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.ability.data.PresetData;
import org.academycraft.academycraft.ability.data.WallGravityData;

/**
 * Data attachments used by the ability framework. Replaces the original's
 * {@code cn.lambdalib2.datapart.DataPart}/{@code EntityData} system, which has no modern
 * equivalent.
 */
public final class ModAttachments {

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Academycraft.MODID);

    // Vector Manipulation analysis + toggles -- persisted, synced, kept on death like ABILITY_DATA (and reset with it).
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<org.academycraft.academycraft.ability.vanilla.vecmanip.VecManipData>> VECMANIP_DATA =
            ATTACHMENT_TYPES.register("vecmanip_data", () -> AttachmentType.builder(org.academycraft.academycraft.ability.vanilla.vecmanip.VecManipData::new)
                    .serialize(org.academycraft.academycraft.ability.vanilla.vecmanip.VecManipData.CODEC)
                    .sync(org.academycraft.academycraft.ability.vanilla.vecmanip.VecManipData.STREAM_CODEC)
                    .copyOnDeath()
                    .build());

    // Meltdowner Hard Electron Construct: is the electron arm out? Synced (own client: mining speed / harvest checks;
    // others: the glowing arm), never saved, dropped on death -- the arm is a temporary state.
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> CONSTRUCT_ARM =
            ATTACHMENT_TYPES.register("construct_arm", () -> AttachmentType.builder(() -> Boolean.FALSE)
                    .sync(net.minecraft.network.codec.ByteBufCodecs.BOOL)
                    .build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<AbilityData>> ABILITY_DATA =
            ATTACHMENT_TYPES.register("ability_data", () -> AttachmentType.builder(AbilityData::new)
                    .serialize(AbilityData.CODEC)
                    .sync(AbilityData.STREAM_CODEC)
                    .copyOnDeath() // Kept on death unless /gamerule academycraftResetAbilitiesOnDeath (see AbilityDeathRules).
                    .build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<PresetData>> PRESET_DATA =
            ATTACHMENT_TYPES.register("preset_data", () -> AttachmentType.builder(PresetData::new)
                    .serialize(PresetData.CODEC)
                    .sync(PresetData.STREAM_CODEC)
                    .copyOnDeath() // Kept on death unless /gamerule academycraftResetAbilitiesOnDeath (see AbilityDeathRules).
                    .build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<CpData>> CP_DATA =
            ATTACHMENT_TYPES.register("cp_data", () -> AttachmentType.builder(CpData::new)
                    .serialize(CpData.CODEC)
                    .sync(CpData.STREAM_CODEC)
                    .build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<WallGravityData>> WALL_GRAVITY_DATA =
            ATTACHMENT_TYPES.register("wall_gravity_data", () -> AttachmentType.builder(WallGravityData::new)
                    .serialize(WallGravityData.CODEC)
                    .sync(WallGravityData.STREAM_CODEC)
                    .build());

    // Brain Modding module selection -- persisted, synced (client FOV/awareness + tuning screen), kept on death.
    /** Installed body implants (Phase 5c): kept on death. */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<org.academycraft.academycraft.implant.ImplantData>> IMPLANT_DATA =
            ATTACHMENT_TYPES.register("implant_data", () -> AttachmentType.builder(() -> new org.academycraft.academycraft.implant.ImplantData())
                    .serialize(org.academycraft.academycraft.implant.ImplantData.CODEC)
                    .sync(org.academycraft.academycraft.implant.ImplantData.STREAM_CODEC)
                    .copyOnDeath()
                    .build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<org.academycraft.academycraft.ability.data.BrainModData>> BRAIN_MOD_DATA =
            ATTACHMENT_TYPES.register("brain_mod_data", () -> AttachmentType.builder(() -> new org.academycraft.academycraft.ability.data.BrainModData())
                    .serialize(org.academycraft.academycraft.ability.data.BrainModData.CODEC)
                    .sync(org.academycraft.academycraft.ability.data.BrainModData.STREAM_CODEC)
                    .copyOnDeath()
                    .build());

    // Radio Noise possession stash (real body's inventory/position/health/CP while controlling a
    // clone) -- persisted, never synced; see ability.clone.PossessionManager.
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<org.academycraft.academycraft.ability.clone.PossessionData>> POSSESSION_DATA =
            ATTACHMENT_TYPES.register("possession_data", () -> AttachmentType.builder(org.academycraft.academycraft.ability.clone.PossessionData::new)
                    .serialize(org.academycraft.academycraft.ability.clone.PossessionData.CODEC)
                    .build());

    // Unlocked Fabricator schematics -- persisted, synced (the Fabricator screen explains locks), kept on death.
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<org.academycraft.academycraft.schematic.SchematicData>> SCHEMATIC_DATA =
            ATTACHMENT_TYPES.register("schematic_data", () -> AttachmentType.builder(org.academycraft.academycraft.schematic.SchematicData::new)
                    .serialize(org.academycraft.academycraft.schematic.SchematicData.CODEC)
                    .sync(org.academycraft.academycraft.schematic.SchematicData.STREAM_CODEC)
                    .copyOnDeath()
                    .build());

    // Academy City standing (Phase 3): global bad reputation -> alert code; per-city good reputation (Phase 4).
    // Persisted, synced (alert HUD), kept on death (dying doesn't clear a criminal record).
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<org.academycraft.academycraft.city.CityReputation>> CITY_REPUTATION =
            ATTACHMENT_TYPES.register("city_reputation", () -> AttachmentType.builder(org.academycraft.academycraft.city.CityReputation::new)
                    .serialize(org.academycraft.academycraft.city.CityReputation.CODEC)
                    .sync(org.academycraft.academycraft.city.CityReputation.STREAM_CODEC)
                    .copyOnDeath()
                    .build());

    // Contract app (Phase 4a): credits, linked cities, active missions. Persisted, synced, kept on death.
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<org.academycraft.academycraft.contract.ContractData>> CONTRACT_DATA =
            ATTACHMENT_TYPES.register("contract_data", () -> AttachmentType.builder(org.academycraft.academycraft.contract.ContractData::new)
                    .serialize(org.academycraft.academycraft.contract.ContractData.CODEC)
                    .sync(org.academycraft.academycraft.contract.ContractData.STREAM_CODEC)
                    .copyOnDeath()
                    .build());

    // Reformatory sentence (prison step): persisted, kept on death, imprisoned/remaining synced (HUD countdown).
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<org.academycraft.academycraft.city.PrisonData>> PRISON_DATA =
            ATTACHMENT_TYPES.register("prison_data", () -> AttachmentType.builder(org.academycraft.academycraft.city.PrisonData::new)
                    .serialize(org.academycraft.academycraft.city.PrisonData.CODEC)
                    .sync(org.academycraft.academycraft.city.PrisonData.STREAM_CODEC)
                    .copyOnDeath()
                    .build());

    // Phase 5: memberships (school/institute, Judgment/Anti-Skill) + Power Curriculum screening result.
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<org.academycraft.academycraft.contract.ShopData>> SHOP_DATA =
            ATTACHMENT_TYPES.register("shop_data", () -> AttachmentType.builder(org.academycraft.academycraft.contract.ShopData::new)
                    .serialize(org.academycraft.academycraft.contract.ShopData.CODEC)
                    .sync(org.academycraft.academycraft.contract.ShopData.STREAM_CODEC)
                    .copyOnDeath()
                    .build());

    /** Teleporter Asport: cameras the player can look through (filled by later tools / apps; dev command for now). */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<org.academycraft.academycraft.ability.vanilla.teleporter.CameraLinkData>> CAMERA_LINK_DATA =
            ATTACHMENT_TYPES.register("camera_link_data", () -> AttachmentType.builder(org.academycraft.academycraft.ability.vanilla.teleporter.CameraLinkData::new)
                    .serialize(org.academycraft.academycraft.ability.vanilla.teleporter.CameraLinkData.CODEC)
                    .copyOnDeath()
                    .build());

    /** Teleporter: Location Teleport's saved spots. */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<org.academycraft.academycraft.ability.vanilla.teleporter.LocTeleportData>> LOC_TELEPORT_DATA =
            ATTACHMENT_TYPES.register("loc_teleport_data", () -> AttachmentType.builder(org.academycraft.academycraft.ability.vanilla.teleporter.LocTeleportData::new)
                    .serialize(org.academycraft.academycraft.ability.vanilla.teleporter.LocTeleportData.CODEC)
                    .sync(org.academycraft.academycraft.ability.vanilla.teleporter.LocTeleportData.STREAM_CODEC)
                    .copyOnDeath()
                    .build());

    /** Academic ranks earned through school exams (theory courses). */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<org.academycraft.academycraft.contract.SchoolData>> SCHOOL_DATA =
            ATTACHMENT_TYPES.register("school_data", () -> AttachmentType.builder(org.academycraft.academycraft.contract.SchoolData::new)
                    .serialize(org.academycraft.academycraft.contract.SchoolData.CODEC)
                    .sync(org.academycraft.academycraft.contract.SchoolData.STREAM_CODEC)
                    .copyOnDeath()
                    .build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<org.academycraft.academycraft.contract.AffiliationData>> AFFILIATION_DATA =
            ATTACHMENT_TYPES.register("affiliation_data", () -> AttachmentType.builder(org.academycraft.academycraft.contract.AffiliationData::new)
                    .serialize(org.academycraft.academycraft.contract.AffiliationData.CODEC)
                    .sync(org.academycraft.academycraft.contract.AffiliationData.STREAM_CODEC)
                    .copyOnDeath()
                    .build());

    private ModAttachments() {
    }
}
