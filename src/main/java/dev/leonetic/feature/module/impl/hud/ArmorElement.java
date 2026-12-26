package dev.leonetic.feature.module.impl.hud;

import dev.leonetic.feature.module.impl.HudModule;
import dev.leonetic.feature.setting.Setting;
import dev.leonetic.render.Render2D;
import it.unimi.dsi.fastutil.objects.Object2IntMap.Entry;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

public final class ArmorElement extends AnchoredElement {
   private static final int ICON = 16;
   private static final int STRIDE = 18;
   private static final int HOTBAR_HALF = 91;
   private static final int HUNGER_TOP_OFFSET = 39;
   private static final int BUBBLE_HEIGHT = 10;
   private static final float TAG_SCALE = 0.8F;
   private static final EquipmentSlot[] SLOTS = new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
   private static final ArmorElement.ProtectionTag[] TAGS = new ArmorElement.ProtectionTag[]{
      new ArmorElement.ProtectionTag(Enchantments.PROTECTION, "P"),
      new ArmorElement.ProtectionTag(Enchantments.BLAST_PROTECTION, "BP"),
      new ArmorElement.ProtectionTag(Enchantments.FIRE_PROTECTION, "FP"),
      new ArmorElement.ProtectionTag(Enchantments.PROJECTILE_PROTECTION, "PP")
   };
   public final Setting<Boolean> protectionTags = this.register(new Setting<>("Protection", true)).describe("Tags each piece with the protection it carries.");

   public ArmorElement() {
      super("Armor", true);
   }

   @Override
   public void render(GuiGraphicsExtractor graphics, HudModule hud) {
      int width = SLOTS.length * 18 - 2;
      int left = graphics.guiWidth() / 2 + 91 - width;
      int y = graphics.guiHeight() - 39 - 1 - 16;
      if (showingBubbles()) {
         y -= 10;
      }

      for (int i = 0; i < SLOTS.length; i++) {
         ItemStack stack = mc.player.getItemBySlot(SLOTS[i]);
         if (!stack.isEmpty()) {
            int x = left + i * 18;
            graphics.item(stack, x, y);
            graphics.itemDecorations(mc.font, stack, x, y);
            if (this.protectionTags.getValue()) {
               String tag = protectionTag(stack);
               if (tag != null) {
                  graphics.pose().pushMatrix();
                  graphics.pose().scale(0.8F, 0.8F);
                  Render2D.text(graphics, tag, Math.round(x / 0.8F), Math.round(y / 0.8F), -1, true);
                  graphics.pose().popMatrix();
               }
            }
         }
      }
   }

   private static String protectionTag(ItemStack stack) {
      for (ArmorElement.ProtectionTag tag : TAGS) {
         for (Entry<Holder<Enchantment>> entry : stack.getEnchantments().entrySet()) {
            if (((Holder)entry.getKey()).is(tag.key())) {
               return tag.label();
            }
         }
      }

      return null;
   }

   private record ProtectionTag(ResourceKey<Enchantment> key, String label) {
   }
}
