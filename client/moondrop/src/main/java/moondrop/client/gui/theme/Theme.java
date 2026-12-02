package moondrop.client.gui.theme;

/**
 * Moondrop 디자인 토큰. 모노톤(흑백 회색조)만 쓴다. 모든 색은 ARGB.
 * 위계는 색상이 아니라 밝기로 표현한다: 흰색(강조) > 밝은 회색(본문) > 회색(보조) > 어두운 회색(배경 요소).
 * {@code -Dmoondrop.vanillaTheme=true} 면 메뉴 테마(배경/버튼/목록/글꼴)를 끈다.
 */
public final class Theme {

    // 배경
    public static final int BG_TOP = 0xFF050505;
    public static final int BG_BOTTOM = 0xFF0D0D0D;

    // 패널(터미널 창)
    public static final int PANEL = 0xF20C0C0C;
    public static final int PANEL_BAR = 0xFF121212;
    public static final int BORDER = 0xFF2A2A2A;
    public static final int BORDER_SOFT = 0xFF1A1A1A;
    public static final int BORDER_HOVER = 0xFF8A8A8A;

    // 글자
    public static final int TEXT = 0xFFE4E4E4;
    public static final int TEXT_DIM = 0xFF8A8A8A;
    public static final int TEXT_FAINT = 0xFF4A4A4A;

    // 강조와 상태 (모노톤: 밝기로 구분)
    public static final int ACCENT = 0xFFFFFFFF;
    public static final int OK = 0xFFFFFFFF;
    public static final int WARN = 0xFFA8A8A8;
    public static final int ERR = 0xFFFFFFFF;
    public static final int SELECT_TINT = 0x16FFFFFF;

    // 버튼
    public static final int BUTTON = 0xE0131313;
    public static final int BUTTON_HOVER = 0xF0222222;
    public static final int BUTTON_DISABLED = 0xA00D0D0D;

    // 목록 (바닐라 흙 배경 대체)
    public static final int LIST_BG = 0xFF0A0A0A;
    public static final int LIST_EDGE = 0xFF060606;

    // 입력칸
    public static final int FIELD_BG = 0xFF0A0A0A;
    public static final int FIELD_BORDER = 0xFF333333;
    public static final int FIELD_BORDER_FOCUS = 0xFFBDBDBD;

    // 툴팁
    public static final int TOOLTIP_BG = 0xF00E0E0E;
    public static final int TOOLTIP_BORDER_TOP = 0x50FFFFFF;
    public static final int TOOLTIP_BORDER_BOTTOM = 0x28FFFFFF;

    private Theme() {}

    public static boolean enabled() {
        return moondrop.client.MoondropConfig.menuTheme;
    }

    /** 색의 알파에 a(0~1)를 곱한다. */
    public static int alpha(int argb, float a) {
        int base = argb >>> 24;
        int na = Math.round(base * Math.max(0f, Math.min(1f, a)));
        return (na << 24) | (argb & 0xFFFFFF);
    }
}
