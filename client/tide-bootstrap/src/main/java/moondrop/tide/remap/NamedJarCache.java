package moondrop.tide.remap;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 사용자 PC에서 원본 jar → 공식 이름 jar 변환을 한 번만 하고 캐시한다.
 * 캐시 키 = 원본 jar 해시 + 매핑 해시 + 리매퍼 버전. 하나라도 바뀌면 다시 만든다.
 */
public final class NamedJarCache {
    private NamedJarCache() {}

    public static Path ensure(Path gameJar, Path mappings, Path cacheDir) throws IOException {
        String key = sha1(gameJar).substring(0, 12) + "-" + sha1(mappings).substring(0, 12) + "-r" + JarRemapper.VERSION;
        Path out = cacheDir.resolve("minecraft-named-" + key + ".jar");
        if (Files.isRegularFile(out)) {
            return out;
        }
        Files.createDirectories(cacheDir);
        Path tmp = cacheDir.resolve(out.getFileName() + ".tmp");
        JarRemapper.remap(gameJar, mappings, tmp);
        Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
        return out;
    }

    static String sha1(Path file) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] buf = new byte[1 << 16];
            try (InputStream in = Files.newInputStream(file)) {
                int n;
                while ((n = in.read(buf)) != -1) {
                    md.update(buf, 0, n);
                }
            }
            StringBuilder sb = new StringBuilder(40);
            for (byte b : md.digest()) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
