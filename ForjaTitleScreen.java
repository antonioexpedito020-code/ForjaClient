package com.example.client;

import com.example.ForjaClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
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
				button("Opções", y + 48, () -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options)));
		button("Sair", y + 72, () -> minecraft.stop());
	}

	private void button(String text, int y, Runnable action) {
		addRenderableWidget(new ForjaButton(width / 2 - 100, y, 200, 20, Component.literal(text), b -> action.run()));
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	@Override
		public void extractBackground(GuiGraphicsExtractor g) {
		g.fillGradient(0, 0, width, height, 0xFF2B1608, 0xFF0B0B10);
		// brasas subindo, como numa forja
		double t = System.currentTimeMillis() / 1000.0;
		for (int i = 0; i < 90; i++) {
			double speed = 14 + (i * 7) % 23;
			int ey = height - (int) ((t * speed + i * 53) % (height + 10));
			int ex = (int) ((i * 97L) % Math.max(1, width) + Math.sin(t + i) * 8);
			int size = 1 + i % 3;
			int alpha = Math.max(0, Math.min(255, ey * 255 / Math.max(1, height)));
			g.fill(ex, ey, ex + size, ey + size, (alpha << 24) | (i % 2 == 0 ? 0xFF7A18 : 0xFFC040));
		}
		g.fillGradient(0, height * 2 / 3, width, height, 0x00FF5A00, 0x60FF5A00);
		g.fill(width / 2 - 108, height / 2 - 74, width / 2 + 108, height / 2 + 70, 0xA0000000);
		g.fill(width / 2 - 100, height / 2 - 42, width / 2 + 100, height / 2 - 40, 0xFFFFAA00);
		g.centeredText(font, "F O R J A   C L I E N T", width / 2, height / 2 - 60 + (int) Math.round(Math.sin(t * 2) * 2),
				0xFFFF0000 | (170 + (int) (50 * Math.sin(t * 3))) << 8);
		String version = FabricLoader.getInstance().getModContainer(ForjaClient.MOD_ID).orElseThrow()
				.getMetadata().getVersion().getFriendlyString();
		g.text(font, "ForjaClient " + version, 4, height - 12, 0xFFAAAAAA);
	}

	// botão com o visual do ForjaClient
	static final class ForjaButton extends Button.Plain {
		private float glow;
		private long last;

		ForjaButton(int x, int y, int w, int h, Component text, Button.OnPress press) {
			super(x, y, w, h, text, press, DEFAULT_NARRATION);
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g) {
			boolean over = isHovered() || isFocused();
			int x = getX();
			int y = getY();
			// o preenchimento desliza ao passar o mouse; o fundo continua escuro para ler o texto
			long now = System.currentTimeMillis();
			float step = Math.min(100, now - last) / 150f;
			last = now;
			glow = Math.clamp(glow + (over ? step : -step), 0f, 1f);
			g.fill(x, y, x + width, y + height, 0xD0151010);
			g.fill(x, y, x + (int) (width * glow), y + height, 0xE07A3200);
			g.fill(x, y, x + 3 + (int) (3 * glow), y + height, 0xFFFFAA00);
			g.fill(x, y + height - 1, x + width, y + height, 0x80FFAA00);
			g.centeredText(Minecraft.getInstance().font, getMessage().getString(), x + width / 2, y + (height - 8) / 2,
					over ? 0xFFFFE08A : 0xFFFFFFFF);
		}
	}
}
