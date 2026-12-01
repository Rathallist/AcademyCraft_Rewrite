package org.academycraft.academycraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import org.academycraft.academycraft.client.screen.AbilityDeveloperScreen;

/**
 * Small client-only entry points called from common {@code Item}/{@code Block} classes, always
 * from inside an {@code if (level.isClientSide())} branch -- kept in the {@code client} package
 * (like {@link ClientPayloadHandler}/{@link FreqTransmitterController}) so every reference to
 * {@code Screen} subclasses stays out of code a dedicated server could ever execute, even though
 * the branch guard alone is already sufficient (this is a plain conditional call, not a lambda
 * captured into a common-loaded registration table -- see {@link ClientPayloadHandler}'s class doc
 * for the actual crash that pattern caused).
 */
public final class ClientItemActions {

    private ClientItemActions() {
    }

    public static void openPortableDeveloper(InteractionHand hand) {
        Minecraft.getInstance().setScreen(new AbilityDeveloperScreen(hand));
    }
}
