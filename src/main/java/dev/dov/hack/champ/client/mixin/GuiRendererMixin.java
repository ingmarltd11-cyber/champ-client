package dev.dov.hack.champ.client.mixin;
import dev.dov.hack.champ.client.platform.Platform;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.dov.hack.champ.client.ChampClient;
import dev.dov.hack.champ.client.event.render.HudRenderEvent;
import dev.dov.hack.champ.client.handlers.rotation.RotationPriority;
import dev.dov.hack.champ.client.render.bridge.DrawContextAdapter;
import dev.dov.hack.champ.client.render.bridge.MinecraftRenderState;
import dev.dov.hack.champ.client.render.FramebufferBlur;
import dev.dov.hack.champ.client.render.ui.UiRenderer;
import dev.dov.hack.champ.client.gui.ClientScreen;
import dev.dov.hack.champ.client.render.player.PlayerPreviewRenderer;
import dev.dov.hack.champ.client.gfx.command.CommandEncoder;
import java.util.OptionalInt;
import java.util.function.Supplier;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
public abstract class GuiRendererMixin implements Platform.GuiLoop {
    @Shadow @Final private GuiRenderState state;
    @Unique private boolean champ$mainGuiPass;
    @Unique private boolean champ$pendingHud;
    @Unique private boolean champ$drawHudBeforeBlur;
    @Unique private boolean champ$mirrorDraws;

    
    @Unique
    private static boolean champ$shouldDeferHud() {
        try {
            Class.forName(RotationPriority.class.getName(), true, RotationPriority.class.getClassLoader());
            Class.forName(Screen.class.getName(), true, Screen.class.getClassLoader());
        } catch (ClassNotFoundException missingResolvedClass) {
            throw new IllegalStateException("Resolved class initialization failed", missingResolvedClass);
        }
        Screen screen = MinecraftRenderState.getScreen();
        if (screen instanceof ClientScreen) {
            return true;
        }
        return screen == null && !MinecraftRenderState.hasOverlay();
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;prepare()V"))
    private void prepareHudPass(CallbackInfo callback) {
        champ$pendingHud = false;
        champ$drawHudBeforeBlur = false;
        champ$mirrorDraws = false;
        if (champ$mainGuiPass && !ChampClient.eventsDisabled && ChampClient.uiRenderer != null && ChampClient.commandEncoder != null
                && MinecraftClient.getInstance().world != null) {
            if (!ChampClient.externalRendererActive && MinecraftRenderState.getScreen() instanceof ClientScreen) {
                ChampClient.uiRenderer.updateBackdrop();
            }
            ChampClient.uiRenderer.renderPendingItems();
            PlayerPreviewRenderer.beginFrame();
            if (!champ$shouldDeferHud() && MinecraftRenderState.hasOverlay()) {
                if (!ChampClient.externalRendererActive) {
                    champ$renderHud(false);
                }
            } else {
                champ$pendingHud = true;
                if (!champ$shouldDeferHud()) {
                    champ$drawHudBeforeBlur = ((Platform.GuiState) state).prepareScreenBlurLayer();
                }
            }
        }
    }

    @WrapOperation(method = "renderPreparedDraws", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/GameRenderer;renderBlur()V"))
    private void renderHudAtBlur(GameRenderer renderer, Operation<Void> original) {
        if (champ$drawHudBeforeBlur) {
            champ$drawHudBeforeBlur = false;
            champ$pendingHud = false;
            if (ChampClient.externalRendererActive) {
                champ$mirrorDraws = true;
                champ$renderHudToOverlay();
            } else {
                champ$renderHud(false);
            }
        }
        if (!((Platform.GuiState) state).isScreenBlurLayerInstalled()) {
            original.call(renderer);
            if (champ$mirrorDraws) {
                ChampClient.externalRenderer.framebufferBlur().applyBlur();
            }
        }
    }

    @WrapOperation(method = "renderPreparedDraws", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Ljava/util/function/Supplier;Lnet/minecraft/client/gl/Framebuffer;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lcom/mojang/blaze3d/buffers/GpuBuffer;Lcom/mojang/blaze3d/vertex/VertexFormat$IndexType;II)V", ordinal = 1))
    private void mirrorGuiDraw(GuiRenderer renderer, Supplier<String> label, Framebuffer target, GpuBufferSlice dynamicTransforms, GpuBufferSlice fog, GpuBuffer indices, VertexFormat.IndexType indexType, int start, int end, Operation<Void> original) {
        original.call(renderer, label, target, dynamicTransforms, fog, indices, indexType, start, end);
        if (champ$mirrorDraws) {
            Framebuffer overlay = ChampClient.externalRenderer.framebufferBlur().framebuffer();
            original.call(renderer, label, overlay, dynamicTransforms, fog, indices, indexType, start, end);
        }
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;renderPreparedDraws(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V", shift = At.Shift.AFTER))
    private void finishPendingHud(CallbackInfo callback) {
        if (champ$pendingHud) {
            champ$pendingHud = false;
            champ$drawHudBeforeBlur = false;
            champ$renderHud(false);
        }
    }

    @Unique
    private void champ$renderHud(boolean updateBackdrop) {
        UiRenderer renderer = ChampClient.uiRenderer;
        if (updateBackdrop) {
            renderer.updateBackdrop();
        }
        renderer.beginFrame();
        champ$postHudEvent();
        renderer.endFrame();
    }

    @Unique
    private void champ$renderHudToOverlay() {
        FramebufferBlur overlay = ChampClient.externalRenderer.framebufferBlur();
        overlay.captureMainFramebuffer();
        CommandEncoder encoder = ChampClient.commandEncoder;
        ChampClient.worldRenderer.beginTarget(encoder, overlay.colorTexture(), OptionalInt.empty());
        ChampClient.uiRenderer.beginFrame(encoder, overlay.colorTexture(), overlay.depthTexture(), OptionalInt.empty());
        champ$postHudEvent();
        ChampClient.uiRenderer.endFrame();
    }

    @Unique
    private void champ$postHudEvent() {
        MinecraftClient client = MinecraftClient.getInstance();
        int mouseX = (int) client.mouse.getScaledX(client.getWindow());
        int mouseY = (int) client.mouse.getScaledY(client.getWindow());
        DrawContext drawContext = new DrawContext(client, state, mouseX, mouseY);
        UiRenderer renderer = ChampClient.uiRenderer;
        new HudRenderEvent(new MatrixStack(), client.getRenderTickCounter().getTickProgress(true), DrawContextAdapter.wrap(drawContext), renderer, renderer.backdropTexture).post();
    }

    @Override
    public void setMainGuiPass(boolean mainGuiPass) {
        champ$mainGuiPass = mainGuiPass;
    }
}
