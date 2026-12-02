package moondrop.client.gui.theme;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** 실행 중에 만드는 작은 텍스처들. */
public final class Textures {
    private static final ResourceLocation WHITE = new ResourceLocation("moondrop", "white");
    private static boolean whiteReady;

    private Textures() {}

    /** 1x1 흰색. 정점 색만으로 칠하고 싶은 텍스처 그리기 경로에 쓴다. */
    public static ResourceLocation white() {
        if (!whiteReady) {
            NativeImage img = new NativeImage(1, 1, false);
            img.setPixelRGBA(0, 0, 0xFFFFFFFF);
            Minecraft.getInstance().getTextureManager().register(WHITE, new DynamicTexture(img));
            whiteReady = true;
        }
        return WHITE;
    }
}
