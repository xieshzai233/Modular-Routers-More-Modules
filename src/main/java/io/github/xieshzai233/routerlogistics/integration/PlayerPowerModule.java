package io.github.xieshzai233.routerlogistics.integration;

import java.util.List;

import io.github.xieshzai233.routerlogistics.RouterLogistics;
import me.desht.modularrouters.client.util.TintColor;
import me.desht.modularrouters.container.ModuleMenu;
import me.desht.modularrouters.core.ModDataComponents;
import me.desht.modularrouters.core.ModItems;
import me.desht.modularrouters.item.IPlayerOwned;
import me.desht.modularrouters.item.module.ModuleItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class PlayerPowerModule extends ModuleItem implements IPlayerOwned {
    private static final String BIND_ON_CRAFT = "routerlogistics_bind_player_power";
    private static final TintColor GUI_TINT = new TintColor(255, 208, 144);
    private final boolean crossDimension;

    public PlayerPowerModule(boolean crossDimension) {
        super(ModItems.moduleProps().stacksTo(1), PlayerPowerLogic::new);
        this.crossDimension = crossDimension;
    }

    boolean crossDimension() { return crossDimension; }
    @Override public boolean isDirectional() { return false; }
    @Override public boolean isItemValidForFilter(ItemStack stack) { return false; }
    @Override public TintColor getItemTint() { return GUI_TINT; }
    @Override public int getEnergyCost(ItemStack stack) { return 0; } // Only the actual charging transfer is billed.
    @Override public MenuType<? extends ModuleMenu> getMenuType() { return RouterLogistics.PLAYER_POWER_MENU.get(); }

    @Override public InteractionResultHolder<ItemStack> onSneakRightClick(ItemStack stack, Level level, Player player, InteractionHand hand) {
        bindHeld(stack, player);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || !player.isShiftKeyDown()) return super.useOn(context);
        bindHeld(context.getItemInHand(), player);
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    private void bindHeld(ItemStack stack, Player player) {
        if (!(player instanceof ServerPlayer) || player instanceof FakePlayer) return;
        bind(stack, player);
        player.getInventory().setChanged();
        player.displayClientMessage(Component.translatable("gui.routerlogistics.player_power.owner", player.getDisplayName()), true);
    }

    private void bind(ItemStack stack, Player player) {
        IPlayerOwned.super.setOwner(stack, player);
        removeCraftMarker(stack);
    }

    // A real new recipe marks its output; a reset never does. This also handles the
    // crafting-table shift-click path, which invokes the item hook before moving the result.
    @Override public void onCraftedBy(ItemStack stack, Level level, Player player) {
        super.onCraftedBy(stack, level, player);
        setOwner(stack, player);
    }

    // Modular Routers' ItemCraftedEvent listener calls this too; unbinding must stay unbound.
    @Override public void setOwner(ItemStack stack, Player player) {
        if (player instanceof ServerPlayer && !(player instanceof FakePlayer) && hasCraftMarker(stack)) bind(stack, player);
    }

    private static boolean hasCraftMarker(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBoolean(BIND_ON_CRAFT);
    }

    private static void removeCraftMarker(ItemStack stack) {
        if (!hasCraftMarker(stack)) return;
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.remove(BIND_ON_CRAFT);
        if (tag.isEmpty()) stack.remove(DataComponents.CUSTOM_DATA);
        else stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    static boolean canUnbind(ItemStack stack) { return stack.getCount() == 1 && stack.has(ModDataComponents.OWNER.get()); }

    static ItemStack unbind(ItemStack source) {
        ItemStack result = source.copyWithCount(1);
        result.remove(ModDataComponents.OWNER.get());
        removeCraftMarker(result);
        return result;
    }

    @Override public void addSettingsInformation(ItemStack stack, List<Component> lines) {
        var owner = getOwnerProfile(stack).map(profile -> Component.literal(profile.getName()))
                .orElseGet(() -> Component.translatable("gui.routerlogistics.player_power.unbound"));
        lines.add(Component.translatable("gui.routerlogistics.player_power.owner", owner).withStyle(ChatFormatting.YELLOW));
        lines.add(Component.translatable(crossDimension ? "gui.routerlogistics.player_power.cross_dimension"
                : "gui.routerlogistics.player_power.same_dimension").withStyle(ChatFormatting.GRAY));
    }
}
