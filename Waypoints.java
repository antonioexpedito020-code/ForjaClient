package com.example.client;

import com.example.ForjaClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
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
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

final class Waypoints {
	record Point(String key, String name, int x, int y, int z, boolean death, int colorIndex, boolean visible) {
		int color() {
			return PALETTE[colorIndex];
		}
	}

	static final int[] PALETTE = {0xFF30E0FF, 0xFFFF4040, 0xFF55FF55, 0xFFFFD230, 0xFFFF70FF, 0xFFFF9020, 0xFFFFFFFF};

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
				// extras: cor;visível;nome
				String[] e = DATA.getProperty("x:" + k, (death ? "1" : "0") + ";true;").split(";", 3);
				String custom = e.length > 2 && !e[2].isBlank() ? e[2] : death ? "Morte" : "Ponto " + name;
				list.add(new Point(k, custom, Integer.parseInt(v[1]), Integer.parseInt(v[2]), Integer.parseInt(v[3]),
						death, Math.floorMod(Integer.parseInt(e[0]), PALETTE.length), Boolean.parseBoolean(e[1])));
			}
			cache = list;
		}
		return cache;
	}

	static void add() {
		var p = Minecraft.getInstance().player;
		put(nextKey(), p.getBlockX(), p.getBlockY(), p.getBlockZ());
	}

	static void create(String name, int color, int x, int y, int z) {
		String key = nextKey();
		DATA.setProperty("x:" + key, color + ";true;" + name.trim());
		put(key, x, y, z);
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

	static void edit(Point point, String name, int color, boolean visible) {
		String typed = name.equals(point.name()) ? DATA.getProperty("x:" + point.key(), ";;").split(";", 3)[2] : name;
		DATA.setProperty("x:" + point.key(), color + ";" + visible + ";" + typed);
		save();
	}

	static void remove(Point point) {
		DATA.remove(point.key());
		DATA.remove("x:" + point.key());
		save();
	}

	static void clear() {
		DATA.stringPropertyNames().stream().filter(k -> k.startsWith(world() + "|") || k.startsWith("x:" + world() + "|"))
				.forEach(DATA::remove);
		save();
	}

	static void tick() {
		var p = Minecraft.getInstance().player;
		if (p == null) return;
		boolean dead = p.isDeadOrDying();
		if (dead && !wasDead) put(world() + "|morte", p.getBlockX(), p.getBlockY(), p.getBlockZ());
		wasDead = dead;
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
			if (!w.visible()) continue;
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
	private static final Map<Long, byte[]> CHUNKS = new HashMap<>();
	private static String current;
	private static int step, ticks;
	private static boolean changed;

	private static long key(int cx, int cz) {
		return (long) cx << 32 | (cz & 0xFFFFFFFFL);
	}

	static byte[] chunk(int cx, int cz) {
		return CHUNKS.get(key(cx, cz));
	}

	private static Path file(String id) {
		return FabricLoader.getInstance().getConfigDir().resolve("forjaclient-maps").resolve(Integer.toHexString(id.hashCode()) + ".map2");
	}

	static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			save();
			current = null;
			CHUNKS.clear();
			return;
		}
		String id = Waypoints.world() + "|" + Waypoints.dimension()
				+ (ForjaClientClient.MAP_OPTIONS.get("Caverna") ? "|caverna" : "");
		if (!id.equals(current)) {
			save();
			CHUNKS.clear();
			current = id;
			load();
		}
		// poucos chunks por tick para não travar
		var pos = new BlockPos.MutableBlockPos();
		int px = mc.player.getBlockX() >> 4, pz = mc.player.getBlockZ() >> 4;
		// primeiro preenche os buracos pretos, do mais perto para o mais longe
		int filled = 0;
		for (int ring = 0; ring <= 8 && filled < 2; ring++) {
			for (int dz = -ring; dz <= ring && filled < 2; dz++) {
				for (int dx = -ring; dx <= ring && filled < 2; dx++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
					if (CHUNKS.containsKey(key(px + dx, pz + dz)) || !mc.level.hasChunk(px + dx, pz + dz)) continue;
					scan(mc, pos, px + dx, pz + dz);
					filled++;
				}
			}
		}
		// depois atualiza o que já existe, devagar
		for (int n = 0; n < (filled == 0 && (ticks % 2 == 0 || ForjaClientClient.MAP_OPTIONS.get("Caverna")) ? 1 : 0); n++) {
			step = (step + 1) % 289;
			int cx = px + step % 17 - 8, cz = pz + step / 17 - 8;
			if (step % 8 == 0) {
				cx = px;
				cz = pz;
			}
			if (!mc.level.hasChunk(cx, cz)) continue;
			byte[] colors = new byte[256];
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) colors[z * 16 + x] = color(mc, pos, cx * 16 + x, cz * 16 + z);
			}
			CHUNKS.put(key(cx, cz), colors);
			changed = true;
		}
		if (++ticks % 2400 == 0) save();
	}

	// cor no formato dos mapas do jogo, com sombra pelo relevo
	private static byte color(Minecraft mc, BlockPos.MutableBlockPos pos, int x, int z) {
		boolean cave = ForjaClientClient.MAP_OPTIONS.get("Caverna");
		boolean ceiling = cave || mc.level.dimensionType().hasCeiling();
		int y = ceiling ? mc.player.getBlockY() + 1 : mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
		pos.set(x, y, z);
		// na caverna, o que está sólido na altura da cabeça é parede
		if (cave && !mc.level.getBlockState(pos).isAir()) return MapColor.DEEPSLATE.getPackedId(MapColor.Brightness.LOWEST);
		int bottom = y - 24;
		while (y > bottom && mc.level.getBlockState(pos).isAir()) pos.setY(--y);
		MapColor color = mc.level.getBlockState(pos).getMapColor(mc.level, pos);
		MapColor.Brightness shade = MapColor.Brightness.NORMAL;
		if (!ceiling && (z & 15) != 0) {
			int diff = mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z)
					- mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z - 1);
			if (diff != 0) shade = diff > 0 ? MapColor.Brightness.HIGH : MapColor.Brightness.LOW;
		}
		return color.getPackedId(shade);
	}

	private static void scan(Minecraft mc, BlockPos.MutableBlockPos pos, int cx, int cz) {
		byte[] colors = new byte[256];
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) colors[z * 16 + x] = color(mc, pos, cx * 16 + x, cz * 16 + z);
		}
		CHUNKS.put(key(cx, cz), colors);
		changed = true;
	}

	private static synchronized void load() {
		Path path = file(current);
		if (!Files.exists(path)) return;
		try (var in = new DataInputStream(new GZIPInputStream(Files.newInputStream(path)))) {
			for (int count = in.readInt(); count > 0; count--) {
				long key = in.readLong();
				byte[] colors = new byte[256];
				in.readFully(colors);
				CHUNKS.put(key, colors);
			}
		} catch (IOException e) {
			ForjaClient.LOGGER.warn("Não consegui ler o mapa", e);
		}
	}

	static void save() {
		if (current == null || !changed) return;
		changed = false;
		Path path = file(current);
		Map<Long, byte[]> copy = new HashMap<>(CHUNKS);
		Thread thread = new Thread(() -> write(path, copy), "forjaclient-mapa");
		thread.start();
	}

	private static synchronized void write(Path path, Map<Long, byte[]> chunks) {
		try {
			Files.createDirectories(path.getParent());
			try (var out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(path)))) {
				out.writeInt(chunks.size());
				for (var entry : chunks.entrySet()) {
					out.writeLong(entry.getKey());
					out.write(entry.getValue());
				}
			}
		} catch (IOException e) {
			ForjaClient.LOGGER.warn("Não consegui salvar o mapa", e);
		}
	}
}

