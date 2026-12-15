package folk.sisby.swingthrough.test;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.MixinEnvironment;

/**
 * Stands in front of tall grass with a pig behind it and checks that the crosshair targets the
 * pig, that attacking hurts it, and that solid blocks, including glass behind the grass, and out-of-reach mobs still behave as in vanilla.
 */
public class SwingThroughClientTest implements FabricClientGameTest {
	private static final BlockPos GRASS = new BlockPos(0, 100, 1);
	private static final AABB AREA = new AABB(-8, 95, -8, 8, 110, 16);

	@Override
	public void runTest(ClientGameTestContext context) {
		MixinEnvironment.getCurrentEnvironment().audit();
		ok("every mixin applies");

		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			server.runCommand("fill -8 99 -8 8 99 16 grass_block");
			server.runCommand("fill -8 100 -8 8 106 16 air");
			server.runCommand("gamemode survival @a");
			server.runCommand("tp @a 0.5 100 0.5 0 0");
			setGrass(server, true);
			server.runCommand("summon pig 0.5 100 2.5 {NoAI:1b,PersistenceRequired:1b,Silent:1b}");
			sp.getConnection().waitForChunksRender();
			context.waitTicks(10);

			// The pig is 2 blocks away, inside the 3 block entity reach, behind tall grass.
			aimAtPig(context);
			check(context.computeOnClient(mc -> {
				BlockHitResult hit = (BlockHitResult) mc.player.pick(5.0, 1.0F, false);
				return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().getZ() == GRASS.getZ();
			}), "the block raycast hits the tall grass in front of the pig");
			check(targetsPig(context), "the crosshair targets the pig through tall grass");
			context.takeScreenshot("swingthrough-pig-behind-grass");

			float before = pigHealth(server);
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(5);
			float after = pigHealth(server);
			check(after < before, "attacking through the grass hurts the pig (" + before + " to " + after + ")");
			check(context.computeOnClient(mc -> mc.level.getBlockState(GRASS).is(Blocks.TALL_GRASS)), "the tall grass is still there after the attack");

			// A solid block still blocks the swing.
			setGrass(server, false);
			server.runCommand("fill 0 100 1 0 101 1 glass");
			context.waitTicks(5);
			aimAtPig(context);
			check(context.computeOnClient(mc -> mc.hitResult instanceof BlockHitResult hit
					&& hit.getType() == HitResult.Type.BLOCK
					&& mc.level.getBlockState(hit.getBlockPos()).is(Blocks.GLASS)), "glass in front of the pig still takes the hit");

			// Out of entity reach, the grass stays the target so it can still be broken.
			server.runCommand("fill 0 100 1 0 101 1 air");
			setGrass(server, true);
			server.runCommand("tp @e[type=pig] 0.5 100 4.5");
			context.waitTicks(5);
			aimAtPig(context);
			check(context.computeOnClient(mc -> mc.hitResult instanceof BlockHitResult hit
					&& hit.getType() == HitResult.Type.BLOCK
					&& mc.level.getBlockState(hit.getBlockPos()).is(Blocks.TALL_GRASS)), "a pig out of reach leaves the tall grass targeted");

			// Grass, then glass, then a pig inside reach: the glass still blocks the swing.
			server.runCommand("fill 0 100 0 0 101 2 air");
			server.runCommand("setblock 0 100 0 tall_grass[half=lower]");
			server.runCommand("setblock 0 101 0 tall_grass[half=upper]");
			server.runCommand("fill 0 100 1 0 101 1 glass");
			server.runCommand("tp @a 0.5 100 -0.3 0 0");
			server.runCommand("tp @e[type=pig] 0.5 100 2.5");
			context.waitTicks(5);
			aimAtPig(context);
			check(context.computeOnClient(mc -> mc.hitResult instanceof BlockHitResult hit
					&& hit.getType() == HitResult.Type.BLOCK
					&& mc.level.getBlockState(hit.getBlockPos()).is(Blocks.TALL_GRASS)), "glass behind the grass still blocks a pig inside reach");
			context.takeScreenshot("swingthrough-grass-glass-pig");
		}
	}

	private static void setGrass(TestServerContext server, boolean present) {
		if (present) {
			server.runCommand("setblock 0 100 1 tall_grass[half=lower]");
			server.runCommand("setblock 0 101 1 tall_grass[half=upper]");
		} else {
			server.runCommand("fill 0 100 1 0 101 1 air");
		}
	}

	private static void aimAtPig(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			Pig pig = mc.level.getEntitiesOfClass(Pig.class, AREA).getFirst();
			mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(pig.getX(), pig.getY() + 0.5, pig.getZ()));
		});
		context.waitTicks(3);
	}

	private static boolean targetsPig(ClientGameTestContext context) {
		return context.computeOnClient(mc -> mc.hitResult instanceof EntityHitResult hit && hit.getEntity().getType() == EntityTypes.PIG);
	}

	private static float pigHealth(TestServerContext server) {
		return server.computeOnServer(s -> s.overworld().getEntitiesOfClass(Pig.class, AREA).getFirst().getHealth());
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			System.out.println("[SwingThroughTest] FAIL: " + message);
			throw new AssertionError(message);
		}
		ok(message);
	}

	private static void ok(String message) {
		System.out.println("[SwingThroughTest] ok: " + message);
	}
}
