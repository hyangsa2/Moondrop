package moondrop.client.gui.theme;

import java.util.Locale;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.WinScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import moondrop.client.gui.desktop.Desktop;

/**
 * 메뉴 화면(옵션과 그 하위 창, 월드/서버 선택 등)의 공통 스타일.
 *
 * <ul>
 *   <li>메뉴 화면을 그리는 동안에만 기본 글꼴을 JetBrains Mono(+바닐라 대체)로 바꾸고 글자 그림자를 끈다.</li>
 *   <li>게임 화면 성격의 창(인벤토리/상자 등, 채팅, 책/표지판, 엔딩 크레딧)은 바닐라 그대로 둔다.</li>
 *   <li>왼쪽 위에 터미널 경로 표시: {@code moondrop:~/video-settings}</li>
 * </ul>
 */
public final class MenuStyle {
    private static boolean drawingMenu;
    private static HybridFontSet hybrid;
    private static int hybridGeneration = -1;

    private MenuStyle() {}

    public static boolean isMenuScreen(Screen screen) {
        if (screen == null || !Theme.enabled()) {
            return false;
        }
        if (screen instanceof AbstractContainerScreen || screen instanceof ChatScreen || screen instanceof WinScreen) {
            return false;
        }
        // 책, 표지판, 명령 블록 편집 등 게임 안 편집 화면은 이 패키지에 모여 있다.
        return !screen.getClass().getName().startsWith("net.minecraft.client.gui.screens.inventory.");
    }

    /** GameRenderer 가 화면을 그리기 직전/직후에 호출. */
    public static void beginScreen(Screen screen) {
        drawingMenu = isMenuScreen(screen);
    }

    public static void endScreen(Screen screen) {
        if (drawingMenu && !(screen instanceof Desktop)) {
            drawPathLabel(screen);
        }
        drawingMenu = false;
    }

    public static boolean active() {
        return drawingMenu;
    }

    /** 바닐라 기본 FontSet → Mono 우선 하이브리드 FontSet. */
    public static FontSet hybridFor(FontSet vanillaDefault) {
        int gen = MonoFont.generation();
        if (hybrid == null || hybridGeneration != gen || hybrid.fallback() != vanillaDefault) {
            hybrid = new HybridFontSet(Minecraft.getInstance().getTextureManager(), MonoFont.regularSet(), vanillaDefault);
            hybridGeneration = gen;
        }
        return hybrid;
    }

    private static void drawPathLabel(Screen screen) {
        String title = screen.getTitle().getString().trim();
        if (title.isEmpty()) {
            return;
        }
        String slug = title.toLowerCase(Locale.ROOT).replaceAll("[\\s:]+", "-").replaceAll("[.…]+$", "");
        Font mono = MonoFont.regular();
        PoseStack pose = new PoseStack();
        float x = Draw.text(pose, mono, "moondrop", 6, 5, Theme.TEXT_DIM);
        x = Draw.text(pose, mono, ":~/", x, 5, Theme.TEXT_FAINT);
        Draw.text(pose, mono, slug, x, 5, Theme.TEXT_DIM);
    }
}
