package com.chum.addon.mixin;


import com.chum.addon.modules.NoUnsecureToast;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.client.toast.Toast;
import net.minecraft.client.toast.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ToastManager.class)
public class ToastManagerMixin {

    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private void onAddToast(Toast toast, CallbackInfo ci) {
        if (toast instanceof SystemToast systemToast && systemToast.getType() == SystemToast.Type.UNSECURE_SERVER_WARNING) {
            NoUnsecureToast module = Modules.get().get(NoUnsecureToast.class);
            if (module != null && module.isActive()) {
                ci.cancel();
            }
        }
    }
}
