package moondrop.client.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Option;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.VolumeSlider;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.LanguageSelectScreen;
import net.minecraft.client.gui.screens.OptionsScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.VideoSettingsScreen;
import net.minecraft.client.gui.screens.controls.ControlsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.lwjgl.glfw.GLFW;

import moondrop.client.MoondropConfig;
import moondrop.client.gui.desktop.Desktop;
import moondrop.client.gui.theme.Backdrop;
import moondrop.client.gui.theme.Draw;
import moondrop.client.gui.theme.MonoFont;
import moondrop.client.gui.theme.RowStyle;
import moondrop.client.gui.theme.Theme;

/**
 * Moondrop 설정 화면. 바닐라 옵션 화면(버튼 격자 → 하위 창)을 대체한다.
 *
 * <p>구조: 왼쪽 카테고리 + 오른쪽 설정 행 목록. 각 행은 "이름 ······ [값]" 형태이고,
 * 값 칸은 바닐라 옵션 위젯 그대로라 저장/적용 동작이 바닐라와 같다(버튼 안에는 값만 그린다: {@link RowStyle}).
 * 폭이 좁으면 행이 "이름 / [값]" 두 줄로 바뀐다. 모든 글자는 폭에 맞춰 자른다(겹침 방지).
 *
 * <p>조작: 1~9 / 위·아래로 카테고리, 휠로 부드럽게 스크롤, Esc 로 닫기.
 * 데스크톱 창 안에서는 창이 제목 표시줄·닫기를 가지므로 자체 창틀과 완료 버튼을 그리지 않는다.
 */
public final class MoondropSettingsScreen extends Screen {
    private static int lastCategory;
    /** 사용자가 "클래식 옵션" 으로 직접 연 바닐라 옵션 화면 (이 인스턴스는 교체하지 않는다). */
    private static Screen classicInstance;

    private final Screen lastScreen;
    private final List<Category> categories = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private int current;
    private double scroll;
    private double scrollTarget;
    private long lastFrame;

    // 레이아웃 (layout() 에서 계산, render 와 입력 판정이 공유)
    private boolean hosted;
    private int px1, py1, px2, py2, bar;
    private int sidebarW;
    private int listX1, listX2, listTop, listBottom;
    private boolean stacked;
    private int rowH;
    private int controlW;
    private Button doneButton;

    private static final class Category {
        final String id;
        final String description;
        final Supplier<List<Row>> rows;

        Category(String id, String description, Supplier<List<Row>> rows) {
            this.id = id;
            this.description = description;
            this.rows = rows;
        }
    }

    /** 설정 한 줄. full 이면 이름 없이 버튼이 행 전체 폭(링크/동작). */
    private static final class Row {
        final AbstractWidget control;
        final boolean full;
        int y;

        Row(AbstractWidget control, boolean full) {
            this.control = control;
            this.full = full;
            if (!full) {
                RowStyle.markValueOnly(control);
            }
        }

        String label() {
            return RowStyle.labelOf(control.getMessage().getString());
        }
    }

    private static final class Rows extends ArrayList<Row> {
        Rows opt(AbstractWidget w) {
            add(new Row(w, false));
            return this;
        }

        Rows link(String label, Runnable action) {
            add(new Row(new Button(0, 0, 200, 20, new TextComponent(label + "  →"), b -> action.run()), true));
            return this;
        }
    }

    public MoondropSettingsScreen(Screen lastScreen) {
        super(new TextComponent("settings"));
        this.lastScreen = lastScreen;
    }

    public static boolean isClassic(Screen screen) {
        return screen != null && screen == classicInstance;
    }

    // ================================================================== 카테고리

