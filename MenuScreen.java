package com.example.client;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class MenuScreen extends Screen {
	public MenuScreen() {
		super(Component.literal("ForjaClient"));
	}

	@Override
	protected void init() {
		int x = width / 2 - 75;
		int y = Math.max(4, height / 2 - 120);
		for (String name : ForjaClientClient.OPTIONS.keySet()) {
			addRenderableWidget(Button.builder(label(name), b -> {
				ForjaClientClient.OPTIONS.put(name, !ForjaClientClient.OPTIONS.get(name));
				ForjaClientClient.save();
				b.setMessage(label(name));
			}).pos(x, y).size(150, 19).build());
			y += 21;
		}
		addRenderableWidget(Button.builder(Component.literal("Apagar waypoints"), b -> Waypoints.clear())
				.pos(x, y).size(150, 19).build());
		y += 21;
		addRenderableWidget(Button.builder(Component.literal("Fechar"), b -> onClose())
				.pos(x, y).size(150, 19).build());
	}

	private static Component label(String name) {
		return Component.literal(name + ": " + (ForjaClientClient.OPTIONS.get(name) ? "ligado" : "desligado"));
	}
}
