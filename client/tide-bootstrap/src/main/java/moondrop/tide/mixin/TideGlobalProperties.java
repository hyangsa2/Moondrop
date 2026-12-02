package moondrop.tide.mixin;

import java.util.HashMap;
import java.util.Map;

import org.spongepowered.asm.service.IGlobalPropertyService;
import org.spongepowered.asm.service.IPropertyKey;

/** Mixin이 전역 상태를 보관하는 저장소. */
public final class TideGlobalProperties implements IGlobalPropertyService {
    private final Map<String, Object> values = new HashMap<>();

    private static final class Key implements IPropertyKey {
        final String name;

        Key(String name) {
            this.name = name;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    @Override
    public IPropertyKey resolveKey(String name) {
        return new Key(name);
    }

    @Override
    @SuppressWarnings("unchecked")
    public synchronized <T> T getProperty(IPropertyKey key) {
        return (T) values.get(key.toString());
    }

    @Override
    public synchronized void setProperty(IPropertyKey key, Object value) {
        values.put(key.toString(), value);
    }

    @Override
    @SuppressWarnings("unchecked")
    public synchronized <T> T getProperty(IPropertyKey key, T defaultValue) {
        Object v = values.get(key.toString());
        return v != null ? (T) v : defaultValue;
    }

    @Override
    public synchronized String getPropertyString(IPropertyKey key, String defaultValue) {
        Object v = values.get(key.toString());
        return v != null ? v.toString() : defaultValue;
    }
}
