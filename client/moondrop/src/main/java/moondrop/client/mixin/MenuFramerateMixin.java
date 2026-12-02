package moondrop.client.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 메뉴 프레임 제한: 바닐라는 월드가 없으면 무조건 60 FPS 로 묶는다. 그래서 창을 끌면 끊겨 보인다.
 * 메뉴(화면이 열려 있고 로딩 중이 아닐 때)에서는 모니터 주사율까지 허용한다. 사용자의 최대 프레임 설정은 넘지 않는다.
 * 로딩 화면 중에는 바닐라대로 60 (로딩에 CPU 를 양보).
 */
@Mixin(Minecraft.class)
public abstract class MenuFramerateMixin {

    @Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true)
    private void moondrop$menuFramerate(CallbackInfoReturnable<Integer> cir) {
        Minecraft self = (Minecraft) (Object) this;
        if (self.level == null && self.screen != null && self.overlay == null && cir.getReturnValueI() == 60) {
            int refresh = Math.max(60, self.getWindow().getRefreshRate());
            int userLimit = self.getWindow().getFramerateLimit();
            cir.setReturnValue(Math.min(refresh, userLimit));
        }
    }
}
