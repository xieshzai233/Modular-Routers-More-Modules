package io.github.xieshzai233.routerlogistics.integration;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** Keep legacy balances as evidence: any old stack may be a fragment of a prior split. */
final class FluidRemainder {
    static final String LEGACY = "held_fluid";
    static final String RETURN_ONLY = "fluid_to_return";

    private FluidRemainder() {}

    static boolean canRun(int count) {
        return count == 1;
    }

    static boolean canReturn(int count, int maxStackSize, CompoundTag state) {
        return canRun(count) && maxStackSize == 1 && state.contains(RETURN_ONLY);
    }

    static void storeAmount(CompoundTag state, CompoundTag template, int amount) {
        if (amount <= 0) { state.remove(RETURN_ONLY); return; }
        var balance = template.copy();
        balance.putInt("amount", amount);
        state.put(RETURN_ONLY, balance);
    }

    static void addNotes(net.minecraft.world.item.ItemStack stack, java.util.List<net.minecraft.network.chat.Component> lines) {
        var state = SettingsStore.state(stack);
        for (String key : new String[]{LEGACY, RETURN_ONLY}) {
            var sample = state.getCompound(key);
            if (!sample.isEmpty()) lines.add(net.minecraft.network.chat.Component.translatable(
                    "item.mr_more_modules.fluid_distribution_module." + (key.equals(LEGACY) ? "legacy_balance" : "return_balance"),
                    sample.getInt("amount"), sample.getString("id")).withStyle(net.minecraft.ChatFormatting.YELLOW));
        }
    }

    static void tryReturn(me.desht.modularrouters.block.tile.ModularRouterBlockEntity router,
                          net.minecraft.server.level.ServerLevel level, net.minecraft.world.item.ItemStack stack, CompoundTag state) {
        if (!canReturn(stack.getCount(), stack.getMaxStackSize(), state)) return;
        var sample = state.getCompound(RETURN_ONLY);
        var balance = io.github.xieshzai233.routerlogistics.logic.TransferProbe.read(io.github.xieshzai233.routerlogistics.logic.TransferProbe.Op.FLUID_REMAINDER_DECODING, () ->
                net.neoforged.neoforge.fluids.FluidStack.parseOptional(level.registryAccess(), sample),
                net.neoforged.neoforge.fluids.FluidStack.EMPTY);
        if (balance.isEmpty()) return;
        var item = io.github.xieshzai233.routerlogistics.logic.TransferProbe.read(io.github.xieshzai233.routerlogistics.logic.TransferProbe.Op.REFUND_BUFFER, router::getFluidHandler, null);
        if (item == null) return;
        var buffer = FluidTransfer.buffer(router, item);
        var result = io.github.xieshzai233.routerlogistics.logic.FluidPass.refund(balance.getAmount(),
                amount -> buffer.fill(balance.copyWithAmount(amount), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE),
                amount -> buffer.fill(balance.copyWithAmount(amount), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE));
        storeAmount(state, sample, result.remaining());
        if (result.fault() != null) TransferJournal.fault(router, state, TransferJournal.origin(router), null, null,
                me.desht.modularrouters.logic.settings.TransferDirection.TO_ROUTER, "fluid",
                io.github.xieshzai233.routerlogistics.logic.TransferSettlement.Stage.REFUND_UNKNOWN,
                sample::copy, result.uncertainOffer(), result.fault());
    }

    static void store(CompoundTag state, Tag remainder) {
        if (remainder instanceof CompoundTag compound && compound.isEmpty()) state.remove(RETURN_ONLY);
        else state.put(RETURN_ONLY, remainder.copy());
    }
}
