package org.academycraft.academycraft.client.render.arc;

/**
 * Lazily-built pool of pregenerated {@link ArcGeometry.Arc} templates, matching the original's
 * {@code ArcPatterns.weakArc} (the only pattern Electromaster's Arc Generation skill uses):
 * {@code branchFactor=0.15, passes=6, maxOffset=1.1}, 20 variants each generated at a fixed
 * template length of 20 (real per-cast range, 6-15, is always shorter -- the renderer clips
 * segments past the real range rather than regenerating geometry per cast, same reuse-a-pool
 * reasoning as the original: fractal generation is comparatively expensive, a short-lived cosmetic
 * effect doesn't need a fresh tree every time).
 */
public final class ArcPatterns {

    private static final int COUNT = 20;
    private static final double TEMPLATE_LENGTH = 20.0;

    private static ArcGeometry.Arc[] weakArc;

    public static ArcGeometry.Arc[] weak() {
        if (weakArc == null) {
            ArcGeometry factory = new ArcGeometry();
            factory.branchFactor = 0.15;
            factory.passes = 6;
            factory.maxOffset = 1.1;

            ArcGeometry.Arc[] arcs = new ArcGeometry.Arc[COUNT];
            for (int i = 0; i < COUNT; i++) {
                arcs[i] = factory.generate(TEMPLATE_LENGTH);
            }
            weakArc = arcs;
        }
        return weakArc;
    }

    private static ArcGeometry.Arc[] thinArc;

    /** The original's {@code EntitySurroundArc.ArcType.THIN} pool (widthShrink 0.9, maxOffset 0.8,
     *  passes 3, width 0.2, branchFactor 0.7, 10 templates of length 1.5-2) -- the small crackling
     *  arcs of {@code EntityIntensifyEffect}, drawn at 0.3 scale around the body. */
    public static ArcGeometry.Arc[] thin() {
        if (thinArc == null) {
            ArcGeometry factory = new ArcGeometry();
            factory.widthShrink = 0.9;
            factory.maxOffset = 0.8;
            factory.passes = 3;
            factory.width = 0.2;
            factory.branchFactor = 0.7;
            java.util.Random rand = new java.util.Random();
            ArcGeometry.Arc[] arcs = new ArcGeometry.Arc[10];
            for (int i = 0; i < arcs.length; i++) {
                arcs[i] = factory.generate(1.5 + rand.nextDouble() * 0.5);
            }
            thinArc = arcs;
        }
        return thinArc;
    }

    private ArcPatterns() {
    }
}
