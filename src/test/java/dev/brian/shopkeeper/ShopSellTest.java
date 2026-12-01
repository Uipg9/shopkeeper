package dev.brian.shopkeeper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ShopSellTest {
	@Test
	void undoWindowIs600Ticks() {
		assertEquals(600, ShopSell.UNDO_TICKS);
		assertNull(ShopSell.undoError(1000, 50, 1000, 50));
		assertNull(ShopSell.undoError(1000, 50, 1600, 50));
		assertEquals(ShopSell.UNDO_EXPIRED, ShopSell.undoError(1000, 50, 1601, 50));
		// a clock that went backwards never re-opens an undo
		assertEquals(ShopSell.UNDO_EXPIRED, ShopSell.undoError(1000, 50, 999, 50));
	}

	@Test
	void undoRefusedWhenBalanceTooLow() {
		assertEquals("You need 50 coins to buy that back.", ShopSell.undoError(0, 50, 10, 49));
		assertNull(ShopSell.undoError(0, 0, 10, 0));
		// expiry wins over the balance message
		assertEquals(ShopSell.UNDO_EXPIRED, ShopSell.undoError(0, 50, 700, 0));
	}

	@Test
	void clearUndoForgetsEverySale() {
		UUID a = UUID.randomUUID();
		UUID b = UUID.randomUUID();
		ShopSell.remember(a, new ShopSell.LastSale(List.of(), 5, 0));
		ShopSell.remember(b, new ShopSell.LastSale(List.of(), 7, 0));
		assertTrue(ShopSell.hasUndo(a) && ShopSell.hasUndo(b));
		ShopSell.clearUndo();
		assertFalse(ShopSell.hasUndo(a));
		assertFalse(ShopSell.hasUndo(b));
	}
}
