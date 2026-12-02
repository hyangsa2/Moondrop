package moondrop.tide.mixin;

import org.spongepowered.asm.service.IMixinServiceBootstrap;

public final class TideMixinBootstrap implements IMixinServiceBootstrap {
    @Override
    public String getName() {
        return "Tide";
    }

    @Override
    public String getServiceClassName() {
        return TideMixinService.class.getName();
    }

    @Override
    public void bootstrap() {
    }
}
