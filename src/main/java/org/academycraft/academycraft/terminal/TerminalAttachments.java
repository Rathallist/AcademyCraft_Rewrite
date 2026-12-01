package org.academycraft.academycraft.terminal;

import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.academycraft.academycraft.Academycraft;

/** Data attachment backing {@link TerminalData}. Same pattern as {@code ability.ModAttachments}. */
public final class TerminalAttachments {

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Academycraft.MODID);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<TerminalData>> TERMINAL_DATA =
            ATTACHMENT_TYPES.register("terminal_data", () -> AttachmentType.builder(TerminalData::new)
                    .serialize(TerminalData.CODEC)
                    .sync(TerminalData.STREAM_CODEC)
                    .copyOnDeath() // Installed terminal + apps survive death (user request 2026-11-11).
                    .build());

    // Unlocked Misaka Cloud pages (see CloudUnlocks) -- persisted, synced, kept on death.
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<CloudUnlocks.Data>> CLOUD_UNLOCKS =
            ATTACHMENT_TYPES.register("cloud_unlocks", () -> AttachmentType.builder(CloudUnlocks.Data::new)
                    .serialize(CloudUnlocks.Data.CODEC)
                    .sync(CloudUnlocks.Data.STREAM_CODEC)
                    .copyOnDeath()
                    .build());

    private TerminalAttachments() {
    }
}
