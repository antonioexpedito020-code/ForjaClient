package com.example.client;

import com.example.ForjaClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;

public class ForjaTitleScreen extends Screen {
	public ForjaTitleScreen() {
		super(Component.literal("ForjaClient"));
	}

	@Override
	protected void init() {
		int y = height / 2 - 30;
		button("Um jogador", y, () -> minecraft.gui.setScreen(new SelectWorldScreen(this)));
		button("Multijogador", y + 24, () -> minecraft.gui.setScreen(new JoinMultiplayerScreen(this)));
		button("Opções", y + 48, () -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options		button("Opções", y + 48, () -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options)));
		button("Sair", y + 72, () -> minecraft.stop());
	}

	private void button(String text, int y, Runnable action) {
		addRenderableWidget(Button.builder(Component.literal(text), b -> action.run())
				.pos(width / 2 - 100, y).size(200, 20).build());
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	@Override
		public void extractBackground(GuiGraphicsExtractor g) {
		g.fillGradient(0, 0, width, height, 0xFF2B1608, 0xFF0B0B10);
		g.fill(width / 2 - 100, height / 2 - 42, width / 2 + 100, height / 2 - 40, 0xFFFFAA00);
		g.centeredText(font, "F O R J A   C L I E N T", width / 2, height / 2 - 60, 0xFFFFAA00);
		String version = FabricLoader.getInstance().getModContainer(ForjaClient.MOD_ID).orElseThrow()
				.getMetadata().getVersion().getFriendlyString();
		g.text(font, "ForjaClient " + version, 4, height - 12, 0xFFAAAAAA);
	}
}
