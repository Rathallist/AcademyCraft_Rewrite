package org.academycraft.academycraft.contract;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import javax.annotation.Nullable;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * A player's memberships: one PRIMARY (school or institute), one LAW (Judgment / Anti-Skill), one DARK SIDE group
 * (ITEM / SCHOOL / GROUP -- exclusive with LAW), the Power Curriculum screening result (the ability category the
 * Screening Device found -- development then grants exactly that) and the Dark Side initiation job state.
 * Persisted, synced (Contract app), kept on death.
 */
public final class AffiliationData {

    public static final Codec<AffiliationData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("primary", "").forGetter(d -> d.primary == null ? "" : d.primary.name()),
            Codec.STRING.optionalFieldOf("law", "").forGetter(d -> d.law == null ? "" : d.law.name()),
            Codec.STRING.optionalFieldOf("screened", "").forGetter(d -> d.screened == null ? "" : d.screened.toString()),
            Codec.BOOL.optionalFieldOf("armband_issued", false).forGetter(d -> d.armbandIssued),
            Codec.STRING.optionalFieldOf("dark", "").forGetter(d -> d.dark == null ? "" : d.dark.name()),
            Codec.STRING.optionalFieldOf("initiation", "").forGetter(d -> d.initiation == null ? "" : d.initiation.name()),
            Codec.INT.optionalFieldOf("initiation_progress", 0).forGetter(d -> d.initiationProgress),
            Codec.BOOL.optionalFieldOf("dark_invited", false).forGetter(d -> d.invited),
            Codec.STRING.optionalFieldOf("aptitude", "").forGetter(d -> d.aptitude == null ? "" : d.aptitude.toString())
    ).apply(i, (p, l, s, a, dk, in, ip, inv, apt) -> {
        AffiliationData d = new AffiliationData();
        d.aptitude = apt.isEmpty() ? null : ResourceLocation.tryParse(apt);
        d.armbandIssued = a;
        d.primary = parse(p);
        d.law = parse(l);
        d.dark = parse(dk);
        // Legacy (before the dark slot, 2026-11-15): "/academycraft affiliation set <p> item" wrote a Dark Side group
        // into the primary slot -- move it to its own slot.
        if (d.primary != null && d.primary.kind == Affiliation.Kind.DARK_SIDE) {
            if (d.dark == null) {
                d.dark = d.primary;
            }
            d.primary = null;
        }
        d.initiation = parse(in);
        d.initiationProgress = ip;
        d.invited = inv;
        d.screened = s.isEmpty() ? null : ResourceLocation.tryParse(s);
        return d;
    }));

    public static final StreamCodec<ByteBuf, AffiliationData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, d -> d.primary == null ? -1 : d.primary.ordinal(),
            ByteBufCodecs.VAR_INT, d -> d.law == null ? -1 : d.law.ordinal(),
            ByteBufCodecs.STRING_UTF8, d -> d.screened == null ? "" : d.screened.toString(),
            ByteBufCodecs.VAR_INT, d -> d.dark == null ? -1 : d.dark.ordinal(),
            ByteBufCodecs.VAR_INT, d -> d.initiation == null ? -1 : d.initiation.ordinal(),
            ByteBufCodecs.VAR_INT, d -> d.initiationProgress,
            (p, l, s, dk, in, ip) -> {
                AffiliationData d = new AffiliationData();
                d.primary = p < 0 ? null : Affiliation.values()[p];
                d.law = l < 0 ? null : Affiliation.values()[l];
                d.screened = s.isEmpty() ? null : ResourceLocation.tryParse(s);
                d.dark = dk < 0 ? null : Affiliation.values()[dk];
                d.initiation = in < 0 ? null : Affiliation.values()[in];
                d.initiationProgress = ip;
                return d;
            });

    @Nullable
    private Affiliation primary;
    @Nullable
    private Affiliation law;
    @Nullable
    private ResourceLocation screened;
    /**
     * Hidden ability aptitude rolled on first login (ability.Aptitude): the category the Power Curriculum will awaken.
     * Save-only -- deliberately NOT in the stream codec, the client only learns it through screening.
     */
    @Nullable
    private ResourceLocation aptitude;
    /** The free Judgment armband was handed out once already (server only; leaving + rejoining gives none). */
    private boolean armbandIssued;
    @Nullable
    private Affiliation dark;
    /** Dark Side group whose initiation job the player took at the broker (null = none), and its progress. */
    @Nullable
    private Affiliation initiation;
    private int initiationProgress;
    /** The Dark Side's invitation was delivered (server only). */
    private boolean invited;

    @Nullable
    private static Affiliation parse(String s) {
        try {
            return s.isEmpty() ? null : Affiliation.valueOf(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Nullable
    public Affiliation primary() {
        return primary;
    }

    @Nullable
    public Affiliation law() {
        return law;
    }

    @Nullable
    public Affiliation dark() {
        return dark;
    }

    public boolean isMember(Affiliation a) {
        return a != null && (a == primary || a == law || a == dark);
    }

    @Nullable
    public Affiliation initiation() {
        return initiation;
    }

    public int initiationProgress() {
        return initiationProgress;
    }

    public void startInitiation(@Nullable Affiliation group) {
        initiation = group;
        initiationProgress = 0;
    }

    public void addInitiationProgress(int n) {
        initiationProgress += n;
    }

    public boolean invited() {
        return invited;
    }

    public void setInvited(boolean v) {
        invited = v;
    }

    public boolean hasProgramAccess() {
        return primary != null && primary.grantsProgram();
    }

    void join(Affiliation a) {
        if (a.kind == Affiliation.Kind.DARK_SIDE) {
            dark = a;
            initiation = null;
            initiationProgress = 0;
        } else if (a.kind == Affiliation.Kind.LAW) {
            law = a;
        } else {
            primary = a;
        }
    }

    void leave(Affiliation a) {
        if (law == a) {
            law = null;
        }
        if (dark == a) {
            dark = null;
        }
        if (primary == a) {
            primary = null;
            if (law == Affiliation.JUDGMENT) {
                law = null; // Judgment members are students: leaving your school ends it
            }
        }
    }

    /** Marks the join-reward armband as given; true if it had not been given before. */
    public boolean issueArmband() {
        boolean first = !armbandIssued;
        armbandIssued = true;
        return first;
    }

    @Nullable
    public ResourceLocation screened() {
        return screened;
    }

    public void setScreened(@Nullable ResourceLocation category) {
        screened = category;
    }

    @Nullable
    public ResourceLocation aptitude() {
        return aptitude;
    }

    public void setAptitude(@Nullable ResourceLocation category) {
        aptitude = category;
    }
}
