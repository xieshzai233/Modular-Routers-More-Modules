package io.github.xieshzai233.routerlogistics.integration;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.container.AbstractInvSmartFilterMenu;
import me.desht.modularrouters.container.handler.BaseModuleHandler.ModuleFilterHandler;
import me.desht.modularrouters.item.module.ModuleItem;
import me.desht.modularrouters.logic.filter.Filter;
import me.desht.modularrouters.util.MFLocator;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

public final class ComponentFilterMenu extends AbstractInvSmartFilterMenu {
    private final ItemStack holder;
    private final ItemStack originalFilter;
    private final int selected;
    private boolean saved;

    public ComponentFilterMenu(int id, Inventory inventory, FriendlyByteBuf extra) {
        this(id, inventory, MFLocator.fromNetwork(extra));
    }

    public ComponentFilterMenu(int id, Inventory inventory, MFLocator locator) {
        super(RouterLogistics.COMPONENT_FILTER_MENU.get(), id, inventory, locator);
        holder = locator.filterSlot() >= 0 ? locator.getModuleStack(inventory.player) : inventory.player.getItemInHand(locator.hand());
        originalFilter = getFilterStack().copy();
        selected = inventory.selected;
    }

    static boolean canOpen(Player player, MFLocator locator) {
        if (locator.itemType() != MFLocator.ItemType.FILTER || locator.filterSlot() < -1
                || locator.filterSlot() >= Filter.FILTER_SIZE) return false;
        if (locator.routerPos() != null) {
            if (locator.hand() != null || locator.filterSlot() < 0) return false;
            var router = accessibleRouter(player, locator);
            if (router == null || locator.routerSlot() < 0 || locator.routerSlot() >= router.getModules().getSlots()) return false;
        } else if (locator.hand() == null || locator.routerSlot() != -1) return false;
        if (locator.filterSlot() >= 0 && locator.getModuleStack(player).isEmpty()) return false;
        return locator.getTargetItem(player).getItem() instanceof ComponentFilter;
    }

    private static ModularRouterBlockEntity accessibleRouter(Player player, MFLocator locator) {
        var pos = locator.routerPos();
        if (pos == null || !player.level().isLoaded(pos)
                || player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) > 64) return null;
        var router = locator.getRouter(player.level()).orElse(null);
        return router != null && !router.isRemoved() && router.isPermitted(player) ? router : null;
    }

    @Override public boolean stillValid(Player player) {
        if (player.level().isClientSide) return true;
        if (!canOpen(player, locator) || (locator.routerPos() != null && accessibleRouter(player, locator) != router)) return false;
        if (locator.hand() == InteractionHand.MAIN_HAND && player.getInventory().selected != selected) return false;
        var current = locator.filterSlot() >= 0 ? locator.getModuleStack(player) : player.getItemInHand(locator.hand());
        return holder == current;
    }

    /** Only the rule comes from the client; the item and destination come from this server menu. */
    ComponentFilterEdit.Result save(ServerPlayer player, ComponentRule requested) {
        if (saved || !stillValid(player)) return ComponentFilterEdit.Result.STALE;
        var current = locator.getTargetItem(player);
        if (!ItemStack.matches(current, originalFilter)) return ComponentFilterEdit.Result.STALE;
        var normalized = requested.normalized();
        var error = normalized.error(player.registryAccess());
        if (error != null) return ComponentFilterEdit.Result.forError(error);
        if (locator.filterSlot() < 0) {
            // Keep the held stack identity until the menu closes (the inventory syncs its component patch).
            ComponentRule.write(current, normalized);
            ComponentSampleMatch.clearSample(current);
        } else {
            var updated = current.copy();
            ComponentRule.write(updated, normalized);
            ComponentSampleMatch.clearSample(updated);
            new ModuleFilterHandler(holder, null).setStackInSlot(locator.filterSlot(), updated);
            if (router != null) {
                router.recompileNeeded(ModularRouterBlockEntity.RecompileFlag.MODULES);
                router.setChanged();
            }
        }
        player.getInventory().setChanged();
        saved = true;
        return ComponentFilterEdit.Result.SAVED;
    }

    /**
     * Saves exact-sample mode in one step: the sample (copied from this server's view of the player inventory)
     * and the match settings land together, and the rule component is cleared so only one mode is active.
     *
     * @param updateSample false keeps the sample already on the filter, which is what a settings-only edit needs
     * @param inventorySlot real inventory index, or -1 to clear the sample when updateSample is true
     */
    ComponentFilterEdit.Result saveExact(ServerPlayer player, boolean updateSample, int inventorySlot,
                                         ComponentSampleMatch settings) {
        if (saved || !stillValid(player) || settings == null) return ComponentFilterEdit.Result.STALE;
        var current = locator.getTargetItem(player);
        if (!ItemStack.matches(current, originalFilter)) return ComponentFilterEdit.Result.STALE;
        if (updateSample) {
            if (inventorySlot < -1 || inventorySlot >= player.getInventory().getContainerSize()) {
                return ComponentFilterEdit.Result.SAMPLE;
            }
            var sample = inventorySlot < 0 ? ItemStack.EMPTY : player.getInventory().getItem(inventorySlot);
            if (inventorySlot >= 0 && sample.isEmpty()) return ComponentFilterEdit.Result.SAMPLE;
            if (!ComponentSampleMatch.acceptableSample(sample)) return ComponentFilterEdit.Result.SAMPLE;
            ComponentSampleMatch.storeSample(current, sample);
        } else if (!ComponentSampleMatch.hasSample(current)) {
            return ComponentFilterEdit.Result.SAMPLE;
        }
        ComponentRule.clear(current);
        ComponentSampleMatch.write(current, settings);
        commit(current, player);
        saved = true;
        return ComponentFilterEdit.Result.SAVED;
    }

    private void commit(ItemStack updated, ServerPlayer player) {
        if (locator.filterSlot() >= 0) {
            var copy = updated.copy();
            new ModuleFilterHandler(holder, null).setStackInSlot(locator.filterSlot(), copy);
            if (router != null) {
                router.recompileNeeded(ModularRouterBlockEntity.RecompileFlag.MODULES);
                router.setChanged();
            }
        }
        player.getInventory().setChanged();
    }

    void closeEditor(ServerPlayer player) {
        if (locator.filterSlot() >= 0 && stillValid(player)) {
            var parent = locator.routerPos() != null ? MFLocator.moduleInRouter(locator.routerPos(), locator.routerSlot())
                    : MFLocator.heldModule(locator.hand());
            player.openMenu(new ModuleItem.ModuleMenuProvider(player, parent), parent::toNetwork);
        } else player.closeContainer();
    }

    // MR's public filter-menu base supplies unused inventory/ghost slots; this editor permits no slot interaction.
    @Override public void clicked(int slot, int dragType, ClickType type, Player player) {}
    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
}
