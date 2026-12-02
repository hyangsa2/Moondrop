package moondrop.client.boot;

import java.util.List;

import com.mojang.blaze3d.platform.GlUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;

import moondrop.client.Moondrop;
import moondrop.client.MoondropConfig;
import moondrop.client.gui.theme.Draw;
import moondrop.client.gui.theme.MonoFont;
import moondrop.client.gui.theme.Theme;

/**
 * 모장 로딩 화면 대신 그리는 OS 부팅 스타일 화면.
 *
 * <pre>
 * MOONDROP 0.1.0                                      minecraft 1.16.1
 * cpu  ...   gpu  ...   gl  ...
 * ─────────────────────────────────────────────────────────────────
 * [   0.412] [  OK  ] attached to game log
 * [   1.020]          Minecraft: Setting user: Steve
 * [   3.551] [ .... ] TextureManager
 * [   4.208] [  OK  ] TextureManager  657 ms
 * ...
 * ─────────────────────────────────────────────────────────────────
 * loading  ModelManager, SoundManager              [██████░░░░] 61%  4.2s
 * </pre>
 *
 * 게임을 처음 켤 때는 시작부터의 전체 로그를, 이후 리소스 리로드(리소스팩 변경 등)에서는 그 리로드의 로그만 보여준다.
 */
public final class BootScreen {
    private static long fromSeq;
    private static long overlayStart;
    private static boolean firstOverlay = true;
    private static String gpu;
    private static String gl;
    private static String cpu;

    private BootScreen() {}

    public static boolean enabled() {
        return MoondropConfig.bootScreen;
    }

    /** LoadingOverlay 가 만들어질 때. */
    public static void onOverlayCreated() {
        overlayStart = System.nanoTime();
        if (firstOverlay) {
            fromSeq = 0; // 첫 부팅: 처음부터 전부
            firstOverlay = false;
        } else {
            fromSeq = BootLog.lastSeq();
            BootLog.add(BootLog.SYS, "reload", "resource reload requested");
        }
    }

