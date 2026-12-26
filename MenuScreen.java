package com.example.client;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class MenuScreen extends Screen {
	private static final String[] TABS = {"HUD", "Mapa", "Visual"};
	private static int tab;
	private int slot;

	public MenuScreen() {
		super(Component.literal("ForjaClient"));
	}

	@Override
	protected void init() {
		for (int i = 0; i < TABS.length; i++) {
			int index = i;
			addRenderableWidget(new ForjaTitleScreen.ForjaButton(width / 2 - 152 + i * 77, 34, 74, 19,
					Component.literal(TABS[i]), btn -> {
						tab = index;
						rebuildWidgets();
					}));
		}
		addRenderableWidget(new ForjaTitleScreen.ForjaButton(width / 2 + 79, 34, 74, 19, Component.literal("Waypoints"),
				btn -> minecraft.gui.setScreen(new Manager(this))));
		slot = 0;
		if (tab == 0) {
			for (String name : ForjaClientClient.OPTIONS.keySet()) {
				if (!name.equals("Minimapa") && !name.equals("Menu Forja")) toggle(ForjaClientClient.OPTIONS, name);
			}
			item("Ajustar HUD", () -> minecraft.gui.setScreen(new Adjust(this)));
		} else if (tab == 1) {
			toggle(ForjaClientClient.OPTIONS, "Minimapa");
			for (String name : ForjaClientClient.MAP_OPTIONS.keySet()) toggle(ForjaClientClient.MAP_OPTIONS, name);
			item("Zoom: " + ForjaClientClient.miniZoom + "x", () -> ForjaClientClient.miniZoom =
					ForjaClientClient.miniZoom >= 2 ? 0.5 : ForjaClientClient.miniZoom * 2);
		} else {
			toggle(ForjaClientClient.OPTIONS, "Menu Forja");
			item("Tema: " + ForjaClientClient.THEME_NAMES[ForjaClientClient.themeIndex], () ->
					ForjaClientClient.themeIndex = (ForjaClientClient.themeIndex + 1) % ForjaClientClient.THEMES.length);
		}
		addRenderableWidget(new ForjaTitleScreen.ForjaButton(width / 2 - 75, height - 26, 150, 19,
				Component.literal("Fechar"), btn -> onClose()));
	}

	private void toggle(java.util.Map<String, Boolean> options, String name) {
		item(name + ": " + (options.get(name) ? "ligado" : "desligado"), () -> options.put(name, !options.get(name)));
	}

	private void item(String text, Runnable action) {
		addRenderableWidget(new ForjaTitleScreen.ForjaButton(width / 2 - 152 + slot % 2 * 154, 62 + slot / 2 * 22, 150, 19,
				Component.literal(text), btn -> {
					action.run();
					ForjaClientClient.save();
					if (minecraft.gui.screen() == this) rebuildWidgets();
				}));
		slot++;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		g.fill(0, 0, width, height, 0x90000000);
		g.fill(width / 2 - 162, 12, width / 2 + 163, height - 4, 0xE0121014);
		g.fill(width / 2 - 162, 12, width / 2 + 163, 14, ForjaClientClient.theme());
		g.fill(width / 2 - 152 + tab * 77, 55, width / 2 - 78 + tab * 77, 57, ForjaClientClient.theme());
		g.centeredText(font, "FORJA CLIENT", width / 2, 21, ForjaClientClient.theme());
	}

	static final class NewWaypoint extends Screen {
		private final Screen parent;
		private final int x, y, z;
		private EditBox name;
		private String typed = "";
		private int color;

		NewWaypoint(Screen parent, int x, int y, int z) {
			super(Component.literal("Novo waypoint"));
			this.parent = parent;
			this.x = x;
			this.y = y;
			this.z = z;
		}

		@Override
		protected void init() {
			int left = width / 2 - 90;
			int top = height / 2 - 30;
			name = new EditBox(font, left, top, 180, 19, Component.literal("Nome"));
			name.setMaxLength(24);
			name.setValue(typed);
			addRenderableWidget(name);
			setInitialFocus(name);
			addRenderableWidget(new ForjaTitleScreen.ForjaButton(left, top + 24, 180, 19, Component.literal("Mudar cor"),
					btn -> color = (color + 1) % Waypoints.PALETTE.length));
			addRenderableWidget(new ForjaTitleScreen.ForjaButton(left, top + 48, 88, 19, Component.literal("Criar"), btn -> {
				typed = name.getValue();
				Waypoints.create(typed, color, x, y, z);
				onClose();
			}));
			addRenderableWidget(new ForjaTitleScreen.ForjaButton(left + 92, top + 48, 88, 19, Component.literal("Cancelar"),
					btn -> onClose()));
		}

		@Override
		public void onClose() {
			minecraft.gui.setScreen(parent);
		}

		@Override
		public void extractBackground(GuiGraphicsExtractor g) {
			g.fill(0, 0, width, height, 0xB0000000);
			g.centeredText(font, "NOVO WAYPOINT  " + x + " " + y + " " + z, width / 2, height / 2 - 46, ForjaClientClient.theme());
			g.fill(width / 2 + 96, height / 2 - 6, width / 2 + 112, height / 2 + 13, Waypoints.PALETTE[color]);
		}
	}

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
			selected.x = snap((int) (event.x() - offsetX), selected.w * selected.size / 100, width);
			selected.y = snap((int) (event.y() - offsetY), selected.h * selected.size / 100, height);
			return true;
		}

		// alinha nas bordas e no meio da tela
		private static int snap(int value, int size, int screen) {
			for (int guide : new int[] {4, (screen - size) / 2, screen - size - 4}) {
				if (Math.abs(value - guide) < 6) return Math.max(0, guide);
			}
			return Math.clamp(value / 2 * 2, 0, screen - 10);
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
				int color = b == selected ? ForjaClientClient.theme() : 0x80FFFFFF;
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
		private final MapView view = new MapView(false, -6000);
		private double centerX, centerZ, zoom = 2, target = 2;
		private double mouseX, mouseY;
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
			button(x, 46, "Zoom +", () -> target = Math.min(8, target * 2));
			button(x, 68, "Zoom -", () -> target = Math.max(0.5, target / 2));
			button(x, 90, "Waypoints", () -> minecraft.gui.setScreen(new Manager(this)));
			button(x, 112, "Exibir", () -> minecraft.gui.setScreen(new MapSettings(this)));
			button(x, 134, "Fechar", this::onClose);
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
				minecraft.gui.setScreen(new NewWaypoint(this, (int) Math.floor(centerX + (event.x() - width / 2.0) / zoom),
						minecraft.player.getBlockY(), (int) Math.floor(centerZ + (event.y() - height / 2.0) / zoom)));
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
			mouseX = x;
			mouseY = y;
			target = Math.clamp(amount > 0 ? target * 2 : target / 2, 0.5, 8);
			return true;
		}

		@Override
		public void mouseMoved(double x, double y) {
			mouseX = x;
			mouseY = y;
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
			if (zoom != target) {
				double next = Math.abs(target - zoom) < 0.02 ? target : zoom + (target - zoom) * 0.25;
				// o ponto sob o mouse fica parado durante o zoom
				if (!follow) {
					centerX += (mouseX - width / 2.0) * (1 / zoom - 1 / next);
					centerZ += (mouseY - height / 2.0) * (1 / zoom - 1 / next);
				}
				zoom = next;
			}
			view.draw(g, 0, 0, width, height, centerX, centerZ, zoom);
			var used = new java.util.ArrayList<int[]>();
			for (var p : Waypoints.points()) {
				if (!p.visible()) continue;
				int x = screenX(p.x() + 0.5);
				int y = screenY(p.z() + 0.5);
				Waypoints.diamond(g, x, y, 5, p.color());
				int half = font.width(p.name()) / 2;
				int textY = y + 8;
				for (int[] box : used) {
					if (Math.abs(box[0] - x) < box[2] + half && Math.abs(box[1] - textY) < 10) textY = box[1] + 10;
				}
				used.add(new int[] {x, textY, half});
				g.centeredText(font, p.name(), x, textY, 0xFFFFFFFF);
			}
			Radar.draw(g, (wx, wz) -> {
				int x = screenX(wx);
				int y = screenY(wz);
				return x < 0 || y < 0 || x > width || y > height ? null : new int[] {x, y};
			});
			Waypoints.diamond(g, screenX(minecraft.player.getX()), screenY(minecraft.player.getZ()), 4, 0xFFFFFFFF);
			g.fill(0, 0, width, 16, 0xC0101014);
			g.fill(0, height - 16, width, height, 0xC0101014);
			g.centeredText(font, "X: " + (int) Math.floor(centerX + (mouseX - width / 2.0) / zoom)
					+ "  Z: " + (int) Math.floor(centerZ + (mouseY - height / 2.0) / zoom), width / 2, 4, ForjaClientClient.theme());
			g.centeredText(font, "Arraste: mover | Rodinha: zoom | Dois cliques: marcar | Direito no ponto: apagar",
					width / 2, height - 12, 0xFFCCCCCC);
		}
	}

	// lista de waypoints: renomear (Salvar), trocar cor, esconder ou apagar
	static final class Manager extends Screen {
		private static final int ROWS = 7;
		private final Screen parent;
		private int page;
		private String confirm;
		private java.util.List<Waypoints.Point> list = java.util.List.of();

		Manager(Screen parent) {
			super(Component.literal("Waypoints"));
			this.parent = parent;
		}

		@Override
		protected void init() {
			var player = minecraft.player;
			list = Waypoints.points().stream().sorted(java.util.Comparator.comparingDouble(
					(Waypoints.Point p) -> Math.hypot(p.x() - player.getX(), p.z() - player.getZ()))).toList();
			var points = list;
			int pages = Math.max(1, (points.size() + ROWS - 1) / ROWS);
			page = Math.min(page, pages - 1);
			int x = width / 2 - 160;
			int y = 28;
			for (int i = page * ROWS; i < Math.min(points.size(), (page + 1) * ROWS); i++) {
				var p = points.get(i);
				EditBox name = new EditBox(font, x, y, 130, 19, Component.literal("Nome"));
				name.setMaxLength(24);
				name.setValue(p.name());
				addRenderableWidget(name);
				button(x + 134, y, 44, "Salvar", () -> Waypoints.edit(p, name.getValue(), p.colorIndex(), p.visible()));
				button(x + 180, y, 40, "Cor", () -> Waypoints.edit(p, name.getValue(),
						(p.colorIndex() + 1) % Waypoints.PALETTE.length, p.visible()));
				button(x + 222, y, 50, p.visible() ? "Ocultar" : "Mostrar",
						() -> Waypoints.edit(p, name.getValue(), p.colorIndex(), !p.visible()));
				button(x + 274, y, 46, p.key().equals(confirm) ? "Certeza?" : "Apagar", () -> {
					if (p.key().equals(confirm)) Waypoints.remove(p);
					else confirm = p.key();
				});
				y += 22;
			}
			button(x, height - 24, 70, "Anterior", () -> page = Math.max(0, page - 1));
			button(x + 74, height - 24, 70, "Próxima", () -> page++);
			button(x + 148, height - 24, 90, "Marcar aqui", () -> minecraft.gui.setScreen(new NewWaypoint(this,
					minecraft.player.getBlockX(), minecraft.player.getBlockY(), minecraft.player.getBlockZ())));
			addRenderableWidget(new ForjaTitleScreen.ForjaButton(x + 242, height - 24, 78, 19, Component.literal("Voltar"),
					btn -> onClose()));
		}

		private void button(int x, int y, int w, String text, Runnable action) {
			addRenderableWidget(new ForjaTitleScreen.ForjaButton(x, y, w, 19, Component.literal(text), btn -> {
				action.run();
				if (minecraft.gui.screen() == this) rebuildWidgets();
			}));
		}

		@Override
		public void onClose() {
			minecraft.gui.setScreen(parent);
		}

		@Override
		public void extractBackground(GuiGraphicsExtractor g) {
			g.fill(0, 0, width, height, 0xE0101014);
			var points = list;
			g.centeredText(font, "WAYPOINTS (" + points.size() + ")", width / 2, 10, ForjaClientClient.theme());
			for (int i = page * ROWS; i < Math.min(points.size(), (page + 1) * ROWS); i++) {
				var p = points.get(i);
				int y = 28 + (i - page * ROWS) * 22;
				g.fill(width / 2 - 168, y, width / 2 - 163, y + 19, p.color());
				g.text(font, p.x() + " " + p.y() + " " + p.z(), width / 2 + 166, y + 6, 0xFFAAAAAA);
			}
		}
	}

	static final class MapSettings extends Screen {
		private final Screen parent;

		MapSettings(Screen parent) {
			super(Component.literal("Opções do mapa"));
			this.parent = parent;
		}

		@Override
		protected void init() {
			int y = height / 2 - 80;
			for (String name : ForjaClientClient.MAP_OPTIONS.keySet()) {
				button(y, name + ": " + (ForjaClientClient.MAP_OPTIONS.get(name) ? "sim" : "não"),
						() -> ForjaClientClient.MAP_OPTIONS.put(name, !ForjaClientClient.MAP_OPTIONS.get(name)));
				y += 22;
			}
			button(y, "Zoom do minimapa: " + ForjaClientClient.miniZoom + "x", () -> ForjaClientClient.miniZoom =
					ForjaClientClient.miniZoom >= 2 ? 0.5 : ForjaClientClient.miniZoom * 2);
			addRenderableWidget(new ForjaTitleScreen.ForjaButton(width / 2 - 90, y + 26, 180, 19,
					Component.literal("Voltar"), btn -> onClose()));
		}

		private void button(int y, String text, Runnable action) {
			addRenderableWidget(new ForjaTitleScreen.ForjaButton(width / 2 - 90, y, 180, 19, Component.literal(text), btn -> {
				action.run();
				ForjaClientClient.save();
				rebuildWidgets();
			}));
		}

		@Override
		public void onClose() {
			minecraft.gui.setScreen(parent);
		}

		@Override
		public void extractBackground(GuiGraphicsExtractor g) {
			g.fill(0, 0, width, height, 0xE0101014);
			g.centeredText(font, "O QUE APARECE NO MAPA", width / 2, height / 2 - 96, ForjaClientClient.theme());
		}
	}
}
