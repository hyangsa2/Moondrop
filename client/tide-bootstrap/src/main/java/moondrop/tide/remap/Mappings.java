package moondrop.tide.remap;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mojang 공식 매핑(ProGuard 형식) 파서.
 *
 * <pre>
 * net.minecraft.client.Minecraft -> dlx:
 *     net.minecraft.client.gui.Font font -> g
 *     585:606:java.lang.String createTitle() -> aD
 * </pre>
 *
 * 난독화 이름은 심하게 겹친다(같은 클래스에 {@code a} 라는 메서드가 수십 개).
 * 그래서 멤버는 반드시 "난독화 소유자 + 난독화 이름 + 난독화 디스크립터"로 식별한다.
 */
public final class Mappings {
    /** 난독화 내부 이름 → 원래 내부 이름 (예: dlx → net/minecraft/client/Minecraft) */
    final Map<String, String> classes = new HashMap<>(1 << 14);
    /** "owner.name(desc)" (전부 난독화 기준) → 원래 메서드 이름 */
    final Map<String, String> methods = new HashMap<>(1 << 17);
    /** "owner.name:desc" (전부 난독화 기준) → 원래 필드 이름 */
    final Map<String, String> fields = new HashMap<>(1 << 16);

    private static final Pattern METHOD = Pattern.compile(
            "^(?:\\d+:\\d+:)?(\\S+) (\\S+)\\((.*)\\)(?::\\d+(?::\\d+)?)? -> (\\S+)$");
    private static final Pattern FIELD = Pattern.compile("^(\\S+) (\\S+) -> (\\S+)$");

    private Mappings() {}

    public int classCount() {
        return classes.size();
    }

    public static Mappings load(Path proguardFile) throws IOException {
        // 1단계: 클래스 이름 표를 먼저 만든다 (멤버 디스크립터 변환에 필요).
        Map<String, String> namedToObf = new HashMap<>(1 << 14);
        List<String[]> members = new ArrayList<>(1 << 17); // {obfOwner, line}
        Mappings m = new Mappings();

        try (BufferedReader in = Files.newBufferedReader(proguardFile, StandardCharsets.UTF_8)) {
            String line;
            String obfOwner = null;
            while ((line = in.readLine()) != null) {
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                if (!line.startsWith(" ")) {
                    // "named -> obf:"
                    int arrow = line.indexOf(" -> ");
                    String named = line.substring(0, arrow).replace('.', '/');
                    String obf = line.substring(arrow + 4, line.length() - 1).replace('.', '/');
                    m.classes.put(obf, named);
                    namedToObf.put(named, obf);
                    obfOwner = obf;
                } else if (obfOwner != null) {
                    members.add(new String[]{obfOwner, line.trim()});
                }
            }
        }

        // 2단계: 멤버의 타입을 난독화 디스크립터로 바꿔서 키를 만든다.
        for (String[] entry : members) {
            String owner = entry[0];
            String line = entry[1];
            Matcher mm = METHOD.matcher(line);
            if (mm.matches()) {
                String named = mm.group(2);
                if (named.startsWith("<")) {
                    continue; // 생성자/정적 초기화는 이름이 바뀌지 않는다
                }
                StringBuilder desc = new StringBuilder("(");
                String params = mm.group(3);
                if (!params.isEmpty()) {
                    for (String p : params.split(",")) {
                        desc.append(toDescriptor(p, namedToObf));
                    }
                }
                desc.append(')').append(toDescriptor(mm.group(1), namedToObf));
                m.methods.put(owner + "." + mm.group(4) + desc, named);
                continue;
            }
            Matcher fm = FIELD.matcher(line);
            if (fm.matches()) {
                m.fields.put(owner + "." + fm.group(3) + ":" + toDescriptor(fm.group(1), namedToObf), fm.group(2));
            }
        }
        return m;
    }

    /** "net.minecraft.Foo[]" 같은 자바 타입 표기 → 난독화 디스크립터 "[Ldlx;" */
    static String toDescriptor(String javaType, Map<String, String> namedToObf) {
        String t = javaType;
        int dims = 0;
        while (t.endsWith("[]")) {
            dims++;
            t = t.substring(0, t.length() - 2);
        }
        String base;
        switch (t) {
            case "void": base = "V"; break;
            case "boolean": base = "Z"; break;
            case "byte": base = "B"; break;
            case "char": base = "C"; break;
            case "short": base = "S"; break;
            case "int": base = "I"; break;
            case "long": base = "J"; break;
            case "float": base = "F"; break;
            case "double": base = "D"; break;
            default: {
                String internal = t.replace('.', '/');
                String obf = namedToObf.get(internal);
                base = "L" + (obf != null ? obf : internal) + ";";
            }
        }
        StringBuilder sb = new StringBuilder(dims + base.length());
        for (int i = 0; i < dims; i++) {
            sb.append('[');
        }
        return sb.append(base).toString();
    }
}
