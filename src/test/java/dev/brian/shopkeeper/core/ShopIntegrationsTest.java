package dev.brian.shopkeeper.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class ShopIntegrationsTest {
	static final String BASE = "{\"startingBalance\":100,\"sellFraction\":0.3,\"tiers\":["
			+ "{\"id\":\"basics\",\"name\":\"Basics\",\"unlockPrice\":0,\"icon\":\"minecraft:oak_log\"},"
			+ "{\"id\":\"underground\",\"name\":\"Underground\",\"unlockPrice\":500,\"icon\":\"minecraft:iron_pickaxe\"},"
			+ "{\"id\":\"deep\",\"name\":\"Deep\",\"unlockPrice\":2000,\"icon\":\"minecraft:diamond\"}],"
			+ "\"items\":[{\"id\":\"minecraft:potato\",\"tier\":\"basics\",\"buy\":10},"
			+ "{\"id\":\"minecraft:bucket\",\"tier\":\"underground\",\"buy\":40}]}";

	static ShopConfig base() {
		var r = ShopConfigParser.parse(BASE);
		assertTrue(r.ok(), r.errors().toString());
		return r.config();
	}

	static ShopIntegrations.Source src(String modId, String json) {
		return new ShopIntegrations.Source(modId, json, true);
	}

	static void assertMessage(List<String> msgs, String... fragments) {
		assertTrue(msgs.stream().anyMatch(m -> java.util.Arrays.stream(fragments).allMatch(m::contains)),
				msgs + " lack " + List.of(fragments));
	}

	@Test
	void noIntegrationsLeavesConfigAlone() {
		var r = ShopIntegrations.merge(base(), List.of());
		assertEquals(base(), r.config());
		assertTrue(r.errors().isEmpty());
		assertTrue(r.loaded().isEmpty());
	}

	@Test
	void addsItemsWithDefaultAndExplicitSell() {
		var r = ShopIntegrations.merge(base(), List.of(src("copperbucket",
				"{\"items\":[{\"id\":\"copperbucket:copper_bucket\",\"tier\":\"underground\",\"buy\":60,\"sell\":20,\"maxStack\":16},"
						+ "{\"id\":\"copperbucket:copper_nugget\",\"tier\":\"basics\",\"buy\":10}]}")));
		var c = r.config();
		var bucket = c.item("copperbucket:copper_bucket");
		assertEquals(new ShopConfig.Item("copperbucket:copper_bucket", "underground", 60, 20, true, 16), bucket);
		assertEquals(3, c.item("copperbucket:copper_nugget").sell());
		assertNull(c.item("copperbucket:copper_nugget").maxStack());
		assertEquals(4, c.items().size());
		// appended after the shop's own items, tiers untouched
		assertEquals("minecraft:potato", c.items().get(0).id());
		assertEquals(3, c.tiers().size());
		assertEquals(List.of(new ShopIntegrations.Loaded("copperbucket", 2, 0)), r.loaded());
		assertTrue(r.errors().isEmpty());
		assertTrue(r.warnings().isEmpty());
		assertEquals(c.startingBalance(), base().startingBalance());
		assertEquals(c.blackMarket(), base().blackMarket());
	}

	@Test
	void shopkeeperJsonWinsOnConflict() {
		var r = ShopIntegrations.merge(base(), List.of(src("other",
				"{\"items\":[{\"id\":\"minecraft:potato\",\"tier\":\"basics\",\"buy\":999}]}")));
		assertEquals(10, r.config().item("minecraft:potato").buy());
		assertEquals(2, r.config().items().size());
		assertEquals(List.of(new ShopIntegrations.Loaded("other", 0, 0)), r.loaded());
	}

	@Test
	void firstModInIdOrderWinsBetweenIntegrations() {
		String a = "{\"items\":[{\"id\":\"x:thing\",\"tier\":\"basics\",\"buy\":5}]}";
		String b = "{\"items\":[{\"id\":\"x:thing\",\"tier\":\"basics\",\"buy\":7}]}";
		var r = ShopIntegrations.merge(base(), List.of(src("zeta", b), src("alpha", a)));
		assertEquals(5, r.config().item("x:thing").buy());
		assertEquals("alpha", r.loaded().get(0).modId());
	}

	@Test
	void newTierIsAppendedAndUsable() {
		var r = ShopIntegrations.merge(base(), List.of(src("copperbucket",
				"{\"tiers\":[{\"id\":\"copper\",\"name\":\"Copper\",\"unlockPrice\":300,\"icon\":\"copperbucket:copper_bucket\"},"
						+ "{\"id\":\"basics\",\"name\":\"Hijack\",\"unlockPrice\":5,\"icon\":\"minecraft:dirt\"}],"
						+ "\"items\":[{\"id\":\"copperbucket:copper_bucket\",\"tier\":\"copper\",\"buy\":60}]}")));
		var c = r.config();
		assertEquals(4, c.tiers().size());
		assertEquals(new ShopConfig.Tier("copper", "Copper", 300, "copperbucket:copper_bucket"), c.tiers().get(3));
		assertEquals("Basics", c.tier("basics").name());
		assertEquals("copper", c.item("copperbucket:copper_bucket").tier());
		assertEquals(List.of(new ShopIntegrations.Loaded("copperbucket", 1, 1)), r.loaded());
	}

	@Test
	void tiersBeyondTabSlotsAreAddedUpToMaxTiers() {
		StringBuilder sb = new StringBuilder("{\"tiers\":[");
		for (int i = 0; i < ShopRouter.MAX_TIERS + 2; i++) {
			if (i > 0) sb.append(',');
			sb.append("{\"id\":\"t").append(i).append("\",\"name\":\"T\",\"unlockPrice\":1,\"icon\":\"minecraft:dirt\"}");
		}
		sb.append("],\"items\":[{\"id\":\"m:a\",\"tier\":\"t2\",\"buy\":5},{\"id\":\"m:b\",\"tier\":\"t")
				.append(ShopRouter.MAX_TIERS).append("\",\"buy\":5}]}");
		var r = ShopIntegrations.merge(base(), List.of(src("m", sb.toString())));
		assertEquals(ShopRouter.MAX_TIERS, r.config().tiers().size());
		assertEquals("t2", r.config().tiers().get(5).id()); // 5th+ tiers are fine now
		assertNotNull(r.config().item("m:a"));
		assertNull(r.config().tier("t" + ShopRouter.MAX_TIERS));
		assertNull(r.config().item("m:b"));
		assertMessage(r.warnings(), "m", "t" + ShopRouter.MAX_TIERS, String.valueOf(ShopRouter.MAX_TIERS));
	}

	@Test
	void unknownTierItemSkippedWithWarning() {
		var r = ShopIntegrations.merge(base(), List.of(src("m",
				"{\"items\":[{\"id\":\"m:a\",\"tier\":\"nope\",\"buy\":5},{\"id\":\"m:b\",\"tier\":\"basics\",\"buy\":5}]}")));
		assertNull(r.config().item("m:a"));
		assertNotNull(r.config().item("m:b"));
		assertMessage(r.warnings(), "m", "unknown tier", "nope");
		assertEquals(1, r.loaded().get(0).items());
	}

	@Test
	void invalidEntriesSkippedOthersKept() {
		var r = ShopIntegrations.merge(base(), List.of(src("m",
				"{\"items\":[{\"tier\":\"basics\",\"buy\":5},{\"id\":\"m:zero\",\"tier\":\"basics\",\"buy\":0},"
						+ "{\"id\":\"m:air\",\"tier\":\"basics\",\"buy\":0},{\"id\":\"minecraft:air\",\"tier\":\"basics\",\"buy\":5},"
						+ "{\"id\":\"m:sell\",\"tier\":\"basics\",\"buy\":5,\"sell\":5},"
						+ "{\"id\":\"m:stack\",\"tier\":\"basics\",\"buy\":5,\"maxStack\":100},"
						+ "\"junk\",{\"id\":\"m:ok\",\"tier\":\"basics\",\"buy\":5}]}")));
		assertEquals(3, r.config().items().size());
		assertNotNull(r.config().item("m:ok"));
		assertMessage(r.errors(), "m", "'id'");
		assertMessage(r.errors(), "m", "buy must be greater than 0");
		assertMessage(r.errors(), "m", "air");
		assertMessage(r.errors(), "m", "explicit sell");
		assertMessage(r.errors(), "m", "maxStack");
		assertEquals(List.of(new ShopIntegrations.Loaded("m", 1, 0)), r.loaded());
	}

	@Test
	void invalidFileSkippedWithoutBreakingOthers() {
		var r = ShopIntegrations.merge(base(), List.of(src("broken", "{not json"), src("array", "[1,2]"),
				src("badItems", "{\"items\":5}"), src("empty", ""),
				src("good", "{\"items\":[{\"id\":\"g:a\",\"tier\":\"basics\",\"buy\":5}]}")));
		assertNotNull(r.config().item("g:a"));
		assertEquals(3, r.config().items().size());
		assertMessage(r.errors(), "broken");
		assertMessage(r.errors(), "array");
		assertMessage(r.errors(), "badItems");
		assertMessage(r.errors(), "empty");
		assertEquals(List.of(new ShopIntegrations.Loaded("good", 1, 0)), r.loaded());
	}

	@Test
	void invalidTierEntrySkipped() {
		var r = ShopIntegrations.merge(base(), List.of(src("m",
				"{\"tiers\":[{\"id\":\"t\",\"name\":\"T\",\"unlockPrice\":-1,\"icon\":\"minecraft:dirt\"}],"
						+ "\"items\":[{\"id\":\"m:a\",\"tier\":\"t\",\"buy\":5}]}")));
		assertNull(r.config().tier("t"));
		assertNull(r.config().item("m:a"));
		assertMessage(r.errors(), "m", "unlockPrice");
	}

	@Test
	void disabledIntegrationIgnored() {
		var r = ShopIntegrations.merge(base(), List.of(new ShopIntegrations.Source("m",
				"{\"tiers\":[{\"id\":\"t\",\"name\":\"T\",\"unlockPrice\":1,\"icon\":\"minecraft:dirt\"}],"
						+ "\"items\":[{\"id\":\"m:a\",\"tier\":\"basics\",\"buy\":5}]}", false)));
		assertEquals(base(), r.config());
		assertTrue(r.loaded().isEmpty());
		assertEquals(List.of("m"), r.disabled());
	}

	@Test
	void respectsMaxItemsPerTier() {
		StringBuilder sb = new StringBuilder("{\"items\":[");
		for (int i = 0; i < ShopConfig.MAX_ITEMS_PER_TIER + 5; i++) {
			if (i > 0) sb.append(',');
			sb.append("{\"id\":\"m:i").append(i).append("\",\"tier\":\"basics\",\"buy\":5}");
		}
		var r = ShopIntegrations.merge(base(), List.of(src("m", sb.append("]}").toString())));
		assertEquals(ShopConfig.MAX_ITEMS_PER_TIER, r.config().itemsIn("basics").size());
		assertMessage(r.warnings(), "m", "basics", String.valueOf(ShopConfig.MAX_ITEMS_PER_TIER));
	}

	@Test
	void mergedItemsKeepDailyArbitrageInvariant() {
		StringBuilder sb = new StringBuilder("{\"items\":[");
		for (int buy = 1; buy <= 400; buy++) {
			if (buy > 1) sb.append(',');
			sb.append("{\"id\":\"m:i").append(buy).append("\",\"tier\":\"basics\",\"buy\":").append(buy);
			if (buy % 3 == 0) sb.append(",\"sell\":").append(buy - 1);
			sb.append('}');
		}
		var c = ShopIntegrations.merge(base(), List.of(src("m", sb.append("]}").toString()))).config();
		for (var it : c.items()) {
			if (!it.sellable()) continue;
			assertTrue(it.sell() >= 1 && it.sell() < it.buy(), it.toString());
			assertTrue(Daily.hotSell(it) >= it.sell() && Daily.hotSell(it) < it.buy(), it.toString());
			assertTrue(Daily.cheapBuy(it) > Daily.hotSell(it) && Daily.cheapBuy(it) <= it.buy(), it.toString());
		}
		for (long d = 0; d < 200; d++) {
			var deal = Daily.pick(d, 99, c);
			assertTrue(c.item(deal.hotId()).sellable());
		}
	}

	@Test
	void toggleReading() {
		assertTrue(ShopIntegrations.readToggle(null).enabled());
		assertNull(ShopIntegrations.readToggle(null).warning());
		assertTrue(ShopIntegrations.readToggle("{}").enabled());
		assertNull(ShopIntegrations.readToggle("{}").warning());
		assertTrue(ShopIntegrations.readToggle("{\"addToShop\":true,\"other\":1}").enabled());
		assertFalse(ShopIntegrations.readToggle("{\"addToShop\":false}").enabled());
		var garbage = ShopIntegrations.readToggle("{oops");
		assertTrue(garbage.enabled());
		assertNotNull(garbage.warning());
		var notObject = ShopIntegrations.readToggle("[1]");
		assertTrue(notObject.enabled());
		assertNotNull(notObject.warning());
		var wrongType = ShopIntegrations.readToggle("{\"addToShop\":\"no\"}");
		assertTrue(wrongType.enabled());
		assertNotNull(wrongType.warning());
	}
}