// o mapa usa as texturas dos mapas do próprio jogo: cada bloco de 128x128 é um único desenho
final class MapView {
	private static final class Tile {
		MapId id;
		MapItemSavedData data;
		long time;
	}

	private final int firstId;
	private final boolean round;
	private final Map<String, Tile> tiles = new LinkedHashMap<>(16, 0.75f, true);
	private int used;

	MapView(boolean round, int firstId) {
		this.round = round;
		this.firstId = firstId;
	}

	void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, double centerX, double centerZ, double ppb) {
		int step = Math.max(1, (int) Math.round(1 / ppb)); // blocos por ponto da textura
		float scale = (float) (ppb * step);
		int span = 128 * step;
		if (round) {
			int bx = (int) Math.floor(centerX), bz = (int) Math.floor(centerZ);
			Tile tile = tile("centro");
			if (System.currentTimeMillis() - tile.time > 250) update(tile, bx - span / 2, bz - span / 2, step, w / 2.0 / scale);
			blit(g, tile, x + w / 2f - 64 * scale, y + h / 2f - 64 * scale, scale);
			return;
		}
		g.fill(x, y, x + w, y + h, 0xFF15151B);
		int fromX = (int) Math.floor((centerX - w / 2.0 / ppb) / span), toX = (int) Math.floor((centerX + w / 2.0 / ppb) / span);
		int fromZ = (int) Math.floor((centerZ - h / 2.0 / ppb) / span), toZ = (int) Math.floor((centerZ + h / 2.0 / ppb) / span);
		int refresh = 2; // só alguns blocos antigos são refeitos por quadro
		for (int tz = fromZ; tz <= toZ; tz++) {
			for (int tx = fromX; tx <= toX; tx++) {
				Tile tile = tile(step + ":" + tx + ":" + tz);
				if (tile.time == 0 || (refresh > 0 && System.currentTimeMillis() - tile.time > 1500)) {
					if (tile.time != 0) refresh--;
					update(tile, tx * span, tz * span, step, 0);
				}
				blit(g, tile, (float) (x + w / 2.0 + (tx * span - centerX) * ppb),
						(float) (y + h / 2.0 + (tz * span - centerZ) * ppb), scale);
			}
		}
	}

	private Tile tile(String key) {
		Tile tile = tiles.get(key);
		if (tile != null) return tile;
		if (used < 96) {
			tile = new Tile();
			tile.id = new MapId(firstId - used++);
			tile.data = MapItemSavedData.createForClient((byte) 0, false, Minecraft.getInstance().level.dimension());
		} else {
			var oldest = tiles.entrySet().iterator();
			tile = oldest.next().getValue();
			oldest.remove();
		}
		tile.time = 0;
		tiles.put(key, tile);
		return tile;
	}

	private void update(Tile tile, int startX, int startZ, int step, double radius) {
		byte[] chunk = null;
		int lastX = Integer.MIN_VALUE, lastZ = Integer.MIN_VALUE;
		for (int py = 0; py < 128; py++) {
			int bz = startZ + py * step;
			for (int px = 0; px < 128; px++) {
				byte color = 0;
				if (radius == 0 || (px - 63.5) * (px - 63.5) + (py - 63.5) * (py - 63.5) <= radius * radius) {
					int bx = startX + px * step;
					if (bx >> 4 != lastX || bz >> 4 != lastZ) {
						lastX = bx >> 4;
						lastZ = bz >> 4;
						chunk = MapData.chunk(lastX, lastZ);
					}
					if (chunk != null) color = chunk[(bz & 15) * 16 + (bx & 15)];
				}
				tile.data.colors[py * 128 + px] = color;
			}
		}
		tile.time = System.currentTimeMillis();
		Minecraft.getInstance().getMapTextureManager().update(tile.id, tile.data);
	}

	private void blit(GuiGraphicsExtractor g, Tile tile, float x, float y, float scale) {
		var texture = Minecraft.getInstance().getMapTextureManager().prepareMapTexture(tile.id, tile.data);
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale);
		g.blit(GuiPipeline.TEXTURED, texture, 0, 0, 0f, 0f, 128, 128, 128, 128);
		g.pose().popMatrix();
	}
}

