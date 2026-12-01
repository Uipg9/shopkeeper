package dev.brian.shopkeeper.core;

import static dev.brian.shopkeeper.core.ShopRouter.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.function.IntPredicate;
import org.junit.jupiter.api.Test;

/** More tiers than tab slots: the tab row becomes a scrolling window, the balance slot becomes the scroll button. */
class ShopRouterTierScrollTest {
	static final IntPredicate ALL = i -> true;

	static Action r6(int slot, ClickKind kind, IntPredicate unlocked, int offset) {
		return route(slot, kind, unlocked, true, false, false, false, 6, offset);
	}

	@Test
	void scrollSlotIsTheBalanceSlot() {
		assertEquals(BALANCE_SLOT, TIER_SCROLL_SLOT);
		assertTrue(MAX_TIERS >= 32);
	}

	@Test
	void fourOrFewerTiersRouteExactlyAsBefore() {
		for (int n = 1; n <= TAB_COUNT; n++) {
			for (ClickKind k : ClickKind.values()) {
				for (int s : new int[] {-1, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 30, 53, 54, 89, 90}) {
					for (boolean sel : new boolean[] {false, true}) {
						assertEquals(route(s, k, ALL, true, sel, true, true), route(s, k, ALL, true, sel, true, true, n, 0),
								n + " " + s + " " + k);
					}
				}
			}
		}
		assertFalse(tiersScroll(TAB_COUNT));
		assertTrue(tiersScroll(TAB_COUNT + 1));
	}

	@Test
	void offsetsWindowAndWrap() {
		// 6 tiers, 4 slots: windows start at 0 and 2.
		assertEquals(2, nextTierOffset(0, 6));
		assertEquals(0, nextTierOffset(2, 6));
		assertEquals(2, prevTierOffset(0, 6));
		assertEquals(0, prevTierOffset(2, 6));
		// 10 tiers: 0 -> 4 -> 6 -> 0, and back 0 -> 6 -> 2 -> 0.
		assertEquals(4, nextTierOffset(0, 10));
		assertEquals(6, nextTierOffset(4, 10));
		assertEquals(0, nextTierOffset(6, 10));
		assertEquals(6, prevTierOffset(0, 10));
		assertEquals(2, prevTierOffset(6, 10));
		assertEquals(0, prevTierOffset(2, 10));
		// No scrolling with <= 4 tiers.
		assertEquals(0, nextTierOffset(0, 4));
		assertEquals(0, prevTierOffset(0, 3));
		assertEquals(0, clampTierOffset(5, 4));
		assertEquals(2, clampTierOffset(9, 6));
		assertEquals(0, clampTierOffset(-3, 6));
	}

	@Test
	void tabSlotMapping() {
		assertEquals(2, tabSlotOf(4, 2));
		assertEquals(-1, tabSlotOf(4, 0));
		assertEquals(-1, tabSlotOf(1, 2));
		assertEquals(0, tabSlotOf(0, 0));
		assertEquals(3, tabSlotOf(3, 0));
		assertEquals(-1, tabSlotOf(-1, 0));
	}

	@Test
	void scrollButtonLeftNextRightPrev() {
		for (ClickKind k : ClickKind.values()) {
			Action a = r6(TIER_SCROLL_SLOT, k, ALL, 0);
			switch (k) {
				case LEFT -> assertEquals(new Action(Type.TIERS_NEXT, -1), a);
				case RIGHT -> assertEquals(new Action(Type.TIERS_PREV, -1), a);
				default -> assertEquals(Action.NONE, a, k.toString());
			}
		}
		// Also while the black market is the open tab.
		assertEquals(Type.TIERS_NEXT, route(TIER_SCROLL_SLOT, ClickKind.LEFT, ALL, true, true, false, false, 6, 2).type());
	}

	@Test
	void selectFifthTierAfterScrolling() {
		int off = nextTierOffset(0, 6);
		int slot = tabSlotOf(4, off);
		assertEquals(new Action(Type.SELECT_TAB, 4), r6(slot, ClickKind.LEFT, ALL, off));
		// Tabs report absolute tier indexes.
		for (int s = 0; s < TAB_COUNT; s++) assertEquals(new Action(Type.SELECT_TAB, off + s), r6(s, ClickKind.LEFT, ALL, off));
		assertEquals(Action.NONE, r6(slot, ClickKind.RIGHT, ALL, off));
	}

	@Test
	void unlockRoutingUsesAbsoluteTierIndex() {
		IntPredicate onlyFirstFive = t -> t < 5;
		assertEquals(new Action(Type.SELECT_TAB, 4), r6(2, ClickKind.LEFT, onlyFirstFive, 2));
		assertEquals(new Action(Type.UNLOCK, 5), r6(3, ClickKind.LEFT, onlyFirstFive, 2));
		assertEquals(new Action(Type.SELECT_TAB, 3), r6(3, ClickKind.LEFT, onlyFirstFive, 0));
	}

	@Test
	void otherRegionsUnchangedWhileScrolling() {
		for (ClickKind k : ClickKind.values()) {
			for (int s : new int[] {-1, 5, 6, 7, 8, 9, 30, 53, 54, 89, 90}) {
				assertEquals(route(s, k, ALL, true, false, true, true), route(s, k, ALL, true, false, true, true, 6, 2), s + " " + k);
			}
		}
	}
}
