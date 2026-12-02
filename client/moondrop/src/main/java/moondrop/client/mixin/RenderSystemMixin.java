package moondrop.client.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import moondrop.client.perf.FramePacer;

@Mixin(RenderSystem.class)
public abstract class RenderSystemMixin {

    /** 바닐라 프레임 제한기를 정밀 제한기로 대체 (FramePacer 문서 참고). */
    @Inject(method = "limitDisplayFPS", at = @At("HEAD"), cancellable = true, remap = false)
    private static void moondrop$limitDisplayFps(int fps, CallbackInfo ci) {
        if (FramePacer.enabled()) {
            FramePacer.limit(fps);
            ci.cancel();
        }
    }
}
