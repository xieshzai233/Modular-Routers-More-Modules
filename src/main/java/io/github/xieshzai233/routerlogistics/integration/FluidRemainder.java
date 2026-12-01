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

    /** The balance is a full FluidStack codec payload; the amount is set on its own "Amount" key. */
    static void storeAmount(CompoundTag state, CompoundTag template, int amount) {
        if (amount <= 0) { state.remove(RETURN_ONLY); return; }
        var balance = template.copy();
        balance.putLong("Amount", amount);
        state.put(RETURN_ONLY, balance);
    }

    /** Tolerates balances written by pre-0.6.2 builds, which stored the amount as a lowercase "amount" int. */
    static long storedAmount(CompoundTag balance) {
        return balance.contains("Amount", Tag.TAG_ANY_NUMERIC) ? balance.getLong("Amount") : balance.getInt("amount");
    }

    static void addNotes(net.minecraft.world.item.ItemStack stack, java.util.List<net.minecraft.network.chat.Component> lines) {
        var state = SettingsStore.state(stack);
        for (String key : new String[]{LEGACY, RETURN_ONLY}) {
            var sample = state.getCompound(key);
            if (!sample.isEmpty()) lines.add(net.minecraft.network.chat.Component.translatable(
                    "item.mr_more_modules.fluid_distribution_module." + (key.equals(LEGACY) ? "legacy_balance" : "return_balance"),
                    storedAmount(sample), sample.getString("id")).withStyle(net.minecraft.ChatFormatting.YELLOW));
        }
    }

    static void tryReturn(me.desht.modularrouters.block.tile.ModularRouterBlockEntity router,
                          net.minecraft.server.level.ServerLevel level, net.minecraft.world.item.ItemStack stack, CompoundTag state) {
        if (!canReturn(stack.getCount(), stack.getMaxStackSize(), state)) return;
        var sample = state.getCompound(RETURN_ONLY);
        var balance = io.github.xieshzai233.routerlogistics.logic.TransferProbe.read(io.github.xieshzai233.routerlogistics.logic.TransferProbe.Op.FLUID_REMAINDER_DECODING, () -> {
            // One-time migration: an old lowercase "amount" beside an absent codec "Amount" is repaired in place.
            if (sample.contains("amount", Tag.TAG_ANY_NUMERIC) && !sample.contains("Amount", Tag.TAG_ANY_NUMERIC)) {
                sample.putLong("Amount", sample.getInt("amount"));
            }
            return net.neoforged.neoforge.fluids.FluidStack.parseOptional(level.registryAccess(), sample);
        }, net.neoforged.neoforge.fluids.FluidStack.EMPTY);
        if (balance.isEmpty()) return;
        var item = io.github.xieshzai233.routerlogistics.logic.TransferProbe.read(io.github.xieshzai233.routerlogistics.logic.TransferProbe.Op.REFUND_BUFFER, router::getFluidHandler, null);
        if (item == null) return;
        var buffer = FluidTransfer.buffer(router, item);
        var result = io.github.xieshzai233.routerlogistics.logic.FluidPass.refund(balance.getAmount(),
                amount -> buffer.fill(balance.copyWithAmount(amount), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE),
                amount -> buffer.fill(balance.copyWithAmount(amount), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE));
        storeAmount(state, sample, (int) Math.min(Integer.MAX_VALUE, result.remaining()));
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
