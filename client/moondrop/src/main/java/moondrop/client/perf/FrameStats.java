package moondrop.client.perf;

import java.util.Arrays;

import moondrop.client.Moondrop;

/**
 * 프레임 시간 통계. 측정 기반의 첫 조각 (docs/optimization.md 1장).
 *
 * <ul>
 *   <li>최근 {@value #WINDOW} 프레임의 프레임 간격을 링 버퍼에 기록한다.</li>
 *   <li>1초마다 계산: 평균, 표준편차(프레임 간격이 얼마나 고른지),
 *       p99 → "1% low", p99.9 → "0.1% low" (FPS 환산 = 1초 / 프레임 시간).</li>
 *   <li>매 프레임 경로에서는 할당이 없다. 정렬용 배열도 미리 만들어 둔다.</li>
 *   <li>{@code -Dmoondrop.statsLog=true} 면 5초마다 콘솔에 기록한다 (벤치마크/비교용).</li>
 * </ul>
 *
 * 렌더 스레드에서만 호출된다.
 */
public final class FrameStats {
    static final int WINDOW = 2048;
    private static final boolean LOG = Boolean.getBoolean("moondrop.statsLog");
    /** 벤치마크용: 시작 후 이 시간(초)이 지나면 버퍼를 비워 로딩 구간을 통계에서 뺀다. 0이면 끔. */
    private static final long WARMUP_NANOS = Long.getLong("moondrop.statsWarmupSec", 0L) * 1_000_000_000L;
    private static long firstFrame;
    private static boolean warmedUp = WARMUP_NANOS == 0;

    private static final long[] frameNanos = new long[WINDOW];
    private static final long[] sorted = new long[WINDOW];
    private static int head;
    private static int count;
    private static long lastFrame;

    private static long windowStart;
    private static int framesThisSecond;
    private static int secondsSinceLog;

    private static int fps;
    private static int low1;
    private static int low01;
    private static double meanMs;
    private static double sdMs;
    private static double maxMs;
    private static String hudText = Moondrop.NAME + " " + Moondrop.VERSION;

    private FrameStats() {}

    /** 프레임 시작마다 호출 (Minecraft.runTick 시작). */
    public static void onFrame() {
        long now = System.nanoTime();
        if (lastFrame != 0) {
            frameNanos[head] = now - lastFrame;
            head = (head + 1) % WINDOW;
            if (count < WINDOW) {
                count++;
            }
        } else {
            windowStart = now;
            firstFrame = now;
        }
        lastFrame = now;
        if (!warmedUp && now - firstFrame >= WARMUP_NANOS) {
            warmedUp = true;
            head = 0;
            count = 0;
            System.out.println("[Moondrop/stats] warmup done, statistics reset");
        }
        framesThisSecond++;

        long elapsed = now - windowStart;
        if (elapsed >= 1_000_000_000L) {
            fps = (int) Math.round(framesThisSecond * 1e9 / elapsed);
            framesThisSecond = 0;
            windowStart = now;
            recompute();
            if (LOG && ++secondsSinceLog >= 5) {
                secondsSinceLog = 0;
                System.out.println(String.format(
                        "[Moondrop/stats] pacer=%s fps=%d n=%d mean=%.3fms sd=%.3fms p99=%.3fms p99.9=%.3fms max=%.3fms",
                        FramePacer.mode(), fps, count, meanMs, sdMs, 1e3 / Math.max(low1, 1),
                        1e3 / Math.max(low01, 1), maxMs));
            }
        }
    }

    private static void recompute() {
        if (count == 0) {
            return;
        }
        // 평균과 표준편차 (Welford 방식: 수치적으로 안정)
        double mean = 0;
        double m2 = 0;
        for (int i = 0; i < count; i++) {
            double x = frameNanos[i];
            double delta = x - mean;
            mean += delta / (i + 1);
            m2 += delta * (x - mean);
        }
        meanMs = mean / 1e6;
        sdMs = count > 1 ? Math.sqrt(m2 / (count - 1)) / 1e6 : 0;

        System.arraycopy(frameNanos, 0, sorted, 0, count);
        Arrays.sort(sorted, 0, count);
        long p99 = sorted[rank(0.99)];
        long p999 = sorted[rank(0.999)];
        low1 = (int) Math.round(1e9 / Math.max(p99, 1));
        low01 = (int) Math.round(1e9 / Math.max(p999, 1));
        maxMs = sorted[count - 1] / 1e6;
        // 문자열은 1초에 한 번만 만든다.
        hudText = String.format("%s %s | %d fps | 1%% low %d | 0.1%% low %d | sd %.2fms",
                Moondrop.NAME, Moondrop.VERSION, fps, low1, low01, sdMs);
    }

    /** 최근접 순위법: p 분위수의 0 기반 인덱스. */
    private static int rank(double p) {
        int r = (int) Math.ceil(p * count) - 1;
        return Math.max(0, Math.min(count - 1, r));
    }

    public static String hudText() {
        return hudText;
    }

    public static int fps() {
        return fps;
    }
}
