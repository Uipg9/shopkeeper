package dev.brian.shopkeeper;

import dev.brian.shopkeeper.core.ShopIntegrations;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Finds other mods' shopkeeper/integration.json files. Kept tiny so the merge (ShopIntegrations) stays pure. */
@FunctionalInterface
public interface IntegrationDiscovery {
	String RESOURCE = "shopkeeper/integration.json";

	List<ShopIntegrations.Source> discover();

	/** Test-only extra integrations (the gametest cannot ship a second mod). Never used in normal play. */
	List<ShopIntegrations.Source> TEST_SOURCES = new CopyOnWriteArrayList<>();

	/** Gametest hook: adds an enabled integration that the next init / reload picks up. */
	static void addTestIntegration(String modId, String json) {
		TEST_SOURCES.add(new ShopIntegrations.Source(modId, json, true));
	}

	/** Every loaded mod except shopkeeper, plus TEST_SOURCES. Read errors are logged and that mod is skipped. */
	static IntegrationDiscovery fabric() {
		return () -> {
			Logger log = LoggerFactory.getLogger("shopkeeper");
			FabricLoader loader = FabricLoader.getInstance();
			List<ShopIntegrations.Source> out = new ArrayList<>();
			for (ModContainer mod : loader.getAllMods()) {
				String modId = mod.getMetadata().getId();
				if (modId.equals(Shopkeeper.MOD_ID)) continue;
				Optional<Path> file = mod.findPath(RESOURCE);
				if (file.isEmpty()) continue;
				String json;
				try {
					json = Files.readString(file.get(), StandardCharsets.UTF_8);
				} catch (IOException ex) {
					log.error("Shop: could not read {} from {}: {}", RESOURCE, modId, ex.toString());
					continue;
				}
				out.add(new ShopIntegrations.Source(modId, json, toggle(loader.getConfigDir().resolve(modId + ".json"), modId, log)));
			}
			out.addAll(TEST_SOURCES);
			return out;
		};
	}

	/** config/<modid>.json "addToShop"; missing file or key = enabled. Shopkeeper never writes this file. */
	private static boolean toggle(Path path, String modId, Logger log) {
		String text = null;
		if (Files.exists(path)) {
			try {
				text = Files.readString(path, StandardCharsets.UTF_8);
			} catch (IOException ex) {
				text = "{"; // unreadable: readToggle reports it and keeps the integration on
			}
		}
		ShopIntegrations.Toggle t = ShopIntegrations.readToggle(text);
		if (t.warning() != null) log.warn("Shop: {} for {}: {}", path, modId, t.warning());
		return t.enabled();
	}
}
