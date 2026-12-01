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
        } else {
            var updated = current.copy();
            ComponentRule.write(updated, normalized);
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

    /** Copies the given server-side inventory slot (or clears with -1) as the ghost sample on the filter. */
    void setSample(ServerPlayer player, int inventorySlot) {
        if (saved || !stillValid(player)) return;
        var current = locator.getTargetItem(player);
        var sample = inventorySlot >= 0 && inventorySlot < player.getInventory().getContainerSize()
                ? player.getInventory().getItem(inventorySlot) : ItemStack.EMPTY;
        if (!sample.isEmpty() && !sample.getItem().canFitInsideContainerItems()) return;
        ComponentSampleMatch.storeSample(current, sample);
        commit(current, player);
    }

    void setMatch(ServerPlayer player, ComponentSampleMatch settings) {
        if (saved || !stillValid(player) || settings == null) return;
        var current = locator.getTargetItem(player);
        ComponentSampleMatch.write(current, settings);
        commit(current, player);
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
