package moondrop.client.gui.theme;

import java.util.Random;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * 메뉴 배경: 밤하늘 그라디언트 + 반짝이는 별 + 초승달 + 천천히 떨어지는 빛방울(moondrop).
 * 별과 빛방울은 화면 픽셀 단위(1px)로 그려서 GUI 배율과 관계없이 섬세하다.
 * 달은 실행 중에 절차적으로 생성한 텍스처(안티앨리어싱 + 광채)다.
 */
public final class Backdrop {
    private static final ResourceLocation MOON = new ResourceLocation("moondrop", "backdrop/moon");
    private static final int MOON_TEX = 256;

    private static final int STARS = 110;
    private static final float[] starX = new float[STARS];
    private static final float[] starY = new float[STARS];
    private static final float[] starPhase = new float[STARS];
    private static final float[] starSpeed = new float[STARS];
    private static final float[] starBright = new float[STARS];
    private static final boolean[] starBig = new boolean[STARS];

    private static final int DROPS = 14;
    private static final float[] dropX = new float[DROPS];
    private static final float[] dropPhase = new float[DROPS];
    private static final float[] dropSpeed = new float[DROPS];
    private static final float[] dropLen = new float[DROPS];

    private static boolean moonReady;

    static {
        Random r = new Random(0x6D6F6F6EL); // "moon"
        for (int i = 0; i < STARS; i++) {
            starX[i] = r.nextFloat();
            starY[i] = (float) Math.pow(r.nextFloat(), 1.35); // 위쪽에 조금 더 많이
            starPhase[i] = r.nextFloat() * 6.2832F;
            starSpeed[i] = 0.6F + r.nextFloat() * 1.8F;
            starBright[i] = 0.25F + r.nextFloat() * 0.6F;
            starBig[i] = r.nextFloat() < 0.12F;
        }
        for (int i = 0; i < DROPS; i++) {
            dropX[i] = 0.04F + r.nextFloat() * 0.92F;
            dropPhase[i] = r.nextFloat();
            dropSpeed[i] = 0.035F + r.nextFloat() * 0.05F;
            dropLen[i] = 28 + r.nextFloat() * 70;
        }
    }

    private Backdrop() {}

    /** @param w,h GUI 단위 화면 크기 */
    public static void render(PoseStack pose, int w, int h, boolean withMoon) {
        Draw.gradient(pose, 0, 0, w, h, Theme.BG_TOP, Theme.BG_BOTTOM);

        double t = System.nanoTime() / 1e9;
        double gs = Minecraft.getInstance().getWindow().getGuiScale();
        float pw = (float) (w * gs);
        float ph = (float) (h * gs);

        // 화면 픽셀 단위로 그리기 (별·빛방울 전부 한 번의 그리기 호출)
        pose.pushPose();
        pose.scale((float) (1 / gs), (float) (1 / gs), 1);
        Draw.beginBatch();

        for (int i = 0; i < STARS; i++) {
            float twinkle = 0.55F + 0.45F * (float) Math.sin(t * starSpeed[i] + starPhase[i]);
            int a = Math.round(255 * starBright[i] * twinkle);
            float x = Math.round(starX[i] * pw);
            float y = Math.round(starY[i] * ph);
            int s = starBig[i] ? 2 : 1;
            Draw.rect(pose, x, y, x + s, y + s, (a << 24) | 0xE8E8E8);
        }

        for (int i = 0; i < DROPS; i++) {
            double p = (t * dropSpeed[i] + dropPhase[i]) % 1.0;
            float y = (float) ((p * 1.3 - 0.15) * ph);
            float x = Math.round(dropX[i] * pw);
            float len = dropLen[i] * (float) gs * 0.5F;
            Draw.gradient(pose, x, y - len, x + 1, y, 0x00FFFFFF, 0x38FFFFFF);
            Draw.rect(pose, x, y, x + 1, y + 1, 0x90FFFFFF);
        }
        Draw.endBatch();
        pose.popPose();

        if (withMoon) {
            drawMoon(pose, w, h);
        }
    }

    private static void drawMoon(PoseStack pose, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        if (!moonReady) {
            DynamicTexture tex = new DynamicTexture(generateMoon());
            mc.getTextureManager().register(MOON, tex);
            tex.bind();
            tex.setFilter(true, false); // 확대/축소 시 부드럽게
            moonReady = true;
        }
        int size = (int) (Math.min(w, h) * 0.78);
        int x = w - size + size / 6;
        int y = -size / 5;
        mc.getTextureManager().bind(MOON);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.color4f(1, 1, 1, 1);
        GuiComponent.blit(pose, x, y, size, size, 0, 0, MOON_TEX, MOON_TEX, MOON_TEX, MOON_TEX);
        RenderSystem.disableBlend();
    }

    /** 초승달 + 광채. 거리 함수 기반으로 가장자리를 안티앨리어싱한다. */
    private static NativeImage generateMoon() {
        NativeImage img = new NativeImage(MOON_TEX, MOON_TEX, true);
        double R = 0.30;              // 달 반지름 (텍스처 반폭 기준)
        double cutX = 0.11, cutY = -0.07, cutR = 0.27; // 잘라낼 원
        double px = 1.0 / (MOON_TEX / 2.0); // 픽셀 하나의 크기
        for (int j = 0; j < MOON_TEX; j++) {
            for (int i = 0; i < MOON_TEX; i++) {
                double u = (i + 0.5) / (MOON_TEX / 2.0) - 1;
                double v = (j + 0.5) / (MOON_TEX / 2.0) - 1;
                double d = Math.sqrt(u * u + v * v);
                double dc = Math.sqrt((u - cutX) * (u - cutX) + (v - cutY) * (v - cutY));
                double inMoon = smooth(R + px, R - px, d);
                double inCut = smooth(cutR + px, cutR - px, dc);
                double moon = inMoon * (1 - inCut);

                // 광채: 달 바깥으로 지수 감쇠. 잘린(어두운) 부분은 거의 비춰지지 않게.
                double glow = d > R ? Math.exp(-(d - R) * 10.0) * 0.20 : 0.20;
                glow *= (1 - 0.85 * inCut);
                glow *= smooth(1.0, 0.85, d); // 텍스처 가장자리에서 0

                // 달 표면: 가장자리 쪽 살짝 어둡게 (림 셰이딩), 무채색
                double shade = 0.84 + 0.16 * (1 - Math.min(1, d / R));
                double mr = 0.93 * shade, mg = 0.93 * shade, mb = 0.93 * shade;
                double gr = 0.85, gg = 0.85, gb = 0.85; // 광채 색 (회색)

                double a = moon + glow * (1 - moon);
                double r = a > 0 ? (mr * moon + gr * glow * (1 - moon)) / a : 0;
                double g = a > 0 ? (mg * moon + gg * glow * (1 - moon)) / a : 0;
                double b = a > 0 ? (mb * moon + gb * glow * (1 - moon)) / a : 0;
                int ai = clamp(a * 0.92);
                img.setPixelRGBA(i, j, (ai << 24) | (clamp(b) << 16) | (clamp(g) << 8) | clamp(r)); // ABGR
            }
        }
        return img;
    }

    /** edge0 에서 0, edge1 에서 1 (edge0 > edge1 이면 반대 방향) */
    private static double smooth(double edge0, double edge1, double x) {
        double t = Math.max(0, Math.min(1, (x - edge0) / (edge1 - edge0)));
        return t * t * (3 - 2 * t);
    }

    private static int clamp(double v) {
        return Math.max(0, Math.min(255, (int) Math.round(v * 255)));
    }
}
