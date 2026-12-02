package moondrop.tide;

/** 게임 로거(log4j)가 뜨기 전에도 쓸 수 있는 최소 로거. */
final class Log {
    private Log() {}

    static void info(String fmt, Object... args) {
        System.out.println("[Tide] " + String.format(fmt, args));
    }

    static void error(String fmt, Object... args) {
        System.err.println("[Tide/ERROR] " + String.format(fmt, args));
    }
}
