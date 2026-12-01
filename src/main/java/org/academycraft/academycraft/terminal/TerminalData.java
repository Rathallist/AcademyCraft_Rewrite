package org.academycraft.academycraft.terminal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Per-player Data Terminal state. Mirrors {@code cn.academy.terminal.TerminalData} (source not
 * available — a {@code cn.lambdalib2.datapart.DataPart}, re-derived from call sites in
 * {@code cn.academy.item.ItemTerminalInstaller}/{@code cn.academy.client.auxgui.TerminalUI}).
 *
 * <p>{@code installedApps} mirrors the original's per-app install economy ({@code
 * installedNameHashes}, here app-id strings instead of hashcodes — a plain string set persists
 * more robustly than a hashcode, since a future rename of an app id would silently orphan any
 * saved hashcode but a saved string is self-describing). {@code cn.academy.item.ItemApp} is this
 * port's {@code ItemApp} (see {@code item.ItemApp}); Tutorial/Settings/About stay pre-installed
 * (matching the original's {@code App.isPreInstalled()} default for those three) and are never
 * added to this set.
 *
 * <p>{@code tutorialOpened} mirrors {@code GuiTutorial}'s {@code firstOpen} check — the original
 * reads/writes a client-side {@code EntityPlayer.getEntityData()} boolean tag directly; this port
 * routes the same "has this player ever opened MisakaCloud" flag through the existing
 * server-authoritative, synced attachment instead (see {@code ServerboundMarkTutorialOpenedPayload}).
 */
public final class TerminalData {

    private final boolean installed;
    private final boolean tutorialOpened;
    private final Set<String> installedApps;
    // Mirrors cn.academy.misc.media.MediaAcquireData -- which Media Player tracks (see
    // item.MediaTrackItem) this player has unlocked. Same string-set-not-hashcode reasoning as
    // installedApps above.
    private final Set<String> unlockedTracks;

    public TerminalData() {
        this(false, false, Set.of(), Set.of());
    }

    private TerminalData(boolean installed, boolean tutorialOpened, Set<String> installedApps, Set<String> unlockedTracks) {
        this.installed = installed;
        this.tutorialOpened = tutorialOpened;
        this.installedApps = installedApps;
        this.unlockedTracks = unlockedTracks;
    }

    public boolean isInstalled() {
        return installed;
    }

    public boolean isTutorialOpened() {
        return tutorialOpened;
    }

    public boolean hasApp(String appId) {
        return installedApps.contains(appId);
    }

    public boolean hasTrack(String trackId) {
        return unlockedTracks.contains(trackId);
    }

    public Set<String> getUnlockedTracks() {
        return Set.copyOf(unlockedTracks);
    }

    public TerminalData installed() {
        return new TerminalData(true, tutorialOpened, installedApps, unlockedTracks);
    }

    public TerminalData tutorialOpened() {
        return new TerminalData(installed, true, installedApps, unlockedTracks);
    }

    public TerminalData installedApp(String appId) {
        Set<String> next = new HashSet<>(installedApps);
        next.add(appId);
        return new TerminalData(installed, tutorialOpened, next, unlockedTracks);
    }

    public TerminalData unlockedTrack(String trackId) {
        Set<String> next = new HashSet<>(unlockedTracks);
        next.add(trackId);
        return new TerminalData(installed, tutorialOpened, installedApps, next);
    }

    private static final Codec<Set<String>> STRING_SET_CODEC =
            Codec.STRING.listOf().xmap(list -> (Set<String>) new HashSet<>(list), List::copyOf);

    public static final Codec<TerminalData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.fieldOf("installed").forGetter(TerminalData::isInstalled),
            // optionalFieldOf, not fieldOf: existing saves from before these fields existed only
            // have "installed" -- a required field here would fail decoding entirely and silently
            // reset isInstalled to false too (the whole record falls back to the default constructor).
            Codec.BOOL.optionalFieldOf("tutorial_opened", false).forGetter(TerminalData::isTutorialOpened),
            STRING_SET_CODEC.optionalFieldOf("installed_apps", Set.of()).forGetter(data -> data.installedApps),
            STRING_SET_CODEC.optionalFieldOf("unlocked_tracks", Set.of()).forGetter(data -> data.unlockedTracks)
    ).apply(instance, TerminalData::new));

    public static final StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, TerminalData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, TerminalData::isInstalled,
            ByteBufCodecs.BOOL, TerminalData::isTutorialOpened,
            ByteBufCodecs.collection(HashSet::new, ByteBufCodecs.STRING_UTF8),
            data -> data.installedApps,
            ByteBufCodecs.collection(HashSet::new, ByteBufCodecs.STRING_UTF8),
            data -> data.unlockedTracks,
            TerminalData::new
    );
}
