package com.example.client;

import com.example.ForjaClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

final class Waypoints {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("forjaclient-waypoints.properties");
	private static final Properties DATA = new Properties();
	private static boolean wasDead;

	static {
		if (Files.exists(FILE)) {
			try (var in = Files.newInputStream(FILE)) {
				DATA.load(in);
			} catch (IOException e) {
				ForjaClient.LOGGER.warn("Não consegui ler os waypoints", e);
			}
		}
	}

	// cada mundo ou servidor tem a sua lista
	private static String world() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getSingleplayerServer() != null) return "mundo:" + mc.getSingleplayerServer().getWorldData().getLevelName();
		return mc.getCurrentServer() != null ? "servidor:" + mc.getCurrentServer().ip : "outro";
	}

	private static String dimension() {
		return Minecraft.getInstance().level.dimension().identifier().toString();
	}

	private static String here() {
		var p = Minecraft.getInstance().player;
		return dimension() + ";" + p.getBlockX() + ";" + p.getBlockY() + ";" + p.getBlockZ();
	}

	static void add() {
		int n = 1;
		while (DATA.containsKey(world() + "|" + n)) n++;
		DATA.setProperty(world() + "|" + n, here());
		save();
	}

	static void addAt(int x, int z) {
		int n = 1;
		while (DATA.containsKey(world() + "|" + n)) n++;
		int y = Minecraft.getInstance().player.getBlockY();
		DATA.setProperty(world() + "|" + n, dimension() + ";" + x + ";" + y + ";" + z);
		save();
	}

	// apaga o ponto desta dimensão que estiver a até "range" blocos do clique
	static boolean removeNear(int x, int z, int range) {
		String prefix = world() + "|";
		for (String k : DATA.stringPropertyNames()) {
			if (!k.startsWith(prefix)) continue;
			String[] v = DATA.getProperty(k).split(";");
			if (v[0].equals(dimension()) && Math.abs(Integer.parseInt(v[1]) - x) <= range
					&& Math.abs(Integer.parseInt(v[3]) - z) <= range) {
				DATA.remove(k);
				save();
				return true;
			}
		}
		return false;
	}

	static void clear() {
		DATA.stringPropertyNames().stream().filter(k -> k.startsWith(world() + "|")).forEach(DATA::remove);
		save();
	}

	static void tick() {
		var p = Minecraft.getInstance().player;
		if (p == null) return;
		boolean dead = p.isDeadOrDying();
		if (dead && !wasDead) {
			DATA.setProperty(world() + "|morte", here());
			save();
		}
		wasDead = dead;
	}

	static List<String> lines() {
		var p = Minecraft.getInstance().player;
		List<String> lines = new ArrayList<>();
		String prefix = world() + "|";
		for (String k : DATA.stringPropertyNames().stream().filter(k -> k.startsWith(prefix)).sorted().toList()) {
			String[] v = DATA.getProperty(k).split(";");
			if (!v[0].equals(dimension())) continue;
			int x = Integer.parseInt(v[1]);
			int y = Integer.parseInt(v[2]);
			int z = Integer.parseInt(v[3]);
			long dist = Math.round(Math.hypot(x - p.getX(), z - p.getZ()));
			String name = k.substring(prefix.length());
			name = name.equals("morte") ? "Morte" : "Ponto " + name;
			lines.add(name + ": " + x + " " + y + " " + z + " (" + dist + "m)");
		}
		return lines;
	}

	// {x, z, é a morte} dos pontos desta dimensão, para o minimapa
	static List<int[]> points() {
		List<int[]> points = new ArrayList<>();
		String prefix = world() + "|";
		for (String k : DATA.stringPropertyNames()) {
			if (!k.startsWith(prefix)) continue;
			String[] v = DATA.getProperty(k).split(";");
			if (!v[0].equals(dimension())) continue;
			points.add(new int[] {Integer.parseInt(v[1]), Integer.parseInt(v[3]), k.endsWith("|morte") ? 1 : 0});
		}
		return points;
	}

	private static void save() {
		try (var out = Files.newOutputStream(FILE)) {
			DATA.store(out, "ForjaClient");
		} catch (IOException e) {
			ForjaClient.LOGGER.warn("Não consegui salvar os waypoints", e);
		}
	}
}
