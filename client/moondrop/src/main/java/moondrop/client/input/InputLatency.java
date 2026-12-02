package moondrop.client.input;

/**
 * 입력 → 반응 지연 측정과 "인벤토리 즉시 열기" 설정.
 *
 * <p>바닐라 1.16.1은 인벤토리 키를 틱(초당 20회)에서만 처리해서, 키를 누른 뒤 최대 50ms(평균 25ms)를
 * 기다렸다가 화면을 연다. Moondrop은 프레임마다 확인해서 다음 프레임에 연다. 플레이어 인벤토리는 열 때
 * 서버로 아무것도 보내지 않으므로 순수 클라이언트(A등급) 변경이다.
 *
 * <p>{@code -Dmoondrop.vanillaInventory=true} 로 끄고 바닐라와 비교할 수 있다.
 * 키를 누른 순간부터 화면이 열릴 때까지의 시간을 콘솔에 기록한다.
 */
public final class InputLatency {

    private static long inventoryPressNanos;
    private static int samples;
    private static double sumMs;
    private static double maxMs;

    private InputLatency() {}

    public static boolean instantInventory() {
        return moondrop.client.MoondropConfig.instantInventory;
    }

    /** GLFW 키 콜백에서 인벤토리 키가 눌렸을 때 (렌더 스레드). */
    public static void onInventoryKeyPressed() {
        inventoryPressNanos = System.nanoTime();
    }

    /** 인벤토리 화면이 열릴 때 (렌더 스레드). */
    public static void onInventoryOpened() {
        if (inventoryPressNanos == 0) {
            return;
        }
        double ms = (System.nanoTime() - inventoryPressNanos) / 1e6;
        inventoryPressNanos = 0;
        samples++;
        sumMs += ms;
        maxMs = Math.max(maxMs, ms);
        System.out.println(String.format(
                "[Moondrop/input] inventory opened %.2fms after key press (mode=%s, avg %.2fms over %d, max %.2fms)",
                ms, instantInventory() ? "instant" : "vanilla", sumMs / samples, samples, maxMs));
    }
}
