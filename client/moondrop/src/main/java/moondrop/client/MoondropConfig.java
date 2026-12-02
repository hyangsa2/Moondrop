package moondrop.client;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Properties;

/**
 * Moondrop 설정. 게임 폴더의 {@code config/moondrop.properties} 에 저장된다.
 * JVM 인자({@code -Dmoondrop.*})가 있으면 그 값이 우선한다(저장은 하지 않음, 비교 측정용).
 */
public final class MoondropConfig {
    private static final File FILE = new File("config", "moondrop.properties");

    public static boolean framePacer = true;
    public static boolean instantInventory = true;
    public static boolean fpsHud = true;
    public static boolean terminalTitle = true;
    public static boolean menuTheme = true;
    public static boolean settingsScreen = true;
    public static boolean bootScreen = true;

    static {
        load();
        applyJvmOverrides();
    }

    private MoondropConfig() {}

    private static void load() {
        if (!FILE.isFile()) {
            return;
        }
        Properties p = new Properties();
        try (InputStream in = new FileInputStream(FILE)) {
            p.load(in);
        } catch (IOException e) {
            System.out.println("[Moondrop] could not read " + FILE + ": " + e);
            return;
        }
        framePacer = bool(p, "framePacer", framePacer);
        instantInventory = bool(p, "instantInventory", instantInventory);
        fpsHud = bool(p, "fpsHud", fpsHud);
        terminalTitle = bool(p, "terminalTitle", terminalTitle);
        menuTheme = bool(p, "menuTheme", menuTheme);
        settingsScreen = bool(p, "settingsScreen", settingsScreen);
        bootScreen = bool(p, "bootScreen", bootScreen);
    }

    private static void applyJvmOverrides() {
        if ("vanilla".equals(System.getProperty("moondrop.pacer"))) {
            framePacer = false;
        }
        if (Boolean.getBoolean("moondrop.vanillaInventory")) {
            instantInventory = false;
        }
        if (Boolean.getBoolean("moondrop.vanillaTitle")) {
            terminalTitle = false;
        }
        if (Boolean.getBoolean("moondrop.vanillaTheme")) {
            menuTheme = false;
        }
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("framePacer", String.valueOf(framePacer));
        p.setProperty("instantInventory", String.valueOf(instantInventory));
        p.setProperty("fpsHud", String.valueOf(fpsHud));
        p.setProperty("terminalTitle", String.valueOf(terminalTitle));
        p.setProperty("menuTheme", String.valueOf(menuTheme));
        p.setProperty("settingsScreen", String.valueOf(settingsScreen));
        p.setProperty("bootScreen", String.valueOf(bootScreen));
        FILE.getParentFile().mkdirs();
        try (OutputStream out = new FileOutputStream(FILE)) {
            p.store(out, "Moondrop settings");
        } catch (IOException e) {
            System.out.println("[Moondrop] could not save " + FILE + ": " + e);
        }
    }

    private static boolean bool(Properties p, String key, boolean def) {
        String v = p.getProperty(key);
        return v == null ? def : Boolean.parseBoolean(v.trim());
    }
}
