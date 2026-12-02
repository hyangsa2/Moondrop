package moondrop.client.gui.desktop;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.WinScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

import moondrop.client.gui.MoondropSettingsScreen;
import moondrop.client.gui.theme.Backdrop;
import moondrop.client.gui.theme.Draw;
import moondrop.client.gui.theme.MonoFont;
import moondrop.client.gui.theme.Theme;
import moondrop.client.perf.FrameStats;

/**
 * Moondrop 데스크톱. 바닐라 타이틀 화면을 대체하는 창 관리자.
 *
 * <ul>
 *   <li>싱글플레이, 멀티플레이, 설정, 터미널이 각각 <b>창</b>으로 열린다. 여러 개를 동시에 띄울 수 있다.</li>
 *   <li>창: 제목 표시줄 끌어서 이동, 오른쪽 아래 모서리 끌어서 크기 조절, 클릭하면 맨 앞으로,
 *       최소화/최대화/닫기 단추, 제목 표시줄 더블클릭으로 최대화.</li>
 *   <li>창 안에는 바닐라 화면이 그대로 들어간다. GL 행렬 이동 + 시저(clip)로 창 영역에 그리고,
 *       마우스 좌표는 창 기준으로 바꿔서 전달한다.</li>
 *   <li>창 안의 화면이 다른 화면으로 넘어가면(예: 새 월드 만들기) 같은 창 안에서 바뀐다.
 *       취소/완료로 데스크톱(이전 화면)으로 돌아가면 창이 닫힌다. 월드 입장, 서버 접속처럼
 *       게임으로 들어가는 화면만 전체 화면으로 넘어간다.</li>
 * </ul>
 *
 * TitleScreen 을 상속하는 이유: 바닐라의 {@code screen instanceof TitleScreen} 검사가 그대로 동작하게.
 */
public final class Desktop extends TitleScreen {
    private static final int TASKBAR = 18;

    /** 지금 입력을 받고 있는 창 (그 창 안의 화면이 setScreen 을 부르면 이 창에서 화면이 바뀐다). */
    private static AppWindow dispatching;
    /** 지금 그리고 있는 창의 내용 화면 (배경 처리용). */
    private static Screen renderingHosted;

    private final List<AppWindow> windows = new ArrayList<>(); // 마지막이 맨 앞
    private boolean booted;

    private AppWindow dragging;
    private AppWindow resizing;
    private AppWindow capture;
    private double dragOffX;
    private double dragOffY;
    private int previewW;
    private int previewH;
    private long lastBarClick;
    private AppWindow lastBarClickWindow;

    // 작업 표시줄 판정용
    private final List<float[]> launcherRects = new ArrayList<>();
    private final List<String> launcherApps = new ArrayList<>();
    private float quitX1;
    private float quitX2;

    public Desktop() {
        super();
    }

    // ================================================================== 외부 API

    public static Desktop current() {
        Screen s = Minecraft.getInstance().screen;
        return s instanceof Desktop ? (Desktop) s : null;
    }

    /** 이 화면이 창 안에 들어 있는지 (창 내용 화면들이 스스로의 테두리/배경을 생략할 때 사용). */
    public static boolean isHosted(Screen screen) {
        Desktop d = current();
        if (d == null) {
            return pendingHost == screen;
        }
        for (AppWindow w : d.windows) {
            if (w.content == screen) {
                return true;
            }
        }
        return pendingHost == screen;
    }

    private static Screen pendingHost;

    public static boolean isRenderingHosted() {
        return renderingHosted != null;
    }

    /** 앱 실행. 이미 열려 있으면 그 창을 앞으로. */
    public void launch(String app) {
        for (AppWindow w : windows) {
            if (w.app.equals(app)) {
                w.minimized = false;
                focus(w);
                return;
            }
        }
        Supplier<Screen> factory = appFactory(app);
        if (factory == null) {
            return;
        }
        int dw = this.width;
        int dh = this.height - TASKBAR;
        int ww;
        int wh;
        switch (app) {
            case "terminal":
                ww = 420;
                wh = 236;
                break;
            case "settings":
                ww = 480;
                wh = 320;
                break;
            default:
                ww = 380;
                wh = 300;
        }
        open(app, factory.get(), ww, wh, dw, dh);
    }

