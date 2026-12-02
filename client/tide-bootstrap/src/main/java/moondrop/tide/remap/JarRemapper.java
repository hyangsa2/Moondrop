package moondrop.tide.remap;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.MethodRemapper;

/**
 * 난독화된 마인크래프트 jar를 Mojang 공식 이름으로 바꾼 jar를 만든다.
 *
 * <p>개발(Gradle, 컴파일용)과 실행(Tide, 사용자 PC) 양쪽에서 같은 코드를 쓴다.
 * 그래서 개발 중에 보는 이름과 실행 중인 게임의 이름이 항상 일치하고, Mixin에 refmap이 필요 없다.
 */
public final class JarRemapper {
    /** 리매핑 로직이 바뀌면 올린다. 사용자 PC의 캐시가 무효화된다. */
    public static final int VERSION = 1;

    private JarRemapper() {}

    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            System.err.println("usage: JarRemapper <obfuscated.jar> <mappings.txt> <out.jar>");
            System.exit(2);
        }
        long start = System.nanoTime();
        int n = remap(Paths.get(args[0]), Paths.get(args[1]), Paths.get(args[2]));
        System.out.printf("remapped %d classes in %.0fms -> %s%n", n, (System.nanoTime() - start) / 1e6, args[2]);
    }

    /** @return 변환한 클래스 수 */
    public static int remap(Path input, Path mappingsFile, Path output) throws IOException {
        Mappings mappings = Mappings.load(mappingsFile);

        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipFile zip = new ZipFile(input.toFile())) {
            Enumeration<? extends ZipEntry> e = zip.entries();
            while (e.hasMoreElements()) {
                ZipEntry entry = e.nextElement();
                if (entry.isDirectory()) {
                    continue;
                }
                try (InputStream in = zip.getInputStream(entry)) {
                    entries.put(entry.getName(), readAll(in));
                }
            }
        }

        // 1단계: 상속 구조
        Map<String, String[]> parents = new HashMap<>(1 << 14);
        for (Map.Entry<String, byte[]> e : entries.entrySet()) {
            if (e.getKey().endsWith(".class")) {
                ClassReader cr = new ClassReader(e.getValue());
                String[] ifaces = cr.getInterfaces();
                String[] ps = new String[ifaces.length + 1];
                ps[0] = cr.getSuperName();
                System.arraycopy(ifaces, 0, ps, 1, ifaces.length);
                parents.put(cr.getClassName(), ps);
            }
        }

        // 2단계: 이름 변환 후 기록
        TideRemapper remapper = new TideRemapper(mappings, parents);
        int classes = 0;
        Files.createDirectories(output.toAbsolutePath().getParent());
        try (OutputStream fos = Files.newOutputStream(output);
             ZipOutputStream out = new ZipOutputStream(fos)) {
            // 원본 매니페스트에는 서명 다이제스트가 들어 있어서, 내용이 바뀐 jar에는 맞지 않는다.
            out.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
            out.write("Manifest-Version: 1.0\r\nTide-Remapped: mojang\r\n\r\n".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();

            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                String name = e.getKey();
                if (isSignatureOrManifest(name)) {
                    continue;
                }
                byte[] data = e.getValue();
                if (name.endsWith(".class")) {
                    ClassReader cr = new ClassReader(data);
                    ClassWriter cw = new ClassWriter(0);
                    cr.accept(new LambdaAwareClassRemapper(cw, remapper), 0);
                    name = remapper.map(cr.getClassName()) + ".class";
                    data = cw.toByteArray();
                    classes++;
                }
                out.putNextEntry(new ZipEntry(name));
                out.write(data);
                out.closeEntry();
            }
        }
        return classes;
    }

    private static boolean isSignatureOrManifest(String name) {
        if (!name.startsWith("META-INF/")) {
            return false;
        }
        String upper = name.toUpperCase();
        return upper.equals("META-INF/MANIFEST.MF")
                || upper.endsWith(".SF") || upper.endsWith(".RSA") || upper.endsWith(".DSA") || upper.endsWith(".EC");
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    /** 람다(invokedynamic)의 인터페이스 메서드 이름까지 바꾸는 ClassRemapper. */
    private static final class LambdaAwareClassRemapper extends ClassRemapper {
        private final TideRemapper tide;

        LambdaAwareClassRemapper(ClassVisitor cv, TideRemapper remapper) {
            super(cv, remapper);
            this.tide = remapper;
        }

        @Override
        protected MethodVisitor createMethodRemapper(MethodVisitor mv) {
            return new MethodRemapper(Opcodes.ASM9, mv, tide) {
                @Override
                public void visitInvokeDynamicInsn(String name, String desc, Handle bsm, Object... args) {
                    if ("java/lang/invoke/LambdaMetafactory".equals(bsm.getOwner())
                            && args.length > 0 && args[0] instanceof Type) {
                        tide.indySamDesc = ((Type) args[0]).getDescriptor();
                    }
                    try {
                        super.visitInvokeDynamicInsn(name, desc, bsm, args);
                    } finally {
                        tide.indySamDesc = null;
                    }
                }
            };
        }
    }
}
