package org.academycraft.academycraft.client.render.arc;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Generates a jagged, occasionally-branching "lightning arc" as a flat list of variable-width
 * segments, in local space (X = along the arc's length, Y/Z = perpendicular wiggle) -- the caller
 * (a {@code client.render.ArcEffectEntityRenderer}) transforms that local space into world space
 * using whatever direction the arc should point.
 * <p>
 * Same idea and same tunable parameters as the original's
 * {@code cn.academy.client.render.util.ArcFactory} (recursive midpoint displacement + random
 * branching, offset halving each level), <b>not</b> a byte-exact port of its bookkeeping: the
 * original built its subdivision via a flip-flopping pair of {@code List<List<Segment>>} fields
 * mutated in place while being iterated by index (branches appended mid-loop get immediately
 * {@code buffer.clear()}'d by the very next iteration of that same loop before ever being drawn,
 * as far as this reading of it goes) -- translating that quirk exactly wasn't worth chasing since
 * the visual target is "a real jagged branching glowing line using the real texture", not a
 * bit-identical fractal. This is a straightforward correct recursive version instead: each level
 * displaces the midpoint sideways (perpendicular to the base X axis, same as the original), halves
 * the offset, and recurses; each node also has an independent chance to spawn one short branch
 * segment. The base parameters (branch chance, pass/recursion count, offset, width, per-level width
 * and alpha falloff) are copied from {@link ArcPatterns}' {@code weak()} pool, matching
 * {@code ArcPatterns.weakArc} in the original.
 */
public final class ArcGeometry {

    public record Segment(Vec3 start, double startWidth, Vec3 end, double endWidth, double alpha) {
    }

    public static final class Arc {
        public final List<Segment> segments;
        public final double length;

        Arc(List<Segment> segments, double length) {
            this.segments = segments;
            this.length = length;
        }
    }

    private final Random rand = new Random();

    public double width = 0.1;
    public double lengthShrink = 0.7;
    public double alphaShrink = 0.9;
    public int passes = 6;
    public double maxOffset = 1.5;
    public double branchFactor = 0.4;
    public double widthShrink = 0.7;

    public Arc generate(double length) {
        List<Segment> out = new ArrayList<>();
        subdivide(out, new Vec3(0, 0, 0), width, new Vec3(length, 0, 0), width, 1.0, maxOffset, passes);
        return new Arc(out, length);
    }

    private void subdivide(List<Segment> out, Vec3 start, double startWidth, Vec3 end, double endWidth,
                            double alpha, double offset, int depth) {
        if (depth <= 0) {
            out.add(new Segment(start, startWidth, end, endWidth, alpha));
            return;
        }

        Vec3 midBase = start.add(end).scale(0.5);
        float theta = rand.nextFloat() * (float) (Math.PI * 2);
        double off = rand.nextFloat() * offset;
        Vec3 mid = new Vec3(midBase.x, midBase.y + off * Math.sin(theta), midBase.z + off * Math.cos(theta));
        double midWidth = (startWidth + endWidth) / 2;

        subdivide(out, start, startWidth, mid, midWidth, alpha, offset / 2, depth - 1);
        subdivide(out, mid, midWidth, end, endWidth, alpha, offset / 2, depth - 1);

        if (rand.nextDouble() < branchFactor) {
            Vec3 dir = randomRotate(mid.subtract(start).scale(lengthShrink), 10f);
            double branchWidth = midWidth * widthShrink;
            subdivide(out, mid, branchWidth, mid.add(dir), branchWidth, alpha * alphaShrink, offset / 2, depth - 1);
        }
    }

    /** Small random pitch/yaw/roll jitter, matching the original's own {@code randomRotate} helper. */
    private Vec3 randomRotate(Vec3 dir, float rangeDegrees) {
        float ay = (rand.nextFloat() * 2 - 1) * rangeDegrees;
        float ap = (rand.nextFloat() * 2 - 1) * rangeDegrees;
        float ar = (rand.nextFloat() * 2 - 1) * rangeDegrees;
        Vec3 v = dir.yRot((float) Math.toRadians(ay));
        v = v.xRot((float) Math.toRadians(ap));
        v = v.zRot((float) Math.toRadians(ar));
        return v;
    }
}
