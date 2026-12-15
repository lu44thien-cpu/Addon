package vn.borya.addon.mixin;

import net.donila.friend.entity.WalkerEntity;
import net.minecraft.client.model.ModelPart;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds a brief stretch gesture after the addon triggers Borya's synchronized hand swing. */
@Mixin(targets = "net.donila.friend.client.BoryaModel", remap = false)
public abstract class BoryaModelMixin {
    @Shadow @Final public ModelPart head;
    @Shadow @Final public ModelPart body;
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;

    @Inject(method = "setAngles(Lnet/donila/friend/entity/WalkerEntity;FFFFF)V", at = @At("TAIL"), remap = false, require = 1)
    private void boryaAddon$afterSetAngles(
            WalkerEntity entity,
            float limbAngle,
            float limbDistance,
            float animationProgress,
            float headYaw,
            float headPitch,
            CallbackInfo ci
    ) {
        // swing progress is synchronized by LivingEntity#swingHand on the server.
        float swing = entity.getHandSwingProgress(1.0F);
        if (swing <= 0.0F) return;

        // Smoothly raise both arms, gently open them outward, and tilt the torso.
        float wave = (float) Math.sin(swing * Math.PI);
        float amount = wave * 0.85F;
        rightArm.pitch -= amount;
        leftArm.pitch -= amount;
        rightArm.roll -= amount * 0.45F;
        leftArm.roll += amount * 0.45F;
        body.pitch -= amount * 0.10F;
        head.pitch -= amount * 0.06F;
    }
}
