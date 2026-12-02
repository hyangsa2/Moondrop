package moondrop.client.gui.theme;

import java.util.List;

import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.GlyphProvider;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;

/**
 * 글자마다 글꼴을 고르는 FontSet: JetBrains Mono 에 있는 글자는 Mono, 없는 글자(한글 등)는 바닐라 글꼴.
 * 마인크래프트는 글자 하나하나마다 FontSet 에 글리프를 묻기 때문에 이 방식이 가능하다.
 * 이 객체는 텍스처를 직접 갖지 않고 두 FontSet 에 위임만 한다.
 */
final class HybridFontSet extends FontSet {
    private final FontSet mono;
    private final FontSet fallback;

    HybridFontSet(TextureManager textures, FontSet mono, FontSet fallback) {
        super(textures, new ResourceLocation("moondrop", "hybrid"));
        this.mono = mono;
        this.fallback = fallback;
    }

    FontSet fallback() {
        return fallback;
    }

    private static boolean useMono(int codepoint) {
        return MonoFont.supports(codepoint);
    }

    @Override
    public GlyphInfo getGlyphInfo(int codepoint) {
        return useMono(codepoint) ? mono.getGlyphInfo(codepoint) : fallback.getGlyphInfo(codepoint);
    }

    @Override
    public BakedGlyph getGlyph(int codepoint) {
        return useMono(codepoint) ? mono.getGlyph(codepoint) : fallback.getGlyph(codepoint);
    }

    @Override
    public BakedGlyph getRandomGlyph(GlyphInfo info) {
        return fallback.getRandomGlyph(info);
    }

    @Override
    public BakedGlyph whiteGlyph() {
        return mono.whiteGlyph();
    }

    @Override
    public void reload(List<GlyphProvider> providers) {
        // 위임 전용
    }

    @Override
    public void close() {
        // 소유한 자원이 없다 (두 FontSet 은 각자의 주인이 닫는다)
    }
}
