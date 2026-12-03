package icyllis.modernui.mc.mixin;

import icyllis.modernui.mc.BlurHandler;
import net.minecraft.client.Options;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(SoundEngine.class)
abstract class MixinSoundEngine {
    @Redirect(method = "calculateVolume(FLnet/minecraft/sounds/SoundSource;)F", at = @At(
            value = "INVOKE", target = "Lnet/minecraft/client/Options;getFinalSoundSourceVolume(Lnet/minecraft/sounds/SoundSource;)F"))
    private float modernui$windowVolume(Options options, SoundSource source) {
        return options.getFinalSoundSourceVolume(source) * BlurHandler.INSTANCE.getGameVolumeMultiplier();
    }
}
