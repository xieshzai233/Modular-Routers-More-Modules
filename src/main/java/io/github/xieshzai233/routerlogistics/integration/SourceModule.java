package io.github.xieshzai233.routerlogistics.integration;

import com.hollingsworth.arsnouveau.common.block.tile.SourceJarTile;
import com.hollingsworth.arsnouveau.common.items.data.BlockFillContents;
import com.hollingsworth.arsnouveau.setup.registry.BlockRegistry;
import com.hollingsworth.arsnouveau.setup.registry.DataComponentRegistry;
import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.logic.SourceTransfer;
import java.util.List;
import me.desht.modularrouters.ModularRouters;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.client.render.area.IPositionProvider;
import me.desht.modularrouters.client.util.TintColor;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.core.ModItems;
import me.desht.modularrouters.item.module.IRangedModule;
import me.desht.modularrouters.item.module.ITargetedModule;
import me.desht.modularrouters.item.module.ModuleItem;
import me.desht.modularrouters.logic.compiled.CompiledModule;
import me.desht.modularrouters.logic.settings.TransferDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Source moves between a single ordinary jar item and an ordinary jar block, not through fluid or FE. */
public final class SourceModule extends ModuleItem implements IRangedModule, ITargetedModule, IPositionProvider {
    public SourceModule() { super(ModItems.moduleProps(), Logic::new); }
    @Override public int getBaseRange() { return SourceRouting.BASE_RANGE; }
    @Override public int getHardMaxRange() { return SourceRouting.MAX_RANGE; }
    @Override public TintColor getItemTint() { return TintColor.WHITE; }
    @Override public int getEnergyCost(ItemStack stack) { return 0; }
    @Override public int getRenderColor(int index) { return 0x80ab73df; }
    @Override public MenuType<? extends ModuleMenu> getMenuType() { return RouterLogistics.SOURCE_MENU.get(); }
    @Override public boolean isValidTarget(UseOnContext context) { return jar(context.getLevel(), context.getClickedPos()) != null; }
    @Override public boolean isItemValidForFilter(ItemStack stack) { return stack.isEmpty(); }

    @Override protected void addSettingsInformation(ItemStack stack, List<Component> lines) {
        lines.add(Component.translatable("gui.mr_more_modules.source." +
                (SourceRouting.direction(stack) == TransferDirection.TO_ROUTER ? "input" : "output")));
        lines.add(Component.translatable("gui.mr_more_modules.source.rate", SourceRouting.PER_RUN));
    }

    private static SourceJarTile jar(Level level, BlockPos pos) {
        if (!level.isLoaded(pos) || !level.getBlockState(pos).is(BlockRegistry.SOURCE_JAR.get())) return null;
        return level.getBlockEntity(pos) instanceof SourceJarTile tile && tile.getClass() == SourceJarTile.class
                && !tile.isRemoved() ? tile : null;
    }

    private static boolean ordinaryItem(ItemStack stack) {
        return stack.getCount() == 1 && stack.is(BlockRegistry.SOURCE_JAR.get().asItem())
                // A command-created legacy block entity payload could override or carry conflicting contents.
                && !stack.has(DataComponents.BLOCK_ENTITY_DATA);
    }

    private static final class Logic extends CompiledModule {
        private final boolean inbound;
        private final ItemStack moduleStack;
        private boolean executing, uncertain;

        private Logic(ModularRouterBlockEntity router, ItemStack stack) {
            super(router, stack);
            moduleStack = stack;
            inbound = SourceRouting.direction(stack) == TransferDirection.TO_ROUTER;
        }

        @Override public boolean execute(ModularRouterBlockEntity router) {
            if (moduleStack.getCount() != 1 || executing || uncertain
                    || !(router.getLevel() instanceof ServerLevel level) || router.isRemoved()
                    || ModularRouters.getDimensionBlacklist().test(level.dimension().location())) return false;
            var target = getTarget();
            if (target == null || !target.isSameWorld(level)) return false;
            BlockPos pos = target.gPos.pos();
            var tile = jar(level, pos);
            if (tile == null || !level.getWorldBorder().isWithinBounds(pos)
                    || !level.mayInteract(router.getFakePlayer(), pos)) return false;
            var original = router.getBufferItemStack();
            if (!ordinaryItem(original)) return false;
            int buffered = BlockFillContents.get(original), stored = tile.getSource(), capacity = tile.getMaxSource();
            // Both ends are the same ordinary jar type; its default capacity is 10,000 in the pinned Ars version.
            int itemCapacity = 10_000;
            int senderBefore = inbound ? stored : buffered, receiverBefore = inbound ? buffered : stored;
            var move = SourceTransfer.plan(senderBefore, inbound ? capacity : itemCapacity,
                    receiverBefore, inbound ? itemCapacity : capacity, SourceRouting.PER_RUN);
            if (move == null) return false;
            int newBufferAmount = inbound ? move.receiverAfter() : move.senderAfter();
            var updated = original.copy();
            if (newBufferAmount == 0) updated.remove(DataComponentRegistry.BLOCK_FILL_CONTENTS);
            else updated.set(DataComponentRegistry.BLOCK_FILL_CONTENTS, new BlockFillContents(newBufferAmount));
            SourceTransfer.Port buffer = new SourceTransfer.Port() {
                private ItemStack expected = original;
                @Override public boolean at(int amount) {
                    return !router.isRemoved() && router.getBufferItemStack() == expected && ordinaryItem(expected)
                            && BlockFillContents.get(expected) == amount;
                }
                @Override public void set(int amount) {
                    expected = amount == buffered ? original : updated;
                    router.setBufferItemStack(expected);
                }
            };
            SourceTransfer.Port world = new SourceTransfer.Port() {
                @Override public boolean at(int amount) { return jar(level, pos) == tile && tile.getSource() == amount; }
                @Override public void set(int amount) { tile.setSource(amount); }
            };
            executing = true;
            try {
                var result = SourceTransfer.execute(inbound ? world : buffer, senderBefore, inbound ? buffer : world, receiverBefore, move);
                if (result == SourceTransfer.Result.UNCERTAIN) {
                    uncertain = true;
                    RouterLogistics.LOGGER.warn("Source transfer amount {} could not be verified at {} (jar {}) in {}; "
                                    + "not replaying or refunding it; this module is paused until recompiled",
                            move.amount(), router.getBlockPos(), pos, level.dimension().location());
                }
                return result == SourceTransfer.Result.MOVED;
            } finally {
                executing = false;
            }
        }
    }
}
