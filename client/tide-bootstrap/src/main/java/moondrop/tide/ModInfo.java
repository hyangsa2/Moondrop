package moondrop.tide;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * 모드 설명 파일 {@code tide.mod.json}.
 *
 * <pre>
 * { "id": "moondrop", "name": "Moondrop", "version": "0.1.0", "mixins": ["moondrop.mixins.json"] }
 * </pre>
 */
final class ModInfo {
    static final String FILE = "tide.mod.json";

    final String id;
    final String name;
    final String version;
    final List<String> mixins;

    private ModInfo(String id, String name, String version, List<String> mixins) {
        this.id = id;
        this.name = name;
        this.version = version;
        this.mixins = mixins;
    }

    /** 클래스패스의 모든 jar에서 tide.mod.json 을 찾는다. */
    static List<ModInfo> discover(ClassLoader loader) throws IOException {
        List<ModInfo> mods = new ArrayList<>();
        Enumeration<URL> urls = loader.getResources(FILE);
        while (urls.hasMoreElements()) {
            URL url = urls.nextElement();
            try (Reader r = new InputStreamReader(url.openStream(), StandardCharsets.UTF_8)) {
                JsonObject o = new JsonParser().parse(r).getAsJsonObject();
                String id = o.get("id").getAsString();
                String name = o.has("name") ? o.get("name").getAsString() : id;
                String version = o.has("version") ? o.get("version").getAsString() : "?";
                List<String> mixins = new ArrayList<>();
                if (o.has("mixins")) {
                    JsonArray arr = o.getAsJsonArray("mixins");
                    for (JsonElement e : arr) {
                        mixins.add(e.getAsString());
                    }
                }
                mods.add(new ModInfo(id, name, version, Collections.unmodifiableList(mixins)));
            } catch (RuntimeException e) {
                throw new IOException("invalid " + FILE + " at " + url, e);
            }
        }
        return mods;
    }
}
