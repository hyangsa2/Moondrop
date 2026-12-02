package moondrop.client.mixin;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleReloadInstance;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import moondrop.client.boot.BootLog;

/**
 * 리소스 리로드의 각 단계(텍스처, 모델, 소리, 글꼴, 언어 등)가 언제 시작해서 얼마나 걸렸는지 기록한다.
 * {@code SimpleReloadInstance.of} 가 단계마다 실행하는 람다 안의 {@code listener.reload(...)} 호출을 감싼다.
 */
@Mixin(SimpleReloadInstance.class)
public abstract class SimpleReloadInstanceMixin {

    @Redirect(method = "lambda$of$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/packs/resources/PreparableReloadListener;reload(Lnet/minecraft/server/packs/resources/PreparableReloadListener$PreparationBarrier;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;Lnet/minecraft/util/profiling/ProfilerFiller;Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
    private static CompletableFuture<Void> moondrop$trackStage(PreparableReloadListener listener,
            PreparableReloadListener.PreparationBarrier barrier, ResourceManager resources,
            ProfilerFiller prepProfiler, ProfilerFiller applyProfiler, Executor background, Executor game) {
        String name = listener.getName();
        BootLog.stageStart(name);
        return listener.reload(barrier, resources, prepProfiler, applyProfiler, background, game)
                .whenComplete((v, err) -> BootLog.stageDone(name, err));
    }
}
