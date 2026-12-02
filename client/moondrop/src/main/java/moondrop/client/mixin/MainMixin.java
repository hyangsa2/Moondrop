package moondrop.client.mixin;

import net.minecraft.client.main.Main;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import moondrop.client.boot.BootLog;

@Mixin(Main.class)
public abstract class MainMixin {
    /** 게임 진입점 맨 앞: 부팅 로그 수집을 가장 먼저 시작한다. */
    @Inject(method = "main", at = @At("HEAD"))
    private static void moondrop$beginBootLog(String[] args, CallbackInfo ci) {
        BootLog.begin();
    }
}
