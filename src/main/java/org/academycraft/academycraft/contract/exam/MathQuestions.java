package org.academycraft.academycraft.contract.exam;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.util.RandomSource;

/**
 * Procedurally generated math questions (so no two exams share the same numbers), by exam difficulty 1 (rank D) to
 * 5 (rank S). Wrong answers are the usual mistakes (off by one step, sign slips, forgetting a factor) padded with
 * nearby values. Every generator is exact integer math, so the "correct" answer is always really correct.
 */
public final class MathQuestions {

    private MathQuestions() {
    }

    public static ExamQuestion.Template generate(int difficulty, RandomSource r) {
        return switch (Math.max(1, Math.min(5, difficulty))) {
            case 1 -> pick(r, MathQuestions::add, MathQuestions::sub, MathQuestions::times);
            case 2 -> pick(r, MathQuestions::bigTimes, MathQuestions::percent, MathQuestions::precedence, MathQuestions::divide);
            case 3 -> pick(r, MathQuestions::linear, MathQuestions::square, MathQuestions::hypotenuse, MathQuestions::triangle);
            case 4 -> pick(r, MathQuestions::derivative, MathQuestions::choose, MathQuestions::quadratic, MathQuestions::power);
            default -> pick(r, MathQuestions::integral, MathQuestions::modPow, MathQuestions::series, MathQuestions::determinant, MathQuestions::dice);
        };
    }

    @SafeVarargs
    private static ExamQuestion.Template pick(RandomSource r, Function<RandomSource, ExamQuestion.Template>... gens) {
        return gens[r.nextInt(gens.length)].apply(r);
    }

    private static int between(RandomSource r, int lo, int hi) {
        return lo + r.nextInt(hi - lo + 1);
    }

    /** Correct answer first, then 3 distinct wrong ones: the given mistakes first, then nearby values. */
    private static ExamQuestion.Template q(int difficulty, String text, long correct, RandomSource r, long... mistakes) {
        Set<Long> wrong = new LinkedHashSet<>();
        for (long m : mistakes) {
            if (m != correct && wrong.size() < 3) {
                wrong.add(m);
            }
        }
        long spread = Math.max(2, Math.abs(correct) / 10);
        while (wrong.size() < 3) {
            long d = 1 + r.nextInt((int) Math.min(Integer.MAX_VALUE - 1, spread));
            long v = r.nextBoolean() ? correct + d : correct - d;
            if (v != correct) {
                wrong.add(v);
            }
        }
        List<String> answers = new ArrayList<>();
        answers.add(Long.toString(correct));
        wrong.forEach(w -> answers.add(Long.toString(w)));
        return new ExamQuestion.Template("math", difficulty, text, List.copyOf(answers));
    }

    private static ExamQuestion.Template text(int difficulty, String text, String correct, String... wrong) {
        List<String> answers = new ArrayList<>();
        answers.add(correct);
        for (String w : wrong) {
            if (!answers.contains(w) && answers.size() < 4) {
                answers.add(w);
            }
        }
        return new ExamQuestion.Template("math", difficulty, text, List.copyOf(answers));
    }

    // ---- difficulty 1 ----

    private static ExamQuestion.Template add(RandomSource r) {
        int a = between(r, 17, 89), b = between(r, 17, 89);
        return q(1, a + " + " + b + " = ?", a + b, r, a + b + 10, a + b - 10, a + b + 1);
    }

    private static ExamQuestion.Template sub(RandomSource r) {
        int a = between(r, 50, 150), b = between(r, 12, 49);
        return q(1, a + " − " + b + " = ?", a - b, r, a - b + 10, a - b - 10, a - b + 2);
    }

    private static ExamQuestion.Template times(RandomSource r) {
        int a = between(r, 3, 12), b = between(r, 6, 12);
        return q(1, a + " × " + b + " = ?", (long) a * b, r, (long) a * (b + 1), (long) (a - 1) * b, (long) a * b + 2);
    }

    // ---- difficulty 2 ----

