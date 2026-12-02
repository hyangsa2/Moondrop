package moondrop.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import moondrop.client.gui.desktop.Desktop;
import moondrop.client.gui.theme.Backdrop;
import moondrop.client.gui.theme.Draw;
import moondrop.client.gui.theme.Theme;

@Mixin(Screen.class)
public abstract class ScreenMixin {
    @Shadow
    public int width;
    @Shadow
    public int height;

    /** 메뉴 화면의 흙 배경 → Moondrop 밤하늘 배경 (옵션, 월드 선택, 접속 중 화면 등 전부). */
    @Inject(method = "renderDirtBackground", at = @At("HEAD"), cancellable = true)
    private void moondrop$backdrop(int vOffset, CallbackInfo ci) {
        if (!Theme.enabled()) {
            return;
        }
        if (Desktop.isRenderingHosted()) {
            // 데스크톱 창 안: 창 바탕색만 (밤하늘은 바깥 데스크톱에 이미 있다)
            Draw.rect(new PoseStack(), 0, 0, this.width, this.height, 0xFF0B0B0B);
        } else {
            Backdrop.render(new PoseStack(), this.width, this.height, false);
        }
        ci.cancel();
    }
}
