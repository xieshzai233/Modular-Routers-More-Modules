package io.github.xieshzai233.routerlogistics.client;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;

/** Kept out of common payload initialization on dedicated servers. */
public final class JournalClient {
    private JournalClient() {}

    public static void receive(CompoundTag view) {
        if (Minecraft.getInstance().screen instanceof LogisticsModuleScreen screen) screen.acceptJournal(view);
    }
}