    private void defineCategories() {
        Options o = this.minecraft.options;
        categories.clear();
        categories.add(new Category("video", "graphics, view distance, frame rate, display",
                () -> options(o, Option.GRAPHICS, Option.RENDER_DISTANCE, Option.FRAMERATE_LIMIT, Option.ENABLE_VSYNC,
                        Option.USE_FULLSCREEN, Option.GUI_SCALE, Option.FOV, Option.GAMMA, Option.AMBIENT_OCCLUSION,
                        Option.BIOME_BLEND_RADIUS, Option.RENDER_CLOUDS, Option.PARTICLES, Option.ENTITY_SHADOWS,
                        Option.ENTITY_DISTANCE_SCALING, Option.MIPMAP_LEVELS, Option.VIEW_BOBBING,
                        Option.ATTACK_INDICATOR)
                        .link("fullscreen resolution", () -> this.minecraft.setScreen(new VideoSettingsScreen(this, o)))));
        categories.add(new Category("audio", "volume per sound channel, subtitles", () -> {
            Rows r = new Rows();
            for (SoundSource s : SoundSource.values()) {
                r.opt(new VolumeSlider(this.minecraft, 0, 0, s, 200));
            }
            return r.opt(Option.SHOW_SUBTITLES.createButton(o, 0, 0, 200));
        }));
        categories.add(new Category("controls", "mouse, movement toggles, key bindings",
                () -> options(o, Option.SENSITIVITY, Option.RAW_MOUSE_INPUT, Option.INVERT_MOUSE,
                        Option.MOUSE_WHEEL_SENSITIVITY, Option.DISCRETE_MOUSE_SCROLL, Option.TOUCHSCREEN,
                        Option.TOGGLE_CROUCH, Option.TOGGLE_SPRINT, Option.AUTO_JUMP)
                        .link("key bindings", () -> this.minecraft.setScreen(new ControlsScreen(this, o)))));
        categories.add(new Category("chat", "visibility, size, opacity, links",
                () -> options(o, Option.CHAT_VISIBILITY, Option.CHAT_COLOR, Option.CHAT_LINKS, Option.CHAT_LINKS_PROMPT,
                        Option.CHAT_OPACITY, Option.TEXT_BACKGROUND_OPACITY, Option.CHAT_SCALE,
                        Option.CHAT_LINE_SPACING, Option.CHAT_DELAY, Option.CHAT_WIDTH, Option.CHAT_HEIGHT_FOCUSED,
                        Option.CHAT_HEIGHT_UNFOCUSED, Option.AUTO_SUGGESTIONS, Option.REDUCED_DEBUG_INFO)));
        categories.add(new Category("skin", "visible skin layers, main hand", () -> {
            Rows r = new Rows();
            for (PlayerModelPart part : PlayerModelPart.values()) {
                r.opt(new Button(0, 0, 200, 20, partLabel(o, part), btn -> {
                    o.toggleModelPart(part);
                    btn.setMessage(partLabel(o, part));
                }));
            }
            return r.opt(Option.MAIN_HAND.createButton(o, 0, 0, 200));
        }));
        categories.add(new Category("access", "narrator, subtitles, text background",
                () -> options(o, Option.NARRATOR, Option.SHOW_SUBTITLES, Option.TEXT_BACKGROUND,
                        Option.TEXT_BACKGROUND_OPACITY, Option.CHAT_OPACITY, Option.CHAT_LINE_SPACING,
                        Option.CHAT_DELAY, Option.AUTO_JUMP, Option.TOGGLE_CROUCH, Option.TOGGLE_SPRINT)));
        categories.add(new Category("language", "game language, unicode font", () -> new Rows()
                .link("language: " + this.minecraft.getLanguageManager().getSelected().getCode(),
                        () -> this.minecraft.setScreen(new LanguageSelectScreen(this, o, this.minecraft.getLanguageManager())))
                .opt(Option.FORCE_UNICODE_FONT.createButton(o, 0, 0, 200))));
        categories.add(new Category("packs", "resource packs", () -> new Rows().link("resource packs", this::openResourcePacks)));
        categories.add(new Category("moondrop", "client features · saved to config/moondrop.properties", () -> new Rows()
                .opt(toggle("frame pacer", () -> MoondropConfig.framePacer, v -> MoondropConfig.framePacer = v, "precise", "vanilla"))
                .opt(toggle("inventory open", () -> MoondropConfig.instantInventory, v -> MoondropConfig.instantInventory = v, "instant", "vanilla"))
                .opt(toggle("fps hud", () -> MoondropConfig.fpsHud, v -> MoondropConfig.fpsHud = v, "on", "off"))
                .opt(toggle("boot screen", () -> MoondropConfig.bootScreen, v -> MoondropConfig.bootScreen = v, "terminal", "mojang"))
                .opt(toggle("desktop", () -> MoondropConfig.terminalTitle, v -> MoondropConfig.terminalTitle = v, "windows", "vanilla"))
                .opt(toggle("menu theme", () -> MoondropConfig.menuTheme, v -> MoondropConfig.menuTheme = v, "monotone", "vanilla"))
                .opt(toggle("settings layout", () -> MoondropConfig.settingsScreen, v -> MoondropConfig.settingsScreen = v, "moondrop", "vanilla"))
                .link("classic options (difficulty, lock)", this::openClassic)));
    }