    private Supplier<Screen> appFactory(String app) {
        switch (app) {
            case "terminal":
                return TerminalApp::new;
            case "worlds":
                return () -> new SelectWorldScreen(this);
            case "servers":
                return () -> new JoinMultiplayerScreen(this);
            case "settings":
                return () -> new MoondropSettingsScreen(this);
            default:
                return null;
        }
    }

    private void open(String app, Screen content, int ww, int wh, int dw, int dh) {
        // 자동 최대화는 하지 않는다: 데스크톱이 작으면 창 크기를 줄여서 맞춘다 (가장자리 여백 유지).
        // 데스크톱이 최소 창 크기보다도 작을 때만 최대화.
        boolean tooSmall = dw < AppWindow.MIN_W + 8 || dh < AppWindow.MIN_H + 8;
        ww = Math.min(ww, dw - 24);
        wh = Math.min(wh, dh - 24);
        // 열 때마다 조금씩 어긋나게 배치 (겹쳐도 제목 표시줄이 보이게)
        int n = windows.size();
        float x = (dw - ww) / 2f + (n % 6) * 14 - 35;
        float y = (dh - wh) / 2f + (n % 6) * 12 - 30;
        x = Math.max(4, Math.min(x, dw - ww - 4));
        y = Math.max(4, Math.min(y, dh - wh - 4));
        AppWindow w = new AppWindow(app, content, x, y, Math.max(AppWindow.MIN_W, ww), Math.max(AppWindow.MIN_H, wh));
        windows.add(w);
        if (tooSmall) {
            maximize(w);
        }
        pendingHost = content;
        w.initContent();
        pendingHost = null;
    }

    void close(AppWindow w) {
        w.content.removed();
        windows.remove(w);
        if (dragging == w) {
            dragging = null;
        }
        if (resizing == w) {
            resizing = null;
        }
        if (capture == w) {
            capture = null;
        }
    }

    private void focus(AppWindow w) {
        windows.remove(w);
        windows.add(w);
    }

    private AppWindow focused() {
        for (int i = windows.size() - 1; i >= 0; i--) {
            if (!windows.get(i).minimized) {
                return windows.get(i);
            }
        }
        return null;
    }

    private void maximize(AppWindow w) {
        if (!w.maximized) {
            w.restoreX = w.x;
            w.restoreY = w.y;
            w.restoreW = w.w;
            w.restoreH = w.h;
        }
        w.maximized = true;
        w.x = 0;
        w.y = 0;
        w.w = this.width;
        w.h = this.height - TASKBAR;
    }

    private void toggleMaximize(AppWindow w) {
        if (w.maximized) {
            w.maximized = false;
            w.x = w.restoreX;
            w.y = w.restoreY;
            w.w = w.restoreW;
            w.h = w.restoreH;
            clamp(w);
        } else {
            maximize(w);
        }
        w.initContent();
    }

    private void clamp(AppWindow w) {
        int dw = this.width;
        int dh = this.height - TASKBAR;
        w.w = Math.min(w.w, dw);
        w.h = Math.min(w.h, dh);
        w.x = Math.max(0, Math.min(w.x, dw - w.w));
        w.y = Math.max(0, Math.min(w.y, dh - w.h));
    }

    /**
     * Minecraft.setScreen 가로채기. true 를 돌려주면 바닐라 setScreen 을 취소한다.
     * 창 안의 화면이 다른 화면으로 넘어가려 하면 그 창 안에서 바꾸고, 데스크톱으로 돌아오려 하면 창을 닫는다.
     */
    public boolean intercept(Screen next) {
        Minecraft mc = Minecraft.getInstance();
        if (next == null) {
            if (mc.level != null) {
                return false;
            }
            closeDispatching();
            return true;
        }
        if (next instanceof TitleScreen) {
            closeDispatching(); // "취소/완료" 로 데스크톱에 돌아옴 = 창 닫기
            return true;
        }
        if (isFullscreen(next)) {
            return false; // 게임 진입 화면은 전체 화면으로
        }
        if (dispatching != null && windows.contains(dispatching)) {
            AppWindow w = dispatching;
            if (w.content != next) {
                w.content.removed();
                w.content = next;
            }
            w.initContent();
        } else {
            open("app", next, 380, 280, this.width, this.height - TASKBAR);
        }
        return true;
    }

