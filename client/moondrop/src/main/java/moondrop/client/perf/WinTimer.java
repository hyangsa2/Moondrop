package moondrop.client.perf;

import com.sun.jna.Library;
import com.sun.jna.Native;

/**
 * Windows 타이머 해상도를 1ms로 요청한다 (기본 15.6ms).
 * OS 대기가 더 정확해져서 {@link FramePacer} 의 스핀 구간(CPU 사용)이 짧아진다.
 * Windows 10 2004부터는 이 설정이 이 프로세스에만 적용되고, 프로세스가 끝나면 자동으로 해제된다.
 * JNA는 마인크래프트가 이미 들고 있는 라이브러리라 추가 의존성이 없다.
 */
final class WinTimer {
    private WinTimer() {}

    interface WinMM extends Library {
        int timeBeginPeriod(int periodMs);
    }

    static void request1ms() {
        if (!System.getProperty("os.name", "").startsWith("Windows")) {
            return;
        }
        try {
            WinMM winmm = (WinMM) Native.loadLibrary("winmm", WinMM.class);
            int result = winmm.timeBeginPeriod(1);
            System.out.println("[Moondrop] timer resolution 1ms requested (result=" + result + ")");
        } catch (Throwable t) {
            // 실패해도 FramePacer는 스핀 구간을 늘려서 스스로 보정한다.
            System.out.println("[Moondrop] timer resolution request failed: " + t);
        }
    }
}
