package vn.borya.addon;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import net.minecraft.util.Hand;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static net.minecraft.server.command.CommandManager.literal;

/** A conservative Fabric addon: it uses only the two verified public Borya 1.5.1 stay methods. */
public final class BoryaAddon implements ModInitializer {
    public static final String MOD_ID = "borya_addon";
    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static final String BORYA_CLASS = "net.donila.friend.entity.BoryaEntity";
    private static final double SEARCH_RANGE = 48.0;
    private static final double ABANDON_DISTANCE_SQUARED = 10.0 * 10.0;
    private static final double ARRIVAL_DISTANCE_SQUARED = 3.0 * 3.0;

    private static final Map<UUID, RestState> RESTING = new HashMap<>();
    private static final Map<String, List<String>> LINES = new HashMap<>();

    @Override
    public void onInitialize() {
        loadLines();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> registerCommands(dispatcher));
        ServerTickEvents.END_WORLD_TICK.register(BoryaAddon::tickRestingBoryas);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (entity instanceof EnderDragonEntity
                    && damageSource.getAttacker() instanceof ServerPlayerEntity player) {
                Entity borya = findNearestBorya(player);
                if (borya != null) {
                    cheer(borya);
                    }
            }
        });
        LOGGER.info("Borya Addon loaded. Commands: /borya sit|follow|cheer|stretch");
    }

    private static void registerCommands(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(literal("borya")
            .then(literal("sit").executes(ctx -> runAction(ctx.getSource(), "sit")))
            .then(literal("follow").executes(ctx -> runAction(ctx.getSource(), "follow")))
            .then(literal("cheer").executes(ctx -> runAction(ctx.getSource(), "cheer")))
            .then(literal("stretch").executes(ctx -> runAction(ctx.getSource(), "stretch"))));
    }

    private static int runAction(ServerCommandSource source, String action) {
        final ServerPlayerEntity player;
        try {
            player = source.getPlayerOrThrow();
        } catch (Exception exception) {
            source.sendError(Text.literal("Lệnh này cần được dùng bởi người chơi."));
            return 0;
        }

        Entity borya = findNearestBorya(player);
        if (borya == null) {
            source.sendError(Text.literal("Không tìm thấy Borya trong phạm vi " + (int) SEARCH_RANGE + " block."));
            return 0;
        }

        switch (action) {
            case "sit" -> {
                if (!invokeBoryaMethod(borya, "stayHere")) {
                    source.sendError(Text.literal("Không thể ra lệnh ngồi. Hãy kiểm tra đúng phiên bản Borya 1.5.1."));
                    return 0;
                }
                RESTING.put(borya.getUuid(), new RestState(player.getUuid(), borya.getWorld().getRegistryKey().getValue().toString(), false));
            }
            case "follow" -> {
                if (!invokeBoryaMethod(borya, "clearStay")) {
                    source.sendError(Text.literal("Không thể gọi Borya đi theo. Hãy kiểm tra đúng phiên bản Borya 1.5.1."));
                    return 0;
                }
                RESTING.remove(borya.getUuid());
            }
            case "cheer" -> {
                cheer(borya);
            }
            case "stretch" -> {
                // A synchronized hand swing gives the client mixin a reliable,
                // server-originated trigger for the short stretching pose.
                if (borya instanceof net.minecraft.entity.LivingEntity living) {
                    living.swingHand(Hand.MAIN_HAND);
                }
            }
            default -> { return 0; }
        }
        return 1;
    }

    private static Entity findNearestBorya(ServerPlayerEntity player) {
        Box box = player.getBoundingBox().expand(SEARCH_RANGE);
        return player.getWorld().getEntitiesByClass(Entity.class, box, BoryaAddon::isBorya).stream()
            .min(Comparator.comparingDouble(player::squaredDistanceTo)).orElse(null);
    }

    private static boolean isBorya(Entity entity) {
        Class<?> type = entity.getClass();
        while (type != null) {
            if (BORYA_CLASS.equals(type.getName())) return true;
            type = type.getSuperclass();
        }
        return false;
    }

    private static void tickRestingBoryas(ServerWorld world) {
        Iterator<Map.Entry<UUID, RestState>> iterator = RESTING.entrySet().iterator();
        String dimension = world.getRegistryKey().getValue().toString();
        while (iterator.hasNext()) {
            Map.Entry<UUID, RestState> entry = iterator.next();
            RestState state = entry.getValue();
            if (!state.dimension().equals(dimension)) continue;

            Entity borya = world.getEntity(entry.getKey());
            if (borya == null || !borya.isAlive()) {
                iterator.remove();
                continue;
            }
            ServerPlayerEntity owner = world.getServer().getPlayerManager().getPlayer(state.playerId());
            if (owner == null || owner.getWorld() != world) {
                iterator.remove();
                continue;
            }

            double distanceSquared = borya.squaredDistanceTo(owner);
            if (!state.chasing() && distanceSquared > ABANDON_DISTANCE_SQUARED) {
                if (invokeBoryaMethod(borya, "clearStay")) {
                    entry.setValue(new RestState(state.playerId(), state.dimension(), true));
                } else {
                    iterator.remove();
                }
            } else if (state.chasing() && distanceSquared <= ARRIVAL_DISTANCE_SQUARED) {
                LOGGER.info("Borya caught up with its owner after being left behind.");
                iterator.remove();
            }
        }
    }

    private static void cheer(Entity borya) {
        // LivingEntity#jump is a stable Minecraft API method; it gives Borya
        // a visible celebratory hop without touching its private animation code.
        if (borya instanceof net.minecraft.entity.LivingEntity living && !living.isOnGround()) {
            return;
        }
        if (borya instanceof net.minecraft.entity.LivingEntity living) {
            living.jump();
        }
    }

    private static boolean invokeBoryaMethod(Entity entity, String methodName) {
        try {
            Method method = entity.getClass().getMethod(methodName);
            method.invoke(entity);
            return true;
        } catch (NoSuchMethodException | IllegalAccessException | InvocationTargetException exception) {
            LOGGER.error("Could not call Borya 1.5.1 method {}", methodName, exception);
            return false;
        }
    }

    private static void loadLines() {
        for (String group : List.of("sit", "follow", "left_behind", "cheer", "stretch")) {
            String path = "/assets/borya_addon/lines/" + group + ".md";
            try (InputStream stream = BoryaAddon.class.getResourceAsStream(path)) {
                if (stream == null) {
                    LINES.put(group, List.of());
                    LOGGER.warn("Missing dialogue file: {}", path);
                    continue;
                }
                List<String> lines = new ArrayList<>();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        String value = line.trim();
                        if (value.isEmpty() || value.startsWith("#") || value.startsWith("<!--")) continue;
                        if (value.startsWith("- ")) value = value.substring(2).trim();
                        if (!value.isEmpty()) lines.add(value);
                    }
                }
                LINES.put(group, List.copyOf(lines));
                LOGGER.debug("Loaded {} UTF-8 lines for group {}", lines.size(), group);
            } catch (Exception exception) {
                LINES.put(group, List.of());
                LOGGER.error("Could not read dialogue file {}", path, exception);
            }
        }
    }

    private record RestState(UUID playerId, String dimension, boolean chasing) { }
}
