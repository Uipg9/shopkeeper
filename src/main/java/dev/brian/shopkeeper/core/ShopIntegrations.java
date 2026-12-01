package dev.brian.shopkeeper.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Merges other mods' {@code shopkeeper/integration.json} files into the shop config. Pure: callers discover the
 * files and read the toggles. shopkeeper.json always wins; bad files or entries are skipped, never fatal.
 */
public final class ShopIntegrations {
	private ShopIntegrations() {}

	/** One mod's integration file. enabled = its config toggle (see readToggle). */
	public record Source(String modId, String json, boolean enabled) {}

	/** An enabled integration that parsed: how many items and tiers it actually added. */
	public record Loaded(String modId, int items, int tiers) {}

	/** Messages name the mod. config is never null. */
	public record Result(ShopConfig config, List<Loaded> loaded, List<String> disabled, List<String> warnings,
			List<String> errors) {}

	/** warning is null when the file was fine (or missing). */
	public record Toggle(boolean enabled, String warning) {}

	/** Reads {@code config/<modid>.json}: enabled unless it has "addToShop": false. null text = no file. */
	public static Toggle readToggle(String text) {
		if (text == null) return new Toggle(true, null);
		JsonElement root;
		try {
			root = JsonParser.parseString(text);
		} catch (RuntimeException ex) {
			return new Toggle(true, "unreadable (" + ex.getMessage() + "), treating addToShop as true");
		}
		if (root == null || !root.isJsonObject()) return new Toggle(true, "not a JSON object, treating addToShop as true");
		JsonElement v = root.getAsJsonObject().get("addToShop");
		if (v == null || v.isJsonNull()) return new Toggle(true, null);
		if (!v.isJsonPrimitive() || !v.getAsJsonPrimitive().isBoolean()) {
			return new Toggle(true, "'addToShop' is not true/false, treating it as true");
		}
		return new Toggle(v.getAsBoolean(), null);
	}

	private record Parsed(String modId, JsonArray tiers, JsonArray items) {}

	public static Result merge(ShopConfig base, List<Source> sources) {
		List<String> warnings = new ArrayList<>();
		List<String> errors = new ArrayList<>();
		List<String> disabled = new ArrayList<>();
		List<Parsed> parsed = new ArrayList<>();
		for (Source s : sources.stream().sorted(Comparator.comparing(Source::modId)).toList()) {
			if (!s.enabled()) {
				disabled.add(s.modId());
				continue;
			}
			Parsed p = parseFile(s, errors);
			if (p != null) parsed.add(p);
		}

		// Tiers first, so any integration's items may use any integration's tier.
		List<ShopConfig.Tier> tiers = new ArrayList<>(base.tiers());
		Map<String, Integer> tiersAdded = new HashMap<>();
		for (Parsed p : parsed) {
			if (p.tiers() == null) continue;
			int idx = 0;
			for (JsonElement te : p.tiers()) {
				String where = p.modId() + " integration tiers[" + idx++ + "]";
				if (!te.isJsonObject()) {
					errors.add(where + " must be an object");
					continue;
				}
				List<String> entryErrors = new ArrayList<>();
				ShopConfig.Tier t = ShopConfigParser.parseTier(te.getAsJsonObject(), where, entryErrors);
				errors.addAll(entryErrors);
				if (t == null || tiers.stream().anyMatch(x -> x.id().equals(t.id()))) continue;
				if (tiers.size() >= ShopRouter.MAX_TIERS) {
					warnings.add(where + " tier '" + t.id() + "' skipped: the shop already has " + ShopRouter.MAX_TIERS
							+ " tiers (the maximum)");
					continue;
				}
				tiers.add(t);
				tiersAdded.merge(p.modId(), 1, Integer::sum);
			}
		}

		Set<String> tierIds = new HashSet<>();
		tiers.forEach(t -> tierIds.add(t.id()));
		List<ShopConfig.Item> items = new ArrayList<>(base.items());
		Set<String> itemIds = new HashSet<>();
		Map<String, Integer> perTier = new HashMap<>();
		for (ShopConfig.Item i : items) {
			itemIds.add(i.id());
			perTier.merge(i.tier(), 1, Integer::sum);
		}
		List<Loaded> loaded = new ArrayList<>();
		for (Parsed p : parsed) {
			int added = 0;
			int idx = 0;
			if (p.items() != null) {
				for (JsonElement ie : p.items()) {
					String where = p.modId() + " integration items[" + idx++ + "]";
					if (!ie.isJsonObject()) {
						errors.add(where + " must be an object");
						continue;
					}
					List<String> entryErrors = new ArrayList<>();
					ShopConfig.Item item = ShopConfigParser.parseItem(ie.getAsJsonObject(), where, base.sellFraction(),
							entryErrors).item();
					errors.addAll(entryErrors);
					if (item == null || itemIds.contains(item.id())) continue; // shopkeeper.json / earlier mod wins
					if (!tierIds.contains(item.tier())) {
						warnings.add(where + " '" + item.id() + "' skipped: unknown tier '" + item.tier() + "'");
						continue;
					}
					if (perTier.getOrDefault(item.tier(), 0) >= ShopConfig.MAX_ITEMS_PER_TIER) {
						warnings.add(where + " '" + item.id() + "' skipped: tier '" + item.tier() + "' already has "
								+ ShopConfig.MAX_ITEMS_PER_TIER + " items");
						continue;
					}
					items.add(item);
					itemIds.add(item.id());
					perTier.merge(item.tier(), 1, Integer::sum);
					added++;
				}
			}
			loaded.add(new Loaded(p.modId(), added, tiersAdded.getOrDefault(p.modId(), 0)));
		}

		ShopConfig config = parsed.isEmpty() ? base
				: new ShopConfig(base.startingBalance(), base.sellFraction(), tiers, items, base.blackMarket());
		return new Result(config, List.copyOf(loaded), List.copyOf(disabled), List.copyOf(warnings), List.copyOf(errors));
	}

	/** Null (with an error) when the whole file is unusable. */
	private static Parsed parseFile(Source s, List<String> errors) {
		String where = s.modId() + " integration";
		if (s.json() == null || s.json().isBlank()) {
			errors.add(where + " file is empty");
			return null;
		}
		JsonElement root;
		try {
			root = JsonParser.parseString(s.json());
		} catch (RuntimeException ex) {
			errors.add(where + " is invalid JSON: " + ex.getMessage());
			return null;
		}
		if (root == null || !root.isJsonObject()) {
			errors.add(where + " root must be a JSON object");
			return null;
		}
		JsonObject o = root.getAsJsonObject();
		JsonArray tiers = optionalArray(o, "tiers", where, errors);
		JsonArray items = optionalArray(o, "items", where, errors);
		if ((o.has("tiers") && tiers == null) || (o.has("items") && items == null)) return null;
		return new Parsed(s.modId(), tiers, items);
	}

	private static JsonArray optionalArray(JsonObject o, String key, String where, List<String> errors) {
		JsonElement e = o.get(key);
		if (e == null) return null;
		if (!e.isJsonArray()) {
			errors.add(where + " '" + key + "' must be an array");
			return null;
		}
		return e.getAsJsonArray();
	}
}
