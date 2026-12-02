package moondrop.tide.remap;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.Type;
import org.objectweb.asm.commons.Remapper;

/**
 * 상속 구조를 고려하는 리매퍼.
 *
 * <p>바이트코드는 메서드를 "호출한 쪽에서 본 소유자"로 참조한다. 예를 들어 {@code Sub.foo()} 호출은
 * 실제로 {@code Super} 에 선언된 메서드일 수 있다. 그래서 소유자에서 못 찾으면
 * 부모 클래스와 인터페이스를 거슬러 올라가며 찾는다. 결과는 캐시한다.
 */
final class TideRemapper extends Remapper {
    private static final String MISS = new String("<miss>");

    private final Mappings mappings;
    /** 난독화 클래스 → {부모, 인터페이스...} */
    private final Map<String, String[]> parents;
    private final Map<String, String> memberCache = new HashMap<>(1 << 16);

    /** LambdaMetafactory 호출 처리 중이면 구현할 인터페이스 메서드의 디스크립터 */
    String indySamDesc;

    TideRemapper(Mappings mappings, Map<String, String[]> parents) {
        this.mappings = mappings;
        this.parents = parents;
    }

    @Override
    public String map(String internalName) {
        String named = mappings.classes.get(internalName);
        return named != null ? named : internalName;
    }

    @Override
    public String mapMethodName(String owner, String name, String descriptor) {
        if (name.startsWith("<") || owner.startsWith("[")) {
            return name;
        }
        String r = resolve(owner, name + descriptor, mappings.methods);
        return r != null ? r : name;
    }

    @Override
    public String mapFieldName(String owner, String name, String descriptor) {
        String r = resolve(owner, name + ":" + descriptor, mappings.fields);
        return r != null ? r : name;
    }

    @Override
    public String mapInvokeDynamicMethodName(String name, String descriptor) {
        if (indySamDesc == null) {
            return name;
        }
        // 람다가 구현하는 함수형 인터페이스 = invokedynamic 의 반환 타입
        String owner = Type.getReturnType(descriptor).getInternalName();
        return mapMethodName(owner, name, indySamDesc);
    }

    private String resolve(String owner, String member, Map<String, String> table) {
        String cacheKey = owner + "." + member;
        String cached = memberCache.get(cacheKey);
        if (cached != null) {
            return cached == MISS ? null : cached;
        }
        String result = null;
        Deque<String> queue = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        queue.add(owner);
        while (!queue.isEmpty()) {
            String cls = queue.poll();
            if (!seen.add(cls)) {
                continue;
            }
            String hit = table.get(cls + "." + member);
            if (hit != null) {
                result = hit;
                break;
            }
            String[] ps = parents.get(cls);
            if (ps != null) {
                for (String p : ps) {
                    if (p != null) {
                        queue.add(p);
                    }
                }
            }
        }
        memberCache.put(cacheKey, result != null ? result : MISS);
        return result;
    }
}
