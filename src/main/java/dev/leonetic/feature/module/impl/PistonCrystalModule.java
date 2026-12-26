package dev.leonetic.feature.module.impl;

import dev.leonetic.Homovore2Client;
import dev.leonetic.feature.module.Category;
import dev.leonetic.feature.module.Module;
import dev.leonetic.feature.setting.Setting;
import dev.leonetic.manager.PlacementManager;
import dev.leonetic.manager.RotationManager;
import dev.leonetic.render.BlockRender;
import dev.leonetic.util.RotationUtil;
import dev.leonetic.util.inventory.InventorySnapshot;
import dev.leonetic.util.inventory.InventoryUtil;
import dev.leonetic.util.inventory.Result;
import dev.leonetic.util.inventory.ResultType;
import dev.leonetic.util.network.NetworkActionContext;
import dev.leonetic.util.network.NetworkThreadExecutor;
import dev.leonetic.util.network.PacketLimiter;
import dev.leonetic.util.world.ExplosionMath;
import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class PistonCrystalModule extends Module {
   private static final int TARGET_RANGE_SQ = 100;
   private static final int BREAK_SCAN_TICKS = 10;
   private static final int PUSH_GRACE_TICKS = 4;
   private static final int CONTRAPTION_PROTECT_TICKS = 60;
   private static final int ATTACK_RETRY_TICKS = 2;
   private static final double SWEEP_INFLATE = 1.5;
   private static final double BLOCK_REACH = 4.5;
   private static final double ENTITY_REACH = 3.0;
   private static final Direction[] HORIZONTAL = new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
   public final Setting<Double> minDamage = this.number("MinDamage", (double)10.0, (double)0.0, (double)36.0).page("General");
   public final Setting<Double> maxSelfDamage = this.number("MaxSelfDamage", (double)5.0, (double)0.0, (double)36.0)
      .describe("Setups whose blast would take more than this off you are discarded.")
      .page("General");
   public final Setting<Integer> delay = this.integer("Delay", 0, 0, 20).describe("Ticks between one finished contraption and the next.").page("General");
   public final Setting<Boolean> autoBase = this.bool("AutoBase", true).page("General");
   public final Setting<Boolean> doBreak = this.bool("Break", true)
      .describe("Attacks the crystal once the piston has pushed it into the target.")
      .page("General");
   public final Setting<Boolean> pauseWhileUsing = this.bool("PauseWhileUsing", true)
      .describe("Pauses while eating or otherwise using an item.")
      .page("General");
   public final Setting<Boolean> render = this.bool("Render", true).page("Render");
   public final Setting<Double> fadeTime = this.number("FadeTime", (double)0.2, (double)0.05, (double)2.0).visibleWhen(this.render::getValue).page("Render");
   public final Setting<Color> fillColor = this.color("FillColor", 0, 62, 122, 148).visibleWhen(this.render::getValue).page("Render");
   public final Setting<Color> outlineColor = this.color("OutlineColor", 0, 120, 255, 220).visibleWhen(this.render::getValue).page("Render");
   public final Setting<Double> lineWidth = this.number("LineWidth", (double)1.0, (double)0.1, (double)8.0).visibleWhen(this.render::getValue).page("Render");
   public final Setting<Boolean> throughWalls = this.bool("ThroughWalls", true).visibleWhen(this.render::getValue).page("Render");
   private final Map<BlockPos, Long> renderMap = new HashMap<>();
   private final Map<BlockPos, Integer> placedContraption = new HashMap<>();
   private final Map<Integer, Integer> attackedCrystals = new HashMap<>();
   private final ConcurrentLinkedQueue<PistonCrystalModule.ActionCompletion> completions = new ConcurrentLinkedQueue<>();
   private final AtomicReference<PistonCrystalModule.Protection> protection = new AtomicReference<>(PistonCrystalModule.Protection.EMPTY);
   private float lastDamage;
   private boolean actionPending;
   private int delayTicks;
   private long generation;
   private BlockPos activeHead;
   private BlockPos activeCrystal;
   private int activeExpireTick;
   private int activePlaceTick;
   private final MutableBlockPos rayCursor = new MutableBlockPos();

   public PistonCrystalModule() {
      super("PistonCrystal", Category.COMBAT, "Pushes an end crystal into a trapped player with a piston.");
   }

   @Override
   public int getTickPriority() {
      return 70;
   }

   @Override
   public void onEnable() {
      this.resetState();
   }

   @Override
   public void onDisable() {
      this.generation++;
      Homovore2Client.rotations().releaseSilent(this);
      this.resetState();
   }

   private void resetState() {
      this.lastDamage = 0.0F;
      this.actionPending = false;
      this.delayTicks = 0;
      this.activeHead = null;
      this.activeCrystal = null;
      this.activeExpireTick = 0;
      this.activePlaceTick = 0;
      this.completions.clear();
      this.renderMap.clear();
      this.placedContraption.clear();
      this.attackedCrystals.clear();
      this.publishProtection();
   }

   @Override
   public void onTick() {
      this.applyCompletions();
      if (mc.player != null && mc.level != null && !mc.player.isDeadOrDying()) {
         int now = mc.player.tickCount;
         long renderNow = System.currentTimeMillis();
         this.renderMap.entrySet().removeIf(entry -> BlockRender.expired(entry.getValue(), renderNow, this.fadeTime.getValue()));
         this.attackedCrystals.entrySet().removeIf(entry -> now - entry.getValue() > 20);
         boolean expired = this.placedContraption.entrySet().removeIf(entry -> now - entry.getValue() > 60);
         if (this.activeHead != null && now > this.activeExpireTick) {
            this.activeHead = null;
            this.activeCrystal = null;
            expired = true;
         }

         if (expired) {
            this.publishProtection();
         }

         InventorySnapshot inventory = InventoryUtil.snapshot();
         if (inventory.available() && inventory.menuId() == 0 && !this.actionPending && (!this.pauseWhileUsing.getValue() || !inventory.usingItem())) {
            if (this.activeHead == null || !this.sweepHead(this.activeHead)) {
               if (this.delayTicks < this.delay.getValue()) {
                  this.delayTicks++;
               } else {
                  Item piston = this.pistonItem();
                  if (piston != null && crystalResult().found()) {
                     PistonCrystalModule.Setup setup = this.findSetup();
                     if (setup != null) {
                        if (!this.sweepHead(setup.head())) {
                           if (setup.placeBase()) {
                              this.submitBase(setup.base(), setup.baseFace());
                           } else if (!setup.placeRedstone() || this.hotbarItem(Items.REDSTONE_BLOCK)) {
                              this.submitDirect(setup, piston, inventory);
                           }
                        }
                     }
                  } else {
                     this.lastDamage = 0.0F;
                  }
               }
            }
         }
      }
   }

   private boolean sweepHead(BlockPos head) {
      Vec3 eye = mc.player.getEyePosition();
      boolean found = false;

      for (EndCrystal crystal : mc.level.getEntitiesOfClass(EndCrystal.class, new AABB(head).inflate(1.5), Entity::isAlive)) {
         found = true;
         if (this.doBreak.getValue() && !this.awaitingPush(crystal) && !(RotationUtil.distanceTo(eye, crystal.getBoundingBox()) > 3.0)) {
            this.attackCrystal(crystal, eye);
         }
      }

      return found;
   }

   private boolean awaitingPush(EndCrystal crystal) {
      return this.activeCrystal != null && mc.player.tickCount - this.activePlaceTick <= 4
         ? this.activeCrystal.equals(BlockPos.containing(crystal.position()))
         : false;
   }

   private void attackCrystal(EndCrystal crystal, Vec3 eye) {
      int id = crystal.getId();
      int now = mc.player.tickCount;
      Integer last = this.attackedCrystals.get(id);
      if (last == null || now - last >= 2) {
         this.attackedCrystals.put(id, now);
         InventorySnapshot inventory = InventoryUtil.snapshot();
         RotationManager.Angles angles = RotationUtil.anglesTo(eye, RotationUtil.closestAimPoint(eye, crystal.getBoundingBox()));
         NetworkThreadExecutor.submit(context -> {
            try (RotationManager.SilentRotation rotation = Homovore2Client.rotations().beginSilentNow(context, inventory, angles)) {
               if (!rotation.applied()) {
                  return false;
               }

               if (context.limits().remaining(PacketLimiter.Bucket.GLOBAL) < 2) {
                  return false;
               }

               if (!context.attack(id)) {
                  return false;
               }

               context.swing(InteractionHand.MAIN_HAND);
               return true;
            }
         });
      }
   }

   private void submitBase(BlockPos base, Direction face) {
      if (this.hotbarItem(Items.OBSIDIAN)) {
         long submittedGeneration = this.generation;
         this.actionPending = true;
         NetworkThreadExecutor.<Boolean>submit(context -> this.placeBlockNow(context, base, face, Items.OBSIDIAN))
            .whenComplete(
               (success, failure) -> {
                  boolean placed = failure == null && Boolean.TRUE.equals(success);
                  this.completions
                     .add(
                        new PistonCrystalModule.ActionCompletion(
                           submittedGeneration, PistonCrystalModule.ActionKind.BASE, placed, placed ? List.of(base) : List.of(), null, null
                        )
                     );
               }
            );
      }
   }

   private void submitDirect(PistonCrystalModule.Setup setup, Item piston, InventorySnapshot inventory) {
      if (!Homovore2Client.rotations().silentReservedByOther(this)) {
         long submittedGeneration = this.generation;
         this.actionPending = true;
         this.activeHead = setup.head();
         this.activeCrystal = setup.crystal();
         this.activePlaceTick = mc.player.tickCount;
         this.activeExpireTick = this.activePlaceTick + 10;
         this.publishProtection();
         Homovore2Client.rotations().reserveSilent(this);
         NetworkThreadExecutor.<PistonCrystalModule.NetworkResult>submit(context -> this.directNow(context, inventory, setup, piston))
            .whenComplete(
               (result, failure) -> {
                  Homovore2Client.rotations().releaseSilent(this);
                  this.completions
                     .add(
                        new PistonCrystalModule.ActionCompletion(
                           submittedGeneration,
                           PistonCrystalModule.ActionKind.DIRECT,
                           failure == null && result != null && result.success(),
                           result == null ? List.of() : result.placed(),
                           setup.head(),
                           setup.crystal()
                        )
                     );
               }
            );
      }
   }

   private PistonCrystalModule.NetworkResult directNow(NetworkActionContext context, InventorySnapshot inventory, PistonCrystalModule.Setup setup, Item piston) {
      List<BlockPos> placed = new ArrayList<>(3);
      Result crystal = crystalResult();
      if (!crystal.found()) {
         return new PistonCrystalModule.NetworkResult(false, placed);
      }

      int uses = setup.placeRedstone() ? 3 : 2;
      if (context.limits().remaining(PacketLimiter.Bucket.USE_ITEM) >= uses && context.swaps().silentRemaining(context) >= uses) {
         try (RotationManager.SilentRotation rotation = Homovore2Client.rotations()
               .beginSilentNow(context, inventory, new RotationManager.Angles(setup.dir().toYRot(), 0.0F), inventory.horizontalCollision(), this)) {
            if (!rotation.applied()) {
               return new PistonCrystalModule.NetworkResult(false, placed);
            }

            if (!this.placeBlockNow(context, setup.piston(), setup.pistonFace(), piston)) {
               return new PistonCrystalModule.NetworkResult(false, placed);
            }

            placed.add(setup.piston());
            if (setup.placeRedstone()) {
               if (!this.placeBlockNow(context, setup.redstone(), setup.redstoneFace(), Items.REDSTONE_BLOCK)) {
                  return new PistonCrystalModule.NetworkResult(false, placed);
               }

               placed.add(setup.redstone());
            }

            if (!this.placeCrystalNow(context, setup.base(), crystal)) {
               return new PistonCrystalModule.NetworkResult(false, placed);
            }

            placed.add(setup.crystal());
            return new PistonCrystalModule.NetworkResult(true, placed);
         }
      } else {
         return new PistonCrystalModule.NetworkResult(false, placed);
      }
   }

   private boolean placeBlockNow(NetworkActionContext context, BlockPos pos, Direction support, Item item) {
      if (support == null) {
         return Homovore2Client.placements().placeNow(context, pos, null, item, new PlacementManager.Options(true, false, false, true));
      }

      BlockPos supportPos = pos.relative(support);
      Vec3 location = new Vec3(
         pos.getX() + 0.5 + support.getStepX() * 0.5, pos.getY() + 0.5 + support.getStepY() * 0.5, pos.getZ() + 0.5 + support.getStepZ() * 0.5
      );
      BlockHitResult hit = new BlockHitResult(location, support.getOpposite(), supportPos, false);
      return Homovore2Client.placements().useItemOnNow(context, hit, item, true);
   }

   private boolean placeCrystalNow(NetworkActionContext context, BlockPos base, Result crystal) {
      if (!crystal.found()) {
         return false;
      }

      Vec3 location = new Vec3(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5);
      BlockHitResult hit = new BlockHitResult(location, Direction.UP, base, false);
      boolean[] sent = new boolean[]{false};
      return InventoryUtil.withSwapNow(context, crystal, action -> sent[0] = action.place(crystal.hand(), hit, true)) && sent[0];
   }

   private void applyCompletions() {
      PistonCrystalModule.ActionCompletion completion;
      while ((completion = this.completions.poll()) != null) {
         if (completion.generation() == this.generation) {
            this.actionPending = false;
            int tick = mc.player == null ? 0 : mc.player.tickCount;
            long now = System.currentTimeMillis();

            for (BlockPos pos : completion.placed()) {
               this.renderMap.put(pos, now);
            }

            if (completion.kind() == PistonCrystalModule.ActionKind.DIRECT) {
               this.delayTicks = 0;

               for (BlockPos pos : completion.placed()) {
                  if (!pos.equals(completion.crystal())) {
                     this.placedContraption.put(pos, tick);
                  }
               }

               if (completion.success()) {
                  this.activeHead = completion.head();
                  this.activeCrystal = completion.crystal();
                  this.activePlaceTick = tick;
                  this.activeExpireTick = tick + 10;
               } else {
                  this.activeHead = null;
                  this.activeCrystal = null;
               }
            } else if (completion.success()) {
               for (BlockPos pos : completion.placed()) {
                  this.placedContraption.put(pos, tick);
               }
            }

            this.publishProtection();
         }
      }
   }

   private void publishProtection() {
      Set<BlockPos> blocks = Set.copyOf(this.placedContraption.keySet());
      Set<BlockPos> crystals = new HashSet<>();
      if (this.activeCrystal != null) {
         crystals.add(this.activeCrystal);
      }

      if (this.activeHead != null) {
         for (int x = -1; x <= 1; x++) {
            for (int y = 0; y <= 1; y++) {
               for (int z = -1; z <= 1; z++) {
                  crystals.add(this.activeHead.offset(x, y, z));
               }
            }
         }
      }

      this.protection.set(new PistonCrystalModule.Protection(blocks, Set.copyOf(crystals)));
   }

   public boolean isOwnPistonBlock(BlockPos pos) {
      return pos != null && this.isEnabled() && this.protection.get().blocks().contains(pos);
   }

   public boolean isOwnPistonBlock(int x, int y, int z) {
      return this.isEnabled() && this.protection.get().blocks().contains(new BlockPos(x, y, z));
   }

   public boolean isProtectedCrystal(int entityId, double x, double y, double z) {
      return !this.isEnabled() ? false : this.protection.get().crystals().contains(new BlockPos(Mth.floor(x), Mth.floor(y), Mth.floor(z)));
   }

   public boolean isProtectedCrystal(EndCrystal crystal) {
      return crystal != null && this.isProtectedCrystal(crystal.getId(), crystal.getX(), crystal.getY(), crystal.getZ());
   }

   private static Result crystalResult() {
      return InventoryUtil.find((stack, type) -> stack.is(Items.END_CRYSTAL) && type == ResultType.HOTBAR);
   }

   private boolean hotbarItem(Item item) {
      return InventoryUtil.find(item, Set.of(ResultType.HOTBAR)).found();
   }

   private Item pistonItem() {
      if (this.hotbarItem(Items.PISTON)) {
         return Items.PISTON;
      } else {
         return this.hotbarItem(Items.STICKY_PISTON) ? Items.STICKY_PISTON : null;
      }
   }

   private PistonCrystalModule.Setup findSetup() {
      List<Player> targets = this.findTargets();
      if (targets.isEmpty()) {
         this.lastDamage = 0.0F;
         return null;
      }

      Vec3 eye = mc.player.getEyePosition();
      PistonCrystalModule.Setup best = null;

      for (Player target : targets) {
         for (BlockPos head : this.headVectors(target)) {
            for (Direction dir : HORIZONTAL) {
               PistonCrystalModule.Setup side = this.sideSetup(target, head, dir, eye);
               if (side != null && (best == null || side.damage() > best.damage())) {
                  best = side;
               }

               PistonCrystalModule.Setup top = this.topSetup(target, head, dir, eye);
               if (top != null && (best == null || top.damage() > best.damage())) {
                  best = top;
               }
            }
         }
      }

      this.lastDamage = best == null ? 0.0F : best.damage();
      return best;
   }

   private Set<BlockPos> headVectors(Player target) {
      AABB box = target.getBoundingBox();
      boolean lowPose = target.getBbHeight() <= 1.0F;
      LinkedHashSet<BlockPos> heads = new LinkedHashSet<>();

      for (int x = minCell(box.minX); x <= maxCell(box.maxX); x++) {
         for (int y = minCell(box.minY); y <= maxCell(box.maxY); y++) {
            for (int z = minCell(box.minZ); z <= maxCell(box.maxZ); z++) {
               BlockPos cell = new BlockPos(x, y, z);
               if (lowPose) {
                  heads.add(cell);
               }

               heads.add(cell.above());
            }
         }
      }

      return heads;
   }

   private static int minCell(double value) {
      return Mth.floor(value + 1.0E-7);
   }

   private static int maxCell(double value) {
      return Mth.floor(value - 1.0E-7);
   }

   private PistonCrystalModule.Setup sideSetup(Player target, BlockPos head, Direction dir, Vec3 eye) {
      BlockPos crystalPos = head.relative(dir);
      BlockPos base = crystalPos.below();
      boolean placeBase = this.needsBase(base);
      if (placeBase && !this.canAutoBase(base)) {
         return null;
      } else if (mc.level.getBlockState(crystalPos).isAir() && mc.level.getBlockState(head).isAir()) {
         Vec3 explosion = new Vec3(head.getX() + 0.5, head.getY(), head.getZ() + 0.5);
         return this.buildSetup(target, dir, crystalPos, base, head.relative(dir, 2), head, explosion, eye, placeBase);
      } else {
         return null;
      }
   }

   private PistonCrystalModule.Setup topSetup(Player target, BlockPos head, Direction dir, Vec3 eye) {
      BlockPos base = head.relative(dir);
      BlockPos crystalPos = base.above();
      boolean placeBase = this.needsBase(base);
      if (placeBase && !this.canAutoBase(base)) {
         return null;
      }

      if (!mc.level.getBlockState(crystalPos).isAir()) {
         return null;
      }

      BlockPos destination = head.above();
      Vec3 explosion = mc.level.getBlockState(destination).isAir()
         ? new Vec3(destination.getX() + 0.5, destination.getY(), destination.getZ() + 0.5)
         : new Vec3(crystalPos.getX() + 0.5 - dir.getStepX() * 0.5, crystalPos.getY(), crystalPos.getZ() + 0.5 - dir.getStepZ() * 0.5);
      return this.buildSetup(target, dir, crystalPos, base, crystalPos.relative(dir), destination, explosion, eye, placeBase);
   }

   private PistonCrystalModule.Setup buildSetup(
      Player target, Direction dir, BlockPos crystalPos, BlockPos base, BlockPos pistonPos, BlockPos destination, Vec3 explosion, Vec3 eye, boolean placeBase
   ) {
      if (!this.canPlace(pistonPos) || !this.pistonCanExtend(pistonPos, dir) || this.itemInCrystalSpot(crystalPos)) {
         return null;
      }

      if (!outOfBlockReach(eye, pistonPos) && !outOfBlockReach(eye, base)) {
         AABB blastBox = new AABB(explosion.x - 1.0, explosion.y, explosion.z - 1.0, explosion.x + 1.0, explosion.y + 2.0, explosion.z + 1.0);
         if (RotationUtil.distanceTo(eye, blastBox) > 3.0) {
            return null;
         }

         BlockPos phantomBase = placeBase ? base : null;
         float damage = this.calcDamage(target, explosion, phantomBase);
         if (damage < this.minDamage.getValue()) {
            return null;
         }

         if (!this.safeForSelf(explosion, phantomBase)) {
            return null;
         }

         PistonCrystalModule.RedstoneSpot redstone = this.findRedstoneSpot(pistonPos, dir, explosion, eye, phantomBase);
         return redstone != null && !this.crystalObscuresPlacement(base, pistonPos, crystalPos, redstone.pos())
            ? new PistonCrystalModule.Setup(
               dir,
               pistonPos,
               this.supportFace(pistonPos, phantomBase),
               redstone.pos(),
               redstone.face(),
               crystalPos,
               base,
               placeBase ? this.supportFace(base) : null,
               destination,
               redstone.place(),
               placeBase,
               damage
            )
            : null;
      } else {
         return null;
      }
   }

   private boolean needsBase(BlockPos base) {
      BlockState state = mc.level.getBlockState(base);
      return !state.is(Blocks.OBSIDIAN) && !state.is(Blocks.BEDROCK);
   }

   private boolean canAutoBase(BlockPos base) {
      return this.autoBase.getValue() && this.hotbarItem(Items.OBSIDIAN) && this.canPlace(base);
   }

   private boolean pistonCanExtend(BlockPos pistonPos, Direction placementLook) {
      BlockState state = mc.level.getBlockState(pistonPos.relative(placementLook.getOpposite()));
      return state.isAir() || state.canBeReplaced();
   }

   private boolean canPlace(BlockPos pos) {
      return !mc.level.getBlockState(pos).canBeReplaced()
         ? false
         : mc.level.getEntities((Entity)null, new AABB(pos), entity -> !entity.isRemoved() && !entity.isSpectator() && entity.blocksBuilding).isEmpty();
   }

   private boolean crystalObscuresPlacement(BlockPos... positions) {
      for (BlockPos position : positions) {
         if (position != null && !mc.level.getEntitiesOfClass(EndCrystal.class, new AABB(position), Entity::isAlive).isEmpty()) {
            return true;
         }
      }

      return false;
   }

   private boolean itemInCrystalSpot(BlockPos crystalPos) {
      AABB box = new AABB(crystalPos.getX(), crystalPos.getY(), crystalPos.getZ(), crystalPos.getX() + 1, crystalPos.getY() + 2, crystalPos.getZ() + 1);
      return !mc.level.getEntitiesOfClass(ItemEntity.class, box).isEmpty();
   }

   private Direction supportFace(BlockPos pos, BlockPos... phantoms) {
      Direction best = null;
      double bestDistance = Double.MAX_VALUE;
      Vec3 eye = mc.player.getEyePosition();

      for (Direction direction : Direction.values()) {
         BlockPos neighbor = pos.relative(direction);
         BlockState state = mc.level.getBlockState(neighbor);
         if (!state.isAir() && !state.canBeReplaced() && state.getFluidState().isEmpty()) {
            double distance = eye.distanceToSqr(Vec3.atCenterOf(neighbor));
            if (distance < bestDistance) {
               best = direction;
               bestDistance = distance;
            }
         }
      }

      if (best != null) {
         return best;
      }

      for (Direction direction : Direction.values()) {
         BlockPos neighbor = pos.relative(direction);

         for (BlockPos phantom : phantoms) {
            if (phantom != null && phantom.equals(neighbor)) {
               return direction;
            }
         }
      }

      return null;
   }

   private static boolean outOfBlockReach(Vec3 eye, BlockPos pos) {
      return RotationUtil.distanceTo(eye, new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1.0, pos.getY() + 1.0, pos.getZ() + 1.0)) > 4.5;
   }

   private PistonCrystalModule.RedstoneSpot findRedstoneSpot(BlockPos pistonPos, Direction dir, Vec3 explosion, Vec3 eye, BlockPos phantomBase) {
      BlockPos[] candidates = new BlockPos[]{
         pistonPos.above(), pistonPos.relative(dir), pistonPos.relative(dir.getClockWise()), pistonPos.relative(dir.getCounterClockWise()), pistonPos.below()
      };

      for (BlockPos pos : candidates) {
         if (mc.level.getBlockState(pos).is(Blocks.REDSTONE_BLOCK)) {
            return new PistonCrystalModule.RedstoneSpot(pos, null, false);
         }
      }

      PistonCrystalModule.RedstoneSpot fallback = null;

      for (BlockPos pos : candidates) {
         if (this.canPlace(pos) && !outOfBlockReach(eye, pos)) {
            PistonCrystalModule.RedstoneSpot candidate = new PistonCrystalModule.RedstoneSpot(pos, this.supportFace(pos, pistonPos, phantomBase), true);
            if (this.redstoneSafe(pos, explosion)) {
               return candidate;
            }

            if (fallback == null) {
               fallback = candidate;
            }
         }
      }

      return fallback;
   }

   private boolean redstoneSafe(BlockPos pos, Vec3 explosion) {
      Vec3 target = Vec3.atCenterOf(pos);
      if (explosion.distanceToSqr(target) > 36.0) {
         return true;
      }

      Vec3 difference = target.subtract(explosion);
      int steps = (int)Math.ceil(difference.length() / 0.25);
      long previous = Long.MIN_VALUE;

      for (int i = 1; i < steps; i++) {
         double scale = (double)i / steps;
         this.rayCursor
            .set(Mth.floor(explosion.x + difference.x * scale), Mth.floor(explosion.y + difference.y * scale), Mth.floor(explosion.z + difference.z * scale));
         long packed = this.rayCursor.asLong();
         if (packed != previous) {
            previous = packed;
            if (this.rayCursor.equals(pos)) {
               break;
            }

            if (mc.level.getBlockState(this.rayCursor).getBlock().getExplosionResistance() >= 600.0F) {
               return true;
            }
         }
      }

      return false;
   }

   private List<Player> findTargets() {
      List<Player> result = new ArrayList<>();

      for (Player player : mc.level.players()) {
         if (player != mc.player
            && !player.isDeadOrDying()
            && !Homovore2Client.friends().isFriend(player)
            && !(mc.player.distanceToSqr(player) > 100.0)
            && (!(player.getBbHeight() > 1.0F) || !this.isPhased(player))) {
            result.add(player);
         }
      }

      result.sort((first, second) -> Double.compare(mc.player.distanceToSqr(first), mc.player.distanceToSqr(second)));
      return result;
   }

   private boolean isPhased(Player target) {
      AABB box = target.getBoundingBox().deflate(0.001);
      MutableBlockPos cursor = new MutableBlockPos();

      for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
         for (int y = Mth.floor(box.minY); y <= Mth.floor(box.maxY); y++) {
            for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) {
               cursor.set(x, y, z);
               BlockState state = mc.level.getBlockState(cursor);
               VoxelShape shape = state.getCollisionShape(mc.level, cursor);
               if (!state.isAir() && !shape.isEmpty() && shape.bounds().move(x, y, z).intersects(box)) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   private boolean safeForSelf(Vec3 explosion, BlockPos phantomBase) {
      return ExplosionMath.safeForSelf(
         this.calcDamage(mc.player, explosion, phantomBase),
         this.maxSelfDamage.getValue(),
         mc.player.getHealth() + mc.player.getAbsorptionAmount(),
         mc.player.getAbilities().invulnerable
      );
   }

   private float calcDamage(Player target, Vec3 explosion, BlockPos phantomBase) {
      if (target.getAbilities().invulnerable) {
         return 0.0F;
      }

      double distance = target.distanceToSqr(explosion);
      double exposure = phantomBase == null
         ? ExplosionMath.exposure(mc.level, explosion, target)
         : ExplosionMath.exposure(mc.level, explosion, target, phantomBase);
      return (float)ExplosionMath.damage(
         distance,
         exposure,
         target.getArmorValue(),
         target.getAttributeValue(Attributes.ARMOR_TOUGHNESS),
         ExplosionMath.resistanceFactor(target),
         ExplosionMath.protectionPoints(target),
         mc.level.getDifficulty().getId()
      );
   }

   @Override
   public void onRender3D(CameraRenderState camera, float partialTick) {
      if (this.render.getValue() && !this.renderMap.isEmpty()) {
         long now = System.currentTimeMillis();

         for (Entry<BlockPos, Long> entry : this.renderMap.entrySet()) {
            float alpha = BlockRender.alpha(entry.getValue(), now, this.fadeTime.getValue());
            if (!(alpha <= 0.0F)) {
               BlockRender.cuboid(
                  entry.getKey(),
                  this.outlineColor.getValue(),
                  this.fillColor.getValue(),
                  this.lineWidth.getValue().floatValue(),
                  alpha,
                  this.throughWalls.getValue()
               );
            }
         }
      }
   }

   public float lastDamage() {
      return this.lastDamage;
   }

   private record ActionCompletion(
      long generation, PistonCrystalModule.ActionKind kind, boolean success, List<BlockPos> placed, BlockPos head, BlockPos crystal
   ) {
   }

   private enum ActionKind {
      DIRECT,
      BASE;
   }

   private record NetworkResult(boolean success, List<BlockPos> placed) {
   }

   private record Protection(Set<BlockPos> blocks, Set<BlockPos> crystals) {
      private static final PistonCrystalModule.Protection EMPTY = new PistonCrystalModule.Protection(Set.of(), Set.of());
   }

   private record RedstoneSpot(BlockPos pos, Direction face, boolean place) {
   }

   private record Setup(
      Direction dir,
      BlockPos piston,
      Direction pistonFace,
      BlockPos redstone,
      Direction redstoneFace,
      BlockPos crystal,
      BlockPos base,
      Direction baseFace,
      BlockPos head,
      boolean placeRedstone,
      boolean placeBase,
      float damage
   ) {
   }
}
