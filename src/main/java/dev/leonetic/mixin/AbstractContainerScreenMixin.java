package dev.leonetic.mixin;

import dev.leonetic.feature.module.impl.FixesModule;
import dev.leonetic.feature.module.impl.ShulkerPreviewModule;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin<T extends AbstractContainerMenu> {
   @Shadow
   @Final
   protected T menu;
   @Shadow
   protected Slot hoveredSlot;
   @Shadow
   protected int leftPos;

   @Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true)
   private void homovore$shulkerPreview(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
      ShulkerPreviewModule module = ShulkerPreviewModule.get();
      if (module != null && module.isEnabled()) {
         if (this.hoveredSlot != null && this.hoveredSlot.hasItem() && this.menu.getCarried().isEmpty()) {
            if (module.renderPreview(graphics, this.hoveredSlot.getItem(), mouseX, mouseY)) {
               ci.cancel();
            }
         }
      }
   }

   @Inject(method = "extractSlot", at = @At("TAIL"))
   private void homovore$shulkerIcon(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
      ShulkerPreviewModule module = ShulkerPreviewModule.get();
      if (module != null && module.isEnabled()) {
         if (slot != null && slot.hasItem()) {
            module.renderIcon(graphics, slot.getItem(), slot.x, slot.y);
         }
      }
   }

   @Inject(method = "extractContents", at = @At("TAIL"))
   private void homovore$shulkerList(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
      ShulkerPreviewModule module = ShulkerPreviewModule.get();
      if (module != null && module.isEnabled() && module.shulkerList.getValue()) {
         if (this.homovore$isEnderChest()) {
            Minecraft mc = Minecraft.getInstance();
            Container playerInventory = mc.player != null ? mc.player.getInventory() : null;
            List<ItemStack> shulkers = new ArrayList<>();

            for (Slot slot : this.menu.slots) {
               if (playerInventory == null || slot.container != playerInventory) {
                  ItemStack stack = slot.getItem();
                  if (ShulkerPreviewModule.isShulkerBox(stack) && stack.has(DataComponents.CONTAINER)) {
                     shulkers.add(stack);
                  }
               }
            }

            module.renderShulkerList(graphics, shulkers, this.leftPos);
         }
      }
   }

   private boolean homovore$isEnderChest() {
      Component title = ((Screen)(Object)this).getTitle();
      return title != null && title.getContents() instanceof TranslatableContents contents && contents.getKey().equals("container.enderchest");
   }

   @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
   private void homovore$swallowDesyncingDrag(MouseButtonEvent click, double dragX, double dragY, CallbackInfoReturnable<Boolean> cir) {
      if (FixesModule.swallowsSlotDrag()) {
         if (Minecraft.getInstance().player != null && !Minecraft.getInstance().player.getAbilities().instabuild) {
            ItemStack carried = this.menu.getCarried();
            if (carried != null && !carried.isEmpty()) {
               if (!carried.isStackable() || carried.getItem() instanceof MapItem || carried.getItem() instanceof BannerItem) {
                  cir.setReturnValue(true);
               }
            }
         }
      }
   }
}
