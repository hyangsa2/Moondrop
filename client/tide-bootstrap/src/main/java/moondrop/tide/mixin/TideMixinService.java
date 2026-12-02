package moondrop.tide.mixin;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Collection;
import java.util.Collections;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.launch.platform.container.ContainerHandleVirtual;
import org.spongepowered.asm.launch.platform.container.IContainerHandle;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.mixin.transformer.IMixinTransformerFactory;
import org.spongepowered.asm.service.IClassBytecodeProvider;
import org.spongepowered.asm.service.IClassProvider;
import org.spongepowered.asm.service.IClassTracker;
import org.spongepowered.asm.service.IMixinAuditTrail;
import org.spongepowered.asm.service.ITransformer;
import org.spongepowered.asm.service.ITransformerProvider;
import org.spongepowered.asm.service.MixinServiceAbstract;

import moondrop.tide.Tide;

/**
 * Mixin 라이브러리가 Tide 환경에서 동작하도록 연결하는 서비스.
 * Mixin은 이 서비스를 통해 클래스 바이트를 읽고, 클래스 로드 여부를 묻는다.
 */
public final class TideMixinService extends MixinServiceAbstract
        implements IClassProvider, IClassBytecodeProvider, ITransformerProvider, IClassTracker {

    @Override
    public String getName() {
        return "Tide";
    }

    @Override
    public boolean isValid() {
        return true;
    }

    /** Mixin이 넘겨준 내부 팩토리로 변환기를 만든다. MixinBootstrap.init() 이후에 호출. */
    public IMixinTransformer createTransformer() {
        IMixinTransformerFactory factory = getInternal(IMixinTransformerFactory.class);
        if (factory == null) {
            throw new IllegalStateException("Mixin transformer factory was not offered");
        }
        return factory.createTransformer();
    }

    // --- IMixinService ---

    @Override
    public IClassProvider getClassProvider() {
        return this;
    }

    @Override
    public IClassBytecodeProvider getBytecodeProvider() {
        return this;
    }

    @Override
    public ITransformerProvider getTransformerProvider() {
        return this;
    }

    @Override
    public IClassTracker getClassTracker() {
        return this;
    }

    @Override
    public IMixinAuditTrail getAuditTrail() {
        return null;
    }

    @Override
    public Collection<String> getPlatformAgents() {
        return Collections.singletonList("org.spongepowered.asm.launch.platform.MixinPlatformAgentDefault");
    }

    @Override
    public IContainerHandle getPrimaryContainer() {
        return new ContainerHandleVirtual("tide");
    }

    @Override
    public InputStream getResourceAsStream(String name) {
        return Tide.loader().getResourceAsStream(name);
    }

    // --- IClassProvider ---

    @Override
    @Deprecated
    public URL[] getClassPath() {
        return new URL[0];
    }

    @Override
    public Class<?> findClass(String name) throws ClassNotFoundException {
        return Tide.loader().loadClass(name);
    }

    @Override
    public Class<?> findClass(String name, boolean initialize) throws ClassNotFoundException {
        return Class.forName(name, initialize, Tide.loader());
    }

    @Override
    public Class<?> findAgentClass(String name, boolean initialize) throws ClassNotFoundException {
        return Class.forName(name, initialize, TideMixinService.class.getClassLoader());
    }

    // --- IClassBytecodeProvider ---

    @Override
    public ClassNode getClassNode(String name) throws ClassNotFoundException, IOException {
        return getClassNode(name, true);
    }

    @Override
    public ClassNode getClassNode(String name, boolean runTransformers) throws ClassNotFoundException, IOException {
        byte[] bytes = Tide.loader().getRawBytes(name.replace('/', '.'));
        if (bytes == null) {
            throw new ClassNotFoundException(name);
        }
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
        return node;
    }

    // --- ITransformerProvider (Tide는 LaunchWrapper식 외부 변환기를 쓰지 않는다) ---

    @Override
    public Collection<ITransformer> getTransformers() {
        return Collections.emptyList();
    }

    @Override
    public Collection<ITransformer> getDelegatedTransformers() {
        return Collections.emptyList();
    }

    @Override
    public void addTransformerExclusion(String name) {
    }

    // --- IClassTracker ---

    @Override
    public void registerInvalidClass(String className) {
    }

    @Override
    public boolean isClassLoaded(String className) {
        return Tide.loader().isClassLoaded(className.replace('/', '.'));
    }

    @Override
    public String getClassRestrictions(String className) {
        return "";
    }
}
