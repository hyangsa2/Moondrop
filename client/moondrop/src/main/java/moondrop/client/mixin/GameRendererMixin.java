package moondrop.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import moondrop.client.gui.theme.MenuStyle;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    private static final String SCREEN_RENDER =
            "Lnet/minecraft/client/gui/screens/Screen;render(Lcom/mojang/blaze3d/vertex/PoseStack;IIF)V";

    @Inject(method = "render", at = @At(value = "INVOKE", target = SCREEN_RENDER))
    private void moondrop$beforeScreen(float partialTick, long nanoTime, boolean renderLevel, CallbackInfo ci) {
        MenuStyle.beginScreen(Minecraft.getInstance().screen);
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = SCREEN_RENDER, shift = At.Shift.AFTER))
    private void moondrop$afterScreen(float partialTick, long nanoTime, boolean renderLevel, CallbackInfo ci) {
        MenuStyle.endScreen(Minecraft.getInstance().screen);
    }
}
