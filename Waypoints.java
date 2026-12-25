package com.example.client;

import com.example.ForjaClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

final class Waypoints {
	record Point(String key, String name, int x, int y, int z, boolean death) {
		int color() {
			return death ? 0xFFFF4040 : 0xFF30E0FF;
		}
	}

	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("forjaclient-waypoints.properties");
	private static final Properties DATA = new Properties();
	private static List<Point> cache = List.of();
	private static String cacheKey;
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
	static String world() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getSingleplayerServer() != null) return "mundo:" + mc.getSingleplayerServer().getWorldData().getLevelName();
		return mc.getCurrentServer() != null ? "servidor:" + mc.getCurrentServer().ip : "outro";
	}

	static String dimension() {
		return Minecraft.getInstance().level.dimension().identifier().toString();
	}

	static List<Point> points() {
		String now = world() + "|" + dimension();
		if (!now.equals(cacheKey)) {
			cacheKey = now;
			List<Point> list = new ArrayList<>();
			String prefix = world() + "|";
			for (String k : DATA.stringPropertyNames().stream().filter(k -> k.startsWith(prefix)).sorted().toList()) {
				String[] v = DATA.getProperty(k).split(";");
				if (!v[0].equals(dimension())) continue;
				String name = k.substring(prefix.length());
				boolean death = name.equals("morte");
				list.add(new Point(k, death ? "Morte" : "Ponto " + name,
						Integer.parseInt(v[1]), Integer.parseInt(v[2]), Integer.parseInt(v[3]), death));
			}
			cache = list;
		}
		return cache;
	}

	static void add() {
		var p = Minecraft.getInstance().player;
		put(nextKey(), p.getBlockX(), p.getBlockY(), p.getBlockZ());
	}

	static void addAt(int x, int z) {
		put(nextKey(), x, Minecraft.getInstance().player.getBlockY(), z);
	}

	private static String nextKey() {
		int n = 1;
		while (DATA.containsKey(world() + "|" + n)) n++;
		return world() + "|" + n;
	}

	private static void put(String key, int x, int y, int z) {
		DATA.setProperty(key, dimension() + ";" + x + ";" + y + ";" + z);
		save();
	}

	static void remove(Point point) {
		DATA.remove(point.key());
		save();
	}

	static void clear() {
		DATA.stringPropertyNames().stream().filter(k -> k.startsWith(world() + "|")).forEach(DATA::remove);
		save();
	}

	static void tick() {
		var p = Minecraft.getInstance().player;
		if (p == null) return;
		boolean dead = p.isDeadOrDying();
		if (dead && !wasDead) put(world() + "|morte", p.getBlockX(), p.getBlockY(), p.getBlockZ());
		wasDead = dead;
	}

	static List<String> lines() {
		var p = Minecraft.getInstance().player;
		List<String> lines = new ArrayList<>();
		for (Point w : points()) {
			long dist = Math.round(Math.hypot(w.x() - p.getX(), w.z() - p.getZ()));
			lines.add(w.name() + ": " + w.x() + " " + w.y() + " " + w.z() + " (" + dist + "m)");
		}
		return lines;
	}

	// marcador no próprio mundo, na posição do waypoint (só em primeira pessoa)
	static void drawInWorld(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !mc.options.getCameraType().isFirstPerson()) return;
		var eye = mc.player.getEyePosition();
		var f = mc.player.getLookAngle();
		double yaw = Math.toRadians(mc.player.getYRot());
		double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
		double ux = -rz * f.y, uy = rz * f.x - rx * f.z, uz = rx * f.y;
		double half = Math.tan(Math.toRadians(mc.options.fov().get()) / 2);
		for (Point w : points()) {
			double dx = w.x() + 0.5 - eye.x, dy = w.y() + 1 - eye.y, dz = w.z() + 0.5 - eye.z;
			double depth = dx * f.x + dy * f.y + dz * f.z;
			if (depth < 0.5) continue;
			int sx = g.guiWidth() / 2 + (int) ((dx * rx + dz * rz) / depth / half * g.guiHeight() / 2);
			int sy = g.guiHeight() / 2 - (int) ((dx * ux + dy * uy + dz * uz) / depth / half * g.guiHeight() / 2);
			if (sx < 0 || sx > g.guiWidth() || sy < 0 || sy > g.guiHeight()) continue;
			g.fill(sx, sy - 40, sx + 1, sy - 4, w.color() & 0x90FFFFFF);
			diamond(g, sx, sy, 4, w.color());
			g.centeredText(mc.font, w.name() + " " + Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz)) + "m",
					sx, sy + 7, 0xFFFFFFFF);
		}
	}

	static void diamond(GuiGraphicsExtractor g, int x, int y, int r, int color) {
		for (int i = -r - 1; i <= r + 1; i++) {
			int w = r + 1 - Math.abs(i);
			g.fill(x - w, y + i, x + w + 1, y + i + 1, 0xFF000000);
		}
		for (int i = -r; i <= r; i++) {
			int w = r - Math.abs(i);
			g.fill(x - w, y + i, x + w + 1, y + i + 1, color);
		}
	}

	private static void save() {
		cacheKey = null;
		try (var out = Files.newOutputStream(FILE)) {
			DATA.store(out, "ForjaClient");
		} catch (IOException e) {
			ForjaClient.LOGGER.warn("Não consegui salvar os waypoints", e);
		}
	}
}

