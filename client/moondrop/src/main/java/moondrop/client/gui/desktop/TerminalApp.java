package moondrop.client.gui.desktop;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.TextComponent;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.launch.MixinBootstrap;

import moondrop.client.Moondrop;
import moondrop.client.gui.theme.Draw;
import moondrop.client.gui.theme.MonoFont;
import moondrop.client.gui.theme.Theme;
import moondrop.client.input.InputLatency;
import moondrop.client.perf.FramePacer;

/**
 * 터미널 앱 (데스크톱의 창 하나). 메뉴로 다른 앱 창을 열고, 명령줄로 바로 실행할 수 있다.
 * 명령: sp, mp, opt, quit, connect &lt;주소&gt;, help, clear, Tab 자동완성.
 */
public final class TerminalApp extends Screen {
    private static final int PAD = 12;
    private static final int ROW = 14;
    private static final int LINE = 11;
    private static final int MAX_INPUT = 64;
    private static final int MAX_OUTPUT = 6;

    private static boolean bootShown;

    private final List<String[]> menu = new ArrayList<>(); // {label, alias, hint, app}
    private final List<String[]> output = new ArrayList<>(); // {text, colorHex}
    private final StringBuilder input = new StringBuilder();
    private int selected;
    private double selY = -1;
    private long openedAt;
    private long lastFrame;
    private boolean playBoot;
    private float menuY;
    private double lastMouseX = -1;
    private double lastMouseY = -1;

    public TerminalApp() {
        super(new TextComponent("terminal"));
        menu.add(new String[]{"singleplayer", "sp", "local worlds", "worlds"});
        menu.add(new String[]{"multiplayer", "mp", "servers", "servers"});
        menu.add(new String[]{"settings", "opt", "options", "settings"});
        menu.add(new String[]{"quit", "q", "exit game", "quit"});
    }

    @Override
    protected void init() {
        if (openedAt == 0) {
            openedAt = System.nanoTime();
            playBoot = !bootShown;
            bootShown = true;
        }
        lastFrame = System.nanoTime();
        selY = -1;
        lastMouseX = -1;
        lastMouseY = -1;
    }

    private void run(String app) {
        if ("quit".equals(app)) {
            this.minecraft.stop();
            return;
        }
        Desktop d = Desktop.current();
        if (d != null) {
            d.launch(app);
        }
    }

    private static String tideVersion() {
        try {
            return moondrop.tide.Bootstrap.VERSION;
        } catch (Throwable t) {
            return "?";
        }
    }

    // ================================================================== 렌더

