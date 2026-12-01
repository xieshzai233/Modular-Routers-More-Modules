package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.logic.PlayerPowerTransfer;
import io.github.xieshzai233.routerlogistics.logic.TransferProbe;
import io.github.xieshzai233.routerlogistics.logic.TransferSettlement;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.WeakHashMap;
import me.desht.modularrouters.ModularRouters;
import me.desht.modularrouters.ModularRoutersTags;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.core.ModItems;
import me.desht.modularrouters.logic.compiled.CompiledModule;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;

final class PlayerPowerLogic extends CompiledModule {
    // Server-thread-only. Weak keys avoid retaining unloaded router block entities.
    private static final Map<ModularRouterBlockEntity, PlayerPowerTransfer.Budget> BUDGETS = new WeakHashMap<>();
    private static final Map<TransferSettlement.Stage, Long> LOGGED_AT = new ConcurrentHashMap<>();
    private final ItemStack moduleStack;
    private final PlayerPowerModule powerModule;
    private int cursor;

    PlayerPowerLogic(ModularRouterBlockEntity router, ItemStack stack) {
        super(router, stack);
        moduleStack = stack;
        powerModule = (PlayerPowerModule) stack.getItem();
    }

    // Settings hidden by the new GUI must not silently affect old installed modules.
    @Override public boolean checkRedstone(boolean powered, boolean pulsed) { return true; }
    @Override public me.desht.modularrouters.logic.settings.ModuleTermination termination() {
        return me.desht.modularrouters.logic.settings.ModuleTermination.NONE;
    }

    @Override public boolean shouldExecute() {
        return PlayerPowerSettings.read(moduleStack) != 0 && powerModule.getOwnerProfile(moduleStack).isPresent();
    }

    @Override public boolean execute(ModularRouterBlockEntity router) {
        if (!(router.getLevel() instanceof ServerLevel level) || router.getUpgradeCount(ModItems.ENERGY_UPGRADE.get()) <= 0) return false;
        var owner = powerModule.getOwnerProfile(moduleStack).orElse(null);
        if (owner == null || owner.getId() == null) return false;
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner.getId());
        if (player == null || !player.isAlive() || player.isSpectator() || player.isRemoved()) return false;
        var denied = ModularRouters.getDimensionBlacklist();
        if ((!powerModule.crossDimension() && player.level() != level) || denied.test(level.dimension().location())
                || denied.test(player.level().dimension().location())) return false;

        IEnergyStorage source = router.getEnergyStorage();
        int base = router.getEnergyXferRate();
        int limit = PlayerPowerTransfer.batchLimit(base, router.getUpgradeCount(ModItems.SPEED_UPGRADE.get()));
        if (limit <= 0 || source.getEnergyStored() <= 0) return false;
        long now = level.getGameTime();
        var budget = BUDGETS.computeIfAbsent(router, unused -> new PlayerPowerTransfer.Budget());
        if (budget.available(now, limit) <= 0 || source.extractEnergy(base, true) <= 0) return false;
        var inventory = player.getInventory();
        int mask = PlayerPowerSettings.read(moduleStack);
        IItemHandler curios = (mask & PlayerPowerSettings.CURIOS) != 0 && PlayerPowerSettings.hasCurios()
                ? TransferProbe.read(TransferProbe.Op.PLAYER_POWER_CURIOS, () -> PlayerPowerCurios.equipped(player), null) : null;
        int total = inventory.items.size() + inventory.armor.size() + inventory.offhand.size()
                + (curios == null ? 0 : curios.getSlots());
        if (total == 0) return false;
        int start = Math.floorMod(cursor, total);
        boolean charged = false;
        for (int offset = 0; offset < total; offset++) {
            int remaining = budget.available(now, limit);
            if (remaining <= 0 || source.getEnergyStored() <= 0) break;
            int slot = (start + offset) % total;
            cursor = (slot + 1) % total;
            var candidate = TransferProbe.read(TransferProbe.Op.PLAYER_POWER_ITEM,
                    () -> candidate(inventory, curios, slot, mask, remaining), null);
            if (candidate == null) continue;
            int reserved = budget.reserve(now, limit, candidate.request());
            if (reserved <= 0) break;
            TransferSettlement.Result<Integer> result;
            try {
                result = PlayerPowerTransfer.settle(reserved,
                        n -> PlayerPowerTransfer.inBufferBatches(n, base, amount -> source.extractEnergy(amount, false)),
                        n -> candidate.receiver().receiveEnergy(n, false),
                        n -> PlayerPowerTransfer.inBufferBatches(n, base, amount -> source.receiveEnergy(amount, false)));
            } catch (RuntimeException fault) {
                // A misbehaving item must not abort the router's whole module pass.
                logFault(router, new TransferSettlement.Result<>(0, 0, 0,
                        new TransferSettlement.Pending<>(TransferSettlement.Stage.DELIVERY_UNKNOWN, reserved, reserved), fault));
                break;
            }
            budget.release(reserved - PlayerPowerTransfer.used(reserved, result));
            if (result.delivered() > 0) charged = true;
            if (result.pending() != null) {
                logFault(router, result);
                break; // Do not continue this pass after an untrusted write.
            }
        }
        if (charged) inventory.setChanged();
        return charged;
    }

    private Candidate candidate(Inventory inventory, IItemHandler curios, int slot, int mask, int allowance) {
        ItemStack item;
        int section;
        if (slot < inventory.items.size()) {
            section = slot < Inventory.getSelectionSize() ? PlayerPowerSettings.HOTBAR : PlayerPowerSettings.BACKPACK;
            item = inventory.items.get(slot);
        } else if ((slot -= inventory.items.size()) < inventory.armor.size()) {
            section = PlayerPowerSettings.EQUIPMENT;
            item = inventory.armor.get(slot);
        } else if ((slot -= inventory.armor.size()) < inventory.offhand.size()) {
            section = PlayerPowerSettings.EQUIPMENT;
            item = inventory.offhand.get(slot);
        } else {
            section = PlayerPowerSettings.CURIOS;
            item = curios == null ? ItemStack.EMPTY : curios.getStackInSlot(slot - inventory.offhand.size());
        }
        if ((mask & section) == 0 || item.isEmpty() || item.is(ModularRoutersTags.Items.PLAYER_MODULE_BLACKLIST)) return null;
        IEnergyStorage receiver = item.getCapability(Capabilities.EnergyStorage.ITEM);
        if (receiver == null || !receiver.canReceive()) return null;
        int requested = (int) TransferSettlement.checked(receiver.receiveEnergy(allowance, true), allowance);
        return requested == 0 ? null : new Candidate(receiver, requested);
    }

    private static void logFault(ModularRouterBlockEntity router, TransferSettlement.Result<Integer> result) {
        var pending = result.pending();
        long now = System.nanoTime();
        // compute: keep the previous timestamp when still throttled, otherwise claim this report.
        if (LOGGED_AT.compute(pending.stage(),
                (stage, last) -> last != null && now - last < 60_000_000_000L ? last : now) != now) return;
        RouterLogistics.LOGGER.warn("Player power at {}: {} ({} FE)", router.getBlockPos(), pending.stage(), pending.amount(), result.fault());
    }

    private record Candidate(IEnergyStorage receiver, int request) {}
}
