package com.periut.cladblocks.camo;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;

/**
 * Optional client prediction through RetroNetwork ({@code com.periut.retronetwork.predict.RetroPrediction}),
 * reached reflectively: a RetroAPI built without RetroNetwork (standalone) has no such class, and then every
 * call here does nothing and returns false, so the mod keeps its plain "wait for the server" behaviour.
 */
public final class PredictBridge {

	private PredictBridge() {}

	private static final MethodHandle PREDICT;
	private static final MethodHandle OPEN_SCREEN;
	private static final MethodHandle SMOOTHING;

	static {
		MethodHandle predict = null, open = null, smoothing = null;
		try {
			Class<?> api = Class.forName("com.periut.retronetwork.predict.RetroPrediction");
			MethodHandles.Lookup lookup = MethodHandles.publicLookup();
			predict = lookup.findStatic(api, "predict", MethodType.methodType(boolean.class, World.class, int[][].class, Runnable.class));
			open = lookup.findStatic(api, "openScreen", MethodType.methodType(boolean.class, PlayerEntity.class, String.class));
			smoothing = lookup.findStatic(api, "smoothing", MethodType.methodType(boolean.class));
		} catch (ReflectiveOperationException | LinkageError ignored) {
			// No RetroNetwork: no prediction.
		}
		PREDICT = predict;
		OPEN_SCREEN = open;
		SMOOTHING = smoothing;
	}

	/**
	 * Multiplayer client only: runs {@code action} as a prediction of these positions (rolled back unless the
	 * server confirms) and returns true; false, without running it, when prediction is unavailable.
	 */
	public static boolean predict(World world, int[][] positions, Runnable action) {
		if (PREDICT == null || world == null || !world.isRemote) {
			return false;
		}
		try {
			return (boolean) PREDICT.invokeExact(world, positions, action);
		} catch (Throwable t) {
			return false;
		}
	}

	/** One position. */
	public static boolean predict(World world, int x, int y, int z, Runnable action) {
		return predict(world, new int[][] {{x, y, z}}, action);
	}

	/** Multiplayer client: opens a registered RetroAPI GUI now and adopts the server's window when it arrives. */
	public static boolean openScreen(PlayerEntity player, String guiId) {
		if (OPEN_SCREEN == null || player == null || player.world == null || !player.world.isRemote) {
			return false;
		}
		try {
			return (boolean) OPEN_SCREEN.invokeExact(player, guiId);
		} catch (Throwable t) {
			return false;
		}
	}

	/** Whether client-side position smoothing is wanted (true when RetroNetwork is absent: it is purely local). */
	public static boolean smoothing() {
		if (SMOOTHING == null) {
			return true;
		}
		try {
			return (boolean) SMOOTHING.invokeExact();
		} catch (Throwable t) {
			return true;
		}
	}
}
