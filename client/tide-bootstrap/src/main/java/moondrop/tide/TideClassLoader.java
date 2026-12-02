package moondrop.tide;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.security.CodeSigner;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * 게임 클래스를 직접 로드하면서 변환기를 적용하는 클래스로더.
 *
 * <p>위임 규칙:
 * <ul>
 *   <li>JDK 패키지: 부모(플랫폼) 먼저</li>
 *   <li>Tide 자신과 ASM: Tide를 띄운 앱 클래스로더 (같은 클래스가 두 벌 생기지 않도록)</li>
 *   <li>나머지(게임, 라이브러리): Tide가 직접 로드하고 변환</li>
 * </ul>
 *
 * <p>성능: 시작할 때 모든 jar를 한 번만 열고(서명 검증 없이) "클래스 경로 → jar" 색인을 만든다.
 * URLClassLoader 는 클래스마다 jar를 순서대로 뒤지지만(O(jar 수)), Tide는 해시 조회 한 번(O(1))이다.
 * 클래스마다 jar를 새로 열면 서명된 jar의 매니페스트를 매번 다시 해시해서 극도로 느려진다.
 */
public final class TideClassLoader extends URLClassLoader {
    static {
        ClassLoader.registerAsParallelCapable();
    }

    private static final String[] PLATFORM_PREFIXES = {
            "java.", "javax.", "sun.", "com.sun.", "jdk.", "org.xml.", "org.w3c.", "org.ietf."
    };
    /** 앱 클래스로더에 한 벌만 존재해야 하는 것들: Tide, ASM, Mixin 런타임(CallbackInfo 등). */
    private static final String[] TIDE_PREFIXES = {
            "moondrop.tide.", "org.objectweb.asm.", "org.spongepowered."
    };

    private final TransformerRegistry registry;
    private final ClassLoader tideLoader = TideClassLoader.class.getClassLoader();
    private final AtomicInteger loaded = new AtomicInteger();

    private final List<JarFile> jars = new ArrayList<>();
    private final List<CodeSource> sources = new ArrayList<>();
    /** "a/b/C.class" → jars 의 인덱스. 같은 클래스가 여러 jar에 있으면 클래스패스 앞쪽이 이긴다. */
    private final Map<String, Integer> classIndex = new HashMap<>(1 << 16);

    TideClassLoader(URL[] urls, ClassLoader parent, TransformerRegistry registry) throws IOException {
        super(urls, parent);
        this.registry = registry;
        for (URL url : urls) {
            File file;
            try {
                file = new File(url.toURI());
            } catch (URISyntaxException e) {
                continue;
            }
            if (!file.isFile()) {
                continue; // 폴더(개발 환경)는 URLClassLoader 경로로 처리
            }
            JarFile jar = new JarFile(file, false);
            int idx = jars.size();
            jars.add(jar);
            sources.add(new CodeSource(url, (CodeSigner[]) null));
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (name.endsWith(".class")) {
                    classIndex.putIfAbsent(name, idx);
                }
            }
        }
    }

    int loadedCount() {
        return loaded.get();
    }

    int indexedCount() {
        return classIndex.size();
    }

    /** 이미 이 로더가 정의한 클래스인지 (Mixin이 "대상이 너무 일찍 로드됐는지" 확인할 때 사용). */
    public boolean isClassLoaded(String name) {
        return findLoadedClass(name) != null;
    }

    /** 변환 전 원본 바이트. Mixin이 대상/믹스인 클래스를 분석할 때 사용. 없으면 null. */
    public byte[] getRawBytes(String name) throws IOException {
        String path = name.replace('.', '/').concat(".class");
        Integer idx = classIndex.get(path);
        if (idx != null) {
            JarFile jar = jars.get(idx);
            try (InputStream in = jar.getInputStream(jar.getJarEntry(path))) {
                return readAll(in);
            }
        }
        // 폴더 클래스패스 → JDK(부모) → 앱 클래스로더(Tide/Mixin 자신) 순서로 찾는다.
        // Mixin은 상속 구조 분석을 위해 java.lang.StringBuilder 같은 JDK 클래스도 읽는다.
        URL url = findResource(path);
        if (url == null) {
            url = getParent() != null ? getParent().getResource(path) : ClassLoader.getSystemResource(path);
        }
        if (url == null) {
            url = tideLoader.getResource(path);
        }
        if (url == null) {
            return null;
        }
        try (InputStream in = url.openStream()) {
            return readAll(in);
        }
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        synchronized (getClassLoadingLock(name)) {
            Class<?> c = findLoadedClass(name);
            if (c == null) {
                if (startsWithAny(name, TIDE_PREFIXES)) {
                    c = tideLoader.loadClass(name);
                } else if (startsWithAny(name, PLATFORM_PREFIXES)) {
                    try {
                        c = getParent().loadClass(name);
                    } catch (ClassNotFoundException e) {
                        c = findClass(name); // 라이브러리가 javax.* 를 직접 들고 있는 경우
                    }
                } else {
                    c = findClass(name);
                }
            }
            if (resolve) {
                resolveClass(c);
            }
            return c;
        }
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        String path = name.replace('.', '/').concat(".class");
        byte[] bytes;
        CodeSource source;
        try {
            Integer idx = classIndex.get(path);
            if (idx != null) {
                JarFile jar = jars.get(idx);
                try (InputStream in = jar.getInputStream(jar.getJarEntry(path))) {
                    bytes = readAll(in);
                }
                source = sources.get(idx);
            } else {
                URL url = findResource(path); // 폴더 클래스패스
                if (url == null) {
                    throw new ClassNotFoundException(name);
                }
                try (InputStream in = url.openStream()) {
                    bytes = readAll(in);
                }
                source = new CodeSource(url, (CodeSigner[]) null);
            }
        } catch (IOException e) {
            throw new ClassNotFoundException(name, e);
        }

        bytes = registry.transform(name, bytes);
        definePackageFor(name);
        loaded.incrementAndGet();
        return defineClass(name, bytes, 0, bytes.length, source);
    }

    private void definePackageFor(String className) {
        int dot = className.lastIndexOf('.');
        if (dot <= 0) {
            return;
        }
        String pkg = className.substring(0, dot);
        if (getPackage(pkg) == null) {
            try {
                definePackage(pkg, null, null, null, null, null, null, null);
            } catch (IllegalArgumentException ignored) {
                // 다른 스레드가 먼저 정의함
            }
        }
    }

    private static boolean startsWithAny(String s, String[] prefixes) {
        for (String p : prefixes) {
            if (s.startsWith(p)) {
                return true;
            }
        }
        return false;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(in.available(), 4096));
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }
}
