package com.periut.cladblocks.block;

import com.periut.retroapi.state.RetroBoolProperty;
import com.periut.retroapi.state.RetroEnumProperty;
import com.periut.retroapi.state.RetroFacing;

/**
 * The state properties the clad blocks share, named the way modern Minecraft names them, because they
 * mean the same things and a builder who knows one should not have to learn the other.
 *
 * <p>Only what a position cannot work out for itself is here. A stair's corner shape, a fence's
 * connections and a pane's connections are all functions of the neighbours and are computed at the
 * moment they are needed, so they take no bits and can never fall out of step with the world.
 */
public final class CladProperties {

	private CladProperties() {}

	/** Which way the block points. Shared with RetroAPI so blockstate JSON keys match. */
	public static final RetroEnumProperty<RetroFacing> FACING = RetroFacing.PROPERTY;

	/** Which half of the block a stair or trapdoor occupies. */
	public enum Half {
		BOTTOM,
		TOP
	}

	public static final RetroEnumProperty<Half> HALF = RetroEnumProperty.of("half", Half.class);

	/** How much of the block a slab fills. */
	public enum SlabType {
		BOTTOM,
		TOP,
		DOUBLE
	}

	public static final RetroEnumProperty<SlabType> SLAB_TYPE = RetroEnumProperty.of("type", SlabType.class);

	/** Which half a door block is: the two stack, and the lower one owns the pair. */
	public enum DoorHalf {
		LOWER,
		UPPER
	}

	public static final RetroEnumProperty<DoorHalf> DOOR_HALF = RetroEnumProperty.of("door_half", DoorHalf.class);

	/** Which edge a door swings on. */
	public enum Hinge {
		LEFT,
		RIGHT
	}

	public static final RetroEnumProperty<Hinge> HINGE = RetroEnumProperty.of("hinge", Hinge.class);

	/** Whether a door or trapdoor stands open. */
	public static final RetroBoolProperty OPEN = RetroBoolProperty.of("open");

	/** Whether a vertical slab has been filled out into a whole block. */
	public static final RetroBoolProperty DOUBLED = RetroBoolProperty.of("doubled");

	/**
	 * The five shapes a stair takes where it meets another stair. Computed from the neighbours rather
	 * than stored, so it is not a property; the names are modern Minecraft's, and so is the rule.
	 */
	public enum StairShape {
		STRAIGHT,
		INNER_LEFT,
		INNER_RIGHT,
		OUTER_LEFT,
		OUTER_RIGHT
	}
}
