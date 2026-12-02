package moondrop.client.perf;

import org.lwjgl.glfw.GLFW;

/**
 * 정밀 프레임 제한기. 바닐라 {@code RenderSystem.limitDisplayFPS} 를 대체한다.
 *
 * <h3>바닐라의 문제</h3>
 * <pre>
 *   target = lastDrawTime + 1/fps
 *   while (now &lt; target) glfwWaitEventsTimeout(target - now)
 *   lastDrawTime = now          // ← 실제로 깨어난 시각
 * </pre>
 * <ol>
 *   <li><b>오차 누적:</b> 다음 목표를 "실제로 깨어난 시각"에서 계산한다. 늦게 깨어난 만큼이 매 프레임 쌓여서
 *       실제 FPS가 설정값보다 낮아진다.</li>
 *   <li><b>대기 정밀도:</b> OS 대기는 타이머 해상도(Windows 기본 15.6ms)만큼 늦게 깨어날 수 있다.
 *       그래서 프레임 간격이 들쭉날쭉해진다.</li>
 * </ol>
 *
 * <h3>Moondrop 방식</h3>
 * <ol>
 *   <li><b>마감 시각 기반, 따라잡기 없음:</b> {@code deadline = max(deadline + period, now)}.
 *       제때 도는 동안은 오차가 쌓이지 않고, 늦은 프레임을 다음 프레임에서 짧게 만들어 메우지 않는다.
 *       측정 결과 메우는 방식은 간격 편차를 오히려 키웠다.</li>
 *   <li><b>하이브리드 대기:</b> 마감 직전까지는 OS 대기(이벤트 처리 포함), 마지막 구간은 스핀 대기.
 *       스핀 구간 길이 = (관측된 늦게 깨어남의 지수이동평균) × 1.5 + 0.2ms, 0.3~4ms로 제한.
 *       OS가 정확하면 스핀이 짧아져 CPU를 아끼고, 부정확하면 자동으로 길어진다.</li>
 *   <li><b>입력 최신화:</b> 대기가 끝난 직후 이벤트를 한 번 더 처리해서, 스핀 중에 들어온 입력도 이번 프레임에 반영한다.</li>
 *   <li><b>타이머 해상도:</b> Windows에서는 1ms 해상도를 요청한다 ({@link WinTimer}).</li>
 * </ol>
 *
 * {@code -Dmoondrop.pacer=vanilla} 로 끄고 바닐라와 비교할 수 있다.
 */
public final class FramePacer {
    private static final double ALPHA = 0.1;
    private static boolean timerRequested;
    private static final long MIN_SPIN = 300_000L;
    private static final long MAX_SPIN = 4_000_000L;

    private static long deadline;
    private static double oversleepEwma = 1_000_000.0; // 처음엔 1ms로 가정

    private FramePacer() {}

    public static boolean enabled() {
        return moondrop.client.MoondropConfig.framePacer;
    }

    public static String mode() {
        return enabled() ? "moondrop" : "vanilla";
    }

    public static void limit(int fps) {
        if (!timerRequested) {
            timerRequested = true;
            WinTimer.request1ms();
        }
        long period = 1_000_000_000L / Math.max(fps, 1);
        long now = System.nanoTime();
        // 다음 마감 = 이전 마감 + 주기. 단, 이미 지났으면 "지금"으로 맞춘다.
        // 늦은 프레임을 다음 프레임에서 짧게 만들어 메우지 않는다 (측정 결과: 메우면 간격 편차가 커진다).
        // → 제때 도는 동안은 오차 누적 없이 정확한 주기, 늦은 뒤에도 간격은 고르게.
        deadline = (deadline == 0) ? now + period : Math.max(deadline + period, now);

        // 1) 거친 대기: OS에 맡기되 스핀 구간만큼 일찍 깨어난다. 대기 중에도 입력 이벤트는 처리된다.
        long spin = spinThreshold();
        while (true) {
            long remaining = deadline - System.nanoTime();
            if (remaining <= spin) {
                break;
            }
            long request = remaining - spin;
            long before = System.nanoTime();
            GLFW.glfwWaitEventsTimeout(request / 1e9);
            long over = (System.nanoTime() - before) - request;
            if (over > 0) { // 이벤트 때문에 일찍 깨어난 경우(음수)는 정밀도와 무관하므로 제외
                oversleepEwma += ALPHA * (over - oversleepEwma);
                spin = spinThreshold();
            }
        }

        // 2) 정밀 대기: 마감 시각까지 순수 스핀.
        // Thread.yield() 는 Windows에서 CPU를 다른 스레드에 넘긴 뒤 한 퀀텀(수 ms) 동안 못 돌아올 수 있어 쓰지 않는다.
        while (System.nanoTime() < deadline) {
            // busy-wait (Java 8에는 Thread.onSpinWait 가 없다)
        }

        // 3) 스핀 중에 들어온 입력도 이번 프레임에 반영
        GLFW.glfwPollEvents();
    }

    private static long spinThreshold() {
        long t = (long) (oversleepEwma * 1.5) + 200_000L;
        return Math.max(MIN_SPIN, Math.min(MAX_SPIN, t));
    }
}
