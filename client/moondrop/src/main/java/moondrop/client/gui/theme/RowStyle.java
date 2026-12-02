package moondrop.client.gui.theme;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 설정 행 위젯 표시 방식. 바닐라 옵션 위젯은 "Graphics: Fast" 처럼 이름과 값을 한 줄로 그린다.
 * 설정 화면은 이름을 왼쪽에 따로 쓰므로, 여기 등록된 위젯은 버튼 안에 값("Fast")만 그린다.
 */
public final class RowStyle {
    private static final Set<Object> VALUE_ONLY = Collections.newSetFromMap(new WeakHashMap<>());

    private RowStyle() {}

    public static void markValueOnly(Object widget) {
        VALUE_ONLY.add(widget);
    }

    public static boolean isValueOnly(Object widget) {
        return VALUE_ONLY.contains(widget);
    }

    /** "Name: Value" → "Name" (구분자가 없으면 전체) */
    public static String labelOf(String message) {
        int i = message.indexOf(": ");
        return i > 0 ? message.substring(0, i) : message;
    }

    /** "Name: Value" → "Value" (구분자가 없으면 전체) */
    public static String valueOf(String message) {
        int i = message.indexOf(": ");
        return i > 0 ? message.substring(i + 2) : message;
    }
}
