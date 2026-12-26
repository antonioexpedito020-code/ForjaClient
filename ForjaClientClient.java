package com.example.client;

import com.example.ForjaClient;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

public class ForjaClientClient implements ClientModInitializer {
	static final Map<String, Boolean> OPTIONS = new LinkedHashMap<>();
	static final Map<String, Boolean> MAP_OPTIONS = new LinkedHashMap<>();
	static double miniZoom = 1;
	static final int[] THEMES = {0xFFFFAA00, 0xFF3FA9FF, 0xFF4ADE6A, 0xFFB56CFF, 0xFFFF4D5E};
	static final String[] THEME_NAMES = {"Forja", "Gelo", "Esmeralda", "Ametista", "Rubi"};
	static int themeIndex;

	static int theme() {
		return THEMES[themeIndex];
	}
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("forjaclient.properties");
	private static final ArrayDeque<Long> LEFT = new ArrayDeque<>();
	private static final ArrayDeque<Long> RIGHT = new ArrayDeque<>();
	private static boolean leftWas;
	private static boolean rightWas;
	private static Integer normalFov;

	static final int[] COLORS = {0xFFFFFFFF, theme(), 0xFF55FF55, 0xFF55FFFF, 0xFFFF5555, 0xFFFF55FF, 0xFFFFFF55};
	static final String[] COLOR_NAMES = {"Branco", "Laranja", "Verde", "Ciano", "Vermelho", "Rosa", "Amarelo"};

	// cada bloco do HUD tem posição, cor, tamanho (%) e fundo próprios
	static final class Block {
		final String name;
		final int startX, startY;
		int x, y, color, size = 100;
		int w = 60, h = 20; // área ocupada, usada para arrastar
		boolean background;

		Block(String name, int x, int y) {
			this.name = name;
			startX = this.x = x;
			startY = this.y = y;
		}

		void reset() {
			x = startX;
			y = startY;
			color = 0;
			size = 100;
			background = false;
		}
	}

	static final Block INFO = new Block("Informações", 4, 4);
	static final Block KEYS = new Block("Teclas", 4, 72);
	static final Block ARMOR = new Block("Armadura e itens", -1, -1);
	static final Block POINTS = new Block("Waypoints", 180, 4);
	static final Block MAP = new Block("Minimapa", 320, 4);
	static final Block[] BLOCKS = {INFO, KEYS, ARMOR, MAP};

	private static final int MAP_SIZE = 90;
	private static final MapView MINIMAP = new MapView(true, -5000);

	@Override
	public void onInitializeClient() {
		for (String name : new String[] {"FPS", "Coordenadas", "Direção", "Ping", "Teclas", "Armadura", "Sprint automático", "Waypoints", "Minimapa", "Efeitos", "Menu Forja"}) OPTIONS.put(name, true);
		for (String name : new String[] {"Jogadores", "Nomes", "Monstros", "Animais", "Itens", "Coordenadas", "Girar", "Caverna"}) {
			MAP_OPTIONS.put(name, !name.equals("Itens") && !name.equals("Girar") && !name.equals("Caverna"));
		}
		load();

		KeyMapping.Category category = KeyMapping.Category.register(ForjaClient.id("main"));
		KeyMapping menu = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.forjaclient.menu", InputConstants.KEY_RSHIFT, category));

		KeyMapping zoom = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("Zoom", InputConstants.KEY_C, category));

