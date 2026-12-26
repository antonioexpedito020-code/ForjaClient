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

	// fundo animado, usado também nas telas de mundos e servidores
	static void background(GuiGraphicsExtractor g, int width, int height) {
		double t = System.currentTimeMillis() / 1000.0;
		g.fillGradient(0, 0, width, height, 0xFF0A0B1A, 0xFF4A1C0C);
		for (int i = 0; i < 70; i++) {
			int x = (int) ((i * 137L) % Math.max(1, width));
			int y = (int) ((i * 71L) % Math.max(1, height / 2));
			int alpha = 90 + (int) (80 * Math.sin(t * 2 + i));
			g.fill(x, y, x + 1, y + 1, alpha << 24 | 0xFFFFFF);
		}
		// três camadas de montanhas em blocos, andando em velocidades diferentes
		mountains(g, width, height, t * 3, height * 0.62, 34, 0xFF2A1424);
		mountains(g, width, height, t * 7 + 300, height * 0.74, 28, 0xFF1C0E18);
		mountains(g, width, height, t * 13 + 700, height * 0.87, 20, 0xFF0E080D);
		g.fillGradient(0, height * 2 / 3, width, height, 0x00FF5A00, 0x70FF5A00);
		for (int i = 0; i < 70; i++) {
			int y = height - (int) ((t * (14 + (i * 7) % 23) + i * 53) % (height + 10));
			int x = (int) ((i * 97L) % Math.max(1, width) + Math.sin(t + i) * 8);
			int size = 1 + i % 2;
			int alpha = Math.clamp(y * 255 / Math.max(1, height), 0, 255);
			g.fill(x, y, x + size, y + size, alpha << 24 | (i % 2 == 0 ? 0xFF7A18 : 0xFFC040));
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		double t = System.currentTimeMillis() / 1000.0;
		background(g, width, height);
		// logo grande com sombra
		g.pose().pushMatrix();
		g.pose().translate(width / 2f, height / 2f - 86 + (float) Math.sin(t * 1.5) * 2);
		g.pose().scale(4f);
		g.centeredText(font, "FORJA", 1, 1, 0xFF5A1E00);
		g.centeredText(font, "FORJA", 0, 0, ForjaClientClient.theme());
		g.pose().popMatrix();
		g.centeredText(font, "C  L  I  E  N  T", width / 2, height / 2 - 46, 0xFFFFE0B0);
		String version = FabricLoader.getInstance().getModContainer(ForjaClient.MOD_ID).orElseThrow()
				.getMetadata().getVersion().getFriendlyString();
		g.text(font, "ForjaClient " + version, 4, height - 12, 0xFFAAAAAA);
	}

	private static void mountains(GuiGraphicsExtractor g, int width, int height, double offset, double base, int size, int color) {
		int shift = (int) offset % 8;
		for (int x = -shift; x < width; x += 8) {
			double wx = (x + (int) offset) / 60.0;
			int top = (int) (base - (Math.sin(wx) + Math.sin(wx * 2.3) * 0.5) * size);
			g.fill(x, top / 4 * 4, x + 8, height, color);
		}
	}

	// botão com o visual do ForjaClient
	static final class ForjaButton extends Button.Plain {
		private float glow;
		private long last;
		private final long born = System.currentTimeMillis();

		ForjaButton(int x, int y, int w, int h, Component text, Button.OnPress press) {
			super(x, y, w, h, text, press, DEFAULT_NARRATION);
		}

		private static void round(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
			g.fill(x + 2, y, x + w - 2, y + 1, color);
			g.fill(x + 1, y + 1, x + w - 1, y + 2, color);
			g.fill(x, y + 2, x + w, y + h - 2, color);
			g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, color);
			g.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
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
			// cantos arredondados, sombra e brilho; cresce um pouco com o mouse em cima
			int grow = Math.round(3 * glow);
			float open = Math.min(1f, (now - born) / 220f);
			x -= Math.round((1 - open) * (1 - open) * 40);
			x -= grow;
			int w = width + grow * 2;
			round(g, x + 1, y + 2, w, height, 0x70000000);
			round(g, x, y, w, height, over ? ForjaClientClient.theme() : 0xFF5C3A28);
			round(g, x + 1, y + 1, w - 2, height - 2, 0xF0181216);
			g.fillGradient(x + 2, y + 2, x + w - 2, y + height - 2,
					(int) (40 + 150 * glow) << 24 | (ForjaClientClient.theme() & 0xFFFFFF), (int) (20 + 90 * glow) << 24 | 0x702000);
			var font = Minecraft.getInstance().font;
			String label = getMessage().getString();
			int textColor = over ? 0xFFFFE08A : 0xFFFFFFFF;
			boolean on = label.endsWith(": ligado") || label.endsWith(": sim");
			if (on || label.endsWith(": desligado") || label.endsWith(": não")) {
				// opções viram uma chave liga/desliga
				g.text(font, label.substring(0, label.lastIndexOf(':')), x + 6, y + (height - 8) / 2, textColor);
				int sx = x + w - 24;
				int sy = y + (height - 9) / 2;
				round(g, sx, sy, 19, 9, on ? ForjaClientClient.theme() : 0xFF45404A);
				round(g, on ? sx + 11 : sx + 1, sy + 1, 7, 7, 0xFFFFFFFF);
			} else {
				g.centeredText(font, label, x + w / 2, y + (height - 8) / 2, textColor);
			}
		}
	}
}
