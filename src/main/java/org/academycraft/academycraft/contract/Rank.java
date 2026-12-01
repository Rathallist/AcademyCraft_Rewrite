package org.academycraft.academycraft.contract;

/**
 * Network Terminal Security Rank (canon: a device/person only accesses terminals of its own rank or lower):
 * D cellphones < C library/homes < B teachers < A research labs < S General Board. The player's rank comes from
 * their BEST per-city good reputation (user decision 2026-11-14); it gates which missions they may take (and later
 * shops / Power Curriculum).
 */
public enum Rank {
    D(0), C(100), B(300), A(700), S(1500);

    public final int goodRepNeeded;

    Rank(int goodRepNeeded) {
        this.goodRepNeeded = goodRepNeeded;
    }

    public static Rank of(int bestGoodRep) {
        Rank r = D;
        for (Rank k : values()) {
            if (bestGoodRep >= k.goodRepNeeded) {
                r = k;
            }
        }
        return r;
    }

    public Rank next() {
        return this == S ? S : values()[ordinal() + 1];
    }

    public boolean atLeast(Rank other) {
        return ordinal() >= other.ordinal();
    }
}
