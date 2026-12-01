package org.academycraft.academycraft.client.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import org.joml.Matrix4f;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.Category;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.LearningHelper;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.develop.DevelopData;
import org.academycraft.academycraft.block.DeveloperTier;
import org.academycraft.academycraft.block.entity.AbilityDeveloperBlockEntity;
import org.academycraft.academycraft.client.ClientDevelopProgress;
import org.academycraft.academycraft.item.DeveloperPortableItem;
import org.academycraft.academycraft.item.InductionFactorItem;
import org.academycraft.academycraft.item.MagneticCoilItem;
import org.academycraft.academycraft.network.ClientboundDeveloperInfoPayload;
import org.academycraft.academycraft.network.ClientboundNearbyNodesPayload;
import org.academycraft.academycraft.network.ServerboundChoosePathPayload;
import org.academycraft.academycraft.network.ServerboundDeveloperLearnSkillPayload;
import org.academycraft.academycraft.network.ServerboundDeveloperLevelUpPayload;
import org.academycraft.academycraft.network.ServerboundDeveloperStartResetPayload;
import org.academycraft.academycraft.network.ServerboundPortableDeveloperLearnSkillPayload;
import org.academycraft.academycraft.network.ServerboundPortableDeveloperLevelUpPayload;
import org.academycraft.academycraft.network.ServerboundPortableDeveloperStartResetPayload;
import org.academycraft.academycraft.network.ServerboundReceiverConnectPayload;
import org.academycraft.academycraft.network.ServerboundReceiverDisconnectPayload;
import org.academycraft.academycraft.network.ServerboundRequestDeveloperInfoPayload;
import org.academycraft.academycraft.network.ServerboundRequestNearbyNodesPayload;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The Ability Developer's real GUI — a plain client {@link Screen} (no menu/inventory slots,
 * mirrors the original's {@code cn.academy.ability.client.ui.SkillTree.DeveloperUI}/{@code Common},
 * a bare {@code CGuiScreen}, not a Forge container), rebuilt against the real two-panel layout
 * from {@code guis/rework/page_developer.xml}: a left "ability" panel (category icon/name/level/
 * exp) stacked on a "machine" panel (linked Node, power, sync rate) mirrors
 * {@code parent_background_developerleft.png}/{@code ui_developerleft.png}/
 * {@code parent_background_developermachine.png}, and a right node-graph canvas mirrors
 * {@code parent_background_developerright.png}/{@code ui_developerright.png} plus the
 * {@code guis/developer/*} skill-node sprites and {@code guis/effect/effect_developer_background}
 * backdrop.
 * <p>
 * Three {@link Kind}s, matching the original's three real entry points into this same UI
 * ({@code DeveloperUI}/{@code SkillTreeAppUI}, {@code Common.initialize} fed a real
 * {@code TileDeveloper}, a real {@code PortableDevData}, or {@code null}):
 * <ul>
 * <li>{@link Kind#BLOCK} — the fixed multiblock at {@code blockPos}. Machine panel shows the
 * block's own energy buffer and a "Current Node" wireless-link row.
 * <li>{@link Kind#PORTABLE} — the {@link DeveloperPortableItem} held in {@code hand}. Machine
 * panel shows the item's own stored energy (read live off the held stack every frame, no polling
 * needed) and its tier's sync rate, but no Node-link row — the item has no link state of its own,
 * it's charged externally (see {@link DeveloperPortableItem}'s class doc). Learning is capped to
 * {@link DeveloperPortableItem#LEVEL_CAP} server-side (this screen just greys out the button and
 * explains why for skills above it).
 * <li>{@link Kind#READONLY} — the Terminal's Skill Tree app ({@code developer == null} in the
 * original). No machine panel at all ({@code ui_developerleft_skilltree.png} in place of
 * {@code ui_developerleft.png}), no Develop/Level Up button, no Learn button in the skill modal —
 * a real view of the player's own progress with zero side effects.
 * </ul>
 * <p>
 * The machine panel's "Current Node" row ({@link Kind#BLOCK} only) opens a wireless-link popup
 * ({@link #drawWirelessModal}) reusing {@link WirelessPageWidget} (same generic Node-linking
 * payloads/widget Metal Former and Cat Engine already use) — mirrors the original's
 * {@code button_wireless -> WirelessPage.userPage(tile).window.centered()} cover, and supersedes
 * the old sneak-click auto-link stopgap that used to live in
 * {@link org.academycraft.academycraft.block.AbilityDeveloperBlock}.
 * <p>
 * Deliberate scope cuts vs. the original: no draggable/zoomable canvas panning (Electromaster's
 * node positions already fit the fixed 257x139 canvas), no in-canvas typed "learn" console for the
 * no-category state (a plain button instead). The exp ring itself is approximated without the
 * original's GLSL radial-wipe shader/mask texture: a grey base ring plus a white pie-wedge overlay
 * built from an immediate-mode {@code TRIANGLE_FAN} (same {@code Tesselator}/{@code BufferUploader}
 * call {@link GuiGraphics#blit} itself uses internally, just with more vertices) — see
 * {@link #drawProgressRing}. The six {@code textures/guis/skill_tree/*} files from the 1.1.6 dump ({@code axis}, {@code back},
 * {@code cat_not_found}, {@code expprog_back/glow}, {@code not_acquired_back}) are never referenced
 * anywhere in the original's own source — they're unused/orphaned assets, not part of this real
 * layout; the real "no category" icon is {@code icon_nocategory.png}, used below.
 */
public class AbilityDeveloperScreen extends Screen {

    public enum Kind { BLOCK, PORTABLE, READONLY }

    private static ResourceLocation tex(String path) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, "textures/" + path);
    }

    private static final ResourceLocation PARENT_LEFT = tex("gui/parent/parent_background_developerleft.png");
    private static final ResourceLocation PARENT_RIGHT = tex("gui/parent/parent_background_developerright.png");
    private static final ResourceLocation PARENT_MACHINE = tex("gui/parent/parent_background_developermachine.png");
    private static final ResourceLocation UI_LEFT = tex("gui/ui/ui_developerleft.png");
    private static final ResourceLocation UI_LEFT_SKILLTREE = tex("gui/ui/ui_developerleft_skilltree.png");
    private static final ResourceLocation UI_RIGHT = tex("gui/ui/ui_developerright.png");
    private static final ResourceLocation AREA_BACKGROUND = tex("gui/effect/effect_developer_background.png");
    private static final ResourceLocation ELEMENT_BG = tex("gui/element/element_background300x32.png");
    private static final ResourceLocation ICON_NODE = tex("gui/icons/icon_node.png");
    private static final ResourceLocation BUTTON_LEARN = tex("gui/button/button_learn.png");
    private static final ResourceLocation BUTTON = tex("gui/developer/button.png");
    private static final ResourceLocation SKILL_BACK = tex("gui/developer/skill_back.png");
    private static final ResourceLocation SKILL_OUTLINE = tex("gui/developer/skill_outline.png");
    private static final ResourceLocation VIEW_OUTLINE = tex("gui/developer/skill_view_outline.png");
    private static final ResourceLocation VIEW_OUTLINE_GLOW = tex("gui/developer/skill_view_outline_glow.png");
    private static final ResourceLocation LINE = tex("gui/developer/line.png");
    private static final ResourceLocation PARENT_BACKGROUND = tex("gui/parent/parent_background.png");
    private static final ResourceLocation ICON_TONODE = tex("gui/sprites/icons/icon_tonode.png");

    private static final ResourceLocation ICON_NOCATEGORY = tex("gui/icons/icon_nocategory.png");
    private static final ResourceLocation ICON_ELECTROMASTER = tex("gui/icons/icon_electromaster.png");
    private static final ResourceLocation ICON_MELTDOWNER = tex("gui/icons/icon_meltdowner.png");
    private static final ResourceLocation ICON_TELEPORTER = tex("gui/icons/icon_teleporter.png");
    private static final ResourceLocation ICON_VECMANIP = tex("gui/icons/icon_vecmanip.png");

    private static ResourceLocation conditionIcon(int level) {
        return tex("abilities/condition/any" + Mth.clamp(level, 1, 5) + ".png");
    }

    private static ResourceLocation categoryIcon(@Nullable ResourceLocation categoryId) {
        if (categoryId == null) {
            return ICON_NOCATEGORY;
        }
        return switch (categoryId.getPath()) {
            case "electromaster" -> ICON_ELECTROMASTER;
            case "meltdowner" -> ICON_MELTDOWNER;
            case "teleporter" -> ICON_TELEPORTER;
            case "vecmanip" -> ICON_VECMANIP;
            default -> ICON_NOCATEGORY;
        };
    }

    // Whole-GUI frame, matches page_developer.xml's "main" (400x187, screen-centered).
    private static final int MAIN_W = 400, MAIN_H = 187;
    private static final int LEFT_W = 109, LEFT_X = 4; // 108.5 rounded
    private static final int RIGHT_W = 278, RIGHT_X = MAIN_W - 4 - 278;
    private static final int LEFT_TEX_W = 217, LEFT_TEX_H = 374;
    private static final int RIGHT_TEX_W = 556, RIGHT_TEX_H = 374;

    private static final int AREA_X = 10, AREA_Y = 18, AREA_W = 257, AREA_H = 139;

    // panel_ability, relative to the left panel's own origin.
    private static final int ABILITY_X = 2, ABILITY_Y = 68;
    private static final int LOGO_SIZE = 32;
    private static final int NAME_X = 31, NAME_Y = 2;
    private static final int EXP_X = 30, EXP_Y = 15;
    private static final int PROGBAR_X = 31, PROGBAR_Y = 13, PROGBAR_W = 70, PROGBAR_H = 2;
    private static final int LEVEL_X = 27, LEVEL_Y = 16, LEVEL_W = 63;
    private static final int BUTTON_SLOT_X = 60, BUTTON_SLOT_Y = 14, BUTTON_SLOT_W = 48, BUTTON_SLOT_H = 15;

    // panel_machine rows, relative to the left panel's own origin (all horizontally centered).
    private static final int MACH_WIRELESS_TEXT_Y = 104;
    private static final int MACH_BUTTON_Y = 114, MACH_BUTTON_W = 100, MACH_BUTTON_H = 16;
    private static final int MACH_POWER_TEXT_Y = 130;
    private static final int MACH_POWER_BAR_Y = 145, MACH_BAR_W = 97, MACH_BAR_H = 8;
    private static final int MACH_SYNC_TEXT_Y = 153;
    private static final int MACH_SYNC_BAR_Y = 167;
    private static final float NORMAL_SYNC_RATE = 0.7f; // DeveloperType.NORMAL.syncRate, original's real constant

    // Skill-node sprite layering (cn.academy...SkillTree.scala Common.initialize's WidgetSize/
    // TotalSize/ProgSize/IconSize/Align constants, originally the same numbers/nesting -- scaled up
    // 1.5x from the original port pass at the user's request ("make the whole thing bigger"), since
    // only Electromaster has any tree content yet so nothing else is affected by the bump.
    private static final float WIDGET_SIZE = 24f;
    private static final float TOTAL_SIZE = 35f, PROG_SIZE = 47f, ICON_SIZE = 21f;
    private static final float DRAW_ALIGN = (WIDGET_SIZE - TOTAL_SIZE) / 2f;
    private static final float PROG_OFFSET = DRAW_ALIGN + (TOTAL_SIZE - PROG_SIZE) / 2f;
    private static final float ICON_OFFSET = DRAW_ALIGN + (TOTAL_SIZE - ICON_SIZE) / 2f;
    private static final float LINE_INSET = 18.3f, LINE_WIDTH = 8.3f;

    // Ring guides for the Electromaster rework's radial tree (arc_gen at center, 3 paths fanning
    // outward by level) -- each ring is the OUTER boundary of that level's annular zone, MUST match
    // ElectromasterSkills.CENTER_X/CENTER_Y/ZONE_RADIUS_X/ZONE_RADIUS_Y exactly (nodes place
    // themselves at the MIDPOINT between consecutive zone boundaries, i.e. inside the band a ring
    // encloses, not on the ring line itself -- see that class's place()). Index 0/1 share one small
    // ring around the level-1 root; indices 2-5 are the real per-level zone boundaries. Elliptical
    // (separate X/Y radius) rather than a true circle to use the wide-but-short 257x139 canvas
    // efficiently -- panning (see mouseDragged) means the tree no longer has to fit entirely inside
    // that canvas at once.
    private static final float RING_CENTER_X = 128f, RING_CENTER_Y = 72f;
    // Bumped again (2026-08-10, real user testing feedback): level 2's zone alone hosts 5 nodes
    // (including a real 3-way sibling group) and was still the most cramped despite being the
    // smallest -- widened well past a simple linear progression from the other levels. Panning +
    // the mouse-wheel zoom below mean the tree no longer needs to fit inside the 257x139 canvas at
    // any single zoom level, so there's no ceiling on how far these can grow besides the ellipse
    // staying strictly increasing level-to-level (needed for the ring-per-level visual to read
    // correctly).
    private static final float[] RING_RADIUS_X = {25, 25, 190, 270, 340, 400};
    private static final float[] RING_RADIUS_Y = {22, 22, 130, 180, 220, 260};
    // Path base angles, in Skill.SkillPath enum order (ELECTROKINETIC/MAGNETISM/BODY_ELECTRIC) --
    // MUST match ElectromasterSkills' ANGLE_ELECTROKINETIC/MAGNETISM/BODY_ELECTRIC. Used both for
    // the divider lines' midpoint angles below and for drawPathLabels' name past the outer ring.
    private static final double[] PATH_ANGLES = {-90, 30, 150};
    // Angles (degrees) at the midpoint between adjacent paths -- where the 3 section-divider lines
    // are drawn (see drawPathDividers). Offset by half the 120° gap between PATH_ANGLES.
    private static final double[] DIVIDER_ANGLES = {-30, 90, 210};

    // Mouse-wheel zoom of the tree canvas (user request) -- scales the whole rings/dividers/
    // connectors/nodes/labels group around RING_CENTER_X/Y via a pushed pose transform (see
    // drawRightPanel), independent of panOffsetX/Y. 1.0 = the sizes/radii above at face value.
    //
    // Default is NOT 1.0 -- real user testing found thunder_bolt (Electrokinetic, straight up at
    // -90 degrees) rendering visibly cut off the instant the tree opens, no panning needed. At
    // zoom 1.0 that node sits at local y = CENTER_Y(72) - level-2's own radiusY(76) = -4, i.e.
    // already above local y=0, the exact top edge of the enableScissor clip drawRightPanel applies
    // (AREA_H=139 tall) -- more than half its TOTAL_SIZE=35 icon plate falls outside the clip
    // before the user does anything. The canvas genuinely doesn't have enough vertical headroom to
    // show level 2's full ring at 1.0x (top needs 76+17.5=93.5 scaled px of clearance, the canvas
    // only gives 72 above RING_CENTER_Y) -- confirmed by solving for the zoom where that clears:
    // z <= 72/93.5 ~= 0.77. 0.75 clears it with a small margin without relitigating
    // ElectromasterSkills' own hand-verified per-level radii (those were tuned against real
    // sibling chord-distance math across several passes -- not something to nudge to fix an
    // unrelated default-camera problem). The user can still zoom in past 1.0 afterward; this only
    // changes what's on screen the moment the tree is first opened.
    private double zoom = 0.75;
    private static final double ZOOM_MIN = 0.35, ZOOM_MAX = 2.0, ZOOM_STEP = 1.1;

    // Centered popup for the wireless-link page -- same parent_background.png treatment (and the
    // same 176x187/352x374 native-vs-logical convention) as NodeScreen/MetalFormerScreen's own
    // Wireless tab, just floated as a modal instead of swapped in as a second page (matching the
    // original's own button_wireless -> WirelessPage.userPage(tile).window.centered() cover).
    private static final int WIRELESS_PANEL_W = 176, WIRELESS_PANEL_H = 187;
    private static final int WIRELESS_TEX_W = 352, WIRELESS_TEX_H = 374;
    private static final int WIRELESS_CONTENT_X = 4, WIRELESS_CONTENT_Y = 2, WIRELESS_CONTENT_W = 168, WIRELESS_CONTENT_H = 183;

    private static final int POLL_INTERVAL_TICKS = 40;

    private final Kind kind;
    @Nullable
    private final BlockPos pos;
    @Nullable
    private final InteractionHand hand;
    @Nullable
    private final Screen parent;

    private int mainX, mainY;
    private Button actionButton;
    private boolean lastHasCategory;
    private int pollTicker;

    private double machineEnergy;
    private double machineCapacity = org.academycraft.academycraft.block.DeveloperTier.NORMAL.capacity;
    private double machineCps = org.academycraft.academycraft.block.DeveloperTier.NORMAL.cps;
    /** Synced by {@link ClientboundDeveloperInfoPayload} -- needed by the console's {@code reset}
     *  command to pick {@code reset_fail_dev} vs {@code reset_fail_other} without a round trip. */
    private org.academycraft.academycraft.block.DeveloperTier machineTier = org.academycraft.academycraft.block.DeveloperTier.NORMAL;

    // Wireless link state -- same generic receiver-side payloads/widget Metal Former and Cat Engine
    // use (see WirelessPageWidget's class doc), so linking here actually feeds this machine's
    // AbilityDeveloperBlockEntity.receiveEnergy from a Node instead of relying only on the
    // sneak-click auto-link stopgap.
    private final WirelessPageWidget wireless = new WirelessPageWidget(ICON_TONODE, false);
    private boolean linked;
    @Nullable
    private BlockPos linkedNodePos;
    /** The linked Node's own name (or its coordinates if it's currently out of range) -- shown on
     *  both the machine panel's "Current Node" row and the wireless modal's connected label. */
    @Nullable
    private Component linkedNodeLabel;

    private final List<NodeHit> nodeHits = new ArrayList<>();

    // Right-click-drag panning of the radial tree (user request: "move around the menu by holding
    // right click on anything else than a skill"). Only the tree CONTENT (rings/dividers/
    // connectors/nodes) shifts by this offset -- the panel background and its scissor clip stay put,
    // so panning reveals more of the tree without moving the fixed-size window it's viewed through.
    // Free/unclamped: the tree isn't bounded, so there's nothing meaningful to clamp against.
    private double panOffsetX, panOffsetY;
    private boolean panning;

    private enum ModalKind { NONE, SKILL, LEVEL, WIRELESS, PATH_CHOICE }

    /**
     * Mirrors {@code Common.initialize}'s 3-way mode switch, same priority order: no category ->
     * {@link #LEARN} console; else holding a Magnetic Coil in the main hand -> {@link #RESET}
     * console; else {@link #NONE} (normal skill tree). {@link Kind#READONLY} never enters
     * {@link #RESET} even while holding a coil (the original has no guard here and would pass a
     * {@code null developer} into {@code DevelopActionReset}, an NPE this port avoids instead of
     * reproducing) -- see {@link #computeConsoleMode}.
     */
    private enum ConsoleMode { NONE, LEARN, RESET }

    private ConsoleMode consoleMode = ConsoleMode.NONE;
    @Nullable
    private DeveloperConsole console;
    /** Set once a console session's finish-message pause elapses -- lets the outcome text stay on
     *  screen for a beat instead of the tree view silently cutting it off the instant the
     *  underlying {@code AbilityData} changes (see {@link #tick}). */
    private boolean consoleFinishedPendingRebuild;

    private ModalKind modal = ModalKind.NONE;
    @Nullable
    private Skill modalSkill;
    private int modalButtonX, modalButtonY, modalButtonW, modalButtonH;
    private boolean modalButtonHovered;

    private record PathChoiceOption(Skill.SkillPath path, int x, int y, int w, int h) {
        boolean isOver(double mx, double my) {
            return mx >= x && mx <= x + w && my >= y && my <= y + h;
        }
    }

    private final List<PathChoiceOption> pathChoiceOptions = new ArrayList<>();

    private record NodeHit(Skill skill, int x, int y, int size) {
        boolean isOver(double mx, double my) {
            return mx >= x && mx <= x + size && my >= y && my <= y + size;
        }
    }

    public AbilityDeveloperScreen(BlockPos pos) {
        super(Component.translatable("gui.academycraft.ability_developer.title"));
        this.kind = Kind.BLOCK;
        this.pos = pos;
        this.hand = null;
        this.parent = null;
    }

    public AbilityDeveloperScreen(InteractionHand hand) {
        super(Component.translatable("gui.academycraft.ability_developer.title"));
        this.kind = Kind.PORTABLE;
        this.pos = null;
        this.hand = hand;
        this.parent = null;
    }

    /**
     * The Terminal's Skill Tree app — a real view with zero side effects, see the class doc.
     * Takes {@code parent} (like every other Terminal app screen) so Escape returns to the
     * Terminal instead of closing straight to gameplay, the default {@link Kind#BLOCK}/
     * {@link Kind#PORTABLE} behavior a bare no-arg constructor would otherwise inherit here too.
     */
    public AbilityDeveloperScreen(Screen parent) {
        super(Component.translatable("gui.academycraft.ability_developer.title"));
        this.kind = Kind.READONLY;
        this.pos = null;
        this.hand = null;
        this.parent = parent;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    /**
     * {@link Kind#READONLY} only skips the real post-process blur ({@code super.renderBackground})
     * the same way every other Terminal app screen does ({@code TerminalSettingsScreen},
     * {@code TerminalAboutScreen}, ...) — it's opened with the (non-blurred) Terminal still visible
     * underneath, not as a standalone screen over blurred gameplay like {@link Kind#BLOCK}/
     * {@link Kind#PORTABLE}.
     */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (kind == Kind.READONLY) {
            renderTransparentBackground(graphics);
        } else {
            super.renderBackground(graphics, mouseX, mouseY, partialTick);
        }
    }

    @Override
    protected void init() {
        mainX = (width - MAIN_W) / 2;
        mainY = (height - MAIN_H) / 2;
        consoleMode = computeConsoleMode(data());
        console = consoleMode == ConsoleMode.NONE ? null : buildConsole(consoleMode);
        rebuildActionButton();
        if (kind == Kind.BLOCK) {
            PacketDistributor.sendToServer(new ServerboundRequestDeveloperInfoPayload(pos));
            PacketDistributor.sendToServer(new ServerboundRequestNearbyNodesPayload(pos));
        }
    }

    /** Live-read every frame ({@link Kind#PORTABLE} only) — no polling/staleness like the block's energy. */
    private ItemStack portableStack() {
        return hand != null ? minecraft.player.getItemInHand(hand) : ItemStack.EMPTY;
    }

    public static void handleInfo(ClientboundDeveloperInfoPayload payload) {
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof AbilityDeveloperScreen screen
                && payload.pos().equals(screen.pos)) {
            screen.machineEnergy = payload.energy();
            screen.machineCapacity = payload.capacity();
            screen.machineCps = payload.cps();
            org.academycraft.academycraft.block.DeveloperTier[] tiers = org.academycraft.academycraft.block.DeveloperTier.values();
            screen.machineTier = payload.tierOrdinal() >= 0 && payload.tierOrdinal() < tiers.length
                    ? tiers[payload.tierOrdinal()] : org.academycraft.academycraft.block.DeveloperTier.NORMAL;
        }
    }

    public static void handleNearby(ClientboundNearbyNodesPayload payload) {
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof AbilityDeveloperScreen screen
                && payload.userPos().equals(screen.pos)) {
            screen.linked = payload.linked();
            screen.linkedNodePos = payload.linkedNodePos();
            List<WirelessPageWidget.Row> rows = payload.nodes().stream()
                    .map(n -> new WirelessPageWidget.Row(n.pos(), Component.literal(n.name()), n.full(), false))
                    .toList();
            // The linked Node's name if it's still in range (the common case -- it's the row list
            // above's own source), else fall back to raw coordinates (it moved out of range but is
            // still linked, so there's no name to show for it anymore).
            screen.linkedNodeLabel = screen.linked
                    ? payload.nodes().stream().filter(n -> n.pos().equals(screen.linkedNodePos)).findFirst()
                            .map(n -> (Component) Component.literal(n.name()))
                            .orElseGet(() -> Component.literal(screen.linkedNodePos.toShortString()))
                    : null;
            Component connectedLabel = screen.linked
                    ? screen.linkedNodeLabel
                    : Component.translatable("gui.academycraft.wireless.unconnected");
            screen.wireless.updateData(rows, screen.linked, screen.linkedNodePos, connectedLabel);
        }
    }

    private AbilityData data() {
        return minecraft.player.getData(ModAttachments.ABILITY_DATA);
    }

    private void sendLevelUp() {
        switch (kind) {
            case BLOCK -> PacketDistributor.sendToServer(new ServerboundDeveloperLevelUpPayload(pos));
            case PORTABLE -> PacketDistributor.sendToServer(new ServerboundPortableDeveloperLevelUpPayload(hand));
            case READONLY -> { } // no action button in this mode, unreachable
        }
    }

    private void sendLearn(ResourceLocation skillId) {
        switch (kind) {
            case BLOCK -> PacketDistributor.sendToServer(new ServerboundDeveloperLearnSkillPayload(pos, skillId));
            case PORTABLE -> PacketDistributor.sendToServer(new ServerboundPortableDeveloperLearnSkillPayload(hand, skillId));
            case READONLY -> { } // no Learn button in this mode, unreachable
        }
    }

    private void sendReset() {
        switch (kind) {
            case BLOCK -> PacketDistributor.sendToServer(new ServerboundDeveloperStartResetPayload(pos));
            case PORTABLE -> PacketDistributor.sendToServer(new ServerboundPortableDeveloperStartResetPayload(hand));
            case READONLY -> { } // unreachable -- computeConsoleMode never enters RESET for READONLY
        }
    }

    // ------------------------------------------------------------------------------------------
    // Console (mirrors Common.initialize's no-category/coil-held mode switch + SkillTree.Console --
    // see DeveloperConsole's own class doc for the widget mechanics themselves).
    // ------------------------------------------------------------------------------------------

    private ConsoleMode computeConsoleMode(AbilityData data) {
        if (!data.hasCategory()) {
            return ConsoleMode.LEARN;
        }
        if (kind != Kind.READONLY && minecraft.player.getMainHandItem().getItem() instanceof MagneticCoilItem) {
            return ConsoleMode.RESET;
        }
        return ConsoleMode.NONE;
    }

    private static String t(String key, Object... args) {
        return net.minecraft.client.resources.language.I18n.get("gui.academycraft.ability_developer.console." + key, args);
    }

    private DeveloperConsole buildConsole(ConsoleMode mode) {
        DeveloperConsole c = new DeveloperConsole();
        c.setInvalidCommandMessage(t("invalid_command"));

        c.enqueue(c.slowPrint(t("init", minecraft.player.getGameProfile().getName())));
        c.enqueue(c.pause(8)); // 0.4s
        c.enqueueAnimSequence(6, DeveloperConsole.percentSteps(new java.util.Random(), t("boot_failed"))); // 0.3s/step

        boolean hasDeveloper = kind != Kind.READONLY;
        String startup = switch (mode) {
            case RESET -> t("override");
            case LEARN -> hasDeveloper ? t("invalid_cat") + t("learn_hint") : t("invalid_cat");
            case NONE -> "";
        };
        c.enqueue(c.slowPrint(startup));

        if (mode == ConsoleMode.LEARN && hasDeveloper) {
            c.registerCommand("learn", () -> startLearnFlow(c));
        } else if (mode == ConsoleMode.RESET) {
            c.registerCommand("reset", () -> startResetFlow(c));
        }
        return c;
    }

    private void enqueueRebuildSignal(DeveloperConsole c) {
        c.enqueue(new DeveloperConsole.Task() {
            @Override
            public void begin() {
                consoleFinishedPendingRebuild = true;
            }

            @Override
            public boolean isFinished() {
                return true;
            }
        });
    }

    private void startLearnFlow(DeveloperConsole c) {
        c.enqueue(c.print(t("dev_begin")));
        c.enqueue(c.print(t("progress", "00")));
        sendLevelUp(); // "learn" maps to the same DevelopActionLevel session Kind.NONE's button uses
        ClientDevelopProgress.reset();
        c.enqueue(new DeveloperConsole.Task() {
            @Override
            public boolean isFinished() {
                DevelopData.DevState s = ClientDevelopProgress.getState();
                return s == DevelopData.DevState.DONE || s == DevelopData.DevState.FAILED;
            }

            @Override
            public void update() {
                c.output("\b\b\b" + DeveloperConsole.fmt(Math.round(ClientDevelopProgress.getProgress() * 100)) + "%");
            }

            @Override
            public void finish() {
                c.outputLine();
                c.output(ClientDevelopProgress.getState() == DevelopData.DevState.DONE ? t("dev_succ") : t("dev_fail"));
            }
        });
        c.enqueue(c.pause(10)); // 0.5s
        enqueueRebuildSignal(c);
    }

    /**
     * Client-side mirror of {@code DevelopActionReset.canReset}, needed here purely to choose the
     * right immediate message ({@code reset_fail_dev} vs {@code reset_fail_other}) without a round
     * trip -- the server independently re-validates the same 4 conditions for real before the
     * session can complete (see {@code DevelopActionReset.validate}), so a false positive here just
     * means a session starts and ends in {@code DevState.FAILED} instead of never starting.
     */
    private boolean clientCanReset(AbilityData data) {
        return resetFailureKey(data) == null;
    }

    /** The console message for the first unmet reset requirement, or {@code null} if all are met
     *  (user feedback: the old combined message blamed the level when the coil was missing). */
    @javax.annotation.Nullable
    private String resetFailureKey(AbilityData data) {
        DeveloperTier tier = kind == Kind.PORTABLE ? DeveloperTier.PORTABLE : machineTier;
        if (tier != DeveloperTier.ADVANCED) {
            return "reset_fail_dev";
        }
        if (data.getLevel() < 3) {
            return "reset_fail_level";
        }
        ItemStack equipped = minecraft.player.getMainHandItem();
        if (equipped.isEmpty() || !(equipped.getItem() instanceof MagneticCoilItem)) {
            return "reset_fail_coil";
        }
        for (ItemStack stack : minecraft.player.getInventory().items) {
            if (!stack.isEmpty() && stack.getItem() instanceof InductionFactorItem) {
                return null; // Any category, including your own (restart it to pick different paths).
            }
        }
        return "reset_fail_factor";
    }

    private void startResetFlow(DeveloperConsole c) {
        AbilityData data = data();
        String failure = resetFailureKey(data);
        if (failure != null) {
            c.enqueue(c.print(t(failure)));
            return;
        }

        c.enqueue(c.print(t("reset_begin")));
        c.enqueue(c.print(t("progress", "00")));
        sendReset();
        ClientDevelopProgress.reset();
        c.enqueue(new DeveloperConsole.Task() {
            @Override
            public boolean isFinished() {
                DevelopData.DevState s = ClientDevelopProgress.getState();
                return s == DevelopData.DevState.DONE || s == DevelopData.DevState.FAILED;
            }

            @Override
            public void update() {
                c.output("\b\b\b" + DeveloperConsole.fmt(Math.round(ClientDevelopProgress.getProgress() * 100)) + "%");
            }

            @Override
            public void finish() {
                c.outputLine();
                c.output(ClientDevelopProgress.getState() == DevelopData.DevState.DONE ? t("reset_succ") : t("reset_fail"));
            }
        });
        c.enqueue(c.pause(10)); // 0.5s
        enqueueRebuildSignal(c);
    }

    private void drawConsole(GuiGraphics graphics, int areaX, int areaY) {
        if (console == null) {
            return;
        }
        List<String> lines = console.getDisplayLines();
        int x = areaX + 5, y = areaY + 5;
        int maxWidth = AREA_W - 10;
        for (int i = 0; i < lines.size(); i++) {
            String text = lines.get(i);
            if (i == lines.size() - 1 && console.isAcceptingInput()) {
                text = text + console.getInput() + (console.isCursorOn() ? "_" : "");
            }
            List<FormattedCharSequence> wrappedLines = font.split(Component.literal(text), maxWidth);
            if (wrappedLines.isEmpty()) {
                y += 10;
            } else {
                for (FormattedCharSequence wrapped : wrappedLines) {
                    graphics.drawString(font, wrapped, x, y, 0xFFFFFFFF, false);
                    y += 10;
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Ability-panel action slot: "Develop" (no category), "Level Up" (eligible), or nothing (the
    // plain level text renders instead -- see drawAbilityPanel).
    // ------------------------------------------------------------------------------------------

    private void rebuildActionButton() {
        if (actionButton != null) {
            removeWidget(actionButton);
            actionButton = null;
        }
        AbilityData data = data();
        lastHasCategory = data.hasCategory();

        // A console occupies this same action slot conceptually (its `learn` command replaces the
        // "Develop" button) -- and per the advisor's note, a focused Button widget would swallow
        // Enter/Space before the console's own keyPressed ever saw them, so it must not even exist
        // while a console is active, not just be hidden.
        if (consoleMode != ConsoleMode.NONE) {
            return;
        }

        boolean showButton = kind != Kind.READONLY && (!data.hasCategory() || data.canLevelUp());
        if (!showButton) {
            return;
        }
        Component label = !data.hasCategory()
                ? Component.translatable("gui.academycraft.ability_developer.join")
                : Component.translatable("gui.academycraft.ability_developer.level_up");
        boolean opensModal = data.hasCategory();
        int x = mainX + LEFT_X + ABILITY_X + BUTTON_SLOT_X;
        int y = mainY + ABILITY_Y + BUTTON_SLOT_Y;
        actionButton = new Button(x, y, BUTTON_SLOT_W, BUTTON_SLOT_H, label,
                b -> {
                    if (opensModal) {
                        openLevelModal();
                    } else {
                        sendLevelUp();
                    }
                }, supplier -> supplier.get()) {
            @Override
            public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1f, 1f, 1f, isHovered() ? 1f : 0.7f);
                graphics.blit(BUTTON_LEARN, getX(), getY(), getWidth(), getHeight(), 0, 0, 200, 64, 200, 64);
                RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            }
        };
        addRenderableWidget(actionButton);
    }

    @Override
    public void tick() {
        super.tick();
        AbilityData data = data();

        // Mode is only re-evaluated once the current console has explicitly finished (see
        // consoleFinishedPendingRebuild's doc) -- re-checking every tick would cut a just-printed
        // success/failure message off mid-pause the instant the synced AbilityData changes.
        if (console == null || consoleFinishedPendingRebuild) {
            ConsoleMode newMode = computeConsoleMode(data);
            if (console == null || newMode != consoleMode || consoleFinishedPendingRebuild) {
                consoleMode = newMode;
                consoleFinishedPendingRebuild = false;
                console = newMode == ConsoleMode.NONE ? null : buildConsole(newMode);
            }
        }
        if (console != null) {
            console.tick();
        }

        if (data.hasCategory() != lastHasCategory) {
            rebuildActionButton();
        } else if (actionButton == null && consoleMode == ConsoleMode.NONE && (!data.hasCategory() || data.canLevelUp())) {
            rebuildActionButton();
        } else if (actionButton != null && (consoleMode != ConsoleMode.NONE || (data.hasCategory() && !data.canLevelUp()))) {
            removeWidget(actionButton);
            actionButton = null;
        }

        // Mandatory one-time path choice, forced open the moment it becomes relevant regardless of
        // which screen tick catches it first -- there's no dedicated "leveled up" packet to hook
        // instead (see AbilityDeveloperScreen's PATH_CHOICE plan notes), so this re-derives from the
        // synced AbilityData every tick, same idiom as consoleMode/actionButton above. Read-only
        // Terminal viewers never force it -- they're a passive view of someone's tree, not a place
        // to make an irreversible choice.
        if (kind != Kind.READONLY && modal != ModalKind.PATH_CHOICE
                && categoryHasPaths(data) && data.getLevel() >= pathCategory(data).getPathChoiceLevel()
                && data.getAbandonedPath() == null) {
            modal = ModalKind.PATH_CHOICE;
        } else if (modal == ModalKind.PATH_CHOICE && data.getAbandonedPath() != null) {
            modal = ModalKind.NONE;
        }

        if (pos != null && ++pollTicker >= POLL_INTERVAL_TICKS) {
            pollTicker = 0;
            PacketDistributor.sendToServer(new ServerboundRequestDeveloperInfoPayload(pos));
            PacketDistributor.sendToServer(new ServerboundRequestNearbyNodesPayload(pos));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------------------------------
    // Render
    // ------------------------------------------------------------------------------------------

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        AbilityData data = data();
        drawLeftPanel(graphics, data, mouseX, mouseY);
        drawRightPanel(graphics, data, mouseX, mouseY);

        if (modal == ModalKind.WIRELESS) {
            drawWirelessModal(graphics, mouseX, mouseY);
        } else if (modal == ModalKind.PATH_CHOICE) {
            drawPathChoiceModal(graphics, mouseX, mouseY);
        } else if (modal != ModalKind.NONE) {
            drawModal(graphics, data, mouseX, mouseY);
        }
    }

    /**
     * Mandatory, non-dismissible: reaching level 3 forces exactly one of the 3 Electromaster
     * branches to be permanently abandoned (see {@code AbilityData#setAbandonedPath}). Follows the
     * {@code WIRELESS} modal's pattern (own draw + own {@code mouseClicked} branch) rather than the
     * shared single-button {@code drawModal}, since this needs 3 independent click targets.
     */
    private void drawPathChoiceModal(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.fill(0, 0, width, height, 0xB2000000);
        pathChoiceOptions.clear();

        int cx = width / 2;
        int titleY = height / 2 - 60;
        Category pathCat = pathCategory(data());
        graphics.drawCenteredString(font, AcademyFont.bold(Component.translatable(pathCat.getPathChoiceKey("title"))), cx, titleY, 0xFFFFFFFF);
        for (FormattedCharSequence line : font.split(AcademyFont.of(Component.translatable(pathCat.getPathChoiceKey("desc"))), 240)) {
            titleY += font.lineHeight + 1;
            graphics.drawCenteredString(font, line, cx, titleY, 0xAAFFFFFF);
        }

        Skill.SkillPath[] paths = pathCat.getPathChoices().toArray(new Skill.SkillPath[0]);
        int optionW = 70, optionH = 40, gap = 8;
        int totalW = paths.length * optionW + (paths.length - 1) * gap;
        int startX = cx - totalW / 2;
        int optionY = titleY + 14;
        for (int i = 0; i < paths.length; i++) {
            Skill.SkillPath path = paths[i];
            int x = startX + i * (optionW + gap);
            boolean hovered = mouseX >= x && mouseX <= x + optionW && mouseY >= optionY && mouseY <= optionY + optionH;
            pathChoiceOptions.add(new PathChoiceOption(path, x, optionY, optionW, optionH));

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1f, 1f, 1f, hovered ? 1f : 0.6f);
            graphics.blit(BUTTON, x, optionY, optionW, optionH, 0, 0, 64, 32, 64, 32);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            graphics.drawCenteredString(font, AcademyFont.of(Component.translatable(pathTranslationKey(path))), x + optionW / 2, optionY + optionH / 2 - 4, 0xFFFFFFFF);
        }
    }

    private static String pathTranslationKey(Skill.SkillPath path) {
        return "gui.academycraft.ability_developer.path_choice." + path.id().getPath();
    }

    private void drawWirelessModal(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.fill(0, 0, width, height, 0xB2000000);
        int panelX = (width - WIRELESS_PANEL_W) / 2;
        int panelY = (height - WIRELESS_PANEL_H) / 2;
        blit(graphics, PARENT_BACKGROUND, panelX, panelY, WIRELESS_PANEL_W, WIRELESS_PANEL_H, WIRELESS_TEX_W, WIRELESS_TEX_H);
        wireless.render(graphics, font, panelX + WIRELESS_CONTENT_X, panelY + WIRELESS_CONTENT_Y, WIRELESS_CONTENT_W, WIRELESS_CONTENT_H, mouseX, mouseY);
    }

    private void drawLeftPanel(GuiGraphics graphics, AbilityData data, int mouseX, int mouseY) {
        int x = mainX + LEFT_X, y = mainY;
        boolean showMachine = kind != Kind.READONLY;

        blit(graphics, PARENT_LEFT, x, y, LEFT_W, MAIN_H, LEFT_TEX_W, LEFT_TEX_H);
        blit(graphics, showMachine ? UI_LEFT : UI_LEFT_SKILLTREE, x, y, LEFT_W, MAIN_H, LEFT_TEX_W, LEFT_TEX_H);

        drawAbilityPanel(graphics, data, x + ABILITY_X, y + ABILITY_Y);

        if (showMachine) {
            blit(graphics, PARENT_MACHINE, x, y, LEFT_W, MAIN_H, LEFT_TEX_W, LEFT_TEX_H);
            drawMachinePanel(graphics, x, y, mouseX, mouseY);
        }
    }

    /**
     * Every {@code blit} in this screen goes through here instead of calling {@code graphics.blit}
     * directly -- {@code drawString}/{@code fill}/{@code enableScissor} and friends are each another
     * {@code GuiGraphics} call that flushes and resets GL blend state (same root cause as the
     * project's established TechUI blend-state bug), so any blit downstream of one of those renders
     * fully-opaque instead of blending -- indistinguishable from a "blurry"/blown-out sprite at a
     * glance. Re-enabling blend immediately before every single blit, rather than trying to track
     * which specific prior call reset it, is the reliable fix.
     */
    private static void blit(GuiGraphics graphics, ResourceLocation texture, int x, int y, int width, int height, int texWidth, int texHeight) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.blit(texture, x, y, width, height, 0, 0, texWidth, texHeight, texWidth, texHeight);
    }

    private void drawAbilityPanel(GuiGraphics graphics, AbilityData data, int x, int y) {
        ResourceLocation icon = categoryIcon(data.getCategory());
        Component name = data.hasCategory()
                ? Component.translatable(CategoryManager.INSTANCE.get(data.getCategory()).getTranslationKey())
                : Component.translatable("gui.academycraft.ability_developer.na");
        float progress = data.hasCategory() ? Math.max(0.02f, data.getLevelProgress()) : 0f;

        blit(graphics, icon, x, y, LOGO_SIZE, LOGO_SIZE, 64, 64);
        graphics.drawString(font, AcademyFont.bold(name), x + NAME_X, y + NAME_Y, 0xFFFFFFFF, false);
        graphics.drawString(font, AcademyFont.of(Component.translatable("gui.academycraft.ability_developer.exp", (int) (progress * 100))),
                x + EXP_X, y + EXP_Y, 0xFFFFFFFF, false);

        graphics.fill(x + PROGBAR_X, y + PROGBAR_Y, x + PROGBAR_X + PROGBAR_W, y + PROGBAR_Y + PROGBAR_H, 0x4C666666);
        int filled = (int) (PROGBAR_W * Mth.clamp(progress, 0f, 1f));
        if (filled > 0) {
            graphics.fill(x + PROGBAR_X, y + PROGBAR_Y, x + PROGBAR_X + filled, y + PROGBAR_Y + PROGBAR_H, 0xFFFFFFFF);
        }

        // Level text only when the action-slot button (Develop/Level Up) isn't occupying it.
        if (data.hasCategory() && !data.canLevelUp()) {
            Component levelText = Component.translatable("gui.academycraft.ability_developer.level_label", data.getLevel());
            int textWidth = font.width(AcademyFont.of(levelText));
            graphics.drawString(font, AcademyFont.of(levelText), x + LEVEL_X + LEVEL_W - textWidth, y + LEVEL_Y, 0xFF1177D6, false);
        }

        // The Level Up/Learn buttons and modal confirm buttons now start a real timed DevelopData
        // session instead of resolving instantly (see AbilityDeveloperBlockEntity#startLevelUp) --
        // without this, there'd be no visible feedback at all for however many seconds the session
        // takes. Console mode (LEARN/RESET) already has its own live "Progress: NN%" readout, so
        // this only needs to cover the ordinary has-category case.
        if (consoleMode == ConsoleMode.NONE && isDevelopingNow()) {
            Component progressText = Component.translatable("gui.academycraft.ability_developer.developing",
                    Math.round(ClientDevelopProgress.getProgress() * 100));
            graphics.drawString(font, AcademyFont.of(progressText), x + NAME_X, y + EXP_Y + 10, 0xFFFFD400, false);
        }
    }

    private boolean isDevelopingNow() {
        return ClientDevelopProgress.getState() == DevelopData.DevState.DEVELOPING;
    }

    /** The "Current Node" row's screen-space bounds -- shared between drawing and click-testing. */
    private int[] machineButtonBounds() {
        int centerX = mainX + LEFT_X + LEFT_W / 2;
        return new int[]{centerX - MACH_BUTTON_W / 2, mainY + MACH_BUTTON_Y, MACH_BUTTON_W, MACH_BUTTON_H};
    }

    private void drawMachinePanel(GuiGraphics graphics, int leftX, int leftY, int mouseX, int mouseY) {
        int centerX = leftX + LEFT_W / 2;

        if (kind == Kind.BLOCK) {
            graphics.drawCenteredString(font, AcademyFont.of(Component.translatable("gui.academycraft.ability_developer.current_node")),
                    centerX, leftY + MACH_WIRELESS_TEXT_Y, 0xFFFFFFFF);

            int[] btn = machineButtonBounds();
            int btnX = btn[0], btnY = btn[1];
            boolean hovered = mouseX >= btnX && mouseX <= btnX + btn[2] && mouseY >= btnY && mouseY <= btnY + btn[3];
            blit(graphics, ELEMENT_BG, btnX, btnY, MACH_BUTTON_W, MACH_BUTTON_H, 300, 32);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1f, 1f, 1f, hovered ? 1f : 0.85f);
            blit(graphics, ICON_NODE, btnX + 7, btnY + 2, 12, 12, 24, 24);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            Component nodeLabel = linked && linkedNodeLabel != null
                    ? linkedNodeLabel
                    : Component.translatable("gui.academycraft.ability_developer.node_none");
            graphics.drawCenteredString(font, AcademyFont.of(nodeLabel), btnX + 26 + 35, btnY + 2, 0xFFFFFFFF);
        }

        double energy, capacity;
        float syncRate;
        if (kind == Kind.PORTABLE && portableStack().getItem() instanceof DeveloperPortableItem developerItem) {
            ItemStack stack = portableStack();
            energy = developerItem.getEnergy(stack);
            capacity = developerItem.getCapacity();
            syncRate = DeveloperPortableItem.SYNC_RATE;
        } else {
            energy = machineEnergy;
            capacity = machineCapacity;
            syncRate = NORMAL_SYNC_RATE;
        }

        graphics.drawCenteredString(font, AcademyFont.of(Component.translatable("gui.academycraft.ability_developer.power")),
                centerX, leftY + MACH_POWER_TEXT_Y, 0xFFFFFFFF);
        drawBar(graphics, centerX - MACH_BAR_W / 2, leftY + MACH_POWER_BAR_Y,
                capacity <= 0 ? 0f : (float) (energy / capacity), 0xFFFCC532);

        graphics.drawCenteredString(font, AcademyFont.of(Component.translatable("gui.academycraft.ability_developer.sync_rate")),
                centerX, leftY + MACH_SYNC_TEXT_Y, 0xFFFFFFFF);
        drawBar(graphics, centerX - MACH_BAR_W / 2, leftY + MACH_SYNC_BAR_Y, syncRate, 0xFF32A4FC);
    }

    private void drawBar(GuiGraphics graphics, int x, int y, float progress, int color) {
        graphics.fill(x, y, x + MACH_BAR_W, y + MACH_BAR_H, 0x33000000);
        int filled = (int) (MACH_BAR_W * Mth.clamp(progress, 0f, 1f));
        if (filled > 0) {
            graphics.fill(x, y, x + filled, y + MACH_BAR_H, color);
        }
    }

    private void drawRightPanel(GuiGraphics graphics, AbilityData data, int mouseX, int mouseY) {
        int x = mainX + RIGHT_X, y = mainY;
        blit(graphics, PARENT_RIGHT, x, y, RIGHT_W, MAIN_H, RIGHT_TEX_W, RIGHT_TEX_H);
        blit(graphics, UI_RIGHT, x, y, RIGHT_W, MAIN_H, RIGHT_TEX_W, RIGHT_TEX_H);

        int areaX = x + AREA_X, areaY = y + AREA_Y;
        graphics.enableScissor(areaX, areaY, areaX + AREA_W, areaY + AREA_H);
        blit(graphics, AREA_BACKGROUND, areaX, areaY, AREA_W, AREA_H, 512, 279);

        nodeHits.clear();
        if (consoleMode != ConsoleMode.NONE) {
            drawConsole(graphics, areaX, areaY);
        } else if (!data.hasCategory()) {
            drawNoCategoryPrompt(graphics, areaX, areaY);
        } else {
            // Pan + zoom are both applied as a single pose transform around RING_CENTER_X/Y, so
            // drawTree itself keeps working in the same plain "local tree space" numbers as before
            // (called with areaX/areaY = 0) -- NodeHit therefore now stores LOCAL coordinates, not
            // screen coordinates, so every place that tests a real mouse position against nodeHits
            // (below, and in mouseClicked) has to convert it via toLocal() first. The panel
            // background/scissor above stay anchored in screen space, unaffected by either.
            graphics.pose().pushPose();
            graphics.pose().translate(areaX + panOffsetX + RING_CENTER_X, areaY + panOffsetY + RING_CENTER_Y, 0);
            graphics.pose().scale((float) zoom, (float) zoom, 1f);
            graphics.pose().translate(-RING_CENTER_X, -RING_CENTER_Y, 0);
            drawTree(graphics, data, 0, 0);
            graphics.pose().popPose();
        }
        graphics.disableScissor();

        if (modal == ModalKind.NONE) {
            double[] local = toLocal(mouseX, mouseY);
            for (NodeHit hit : nodeHits) {
                if (hit.isOver(local[0], local[1])) {
                    graphics.renderTooltip(font, AcademyFont.of(Component.translatable(hit.skill().getTranslationKey())), mouseX, mouseY);
                    break;
                }
            }
        }
    }

    private int panelAreaX() {
        return mainX + RIGHT_X + AREA_X;
    }

    private int panelAreaY() {
        return mainY + AREA_Y;
    }

    /** Converts a real screen-space mouse position into the tree's local coordinate space (the
     *  same numbers {@code skill.getGuiX()}/{@code getGuiY()} and the ring constants use), inverting
     *  the pose transform {@link #drawRightPanel} pushes for pan+zoom. Needed because {@link
     *  #nodeHits} is populated while that transform is active (see drawRightPanel's own comment). */
    private double[] toLocal(double screenX, double screenY) {
        double lx = RING_CENTER_X + (screenX - panelAreaX() - panOffsetX - RING_CENTER_X) / zoom;
        double ly = RING_CENTER_Y + (screenY - panelAreaY() - panOffsetY - RING_CENTER_Y) / zoom;
        return new double[]{lx, ly};
    }

    private void drawNoCategoryPrompt(GuiGraphics graphics, int areaX, int areaY) {
        int cx = areaX + AREA_W / 2;
        int cy = areaY + AREA_H / 2;
        graphics.drawCenteredString(font, AcademyFont.of(Component.translatable("gui.academycraft.ability_developer.no_category")), cx, cy, 0xFFFFFFFF);
    }

    private void drawTree(GuiGraphics graphics, AbilityData data, int areaX, int areaY) {
        Category category = CategoryManager.INSTANCE.get(data.getCategory());
        if (category == null) {
            return;
        }

        List<Skill> visible = category.getSkills().stream()
                .filter(skill -> LearningHelper.canBePotentiallyLearned(data, skill))
                .toList();

        drawPathRings(graphics, areaX, areaY, category.getTreeLayout());

        // Connectors first, under the nodes. A skill can have more than one link to draw -- its
        // single Skill#getParent() PLUS any extra Skill#getDependencies() from addSkillDep (e.g.
        // tempest's 2nd parent weather_change, radio_noise's 2nd parent aim_electric_field) -- real
        // user feedback: only the parent line was ever drawn, silently dropping the 2nd link even
        // though LearningHelper.canLearn already required BOTH at the correct exp split.
        for (Skill skill : visible) {
            if (skill.getParent() != null && visible.contains(skill.getParent())) {
                drawConnector(graphics, areaX, areaY, skill.getParent(), skill, data, visible);
            }
            for (Skill.Dependency dep : skill.getDependencies()) {
                if (visible.contains(dep.skill())) {
                    drawConnector(graphics, areaX, areaY, dep.skill(), skill, data, visible);
                }
            }
        }

        for (Skill skill : visible) {
            drawNode(graphics, areaX, areaY, skill, data);
        }
    }

    /** Background decoration for the radial tree: a small ellipse around the level-1 root labeled
     *  "1", one ellipse per level 2-5 passing through that level's nodes (each labeled with its
     *  level number sitting just inside the ring's top, not floating above it), and 3 straight
     *  divider lines separating the paths. Purely cosmetic -- draws under both connectors and nodes. */
    /** Abandon-a-path categories only (Electromaster); Vector Manipulation has no such rule. */
    private static Category pathCategory(AbilityData data) {
        return CategoryManager.INSTANCE.get(data.getCategory());
    }

    private static boolean categoryHasPaths(AbilityData data) {
        Category c = data.getCategory() == null ? null : CategoryManager.INSTANCE.get(data.getCategory());
        return c != null && c.hasPaths();
    }

    private void drawPathRings(GuiGraphics graphics, int areaX, int areaY, org.academycraft.academycraft.ability.TreeLayout layout) {
        if (layout.style() == org.academycraft.academycraft.ability.TreeLayout.Style.HORIZONTAL) {
            drawColumns(graphics, areaX, areaY, layout);
            return;
        }
        float cx = areaX + RING_CENTER_X, cy = areaY + RING_CENTER_Y;
        float[] ringX = layout.ringRadiusX(), ringY = layout.ringRadiusY();
        for (int level = 1; level <= 5; level++) {
            float rx = ringX[level], ry = ringY[level];
            drawRing(graphics, cx, cy, rx, ry, 0x40FFFFFF);
            graphics.drawCenteredString(font, AcademyFont.of(Component.literal(Integer.toString(level))),
                    (int) cx, (int) (cy - ry + 2), 0x80FFFFFF);
        }
        drawPathDividers(graphics, cx, cy, layout);
        drawPathLabels(graphics, cx, cy, layout);
    }

    /** Horizontal trees (Vector Manipulation): a faint vertical line per level column with the level number on top,
     *  and the section labels at their points. Purely cosmetic -- draws under connectors and nodes. */
    private void drawColumns(GuiGraphics graphics, int areaX, int areaY, org.academycraft.academycraft.ability.TreeLayout layout) {
        float[] cols = layout.columnX();
        for (int level = 1; level <= 5; level++) {
            float x = areaX + cols[level];
            drawLineSegment(graphics, x, areaY + layout.columnTop() + 10, x, areaY + layout.columnBottom(), 0x30FFFFFF);
            graphics.drawCenteredString(font, AcademyFont.of(Component.literal(Integer.toString(level))),
                    (int) x, (int) (areaY + layout.columnTop()), 0x80FFFFFF);
        }
        for (var label : layout.pointLabels()) {
            graphics.drawCenteredString(font, AcademyFont.of(Component.translatable(label.key())),
                    (int) (areaX + label.x()), (int) (areaY + label.y() - 4), 0xC0FFFFFF);
        }
    }

    /** One straight line per boundary between adjacent paths, from just outside the level-1 ring
     *  out to the level-5 ring, at {@link #DIVIDER_ANGLES}. */
    private void drawPathDividers(GuiGraphics graphics, float cx, float cy, org.academycraft.academycraft.ability.TreeLayout layout) {
        float[] ringX = layout.ringRadiusX(), ringY = layout.ringRadiusY();
        for (var divider : layout.dividers()) {
            double rad = Math.toRadians(divider.angleDeg());
            int outer = divider.outerLevel();
            float innerX = (float) (cx + ringX[1] * Math.cos(rad)), innerY = (float) (cy + ringY[1] * Math.sin(rad));
            float outerX = (float) (cx + ringX[outer] * Math.cos(rad)), outerY = (float) (cy + ringY[outer] * Math.sin(rad));
            drawLineSegment(graphics, innerX, innerY, outerX, outerY, 0x50FFFFFF);
        }
    }

    /** The path's own name, sitting just past the outer (level-5) ring at that path's base angle --
     *  reuses the same translation keys the {@code PATH_CHOICE} modal's buttons already use. */
    private void drawPathLabels(GuiGraphics graphics, float cx, float cy, org.academycraft.academycraft.ability.TreeLayout layout) {
        float[] ringX = layout.ringRadiusX(), ringY = layout.ringRadiusY();
        for (var label : layout.labels()) {
            double rad = Math.toRadians(label.angleDeg());
            float x = (float) (cx + (ringX[5] + 16) * Math.cos(rad));
            float y = (float) (cy + (ringY[5] + 12) * Math.sin(rad));
            graphics.drawCenteredString(font, AcademyFont.of(Component.translatable(label.key())),
                    (int) x, (int) y, 0xC0FFFFFF);
        }
    }

    private static final int RING_SEGMENTS = 40;

    private void drawRing(GuiGraphics graphics, float cx, float cy, float rx, float ry, int color) {
        for (int i = 0; i < RING_SEGMENTS; i++) {
            double a0 = 2 * Math.PI * i / RING_SEGMENTS;
            double a1 = 2 * Math.PI * (i + 1) / RING_SEGMENTS;
            float x0 = (float) (cx + rx * Math.cos(a0)), y0 = (float) (cy + ry * Math.sin(a0));
            float x1 = (float) (cx + rx * Math.cos(a1)), y1 = (float) (cy + ry * Math.sin(a1));
            drawLineSegment(graphics, x0, y0, x1, y1, color);
        }
    }

    /** Thin straight line between two points, reusing the same rotated {@code LINE} texture blit
     *  the skill-node connectors use. */
    private void drawLineSegment(GuiGraphics graphics, float x0, float y0, float x1, float y1, int color) {
        float alpha = ((color >>> 24) & 0xFF) / 255f;
        float length = (float) Math.hypot(x1 - x0, y1 - y0);
        float angle = (float) Math.atan2(y1 - y0, x1 - x0);

        graphics.pose().pushPose();
        graphics.pose().translate(x0, y0, 0);
        graphics.pose().mulPose(Axis.ZP.rotation(angle));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
        graphics.blit(LINE, 0, (int) (-1.5f), (int) length + 1, 3, 0, 0, 16, 16, 16, 16);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        graphics.pose().popPose();
    }

    // How close an UNRELATED node's icon can get to a connector line before the line routes around
    // it (see drawConnector). Bumped from +6 to +10 margin (real user feedback: the original margin
    // was only as big as PROG_SIZE's own radius, i.e. a carved gap barely cleared the biggest visual
    // ring with no breathing room at all) -- half of TOTAL_SIZE plus a real margin so the line
    // clearly passes outside the icon's plate, not just grazes its exact pixel bounds.
    private static final float NODE_AVOID_RADIUS = TOTAL_SIZE / 2f + 10f;

    private void drawConnector(GuiGraphics graphics, int areaX, int areaY, Skill parent, Skill skill, AbilityData data, List<Skill> visible) {
        float cx = skill.getGuiX() + WIDGET_SIZE / 2f, cy = skill.getGuiY() + WIDGET_SIZE / 2f;
        float pcx = parent.getGuiX() + WIDGET_SIZE / 2f, pcy = parent.getGuiY() + WIDGET_SIZE / 2f;
        float dx = pcx - cx, dy = pcy - cy;
        float norm = (float) Math.sqrt(dx * dx + dy * dy);
        if (norm < 0.5f) {
            return;
        }
        float ux = dx / norm, uy = dy / norm;

        float x0 = cx + ux * LINE_INSET, y0 = cy + uy * LINE_INSET;
        float x1 = pcx - ux * LINE_INSET, y1 = pcy - uy * LINE_INSET;
        float length = norm - 2 * LINE_INSET;
        if (length <= 0) {
            return;
        }

        boolean learned = data.isSkillLearned(skill.getId());
        float alpha = nodeAlpha(skill, data) * (learned ? 1.0f : 0.4f);
        float angle = (float) Math.atan2(y1 - y0, x1 - x0);

        // Own 2 endpoints are already clear of the line (LINE_INSET above) -- this instead finds
        // any OTHER node whose icon the straight line would cross and carves a gap around it, so
        // multiple skills parenting directly off a distant ancestor (common since the 2026-08-10
        // chain rewrite) never draw a line straight across an unrelated icon in between.
        List<float[]> gaps = new ArrayList<>();
        for (Skill other : visible) {
            if (other == parent || other == skill) {
                continue;
            }
            float ox = other.getGuiX() + WIDGET_SIZE / 2f, oy = other.getGuiY() + WIDGET_SIZE / 2f;
            float t = (ox - x0) * ux + (oy - y0) * uy;
            if (t < 0 || t > length) {
                continue;
            }
            float px = x0 + ux * t, py = y0 + uy * t;
            float dist = (float) Math.hypot(ox - px, oy - py);
            if (dist < NODE_AVOID_RADIUS) {
                float halfGap = (float) Math.sqrt(NODE_AVOID_RADIUS * NODE_AVOID_RADIUS - dist * dist);
                gaps.add(new float[]{t - halfGap, t + halfGap});
            }
        }
        gaps.sort((a, b) -> Float.compare(a[0], b[0]));

        graphics.pose().pushPose();
        graphics.pose().translate(areaX + x0, areaY + y0, 0);
        graphics.pose().mulPose(Axis.ZP.rotation(angle));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
        float cursor = 0;
        for (float[] gap : gaps) {
            float segEnd = Mth.clamp(gap[0], 0, length);
            if (segEnd > cursor) {
                graphics.blit(LINE, (int) cursor, (int) (-LINE_WIDTH / 2), (int) (segEnd - cursor), (int) LINE_WIDTH, 0, 0, 16, 16, 16, 16);
            }
            cursor = Math.max(cursor, Mth.clamp(gap[1], 0, length));
        }
        if (cursor < length) {
            graphics.blit(LINE, (int) cursor, (int) (-LINE_WIDTH / 2), (int) (length - cursor), (int) LINE_WIDTH, 0, 0, 16, 16, 16, 16);
        }
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        graphics.pose().popPose();
    }

    /** {@code true}/0.7/0.25 alpha tiers from {@code Common.initialize}'s {@code mAlpha} match. */
    private static float nodeAlpha(Skill skill, AbilityData data) {
        boolean learned = data.isSkillLearned(skill.getId());
        Skill parent = skill.getParent();
        boolean parentLearned = parent == null || data.isSkillLearned(parent.getId());
        return learned ? 1.0f : (parentLearned ? 0.7f : 0.25f);
    }

    private void drawNode(GuiGraphics graphics, int areaX, int areaY, Skill skill, AbilityData data) {
        boolean learned = data.isSkillLearned(skill.getId());
        float alpha = nodeAlpha(skill, data);

        int wx = areaX + (int) skill.getGuiX(), wy = areaY + (int) skill.getGuiY();

        int backX = wx + (int) DRAW_ALIGN, backY = wy + (int) DRAW_ALIGN;
        int progX = wx + (int) PROG_OFFSET, progY = wy + (int) PROG_OFFSET;
        int iconX = wx + (int) ICON_OFFSET, iconY = wy + (int) ICON_OFFSET;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
        graphics.blit(SKILL_BACK, backX, backY, (int) TOTAL_SIZE, (int) TOTAL_SIZE, 0, 0, 128, 128, 128, 128);

        // Grey base ring always visible once learned; a white pie-wedge (see drawProgressRing) fills
        // in on top of it as skill exp -> 1.0, approximating the original's radial-wipe shader.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(0.35f, 0.35f, 0.35f, alpha * (learned ? 1f : 0.5f));
        graphics.blit(SKILL_OUTLINE, progX, progY, (int) PROG_SIZE, (int) PROG_SIZE, 0, 0, 128, 128, 128, 128);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        if (learned) {
            float exp = Mth.clamp(data.getSkillExp(skill.getId()), 0f, 1f);
            drawProgressRing(graphics, SKILL_OUTLINE, progX, progY, PROG_SIZE, exp, alpha);
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (learned) {
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        } else {
            // Mono/locked approximation (no grayscale shader available in the modern pipeline).
            RenderSystem.setShaderColor(0.55f, 0.55f, 0.55f, alpha);
        }
        graphics.blit(skill.getIconTexture(), iconX, iconY, (int) ICON_SIZE, (int) ICON_SIZE, 0, 0, 32, 32, 32, 32);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

        nodeHits.add(new NodeHit(skill, wx, wy, (int) WIDGET_SIZE));
    }

    private static final int RING_WEDGE_SEGMENTS = 36; // ~10 deg/step at full sweep

    /**
     * Draws a white pie-wedge slice of {@code texture} (clockwise from 12 o'clock, sized to
     * {@code progress} of a full turn) directly over the already-drawn grey base ring, approximating
     * the original's fragment-shader radial wipe without one. Built as a single immediate-mode
     * {@code TRIANGLE_FAN} -- the fan's rim is walked around the *square* the ring texture is
     * inscribed in (via max-norm direction normalization) rather than a true circle, so texture UVs
     * stay a simple affine map of position with no distortion at the corners.
     */
    private void drawProgressRing(GuiGraphics graphics, ResourceLocation texture, float x, float y, float size, float progress, float alpha) {
        if (progress <= 0f) {
            return;
        }
        float cx = x + size / 2f, cy = y + size / 2f, half = size / 2f;
        float startAngle = -Mth.HALF_PI; // 12 o'clock
        float sweep = progress * Mth.TWO_PI;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
        RenderSystem.disableCull();

        Matrix4f matrix = graphics.pose().last().pose();
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_TEX);
        buf.addVertex(matrix, cx, cy, 0f).setUv(0.5f, 0.5f);

        int steps = Math.max(1, Mth.ceil(sweep / Mth.TWO_PI * RING_WEDGE_SEGMENTS));
        for (int i = 0; i <= steps; i++) {
            float angle = startAngle + sweep * Math.min(1f, (float) i / steps);
            float c = Mth.cos(angle), s = Mth.sin(angle);
            float k = 1f / Math.max(Math.abs(c), Math.abs(s));
            buf.addVertex(matrix, cx + c * k * half, cy + s * k * half, 0f).setUv(0.5f + c * k * 0.5f, 0.5f + s * k * 0.5f);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());

        RenderSystem.enableCull();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    // ------------------------------------------------------------------------------------------
    // Modal (mirrors Common.skillViewArea/levelUpArea -- a full-screen dark cover with a centered
    // icon+ring, description/conditions, and a real Learn/Confirm button). Simplified: no DevState
    // polling -- the click fires the payload and closes immediately; the real success/failure
    // shows up via the attachment sync + chat message a moment later.
    // ------------------------------------------------------------------------------------------

    private void openSkillModal(Skill skill) {
        modal = ModalKind.SKILL;
        modalSkill = skill;
    }

    private void openLevelModal() {
        modal = ModalKind.LEVEL;
        modalSkill = null;
    }

    private void openWirelessModal() {
        modal = ModalKind.WIRELESS;
        modalSkill = null;
    }

    private void closeModal() {
        modal = ModalKind.NONE;
        modalSkill = null;
    }

    private void drawModal(GuiGraphics graphics, AbilityData data, int mouseX, int mouseY) {
        graphics.fill(0, 0, width, height, 0xB2000000);

        int cx = width / 2;
        int iconTop = height / 2 - 70;

        boolean showButton;
        ResourceLocation icon;
        boolean glow;
        Component title;
        List<FormattedCharSequence> bodyLines = new ArrayList<>();
        List<ConditionIcon> conditions = List.of();

        if (modal == ModalKind.SKILL && modalSkill != null) {
            Skill skill = modalSkill;
            boolean learned = data.isSkillLearned(skill.getId());
            boolean tooWeak = kind == Kind.PORTABLE && skill.getLevel() > DeveloperPortableItem.LEVEL_CAP;
            icon = skill.getIconTexture();
            glow = learned;
            showButton = kind != Kind.READONLY && !tooWeak && !learned && minecraft != null && minecraft.player != null
                    && LearningHelper.canLearn(minecraft.player, data, skill);
            if (!learned && minecraft != null && minecraft.player != null && !skill.extraRequirementMet(minecraft.player)
                    && skill.extraRequirementText() != null) {
                bodyLines.addAll(font.split(AcademyFont.of(skill.extraRequirementText().copy().withStyle(net.minecraft.ChatFormatting.GOLD)), 200));
            }

            if (learned) {
                title = AcademyFont.bold(Component.translatable(skill.getTranslationKey()));
                bodyLines.add(AcademyFont.of(Component.translatable("gui.academycraft.ability_developer.skill_exp",
                        (int) (data.getSkillExp(skill.getId()) * 100))).getVisualOrderText());
                bodyLines.addAll(font.split(AcademyFont.of(Component.translatable(skill.getDescriptionKey())), 200));
            } else {
                title = AcademyFont.bold(Component.translatable(skill.getTranslationKey())
                        .copy().append(" (LV " + skill.getLevel() + ")"));
                bodyLines.add(AcademyFont.of(Component.translatable("gui.academycraft.ability_developer.not_learned")).getVisualOrderText());
                conditions = buildConditions(skill, data);
                if (tooWeak) {
                    bodyLines.add(AcademyFont.of(Component.translatable("gui.academycraft.ability_developer.portable_too_weak")).getVisualOrderText());
                }
                double cost = learnCostFor(skill.getLevel());
                if (cost > 0) {
                    bodyLines.add(AcademyFont.of(Component.translatable("gui.academycraft.ability_developer.requires_energy", (int) cost)).getVisualOrderText());
                }
            }
        } else {
            int nextLevel = data.getLevel() + 1;
            icon = conditionIcon(Math.max(1, nextLevel));
            glow = false;
            showButton = kind != Kind.READONLY && data.canLevelUp();
            title = AcademyFont.bold(Component.translatable("gui.academycraft.ability_developer.level_up_title", nextLevel));
            double cost = data.hasCategory() ? levelUpCostFor(data.getLevel()) : 0;
            if (cost > 0) {
                bodyLines.add(AcademyFont.of(Component.translatable("gui.academycraft.ability_developer.requires_energy", (int) cost)).getVisualOrderText());
            }
        }

        drawActionIcon(graphics, cx - 25, iconTop, icon, glow);

        int textY = iconTop + 58;
        graphics.drawCenteredString(font, title, cx, textY, 0xFFFFFFFF);
        textY += 12;
        for (FormattedCharSequence line : bodyLines) {
            graphics.drawCenteredString(font, line, cx, textY, 0xAAFFFFFF);
            textY += font.lineHeight + 1;
        }

        if (!conditions.isEmpty()) {
            textY += 3;
            int step = 16;
            int startX = cx - (conditions.size() * step) / 2;
            for (int i = 0; i < conditions.size(); i++) {
                ConditionIcon c = conditions.get(i);
                int ix = startX + i * step;
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1f, 1f, 1f, c.accepted() ? 1f : 0.5f);
                graphics.blit(c.icon(), ix, textY, 14, 14, 0, 0, 32, 32, 32, 32);
                RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
                if (mouseX >= ix && mouseX <= ix + 14 && mouseY >= textY && mouseY <= textY + 14) {
                    // Mirrors DevConditionDep.getHintText: "<skill name>: X%" -- c.labelKey() alone
                    // is just the skill's own name key (no placeholder), so passing the percent to
                    // it directly was silently dropped; wrap both into a dedicated format string.
                    Component text = Component.translatable("gui.academycraft.ability_developer.requires_skill_exp",
                            Component.translatable(c.labelKey()), (int) (c.requiredExp() * 100));
                    graphics.renderTooltip(font, AcademyFont.of(text), mouseX, mouseY);
                }
            }
            textY += 18;
        }

        if (showButton) {
            modalButtonW = 56;
            modalButtonH = 20;
            modalButtonX = cx - modalButtonW / 2;
            modalButtonY = textY + 4;
            modalButtonHovered = mouseX >= modalButtonX && mouseX <= modalButtonX + modalButtonW
                    && mouseY >= modalButtonY && mouseY <= modalButtonY + modalButtonH;

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1f, 1f, 1f, modalButtonHovered ? 1f : 0.6f);
            graphics.blit(BUTTON, modalButtonX, modalButtonY, modalButtonW, modalButtonH, 0, 0, 64, 32, 64, 32);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            Component buttonLabel = Component.translatable(modal == ModalKind.SKILL
                    ? "gui.academycraft.ability_developer.learn_confirm"
                    : "gui.academycraft.ability_developer.level_up_confirm");
            graphics.drawCenteredString(font, AcademyFont.of(buttonLabel), cx, modalButtonY + (modalButtonH - 8) / 2, 0xFFFFFFFF);
        } else {
            modalButtonW = 0;
        }
    }

    private double learnCostFor(int skillLevel) {
        return switch (kind) {
            case BLOCK -> AbilityDeveloperBlockEntity.learnCost(machineCps, skillLevel);
            case PORTABLE -> DeveloperPortableItem.learnCost(skillLevel);
            case READONLY -> 0;
        };
    }

    private double levelUpCostFor(int currentLevel) {
        return switch (kind) {
            case BLOCK -> AbilityDeveloperBlockEntity.levelUpCost(machineCps, currentLevel);
            case PORTABLE -> DeveloperPortableItem.levelUpCost(currentLevel);
            case READONLY -> 0;
        };
    }

    private record ConditionIcon(ResourceLocation icon, boolean accepted, String labelKey, float requiredExp) {
    }

    private List<ConditionIcon> buildConditions(Skill skill, AbilityData data) {
        List<ConditionIcon> list = new ArrayList<>();
        if (skill.getParent() != null) {
            Skill p = skill.getParent();
            boolean accepted = data.isSkillLearned(p.getId()) && data.getSkillExp(p.getId()) >= skill.getParentRequiredExp();
            list.add(new ConditionIcon(p.getIconTexture(), accepted, p.getTranslationKey(), skill.getParentRequiredExp()));
        }
        for (Skill.Dependency dep : skill.getDependencies()) {
            boolean accepted = data.isSkillLearned(dep.skill().getId()) && data.getSkillExp(dep.skill().getId()) >= dep.requiredExp();
            list.add(new ConditionIcon(dep.skill().getIconTexture(), accepted, dep.skill().getTranslationKey(), dep.requiredExp()));
        }
        return list;
    }

    /** Mirrors {@code Common.drawActionIcon}: skill_back plate + icon + view-outline ring. */
    private void drawActionIcon(GuiGraphics graphics, int x, int y, ResourceLocation icon, boolean glow) {
        int backSize = 50, iconSize = 27, align = (backSize - iconSize) / 2;
        blit(graphics, SKILL_BACK, x, y, backSize, backSize, 128, 128);
        blit(graphics, icon, x + align, y + align, iconSize, iconSize, 32, 32);
        blit(graphics, glow ? VIEW_OUTLINE_GLOW : VIEW_OUTLINE, x, y, backSize, backSize, 128, 128);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 1) {
            // Right-click-drag pans the tree -- but not when it starts on top of a skill node (that
            // space is reserved for a future right-click node action, and it avoids swallowing what
            // would otherwise look like a left-click target under the cursor's neighbor).
            double[] local = toLocal(mouseX, mouseY);
            boolean overNode = false;
            for (NodeHit hit : nodeHits) {
                if (hit.isOver(local[0], local[1])) {
                    overNode = true;
                    break;
                }
            }
            if (modal == ModalKind.NONE && !overNode) {
                panning = true;
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }

        if (modal == ModalKind.WIRELESS) {
            int panelX = (width - WIRELESS_PANEL_W) / 2;
            int panelY = (height - WIRELESS_PANEL_H) / 2;
            boolean handled = wireless.mouseClicked(mouseX, mouseY,
                    panelX + WIRELESS_CONTENT_X, panelY + WIRELESS_CONTENT_Y, WIRELESS_CONTENT_W, WIRELESS_CONTENT_H,
                    (row, password) -> PacketDistributor.sendToServer(new ServerboundReceiverConnectPayload(pos, row.pos())),
                    () -> PacketDistributor.sendToServer(new ServerboundReceiverDisconnectPayload(pos)),
                    row -> "");
            if (!handled) {
                closeModal();
            }
            return true;
        }

        if (modal == ModalKind.PATH_CHOICE) {
            for (PathChoiceOption option : pathChoiceOptions) {
                if (option.isOver(mouseX, mouseY)) {
                    // Modal stays open (not dismissible) until AbilityData syncs back with the
                    // choice applied -- see tick()'s matching close condition below.
                    // "Keep" categories (Teleporter): the clicked path is KEPT, the other one is abandoned.
                    Category pathCat = pathCategory(data());
                    Skill.SkillPath abandoned = option.path();
                    if (pathCat.isPathChoiceKeeps()) {
                        abandoned = pathCat.getPathChoices().stream().filter(p -> p != option.path()).findFirst().orElse(option.path());
                    }
                    PacketDistributor.sendToServer(new ServerboundChoosePathPayload(abandoned));
                    break;
                }
            }
            return true;
        }

        if (modal != ModalKind.NONE) {
            if (modalButtonW > 0 && modalButtonHovered) {
                if (modal == ModalKind.SKILL && modalSkill != null) {
                    sendLearn(modalSkill.getId());
                } else if (modal == ModalKind.LEVEL) {
                    sendLevelUp();
                }
            }
            closeModal();
            return true;
        }

        if (kind == Kind.BLOCK) {
            int[] btn = machineButtonBounds();
            if (mouseX >= btn[0] && mouseX <= btn[0] + btn[2] && mouseY >= btn[1] && mouseY <= btn[1] + btn[3]) {
                openWirelessModal();
                return true;
            }
        }

        AbilityData data = data();
        double[] treeLocal = toLocal(mouseX, mouseY);
        for (NodeHit hit : nodeHits) {
            if (hit.isOver(treeLocal[0], treeLocal[1])) {
                openSkillModal(hit.skill());
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (panning && button == 1) {
            panOffsetX += dragX;
            panOffsetY += dragY;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 1) {
            panning = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        AbilityData data = data();
        boolean overTree = modal == ModalKind.NONE && consoleMode == ConsoleMode.NONE && data.hasCategory()
                && mouseX >= panelAreaX() && mouseX <= panelAreaX() + AREA_W
                && mouseY >= panelAreaY() && mouseY <= panelAreaY() + AREA_H;
        if (overTree && scrollY != 0) {
            zoom = Mth.clamp(zoom * Math.pow(ZOOM_STEP, scrollY), ZOOM_MIN, ZOOM_MAX);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (modal != ModalKind.NONE && modal != ModalKind.PATH_CHOICE && keyCode == InputConstants.KEY_ESCAPE) {
            closeModal();
            return true;
        }
        if (console != null && console.keyPressed(keyCode)) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (console != null && console.charTyped(codePoint)) {
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }
}
