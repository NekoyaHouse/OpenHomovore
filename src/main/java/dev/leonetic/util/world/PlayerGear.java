package dev.leonetic.util.world;

import java.util.Set;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class PlayerGear {
   private static final Set<Item> GEAR = Set.of(
      Items.DIAMOND_HELMET,
      Items.DIAMOND_CHESTPLATE,
      Items.DIAMOND_LEGGINGS,
      Items.DIAMOND_BOOTS,
      Items.NETHERITE_HELMET,
      Items.NETHERITE_CHESTPLATE,
      Items.NETHERITE_LEGGINGS,
      Items.NETHERITE_BOOTS
   );
   private static final EquipmentSlot[] ARMOR = new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

   private PlayerGear() {
   }

   public static boolean isGeared(Player player) {
      for (EquipmentSlot slot : ARMOR) {
         ItemStack stack = player.getItemBySlot(slot);
         if (stack.isEmpty() || !GEAR.contains(stack.getItem())) {
            return false;
         }
      }

      return true;
   }
}
