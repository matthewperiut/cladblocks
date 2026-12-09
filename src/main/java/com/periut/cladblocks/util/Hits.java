package com.periut.cladblocks.util;

import com.periut.cladblocks.block.CladBlock;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

/**
 * Where on a block face a click landed.
 *
 * <p>b1.7.3's item hooks are given the face and nothing else. Modern Minecraft hands placement code the
 * exact point, and half the behaviour builders expect is written in terms of it: whether a slab lands on
 * the floor or the ceiling, which way up a stair goes, which edge a door hangs on. The face alone cannot
 * answer any of those for a click on a wall.
 *
 * <p>The point is recoverable without the client telling anyone, because the ray that produced the hit is
 * already known on both sides: the player's eye position and look direction are the same data the game
 * ray-traced with. Intersect that ray with the plane of the face and the point falls out, exactly, with
 * no packet and no guessing.
 */
public final class Hits {

	private Hits() {}

	/** The click point on the given face of a block, as a placement hit. */
	public static CladBlock.Hit on(PlayerEntity player, int x, int y, int z, int side) {
		// Not getPosition(1.0F): that is client-only, and calling it dies with NoSuchMethodError on a
		// dedicated server. Nor player.y: a client player's y sits at eye level (standingEyeHeight 1.62),
		// but a dedicated server's ServerPlayerEntity zeroes standingEyeHeight, so its y is the feet. The
		// bounding box bottom is the feet on both sides, and the eye is 1.62 above it.
		Vec3d eye = Vec3d.create(player.x, player.boundingBox.minY + 1.62, player.z);
		Vec3d look = player.getLookVector(1.0F);

		// The plane of the clicked face, and the axis the ray has to cross to reach it.
		double planeX = side == 4 ? x : x + 1.0;
		double planeY = side == 0 ? y : y + 1.0;
		double planeZ = side == 2 ? z : z + 1.0;

		double t;
		switch (side) {
			case 0:
			case 1:
				t = distanceTo(eye.y, look.y, planeY);
				break;
			case 2:
			case 3:
				t = distanceTo(eye.z, look.z, planeZ);
				break;
			default:
				t = distanceTo(eye.x, look.x, planeX);
				break;
		}

		if (Double.isNaN(t)) {
			// The ray runs parallel to the face, which a real click cannot do. Fall back to the middle
			// of the face: every rule that reads this point treats the middle as the ordinary case.
			return new CladBlock.Hit(player, side, 0.5, 0.5, 0.5);
		}

		double hitX = clamp(eye.x + look.x * t - x);
		double hitY = clamp(eye.y + look.y * t - y);
		double hitZ = clamp(eye.z + look.z * t - z);
		return new CladBlock.Hit(player, side, hitX, hitY, hitZ);
	}

	private static double distanceTo(double origin, double direction, double plane) {
		if (Math.abs(direction) < 1.0E-7) {
			return Double.NaN;
		}
		return (plane - origin) / direction;
	}

	private static double clamp(double value) {
		return value < 0.0 ? 0.0 : (value > 1.0 ? 1.0 : value);
	}
}
