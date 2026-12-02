package moondrop.client.gui.theme;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.math.Matrix4f;
import net.minecraft.client.gui.Font;
import org.lwjgl.opengl.GL11;

/** 그리기 도우미. 좌표는 GUI 단위(실수 허용). */
public final class Draw {
    /**
     * 일괄 그리기 중이면 사각형을 바로 그리지 않고 버퍼에 모았다가 {@link #endBatch()} 에서 한 번에 그린다.
     * 별 110개 + 그림자 수십 겹을 사각형마다 따로 그리면 프레임당 그리기 호출이 수백 번이 된다.
     * 주의: 일괄 그리기 중에는 글자를 그리지 않는다(그리는 순서가 섞인다).
     */
    private static boolean batching;

    private Draw() {}

    public static void beginBatch() {
        if (batching) {
            return;
        }
        batching = true;
        RenderSystem.disableTexture();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.shadeModel(GL11.GL_SMOOTH);
        Tesselator.getInstance().getBuilder().begin(GL11.GL_QUADS, DefaultVertexFormat.POSITION_COLOR);
    }

    public static void endBatch() {
        if (!batching) {
            return;
        }
        batching = false;
        Tesselator.getInstance().end();
        RenderSystem.shadeModel(GL11.GL_FLAT);
        RenderSystem.disableBlend();
        RenderSystem.enableTexture();
    }

    public static void rect(PoseStack pose, float x1, float y1, float x2, float y2, int argb) {
        if ((argb >>> 24) == 0) {
            return;
        }
        gradient(pose, x1, y1, x2, y2, argb, argb);
    }

    /** 모서리 1단위를 깎은 사각형 (작은 둥근 모서리 느낌). */
    public static void roundRect(PoseStack pose, float x1, float y1, float x2, float y2, int argb) {
        rect(pose, x1 + 1, y1, x2 - 1, y2, argb);
        rect(pose, x1, y1 + 1, x1 + 1, y2 - 1, argb);
        rect(pose, x2 - 1, y1 + 1, x2, y2 - 1, argb);
    }

    /** 1단위 두께 테두리 (모서리 깎음). */
    public static void outline(PoseStack pose, float x1, float y1, float x2, float y2, int argb) {
        rect(pose, x1 + 1, y1, x2 - 1, y1 + 1, argb);
        rect(pose, x1 + 1, y2 - 1, x2 - 1, y2, argb);
        rect(pose, x1, y1 + 1, x1 + 1, y2 - 1, argb);
        rect(pose, x2 - 1, y1 + 1, x2, y2 - 1, argb);
    }

    /** 부드러운 그림자: 바깥으로 갈수록 옅어지는 사각형을 겹친다 (한 번의 그리기 호출로). */
    public static void shadow(PoseStack pose, float x1, float y1, float x2, float y2, int radius, float strength) {
        boolean own = !batching;
        if (own) {
            beginBatch();
        }
        for (int i = radius; i >= 1; i--) {
            float t = 1f - (float) i / (radius + 1);
            int a = Math.round(255 * strength * t * t / radius);
            if (a > 0) {
                roundRect(pose, x1 - i, y1 - i + 2, x2 + i, y2 + i + 2, a << 24);
            }
        }
        if (own) {
            endBatch();
        }
    }

    /** 세로 그라디언트. */
    public static void gradient(PoseStack pose, float x1, float y1, float x2, float y2, int top, int bottom) {
        Matrix4f m = pose.last().pose();
        if (batching) {
            BufferBuilder b = Tesselator.getInstance().getBuilder();
            b.vertex(m, x2, y1, 0).color((top >> 16) & 255, (top >> 8) & 255, top & 255, top >>> 24).endVertex();
            b.vertex(m, x1, y1, 0).color((top >> 16) & 255, (top >> 8) & 255, top & 255, top >>> 24).endVertex();
            b.vertex(m, x1, y2, 0).color((bottom >> 16) & 255, (bottom >> 8) & 255, bottom & 255, bottom >>> 24).endVertex();
            b.vertex(m, x2, y2, 0).color((bottom >> 16) & 255, (bottom >> 8) & 255, bottom & 255, bottom >>> 24).endVertex();
            return;
        }
        RenderSystem.disableTexture();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.shadeModel(GL11.GL_SMOOTH);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(GL11.GL_QUADS, DefaultVertexFormat.POSITION_COLOR);
        b.vertex(m, x2, y1, 0).color((top >> 16) & 255, (top >> 8) & 255, top & 255, top >>> 24).endVertex();
        b.vertex(m, x1, y1, 0).color((top >> 16) & 255, (top >> 8) & 255, top & 255, top >>> 24).endVertex();
        b.vertex(m, x1, y2, 0).color((bottom >> 16) & 255, (bottom >> 8) & 255, bottom & 255, bottom >>> 24).endVertex();
        b.vertex(m, x2, y2, 0).color((bottom >> 16) & 255, (bottom >> 8) & 255, bottom & 255, bottom >>> 24).endVertex();
        Tesselator.getInstance().end();
        RenderSystem.shadeModel(GL11.GL_FLAT);
        RenderSystem.disableBlend();
        RenderSystem.enableTexture();
    }

    /** 글자. 알파가 너무 낮으면 그리지 않는다 (Font 는 알파 0~3을 불투명으로 바꾸기 때문). */
    public static float text(PoseStack pose, Font font, String s, float x, float y, int argb) {
        if ((argb >>> 24) >= 4) {
            font.draw(pose, s, x, y, argb);
        }
        return x + font.width(s);
    }

    /** 폭에 맞게 자르고 말줄임표를 붙인다 (이진 탐색). */
    public static String fit(Font font, String s, float maxW) {
        if (s == null || font.width(s) <= maxW) {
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
        return lo <= 0 ? "" : s.substring(0, lo) + ell;
    }

    public static void textRight(PoseStack pose, Font font, String s, float right, float y, int argb) {
        text(pose, font, s, right - font.width(s), y, argb);
    }

    public static void textCenter(PoseStack pose, Font font, String s, float cx, float y, int argb) {
        text(pose, font, s, cx - font.width(s) / 2f, y, argb);
    }

    /** 키캡: [enter] 같은 작은 상자 + 글자. 오른쪽 끝 x를 돌려준다. */
    public static float keycap(PoseStack pose, Font font, String key, float x, float y, int textColor, int border) {
        float w = font.width(key) + 8;
        roundRect(pose, x, y - 2, x + w, y + 10, 0x40111823);
        outline(pose, x, y - 2, x + w, y + 10, border);
        text(pose, font, key, x + 4, y, textColor);
        return x + w;
    }

    public static double ease(double t) {
        t = Math.max(0, Math.min(1, t));
        return 1 - Math.pow(1 - t, 3); // easeOutCubic
    }
}
