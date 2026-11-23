package io.github.xieshzai233.routerlogistics.integration;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Payload registration for the module settings screen. */
public final class LogisticsNetwork {
    private LogisticsNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("2")
                .playToServer(SettingsPayload.TYPE, SettingsPayload.CODEC, SettingsPayload::handle)
                .playToServer(JournalPayload.TYPE, JournalPayload.CODEC, JournalPayload::handle)
                .playToClient(JournalPayload.Reply.TYPE, JournalPayload.Reply.CODEC, JournalPayload.Reply::handle);
    }
}