    private static ExamQuestion.Template bigTimes(RandomSource r) {
        int a = between(r, 13, 49), b = between(r, 11, 29);
        long c = (long) a * b;
        return q(2, a + " × " + b + " = ?", c, r, c + 10, c - a, c + b);
    }

    private static ExamQuestion.Template percent(RandomSource r) {
        int[] ps = {5, 10, 15, 20, 25, 30, 40, 60, 75};
        int p = ps[r.nextInt(ps.length)];
        int n = 20 * between(r, 2, 30); // p% of a multiple of 20 is always whole for these p
        long c = (long) p * n / 100;
        return q(2, "What is " + p + "% of " + n + "?", c, r, (long) n * p / 10, c + p, n - c);
    }

    private static ExamQuestion.Template precedence(RandomSource r) {
        int a = between(r, 2, 20), b = between(r, 2, 9), c = between(r, 2, 9);
        long right = a + (long) b * c;
        long leftToRight = (long) (a + b) * c;
        return q(2, a + " + " + b + " × " + c + " = ?", right, r, leftToRight, right + c, (long) a * b + c);
    }

    private static ExamQuestion.Template divide(RandomSource r) {
        int b = between(r, 3, 15), c = between(r, 6, 25);
        int a = b * c;
        return q(2, a + " ÷ " + b + " = ?", c, r, c + 1, c - 1, a - b);
    }

    // ---- difficulty 3 ----

    private static ExamQuestion.Template linear(RandomSource r) {
        int a = between(r, 2, 9), x = between(r, -12, 15), b = between(r, -20, 20);
        if (x == 0) {
            x = 7;
        }
        int c = a * x + b;
        String bs = b >= 0 ? " + " + b : " − " + (-b);
        return q(3, "Solve for x:  " + a + "x" + bs + " = " + c, x, r, -x, (c + b) / Math.max(1, a), x + 1);
    }

    private static ExamQuestion.Template square(RandomSource r) {
        int n = between(r, 11, 29);
        return q(3, n + "² = ?", (long) n * n, r, 2L * n, (long) n * n + 10, (long) (n - 1) * (n + 1));
    }

    private static ExamQuestion.Template hypotenuse(RandomSource r) {
        int[][] triples = {{3, 4, 5}, {5, 12, 13}, {8, 15, 17}, {7, 24, 25}, {20, 21, 29}};
        int[] t = triples[r.nextInt(triples.length)];
        int k = t[0] == 3 ? between(r, 1, 6) : between(r, 1, 2);
        int a = t[0] * k, b = t[1] * k, c = t[2] * k;
        return q(3, "A right triangle has legs " + a + " and " + b + ". How long is its hypotenuse?", c, r,
                a + b, c + 1, (long) Math.max(a, b) + 1);
    }

    private static ExamQuestion.Template triangle(RandomSource r) {
        int base = 2 * between(r, 3, 15), h = between(r, 4, 20);
        long area = (long) base * h / 2;
        return q(3, "Area of a triangle with base " + base + " and height " + h + "?", area, r, (long) base * h,
                area + h, (long) base + h);
    }

    // ---- difficulty 4 ----

    private static ExamQuestion.Template derivative(RandomSource r) {
        int a = between(r, 2, 6), b = between(r, -9, 9), c = between(r, -9, 9), k = between(r, -4, 5);
        long d = 2L * a * k + b; // f'(x) = 2ax + b
        long f = (long) a * k * k + (long) b * k + c;
        String bs = b == 0 ? "" : b > 0 ? " + " + b + "x" : " − " + (-b) + "x";
        String cs = c == 0 ? "" : c > 0 ? " + " + c : " − " + (-c);
        return q(4, "f(x) = " + a + "x²" + bs + cs + ". What is f′(" + k + ")?", d, r, f, (long) a * k + b, 2L * a * k);
    }

