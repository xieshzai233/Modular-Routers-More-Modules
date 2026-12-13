package io.github.xieshzai233.routerlogistics.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.xieshzai233.routerlogistics.RouterLogistics;
import io.github.xieshzai233.routerlogistics.integration.RefillCycles;
import io.github.xieshzai233.routerlogistics.integration.RegulatorSettings;
import me.desht.modularrouters.block.tile.ModularRouterBlockEntity;
import me.desht.modularrouters.logic.compiled.CompiledSenderModule1;
import me.desht.modularrouters.util.InventoryUtils;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CompiledSenderModule1.class, remap = false)
abstract class SenderMixin {
    @Unique private ItemStack moreModules$host;
    @Unique private RefillCycles<Item> moreModules$filling;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void moreModules$init(ModularRouterBlockEntity router, ItemStack stack, CallbackInfo ci) {
        var sender = (CompiledSenderModule1) (Object) this;
        if (sender.getAugmentCount(RouterLogistics.ADVANCED_REGULATOR.get()) > 0) {
            moreModules$host = stack;
            moreModules$filling = new RefillCycles<>();
        }
    }

    // All three sender tiers use this call. Keep the stock transfer, filter, rate and particle handling.
    @WrapOperation(method = "execute", at = @At(value = "INVOKE", target =
            "Lme/desht/modularrouters/util/InventoryUtils;transferItems(Lnet/neoforged/neoforge/items/IItemHandler;Lnet/neoforged/neoforge/items/IItemHandler;II)I"))
    private int moreModules$limit(IItemHandler from, IItemHandler to, int slot, int batch, Operation<Integer> original,
                                  @Local CompiledSenderModule1.PositionedItemHandler target) {
        if (moreModules$host == null) return original.call(from, to, slot, batch);
        var stack = from.getStackInSlot(slot);
        Item item = stack.getItem();
        var limits = RegulatorSettings.read(moreModules$host).resolve(stack, moreModules$host);
        var sender = (CompiledSenderModule1) (Object) this;
        int stock = InventoryUtils.countItems(stack, to, limits.high(), !sender.getFilter().getFlags().matchDamage());
        return moreModules$filling.transfer(target.pos(), item, limits, stock, batch,
                allowed -> original.call(from, to, slot, allowed));
    }
}