// terreno explorado, guardado por chunk e salvo em disco (como um mapa do mundo)
final class MapData {
	private static final Map<Long, int[]> CHUNKS = new HashMap<>();
	private static String current;
	private static int step, ticks;
	private static boolean changed;

	private static long key(int cx, int cz) {
		return (long) cx << 32 | (cz & 0xFFFFFFFFL);
	}

	static int[] chunk(int cx, int cz) {
		return CHUNKS.get(key(cx, cz));
	}

	private static Path file(String id) {
		return FabricLoader.getInstance().getConfigDir().resolve("forjaclient-maps").resolve(Integer.toHexString(id.hashCode()) + ".bin");
	}

	static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			save();
			current = null;
			CHUNKS.clear();
			return;
		}
		String id = Waypoints.world() + "|" + Waypoints.dimension();
		if (!id.equals(current)) {
			save();
			CHUNKS.clear();
			current = id;
			load();
		}
		// poucos chunks por tick para não travar
		var pos = new BlockPos.MutableBlockPos();
		int px = mc.player.getBlockX() >> 4, pz = mc.player.getBlockZ() >> 4;
		for (int n = 0; n < 3; n++) {
			step = (step + 1) % 289;
			int cx = px + step % 17 - 8, cz = pz + step / 17 - 8;
			if (n == 0 && step % 4 == 0) {
				cx = px;
				cz = pz;
			}
			if (!mc.level.hasChunk(cx, cz)) continue;
			int[] colors = new int[256];
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) colors[z * 16 + x] = color(mc, pos, cx * 16 + x, cz * 16 + z);
			}
			CHUNKS.put(key(cx, cz), colors);
			changed = true;
		}
		if (++ticks % 2400 == 0) save();
	}

	private static int color(Minecraft mc, BlockPos.MutableBlockPos pos, int x, int z) {
		boolean ceiling = mc.level.dimensionType().hasCeiling();
		int y = ceiling ? mc.player.getBlockY() + 1 : mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
		pos.set(x, y, z);
		int bottom = y - 24;
		while (y > bottom && mc.level.getBlockState(pos).isAir()) pos.setY(--y);
		int color = mc.level.getBlockState(pos).getMapColor(mc.level, pos).col;
		if (color == 0) return 0xFF101010;
		int shade = 220;
		if (!ceiling && (z & 15) != 0) {
			int diff = mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z)
					- mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z - 1);
			shade = diff > 0 ? 255 : diff < 0 ? 175 : 220;
		}
		return 0xFF000000 | ((color >> 16 & 255) * shade / 255) << 16
				| ((color >> 8 & 255) * shade / 255) << 8 | (color & 255) * shade / 255;
	}

	private static void load() {
		Path path = file(current);
		if (!Files.exists(path)) return;
		try (var in = new DataInputStream(new GZIPInputStream(Files.newInputStream(path)))) {
			for (int count = in.readInt(); count > 0; count--) {
				long key = in.readLong();
				int[] colors = new int[256];
				for (int i = 0; i < 256; i++) colors[i] = in.readInt();
				CHUNKS.put(key, colors);
			}
		} catch (IOException e) {
			ForjaClient.LOGGER.warn("Não consegui ler o mapa", e);
		}
	}

	static void save() {
		if (current == null || !changed) return;
		changed = false;
		try {
			Path path = file(current);
			Files.createDirectories(path.getParent());
			try (var out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(path)))) {
				out.writeInt(CHUNKS.size());
				for (var entry : CHUNKS.entrySet()) {
					out.writeLong(entry.getKey());
					for (int color : entry.getValue()) out.writeInt(color);
				}
			}
		} catch (IOException e) {
			ForjaClient.LOGGER.warn("Não consegui salvar o mapa", e);
		}
	}
}

