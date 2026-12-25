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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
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

	@Override
	public void onInitializeClient() {
		for (String name : new String[] {"FPS", "Coordenadas", "Direção", "Ping", "Teclas", "Armadura", "Sprint automático", "Waypoints", "Menu Forja"}) OPTIONS.put(name, true);
		load();

		KeyMapping.Category category = KeyMapping.Category.register(ForjaClient.id("main"));
		KeyMapping menu = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.forjaclient.menu", InputConstants.KEY_RSHIFT, category));

		KeyMapping zoom = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("Zoom", InputConstants.KEY_C, category));

		KeyMapping waypoint = KeyMappingHelper.registerKeyMapping(
				new KeyMapping("Marcar waypoint", InputConstants.KEY_B, category));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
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
	}

	static void save() {
		Properties saved = new Properties();
		OPTIONS.forEach((name, on) -> saved.setProperty(name, on.toString()));
		try (var out = Files.newOutputStream(FILE)) {
			saved.store(out, "ForjaClient");
		} catch (IOException e) {
			ForjaClient.LOGGER.warn("Não consegui salvar as opções", e);
		}
	}

	private static void draw(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		int y = 4;
		if (OPTIONS.get("FPS")) y = line(g, "FPS: " + mc.getFps(), y);
		if (OPTIONS.get("Coordenadas")) {
			y = line(g, String.format("XYZ: %.1f / %.1f / %.1f", mc.player.getX(), mc.player.getY(), mc.player.getZ()), y);
		}
		if (OPTIONS.get("Direção")) {
			String dir = switch (mc.player.getDirection()) {
				case NORTH -> "Norte (-Z)";
				case SOUTH -> "Sul (+Z)";
				case EAST -> "Leste (+X)";
				case WEST -> "Oeste (-X)";
				default -> "-";
			};
			y = line(g, "Direção: " + dir, y);
		}
		if (OPTIONS.get("Ping") && mc.getConnection() != null) {
			var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
			if (info != null) y = line(g, "Ping: " + info.getLatency() + " ms", y);
		}

		if (OPTIONS.get("Armadura")) {
			for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST,
					EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND}) {
				ItemStack item = mc.player.getItemBySlot(slot);
				if (item.isEmpty() || !item.isDamageableItem()) continue;
				int left = item.getMaxDamage() - item.getDamageValue();
				y = line(g, item.getHoverName().getString() + ": " + left + "/" + item.getMaxDamage(), y);
			}
		}

		if (OPTIONS.get("Waypoints")) {
			for (String text : Waypoints.lines()) y = line(g, text, y);
		}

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
			int top = y + 4;
			key(g, "W", 26, top, 20, mc.options.keyUp.isDown());
			key(g, "A", 4, top + 22, 20, mc.options.keyLeft.isDown());
			key(g, "S", 26, top + 22, 20, mc.options.keyDown.isDown());
			key(g, "D", 48, top + 22, 20, mc.options.keyRight.isDown());
			key(g, "E " + LEFT.size(), 4, top + 44, 31, left);
			key(g, "D " + RIGHT.size(), 37, top + 44, 31, right);
			key(g, "Espaço", 4, top + 66, 64, mc.options.keyJump.isDown());
		}
	}

	private static int line(GuiGraphicsExtractor g, String text, int y) {
		g.text(Minecraft.getInstance().font, text, 4, y, 0xFFFFFFFF);
		return y + 11;
	}

	private static void key(GuiGraphicsExtractor g, String label, int x, int y, int width, boolean down) {
		g.fill(x, y, x + width, y + 20, down ? 0xC0FFFFFF : 0x80000000);
		g.centeredText(Minecraft.getInstance().font, label, x + width / 2, y + 6, down ? 0xFF000000 : 0xFFFFFFFF);
	}
}
