package moondrop.tide;

/** Tide 전역 상태에 대한 접근점. */
public final class Tide {
    private static volatile TideClassLoader loader;

    private Tide() {}

    public static TideClassLoader loader() {
        TideClassLoader l = loader;
        if (l == null) {
            throw new IllegalStateException("Tide is not initialised");
        }
        return l;
    }

    static void setLoader(TideClassLoader l) {
        loader = l;
    }
}
