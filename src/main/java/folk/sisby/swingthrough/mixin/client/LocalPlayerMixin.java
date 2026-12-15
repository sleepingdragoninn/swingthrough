package folk.sisby.swingthrough.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReceiver;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LocalPlayer.class)
public class LocalPlayerMixin {
	private static boolean swingthrough$validBlock = false;
	private static boolean swingthrough$validEntity = false;
	private static double swingthrough$solidDistanceSq = Double.MAX_VALUE;

	@ModifyVariable(method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;", at = @At(value = "INVOKE_ASSIGN", target = "Lnet/minecraft/world/phys/HitResult;getLocation()Lnet/minecraft/world/phys/Vec3;"), ordinal = 0)
	private static HitResult cacheReach(HitResult hitResult, Entity camera, double blockInteractionRange, double entityInteractionRange, float tickDelta) {
		swingthrough$validBlock = hitResult.getType() == HitResult.Type.BLOCK && hitResult instanceof BlockHitResult && Minecraft.getInstance().level.getBlockState(((BlockHitResult) hitResult).getBlockPos()).getCollisionShape(Minecraft.getInstance().level, ((BlockHitResult) hitResult).getBlockPos()).isEmpty();
		swingthrough$solidDistanceSq = Double.MAX_VALUE;
		if (swingthrough$validBlock) {
			// The entity raycast ignores blocks, so find the first block with collision behind the passable one
			Vec3 from = camera.getEyePosition(tickDelta);
			Vec3 to = from.add(camera.getViewVector(tickDelta).scale(Math.max(blockInteractionRange, entityInteractionRange)));
			BlockHitResult solid = camera.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, camera));
			if (solid.getType() != HitResult.Type.MISS) {
				swingthrough$solidDistanceSq = solid.getLocation().distanceToSqr(from);
			}
		}
		return hitResult;
	}

	@ModifyReceiver(method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/HitResult;getType()Lnet/minecraft/world/phys/HitResult$Type;"))
	private static HitResult treatTransparentAsMissed(HitResult instance) {
		return swingthrough$validBlock ? BlockHitResult.miss(instance.getLocation(), Direction.EAST, BlockPos.containing(instance.getLocation())) : instance;
	}

	@ModifyVariable(method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;", at = @At(value = "INVOKE_ASSIGN", target = "Lnet/minecraft/world/entity/projectile/ProjectileUtil;getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;"), ordinal = 0)
	private static EntityHitResult checkEntityValid(EntityHitResult hitResult, Entity camera, double blockInteractionRange, double entityInteractionRange, float tickDelta) {
		Entity hitEntity = hitResult == null ? null : hitResult.getEntity();
		swingthrough$validEntity = hitEntity != null && Minecraft.getInstance().player != null && Minecraft.getInstance().getCameraEntity().position().distanceToSqr(hitEntity.position()) < Mth.square(entityInteractionRange) && hitEntity instanceof LivingEntity && !hitEntity.isSpectator() && hitEntity.isAttackable() && !hitEntity.equals(Minecraft.getInstance().player.getVehicle()) && hitResult.getLocation().distanceToSqr(camera.getEyePosition(tickDelta)) < swingthrough$solidDistanceSq;
		return hitResult;
	}

	@ModifyVariable(method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;distanceToSqr(Lnet/minecraft/world/phys/Vec3;)D", ordinal = 1), ordinal = 4)
	private static double ignoreBlockHit(double original) {
		return swingthrough$validBlock && swingthrough$validEntity ? Double.MAX_VALUE : original;
	}
}