    private static Rows options(Options o, Option... opts) {
        Rows r = new Rows();
        for (Option opt : opts) {
            r.opt(opt.createButton(o, 0, 0, 200));
        }
        return r;
    }

    private static Component partLabel(Options o, PlayerModelPart part) {
        boolean on = o.getModelParts().contains(part);
        return new TextComponent(part.getName().getString() + ": " + (on ? "ON" : "OFF"));
    }

    private interface BoolSetter {
        void set(boolean v);
    }

    private static Button toggle(String name, Supplier<Boolean> get, BoolSetter set, String on, String off) {
        return new Button(0, 0, 200, 20, new TextComponent(name + ": " + (get.get() ? on : off)), b -> {
            boolean v = !get.get();
            set.set(v);
            MoondropConfig.save();
            b.setMessage(new TextComponent(name + ": " + (v ? on : off)));
        });
    }

    /** 리소스팩 화면은 바닐라 옵션 화면 안에서만 만들 수 있어서, 숨은 옵션 화면의 버튼을 대신 누른다. */
    private void openResourcePacks() {
        OptionsScreen classic = new OptionsScreen(this, this.minecraft.options);
        classic.init(this.minecraft, this.width, this.height);
        for (GuiEventListener child : classic.children()) {
            if (child instanceof AbstractButton) {
                Component msg = ((AbstractButton) child).getMessage();
                if (msg instanceof TranslatableComponent && "options.resourcepack".equals(((TranslatableComponent) msg).getKey())) {
                    ((AbstractButton) child).onPress();
                    return;
                }
            }
        }
    }

    private void openClassic() {
        OptionsScreen classic = new OptionsScreen(this, this.minecraft.options);
        classicInstance = classic;
        this.minecraft.setScreen(classic);
    }

    // ================================================================== 레이아웃

    @Override
    protected void init() {
        defineCategories();
        current = Math.max(0, Math.min(categories.size() - 1, lastCategory));
        layout();
        rebuild();
        lastFrame = System.nanoTime();
    }

    private void layout() {
        hosted = Desktop.isHosted(this);
        bar = hosted ? 0 : 16;
        px1 = hosted ? 0 : 16;
        py1 = hosted ? 0 : 18;
        px2 = hosted ? this.width : this.width - 16;
        py2 = hosted ? this.height : this.height - 34;
        int panelW = px2 - px1;
        sidebarW = panelW < 360 ? 78 : 104;
        listX1 = px1 + sidebarW + 10;
        listX2 = px2 - 10;
        listTop = py1 + bar + 34;
        listBottom = py2 - 6;
        int listW = listX2 - listX1;
        stacked = listW < 250;
        rowH = stacked ? 34 : 24;
        controlW = stacked ? listW - 6 : Math.max(96, Math.min(180, (int) (listW * 0.46)));
    }

