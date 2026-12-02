package moondrop.tide.mixin;

import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

import moondrop.tide.Transformer;

/** Mixin 변환기를 Tide 변환기 파이프라인에 연결한다. */
public final class MixinTransformerAdapter implements Transformer {
    private final IMixinTransformer mixin;

    public MixinTransformerAdapter(IMixinTransformer mixin) {
        this.mixin = mixin;
    }

    @Override
    public String name() {
        return "mixin";
    }

    @Override
    public boolean targets(String className) {
        return true; // 어떤 클래스에 Mixin이 걸려 있는지는 Mixin이 판단한다
    }

    @Override
    public boolean critical() {
        return true; // 필수 Mixin 적용 실패를 조용히 넘기면 기능이 몰래 망가진다
    }

    @Override
    public byte[] transform(String className, byte[] bytes) {
        return mixin.transformClassBytes(className, className, bytes);
    }
}
