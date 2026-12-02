package moondrop.tide;

/** 클래스 하나의 바이트코드를 수정한다. */
public interface Transformer {
    /** 사람이 읽는 이름 (로그, 충돌 보고용) */
    String name();

    /** 이 변환기가 손대는 클래스인지. 빠르게 판단해야 한다(모든 클래스 로드마다 호출됨). */
    boolean targets(String className);

    /** 수정된 바이트코드를 돌려준다. 바꿀 게 없으면 입력 배열을 그대로 돌려준다. */
    byte[] transform(String className, byte[] bytes);

    /**
     * true면 실패 시 게임을 멈추고 원인을 알린다.
     * false면 원본 바이트로 계속 진행한다(있으면 좋은 패치).
     */
    default boolean critical() {
        return false;
    }
}
