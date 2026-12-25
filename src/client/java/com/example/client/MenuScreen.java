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
		int y = height / 2 - 35;
		addRenderableWidget(Button.builder(label("FPS", ForjaClientClient.showFps), b -> {
			ForjaClientClient.showFps = !ForjaClientClient.showFps;
			b.setMessage(label("FPS", ForjaClientClient.showFps));
		}).pos(x, y).size(150, 20).build());
		addRenderableWidget(Button.builder(label("Coordenadas", ForjaClientClient.showCoords), b -> {
			ForjaClientClient.showCoords = !ForjaClientClient.showCoords;
			b.setMessage(label("Coordenadas", ForjaClientClient.showCoords));
		}).pos(x, y + 24).size(150, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Fechar"), b -> onClose())
				.pos(x, y + 48).size(150, 20).build());
	}

	private static Component label(String name, boolean on) {
		return Component.literal(name + ": " + (on ? "ligado" : "desligado"));
	}
}