    private void rebuild() {
        this.buttons.clear();
        this.children.clear();
        rows.clear();
        rows.addAll(categories.get(current).rows.get());
        for (Row r : rows) {
            this.addButton(r.control);
        }
        doneButton = null;
        if (!hosted) {
            doneButton = this.addButton(new Button(this.width / 2 - 80, this.height - 27, 160, 20,
                    new TranslatableComponent("gui.done"), b -> this.onClose()));
        }
        scroll = scrollTarget = 0;
        positionRows();
    }

    private int contentHeight() {
        int h = 0;
        for (Row r : rows) {
            h += r.full ? 24 : rowH;
        }
        return h;
    }

    private void positionRows() {
        int listW = listX2 - listX1;
        int maxScroll = Math.max(0, contentHeight() - (listBottom - listTop));
        scrollTarget = Math.max(0, Math.min(scrollTarget, maxScroll));
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        int y = listTop - (int) Math.round(scroll);
        for (Row r : rows) {
            AbstractWidget c = r.control;
            r.y = y;
            if (r.full) {
                c.setWidth(listW - 6);
                c.x = listX1;
                c.y = y + 2;
                y += 24;
            } else {
                c.setWidth(controlW);
                c.x = stacked ? listX1 : listX2 - 6 - controlW;
                c.y = stacked ? y + 12 : y + 2;
                y += rowH;
            }
            c.visible = c.y >= listTop && c.y + 20 <= listBottom;
        }
    }

    private void select(int index) {
        if (index == current || index < 0 || index >= categories.size()) {
            return;
        }
        current = index;
        lastCategory = index;
        rebuild();
    }

    // ================================================================== 렌더