    public static void render(PoseStack pose, int w, int h, float alpha, float progress) {
        if (alpha <= 0.004f) {
            return;
        }
        if (gpu == null) {
            gpu = safe(GlUtil.getRenderer());
            gl = safe(GlUtil.getOpenGLVersion());
            cpu = safe(GlUtil.getCpuInfo());
            BootLog.add(BootLog.SYS, "gpu", gpu + "  (OpenGL " + gl + ")");
        }
        RenderSystem.color4f(1, 1, 1, 1);
        Font mono = MonoFont.regular();
        Font bold = MonoFont.bold();

        Draw.rect(pose, 0, 0, w, h, Theme.alpha(0xFF000000, alpha));

        int x = 10;
        int y = 8;
        int right = w - 10;

        // 헤더
        Draw.text(pose, bold, "MOONDROP " + Moondrop.VERSION, x, y, Theme.alpha(Theme.ACCENT, alpha));
        Draw.textRight(pose, mono, "minecraft 1.16.1  ·  tide " + tideVersion(), right, y, Theme.alpha(Theme.TEXT_DIM, alpha));
        y += 11;
        String hw = "cpu " + cpu + "   gpu " + gpu + "   gl " + gl;
        Draw.text(pose, mono, fit(mono, hw, right - x), x, y, Theme.alpha(Theme.TEXT_FAINT, alpha));
        y += 11;
        Draw.rect(pose, x, y, right, y + 1, Theme.alpha(Theme.BORDER, alpha));
        y += 5;

        // 하단 상태줄 높이
        int footerTop = h - 22;
        int lineH = 10;
        int rows = Math.max(1, (footerTop - 4 - y) / lineH);

        // 로그 (최신 줄이 아래)
        List<BootLog.Entry> entries = BootLog.since(fromSeq, rows);
        int ly = footerTop - 4 - entries.size() * lineH;
        if (ly < y) {
            ly = y;
        }
        String spinner = spinner();
        float tsW = mono.width("[ 000.000] ");
        float tagW = mono.width("[FAILED] ");
        for (BootLog.Entry e : entries) {
            float cx = x;
            Draw.text(pose, mono, String.format("[%8.3f]", e.seconds), cx, ly, Theme.alpha(Theme.TEXT_FAINT, alpha));
            cx += tsW;
            String tag;
            int tagColor;
            int textColor;
            switch (e.kind) {
                case BootLog.OK:
                    tag = "[  OK  ]";
                    tagColor = Theme.OK;
                    textColor = Theme.TEXT;
                    break;
                case BootLog.START:
                    boolean stillRunning = BootLog.runningStages().contains(e.text);
                    tag = stillRunning ? "[ " + spinner + " ]" : "[ .... ]";
                    tagColor = Theme.TEXT_DIM;
                    textColor = Theme.TEXT_DIM;
                    break;
                case BootLog.WARN:
                    tag = "[ WARN ]";
                    tagColor = Theme.WARN;
                    textColor = Theme.WARN;
                    break;
                case BootLog.ERROR:
                    tag = "[FAILED]";
                    tagColor = Theme.ERR;
                    textColor = Theme.ERR;
                    break;
                case BootLog.SYS:
                    tag = "[ INFO ]";
                    tagColor = Theme.TEXT_DIM;
                    textColor = Theme.TEXT;
                    break;
                default:
                    tag = null;
                    tagColor = 0;
                    textColor = Theme.TEXT_DIM;
            }
            if (tag != null) {
                Draw.text(pose, (e.kind == BootLog.OK || e.kind == BootLog.ERROR) ? bold : mono, tag, cx, ly,
                        Theme.alpha(tagColor, alpha));
            }
            cx += tagW;
            String body = e.kind == BootLog.START ? "loading " + e.text
                    : e.kind == BootLog.INFO || e.kind == BootLog.WARN || e.kind == BootLog.ERROR
                    ? e.source + ": " + e.text : e.text;
            Draw.text(pose, mono, fit(mono, body, right - cx), cx, ly, Theme.alpha(textColor, alpha));
            ly += lineH;
        }

        // 상태줄: 진행 중인 단계 + 진행 막대 + 경과 시간
        Draw.rect(pose, x, footerTop, right, footerTop + 1, Theme.alpha(Theme.BORDER, alpha));
        int fy = footerTop + 7;
        double elapsed = (System.nanoTime() - overlayStart) / 1e9;
        String pct = String.format("%3d%%  %5.1fs", Math.round(progress * 100), elapsed);
        float pctW = mono.width(pct);
        float barW = Math.min(220, (right - x) * 0.35f);
        float barX = right - pctW - 8 - barW;
        Draw.rect(pose, barX, fy, barX + barW, fy + 7, Theme.alpha(0xFF1C1C1C, alpha));
        Draw.rect(pose, barX, fy, barX + barW * Math.max(0, Math.min(1, progress)), fy + 7, Theme.alpha(0xFFE4E4E4, alpha));
        Draw.outline(pose, barX - 1, fy - 1, barX + barW + 1, fy + 8, Theme.alpha(Theme.BORDER, alpha));
        Draw.textRight(pose, mono, pct, right, fy, Theme.alpha(Theme.TEXT, alpha));

        List<String> running = BootLog.runningStages();
        String status = running.isEmpty()
                ? (progress >= 0.999f ? "starting minecraft…" : "waiting…")
                : spinner + " loading " + String.join(", ", running);
        Draw.text(pose, mono, fit(mono, status, barX - 12 - x), x, fy, Theme.alpha(Theme.TEXT_DIM, alpha));
    }

    private static String spinner() {
        String frames = "|/-\\";
        return String.valueOf(frames.charAt((int) ((System.nanoTime() / 90_000_000L) % frames.length())));
    }

    /** 폭에 맞게 자르고 말줄임표를 붙인다. */
    private static String fit(Font font, String s, float maxW) {
        if (font.width(s) <= maxW) {
            return s;
        }
        String ell = "…";
        int lo = 0;
        int hi = s.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (font.width(s.substring(0, mid) + ell) <= maxW) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return s.substring(0, lo) + ell;
    }

    private static String safe(String s) {
        return s == null ? "?" : s.trim();
    }

    private static String tideVersion() {
        try {
            return moondrop.tide.Bootstrap.VERSION;
        } catch (Throwable t) {
            return "?";
        }
    }

    static Minecraft mc() {
        return Minecraft.getInstance();
    }
}
