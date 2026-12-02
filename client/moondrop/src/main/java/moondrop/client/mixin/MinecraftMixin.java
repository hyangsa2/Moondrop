package moondrop.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.OptionsScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import moondrop.client.Moondrop;
import moondrop.client.MoondropConfig;
import moondrop.client.gui.MoondropSettingsScreen;
import moondrop.client.gui.desktop.Desktop;
import moondrop.client.input.InputLatency;
import moondrop.client.perf.FrameStats;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {

    /** 창 제목: "Moondrop 0.1.0 | Minecraft* 1.16.1" */
    @Inject(method = "createTitle", at = @At("RETURN"), cancellable = true)
    private void moondrop$createTitle(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(Moondrop.NAME + " " + Moondrop.VERSION + " | " + cir.getReturnValue());
    }

    /** runTick 은 렌더 루프에서 프레임마다 한 번 호출된다. 이번 프레임의 틱/렌더보다 먼저 실행된다. */
    @Inject(method = "runTick", at = @At("HEAD"))
    private void moondrop$onFrame(boolean renderLevel, CallbackInfo ci) {
        FrameStats.onFrame();
        moondrop$instantInventory();
    }

    /**
     * 인벤토리 즉시 열기. 바닐라 handleKeybinds 의 인벤토리 처리와 같은 조건을 프레임마다 확인한다.
     * <ul>
     *   <li>바닐라 조건: overlay 없음, 열린 화면 없음 (틱의 handleKeybinds 호출 조건)</li>
     *   <li>서버가 관리하는 인벤토리(말 탑승 등)는 열 때 패킷을 보내므로 건드리지 않고 바닐라 틱에 맡긴다.</li>
     *   <li>같은 틱에 여러 번 눌린 경우 바닐라는 while 루프로 전부 소비하므로 똑같이 전부 소비한다.</li>
     * </ul>
     */
    private void moondrop$instantInventory() {
        if (!InputLatency.instantInventory()) {
            return;
        }
        Minecraft self = (Minecraft) (Object) this;
        if (self.overlay != null || self.screen != null || self.player == null || self.gameMode == null) {
            return;
        }
        if (self.gameMode.isServerControlledInventory()) {
            return;
        }
        if (self.options.keyInventory.consumeClick()) {
            while (self.options.keyInventory.consumeClick()) {
                // 남은 클릭도 바닐라처럼 소비
            }
            self.getTutorial().onOpenInventory();
            self.setScreen(new InventoryScreen(self.player));
        }
    }

    /**
     * 바닐라 타이틀 화면을 터미널 스타일 화면으로 바꾼다. 경로가 두 가지다.
     * <ol>
     *   <li>호출자가 {@code new TitleScreen()} 을 넘기는 경우 (게임 시작, 접속 종료 등): 인자 단계에서 교체</li>
     *   <li>{@code setScreen(null)} 인데 월드가 없는 경우: setScreen 안에서 직접 TitleScreen 을 만든다.
     *       옵션 화면에서 Esc 를 누르면 이 경로를 탄다. 그 생성 직후(STORE)에 교체.</li>
     * </ol>
     * {@code -Dmoondrop.vanillaTitle=true} 로 끌 수 있다.
     */
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen moondrop$replaceTitleArg(Screen screen) {
        return moondrop$swapTitle(screen);
    }

    @ModifyVariable(method = "setScreen", at = @At(value = "STORE", ordinal = 0), argsOnly = true)
    private Screen moondrop$replaceTitleCreated(Screen screen) {
        return moondrop$swapTitle(screen);
    }

    /** 화면 교체 규칙 (부작용 없음: 같은 입력이면 몇 번 불러도 같은 결과). */
    private static Screen moondrop$swapTitle(Screen screen) {
        if (screen == null) {
            return null;
        }
        if (screen.getClass() == TitleScreen.class && MoondropConfig.terminalTitle) {
            return new Desktop();
        }
        // 바닐라 옵션 화면 → Moondrop 설정 화면 (사용자가 "클래식 옵션" 으로 직접 연 그 인스턴스는 제외)
        if (screen.getClass() == OptionsScreen.class && MoondropConfig.settingsScreen
                && !MoondropSettingsScreen.isClassic(screen)) {
            Screen last = ((OptionsScreenAccessor) screen).moondrop$getLastScreen();
            // 리소스팩 화면 등에서 돌아오는 경우: 이미 있는 설정 화면으로 복귀
            return last instanceof MoondropSettingsScreen ? last : new MoondropSettingsScreen(last);
        }
        return screen;
    }

    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void moondrop$onSetScreen(Screen screen, CallbackInfo ci) {
        // 지연 측정 끝점: 인벤토리 화면이 설정되는 순간 (바닐라/즉시 모드 공통)
        if (screen instanceof InventoryScreen) {
            InputLatency.onInventoryOpened();
        }
        // 데스크톱이 떠 있으면: 창 안의 화면 전환은 그 창 안에서, 데스크톱으로 돌아오면 창 닫기
        Minecraft self = (Minecraft) (Object) this;
        if (self.screen instanceof Desktop && screen != self.screen) {
            if (((Desktop) self.screen).intercept(moondrop$swapTitle(screen))) {
                ci.cancel();
            }
        }
    }
}
