package org.academycraft.academycraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.data.PresetData;
import org.academycraft.academycraft.client.screen.PresetEditScreen;
import org.academycraft.academycraft.client.screen.TerminalScreen;
import org.academycraft.academycraft.network.ServerboundSetActivatedPayload;
import org.academycraft.academycraft.network.ServerboundSwitchPresetPayload;
import org.academycraft.academycraft.network.ServerboundTriggerAbilityKeyPayload;
import org.academycraft.academycraft.terminal.TerminalAttachments;
import org.lwjgl.glfw.GLFW;

/**
 * Mirrors {@code TerminalUI.keyHandler}'s {@code onKeyUp} — pressing the Open Data Terminal key
 * toggles {@link TerminalScreen} open/closed if the local player has installed the terminal,
 * otherwise reports that it isn't installed yet. Also drives the ability-key infrastructure
 * declared in {@link KeyBindings} (see that class's doc): {@code EDIT_PRESET} opens/closes
 * {@link PresetEditScreen}, {@code SWITCH_PRESET}/{@code ACTIVATE} send their payloads straight
 * away (no UI, matching the original's instant hotkeys), and the 4 ability slots send a trigger
 * payload while activated.
 * <p>
 * {@link #onInteractionKey} mirrors the original's {@code Controllable.shouldOverrideKey()}: while
 * ability mode is active, if the physical key that just triggered a vanilla attack/use-item/
 * pick-block action is the *same* physical key as an ability slot that currently has a skill bound
 * in the active preset, the vanilla action is canceled so only the ability fires (e.g. slot 0's
 * default left-click stops also mining/attacking once something is bound there). Slots with nothing
 * bound don't intercept anything, so an unbound ability key still behaves like ordinary vanilla
 * input.
 * <p>
 * {@code InteractionKeyMappingTriggered} only ever fires for vanilla's 3 special "interaction" key
 * mappings (attack/use-item/pick-block) -- it says nothing about the OTHER ~20 vanilla keymaps
 * (swap-hands, sprint, sneak, drop, inventory, etc.), so a slot bound to one of those still fired
 * both actions (real bug report: slot 3's own default key, F, is also vanilla's swap-item-in-hand
 * key). {@link #onRawKey} closes that gap generically for any keyboard-bound slot: it hooks the raw
 * {@code InputEvent.Key} NeoForge fires *before* any {@link net.minecraft.client.KeyMapping}
 * (vanilla's or ours) updates its click state for that physical key, and if the key matches a bound
 * slot, cancels the event outright (which prevents every KeyMapping sharing that physical key from
 * registering the click at all -- including {@link KeyBindings}' own {@code ABILITY_SLOT_n}) and
 * triggers the ability directly instead, via the shared {@link #triggerAbilitySlot} helper also used
 * by {@link #onClientTick}'s ordinary per-tick {@code consumeClick()} poll (for slots whose key
 * doesn't collide with anything and never hits this early-cancel path).
 */
