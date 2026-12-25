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
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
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
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("forjaclient.properties");
	private static final ArrayDeque<Long> LEFT = new ArrayDeque<>();
	private static final ArrayDeque<Long> RIGHT = new ArrayDeque<>();
	private static boolean leftWas;
	private static boolean rightWas;
	private static Integer normalFov;

	static final int[] COLORS = {0xFFFFFFFF, 0xFFFFAA00, 0xFF55FF55, 0xFF55FFFF, 0xFFFF5555, 0xFFFF55FF, 0xFFFFFF55};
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
	static final Block[] BLOCKS = {INFO, KEYS, ARMOR, POINTS, MAP};

	private static final int MAP_SIZE = 80;
	private static final int[] PIXELS = new int[MAP_SIZE * MAP_SIZE];
	private static long mapTime;
	private static int mapX, mapZ;

	@Override
	public void onInitializeClient() {
		for (String name : new String[] {"FPS", "Coordenadas", "Direção", "Ping", "Teclas", "Armadura", "Sprint automático", "Waypoints", "Minimapa", "Bioma", "Memória", "Efeitos", "Menu Forja"}) OPTIONS.put(name, true);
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

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (bigMap.consumeClick()) {
				if (client.player != null) client.gui.setScreen(new MenuScreen.BigMap());
			}
			if (OPTIONS.get("Menu Forja") && client.gui.screen() instanceof TitleScreen) {
				client.gui.setScreen(new ForjaTitleScreen());
			}
			while (waypoint.consumeClick()) {
				if (client.player != null) Waypoints.add();
			}
			Waypoints.tick();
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

	private static void load() {
		if (!Files.exists(FILE)) return;
		Properties saved = new Properties();
		try (var in = Files.newInputStream(FILE)) {
			saved.load(in);
		} catch (IOException e) {
			ForjaClient.LOGGER.warn("Não consegui ler as opções", e);
		}
		OPTIONS.replaceAll((name, on) -> Boolean.parseBoolean(saved.getProperty(name, on.toString())));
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
		if (OPTIONS.get("Ping") && mc.getConnection() != null) {
			var player = mc.getConnection().getPlayerInfo(mc.player.getUUID());
			if (player != null) info.add("Ping: " + player.getLatency() + " ms");
		}
		if (OPTIONS.get("Bioma")) {
			info.add("Bioma: " + mc.level.getBiome(mc.player.blockPosition()).unwrapKey()
					.map(k -> k.identifier().getPath().replace('_', ' ')).orElse("-"));
		}
		if (OPTIONS.get("Memória")) {
			Runtime run = Runtime.getRuntime();
			info.add("Memória: " + (run.totalMemory() - run.freeMemory()) / 1048576 + " / " + run.maxMemory() / 1048576 + " MB");
		}
		if (OPTIONS.get("Efeitos")) {
			for (var effect : mc.player.getActiveEffects()) {
				String time = effect.isInfiniteDuration() ? "∞"
						: String.format("%d:%02d", effect.getDuration() / 1200, effect.getDuration() / 20 % 60);
				info.add(effect.getEffect().value().getDisplayName().getString() + " " + (effect.getAmplifier() + 1) + " - " + time);
			}
		}
		text(g, INFO, info);

		if (OPTIONS.get("Armadura")) armor(g);
		if (OPTIONS.get("Waypoints")) text(g, POINTS, Waypoints.lines());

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

	// lê o terreno em volta duas vezes por segundo (um pixel por bloco, norte em cima)
	private static void scan(Minecraft mc) {
		mapTime = System.currentTimeMillis();
		mapX = mc.player.getBlockX();
		mapZ = mc.player.getBlockZ();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int dz = 0; dz < MAP_SIZE; dz++) {
			for (int dx = 0; dx < MAP_SIZE; dx++) {
				int x = mapX - MAP_SIZE / 2 + dx;
				int z = mapZ - MAP_SIZE / 2 + dz;
				// em dimensões com teto (Nether), olha na altura do jogador
				PIXELS[dz * MAP_SIZE + dx] = colorAt(mc, pos, x, z);
			}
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
			if (ARMOR.background) g.fill(-2, y - 1, 66, y + 17, 0x90000000);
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

	static int colorAt(Minecraft mc, BlockPos.MutableBlockPos pos, int x, int z) {
		boolean ceiling = mc.level.dimensionType().hasCeiling();
		int y = ceiling ? mc.player.getBlockY() + 1 : mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
		pos.set(x, y, z);
		int bottom = y - 24;
		while (y > bottom && mc.level.getBlockState(pos).isAir()) pos.setY(--y);
		int color = mc.level.getBlockState(pos).getMapColor(mc.level, pos).col;
		if (color == 0) return 0xFF101010;
		// relevo: mais claro onde sobe, mais escuro onde desce
		int shade = 220;
		if (!ceiling) {
			int diff = mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z)
					- mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z - 1);
			shade = diff > 0 ? 255 : diff < 0 ? 180 : 220;
		}
		int red = (color >> 16 & 255) * shade / 255;
		int green = (color >> 8 & 255) * shade / 255;
		int blue = (color & 255) * shade / 255;
		return 0xFF000000 | red << 16 | green << 8 | blue;
	}

	private static void minimap(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (System.currentTimeMillis() - mapTime > 500) scan(mc);
		MAP.w = MAP_SIZE;
		MAP.h = MAP_SIZE;
		begin(g, MAP);
		int r = MAP_SIZE / 2;
		disc(g, r, r + 3, 0xFF000000);
		disc(g, r, r + 2, COLORS[MAP.color]);
		for (int row = 0; row < MAP_SIZE; row++) {
			int half = (int) Math.sqrt(r * r - (row + 0.5 - r) * (row + 0.5 - r));
			int start = r - half;
			for (int col = start + 1; col <= r + half; col++) {
				// junta pixels iguais para desenhar menos
				if (col == r + half || PIXELS[row * MAP_SIZE + col] != PIXELS[row * MAP_SIZE + start]) {
					g.fill(start, row, col, row + 1, PIXELS[row * MAP_SIZE + start]);
					start = col;
				}
			}
		}
		if (OPTIONS.get("Waypoints")) {
			for (int[] p : Waypoints.points()) {
				// os que estão longe ficam na borda
				double dx = p[0] - mapX;
				double dz = p[1] - mapZ;
				double far = Math.max(1, Math.hypot(dx, dz) / (r - 3));
				int x = r + (int) (dx / far);
				int z = r + (int) (dz / far);
				g.fill(x - 2, z - 2, x + 3, z + 3, 0xFF000000);
				g.fill(x - 1, z - 1, x + 2, z + 2, p[2] == 1 ? 0xFFFF3030 : 0xFF30E0FF);
			}
		}
		int c = MAP_SIZE / 2;
		var look = mc.player.getLookAngle();
		double len = Math.max(0.01, Math.hypot(look.x, look.z));
		for (int i = 2; i <= 6; i++) {
			int x = c + (int) Math.round(look.x / len * i);
			int z = c + (int) Math.round(look.z / len * i);
			g.fill(x, z, x + 1, z + 1, 0xFFFFFFFF);
		}
		g.fill(c - 1, c - 1, c + 2, c + 2, 0xFFFFFFFF);
		g.centeredText(mc.font, "N", c, 2, 0xFFFFFFFF);
		g.pose().popMatrix();
	}

	private static void disc(GuiGraphicsExtractor g, int center, int radius, int color) {
		for (int dy = -radius; dy < radius; dy++) {
			int half = (int) Math.sqrt(radius * radius - (dy + 0.5) * (dy + 0.5));
			g.fill(center - half, center + dy, center + half, center + dy + 1, color);
		}
	}

	private static void begin(GuiGraphicsExtractor g, Block b) {
		g.pose().pushMatrix();
		g.pose().translate((float) b.x, (float) b.y);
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
			g.fill(-2, -2, width + 2, lines.size() * 11, 0x90000000);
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
		g.fill(x, y, x + width, y + 20, down ? color : 0x80000000);
		g.centeredText(Minecraft.getInstance().font, label, x + width / 2, y + 6, down ? 0xFF000000 : color);
	}
}