    private void closeDispatching() {
        if (dispatching != null && windows.contains(dispatching)) {
            close(dispatching);
        }
    }

    private static boolean isFullscreen(Screen s) {
        return s instanceof ConnectScreen || s instanceof LevelLoadingScreen || s instanceof ProgressScreen
                || s instanceof GenericDirtMessageScreen || s instanceof ReceivingLevelScreen
                || s instanceof DisconnectedScreen || s instanceof WinScreen || s instanceof DeathScreen;
    }

    private static boolean dispatch(AppWindow w, Event e) {
        AppWindow prev = dispatching;
        dispatching = w;
        try {
            return e.run();
        } finally {
            dispatching = prev;
        }
    }

    private interface Event {
        boolean run();
    }

    // ================================================================== 화면 생명주기

    @Override
    protected void init() {
        if (!booted) {
            booted = true;
            launch("terminal");
            return;
        }
        // 게임 창 크기/GUI 배율이 바뀜, 또는 전체 화면에서 돌아옴
        for (AppWindow w : windows) {
            if (w.maximized) {
                w.maximized = false;
                maximize(w);
            } else {
                clamp(w);
            }
            w.initContent();
        }
    }

    @Override
    public void resize(net.minecraft.client.Minecraft mc, int width, int height) {
        // 바닐라 resize 는 children 을 지우고 init 을 다시 부른다. 창 위치는 비율을 유지해서 옮긴다.
        int oldW = this.width;
        int oldH = this.height;
        super.resize(mc, width, height);
        if (oldW > 0 && oldH > 0) {
            for (AppWindow w : windows) {
                if (!w.maximized) {
                    float cxr = (w.x + w.w / 2f) / oldW;
                    float cyr = (w.y + w.h / 2f) / oldH;
                    w.x = cxr * width - w.w / 2f;
                    w.y = cyr * height - w.h / 2f;
                    clamp(w);
                }
            }
        }
    }

    @Override
    public void tick() {
        for (AppWindow w : new ArrayList<>(windows)) {
            w.content.tick();
        }
    }

    @Override
    public void removed() {
        for (AppWindow w : windows) {
            w.content.removed();
        }
    }

    // ================================================================== 렌더

    @Override
    public void render(PoseStack pose, int mouseX, int mouseY, float partialTick) {
        Backdrop.render(pose, this.width, this.height, true);

        AppWindow hover = windowAt(mouseX, mouseY);
        AppWindow top = focused();
        for (AppWindow w : new ArrayList<>(windows)) {
            if (!w.minimized) {
                renderWindow(pose, w, w == hover, w == top, mouseX, mouseY, partialTick);
            }
        }
        if (resizing != null) {
            Draw.outline(pose, resizing.x, resizing.y, resizing.x + previewW, resizing.y + previewH, 0xC0FFFFFF);
        }
        renderTaskbar(pose, mouseX, mouseY);
    }

