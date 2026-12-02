package moondrop.client.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import moondrop.client.gui.theme.Textures;
import moondrop.client.gui.theme.Theme;

/**
 * 목록(월드 선택, 서버 목록, 리소스팩 등)의 흙 배경을 테마 색으로.
 *
 * <p>바닐라는 render 안에서 흙 텍스처를 묶고 정점 색 (32,32,32)로 목록 영역을, (64,64,64)로 위/아래 막대를 그린다.
 * 그 두 경우만 골라서 흰 텍스처 + 테마 색으로 바꾼다. 가장자리 그림자(검정)와 스크롤바 색은 건드리지 않는다.
 */
@Mixin(AbstractSelectionList.class)
public abstract class AbstractSelectionListMixin {

    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/texture/TextureManager;bind(Lnet/minecraft/resources/ResourceLocation;)V"))
    private void moondrop$bindBackground(TextureManager textures, ResourceLocation id) {
        if (Theme.enabled() && GuiComponent.BACKGROUND_LOCATION.equals(id)) {
            textures.bind(Textures.white());
        } else {
            textures.bind(id);
        }
    }

    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;color(IIII)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
    private VertexConsumer moondrop$backgroundColor(VertexConsumer consumer, int r, int g, int b, int a) {
        if (Theme.enabled() && a == 255 && r == g && g == b) {
            int c = r == 32 ? Theme.LIST_BG : r == 64 ? Theme.LIST_EDGE : -1;
            if (c != -1) {
                return consumer.color((c >> 16) & 255, (c >> 8) & 255, c & 255, 255);
            }
        }
        return consumer.color(r, g, b, a);
    }
}
