package moondrop.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import moondrop.client.gui.theme.Draw;
import moondrop.client.gui.theme.RowStyle;
import moondrop.client.gui.theme.Theme;

/**
 * 버튼을 평면 스타일로: 어두운 반투명 바탕 + 얇은 테두리, 마우스를 올리면 밝아지고 왼쪽에 강조 막대.
 * 자체 renderButton 을 가진 위젯(체크박스, 아이콘 버튼)은 바닐라 그대로다.
 */
@Mixin(AbstractWidget.class)
public abstract class AbstractWidgetMixin extends GuiComponent {
    @Shadow
    public int x;
    @Shadow
    public int y;
    @Shadow
    protected int width;
    @Shadow
    protected int height;
    @Shadow
    public boolean active;
    @Shadow
    protected float alpha;

    @Shadow
    public abstract boolean isHovered();

    @Shadow
    public abstract Component getMessage();

    @Shadow
    protected void renderBg(PoseStack pose, Minecraft mc, int mouseX, int mouseY) {
    }

    @Inject(method = "renderButton", at = @At("HEAD"), cancellable = true)
    private void moondrop$flatButton(PoseStack pose, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (!Theme.enabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        boolean hovered = this.active && this.isHovered();
        float a = this.alpha;
        int x1 = this.x;
        int y1 = this.y;
        int x2 = this.x + this.width;
        int y2 = this.y + this.height;

        int bg = !this.active ? Theme.BUTTON_DISABLED : hovered ? Theme.BUTTON_HOVER : Theme.BUTTON;
        int border = !this.active ? Theme.BORDER_SOFT : hovered ? Theme.BORDER_HOVER : Theme.BORDER;
        Draw.roundRect(pose, x1, y1, x2, y2, Theme.alpha(bg, a));
        Draw.outline(pose, x1, y1, x2, y2, Theme.alpha(border, a));
        if (hovered) {
            Draw.rect(pose, x1 + 1, y1 + 3, x1 + 3, y2 - 3, Theme.alpha(Theme.ACCENT, a));
        }

        this.renderBg(pose, mc, mouseX, mouseY); // 슬라이더 손잡이 등

        int fg = !this.active ? 0x555555 : hovered ? 0xFFFFFF : 0xCFCFCF;
        int ai = Math.max(4, (int) Math.ceil(a * 255.0F));
        int color = fg | (ai << 24);
        int textY = y1 + (this.height - 8) / 2;
        if (RowStyle.isValueOnly(this)) {
            // 설정 행: 이름은 행 왼쪽에 따로 있으므로 버튼 안에는 값만, 폭에 맞춰 자른다
            String value = Draw.fit(mc.font, RowStyle.valueOf(this.getMessage().getString()), this.width - 8);
            drawCenteredString(pose, mc.font, value, x1 + this.width / 2, textY, color);
        } else {
            String full = this.getMessage().getString();
            if (mc.font.width(full) > this.width - 8) {
                drawCenteredString(pose, mc.font, Draw.fit(mc.font, full, this.width - 8), x1 + this.width / 2, textY, color);
            } else {
                drawCenteredString(pose, mc.font, this.getMessage(), x1 + this.width / 2, textY, color);
            }
        }
        ci.cancel();
    }
}
