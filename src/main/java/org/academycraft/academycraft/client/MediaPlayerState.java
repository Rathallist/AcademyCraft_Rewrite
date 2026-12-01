package org.academycraft.academycraft.client;

import com.mojang.blaze3d.audio.Channel;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.sound.ModSounds;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.Map;

/**
 * Client-only "now playing" state for the Media Player app (see {@code item.MediaTrackItem} for
 * how tracks get unlocked, {@code client.screen.TerminalMediaPlayerScreen} for the UI). Held as
 * static state — like {@code client.FreqTransmitterController} — rather than owned by the screen,
 * so a track keeps playing after the Terminal is closed (matches the original's own
 * {@code MediaAuxGui}, a persistent HUD widget shown whenever something is playing).
 * <p>
 * Two source families of track feed into the same playback path here: this mod's own three
 * tracks (real copyrighted commercial songs, kept local-only per the licensing discussion —
 * see the memory notes) and, per the Metal Former's {@code etch_media_disc_*} recipes, every
 * vanilla music disc's own bundled {@link SoundEvents} — Mojang's own audio, safe to ship, no
 * licensing question at all. {@link #soundFor} is the single place that resolves a track id to
 * whichever {@link Holder} it actually comes from.
 * <p>
 * Pause/resume is real (an actual OpenAL {@code alSourcePause}/{@code alSourcePlay} via {@link
 * Channel#pause()}/{@link Channel#unpause()}, in place from wherever playback currently is), not a
 * stop-and-restart-from-zero. Vanilla's public {@link SoundManager} API has no per-instance
 * pause — only whole-engine {@code pause()}/{@code resume()} (the game-pause-menu behavior) — so
 * this reaches through two private fields ({@code SoundManager.soundEngine} then {@code
 * SoundEngine.instanceToChannel}) to get the specific {@link ChannelAccess.ChannelHandle} for our
 * instance and calls {@code execute(Channel::pause)} on it, the exact same mechanism {@code
 * SoundEngine.tickNonPaused()} itself uses to push a per-instance volume update every tick. Field
 * names are looked up once and cached; if Mojang ever renames them, {@link #pause()} degrades to
 * {@link #stop()} rather than crashing (logged once).
 * <p>
 * What's still not supported: seeking to an arbitrary position. These tracks stream in via a
 * queued-buffer {@link com.mojang.blaze3d.audio.Channel#attachBufferStream}, not a single static
 * buffer, so {@code AL_SEC_OFFSET} only addresses the few seconds currently queued, not the whole
 * track — real seek means reopening the decode stream and discarding audio up to the target
 * offset (effectively reimplementing the original's own jorbis-based backend). Also blocked on not
 * knowing any track's actual length (no {@code ffprobe}/header parsing done at build time), so a
 * position-based seek bar has no denominator to render against yet either. Both would need to land
 * together as a dedicated pass, not a patch on top of this.
 * <p>
 * {@link #onClientTick} re-asserts pause every tick while {@link #paused} is true, defending
 * against a real vanilla gotcha: {@code Minecraft.setScreen(null)} -- i.e. closing the very last
 * open screen back to plain gameplay, which happens whenever the player exits the Media Player
 * (or the whole Data Terminal) rather than switching to a different screen -- unconditionally
 * calls {@code SoundManager.resume()}. That's a *global* {@code Channel::unpause} across every
 * channel (meant to undo {@code Minecraft.pauseGame}'s own blanket pause of the ESC menu), with no
 * way to exempt a channel a mod paused on purpose. Without this, exiting the app while paused
 * silently un-paused the track.
 */
