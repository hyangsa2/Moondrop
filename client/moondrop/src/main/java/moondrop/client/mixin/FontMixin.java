package moondrop.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import moondrop.client.gui.theme.MenuStyle;

@Mixin(Font.class)
public abstract class FontMixin {
    private static final ResourceLocation MOONDROP$DEFAULT = new ResourceLocation("minecraft", "default");

    /** 메뉴 화면을 그리는 동안, 게임 기본 글꼴의 기본 글꼴 세트만 Mono 하이브리드로 바꾼다. */
    @Inject(method = "getFontSet", at = @At("RETURN"), cancellable = true)
    private void moondrop$menuFont(ResourceLocation id, CallbackInfoReturnable<FontSet> cir) {
        if (MenuStyle.active() && MOONDROP$DEFAULT.equals(id) && (Object) this == Minecraft.getInstance().font) {
            cir.setReturnValue(MenuStyle.hybridFor(cir.getReturnValue()));
        }
    }

    /** 메뉴 화면에서는 글자 그림자를 끈다 (선명한 Mono 글꼴에 그림자가 붙으면 번져 보인다). */
    @ModifyVariable(method = "drawInternal", at = @At("HEAD"), ordinal = 0, argsOnly = true)
    private boolean moondrop$noShadowInMenus(boolean dropShadow) {
        return dropShadow && !(MenuStyle.active() && (Object) this == Minecraft.getInstance().font);
    }
}
