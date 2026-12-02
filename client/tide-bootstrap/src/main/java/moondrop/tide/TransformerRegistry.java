package moondrop.tide;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** 등록된 변환기를 순서대로 적용하고, 비용을 기록한다. */
final class TransformerRegistry {
    private final List<Transformer> transformers = new ArrayList<>();
    private final AtomicInteger transformed = new AtomicInteger();
    private final AtomicLong nanos = new AtomicLong();

    void register(Transformer t) {
        transformers.add(t);
    }

    int size() {
        return transformers.size();
    }

    int transformedCount() {
        return transformed.get();
    }

    long transformNanos() {
        return nanos.get();
    }

    byte[] transform(String className, byte[] bytes) {
        byte[] result = bytes;
        for (Transformer t : transformers) {
            if (!t.targets(className)) {
                continue;
            }
            long start = System.nanoTime();
            byte[] before = result;
            try {
                result = t.transform(className, result);
            } catch (Throwable e) {
                if (t.critical()) {
                    throw new IllegalStateException(
                            "transformer '" + t.name() + "' failed on " + className, e);
                }
                // 있으면 좋은 패치: 원본으로 진행하고, 누가 실패했는지 남긴다.
                Log.error("transformer '%s' failed on %s (%s); using original bytes", t.name(), className, e);
                continue;
            } finally {
                nanos.addAndGet(System.nanoTime() - start);
            }
            if (result != before) {
                transformed.incrementAndGet();
            }
        }
        return result;
    }
}
