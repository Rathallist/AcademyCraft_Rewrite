package org.academycraft.academycraft.contract;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.RandomSource;

/**
 * A city's mission board: {@link #SIZE} offers per in-game day, deterministic from (city, day) so the server can
 * rebuild any offer on accept without storing boards. Rewards scale with the tier (required rank).
 */
public final class MissionBoard {

    public static final int SIZE = 6;

    public record Offer(int index, long offerId, Mission.Type type, Rank tier, int needed, int credits, int reputation) {
    }

    public static long day(long gameTime) {
        return gameTime / 24000L;
    }

    public static List<Offer> offers(long cityId, long day) {
        RandomSource r = RandomSource.create(cityId * 0x9E3779B97F4A7C15L + day * 0x632BE59BD9B4E019L);
        List<Offer> list = new ArrayList<>(SIZE);
        for (int i = 0; i < SIZE; i++) {
            Mission.Type type = Mission.Type.values()[r.nextInt(Mission.Type.values().length)];
            // Tier: mostly low, some high (D 35%, C 25%, B 20%, A 12%, S 8%); clearing a semi-ruin is B+.
            float t = r.nextFloat();
            int tier = t < 0.35f ? 0 : t < 0.60f ? 1 : t < 0.80f ? 2 : t < 0.92f ? 3 : 4;
            if (type == Mission.Type.CLEAR_SEMI) {
                tier = Math.max(tier, 2);
            }
            int k = tier + 1;
            int needed;
            int credits;
            int rep;
            switch (type) {
                case DESTROY_ROBOTS -> {
                    needed = 4 + 3 * tier + r.nextInt(3);
                    credits = 90 * k + 10 * needed;
                    rep = 8 * k;
                }
                case RETRIEVE -> {
                    needed = 2 + tier;
                    credits = 80 * k;
                    rep = 8 * k;
                }
                case DELIVER -> {
                    needed = 1;
                    credits = 140 * k;
                    rep = 12 * k;
                }
                default -> { // CLEAR_SEMI
                    needed = 1;
                    credits = 500 * k;
                    rep = 35 * k;
                }
            }
            long offerId = cityId * 31 + day * 1009 + i;
            list.add(new Offer(i, offerId, type, Rank.values()[tier], needed, credits, rep));
        }
        return list;
    }

    private MissionBoard() {
    }
}
