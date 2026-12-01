package org.academycraft.academycraft.implant;

import java.util.Locale;

/** Body-part implant slots (Phase 5c, user choice 2026-11-15): one implant per part. Saved by name. */
public enum ImplantSlot {
    BRAIN, EYES, SPINE, TORSO, ARMS, LEGS, SKIN;

    public String langKey() {
        return "implant.academycraft.slot." + name().toLowerCase(Locale.ROOT);
    }
}