    @Override
    public void render(PoseStack pose, int mouseX, int mouseY, float partialTick) {
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - lastFrame) / 1e9);
        lastFrame = now;
        // 부드러운 스크롤: 목표 위치로 지수 감쇠
        if (Math.abs(scrollTarget - scroll) > 0.3) {
            scroll += (scrollTarget - scroll) * (1 - Math.exp(-dt * 18));
        } else {
            scroll = scrollTarget;
        }
        positionRows();

        Font mono = MonoFont.regular();
        Font bold = MonoFont.bold();

        if (hosted) {
            Draw.rect(pose, 0, 0, this.width, this.height, 0xFF0B0B0B);
        } else {
            if (this.minecraft.level != null) {
                Draw.rect(pose, 0, 0, this.width, this.height, 0xC8000000);
            } else {
                Backdrop.render(pose, this.width, this.height, false);
            }
            Draw.shadow(pose, px1, py1, px2, py2, 8, 0.5f);
            Draw.roundRect(pose, px1, py1, px2, py2, Theme.PANEL);
            Draw.roundRect(pose, px1, py1, px2, py1 + 16, Theme.PANEL_BAR);
            Draw.rect(pose, px1 + 1, py1 + 16, px2 - 1, py1 + 17, Theme.BORDER_SOFT);
            Draw.outline(pose, px1, py1, px2, py2, Theme.BORDER);
            Draw.textCenter(pose, mono, "settings", (px1 + px2) / 2f, py1 + 4, Theme.TEXT_DIM);
        }

        // ---- 사이드바 ----
        Draw.rect(pose, px1, py1 + bar, px1 + sidebarW, py2, 0xFF090909);
        Draw.rect(pose, px1 + sidebarW, py1 + bar, px1 + sidebarW + 1, py2, Theme.BORDER_SOFT);
        int sy = py1 + bar + 8;
        int catRow = 16;
        for (int i = 0; i < categories.size(); i++) {
            boolean sel = i == current;
            boolean hover = mouseX >= px1 && mouseX < px1 + sidebarW && mouseY >= sy && mouseY < sy + catRow;
            if (sel) {
                Draw.rect(pose, px1, sy, px1 + sidebarW, sy + catRow, Theme.SELECT_TINT);
                Draw.rect(pose, px1, sy + 3, px1 + 2, sy + catRow - 3, Theme.ACCENT);
            } else if (hover) {
                Draw.rect(pose, px1, sy, px1 + sidebarW, sy + catRow, 0x0AFFFFFF);
            }
            float tx = px1 + 9;
            if (sidebarW >= 90) {
                Draw.text(pose, mono, String.valueOf(i + 1), tx, sy + 4, sel ? Theme.TEXT_DIM : Theme.TEXT_FAINT);
                tx += 12;
            }
            String name = Draw.fit(mono, categories.get(i).id, px1 + sidebarW - 4 - tx);
            Draw.text(pose, sel ? bold : mono, name, tx, sy + 4, sel || hover ? Theme.TEXT : Theme.TEXT_DIM);
            sy += catRow;
        }

        // ---- 머리말 ----
        Category c = categories.get(current);
        int hy = py1 + bar + 9;
        float hx = Draw.text(pose, mono, "~/settings/", listX1, hy, Theme.TEXT_FAINT);
        Draw.text(pose, bold, c.id, hx, hy, Theme.TEXT);
        Draw.text(pose, mono, Draw.fit(mono, c.description, listX2 - listX1), listX1, hy + 11, Theme.TEXT_DIM);
        Draw.rect(pose, listX1, listTop - 5, listX2, listTop - 4, Theme.BORDER_SOFT);

        // ---- 행: 이름 + 구분선 + 마우스 올림 표시 ----
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int h = r.full ? 24 : rowH;
            if (r.y + h <= listTop || r.y >= listBottom || !r.control.visible) {
                continue;
            }
            boolean hover = mouseX >= listX1 && mouseX < listX2 && mouseY >= r.y && mouseY < r.y + h;
            if (hover) {
                Draw.rect(pose, listX1 - 4, r.y, listX2, r.y + h, 0x08FFFFFF);
            }
            if (!r.full) {
                float labelMaxW = stacked ? listX2 - listX1 : (listX2 - 6 - controlW) - listX1 - 10;
                String label = Draw.fit(mono, r.label(), labelMaxW);
                Draw.text(pose, mono, label, listX1, stacked ? r.y + 2 : r.y + 8, hover ? Theme.TEXT : Theme.TEXT_DIM);
            }
            if (i < rows.size() - 1) {
                Draw.rect(pose, listX1, r.y + h - 1, listX2, r.y + h, 0x07FFFFFF);
            }
        }

        // ---- 스크롤 막대 ----
        int contentH = contentHeight();
        int viewH = listBottom - listTop;
        if (contentH > viewH) {
            float barH = Math.max(14, viewH * (float) viewH / contentH);
            float barY = listTop + (float) (scroll / (contentH - viewH)) * (viewH - barH);
            Draw.rect(pose, listX2 + 3, listTop, listX2 + 5, listBottom, 0x0CFFFFFF);
            Draw.rect(pose, listX2 + 3, barY, listX2 + 5, barY + barH, 0x50FFFFFF);
        }

        super.render(pose, mouseX, mouseY, partialTick);

        if (!hosted) {
            Draw.text(pose, mono, "1-9 · up/down  category    wheel  scroll    esc  close", 10, this.height - 21,
                    Theme.TEXT_FAINT);
        }
    }

    // ================================================================== 입력

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (mx >= px1 && mx < px1 + sidebarW && my >= py1 + bar + 8) {
            int i = (int) Math.floor((my - (py1 + bar + 8)) / 16);
            if (i >= 0 && i < categories.size()) {
                select(i);
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (mx >= listX1 && mx <= listX2 + 6 && my >= listTop && my <= listBottom) {
            scrollTarget -= delta * rowH * 1.5;
            positionRows();
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    @Override
    public boolean keyPressed(int key, int scancode, int mods) {
        if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_9) {
            select(key - GLFW.GLFW_KEY_1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_UP) {
            select((current + categories.size() - 1) % categories.size());
            return true;
        }
        if (key == GLFW.GLFW_KEY_DOWN) {
            select((current + 1) % categories.size());
            return true;
        }
        return super.keyPressed(key, scancode, mods);
    }

    @Override
    public void removed() {
        this.minecraft.options.save();
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.lastScreen);
    }
}