		KeyMapping waypoint = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("Marcar waypoint", InputConstants.KEY_B, category));

		KeyMapping bigMap = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("Mapa grande", InputConstants.KEY_M, category));

		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (screen instanceof SelectWorldScreen || screen instanceof JoinMultiplayerScreen) {
				ScreenEvents.afterBackground(screen).register((s, g) -> ForjaTitleScreen.background(g, s.width, s.height));
			}
		});

		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (screen instanceof PauseScreen) {
				ScreenEvents.afterBackground(screen).register((s, g) -> {
					g.fillGradient(0, 0, s.width, s.height, 0x400A0B1A, 0xB04A1C0C);
					g.fill(0, s.height - 18, s.width, s.height, 0xC0101014);
					g.fill(0, s.height - 19, s.width, s.height - 18, theme());
					g.centeredText(client.font, "FORJA CLIENT", s.width / 2, s.height - 13, theme());
				});
			}
		});

		// pinta os botões do jogo por cima; o clique continua sendo o do botão original
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (screen instanceof PauseScreen || screen instanceof SelectWorldScreen || screen instanceof JoinMultiplayerScreen) {
				ScreenEvents.afterExtract(screen).register((s, g) -> {
					for (var widget : Screens.getWidgets(s)) {
						if (widget instanceof Button button && button.visible) {
							if (button.getWidth() >= 60) skin(g, button);
							else outline(g, button.getX(), button.getY(), button.getWidth(), button.getHeight(),
									button.isHovered() ? 0xFFFFB02E : 0xFF8A5530);
						} else if (s instanceof PauseScreen && widget instanceof StringWidget title) {
							int x = title.getX(), y = title.getY(), tw = title.getWidth(), th = title.getHeight();
							g.fill(x - 10, y - 4, x + tw + 10, y + th + 4, 0xF0181216);
							outline(g, x - 10, y - 4, tw + 20, th + 8, theme());
							g.centeredText(client.font, title.getMessage().getString(), x + tw / 2, y + (th - 8) / 2, theme());
						}
					}
				});
			}
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (bigMap.consumeClick()) {
				if (client.player != null) client.gui.setScreen(new MenuScreen.BigMap());
			}
			if (OPTIONS.get("Menu Forja") && client.gui.screen() instanceof TitleScreen) {
				client.gui.setScreen(new ForjaTitleScreen());
			}
			while (waypoint.consumeClick()) {
				if (client.player != null) client.gui.setScreen(new MenuScreen.NewWaypoint(null,
						client.player.getBlockX(), client.player.getBlockY(), client.player.getBlockZ()));
			}
			if (client.level != null) Waypoints.tick();
			MapData.tick(client);
			if (zoom.isDown() && normalFov == null) {
				normalFov = client.options.fov().get();
				client.options.fov().set(30);
			} else if (!zoom.isDown() && normalFov != null) {
				client.options.fov().set(normalFov);
				normalFov = null;
			}
			var player = client.player;
			if (player != null && OPTIONS.get("Sprint automático") && client.options.keyUp.isDown()
					&& !player.isShiftKeyDown() && !player.isUsingItem() && !player.horizontalCollision
					&& player.getFoodData().getFoodLevel() > 6) {
				player.setSprinting(true);
			}
			while (menu.consumeClick()) client.gui.setScreen(new MenuScreen());
		});

		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, ForjaClient.id("hud"), ForjaClientClient::draw);
	}

	private static void skin(GuiGraphicsExtractor g, Button button) {
		int x = button.getX(), y = button.getY(), w = button.getWidth(), h = button.getHeight();
		boolean over = button.active && (button.isHovered() || button.isFocused());
		g.fill(x, y, x + w, y + h, over ? 0xFFFFB02E : 0xFF5C3A28);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF181216);
		g.fillGradient(x + 2, y + 2, x + w - 2, y + h - 2, over ? 0xC0C85000 : 0x30C85000, over ? 0x80702000 : 0x18702000);
		g.fill(x, y, x + 3, y + h, theme());
		var font = Minecraft.getInstance().font;
		String text = button.getMessage().getString();
		if (font.width(text) > w - 10) text = font.plainSubstrByWidth(text, w - 16) + "...";
		g.centeredText(font, text, x + w / 2, y + (h - 8) / 2, !button.active ? 0xFF777777 : over ? 0xFFFFE08A : 0xFFFFFFFF);
	}

	private static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		g.fill(x, y, x + w, y + 1, color);
		g.fill(x, y + h - 1, x + w, y + h, color);
		g.fill(x, y + 1, x + 1, y + h - 1, color);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
	}

	private static void load() {
		if (!Files.exists(FILE)) return;
		Properties saved = new Properties();
		try (var in = Files.newInputStream(FILE)) {
			saved.load(in);
		} catch (IOException e) {
			ForjaClient.LOGGER.warn("Não consegui ler as opções", e);
		}
		OPTIONS.replaceAll((name, on) -> Boolean.parseBoolean(saved.getProperty(name, on.toString())));
		MAP_OPTIONS.replaceAll((name, on) -> Boolean.parseBoolean(saved.getProperty("mapa." + name, on.toString())));
		miniZoom = switch (saved.getProperty("mapa.zoom", "1.0")) {
			case "0.5" -> 0.5;
			case "2.0" -> 2;
			default -> 1;
		};
		try {
			themeIndex = Math.floorMod(Integer.parseInt(saved.getProperty("tema", "0")), THEMES.length);
		} catch (NumberFormatException e) {
			themeIndex = 0;
		}
		for (Block b : BLOCKS) {
			String[] v = saved.getProperty("bloco." + b.name, "").split(",");
			if (v.length != 5) continue;
			try {
				b.x = Integer.parseInt(v[0]);
				b.y = Integer.parseInt(v[1]);
				b.color = Math.floorMod(Integer.parseInt(v[2]), COLORS.length);
				b.size = Integer.parseInt(v[3]);
				b.background = Boolean.parseBoolean(v[4]);
			} catch (NumberFormatException e) {
				b.reset();
			}
		}
	}

	static void save() {
		Properties saved = new Properties();
		OPTIONS.forEach((name, on) -> saved.setProperty(name, on.toString()));
		MAP_OPTIONS.forEach((name, on) -> saved.setProperty("mapa." + name, on.toString()));
		saved.setProperty("tema", Integer.toString(themeIndex));
		saved.setProperty("mapa.zoom", Double.toString(miniZoom));
		for (Block b : BLOCKS) {
			saved.setProperty("bloco." + b.name, b.x + "," + b.y + "," + b.color + "," + b.size + "," + b.background);
		}
		try (var out = Files.newOutputStream(FILE)) {
			saved.store(out, "ForjaClient");
		} catch (IOException e) {
			ForjaClient.LOGGER.warn("Não consegui salvar as opções", e);
		}
	}

	private static void draw(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		if (OPTIONS.get("Waypoints")) Waypoints.drawInWorld(g);

		List<String> info = new ArrayList<>();
		if (OPTIONS.get("FPS")) info.add("FPS: " + mc.getFps());
		if (OPTIONS.get("Coordenadas")) {
			info.add(String.format("XYZ: %.1f / %.1f / %.1f", mc.player.getX(), mc.player.getY(), mc.player.getZ()));
		}
		if (OPTIONS.get("Direção")) {
			String dir = switch (mc.player.getDirection()) {
				case NORTH -> "Norte (-Z)";
				case SOUTH -> "Sul (+Z)";
				case EAST -> "Leste (+X)";
				case WEST -> "Oeste (-X)";
				default -> "-";
			};
			info.add("Direção: " + dir);
		}
		if (OPTIONS.get("Ping")) info.add(Ping.text());
		if (OPTIONS.get("Efeitos")) {
			for (var effect : mc.player.getActiveEffects()) {
				String time = effect.isInfiniteDuration() ? "∞"
						: String.format("%d:%02d", effect.getDuration() / 1200, effect.getDuration() / 20 % 60);
				info.add(effect.getEffect().value().getDisplayName().getString() + " " + (effect.getAmplifier() + 1) + " - " + time);
			}
		}
		text(g, INFO, info);

		if (OPTIONS.get("Armadura")) armor(g);

		if (OPTIONS.get("Minimapa")) minimap(g);

		long now = System.currentTimeMillis();
		boolean left = mc.options.keyAttack.isDown();
		boolean right = mc.options.keyUse.isDown();
		if (left && !leftWas) LEFT.add(now);
		if (right && !rightWas) RIGHT.add(now);
		leftWas = left;
		rightWas = right;
		while (!LEFT.isEmpty() && now - LEFT.peek() > 1000) LEFT.poll();
		while (!RIGHT.isEmpty() && now - RIGHT.peek() > 1000) RIGHT.poll();

		if (OPTIONS.get("Teclas")) {
			KEYS.w = 64;
			KEYS.h = 86;
			begin(g, KEYS);
			key(g, "W", 22, 0, 20, mc.options.keyUp.isDown());
			key(g, "A", 0, 22, 20, mc.options.keyLeft.isDown());
			key(g, "S", 22, 22, 20, mc.options.keyDown.isDown());
			key(g, "D", 44, 22, 20, mc.options.keyRight.isDown());
			key(g, "E " + LEFT.size(), 0, 44, 31, left);
			key(g, "D " + RIGHT.size(), 33, 44, 31, right);
			key(g, "Espaço", 0, 66, 64, mc.options.keyJump.isDown());
			g.pose().popMatrix();
		}
	}

	// ícone de cada peça com o que resta de durabilidade ao lado (verde, amarelo ou vermelho)
	private static void armor(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (ARMOR.x < 0) {
			ARMOR.x = g.guiWidth() / 2 + 96;
			ARMOR.y = g.guiHeight() - 72;
		}
		ARMOR.w = 66;
		ARMOR.h = 68;
		begin(g, ARMOR);
		int y = 0;
		for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
				EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND}) {
			ItemStack item = mc.player.getItemBySlot(slot);
			if (item.isEmpty()) continue;
			if (ARMOR.background) panel(g, -2, y - 1, 68, 17);
			g.item(item, 0, y);
			if (item.isDamageableItem()) {
				int max = item.getMaxDamage();
				int left = max - item.getDamageValue();
				int color = left * 2 > max ? 0xFF55FF55 : left * 5 > max ? 0xFFFFFF55 : 0xFFFF5555;
				g.text(mc.font, left + "/" + max, 20, y, color);
				g.fill(20, y + 11, 60, y + 13, 0xFF333333);
				g.fill(20, y + 11, 20 + 40 * left / max, y + 13, color);
			} else {
				g.text(mc.font, "x" + item.getCount(), 20, y + 4, COLORS[ARMOR.color]);
			}
			y += 17;
		}
		g.pose().popMatrix();
	}

	private static void minimap(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		MAP.w = MAP_SIZE;
		MAP.h = MAP_SIZE;
		begin(g, MAP);
		int r = MAP_SIZE / 2;
		disc(g, r, r + 4, 0xB0000000);
		disc(g, r, r + 2, COLORS[MAP.color]);
		double px = mc.player.getX();
		double pz = mc.player.getZ();
		disc(g, r, r, 0xFF15151B);
		// com "Girar", o que está à sua frente fica sempre em cima
		float angle = MAP_OPTIONS.get("Girar") ? (float) Math.toRadians(180 - mc.player.getYRot()) : 0f;
		double cos = Math.cos(angle), sin = Math.sin(angle);
		g.pose().pushMatrix();
		g.pose().translate((float) r, (float) r);
		g.pose().rotate(angle);
		g.pose().translate((float) -r, (float) -r);
		MINIMAP.draw(g, 0, 0, MAP_SIZE, MAP_SIZE, px, pz, miniZoom);
		g.pose().popMatrix();
		Radar.draw(g, (wx, wz) -> {
			double dx = (wx - px) * miniZoom;
			double dz = (wz - pz) * miniZoom;
			return Math.hypot(dx, dz) > r - 3 ? null
					: new int[] {r + (int) (dx * cos - dz * sin), r + (int) (dx * sin + dz * cos)};
		});
		if (OPTIONS.get("Waypoints")) {
			for (var p : Waypoints.points()) {
				if (!p.visible()) continue;
				double dx = (p.x() - px) * miniZoom;
				double dz = (p.z() - pz) * miniZoom;
				double far = Math.max(1, Math.hypot(dx, dz) / (r - 4));
				int x = r + (int) ((dx * cos - dz * sin) / far);
				int z = r + (int) ((dx * sin + dz * cos) / far);
				Waypoints.diamond(g, x, z, 3, p.color());
				g.pose().pushMatrix();
				g.pose().translate((float) x, z + 4f);
				g.pose().scale(0.5f);
				g.centeredText(mc.font, Math.round(Math.hypot(p.x() - px, p.z() - pz)) + "m", 0, 0, 0xFFFFFFFF);
				g.pose().popMatrix();
			}
		}
		var look = mc.player.getLookAngle();
		double len = Math.max(0.01, Math.hypot(look.x, look.z));
		double lookX = look.x * cos - look.z * sin, lookZ = look.x * sin + look.z * cos;
		for (int i = 4; i <= 8; i += 2) {
			int x = r + (int) Math.round(lookX / len * i);
			int z = r + (int) Math.round(lookZ / len * i);
			g.fill(x, z, x + 1, z + 1, 0xFFFFFFFF);
		}
		Waypoints.diamond(g, r, r, 2, 0xFFFFFFFF);
		String[] names = {"N", "L", "S", "O"};
		for (int i = 0; i < 4; i++) {
			double direction = angle + i * Math.PI / 2;
			g.centeredText(mc.font, names[i], r + (int) Math.round(Math.sin(direction) * r),
					r - 4 - (int) Math.round(Math.cos(direction) * r), i == 0 ? 0xFFFF5555 : 0xFFFFFFFF);
		}
		if (MAP_OPTIONS.get("Coordenadas")) {
			g.centeredText(mc.font, mc.player.getBlockX() + " " + mc.player.getBlockY() + " " + mc.player.getBlockZ(),
					r, MAP_SIZE + 7, 0xFFFFFFFF);
		}
		g.pose().popMatrix();
	}

	// círculo em faixas de 3 pixels: poucos desenhos
	private static void disc(GuiGraphicsExtractor g, int center, int radius, int color) {
		for (int dy = -radius; dy < radius; dy += 3) {
			int half = (int) Math.sqrt(Math.max(0, radius * radius - (dy + 1.5) * (dy + 1.5)));
			g.fill(center - half, center + dy, center + half, center + Math.min(radius, dy + 3), color);
		}
	}

	private static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		g.fill(x + 1, y, x + w - 1, y + 1, 0x90000000);
		g.fill(x, y + 1, x + w, y + h - 1, 0x90000000);
		g.fill(x + 1, y + h - 1, x + w - 1, y + h, 0x90000000);
	}

	private static void begin(GuiGraphicsExtractor g, Block b) {
		g.pose().pushMatrix();
		g.pose().translate((float) Math.max(6, b.x), (float) Math.max(6, b.y)); // margem das bordas
		g.pose().scale(b.size / 100f);
	}

	private static void text(GuiGraphicsExtractor g, Block b, List<String> lines) {
		if (lines.isEmpty()) return;
		var font = Minecraft.getInstance().font;
		begin(g, b);
		int width = 0;
		for (String line : lines) width = Math.max(width, font.width(line));
		b.w = width;
		b.h = lines.size() * 11;
		if (b.background) {
			panel(g, -3, -3, width + 6, lines.size() * 11 + 4);
		}
		int y = 0;
		for (String line : lines) {
			g.text(font, line, 0, y, COLORS[b.color]);
			y += 11;
		}
		g.pose().popMatrix();
	}

	private static void key(GuiGraphicsExtractor g, String label, int x, int y, int width, boolean down) {
		int color = COLORS[KEYS.color];
		int back = down ? color : 0x90101014;
		g.fill(x + 2, y, x + width - 2, y + 1, back);
		g.fill(x + 1, y + 1, x + width - 1, y + 2, back);
		g.fill(x, y + 2, x + width, y + 18, back);
		g.fill(x + 1, y + 18, x + width - 1, y + 19, back);
		g.fill(x + 2, y + 19, x + width - 2, y + 20, back);
		g.centeredText(Minecraft.getInstance().font, label, x + width / 2, y + 6, down ? 0xFF000000 : color);
	}
}
