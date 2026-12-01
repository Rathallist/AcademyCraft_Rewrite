package org.academycraft.academycraft.entity;

import javax.annotation.Nullable;
import java.util.UUID;

/** A humanoid mob drawn with a player's skin (clones, the vacant body left behind during possession). */
public interface SkinnedHumanoid {

    /** Whose skin to wear, or {@code null} for the default skin. */
    @Nullable
    UUID getSkinOwner();
}
