package dev.dov.hack.champ.client.render.world;

import dev.jadyen.hack.champ.natives.NativeCapabilities;
import dev.dov.hack.champ.client.render.ui.UiRenderer;

import dev.dov.hack.champ.client.render.batch.BoxBatch;
import dev.dov.hack.champ.client.render.batch.LineBatch;
import dev.dov.hack.champ.client.render.batch.TracerBatch;
import dev.dov.hack.champ.client.render.batch.ParticleBatch;
import dev.dov.hack.champ.client.render.batch.VoxelBatch;
import dev.dov.hack.champ.client.render.batch.RenderBatch;
import dev.dov.hack.champ.client.render.batch.MultiTextureEffectBatch;
import dev.dov.hack.champ.client.render.batch.MinecraftTextBatch;
import dev.dov.hack.champ.client.render.world.DepthTestedWorldGeometry;
import dev.dov.hack.champ.client.render.world.OverlayWorldGeometry;
import dev.dov.hack.champ.client.render.texture.TexturePasses;
import dev.dov.hack.champ.client.render.texture.ItemTextureCache;
import dev.dov.hack.champ.client.render.bridge.GlTextureBridge;
import dev.dov.hack.champ.client.render.bridge.MinecraftRenderPass;
import dev.dov.hack.champ.client.render.bridge.MinecraftRenderState;
import dev.dov.hack.champ.client.render.ui.GuiDimensions;
import dev.dov.hack.champ.client.render.ui.GuiProjection;
import dev.dov.hack.champ.client.render.NativeMemoryWrites;
import dev.dov.hack.champ.client.render.FramebufferBlur;
import com.mojang.blaze3d.textures.GpuTextureView;
import dev.dov.hack.champ.client.ChampClient;
import dev.dov.hack.champ.client.gfx.EffectBatch;
import dev.dov.hack.champ.client.gfx.IndexedTextureEffectBatch;
import dev.dov.hack.champ.client.gui.ClientScreen;
import dev.dov.hack.champ.client.gfx.buffer.Buffer;
import dev.dov.hack.champ.client.gfx.buffer.BufferInfo;
import dev.dov.hack.champ.client.gfx.command.CommandEncoder;
import dev.dov.hack.champ.client.gfx.command.RenderPass;
import dev.dov.hack.champ.client.gfx.device.RenderDevice;
import dev.dov.hack.champ.client.gfx.texture.Texture;
import dev.dov.hack.champ.client.gfx.texture.TextureInfo.TextureAccess;
import dev.dov.hack.champ.client.gfx.texture.TextureInfo.TextureFormat;
import dev.dov.hack.champ.client.gfx.texture.TextureInfo;
import dev.dov.hack.champ.client.gfx.texture.TextureInfo.TextureLayout;
import dev.dov.hack.champ.client.gfx.texture.TextureView;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

public final class WorldRenderContext {
    private static final int UNIFORM_USAGE = 2;
    private static final long CAMERA_UNIFORM_BYTES = 160;
    private static final long COMPOSITION_UNIFORM_BYTES = 64;
    private static final int COLOR_TEXTURE_USAGE = 9;

    
    public Vec3d cameraPosition = Vec3d.ZERO;
    
    public Matrix4f viewProjectionMatrix;

    private final DepthTestedWorldGeometry depthTestedGeometry;
    private final OverlayWorldGeometry overlayGeometry;
    private final RenderDevice device;
    private final Buffer cameraUniforms;
    private final Buffer compositionUniforms;
    private final EffectBatch worldComposite;
    private final EffectBatch backgroundComposite;
    private Texture worldColorTexture;
    private GpuTextureView minecraftColorSource;
    private TextureView minecraftColorView;

    public WorldRenderContext(RenderDevice device) {
        this.device = device;
        cameraUniforms = device.createBuffer(BufferInfo.builder().usage(UNIFORM_USAGE)
                .size(CAMERA_UNIFORM_BYTES).mapped(true).dynamic(true).build());
        depthTestedGeometry = new DepthTestedWorldGeometry(device, cameraUniforms);
        overlayGeometry = new OverlayWorldGeometry(device, cameraUniforms);
        compositionUniforms = device.createBuffer(BufferInfo.builder().usage(UNIFORM_USAGE)
                .size(COMPOSITION_UNIFORM_BYTES).dynamic(true).mapped(true).build());
        worldComposite = device.NativeCapabilities().sampledImageArrays()
                ? new MultiTextureEffectBatch(device, compositionUniforms, false, false, true)
                : new IndexedTextureEffectBatch(device, compositionUniforms, false, false, true);
        backgroundComposite = device.NativeCapabilities().sampledImageArrays()
                ? new MultiTextureEffectBatch(device, compositionUniforms, true, false, false)
                : new IndexedTextureEffectBatch(device, compositionUniforms, true, false, false);
        allocateWorldColor();
    }

