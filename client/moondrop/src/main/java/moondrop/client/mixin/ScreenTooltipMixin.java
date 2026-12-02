package moondrop.client.mixin;

import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import moondrop.client.gui.theme.Theme;

/** 툴팁: 바닐라의 보라색 테두리와 짙은 보라 바탕 → 모노톤. */
@Mixin(Screen.class)
public abstract class ScreenTooltipMixin {
    private static final String TOOLTIP =
            "renderTooltip(Lcom/mojang/blaze3d/vertex/PoseStack;Ljava/util/List;II)V";

    @ModifyConstant(method = TOOLTIP, constant = @Constant(intValue = 0xF0100010))
    private int moondrop$tooltipBg(int original) {
        return Theme.enabled() ? Theme.TOOLTIP_BG : original;
    }

    @ModifyConstant(method = TOOLTIP, constant = @Constant(intValue = 0x505000FF))
    private int moondrop$tooltipBorderTop(int original) {
        return Theme.enabled() ? Theme.TOOLTIP_BORDER_TOP : original;
    }

    @ModifyConstant(method = TOOLTIP, constant = @Constant(intValue = 0x5028007F))
    private int moondrop$tooltipBorderBottom(int original) {
        return Theme.enabled() ? Theme.TOOLTIP_BORDER_BOTTOM : original;
    }
}
