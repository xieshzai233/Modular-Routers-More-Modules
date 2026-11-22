package io.github.xieshzai233.routerlogistics.integration;

import java.util.Optional;

import io.github.xieshzai233.routerlogistics.logic.TransferProbe;
import me.desht.modularrouters.ModularRouters;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.client.render.area.IPositionProvider;
import me.desht.modularrouters.client.util.TintColor;
import me.desht.modularrouters.config.ConfigHolder;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.core.ModItems;
import me.desht.modularrouters.core.ModMenuTypes;
import me.desht.modularrouters.item.module.ITargetedModule;
import me.desht.modularrouters.item.module.ModuleItem;
import me.desht.modularrouters.item.smartfilter.SmartFilterItem;
import me.desht.modularrouters.logic.ModuleTarget;
import me.desht.modularrouters.logic.compiled.CompiledFluidModule;
import me.desht.modularrouters.logic.filter.matchers.FluidMatcher;
import me.desht.modularrouters.api.matching.IItemMatcher;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Cross-dimensional variant of the stock fluid module, limited to capability-backed containers. */
public final class FluidModule3 extends ModuleItem implements ITargetedModule, IPositionProvider {
    public FluidModule3() { super(ModItems.moduleProps(), Compiled::new); }
    @Override public boolean isRangeLimited() { return false; }
    @Override public TintColor getItemTint() { return TintColor.WHITE; }
    @Override public boolean isFluidModule() { return true; }
    @Override public int getEnergyCost(ItemStack stack) { return ConfigHolder.common.energyCosts.fluidModule2EnergyCost.get(); }
    @Override public MenuType<? extends ModuleMenu> getMenuType() { return ModMenuTypes.FLUID_MENU.get(); }
    @Override public IItemMatcher getFilterItemMatcher(ItemStack stack) { return new FluidMatcher(stack); }
    @Override public boolean isItemValidForFilter(ItemStack stack) {
        return stack.isEmpty() || stack.getItem() instanceof SmartFilterItem || stack.getCount() == 1
                && FluidUtil.getFluidContained(stack).filter(fluid -> !fluid.isEmpty()).isPresent();
    }

    @Override public boolean canOperateInDimension(ResourceKey<Level> dimension) {
        return !ModularRouters.getDimensionBlacklist().test(dimension.location());
    }

    @Override public boolean isValidTarget(UseOnContext context) {
        return context.getLevel().isLoaded(context.getClickedPos()) && TransferProbe.read("Fluid Mk3 target binding",
                () -> context.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,
                        context.getClickedPos(), context.getClickedFace()) != null, false);
    }

    private static final class Compiled extends CompiledFluidModule {
        private static final String LOCK = "routerlogistics_fluid_mk3_fault";
        private final ItemStack moduleStack;
        private ModuleTarget pinned;
        Compiled(ModularRouterBlockEntity router, ItemStack stack) {
            super(router, stack);
            moduleStack = stack;
        }
        @Override public ModuleTarget getTarget() { return pinned == null ? super.getTarget() : pinned; }

        @Override public boolean execute(ModularRouterBlockEntity router) {
            var target = super.getTarget();
            if (pinned != null || !(router.getLevel() instanceof ServerLevel origin) || target == null) return false;
            var blacklist = ModularRouters.getDimensionBlacklist();
            if (blacklist.test(origin.dimension().location()) || blacklist.test(target.gPos.dimension().location())) return false;
            var remote = origin.getServer().getLevel(target.gPos.dimension());
            if (remote == null || !remote.isLoaded(target.gPos.pos())
                    || remote == origin && target.gPos.pos().equals(router.getBlockPos())) return false;
            var capability = TransferProbe.read("Fluid Mk3 bound capability", () -> target.getFluidHandler().orElse(null), null);
            if (capability == null) return false;
            // Pin the already-resolved handler for this call. The base execute method can never
            // re-resolve to empty and fall back to reading or placing a local world fluid block.
            pinned = new ModuleTarget(target.gPos, target.face, target.blockTranslationKey) {
                @Override public Optional<IFluidHandler> getFluidHandler() { return Optional.of(capability); }
            };
            try {
                return super.execute(router);
            } catch (RuntimeException fault) {
                io.github.xieshzai233.routerlogistics.RouterLogistics.LOGGER.error("Fluid Mk3 stopped at {}", router.getBlockPos(), fault);
                net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                        moduleStack, data -> data.putBoolean(LOCK, true));
                router.setChanged();
                return false;
            } finally {
                pinned = null;
            }
        }

        @Override public boolean shouldExecute() {
            return !moduleStack.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                    net.minecraft.world.item.component.CustomData.EMPTY).copyTag().getBoolean(LOCK) && super.shouldExecute();
        }
    }
}