@EventBusSubscriber(modid = Academycraft.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class MediaPlayerState {

    private static final Logger LOGGER = LogUtils.getLogger();

    @Nullable
    private static final Field FIELD_SOUND_ENGINE;
    @Nullable
    private static final Field FIELD_INSTANCE_TO_CHANNEL;

    static {
        Field soundEngineField;
        Field instanceToChannelField;
        try {
            soundEngineField = SoundManager.class.getDeclaredField("soundEngine");
            soundEngineField.setAccessible(true);
            instanceToChannelField = SoundEngine.class.getDeclaredField("instanceToChannel");
            instanceToChannelField.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            LOGGER.error("Media Player: couldn't reach SoundEngine internals for real pause/resume -- falling back to stop-on-pause", e);
            soundEngineField = null;
            instanceToChannelField = null;
        }
        FIELD_SOUND_ENGINE = soundEngineField;
        FIELD_INSTANCE_TO_CHANNEL = instanceToChannelField;
    }

    @Nullable
    private static MediaTrackSoundInstance currentInstance;
    @Nullable
    private static String currentTrackId;
    private static long startNanos;
    private static boolean paused;
    // Elapsed time frozen at the moment pause() was called -- startNanos gets rebased from this on
    // resume() so the mm:ss counter doesn't keep climbing while paused.
    private static long pausedElapsedNanos;
    // Session-only (not persisted) -- carries over between tracks within one game session, same
    // as the original's own per-session (not per-track) volume slider.
    private static float volume = 1.0f;

    private MediaPlayerState() {
    }

    /**
     * Resolves a track id to its {@link SoundEvent} -- either one of this mod's own three (see
     * {@code sound.ModSounds}) or, for a {@code "disc_"}-prefixed id (see {@code item.ModItems}'
     * {@code MEDIA_DISCS}), the matching vanilla music disc's own {@link SoundEvents}. {@link
     * net.neoforged.neoforge.registries.DeferredHolder} (this mod's own sounds) and vanilla's
     * {@code Holder.Reference} both implement {@link Holder}, so one return type covers both.
     */
    @Nullable
    private static Holder<SoundEvent> soundFor(String trackId) {
        if (trackId.startsWith("disc_")) {
            return vanillaDiscSound(trackId.substring("disc_".length()));
        }
        return switch (trackId) {
            case "only_my_railgun" -> ModSounds.MEDIA_ONLY_MY_RAILGUN;
            case "level5_judgelight" -> ModSounds.MEDIA_LEVEL5_JUDGELIGHT;
            case "sisters_noise" -> ModSounds.MEDIA_SISTERS_NOISE;
            default -> null;
        };
    }

    @Nullable
    private static Holder<SoundEvent> vanillaDiscSound(String discId) {
        return switch (discId) {
            case "5" -> SoundEvents.MUSIC_DISC_5;
            case "11" -> SoundEvents.MUSIC_DISC_11;
            case "13" -> SoundEvents.MUSIC_DISC_13;
            case "blocks" -> SoundEvents.MUSIC_DISC_BLOCKS;
            case "cat" -> SoundEvents.MUSIC_DISC_CAT;
            case "chirp" -> SoundEvents.MUSIC_DISC_CHIRP;
            case "far" -> SoundEvents.MUSIC_DISC_FAR;
            case "mall" -> SoundEvents.MUSIC_DISC_MALL;
            case "mellohi" -> SoundEvents.MUSIC_DISC_MELLOHI;
            case "pigstep" -> SoundEvents.MUSIC_DISC_PIGSTEP;
            case "stal" -> SoundEvents.MUSIC_DISC_STAL;
            case "strad" -> SoundEvents.MUSIC_DISC_STRAD;
            case "wait" -> SoundEvents.MUSIC_DISC_WAIT;
            case "ward" -> SoundEvents.MUSIC_DISC_WARD;
            case "otherside" -> SoundEvents.MUSIC_DISC_OTHERSIDE;
            case "relic" -> SoundEvents.MUSIC_DISC_RELIC;
            case "creator" -> SoundEvents.MUSIC_DISC_CREATOR;
            case "creator_music_box" -> SoundEvents.MUSIC_DISC_CREATOR_MUSIC_BOX;
            case "precipice" -> SoundEvents.MUSIC_DISC_PRECIPICE;
            default -> null;
        };
    }

    public static void play(String trackId) {
        Holder<SoundEvent> holder = soundFor(trackId);
        if (holder == null) {
            return;
        }
        stop();
        MediaTrackSoundInstance instance = new MediaTrackSoundInstance(holder.value(), volume);
        Minecraft.getInstance().getSoundManager().play(instance);
        currentInstance = instance;
        currentTrackId = trackId;
        startNanos = System.nanoTime();
        paused = false;
    }

    public static void stop() {
        if (currentInstance != null) {
            Minecraft.getInstance().getSoundManager().stop(currentInstance);
        }
        currentInstance = null;
        currentTrackId = null;
        paused = false;
    }

    public static void pause() {
        if (currentInstance == null || paused) {
            return;
        }
        ChannelAccess.ChannelHandle handle = channelHandleFor(currentInstance);
        if (handle == null) {
            // Couldn't reach the real channel (reflection unavailable) -- stopping outright is a
            // more honest failure than silently doing nothing.
            stop();
            return;
        }
        handle.execute(Channel::pause);
        paused = true;
        pausedElapsedNanos = System.nanoTime() - startNanos;
    }

    public static void resume() {
        if (currentInstance == null || !paused) {
            return;
        }
        ChannelAccess.ChannelHandle handle = channelHandleFor(currentInstance);
        if (handle != null) {
            handle.execute(Channel::unpause);
        }
        paused = false;
        startNanos = System.nanoTime() - pausedElapsedNanos;
    }

    public static boolean isPaused() {
        return paused;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!paused || currentInstance == null) {
            return;
        }
        ChannelAccess.ChannelHandle handle = channelHandleFor(currentInstance);
        if (handle != null) {
            // Channel.pause() is itself idempotent (only acts if currently AL_PLAYING), so
            // re-issuing it every tick while paused is cheap and harmless if nothing tried to
            // unpause us -- it only matters on the tick right after vanilla's blanket resume().
            handle.execute(Channel::pause);
        }
    }

    @Nullable
    private static ChannelAccess.ChannelHandle channelHandleFor(SoundInstance instance) {
        if (FIELD_SOUND_ENGINE == null || FIELD_INSTANCE_TO_CHANNEL == null) {
            return null;
        }
        try {
            Object engine = FIELD_SOUND_ENGINE.get(Minecraft.getInstance().getSoundManager());
            @SuppressWarnings("unchecked")
            Map<SoundInstance, ChannelAccess.ChannelHandle> map =
                    (Map<SoundInstance, ChannelAccess.ChannelHandle>) FIELD_INSTANCE_TO_CHANNEL.get(engine);
            return map.get(instance);
        } catch (ReflectiveOperationException | ClassCastException e) {
            return null;
        }
    }

    public static float getVolume() {
        return volume;
    }

    public static void setVolume(float newVolume) {
        volume = Math.max(0f, Math.min(1f, newVolume));
        if (currentInstance != null) {
            currentInstance.setVolume(volume);
        }
    }

    @Nullable
    public static String currentTrackId() {
        // A track that finished playing on its own (never explicitly stopped) should stop
        // "claiming" to be current -- otherwise the UI would show a dead Stop button forever. A
        // paused channel is AL_PAUSED, not AL_STOPPED, so isActive() correctly stays true here.
        if (currentInstance != null && !Minecraft.getInstance().getSoundManager().isActive(currentInstance)) {
            currentInstance = null;
            currentTrackId = null;
            paused = false;
        }
        return currentTrackId;
    }

    public static boolean isPlaying(String trackId) {
        return trackId.equals(currentTrackId());
    }

    public static int elapsedSeconds() {
        if (currentInstance == null) {
            return 0;
        }
        long nanos = paused ? pausedElapsedNanos : System.nanoTime() - startNanos;
        return (int) (nanos / 1_000_000_000L);
    }
}
