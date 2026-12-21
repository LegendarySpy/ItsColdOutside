package dev.legendaryspy.itscoldoutside;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import org.joml.*;

/**
 * Storm fog over the finished sky. Vanilla's sky fades into the fog by itself, but mods that draw
 * their own often ignore it and leave the hills outlined against a clear sky.
 */
public final class Veil {
  /** The storm's fog color this frame. */
  public static final Vector4f fog = new Vector4f();

  private static GpuBuffer screen;

  public static void draw(RenderPass pass) {
    float m = Flurries.whiteout();
    if (m < .001f) return;
    if (screen == null) screen = screen();
    // Straight ahead of the camera, so the view rotation stays out of it.
    var transform =
        RenderSystem.getDynamicUniforms()
            .writeTransform(
                new Matrix4f(), new Vector4f(fog.x(), fog.y(), fog.z(), m * m * (3 - 2 * m)));
    var pipeline =
        RenderPipelines.sky(
            new RenderPipelines.SkyParameters(SkyRenderer.SkyElement.SUNRISE_SUNSET));
    pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
    RenderSystem.bindDefaultUniforms(pass);
    pass.setUniform("DynamicTransforms", transform);
    pass.setVertexBuffer(0, screen.slice());
    pass.draw(4, 1, 0, 0);
  }

  /** One quad wide enough to fill the view at any field of view. */
  private static GpuBuffer screen() {
    var format = DefaultVertexFormat.POSITION_COLOR;
    try (var bytes = ByteBufferBuilder.exactlySized(4 * format.getVertexSize())) {
      var quad = new BufferBuilder(bytes, PrimitiveTopology.TRIANGLE_FAN, format);
      quad.addVertex(-1000, -1000, -10).setColor(-1);
      quad.addVertex(1000, -1000, -10).setColor(-1);
      quad.addVertex(1000, 1000, -10).setColor(-1);
      quad.addVertex(-1000, 1000, -10).setColor(-1);
      try (var mesh = quad.buildOrThrow()) {
        return RenderSystem.getDevice()
            .createBuffer(() -> "Storm veil", GpuBuffer.USAGE_VERTEX, mesh.vertexBuffer());
      }
    }
  }
}
