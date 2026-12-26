package dev.leonetic.event.impl;

import dev.leonetic.event.Event;
import net.minecraft.client.renderer.state.level.CameraRenderState;

public class Render3DEvent extends Event {
   private final CameraRenderState camera;
   private final float delta;

   public Render3DEvent(CameraRenderState camera, float delta) {
      this.camera = camera;
      this.delta = delta;
   }

   public CameraRenderState getCamera() {
      return this.camera;
   }

   public float getDelta() {
      return this.delta;
   }
}