    private void allocateWorldColor() {
        Framebuffer framebuffer = MinecraftRenderState.getFramebuffer(MinecraftClient.getInstance());
        worldColorTexture = device.createTexture(TextureInfo.builder()
                .width(framebuffer.textureWidth).height(framebuffer.textureHeight)
                .format(TextureFormat.BGRA8Unorm).usage(COLOR_TEXTURE_USAGE).build());
        worldColorTexture.views[0].yFlipped = GlTextureBridge.isYFlipped();
    }

    
    public void setMatrices(Matrix4f view, Matrix4f projection) {
        Camera camera = MinecraftRenderState.getCamera(MinecraftClient.getInstance());
        cameraPosition = camera.getCameraPos();
        viewProjectionMatrix = new Matrix4f(projection).mul(view);
        long address = cameraUniforms.mappedAddress();
        NativeMemoryWrites.putMatrix4f(address, view);
        NativeMemoryWrites.putMatrix4f(address + 64L, projection);
        NativeMemoryWrites.putFloat3(address + 128L, (float) cameraPosition.x, (float) cameraPosition.y, (float) cameraPosition.z);
        Framebuffer framebuffer = MinecraftRenderState.getFramebuffer(MinecraftClient.getInstance());
        NativeMemoryWrites.putFloat2(address + 144L, framebuffer.textureWidth, framebuffer.textureHeight);
    }

    
    public void beginFrame() {
        Framebuffer framebuffer = MinecraftRenderState.getFramebuffer(MinecraftClient.getInstance());
        if (worldColorTexture.width != framebuffer.textureWidth
                || worldColorTexture.height != framebuffer.textureHeight) {
            device.release(worldColorTexture);
            allocateWorldColor();
        }
        long address = compositionUniforms.mappedAddress();
        Matrix4f projection = GlTextureBridge.isYFlipped()
                ? new Matrix4f().ortho(0.0F, GuiDimensions.width(), 0.0F, GuiDimensions.height(), -1000.0F, 1000.0F, device.isVulkan())
                : GuiProjection.create(device);
        NativeMemoryWrites.putMatrix4f(address, projection);
        depthTestedGeometry.beginFrame();
        overlayGeometry.beginFrame();
        worldComposite.reset();
        backgroundComposite.reset();
    }

    
    public void flush() {
        depthTestedGeometry.renderTo(worldColorTexture.views[0]);
        overlayGeometry.renderTo(worldColorTexture.views[0]);
        CommandEncoder commands = ChampClient.commandEncoder;
        if (!(MinecraftRenderState.getScreen() instanceof ClientScreen)) {
            ChampClient.uiRenderer.updateBackdrop(commands);
        }
        commands.transitionTexture(worldColorTexture.views[0], 2, TextureAccess.SAMPLED, TextureLayout.SHADER_READ_ONLY);
        worldComposite.draw(worldColorTexture.views[0], 0.0F, 0.0F, GuiDimensions.width(), GuiDimensions.height(), 0.0F, 1.0F, 0.0F);
        if (ChampClient.externalRendererActive) {
            return;
        }
        beginTarget(commands, mainColorTexture(), OptionalInt.empty());
    }

    
    public void beginTarget(CommandEncoder commands, TextureView target, OptionalInt clearColor) {
        worldComposite.prepare(commands);
        commands.transitionTexture(target, 2, TextureAccess.COLOR_ATTACHMENT, TextureLayout.COLOR_ATTACHMENT);
        RenderPass pass = commands.beginRenderPass(target, clearColor, null, OptionalDouble.empty());
        device.setViewportToTexture(pass, target);
        worldComposite.draw(commands, pass);
        pass.end();
    }

    
    public void compositeToTarget(CommandEncoder commands, TextureView target, TextureView source) {
        commands.transitionTexture(source, 2, TextureAccess.SAMPLED, TextureLayout.SHADER_READ_ONLY);
        backgroundComposite.draw(source, 0.0F, 0.0F, GuiDimensions.width(), GuiDimensions.height(), 0.0F, 1.0F, 0, GlTextureBridge.isYFlipped(), 0.0F);
        backgroundComposite.prepare(commands);
        worldComposite.prepare(commands);
        commands.transitionTexture(target, 2, TextureAccess.COLOR_ATTACHMENT, TextureLayout.COLOR_ATTACHMENT);
        RenderPass pass = commands.beginRenderPass(target, OptionalInt.of(0xFF000000), null, OptionalDouble.empty());
        device.setViewportToTexture(pass, target);
        backgroundComposite.draw(commands, pass);
        worldComposite.draw(commands, pass);
        pass.end();
    }

    
    public TextureView mainColorTexture() {
        GpuTextureView source = MinecraftRenderState.getFramebuffer(MinecraftClient.getInstance()).getColorAttachmentView();
        if (source != minecraftColorSource) {
            minecraftColorSource = source;
            minecraftColorView = GlTextureBridge.importColor(device, source);
        }
        return minecraftColorView;
    }

    
    public void destroy() {
        worldComposite.destroy();
        backgroundComposite.destroy();
        depthTestedGeometry.destroy();
        overlayGeometry.destroy();
    }

    public DepthTestedWorldGeometry getDepthTestedGeometry() {
        return depthTestedGeometry;
    }

    public OverlayWorldGeometry getOverlayGeometry() {
        return overlayGeometry;
    }
}
