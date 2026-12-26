package dev.leonetic.feature.setting;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class RegistryKind<T> {
   public static final RegistryKind<EntityType<?>> ENTITY = new RegistryKind<>(BuiltInRegistries.ENTITY_TYPE, entity -> entity.getDescription().getString());
   public static final RegistryKind<ParticleType<?>> PARTICLE = new RegistryKind<>(
      BuiltInRegistries.PARTICLE_TYPE, particle -> spellOut(BuiltInRegistries.PARTICLE_TYPE.getKey(particle))
   );
   public static final RegistryKind<BlockEntityType<?>> BLOCK_ENTITY = new RegistryKind<>(
      BuiltInRegistries.BLOCK_ENTITY_TYPE, blockEntity -> spellOut(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(blockEntity))
   );
   public static final RegistryKind<Item> ITEM = new RegistryKind<>(BuiltInRegistries.ITEM, item -> item.getName(item.getDefaultInstance()).getString());
   private final Registry<T> registry;
   private final Function<T, String> naming;
   private List<T> entries;

   public RegistryKind(Registry<T> registry, Function<T, String> naming) {
      this.registry = registry;
      this.naming = naming;
   }

   public List<T> getEntries() {
      if (this.entries == null) {
         this.entries = this.registry.stream().sorted(Comparator.comparing(this.naming, String.CASE_INSENSITIVE_ORDER)).toList();
      }

      return this.entries;
   }

   public String displayName(T entry) {
      return this.naming.apply(entry);
   }

   public String getKey(T entry) {
      Identifier key = this.registry.getKey(entry);
      return key == null ? "" : key.toString();
   }

   private static String spellOut(Identifier identifier) {
      if (identifier == null) {
         return "";
      }

      StringBuilder name = new StringBuilder(identifier.getPath().length());

      for (String word : identifier.getPath().split("[._/]")) {
         if (!word.isEmpty()) {
            if (!name.isEmpty()) {
               name.append(' ');
            }

            name.append(Character.toUpperCase(word.charAt(0))).append(word, 1, word.length());
         }
      }

      return name.toString();
   }

   public Optional<T> byKey(String key) {
      Identifier identifier = Identifier.tryParse(key);
      return identifier == null ? Optional.empty() : this.registry.getOptional(identifier);
   }
}
