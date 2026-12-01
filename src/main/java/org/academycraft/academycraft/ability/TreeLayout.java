package org.academycraft.academycraft.ability;

import java.util.List;
import javax.annotation.Nullable;

/**
 * How a category's skill tree is decorated in the Ability Developer -- per category (2026-11-15):
 * <ul>
 *   <li>RADIAL (Electromaster): one ellipse per level around the root, section dividers, labels past the outer ring.
 *   Node placement helpers {@link #placeX}/{@link #placeY} use the same ring radii.</li>
 *   <li>HORIZONTAL (Vector Manipulation, user: "more a tree... start from the left and go toward the right"): one
 *   column per level ({@link #columnX}, faint vertical lines + the level number on top), section labels at fixed
 *   points ({@link #pointLabels}). Nodes are placed by the category's registration code.</li>
 * </ul>
 * Node POSITIONS live on the skills (Skill#setPosition); all coordinates are tree-local (canvas centre 128,72).
 */
public record TreeLayout(Style style, float[] ringRadiusX, float[] ringRadiusY, List<Divider> dividers, List<Label> labels,
                         @Nullable float[] columnX, float columnTop, float columnBottom, List<PointLabel> pointLabels) {

    public enum Style { RADIAL, HORIZONTAL }

    public static final float CENTER_X = 128f, CENTER_Y = 72f, WIDGET_HALF = 12f;

    public record Divider(double angleDeg, int outerLevel) {
    }

    public record Label(String key, double angleDeg) {
    }

    /** A label centred at a tree-local point (horizontal style). */
    public record PointLabel(String key, float x, float y) {
    }

    public static TreeLayout radial(float[] ringRadiusX, float[] ringRadiusY, List<Divider> dividers, List<Label> labels) {
        return new TreeLayout(Style.RADIAL, ringRadiusX, ringRadiusY, dividers, labels, null, 0, 0, List.of());
    }

    public static TreeLayout horizontal(float[] columnX, float columnTop, float columnBottom, List<PointLabel> labels) {
        return new TreeLayout(Style.HORIZONTAL, new float[6], new float[6], List.of(), List.of(), columnX, columnTop, columnBottom, labels);
    }

    /** Placement radius for a node of {@code level}: the middle of its ring band. */
    public float placeRadiusX(int level) {
        return (ringRadiusX[level - 1] + ringRadiusX[level]) / 2f;
    }

    public float placeRadiusY(int level) {
        return (ringRadiusY[level - 1] + ringRadiusY[level]) / 2f;
    }

    /** Top-left widget position for a node of {@code level} at {@code angleDeg}. */
    public float placeX(int level, double angleDeg) {
        return (float) (CENTER_X + placeRadiusX(level) * Math.cos(Math.toRadians(angleDeg))) - WIDGET_HALF;
    }

    public float placeY(int level, double angleDeg) {
        return (float) (CENTER_Y + placeRadiusY(level) * Math.sin(Math.toRadians(angleDeg))) - WIDGET_HALF;
    }

    /** Electromaster's layout -- the exact values the developer screen hard-coded before (unchanged). */
    public static final TreeLayout ELECTROMASTER = radial(
            new float[]{0, 25, 190, 270, 340, 400},
            new float[]{0, 22, 130, 180, 220, 260},
            List.of(new Divider(-30, 5), new Divider(90, 5), new Divider(210, 5)),
            List.of(new Label("gui.academycraft.ability_developer.path_choice.electrokinetic", -90),
                    new Label("gui.academycraft.ability_developer.path_choice.magnetism", 30),
                    new Label("gui.academycraft.ability_developer.path_choice.body_electric", 150)));
}
