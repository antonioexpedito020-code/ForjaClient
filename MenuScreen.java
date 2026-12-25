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
		int i = 0;
		int y = Math.max(4, height / 2 - 90);
		for (String name : ForjaClientClient.OPTIONS.keySet()) {
			add(i % 2, y + i / 2 * 22, label(name), btn -> {
				ForjaClientClient.OPTIONS.put(name, !ForjaClientClient.OPTIONS.get(name));
				ForjaClientClient.save();
				btn.setMessage(label(name));
			});
			i++;
		}
		y += (i + 1) / 2 * 22 + 8;
		add(0, y, Component.literal("Ajustar HUD"), btn -> minecraft.gui.setScreen(new Adjust(this)));
		add(1, y, Component.literal("Apagar waypoints"), btn -> Waypoints.clear());
		add(0, y + 22, Component.literal("Fechar"), btn -> onClose());
	}

	private void add(int column, int y, Component text, Button.OnPress press) {
		addRenderableWidget(new ForjaTitleScreen.ForjaButton(width / 2 - 152 + column * 154, y, 150, 19, text, press));
	}

	private static Component label(String name) {
		return Component.literal(name + ": " + (ForjaClientClient.OPTIONS.get(name) ? "ligado" : "desligado"));
	}

	static final class Adjust extends Screen {
		private static int selected;
		private final Screen parent;

		Adjust(Screen parent) {
			super(Component.literal("Ajustar HUD"));
			this.parent = parent;
		}

		@Override
		protected void init() {
			var b = ForjaClientClient.BLOCKS[selected];
			int x = width / 2 - 100;
			int y = height / 2 - 60;
			add(x, y, 200, "Bloco: " + b.name, () -> selected = (selected + 1) % ForjaClientClient.BLOCKS.length);
			add(x, y + 22, 98, "Cor: " + ForjaClientClient.COLOR_NAMES[b.color],
					() -> b.color = (b.color + 1) % ForjaClientClient.COLORS.length);
			add(x + 102, y + 22, 98, "Tamanho: " + b.size + "%", () -> b.size = b.size >= 200 ? 50 : b.size + 25);
			add(x, y + 44, 98, "Fundo: " + (b.background ? "sim" : "não"), () -> b.background = !b.background);
			add(x + 102, y + 44, 98, "Restaurar", b::reset);
			add(x + 75, y + 70, 50, "Cima", () -> b.y = Math.max(0, b.y - 8));
			add(x + 20, y + 92, 50, "Esq.", () -> b.x = Math.max(0, b.x - 8));
			add(x + 130, y + 92, 50, "Dir.", () -> b.x = Math.min(width - 20, b.x + 8));
			add(x + 75, y + 114, 50, "Baixo", () -> b.y = Math.min(height - 20, b.y + 8));
			add(x, y + 140, 200, "Voltar", () -> minecraft.gui.setScreen(parent));
		}

		private void add(int x, int y, int w, String text, Runnable action) {
			addRenderableWidget(new ForjaTitleScreen.ForjaButton(x, y, w, 19, Component.literal(text), btn -> {
				action.run();
				ForjaClientClient.save();
				if (!text.equals("Voltar")) rebuildWidgets();
			}));
		}
	}

	// mapa grande: mostra a área já carregada pelo jogo; a cruz do centro marca onde criar o ponto
	static final class BigMap extends Screen {
		private static final int SIZE = 192;
		private final int[] pixels = new int[SIZE * SIZE];
		private int centerX, centerZ;
		private boolean started;

		BigMap() {
			super(Component.literal("Mapa"));
		}

		@Override
		protected void init() {
			if (!started) {
				started = true;
				centerX = minecraft.player.getBlockX();
				centerZ = minecraft.player.getBlockZ();
				scan();
			}
			int y = height - 22;
			String[] names = {"Oeste", "Norte", "Sul", "Leste", "Marcar centro", "Fechar"};
			Runnable[] actions = {() -> move(-32, 0), () -> move(0, -32), () -> move(0, 32), () -> move(32, 0),
					() -> Waypoints.addAt(centerX, centerZ), this::onClose};
			int w = Math.min(80, (width - 8) / names.length);
			for (int i = 0; i < names.length; i++) {
				Runnable action = actions[i];
				addRenderableWidget(new ForjaTitleScreen.ForjaButton((width - w * names.length) / 2 + i * w, y, w - 2, 19,
						Component.literal(names[i]), btn -> action.run()));
			}
		}

		private void move(int dx, int dz) {
			centerX += dx;
			centerZ += dz;
			scan();
		}

		private void scan() {
			var pos = new net.minecraft.core.BlockPos.MutableBlockPos();
			for (int dz = 0; dz < SIZE; dz++) {
				for (int dx = 0; dx < SIZE; dx++) {
					pixels[dz * SIZE + dx] = ForjaClientClient.colorAt(minecraft, pos,
							centerX - SIZE / 2 + dx, centerZ - SIZE / 2 + dz);
				}
			}
		}

		@Override
		public void extractBackground(net.minecraft.client.gui.GuiGraphicsExtractor g) {
			g.fill(0, 0, width, height, 0xE0101010);
			float scale = Math.max(0.5f, (height - 44) / (float) SIZE);
			g.pose().pushMatrix();
			g.pose().translate((width - SIZE * scale) / 2f, 16f);
			g.pose().scale(scale);
			for (int row = 0; row < SIZE; row++) {
				int start = 0;
				for (int col = 1; col <= SIZE; col++) {
					if (col == SIZE || pixels[row * SIZE + col] != pixels[row * SIZE + start]) {
						g.fill(start, row, col, row + 1, pixels[row * SIZE + start]);
						start = col;
					}
				}
			}
			for (int[] p : Waypoints.points()) {
				marker(g, p[0], p[1], p[2] == 1 ? 0xFFFF3030 : 0xFF30E0FF);
			}
			marker(g, minecraft.player.getBlockX(), minecraft.player.getBlockZ(), 0xFFFFFFFF);
			g.fill(SIZE / 2 - 5, SIZE / 2, SIZE / 2 + 6, SIZE / 2 + 1, 0xFFFFAA00);
			g.fill(SIZE / 2, SIZE / 2 - 5, SIZE / 2 + 1, SIZE / 2 + 6, 0xFFFFAA00);
			g.pose().popMatrix();
			g.centeredText(font, "X: " + centerX + "  Z: " + centerZ, width / 2, 4, 0xFFFFFFFF);
		}

		private void marker(net.minecraft.client.gui.GuiGraphicsExtractor g, int worldX, int worldZ, int color) {
			int x = worldX - centerX + SIZE / 2;
			int z = worldZ - centerZ + SIZE / 2;
			if (x < 2 || z < 2 || x > SIZE - 3 || z > SIZE - 3) return;
			g.fill(x - 3, z - 3, x + 4, z + 4, 0xFF000000);
			g.fill(x - 2, z - 2, x + 3, z + 3, color);
		}
	}
}