// pontos de jogadores, monstros, animais e itens no mapa
final class Radar {
	interface Projection {
		int[] at(double worldX, double worldZ); // null = fora do mapa
	}

	static void draw(GuiGraphicsExtractor g, Projection map) {
		Minecraft mc = Minecraft.getInstance();
		List<Entity> near = new ArrayList<>();
		mc.level.entitiesForRendering().forEach(near::add);
		near.sort(Comparator.comparingDouble((Entity e) -> e.distanceToSqr(mc.player)));
		int shown = 0;
		for (Entity entity : near) {
			if (shown >= 40) break;
			if (entity == mc.player || entity.isInvisible()) continue;
			boolean person = entity instanceof Player;
			String option;
			int color;
			if (person) {
				option = "Jogadores";
				color = 0xFFFFFFFF;
			} else if (entity instanceof Enemy) {
				option = "Monstros";
				color = 0xFFFF3030;
			} else if (entity instanceof Mob) {
				option = "Animais";
				color = 0xFF50E050;
			} else if (entity instanceof ItemEntity) {
				option = "Itens";
				color = 0xFFFFD230;
			} else {
				continue;
			}
			if (!ForjaClientClient.MAP_OPTIONS.get(option)) continue;
			int[] p = map.at(entity.getX(), entity.getZ());
			if (p == null) continue;
			shown++;
			// cabeça do jogador, ovo do mob ou o próprio item, em miniatura
			ItemStack icon;
			if (entity instanceof Player player) {
				icon = new ItemStack(Items.PLAYER_HEAD);
				icon.set(DataComponents.PROFILE, ResolvableProfile.createResolved(player.getGameProfile()));
			} else if (entity instanceof ItemEntity item) {
				icon = item.getItem();
			} else {
				icon = entity.getPickResult();
			}
			int half = person ? 8 : 7;
			if (icon == null || icon.isEmpty()) {
				g.fill(p[0] - 2, p[1] - 2, p[0] + 2, p[1] + 2, color);
			} else {
				// moldura na cor do tipo
				g.fill(p[0] - half, p[1] - half, p[0] + half, p[1] + half, color);
				g.fill(p[0] - half + 1, p[1] - half + 1, p[0] + half - 1, p[1] + half - 1, 0xC0101014);
				g.pose().pushMatrix();
				g.pose().translate(p[0] - half + 1f, p[1] - half + 1f);
				g.pose().scale((half - 1) / 8f);
				g.item(icon, 0, 0);
				g.pose().popMatrix();
			}
			if (person && ForjaClientClient.MAP_OPTIONS.get("Nomes")) {
				g.centeredText(mc.font, entity.getName().getString(), p[0], p[1] + 7, 0xFFFFFFFF);
			}
		}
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