@EventBusSubscriber(modid = Academycraft.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class ClientEventHandler {

    private static final KeyMappingSlot[] ABILITY_SLOTS = {
            new KeyMappingSlot(0, KeyBindings.ABILITY_SLOT_0),
            new KeyMappingSlot(1, KeyBindings.ABILITY_SLOT_1),
            new KeyMappingSlot(2, KeyBindings.ABILITY_SLOT_2),
            new KeyMappingSlot(3, KeyBindings.ABILITY_SLOT_3),
    };

    private record KeyMappingSlot(int slot, net.minecraft.client.KeyMapping key) {
    }

    /** Compared against directly (not via a {@code CategoryManager}/{@code Skill} lookup) so this
     *  class doesn't need to know anything about {@code CurrentChargingSkill} beyond its id --
     *  see {@link CurrentChargingSounds}' own doc for why the "which skill is bound" check lives
     *  here instead of in that holder. */
    private static final ResourceLocation CURRENT_CHARGING_ID =
            ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "current_charging");

    private ClientEventHandler() {
    }
    

    @SubscribeEvent
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (!(event.isAttack() || event.isUseItem() || event.isPickBlock())) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) {
            return;
        }
        PresetData data = mc.player.getData(ModAttachments.PRESET_DATA);
        if (!data.isActivated()) {
            return;
        }
        InputConstants.Key triggeredKey = event.getKeyMapping().getKey();
        for (KeyMappingSlot slot : ABILITY_SLOTS) {
            if (slot.key().getKey().equals(triggeredKey) && data.getBound(data.getActivePreset(), slot.slot()) != null) {
                event.setCanceled(true);
                // Canceling only stops the underlying attack/mine/use action -- shouldSwingHand()
                // is explicitly independent of cancellation (NeoForge's own doc on this event: "the
                // hand will be swung according to shouldSwingHand()" even when canceled), so without
                // this the arm-swing animation (and its sound) still played even though nothing was
                // actually mined/used (real user feedback).
                event.setSwingHand(false);
                return;
            }
        }
    }

    /** {@code InputEvent.Key} is NOT cancellable in this NeoForge version, and it fires from
     *  {@code KeyboardHandler.keyPress} *after* vanilla has already called {@code KeyMapping.set}
     *  and {@code KeyMapping.click} for every {@code KeyMapping} sharing this physical key --
     *  including our own {@code ABILITY_SLOT_n} mappings. So there's nothing to "cancel": by the
     *  time this handler runs, the click/down state is already written. Instead, for a physical key
     *  that matches a bound ability slot, {@link #suppressCollidingMappings} manually unwinds that
     *  state for every OTHER {@code KeyMapping} bound to the key (vanilla's), and this method fires
     *  the ability exactly once itself via {@link #triggerAbilitySlot} -- which is also why the
     *  ability slot's own mapping's queued click must be drained too, otherwise {@link
     *  #onClientTick}'s ordinary {@code consumeClick()} poll would fire it a second time. Its
     *  {@code isDown} state is deliberately left alone though (see {@link #suppressCollidingMappings}'s
     *  own doc) -- {@link #onClientTick}'s release-edge tracker needs it intact for channeled skills.
     *  <p>
     *  Handles {@code GLFW_REPEAT} as well as {@code GLFW_PRESS}, not just press (real user feedback:
     *  holding a colliding key -- the common case for a channeled skill -- eventually fired the OTHER
     *  action too). Vanilla's own {@code KeyboardHandler.keyPress} calls {@code KeyMapping.click()}
     *  for repeat events exactly like it does for press, so a held key keeps re-queuing a click on
     *  the colliding vanilla mapping via the OS's own key-repeat rate -- suppressing only on the
     *  initial press left every later repeat's click undrained, and vanilla's own per-tick polling
     *  (e.g. swap-hands) eventually consumed one. Only an actual PRESS re-triggers the ability itself
     *  ({@link #triggerAbilitySlot}) -- a repeat must keep suppressing the collision but NOT
     *  re-activate (that would spam-refire an instant skill, or repeatedly no-op-restart a channel).
     *  <p>
     *  Mouse buttons don't go through this event at all (that collision is already handled for the
     *  3 vanilla interaction actions by {@link #onInteractionKey}), so this only ever needs to check
     *  keyboard-bound slots. */
    @SubscribeEvent
    public static void onRawKey(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_RELEASE) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) {
            return;
        }
        PresetData data = mc.player.getData(ModAttachments.PRESET_DATA);
        if (!data.isActivated()) {
            return;
        }
        InputConstants.Key pressed = InputConstants.getKey(event.getKey(), event.getScanCode());
        for (KeyMappingSlot slot : ABILITY_SLOTS) {
            if (slot.key().getKey().equals(pressed) && data.getBound(data.getActivePreset(), slot.slot()) != null) {
                suppressCollidingMappings(pressed, slot.key());
                if (event.getAction() == GLFW.GLFW_PRESS) {
                    triggerAbilitySlot(slot.slot());
                }
                return;
            }
        }
    }

    /** Resets every OTHER {@code KeyMapping} sharing this physical key (vanilla's own, e.g.
     *  swap-hands) so they don't ALSO fire from the same press. {@code ownMapping} (this slot's own
     *  {@code ABILITY_SLOT_n}) is handled differently: its queued click is drained too (needed, see
     *  {@link #onRawKey}'s doc) but its {@code isDown} is left set -- forcing it back to
     *  {@code false} here (as this used to do for every mapping, including its own) meant a channeled
     *  skill bound to a colliding key could never observe a real "still held" state, since it got
     *  wiped almost immediately after every press. */
    private static void suppressCollidingMappings(InputConstants.Key pressed, net.minecraft.client.KeyMapping ownMapping) {
        for (net.minecraft.client.KeyMapping mapping : Minecraft.getInstance().options.keyMappings) {
            if (!mapping.getKey().equals(pressed)) {
                continue;
            }
            if (mapping != ownMapping) {
                mapping.setDown(false);
            }
            while (mapping.consumeClick()) {
                // drain the click vanilla already queued for this mapping
            }
        }
    }

    private static void triggerAbilitySlot(int slot) {
        PacketDistributor.sendToServer(new ServerboundTriggerAbilityKeyPayload(slot));
    }

    /** Per-slot "was the key down last tick" memory for {@link #onClientTick}'s release-edge
     *  detector below -- a channeled skill's charge needs to know when the key comes back up, which
     *  nothing else in this class tracks (the existing {@code consumeClick()} polling only ever
     *  detects presses, never releases). */
    private static final boolean[] SLOT_WAS_DOWN = new boolean[ABILITY_SLOTS.length];

    /**
     * Key mappings don't fire while a screen is open (the screen eats the key), so the tick handler's
     * "press again to close" never ran. Close the Data Terminal (launcher or any of its apps) when its key is
     * pressed inside it -- except in Settings while it's capturing a key rebind.
     */
    @SubscribeEvent
    public static void onScreenKey(net.neoforged.neoforge.client.event.ScreenEvent.KeyPressed.Pre event) {
        var screen = event.getScreen();
        boolean terminal = screen instanceof TerminalScreen
                || screen instanceof org.academycraft.academycraft.client.screen.ContractScreen
                || screen instanceof org.academycraft.academycraft.client.screen.BankScreen
                || screen instanceof org.academycraft.academycraft.client.screen.TerminalCloudScreen
                || screen instanceof org.academycraft.academycraft.client.screen.TerminalAboutScreen
                || screen instanceof org.academycraft.academycraft.client.screen.TerminalMediaPlayerScreen
                || (screen instanceof org.academycraft.academycraft.client.screen.TerminalSettingsScreen settings && !settings.isCapturingKey());
        if (terminal && KeyBindings.OPEN_TERMINAL.matches(event.getKeyCode(), event.getScanCode())) {
            Minecraft.getInstance().setScreen(null);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (KeyBindings.RELOAD.consumeClick()) {
            if (mc.player != null && mc.player.getMainHandItem().getItem() instanceof org.academycraft.academycraft.weapon.GunItem) {
                PacketDistributor.sendToServer(new org.academycraft.academycraft.network.ServerboundReloadPayload());
            }
        }
        while (KeyBindings.OPEN_TERMINAL.consumeClick()) {
            if (mc.player == null) {
                continue;
            }
            if (mc.screen instanceof TerminalScreen) {
                mc.setScreen(null);
            } else if (mc.screen == null) {
                if (org.academycraft.academycraft.client.TerminalInstallEffect.isInstalling()) {
                    continue; // still installing: the key hint at the end says when it's ready
                }
                if (mc.player.getData(TerminalAttachments.TERMINAL_DATA).isInstalled()) {
                    mc.setScreen(new TerminalScreen());
                } else {
                    mc.player.displayClientMessage(Component.translatable("gui.academycraft.terminal.not_installed"), true);
                }
            }
        }

        while (KeyBindings.EDIT_PRESET.consumeClick()) {
            if (mc.player == null) {
                continue;
            }
            if (mc.screen instanceof PresetEditScreen) {
                mc.setScreen(null);
            } else if (mc.screen == null) {
                mc.setScreen(new PresetEditScreen());
            }
        }

        while (KeyBindings.SWITCH_PRESET.consumeClick()) {
            if (mc.player == null || mc.screen != null) {
                continue;
            }
            PresetData data = mc.player.getData(ModAttachments.PRESET_DATA);
            int next = (data.getActivePreset() + 1) % PresetData.MAX_PRESETS;
            PacketDistributor.sendToServer(new ServerboundSwitchPresetPayload(next));
            mc.player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode.switched_preset", next + 1), true);
        }

        while (KeyBindings.ACTIVATE.consumeClick()) {
            if (mc.player == null || mc.screen != null) {
                continue;
            }
            PresetData data = mc.player.getData(ModAttachments.PRESET_DATA);
            boolean next = !data.isActivated();
            PacketDistributor.sendToServer(new ServerboundSetActivatedPayload(next));
            mc.player.displayClientMessage(Component.translatable(
                    next ? "gui.academycraft.ability_mode.activated" : "gui.academycraft.ability_mode.deactivated"), true);
        }

        // Every consumeClick() below is polled unconditionally, same as OPEN_TERMINAL/EDIT_PRESET/
        // SWITCH_PRESET/ACTIVATE above -- guarding the whole while loop on isActivated() (real bug
        // report) instead of just its body left clicks made while OUT of ability mode sitting queued
        // in the KeyMapping's own click counter (vanilla fills that regardless of our ability-mode
        // state), so the very next tick ability mode turned on drained and fired that stale click.
        for (KeyMappingSlot slot : ABILITY_SLOTS) {
            while (slot.key().consumeClick()) {
                if (mc.player == null || mc.screen != null) {
                    continue;
                }
                PresetData data = mc.player.getData(ModAttachments.PRESET_DATA);
                if (data.isActivated()) {
                    triggerAbilitySlot(slot.slot());
                }
            }
        }

        // Release-edge detection for channeled skills -- deliberately NOT gated by isActivated()/
        // screen==null like the press-detection block above: a player who opens a screen or toggles
        // ability mode off mid-hold still needs the falling edge to reach the server, or an
        // in-progress channel (e.g. thunder_clap) just keeps ticking server-side until it auto-caps,
        // resolving against their intent instead of being cut short. Minecraft.setScreen() calls
        // KeyMapping.releaseAll() itself, so isDown() correctly reads false once a screen opens --
        // this only needs mc.player != null to keep working through that. Sending ChannelEnd here is
        // always safe even for a non-channeled or unbound slot (see that payload's own doc).
        if (mc.player != null) {
            for (KeyMappingSlot slot : ABILITY_SLOTS) {
                boolean down = slot.key().isDown();
                if (SLOT_WAS_DOWN[slot.slot()] && !down) {
                    PacketDistributor.sendToServer(new org.academycraft.academycraft.network.ServerboundChannelEndPayload());
                }
                SLOT_WAS_DOWN[slot.slot()] = down;
            }
        }

        // Drives CurrentChargingSkill's real looping em.charge_loop sound (real user feedback:
        // it needs to sound like it's actually looping/following the caster, not a periodic blip)
        // -- unlike ChannelEnd above, this needs to know WHICH skill is bound (not just "some slot
        // is down"), so it looks up PresetData itself rather than reusing the generic block above.
        if (mc.player != null) {
            boolean chargingHeld = false;
            PresetData data = mc.player.getData(ModAttachments.PRESET_DATA);
            if (data.isActivated()) {
                for (KeyMappingSlot slot : ABILITY_SLOTS) {
                    if (CURRENT_CHARGING_ID.equals(data.getBound(data.getActivePreset(), slot.slot())) && slot.key().isDown()) {
                        chargingHeld = true;
                        break;
                    }
                }
            }
            CurrentChargingSounds.update(mc.player, chargingHeld);
        }
    }
}
