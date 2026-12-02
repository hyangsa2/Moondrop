package moondrop.client.gui.theme;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Collections;

import com.mojang.blaze3d.font.TrueTypeGlyphProvider;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import com.mojang.blaze3d.platform.TextureUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.stb.STBTTFontinfo;
import org.lwjgl.stb.STBTruetype;

/**
 * JetBrains Mono (SIL OFL 1.1) 로 만든 마인크래프트 {@link Font}.
 *
 * <p>마인크래프트 자체의 TTF 경로(TrueTypeGlyphProvider + FontSet)를 그대로 쓴다.
 * 글리프를 GUI 배율만큼 과샘플링해서 굽기 때문에 화면 픽셀과 1:1 로 선명하다.
 * GUI 배율이 바뀌면(창 크기 변경 등) 다시 굽는다.
 */
public final class MonoFont {
    private static final String DIR = "/assets/moondrop/font/";

    private static int builtScale = -1;
    private static FontSet regularSet;
    private static FontSet boldSet;
    private static FontSet titleSet;
    private static Font regular;
    private static Font bold;
    private static Font title;
    private static IntSet supported = new IntOpenHashSet();
    /** 다시 구울 때마다 증가 (이걸 참조하는 캐시를 무효화하는 용도) */
    private static int generation;

    private MonoFont() {}

    /** 메뉴 글꼴용: 본문 FontSet 과 그 글리프 지원 목록. */
    public static FontSet regularSet() {
        ensure();
        return regularSet;
    }

    public static boolean supports(int codepoint) {
        ensure();
        return supported.contains(codepoint);
    }

    public static int generation() {
        ensure();
        return generation;
    }

    /** 본문 (9 단위) */
    public static Font regular() {
        ensure();
        return regular;
    }

    /** 굵은 본문 (9 단위) */
    public static Font bold() {
        ensure();
        return bold;
    }

    /** 큰 제목 (22 단위, 굵게) */
    public static Font title() {
        ensure();
        return title;
    }

    private static void ensure() {
        Minecraft mc = Minecraft.getInstance();
        int scale = Math.max(1, (int) Math.round(mc.getWindow().getGuiScale()));
        if (scale == builtScale && regular != null) {
            return;
        }
        close();
        try {
            regularSet = create(mc, "jetbrains-mono-regular.ttf", "regular", 9.0F, scale);
            boldSet = create(mc, "jetbrains-mono-bold.ttf", "bold", 9.0F, scale);
            titleSet = create(mc, "jetbrains-mono-bold.ttf", "title", 22.0F, scale);
        } catch (IOException e) {
            throw new IllegalStateException("failed to load Moondrop font", e);
        }
        final FontSet r = regularSet;
        final FontSet b = boldSet;
        final FontSet t = titleSet;
        regular = new Font(id -> r);
        bold = new Font(id -> b);
        title = new Font(id -> t);
        builtScale = scale;
        generation++;
    }

    private static FontSet create(Minecraft mc, String file, String name, float size, int oversample) throws IOException {
        ByteBuffer buf;
        try (InputStream in = MonoFont.class.getResourceAsStream(DIR + file)) {
            if (in == null) {
                throw new IOException("missing font resource " + file);
            }
            buf = TextureUtil.readResource(in); // MemoryUtil 로 할당됨 → 공급자 close() 에서 해제
        }
        buf.flip();
        STBTTFontinfo info = STBTTFontinfo.malloc();
        if (!STBTruetype.stbtt_InitFont(info, buf)) {
            info.free();
            throw new IOException("invalid font " + file);
        }
        if ("regular".equals(name)) {
            // 실제로 글리프가 있는 글자만 기록한다. (1.16.1의 getSupportedGlyphs() 는 건너뛸 목록 말고는
            // 거의 모든 코드포인트를 "지원"한다고 돌려줘서, 없는 글자가 네모로 그려지는 문제가 있었다.)
            IntOpenHashSet set = new IntOpenHashSet(2048);
            for (int cp = 0; cp <= 0xFFFF; cp++) {
                if (STBTruetype.stbtt_FindGlyphIndex(info, cp) != 0) {
                    set.add(cp);
                }
            }
            set.add(' ');
            supported = set;
        }
        // shiftY 1: 바닐라 비트맵 글꼴과 기준선을 맞춰 버튼/줄 안에서 세로 가운데에 오게 한다.
        TrueTypeGlyphProvider provider = new TrueTypeGlyphProvider(buf, info, size, oversample, 0.0F, 1.0F, "");
        FontSet set = new FontSet(mc.getTextureManager(),
                new ResourceLocation("moondrop", "mono_" + name + "_" + oversample));
        set.reload(Collections.singletonList(provider));
        return set;
    }

    private static void close() {
        if (regularSet != null) {
            regularSet.close();
        }
        if (boldSet != null) {
            boldSet.close();
        }
        if (titleSet != null) {
            titleSet.close();
        }
        regularSet = boldSet = titleSet = null;
        regular = bold = title = null;
    }
}
