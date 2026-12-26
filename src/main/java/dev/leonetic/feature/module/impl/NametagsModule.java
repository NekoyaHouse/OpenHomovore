package dev.leonetic.feature.module.impl;

import dev.leonetic.Homovore2Client;
import dev.leonetic.feature.module.Category;
import dev.leonetic.feature.module.Module;
import dev.leonetic.feature.setting.Setting;
import dev.leonetic.manager.PotionEffectManager;
import dev.leonetic.render.Nametag;
import dev.leonetic.render.PlayerBadges;
import dev.leonetic.render.Render2D;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2fStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public class NametagsModule extends Module {
   private static final double HEAD_OFFSET = 0.5;
   public final Setting<Boolean> totems = this.bool("Totems", true).describe("Shows how many totems the player has popped since they last died.");
   public final Setting<Boolean> potions = this.bool("Potions", true).describe("Shows the combat potions the player is under, with what each one has left.");
   public final Setting<Boolean> badges = this.bool("Badges", true).describe("Shows what plugins add to a name, such as the logo and stats of IRC members.");
   public final Setting<Boolean> items = this.bool("Items", true).describe("Shows what the player is wearing and holding above the name.");
   public final Setting<Boolean> background = this.bool("Background", true).describe("Draws a backdrop behind the name.");
   public final Setting<Boolean> shadow = this.bool("Shadow", false).describe("Drop shadow behind the name's glyphs.");
   public final Setting<Color> nameColor = this.color("Name", 255, 255, 255, 255);
   public final Setting<Color> friendColor = this.color("Friend", 0, 105, 255, 255);
   public final Setting<Color> enemyColor = this.color("Enemy", 255, 0, 0, 255);
   public final Setting<Color> potionColor = this.color("Potion", 255, 255, 255, 255).visibleWhen(() -> this.potions.getValue());
   public final Setting<Color> totemColor = this.color("Totem", 255, 150, 0, 255).visibleWhen(() -> this.totems.getValue());
   public final Setting<Color> backdropColor = this.color("Backdrop", 0, 0, 0, 128).visibleWhen(() -> this.background.getValue());

   public NametagsModule() {
      super("Nametags", Category.RENDER, "Better entity nametags.");
   }

   @Override
   public void onRender2D(GuiGraphicsExtractor graphics, float partialTick) {
      if (mc.level != null && mc.player != null) {
         Camera camera = mc.gameRenderer.mainCamera();
         Vec3 cameraPos = camera.position();
         Matrix4f viewProjection = camera.getViewRotationProjectionMatrix(new Matrix4f());
         Vector3f up = Nametag.up(camera);
         List<AbstractClientPlayer> players = new ArrayList<>(mc.level.players());
         players.sort(Comparator.comparingDouble(playerx -> -playerx.distanceToSqr(cameraPos)));
         Render2D.Surface previous = Render2D.surface(Render2D.Surface.HUD);

         for (AbstractClientPlayer player : players) {
            if (this.shouldRender(player)) {
               this.render(graphics, viewProjection, cameraPos, up, player, partialTick);
            }
         }

         Render2D.surface(previous);
      }
   }

   private boolean shouldRender(AbstractClientPlayer player) {
      return player.isInvisible() ? false : player != mc.player || mc.options.getCameraType() != CameraType.FIRST_PERSON;
   }

   private void render(GuiGraphicsExtractor graphics, Matrix4f viewProjection, Vec3 cameraPos, Vector3f up, AbstractClientPlayer player, float partialTick) {
      double x = Mth.lerp(partialTick, player.xOld, player.getX());
      double y = Mth.lerp(partialTick, player.yOld, player.getY()) + player.getBbHeight() + 0.5;
      double z = Mth.lerp(partialTick, player.zOld, player.getZ());
      Nametag.Placement placement = Nametag.place(graphics, viewProjection, cameraPos, up, x, y, z);
      if (placement != null) {
         String name = player.getName().getString();
         int pops = this.totems.getValue() ? Homovore2Client.totemPops().getPops(player.getUUID()) : 0;
         String popText = pops > 0 ? " -" + pops : "";
         List<PotionEffectManager.Icon> effects = this.potions.getValue() ? Homovore2Client.potions().icons(player) : List.of();
         int potionsWidth = Nametag.potionsWidth(effects);
         PlayerBadges.Badge badge = this.badges.getValue() ? PlayerBadges.get(player.getUUID(), name) : null;
         boolean logo = badge != null && badge.logo();
         List<PlayerBadges.Part> parts = badge == null ? List.of() : badge.parts();
         int logoWidth = Nametag.logoWidth(logo);
         int nameWidth = Render2D.width(name);
         int popWidth = Render2D.width(popText);
         int textWidth = potionsWidth + logoWidth + nameWidth + popWidth + (this.shadow.getValue() ? 1 : 0);

         for (PlayerBadges.Part part : parts) {
            textWidth += Nametag.partWidth(part);
         }

         int lineWidth = textWidth + 2;
         int lineHeight = Render2D.textHeight() + 1 + (this.shadow.getValue() ? 1 : 0);
         int overflow = effects.isEmpty() ? 0 : Math.max(0, (Nametag.potionSize() - Render2D.textHeight() + 1) / 2);
         Collection<ItemStack> equipment = this.items.getValue() ? Nametag.equipment(player).values() : List.of();
         int itemsWidth = Nametag.itemsWidth(equipment);
         int itemsHeight = Nametag.itemsHeight(equipment);
         Matrix3x2fStack pose = graphics.pose();
         pose.pushMatrix();
         pose.translate(placement.x(), placement.y());
         pose.scale(placement.scale(), placement.scale());
         int top = -1 - overflow;
         if (!equipment.isEmpty()) {
            Nametag.drawItems(graphics, equipment, -itemsWidth / 2, top - itemsHeight);
         }

         int left = -lineWidth / 2;
         if (this.background.getValue()) {
            Render2D.fill(graphics, left, top, left + lineWidth, top + lineHeight + overflow * 2, this.backdropColor.getValue().getRGB());
         }

         int textX = left + 1;
         int textY = top + 1 + overflow;
         if (!effects.isEmpty()) {
            textX = Math.round(Nametag.drawPotions(graphics, effects, textX, textY, this.potionColor.getValue().getRGB(), this.shadow.getValue()));
         }

         if (logo) {
            Nametag.drawLogo(graphics, textX, textY);
            textX += logoWidth;
         }

         Render2D.text(graphics, name, textX, textY, this.nameColor(player).getRGB(), this.shadow.getValue());
         textX += nameWidth;
         if (!popText.isEmpty()) {
            Render2D.text(graphics, popText, textX, textY, this.totemColor.getValue().getRGB(), this.shadow.getValue());
            textX += popWidth;
         }

         for (PlayerBadges.Part part : parts) {
            Nametag.drawPart(graphics, part, textX, textY, this.shadow.getValue());
            textX += Nametag.partWidth(part);
         }

         pose.popMatrix();
      }
   }

   private Color nameColor(AbstractClientPlayer player) {
      if (Homovore2Client.enemies().isEnemy(player)) {
         return this.enemyColor.getValue();
      } else {
         return Homovore2Client.friends().isFriend(player) ? this.friendColor.getValue() : this.nameColor.getValue();
      }
   }
}
