package org.academycraft.academycraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.academycraft.academycraft.Academycraft;
import org.lwjgl.glfw.GLFW;

/**
 * Real, rebindable {@link KeyMapping}s — editable both from vanilla's own Options > Controls
 * screen (automatic, for free) and from the Data Terminal's Settings app
 * ({@code client.screen.TerminalSettingsScreen}), matching the original's own default key IDs.
 * <p>
 * {@link #OPEN_TERMINAL} mirrors {@code TerminalUI.keyHandler} ({@code Keyboard.KEY_LMENU}, i.e.
 * Left Alt). {@link #ABILITY_SLOT_0}-{@link #ABILITY_SLOT_3} and the three meta keys mirror
 * {@code cn.academy.ability.ctrl.ClientHandler}'s {@code ability_0..3}/{@code keyActivate}/
 * {@code keyEditPreset}/{@code keySwitchPreset} — registered here as forward-looking
 * infrastructure for the ability-activation system (not built yet, see the porting plan); the
 * Settings app has real content to configure even before that system consumes these keys.
 */
@EventBusSubscriber(modid = Academycraft.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class KeyBindings {

    private static final String CATEGORY = "key.categories.academycraft";

    public static final KeyMapping OPEN_TERMINAL = new KeyMapping(
            "key.academycraft.open_data_terminal", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, CATEGORY);

    public static final KeyMapping ABILITY_SLOT_0 = new KeyMapping(
            "key.academycraft.ability_0", InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_LEFT, CATEGORY);
    public static final KeyMapping ABILITY_SLOT_1 = new KeyMapping(
            "key.academycraft.ability_1", InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_RIGHT, CATEGORY);
    public static final KeyMapping ABILITY_SLOT_2 = new KeyMapping(
            "key.academycraft.ability_2", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY);
    public static final KeyMapping ABILITY_SLOT_3 = new KeyMapping(
            "key.academycraft.ability_3", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F, CATEGORY);

    public static final KeyMapping ACTIVATE = new KeyMapping(
            "key.academycraft.activate", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY);
    public static final KeyMapping EDIT_PRESET = new KeyMapping(
            "key.academycraft.edit_preset", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, CATEGORY);
    /** Phase 6: reload the gun in hand. */
    public static final KeyMapping RELOAD = new KeyMapping(
            "key.academycraft.reload", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);
    public static final KeyMapping SWITCH_PRESET = new KeyMapping(
            "key.academycraft.switch_preset", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, CATEGORY);

    /**
     * Real "keys" category rows shown/rebindable in the Data Terminal's Settings app, in the
     * original's real order (see {@code ClientHandler}'s and {@code ACKeyManager}'s
     * {@code SettingsUI.addProperty(..., "keys", ...)} registrations): Activate Ability, Edit
     * Preset, Switch Preset, Open Data Terminal, then the four ability slots. The original also
     * lists a {@code debug_console} row -- that's the original's own debug tool, not ported here.
     */
    public static final KeyMapping[] ABILITY_KEYS = {
            ACTIVATE, EDIT_PRESET, SWITCH_PRESET, OPEN_TERMINAL, ABILITY_SLOT_0, ABILITY_SLOT_1, ABILITY_SLOT_2, ABILITY_SLOT_3
    };

    private KeyBindings() {
    }

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        event.register(OPEN_TERMINAL);
        event.register(ABILITY_SLOT_0);
        event.register(ABILITY_SLOT_1);
        event.register(ABILITY_SLOT_2);
        event.register(ABILITY_SLOT_3);
        event.register(ACTIVATE);
        event.register(EDIT_PRESET);
        event.register(SWITCH_PRESET);
        event.register(RELOAD);
    }
}
