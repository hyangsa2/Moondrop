package moondrop.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import moondrop.client.gui.theme.Draw;
import moondrop.client.gui.theme.Theme;

/** 슬라이더: 채워진 만큼 아래쪽 강조선 + 평면 손잡이. */
@Mixin(AbstractSliderButton.class)
public abstract class AbstractSliderButtonMixin {
    @Shadow
    protected double value;

    @Inject(method = "renderBg", at = @At("HEAD"), cancellable = true)
    private void moondrop$flatKnob(PoseStack pose, Minecraft mc, int mouseX, int mouseY, CallbackInfo ci) {
        if (!Theme.enabled()) {
            return;
        }
        AbstractWidget self = (AbstractWidget) (Object) this;
        int x = self.x;
        int y = self.y;
        int w = self.getWidth();
        int h = self.getHeight();
        boolean hovered = self.active && self.isHovered();
        int kx = x + (int) (this.value * (w - 8));

        Draw.rect(pose, x + 2, y + h - 2, kx + 4, y + h - 1, 0xB0FFFFFF);
        Draw.roundRect(pose, kx, y + 2, kx + 8, y + h - 2, hovered ? 0xFF3A3A3A : 0xFF262626);
        Draw.outline(pose, kx, y + 2, kx + 8, y + h - 2, hovered ? 0xFFD0D0D0 : 0xFF5A5A5A);
        ci.cancel();
    }
}
