package org.academycraft.academycraft.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.Config;
import org.academycraft.academycraft.client.KeyBindings;

/**
 * Mirrors {@code cn.academy.terminal.app.settings.SettingsUI} -- real category rows read directly from the source:
 * a "Keys" category (the ability key slots) and a "Generic" category (the checkbox rows from {@code SettingsUI}'s
 * static initializer). Since 2026-11-14 it opens as a page of the launcher's panel ({@link TerminalAppScreen},
 * shared with Contract/Bank): click a key row then press a key/mouse button to rebind; click a checkbox row to
 * toggle it.
 */
public class TerminalSettingsScreen extends TerminalAppScreen {

    private static final ResourceLocation CHECK_TRUE = ResourceLocation.fromNamespaceAndPath(
            Academycraft.MODID, "textures/gui/data_terminal/check_true.png");
    private static final ResourceLocation CHECK_FALSE = ResourceLocation.fromNamespaceAndPath(
            Academycraft.MODID, "textures/gui/data_terminal/check_false.png");
    private static final int CHECK_NATIVE_SIZE = 48;

    @Nullable
    private KeyMapping selectedKey;
    /** Row index -> what clicking it does (key rows select, checkbox rows toggle). */
    private final java.util.Map<Integer, Runnable> rowClicks = new java.util.HashMap<>();

    public TerminalSettingsScreen(Screen parent) {
        super(Component.translatable("gui.academycraft.terminal.settings.title"), parent);
    }

    /** True while waiting for a key to rebind (the terminal key must then not close the screen). */
    public boolean isCapturingKey() {
        return selectedKey != null;
    }

    @Override
    protected void buildRows() {
        rowClicks.clear();
        rows.add(Row.text(AcademyFont.bold(Component.translatable("gui.academycraft.terminal.settings.category.keys")), HEADER));
        for (KeyMapping key : KeyBindings.ABILITY_KEYS) {
            boolean capturing = selectedKey == key;
            Component value = capturing
                    ? Component.translatable("gui.academycraft.terminal.settings.press_key").copy().withStyle(ChatFormatting.YELLOW)
                    : key.getTranslatedKeyMessage().copy();
            Runnable select = () -> {
                selectedKey = key;
                refresh();
            };
            rows.add(new Row(AcademyFont.bold(key.getDisplayName()), LINE, AcademyFont.of(value),
                    capturing ? 0xFFFFFF55 : DIM, select));
            rowClicks.put(rows.size() - 1, select);
        }
        rows.add(Row.text(AcademyFont.bold(Component.translatable("gui.academycraft.terminal.settings.category.options")), HEADER));
        // SettingsUI.java's static initializer marks attackPlayer/destroyBlocks singlePlayer=true -- they only appear
        // in the original's list on a singleplayer world; headsOrTails/useMouseWheel always show.
        if (minecraft.hasSingleplayerServer()) {
            checkbox("gui.academycraft.terminal.settings.attack_player", Config::attackPlayer, Config::setAttackPlayer);
            checkbox("gui.academycraft.terminal.settings.destroy_blocks", Config::destroyBlocks, Config::setDestroyBlocks);
        }
        checkbox("gui.academycraft.terminal.settings.heads_or_tails", Config::headsOrTails, Config::setHeadsOrTails);
        checkbox("gui.academycraft.terminal.settings.use_mouse_wheel", Config::useMouseWheel, Config::setUseMouseWheel);
    }

    private void checkbox(String key, BooleanSupplier getter, Consumer<Boolean> setter) {
        Runnable toggle = () -> {
            setter.accept(!getter.getAsBoolean());
            refresh();
        };
        rows.add(new Row(AcademyFont.of(Component.translatable(key)), LINE, null, 0, toggle,
                getter.getAsBoolean() ? CHECK_TRUE : CHECK_FALSE, CHECK_NATIVE_SIZE));
        rowClicks.put(rows.size() - 1, toggle);
    }

    @Override
    protected boolean onRowClicked(int index, double localX, double localY) {
        Runnable r = rowClicks.get(index);
        if (r != null) {
            r.run();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // While capturing a rebind, ANY click is the new binding (two default bindings are mouse buttons).
        if (selectedKey != null) {
            applyKey(InputConstants.Type.MOUSE.getOrCreate(button));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (selectedKey != null) {
            if (keyCode == InputConstants.KEY_ESCAPE) {
                selectedKey = null;
                refresh();
                return true;
            }
            applyKey(InputConstants.getKey(keyCode, scanCode));
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void applyKey(InputConstants.Key key) {
        minecraft.options.setKey(selectedKey, key);
        KeyMapping.resetMapping();
        selectedKey = null;
        refresh();
    }
}
