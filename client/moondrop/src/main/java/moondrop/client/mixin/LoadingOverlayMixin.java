package moondrop.client.mixin;

import java.util.Optional;
import java.util.function.Consumer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import moondrop.client.boot.BootScreen;

/**
 * 모장 로딩 화면 → OS 부팅 스타일 화면.
 *
 * <p>바닐라 render 의 "그리기"(배경 fill, 로고 blit, 진행 막대)만 끄고, 완료 처리 로직
 * (페이드 아웃, onFinish 호출, 오버레이 제거)은 그대로 둔다. 그 뒤(RETURN)에 부팅 화면을 그린다.
 */
@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin {
    @Shadow
    @Final
    private ReloadInstance reload;
    @Shadow
    @Final
    private boolean fadeIn;
    @Shadow
    private float currentProgress;
    @Shadow
    private long fadeOutStart;
    @Shadow
    private long fadeInStart;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void moondrop$created(Minecraft mc, ReloadInstance reload, Consumer<Optional<Throwable>> onFinish,
            boolean fadeIn, CallbackInfo ci) {
        BootScreen.onOverlayCreated();
    }

    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/LoadingOverlay;fill(Lcom/mojang/blaze3d/vertex/PoseStack;IIIII)V"))
    private void moondrop$noBrandBackground(PoseStack pose, int x1, int y1, int x2, int y2, int color) {
        if (!BootScreen.enabled()) {
            GuiComponent.fill(pose, x1, y1, x2, y2, color);
        }
    }

    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/LoadingOverlay;blit(Lcom/mojang/blaze3d/vertex/PoseStack;IIIIFFIIII)V"))
    private void moondrop$noLogo(PoseStack pose, int x, int y, int w, int h, float u, float v, int uw, int vh, int tw, int th) {
        if (!BootScreen.enabled()) {
            GuiComponent.blit(pose, x, y, w, h, u, v, uw, vh, tw, th);
        }
    }

    @Inject(method = "drawProgressBar", at = @At("HEAD"), cancellable = true)
    private void moondrop$noBar(PoseStack pose, int x1, int y1, int x2, int y2, float alpha, CallbackInfo ci) {
        if (BootScreen.enabled()) {
            ci.cancel();
        }
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void moondrop$bootScreen(PoseStack pose, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (!BootScreen.enabled()) {
            return;
        }
        long now = Util.getMillis();
        float alpha;
        if (this.fadeOutStart > -1L) {
            // 리로드 완료 후: 0.35초 유지했다가 0.5초 동안 사라짐 (바닐라 오버레이는 2초 뒤 제거된다)
            float f = (now - this.fadeOutStart) / 1000.0F;
            alpha = 1.0F - Math.max(0F, Math.min(1F, (f - 0.35F) / 0.5F));
        } else if (this.fadeIn && this.fadeInStart > -1L) {
            alpha = Math.max(0F, Math.min(1F, (now - this.fadeInStart) / 300.0F));
        } else {
            alpha = 1.0F;
        }
        Minecraft mc = Minecraft.getInstance();
        float progress = Math.max(this.currentProgress, this.reload.getActualProgress() * 0.98F);
        BootScreen.render(pose, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), alpha, progress);
    }
}
