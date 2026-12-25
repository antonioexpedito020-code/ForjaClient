package com.example.client;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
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

	// mapa em tela cheia: arraste o terreno, rodinha dá zoom, dois cliques marcam, botão direito apaga
	static final class BigMap extends Screen {
		private final MapView view = new MapView("bigmap", false);
		private double centerX, centerZ, zoom = 2;
		private boolean started, follow = true;

		BigMap() {
			super(Component.literal("Mapa"));
		}

		@Override
		protected void init() {
			if (!started) {
				started = true;
				centerX = minecraft.player.getX();
				centerZ = minecraft.player.getZ();
			}
			int x = width - 84;
			button(x, 24, "Meu local", () -> follow = true);
			button(x, 46, "Zoom +", () -> zoom = Math.min(8, zoom * 2));
			button(x, 68, "Zoom -", () -> zoom = Math.max(0.5, zoom / 2));
			button(x, 90, "Fechar", this::onClose);
		}

		private void button(int x, int y, String text, Runnable action) {
			addRenderableWidget(new ForjaTitleScreen.ForjaButton(x, y, 78, 19, Component.literal(text), btn -> action.run()));
		}

		private int screenX(double worldX) {
			return width / 2 + (int) Math.round((worldX - centerX) * zoom);
		}

		private int screenY(double worldZ) {
			return height / 2 + (int) Math.round((worldZ - centerZ) * zoom);
		}

		private Waypoints.Point under(double x, double y) {
			for (var p : Waypoints.points()) {
				if (Math.abs(screenX(p.x() + 0.5) - x) <= 7 && Math.abs(screenY(p.z() + 0.5) - y) <= 7) return p;
			}
			return null;
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			if (super.mouseClicked(event, doubleClick)) return true;
			if (event.button() == 1) {
				var p = under(event.x(), event.y());
				if (p != null) Waypoints.remove(p);
			} else if (event.button() == 0 && doubleClick) {
				Waypoints.addAt((int) Math.floor(centerX + (event.x() - width / 2.0) / zoom),
						(int) Math.floor(centerZ + (event.y() - height / 2.0) / zoom));
			}
			return true;
		}

		@Override
		public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
			follow = false;
			centerX -= dx / zoom;
			centerZ -= dy / zoom;
			return true;
		}

		@Override
		public boolean mouseScrolled(double x, double y, double sideways, double amount) {
			double next = Math.clamp(amount > 0 ? zoom * 2 : zoom / 2, 0.5, 8);
			// o ponto debaixo do mouse continua no mesmo lugar
			centerX += (x - width / 2.0) * (1 / zoom - 1 / next);
			centerZ += (y - height / 2.0) * (1 / zoom - 1 / next);
			zoom = next;
			follow = false;
			return true;
		}

		@Override
		public void onClose() {
			MapData.save();
			super.onClose();
		}

		@Override
		public void extractBackground(GuiGraphicsExtractor g) {
			if (follow) {
				centerX = minecraft.player.getX();
				centerZ = minecraft.player.getZ();
			}
			view.draw(g, 0, 0, width, height, centerX, centerZ, zoom);
			for (var p : Waypoints.points()) {
				int x = screenX(p.x() + 0.5);
				int y = screenY(p.z() + 0.5);
				Waypoints.diamond(g, x, y, 5, p.color());
				g.centeredText(font, p.name(), x, y + 8, 0xFFFFFFFF);
			}
			Waypoints.diamond(g, screenX(minecraft.player.getX()), screenY(minecraft.player.getZ()), 4, 0xFFFFFFFF);
			g.fill(0, 0, width, 16, 0xC0101014);
			g.fill(0, height - 16, width, height, 0xC0101014);
			g.centeredText(font, "X: " + (int) Math.floor(centerX) + "  Z: " + (int) Math.floor(centerZ), width / 2, 4, 0xFFFFAA00);
			g.centeredText(font, "Arraste: mover | Rodinha: zoom | Dois cliques: marcar | Direito no ponto: apagar",
					width / 2, height - 12, 0xFFCCCCCC);
		}
	}
}