    private void renderWindow(PoseStack pose, AppWindow w, boolean hovered, boolean active, int mx, int my, float pt) {
        Font mono = MonoFont.regular();
        float appear = (float) Draw.ease((System.nanoTime() - w.openedAt) / 1e9 / 0.16);
        float x1 = w.x;
        float y1 = w.y;
        float x2 = w.x + w.w;
        float y2 = w.y + w.h;

        RenderSystem.pushMatrix();
        RenderSystem.translatef(0, (1 - appear) * 6, 0);

        // 창틀
        Draw.shadow(pose, x1, y1, x2, y2, active ? 12 : 8, (active ? 0.6f : 0.4f) * appear);
        Draw.roundRect(pose, x1, y1, x2, y2, Theme.alpha(Theme.PANEL, appear));
        Draw.roundRect(pose, x1, y1, x2, y1 + AppWindow.BAR, Theme.alpha(active ? 0xFF191919 : 0xFF111111, appear));
        Draw.rect(pose, x1 + 1, y1 + AppWindow.BAR - 1, x2 - 1, y1 + AppWindow.BAR, Theme.alpha(Theme.BORDER_SOFT, appear));
        Draw.textCenter(pose, mono, w.title(), (x1 + x2) / 2f, y1 + 3,
                Theme.alpha(active ? Theme.TEXT : Theme.TEXT_DIM, appear));
        // 단추: 최소화 / 최대화 / 닫기
        int btn = hovered ? w.barButtonAt(mx, my) : -1;
        barButton(pose, mono, "×", x2 - 7, y1 + 3, btn == 0, appear);
        barButton(pose, mono, "□", x2 - 19, y1 + 3, btn == 1, appear);
        barButton(pose, mono, "–", x2 - 31, y1 + 3, btn == 2, appear);
        Draw.text(pose, mono, "●", x1 + 5, y1 + 3, Theme.alpha(active ? 0xFF8A8A8A : 0xFF3A3A3A, appear));

        // 내용: 창 영역으로 잘라내고(시저) GL 행렬로 옮겨서 그린다
        int cx = w.cx();
        int cy = w.cy();
        int cw = w.cw();
        int ch = w.ch();
        Draw.rect(pose, cx, cy, cx + cw, cy + ch, Theme.alpha(0xFF0B0B0B, appear));
        Minecraft mc = Minecraft.getInstance();
        double gs = mc.getWindow().getGuiScale();
        int fbH = mc.getWindow().getHeight();
        float lift = (1 - appear) * 6;
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor((int) Math.floor(cx * gs), (int) Math.floor(fbH - (cy + lift + ch) * gs),
                (int) Math.ceil(cw * gs), (int) Math.ceil(ch * gs));
        RenderSystem.pushMatrix();
        RenderSystem.translatef(cx, cy, 0);
        renderingHosted = w.content;
        try {
            int lmx = hovered && w.inContent(mx, my) ? mx - cx : -10000;
            int lmy = hovered && w.inContent(mx, my) ? my - cy : -10000;
            w.content.render(pose, lmx, lmy, pt);
        } finally {
            renderingHosted = null;
            RenderSystem.popMatrix();
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }

        Draw.outline(pose, x1, y1, x2, y2, Theme.alpha(active ? 0xFF3C3C3C : Theme.BORDER, appear));
        if (!w.maximized) {
            int gc = Theme.alpha(hovered && w.inGrip(mx, my) ? 0xFFBDBDBD : 0xFF4A4A4A, appear);
            Draw.rect(pose, x2 - 4, y2 - 2, x2 - 2, y2 - 1, gc);
            Draw.rect(pose, x2 - 7, y2 - 2, x2 - 5, y2 - 1, gc);
            Draw.rect(pose, x2 - 3, y2 - 5, x2 - 2, y2 - 3, gc);
            Draw.rect(pose, x2 - 3, y2 - 8, x2 - 2, y2 - 6, gc);
        }
        RenderSystem.popMatrix();
    }

    private static void barButton(PoseStack pose, Font font, String glyph, float cx, float y, boolean hot, float a) {
        if (hot) {
            Draw.roundRect(pose, cx - 5, y - 2, cx + 5, y + 9, Theme.alpha(0x30FFFFFF, a));
        }
        Draw.textCenter(pose, font, glyph, cx, y, Theme.alpha(hot ? 0xFFFFFFFF : 0xFF8A8A8A, a));
    }

