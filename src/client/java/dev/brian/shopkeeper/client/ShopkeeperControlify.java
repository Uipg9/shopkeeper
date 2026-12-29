package dev.brian.shopkeeper.client;

import dev.brian.shopkeeper.ShopKeybind;
import dev.isxander.controlify.api.ControlifyApi;
import dev.isxander.controlify.api.ControlifyEntrypoint;
import dev.isxander.controlify.api.action.Action;
import dev.isxander.controlify.api.action.ActionAccessor;
import dev.isxander.controlify.api.action.ActionEvents;
import dev.isxander.controlify.api.action.ActionSpec;
import dev.isxander.controlify.api.action.BuiltinActionLayers;
import dev.isxander.controlify.api.action.BuiltinActions;
import dev.isxander.controlify.api.controller.Controller;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Optional Controlify hook: only loaded by Controlify's "controlify" entrypoint, so the mod runs fine
 * without it. Adds an unbound controller action per shop key that emulates that key; their entries in
 * assets/controlify/controller/radial_icons.json make them radial menu candidates.
 * Also pages the shop menu with Controlify's own "next/previous tab" actions (RB/LB by default).
 */
public class ShopkeeperControlify implements ControlifyEntrypoint {
	@Override
	public void onControlifyInitialize() {
		ActionEvents.REGISTER_ACTIONS.subscribeForever(actions -> {
			for (ShopKeybind.Action action : ShopKeybind.Action.values()) {
				actions.register(ActionSpec.builder()
					.id(id(action))
					.name(Component.translatable(action.keyName()))
					.category(Component.translatable(ShopKeybind.CATEGORY_LANG_KEY))
					.layer(BuiltinActionLayers.IN_GAME)
					.build());
			}
		});
		ActionEvents.REGISTER_PROXIES.subscribeForever(proxies -> {
			for (ShopKeybind.Action action : ShopKeybind.Action.values()) {
				proxies.proxyKeyMapping(id(action), ShopkeeperClient.key(action));
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (!ShopkeeperClient.isShopScreen(mc.gui.screen())) return;
			Controller controller = ControlifyApi.get().getCurrentController().orElse(null);
			if (controller == null) return;
			if (justPressed(BuiltinActions.GUI_PREV_TAB, controller)) ShopkeeperClient.clickShopPage(mc, false);
			if (justPressed(BuiltinActions.GUI_NEXT_TAB, controller)) ShopkeeperClient.clickShopPage(mc, true);
		});
	}

	private static Identifier id(ShopKeybind.Action action) {
		return Identifier.fromNamespaceAndPath(ShopKeybind.CATEGORY_NAMESPACE, action.path());
	}

	private static boolean justPressed(ActionAccessor accessor, Controller controller) {
		Action action = accessor.onOrNull(controller);
		return action != null && action.pulse().consumePulse();
	}
}