    @Override
    public void render(PoseStack pose, int mouseX, int mouseY, float partialTick) {
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - lastFrame) / 1e9);
        lastFrame = now;
        double t = (now - openedAt) / 1e9;
        Font mono = MonoFont.regular();
        Font bold = MonoFont.bold();
        Font big = MonoFont.title();

        float x = PAD;
        float y = PAD - 2;
        float right = this.width - PAD;

        // 제목
        float tx = Draw.text(pose, big, "moondrop", x, y, Theme.ACCENT);
        Draw.text(pose, mono, "v" + Moondrop.VERSION, tx + 6, y + 11, Theme.TEXT_FAINT);
        y += 26;
        Draw.text(pose, mono, "pvp client for minecraft 1.16.1", x, y, Theme.TEXT_DIM);
        y += LINE + 6;

        // 상태 한 줄 (폭에 맞춰)
        float a0 = lineAlpha(t, 0.15);
        float sx = Draw.text(pose, mono, "[", x, y, Theme.alpha(Theme.TEXT_FAINT, a0));
        sx = Draw.text(pose, bold, " OK ", sx + 1, y, Theme.alpha(Theme.OK, a0));
        sx = Draw.text(pose, mono, "]", sx, y, Theme.alpha(Theme.TEXT_FAINT, a0));
        String[] parts = {"tide " + tideVersion(), "mixin " + MixinBootstrap.VERSION,
                "pacer " + FramePacer.mode(), "inv " + (InputLatency.instantInventory() ? "instant" : "vanilla")};
        StringBuilder sb = new StringBuilder(parts[0]);
        for (int i = 1; i < parts.length; i++) {
            String next = sb + "  ·  " + parts[i];
            if (mono.width(next) > right - sx - 6) {
                break;
            }
            sb.setLength(0);
            sb.append(next);
        }
        Draw.text(pose, mono, sb.toString(), sx + 6, y, Theme.alpha(Theme.TEXT, a0));
        y += LINE + 4;
        float menuA = lineAlpha(t, 0.3);
        Draw.rect(pose, x, y, right, y + 1, Theme.alpha(Theme.BORDER_SOFT, menuA));
        y += 4;

        // 메뉴
        menuY = y;
        boolean typing = input.length() > 0;
        float target = y + selected * ROW;
        if (selY < 0) {
            selY = target;
        }
        selY += (target - selY) * (1 - Math.exp(-dt * 22));
        if (!typing) {
            Draw.roundRect(pose, x - 6, (float) selY, right + 6, (float) selY + ROW, Theme.alpha(Theme.SELECT_TINT, menuA));
            Draw.rect(pose, x - 6, (float) selY + 2, x - 4, (float) selY + ROW - 2, Theme.alpha(Theme.ACCENT, menuA));
        }
        float hintX = x + 16 + mono.width("singleplayer") + 18;
        for (int i = 0; i < menu.size(); i++) {
            String[] m = menu.get(i);
            boolean sel = i == selected && !typing;
            float ry = y + (ROW - 8) / 2f;
            if (sel) {
                Draw.text(pose, bold, ">", x + 3, ry, Theme.alpha(Theme.ACCENT, menuA));
            }
            Draw.text(pose, sel ? bold : mono, m[0], x + 16, ry, Theme.alpha(sel ? Theme.TEXT : Theme.TEXT_DIM, menuA));
            Draw.text(pose, mono, m[2], hintX, ry, Theme.alpha(sel ? Theme.TEXT_DIM : Theme.TEXT_FAINT, menuA));
            Draw.textRight(pose, mono, m[1], right, ry, Theme.alpha(sel ? Theme.TEXT_DIM : Theme.TEXT_FAINT, menuA));
            y += ROW;
        }

        // 출력 + 프롬프트 (아래에 붙임)
        float promptY = this.height - PAD - 8;
        int room = (int) Math.max(0, (promptY - (y + 4)) / LINE);
        int shown = Math.min(room, output.size());
        float oy = promptY - shown * LINE;
        for (int i = output.size() - shown; i < output.size(); i++) {
            String[] l = output.get(i);
            Draw.text(pose, mono, l[0], x, oy, Theme.alpha((int) Long.parseLong(l[1], 16), menuA));
            oy += LINE;
        }
        String user = this.minecraft.getUser().getName().toLowerCase(Locale.ROOT);
        float cx = Draw.text(pose, mono, user + "@moondrop", x, promptY, Theme.alpha(Theme.OK, menuA));
        cx = Draw.text(pose, mono, ":", cx, promptY, Theme.alpha(Theme.TEXT_DIM, menuA));
        cx = Draw.text(pose, mono, "~", cx, promptY, Theme.alpha(Theme.TEXT_DIM, menuA));
        cx = Draw.text(pose, mono, "$ ", cx, promptY, Theme.alpha(Theme.TEXT_DIM, menuA));
        cx = Draw.text(pose, mono, input.toString(), cx, promptY, Theme.alpha(Theme.TEXT, menuA));
        float blink = (float) Math.max(0.15, 0.5 + 0.5 * Math.cos(t * Math.PI * 2 / 1.1));
        Draw.rect(pose, cx + 1, promptY - 1, cx + 6, promptY + 9, Theme.alpha(Theme.ACCENT, blink * menuA));
    }

    private float lineAlpha(double t, double start) {
        return playBoot ? (float) Draw.ease((t - start) / 0.18) : 1f;
    }

    // ================================================================== 입력

    @Override
    public boolean keyPressed(int key, int scancode, int mods) {
        playBoot = false;
        switch (key) {
            case GLFW.GLFW_KEY_UP:
                if (input.length() == 0) {
                    selected = (selected + menu.size() - 1) % menu.size();
                }
                return true;
            case GLFW.GLFW_KEY_DOWN:
                if (input.length() == 0) {
                    selected = (selected + 1) % menu.size();
                }
                return true;
            case GLFW.GLFW_KEY_ENTER:
            case GLFW.GLFW_KEY_KP_ENTER:
                if (input.length() == 0) {
                    run(menu.get(selected)[3]);
                } else {
                    String cmd = input.toString();
                    input.setLength(0);
                    execute(cmd);
                }
                return true;
            case GLFW.GLFW_KEY_BACKSPACE:
                if (input.length() > 0) {
                    if ((mods & GLFW.GLFW_MOD_CONTROL) != 0) {
                        input.setLength(0);
                    } else {
                        input.setLength(input.length() - 1);
                    }
                }
                return true;
            case GLFW.GLFW_KEY_TAB:
                complete();
                return true;
            case GLFW.GLFW_KEY_ESCAPE:
                input.setLength(0);
                return true;
            default:
                return false;
        }
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (c >= 32 && c != 127 && input.length() < MAX_INPUT) {
            playBoot = false;
            input.append(c);
            return true;
        }
        return false;
    }

    @Override
    public void mouseMoved(double mx, double my) {
        if (lastMouseX < 0) {
            lastMouseX = mx;
            lastMouseY = my;
            return;
        }
        if (Math.abs(mx - lastMouseX) < 0.5 && Math.abs(my - lastMouseY) < 0.5) {
            return;
        }
        lastMouseX = mx;
        lastMouseY = my;
        int i = menuIndexAt(my);
        if (i >= 0 && input.length() == 0) {
            selected = i;
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = menuIndexAt(my);
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && i >= 0) {
            input.setLength(0);
            selected = i;
            run(menu.get(i)[3]);
            return true;
        }
        return false;
    }

    private int menuIndexAt(double my) {
        int i = (int) Math.floor((my - menuY) / ROW);
        return i >= 0 && i < menu.size() ? i : -1;
    }

    // ================================================================== 명령

    private static final String[] COMMANDS = {"singleplayer", "multiplayer", "settings", "quit", "connect", "help", "clear"};

    private void complete() {
        String typed = input.toString().toLowerCase(Locale.ROOT);
        if (typed.isEmpty() || typed.contains(" ")) {
            return;
        }
        List<String> matches = new ArrayList<>();
        for (String c : COMMANDS) {
            if (c.startsWith(typed)) {
                matches.add(c);
            }
        }
        if (matches.size() == 1) {
            input.setLength(0);
            input.append(matches.get(0)).append("connect".equals(matches.get(0)) ? " " : "");
        } else if (matches.size() > 1) {
            print(String.join("   ", matches), Theme.TEXT_DIM);
        }
    }

    private void execute(String raw) {
        String line = raw.trim();
        print("$ " + line, Theme.TEXT_FAINT);
        String[] parts = line.split("\\s+", 2);
        String cmd = parts[0].toLowerCase(Locale.ROOT);
        String arg = parts.length > 1 ? parts[1].trim() : "";
        for (String[] m : menu) {
            if (cmd.equals(m[0]) || cmd.equals(m[1]) || ("exit".equals(cmd) && "quit".equals(m[3]))
                    || ("options".equals(cmd) && "settings".equals(m[3]))) {
                run(m[3]);
                return;
            }
        }
        switch (cmd) {
            case "connect":
            case "join":
                if (arg.isEmpty()) {
                    print("usage: connect <address[:port]>", Theme.WARN);
                } else {
                    Desktop d = Desktop.current();
                    this.minecraft.setScreen(new ConnectScreen(d != null ? d : this, this.minecraft,
                            new ServerData(arg, arg, false)));
                }
                break;
            case "clear":
                output.clear();
                break;
            case "help":
                print("sp  mp  opt  quit       open an app window", Theme.TEXT);
                print("connect <address>       join a server directly", Theme.TEXT);
                print("clear                   clear this output", Theme.TEXT);
                break;
            default:
                print("error: " + cmd + ": command not found  (try 'help')", Theme.ERR);
        }
    }

    private void print(String text, int color) {
        output.add(new String[]{text, Integer.toHexString(color)});
        while (output.size() > MAX_OUTPUT) {
            output.remove(0);
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