    private void renderTaskbar(PoseStack pose, int mx, int my) {
        Font mono = MonoFont.regular();
        Font bold = MonoFont.bold();
        float y1 = this.height - TASKBAR;
        Draw.rect(pose, 0, y1, this.width, this.height, 0xF2070707);
        Draw.rect(pose, 0, y1, this.width, y1 + 1, Theme.BORDER);
        float ty = y1 + 5;

        // 폭에 맞는 구성을 고른다: 긴 이름 → 짧은 이름 → 브랜드/fps 생략 (겹치지 않게)
        String[] ids = {"terminal", "worlds", "servers", "settings"};
        String[][] labelSets = {
                {"terminal", "singleplayer", "multiplayer", "settings"},
                {"term", "single", "multi", "settings"},
                {">_", "sp", "mp", "opt"}
        };
        LocalTime now = LocalTime.now();
        String clock = String.format("%02d:%02d", now.getHour(), now.getMinute());
        String fps = FrameStats.fps() > 0 ? FrameStats.fps() + " fps" : "";
        float rightFixed = mono.width("quit") + 12 + 10 + mono.width(clock) + 8;
        float brandW = bold.width("moondrop") + 20;
        String[] labels = labelSets[labelSets.length - 1];
        boolean showBrand = false;
        boolean showFps = false;
        outer:
        for (int pass = 0; pass < 2; pass++) {
            for (String[] set : labelSets) {
                float lw = 0;
                for (String l : set) {
                    lw += mono.width(l) + 16;
                }
                boolean brand = pass == 0;
                float need = 8 + (brand ? brandW : 0) + lw + rightFixed + (brand ? mono.width(fps) + 12 : 0);
                if (need <= this.width) {
                    labels = set;
                    showBrand = brand;
                    showFps = brand;
                    break outer;
                }
            }
        }

        float x = 8;
        if (showBrand) {
            x = Draw.text(pose, bold, "moondrop", 8, ty, Theme.ACCENT) + 12;
        }
        launcherRects.clear();
        launcherApps.clear();
        String[][] apps = new String[ids.length][];
        for (int i = 0; i < ids.length; i++) {
            apps[i] = new String[]{ids[i], labels[i]};
        }
        AppWindow top = focused();
        for (String[] a : apps) {
            AppWindow win = null;
            for (AppWindow w : windows) {
                if (w.app.equals(a[0])) {
                    win = w;
                }
            }
            float tw = mono.width(a[1]) + 12;
            boolean hot = mx >= x && mx < x + tw && my >= y1;
            if (win != null || hot) {
                Draw.roundRect(pose, x, y1 + 2, x + tw, this.height - 2,
                        win != null && win == top ? 0x30FFFFFF : hot ? 0x18FFFFFF : 0x10FFFFFF);
            }
            if (win != null) {
                Draw.rect(pose, x + tw / 2 - 4, this.height - 3, x + tw / 2 + 4, this.height - 2,
                        win.minimized ? Theme.TEXT_FAINT : Theme.ACCENT);
            }
            Draw.text(pose, mono, a[1], x + 6, ty, win != null ? Theme.TEXT : hot ? Theme.TEXT : Theme.TEXT_DIM);
            launcherRects.add(new float[]{x, x + tw});
            launcherApps.add(a[0]);
            x += tw + 4;
        }

        // 오른쪽: fps · 시계 · 종료
        String quit = "quit";
        float qw = mono.width(quit) + 12;
        quitX2 = this.width - 4;
        quitX1 = quitX2 - qw;
        boolean qHot = mx >= quitX1 && mx < quitX2 && my >= y1;
        if (qHot) {
            Draw.roundRect(pose, quitX1, y1 + 2, quitX2, this.height - 2, 0x30FFFFFF);
        }
        Draw.text(pose, mono, quit, quitX1 + 6, ty, qHot ? Theme.TEXT : Theme.TEXT_DIM);
        float cx = quitX1 - 10 - mono.width(clock);
        Draw.text(pose, mono, clock, cx, ty, Theme.TEXT);
        if (showFps) {
            Draw.textRight(pose, mono, fps, cx - 12, ty, Theme.TEXT_FAINT);
        }
    }

    private AppWindow windowAt(double mx, double my) {
        for (int i = windows.size() - 1; i >= 0; i--) {
            AppWindow w = windows.get(i);
            if (!w.minimized && w.contains(mx, my)) {
                return w;
            }
        }
        return null;
    }