// o mapa é montado em retângulos, juntando pontos da mesma cor, e refeito só quando algo muda
final class MapView {
	private record Rect(int x1, int y1, int x2, int y2, int color) {}

	private final boolean round;
	private final int cell;
	private final List<Rect> rects = new ArrayList<>();
	private String last;
	private long time;

	MapView(boolean round, int cell) {
		this.round = round;
		this.cell = cell;
	}

	void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, double centerX, double centerZ, double pixelsPerBlock) {
		String state = Math.floor(centerX * pixelsPerBlock / cell) + " " + Math.floor(centerZ * pixelsPerBlock / cell)
				+ " " + pixelsPerBlock + " " + w + " " + h;
		if (!state.equals(last) || System.currentTimeMillis() - time > 1000) {
			last = state;
			time = System.currentTimeMillis();
			update(w, h, centerX, centerZ, pixelsPerBlock);
		}
		for (Rect r : rects) g.fill(x + r.x1(), y + r.y1(), x + r.x2(), y + r.y2(), r.color());
	}

	private void update(int width, int height, double centerX, double centerZ, double ppb) {
		rects.clear();
		// faixas da linha anterior, para juntar também na vertical
		Map<Long, Rect> open = new HashMap<>();
		double radius = width / 2.0;
		for (int py = 0; py < height; py += cell) {
			int bz = (int) Math.floor(centerZ + (py + cell / 2.0 - height / 2.0) / ppb);
			int from = 0, to = width;
			if (round) {
				double dy = py + cell / 2.0 - radius;
				int half = (int) Math.sqrt(Math.max(0, radius * radius - dy * dy));
				from = (int) radius - half;
				to = (int) radius + half;
			}
			Map<Long, Rect> next = new HashMap<>();
			int start = from;
			int color = 0;
			for (int px = from; px < to; px += cell) {
				int here = color((int) Math.floor(centerX + (px + cell / 2.0 - width / 2.0) / ppb), bz);
				if (px != from && here != color) {
					merge(open, next, start, px, py, Math.min(height, py + cell), color);
					start = px;
				}
				color = here;
			}
			if (to > from) merge(open, next, start, to, py, Math.min(height, py + cell), color);
			rects.addAll(open.values());
			open = next;
		}
		rects.addAll(open.values());
	}

	private static void merge(Map<Long, Rect> open, Map<Long, Rect> next, int x1, int x2, int y1, int y2, int color) {
		long key = (long) x1 << 32 | x2;
		Rect above = open.get(key);
		if (above != null && above.color() == color) {
			open.remove(key);
			next.put(key, new Rect(x1, above.y1(), x2, y2, color));
		} else {
			next.put(key, new Rect(x1, y1, x2, y2, color));
		}
	}

	private static int color(int bx, int bz) {
		int[] chunk = MapData.chunk(bx >> 4, bz >> 4);
		if (chunk != null) return chunk[(bz & 15) * 16 + (bx & 15)];
		// o que ainda não foi explorado fica com um xadrez escuro
		return ((bx >> 4) + (bz >> 4) & 1) == 0 ? 0xFF14141A : 0xFF18181F;
	}
}

// ping medido abrindo uma conexão com o servidor a cada 3 segundos
final class Ping {
	private static volatile long value = -1;
	private static long time;

	static String text() {
		Minecraft mc = Minecraft.getInstance();
		var server = mc.getCurrentServer();
		if (mc.getSingleplayerServer() != null || server == null) return "Ping: mundo local";
		if (System.currentTimeMillis() - time > 3000) {
			time = System.currentTimeMillis();
			String ip = server.ip;
			Thread thread = new Thread(() -> measure(ip), "forjaclient-ping");
			thread.setDaemon(true);
			thread.start();
		}
		if (value >= 0) return "Ping: " + value + " ms";
		var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
		return info == null ? "Ping: ..." : "Ping: " + info.getLatency() + " ms";
	}

	private static void measure(String ip) {
		int colon = ip.lastIndexOf(':');
		try (Socket socket = new Socket()) {
			String host = colon < 0 ? ip : ip.substring(0, colon);
			int port = colon < 0 ? 25565 : Integer.parseInt(ip.substring(colon + 1));
			long start = System.nanoTime();
			socket.connect(new InetSocketAddress(host, port), 2000);
			value = (System.nanoTime() - start) / 1_000_000;
		} catch (IOException | IllegalArgumentException e) {
			value = -1;
		}
	}
}