    private static ExamQuestion.Template choose(RandomSource r) {
        int n = between(r, 5, 10), k = between(r, 2, 3);
        long c = binom(n, k);
        long perm = 1;
        for (int i = 0; i < k; i++) {
            perm *= n - i;
        }
        return q(4, "In how many ways can you choose " + k + " students out of " + n + " (order doesn't matter)?",
                c, r, perm, binom(n, k + 1) == c ? c + n : binom(n, k + 1), (long) n * k);
    }

    private static long binom(int n, int k) {
        long c = 1;
        for (int i = 0; i < k; i++) {
            c = c * (n - i) / (i + 1);
        }
        return c;
    }

    private static ExamQuestion.Template quadratic(RandomSource r) {
        int p = between(r, 1, 9), q = between(r, 1, 9);
        if (p == q) {
            q = p + 1;
        }
        int s = p + q, prod = p * q; // x² − sx + prod = (x − p)(x − q)
        String text = "Which are the solutions of  x² − " + s + "x + " + prod + " = 0 ?";
        int lo = Math.min(p, q), hi = Math.max(p, q);
        return text(4, text, "x = " + lo + " or x = " + hi, "x = −" + lo + " or x = −" + hi,
                "x = " + (lo + 1) + " or x = " + (hi + 1), "x = 1 or x = " + prod,
                "x = " + s + " or x = " + prod);
    }

    private static ExamQuestion.Template power(RandomSource r) {
        int e = between(r, 7, 16);
        long v = 1L << e;
        return q(4, "2^" + e + " = ?", v, r, v / 2, v * 2, 2L * e);
    }

    // ---- difficulty 5 ----

    private static ExamQuestion.Template integral(RandomSource r) {
        int b = 3 * between(r, 1, 4), a = between(r, 1, 5);
        long v = (long) b * a * a * a / 3; // ∫0..a b·x² dx = b·a³/3
        return q(5, "∫ from 0 to " + a + " of " + b + "x² dx = ?", v, r, (long) b * a * a * a, 2L * b * a,
                (long) b * a * a / 2);
    }

    private static ExamQuestion.Template modPow(RandomSource r) {
        int[] mods = {5, 7, 9, 11, 13};
        int m = mods[r.nextInt(mods.length)], base = between(r, 2, 6), e = between(r, 5, 12);
        long v = 1;
        for (int i = 0; i < e; i++) {
            v = v * base % m;
        }
        long wrong1 = (v + 1) % m, wrong2 = (v + m - 1) % m, wrong3 = (long) base * e % m;
        return q(5, "What is the remainder of " + base + "^" + e + " divided by " + m + "?", v, r, wrong1, wrong2, wrong3);
    }

    private static ExamQuestion.Template series(RandomSource r) {
        int n = between(r, 20, 150);
        long v = (long) n * (n + 1) / 2;
        return q(5, "1 + 2 + 3 + … + " + n + " = ?", v, r, (long) n * n / 2, (long) n * (n - 1) / 2, v + n);
    }

    private static ExamQuestion.Template determinant(RandomSource r) {
        int a = between(r, -6, 9), b = between(r, -6, 9), c = between(r, -6, 9), d = between(r, -6, 9);
        long det = (long) a * d - (long) b * c;
        return q(5, "Determinant of the matrix [[" + a + ", " + b + "], [" + c + ", " + d + "]] ?", det, r,
                (long) a * d + (long) b * c, (long) b * c - (long) a * d, (long) a * b - (long) c * d);
    }

    private static ExamQuestion.Template dice(RandomSource r) {
        int s = between(r, 3, 11);
        int ways = 6 - Math.abs(7 - s); // two fair dice summing to s
        String correct = frac(ways, 36);
        return text(5, "Two fair dice are rolled. What is the probability that they sum to " + s + "?", correct,
                frac(ways + 1, 36), frac(1, 11), frac(ways, 12), frac(Math.max(1, ways - 1), 36));
    }

    private static String frac(int n, int d) {
        int g = gcd(n, d);
        return (n / g) + "/" + (d / g);
    }

    private static int gcd(int a, int b) {
        return b == 0 ? a : gcd(b, a % b);
    }
}
