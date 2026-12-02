package moondrop.tide;

import java.io.File;
import java.lang.reflect.Method;
import java.net.URL;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.service.MixinService;

import moondrop.tide.mixin.MixinTransformerAdapter;
import moondrop.tide.mixin.TideMixinService;
import moondrop.tide.remap.NamedJarCache;

/**
 * Tide 진입점. 런처가 바닐라 메인 클래스 대신 이 클래스를 실행한다.
 *
 * <ol>
 *   <li>난독화된 게임 jar를 Mojang 공식 이름 jar로 바꾼다 (최초 1회, 이후 캐시).</li>
 *   <li>클래스패스를 {@link TideClassLoader} 로 다시 연다 (Tide 자신의 jar는 제외).</li>
 *   <li>모드({@code tide.mod.json})를 찾고 Mixin을 초기화한다.</li>
 *   <li>그 클래스로더로 바닐라 메인 클래스를 실행한다.</li>
 * </ol>
 *
 * <p>런처가 넘겨주는 시스템 속성:
 * {@code tide.main}, {@code tide.gameJar}, {@code tide.mappings}, {@code tide.cache}
 */
public final class Bootstrap {
    public static final String VERSION = "0.2.0";

    private Bootstrap() {}

    public static void main(String[] args) throws Throwable {
        long start = System.nanoTime();
        String mainClass = System.getProperty("tide.main", "net.minecraft.client.main.Main");
        String gameJar = System.getProperty("tide.gameJar");
        String mappings = System.getProperty("tide.mappings");
        String cache = System.getProperty("tide.cache");

        // 1. 공식 이름 jar 준비
        File namedJar = null;
        if (gameJar != null && mappings != null && cache != null) {
            long t = System.nanoTime();
            Path named = NamedJarCache.ensure(Paths.get(gameJar), Paths.get(mappings), Paths.get(cache));
            namedJar = named.toFile();
            Log.info("named game jar ready in %.0fms: %s", (System.nanoTime() - t) / 1e6, named.getFileName());
        } else {
            Log.error("tide.gameJar / tide.mappings / tide.cache not set; running obfuscated (mixins by name will fail)");
        }

        // 2. 클래스패스 재구성
        File self = new File(Bootstrap.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getCanonicalFile();
        File obfJar = gameJar != null ? new File(gameJar).getCanonicalFile() : null;
        List<URL> urls = new ArrayList<>();
        for (String entry : System.getProperty("java.class.path").split(File.pathSeparator)) {
            if (entry.isEmpty()) {
                continue;
            }
            File f = new File(entry).getCanonicalFile();
            if (f.equals(self)) {
                continue; // Tide/ASM/Mixin 은 앱 클래스로더에만 존재해야 한다
            }
            if (namedJar != null && f.equals(obfJar)) {
                f = namedJar;
            }
            urls.add(f.toURI().toURL());
        }

        TransformerRegistry registry = new TransformerRegistry();
        // 부모는 플랫폼(확장) 클래스로더: JDK 클래스만 위임하고 게임 클래스는 Tide가 직접 연다.
        ClassLoader platform = ClassLoader.getSystemClassLoader().getParent();
        TideClassLoader loader = new TideClassLoader(urls.toArray(new URL[0]), platform, registry);
        Tide.setLoader(loader);
        Thread.currentThread().setContextClassLoader(loader);

        // 3. 모드와 Mixin
        List<ModInfo> mods = ModInfo.discover(loader);
        long t = System.nanoTime();
        MixinBootstrap.init();
        int configs = 0;
        for (ModInfo mod : mods) {
            for (String cfg : mod.mixins) {
                Mixins.addConfiguration(cfg);
                configs++;
            }
            Log.info("mod: %s %s (%d mixin configs)", mod.id, mod.version, mod.mixins.size());
        }
        gotoPhase(MixinEnvironment.Phase.INIT);
        gotoPhase(MixinEnvironment.Phase.DEFAULT);
        TideMixinService service = (TideMixinService) MixinService.getService();
        registry.register(new MixinTransformerAdapter(service.createTransformer()));
        Log.info("mixin %s ready in %.0fms (%d configs)", MixinBootstrap.VERSION, (System.nanoTime() - t) / 1e6, configs);

        Log.info("Tide %s | Java %s | %d classpath entries, %d classes indexed | %d mods",
                VERSION, System.getProperty("java.version"), urls.size(), loader.indexedCount(), mods.size());

        // 4. 바닐라 실행
        Class<?> main = Class.forName(mainClass, false, loader);
        Method entry = main.getMethod("main", String[].class);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> Log.info(
                "shutdown | %d classes loaded, %d transformed, %.1fms spent transforming",
                loader.loadedCount(), registry.transformedCount(), registry.transformNanos() / 1e6)));

        Log.info("bootstrap done in %.0fms -> %s", (System.nanoTime() - start) / 1e6, mainClass);
        entry.invoke(null, (Object) args);
    }

    /** MixinEnvironment.gotoPhase 는 패키지 전용이라 리플렉션으로 호출한다 (다른 독립 로더들과 같은 방식). */
    private static void gotoPhase(MixinEnvironment.Phase phase) throws Exception {
        Method m = MixinEnvironment.class.getDeclaredMethod("gotoPhase", MixinEnvironment.Phase.class);
        m.setAccessible(true);
        m.invoke(null, phase);
    }
}
