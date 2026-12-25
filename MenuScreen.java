package com.example.client;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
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

	// editor do HUD: arraste os blocos com o mouse, a rodinha muda o tamanho
	static final class Adjust extends Screen {
		private final Screen parent;
		private ForjaClientClient.Block selected = ForjaClientClient.INFO;
		private boolean dragging;
		private double offsetX, offsetY;

		Adjust(Screen parent) {
			super(Component.literal("Ajustar HUD"));
			this.parent = parent;
		}

		@Override
		protected void init() {
			var b = selected;
			int x = width / 2 - 152;
			add(x, "Cor: " + ForjaClientClient.COLOR_NAMES[b.color],
					() -> b.color = (b.color + 1) % ForjaClientClient.COLORS.length);
			add(x + 77, "Fundo: " + (b.background ? "sim" : "não"), () -> b.background = !b.background);
			add(x + 154, "Restaurar", b::reset);
			addRenderableWidget(new ForjaTitleScreen.ForjaButton(x + 231, 22, 74, 19, Component.literal("Pronto"),
					btn -> onClose()));
		}

		private void add(int x, String text, Runnable action) {
			addRenderableWidget(new ForjaTitleScreen.ForjaButton(x, 22, 74, 19, Component.literal(text), btn -> {
				action.run();
				ForjaClientClient.save();
				rebuildWidgets();
			}));
		}

		private static boolean inside(ForjaClientClient.Block b, double x, double y) {
			return x >= b.x - 3 && y >= b.y - 3 && x <= b.x + b.w * b.size / 100.0 + 3 && y <= b.y + b.h * b.size / 100.0 + 3;
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			if (super.mouseClicked(event, doubleClick)) return true;
			for (var b : ForjaClientClient.BLOCKS) {
				if (inside(b, event.x(), event.y())) {
					selected = b;
					dragging = true;
					offsetX = event.x() - b.x;
					offsetY = event.y() - b.y;
					rebuildWidgets();
					return true;
				}
			}
			return false;
		}

		@Override
		public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
			if (!dragging) return super.mouseDragged(event, dx, dy);
			selected.x = (int) Math.clamp(event.x() - offsetX, 0, width - 10);
			selected.y = (int) Math.clamp(event.y() - offsetY, 0, height - 10);
			return true;
		}

		@Override
		public boolean mouseReleased(MouseButtonEvent event) {
			if (dragging) ForjaClientClient.save();
			dragging = false;
			return super.mouseReleased(event);
		}

		@Override
		public boolean mouseScrolled(double x, double y, double sideways, double amount) {
			selected.size = Math.clamp(selected.size + (amount > 0 ? 10 : -10), 50, 200);
			ForjaClientClient.save();
			return true;
		}

		@Override
		public void onClose() {
			ForjaClientClient.save();
			minecraft.gui.setScreen(parent);
		}

		@Override
		public void extractBackground(GuiGraphicsExtractor g) {
			g.fill(0, 0, width, height, 0x60000000);
			for (var b : ForjaClientClient.BLOCKS) {
				int color = b == selected ? 0xFFFFAA00 : 0x80FFFFFF;
				int x1 = b.x - 3;
				int y1 = b.y - 3;
				int x2 = b.x + b.w * b.size / 100 + 3;
				int y2 = b.y + b.h * b.size / 100 + 3;
				g.fill(x1, y1, x2, y1 + 1, color);
				g.fill(x1, y2 - 1, x2, y2, color);
				g.fill(x1, y1, x1 + 1, y2, color);
				g.fill(x2 - 1, y1, x2, y2, color);
			}
			g.centeredText(font, selected.name + " " + selected.size + "%  |  arraste para mover, rodinha para o tamanho",
					width / 2, 8, 0xFFFFFFFF);
		}
	}

	// mapa grande: arraste para mover, rodinha para zoom, clique cria waypoint, botão direito apaga
	static final class BigMap extends Screen {
		private static final int SIZE = 192;
		private final int[] pixels = new int[SIZE * SIZE];
		private int centerX, centerZ;
		private int zoom = 1; // blocos por pixel
		private double dragX, dragY;
		private boolean started, moved;

		BigMap() {
			super(Component.literal("Mapa"));
		}

		@Override
		protected void init() {
			if (started) return;
			started = true;
			centerX = minecraft.player.getBlockX();
			centerZ = minecraft.player.getBlockZ();
			scan();
		}

		private void scan() {
			var pos = new BlockPos.MutableBlockPos();
			for (int dz = 0; dz < SIZE; dz++) {
				for (int dx = 0; dx < SIZE; dx++) {
					pixels[dz * SIZE + dx] = ForjaClientClient.colorAt(minecraft, pos,
							centerX + (dx - SIZE / 2) * zoom, centerZ + (dz - SIZE / 2) * zoom);
				}
			}
		}

		private float scale() {
			return Math.max(0.5f, (height - 34) / (float) SIZE);
		}

		private int worldX(double mouseX) {
			return centerX + (int) Math.floor((mouseX - width / 2.0) / scale() * zoom);
		}

		private int worldZ(double mouseY) {
			return centerZ + (int) Math.floor((mouseY - 16 - SIZE * scale() / 2) / scale() * zoom);
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			dragX = 0;
			dragY = 0;
			moved = false;
			return true;
		}

		@Override
		public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
			dragX += dx;
			dragY += dy;
			if (Math.abs(dragX) + Math.abs(dragY) > 3) moved = true;
			return true;
		}

		@Override
		public boolean mouseReleased(MouseButtonEvent event) {
			if (moved) {
				centerX -= (int) (dragX / scale() * zoom);
				centerZ -= (int) (dragY / scale() * zoom);
				scan();
			} else {
				int x = worldX(event.x());
				int z = worldZ(event.y());
				if (event.button() == 1) Waypoints.removeNear(x, z, 5 * zoom);
				else if (event.button() == 0) Waypoints.addAt(x, z);
			}
			dragX = 0;
			dragY = 0;
			moved = false;
			return true;
		}

		@Override
		public boolean mouseScrolled(double x, double y, double sideways, double amount) {
			zoom = amount > 0 ? Math.max(1, zoom / 2) : Math.min(4, zoom * 2);
			scan();
			return true;
		}

		@Override
		public void extractBackground(GuiGraphicsExtractor g) {
			g.fill(0, 0, width, height, 0xF0101010);
			float scale = scale();
			g.pose().pushMatrix();
			g.pose().translate((width - SIZE * scale) / 2f + (float) dragX, 16f + (float) dragY);
			g.pose().scale(scale);
			g.fill(-2, -2, SIZE + 2, SIZE + 2, 0xFFFFAA00);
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
			g.pose().popMatrix();
			g.fill(0, 0, width, 14, 0xF0101010);
			g.fill(0, height - 14, width, height, 0xF0101010);
			g.centeredText(font, "X: " + centerX + "  Z: " + centerZ + "  |  zoom 1:" + zoom, width / 2, 3, 0xFFFFFFFF);
			g.centeredText(font, "Arraste: mover  |  Rodinha: zoom  |  Clique: marcar  |  Direito: apagar  |  Esc: sair",
					width / 2, height - 11, 0xFFAAAAAA);
		}

		private void marker(GuiGraphicsExtractor g, int worldX, int worldZ, int color) {
			int x = Math.floorDiv(worldX - centerX, zoom) + SIZE / 2;
			int z = Math.floorDiv(worldZ - centerZ, zoom) + SIZE / 2;
			if (x < 2 || z < 2 || x > SIZE - 3 || z > SIZE - 3) return;
			g.fill(x - 3, z - 3, x + 4, z + 4, 0xFF000000);
			g.fill(x - 2, z - 2, x + 3, z + 3, color);
		}
	}
}
