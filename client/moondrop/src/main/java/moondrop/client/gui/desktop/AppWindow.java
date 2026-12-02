package moondrop.client.gui.desktop;

import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * 데스크톱 위의 창 하나. 내용은 아무 마인크래프트 {@link Screen} 이다(바닐라 화면도 그대로 들어간다).
 * 좌표는 GUI 단위. (x, y, w, h) 는 제목 표시줄을 포함한 바깥 크기.
 */
final class AppWindow {
    static final int BAR = 14;
    static final int MIN_W = 220;
    static final int MIN_H = 140;

    final String app;
    Screen content;
    float x;
    float y;
    int w;
    int h;
    boolean minimized;
    boolean maximized;
    float restoreX;
    float restoreY;
    int restoreW;
    int restoreH;
    final long openedAt = System.nanoTime();

    AppWindow(String app, Screen content, float x, float y, int w, int h) {
        this.app = app;
        this.content = content;
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
    }

    int cx() {
        return Math.round(x) + 1;
    }

    int cy() {
        return Math.round(y) + BAR;
    }

    int cw() {
        return w - 2;
    }

    int ch() {
        return h - BAR - 1;
    }

    String title() {
        String t = content.getTitle().getString().trim();
        return (t.isEmpty() ? app : t).toLowerCase(Locale.ROOT);
    }

    boolean contains(double mx, double my) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    boolean inBar(double mx, double my) {
        return contains(mx, my) && my < y + BAR;
    }

    boolean inContent(double mx, double my) {
        return mx >= cx() && mx < cx() + cw() && my >= cy() && my < cy() + ch();
    }

    /** 제목 표시줄 단추: 0 = 닫기, 1 = 최대화, 2 = 최소화, -1 = 없음 */
    int barButtonAt(double mx, double my) {
        if (!inBar(mx, my)) {
            return -1;
        }
        double fromRight = x + w - mx;
        if (fromRight < 13) {
            return 0;
        }
        if (fromRight < 25) {
            return 1;
        }
        if (fromRight < 37) {
            return 2;
        }
        return -1;
    }

    boolean inGrip(double mx, double my) {
        return !maximized && mx >= x + w - 8 && mx < x + w && my >= y + h - 8 && my < y + h;
    }

    /** 내용 화면을 현재 내용 크기로 (다시) 초기화. */
    void initContent() {
        content.init(Minecraft.getInstance(), Math.max(1, cw()), Math.max(1, ch()));
    }
}