    // ================================================================== 입력

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (my >= this.height - TASKBAR) {
            return clickTaskbar(mx, button);
        }
        AppWindow w = windowAt(mx, my);
        if (w == null) {
            return false;
        }
        focus(w);
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            int b = w.barButtonAt(mx, my);
            if (b == 0) {
                // 닫기: 내용 화면의 onClose 를 부르면 대부분 이전 화면(데스크톱)으로 돌아가려 하며 창이 닫힌다
                close(w);
                return true;
            }
            if (b == 1) {
                toggleMaximize(w);
                return true;
            }
            if (b == 2) {
                w.minimized = true;
                return true;
            }
            if (w.inBar(mx, my)) {
                long now = System.currentTimeMillis();
                if (lastBarClickWindow == w && now - lastBarClick < 350) {
                    toggleMaximize(w);
                    lastBarClick = 0;
                    return true;
                }
                lastBarClick = now;
                lastBarClickWindow = w;
                if (!w.maximized) {
                    dragging = w;
                    dragOffX = mx - w.x;
                    dragOffY = my - w.y;
                }
                return true;
            }
            if (w.inGrip(mx, my)) {
                resizing = w;
                previewW = w.w;
                previewH = w.h;
                return true;
            }
        }
        if (w.inContent(mx, my)) {
            capture = w;
            return dispatch(w, () -> w.content.mouseClicked(mx - w.cx(), my - w.cy(), button));
        }
        return true;
    }

    private boolean clickTaskbar(double mx, int button) {
        if (mx >= quitX1 && mx < quitX2) {
            this.minecraft.stop();
            return true;
        }
        for (int i = 0; i < launcherRects.size(); i++) {
            float[] r = launcherRects.get(i);
            if (mx >= r[0] && mx < r[1]) {
                String app = launcherApps.get(i);
                AppWindow existing = null;
                for (AppWindow w : windows) {
                    if (w.app.equals(app)) {
                        existing = w;
                    }
                }
                if (existing != null && existing == focused() && !existing.minimized) {
                    existing.minimized = true; // 이미 맨 앞이면 최소화
                } else {
                    launch(app);
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragging != null) {
            dragging = null;
            return true;
        }
        if (resizing != null) {
            AppWindow w = resizing;
            resizing = null;
            w.w = previewW;
            w.h = previewH;
            clamp(w);
            w.initContent();
            return true;
        }
        if (capture != null) {
            AppWindow w = capture;
            capture = null;
            return dispatch(w, () -> w.content.mouseReleased(mx - w.cx(), my - w.cy(), button));
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging != null) {
            AppWindow w = dragging;
            w.x = (float) (mx - dragOffX);
            w.y = (float) (my - dragOffY);
            w.x = Math.max(-w.w + 40, Math.min(w.x, this.width - 40));
            w.y = Math.max(0, Math.min(w.y, this.height - TASKBAR - AppWindow.BAR));
            return true;
        }
        if (resizing != null) {
            AppWindow w = resizing;
            previewW = (int) Math.max(AppWindow.MIN_W, Math.min(mx - w.x, this.width - w.x));
            previewH = (int) Math.max(AppWindow.MIN_H, Math.min(my - w.y, this.height - TASKBAR - w.y));
            return true;
        }
        if (capture != null) {
            AppWindow w = capture;
            return dispatch(w, () -> w.content.mouseDragged(mx - w.cx(), my - w.cy(), button, dx, dy));
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        AppWindow w = windowAt(mx, my);
        if (w != null && w.inContent(mx, my)) {
            return dispatch(w, () -> w.content.mouseScrolled(mx - w.cx(), my - w.cy(), delta));
        }
        return false;
    }

    @Override
    public void mouseMoved(double mx, double my) {
        AppWindow w = windowAt(mx, my);
        if (w != null && w.inContent(mx, my)) {
            dispatch(w, () -> {
                w.content.mouseMoved(mx - w.cx(), my - w.cy());
                return true;
            });
        }
    }

    @Override
    public boolean keyPressed(int key, int scancode, int mods) {
        AppWindow w = focused();
        if (w == null) {
            return false;
        }
        return dispatch(w, () -> w.content.keyPressed(key, scancode, mods));
    }

    @Override
    public boolean keyReleased(int key, int scancode, int mods) {
        AppWindow w = focused();
        return w != null && dispatch(w, () -> w.content.keyReleased(key, scancode, mods));
    }

    @Override
    public boolean charTyped(char c, int mods) {
        AppWindow w = focused();
        return w != null && dispatch(w, () -> w.content.charTyped(c, mods));
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
