package com.example.client;

import com.example.ForjaClient;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class ForjaClientClient implements ClientModInitializer {
	static boolean showFps = true;
	static boolean showCoords = true;

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(ForjaClient.id("main"));
		KeyMapping menu = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.forjaclient.menu", InputConstants.KEY_RSHIFT, category));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (menu.consumeClick()) client.gui.setScreen(new MenuScreen());
		});

		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, ForjaClient.id("hud"),
				(graphics, delta) -> draw(graphics));
	}

	private static void draw(GuiGraphicsExtractor graphics) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		int y = 4;
		if (showFps) {
			graphics.text(mc.font, "FPS: " + mc.getFps(), 4, y, 0xFFFFFFFF);
			y += 11;
		}
		if (showCoords) {
			String xyz = String.format("XYZ: %.1f / %.1f / %.1f", mc.player.getX(), mc.player.getY(), mc.player.getZ());
			graphics.text(mc.font, xyz, 4, y, 0xFFFFFFFF);
		}
	}
}
