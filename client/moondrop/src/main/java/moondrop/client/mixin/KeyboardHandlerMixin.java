package moondrop.client.mixin;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import moondrop.client.input.InputLatency;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {

    /** 지연 측정 시작점: GLFW가 키 입력을 전달한 순간. */
    @Inject(method = "keyPress", at = @At("HEAD"))
    private void moondrop$onKeyPress(long window, int key, int scancode, int action, int mods, CallbackInfo ci) {
        if (action != GLFW.GLFW_PRESS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen == null && mc.options.keyInventory.matches(key, scancode)) {
            InputLatency.onInventoryKeyPressed();
        }
    }
}
