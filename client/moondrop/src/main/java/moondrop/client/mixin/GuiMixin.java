package moondrop.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import moondrop.client.perf.FrameStats;

@Mixin(Gui.class)
public abstract class GuiMixin {

    /** 인게임 HUD 맨 위에 FPS와 하위 1%/0.1% 표시. F3 화면이 열려 있으면 숨긴다. */
    @Inject(method = "render", at = @At("TAIL"))
    private void moondrop$renderHud(PoseStack poseStack, float partialTick, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (!moondrop.client.MoondropConfig.fpsHud || mc.options.renderDebug) {
            return;
        }
        mc.font.drawShadow(poseStack, FrameStats.hudText(), 2.0F, 2.0F, 0xFFFFFF);
    }
}
