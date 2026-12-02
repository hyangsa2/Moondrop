package moondrop.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import moondrop.client.gui.theme.Theme;

/**
 * 입력칸: 바닐라는 테두리(포커스 시 흰색 -1, 아니면 회색 0xFFA0A0A0)와 검은 바탕(0xFF000000)을 fill 로 그린다.
 * 그 세 색만 테마 색으로 바꾼다.
 */
@Mixin(EditBox.class)
public abstract class EditBoxMixin {

    @Redirect(method = "renderButton", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/EditBox;fill(Lcom/mojang/blaze3d/vertex/PoseStack;IIIII)V"))
    private void moondrop$fieldColors(PoseStack pose, int x1, int y1, int x2, int y2, int color) {
        if (Theme.enabled()) {
            if (color == -1) {
                color = Theme.FIELD_BORDER_FOCUS;
            } else if (color == 0xFFA0A0A0) {
                color = Theme.FIELD_BORDER;
            } else if (color == 0xFF000000) {
                color = Theme.FIELD_BG;
            }
        }
        GuiComponent.fill(pose, x1, y1, x2, y2, color);
    }
}
