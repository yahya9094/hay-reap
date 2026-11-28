package com.example;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Properties;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

/**
 * ماد Hay Reap - برداشت زنجیره‌ای تمام بلوک‌های یونجه (Hay Bale) متصل به هم با هر نوع هو (نسخه 26.3 فابریک)
 */
public class HayReapMod implements ModInitializer {

    private static final int MAX_HARVEST_BLOCKS = 128;
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("hayreap.properties");
    private static volatile boolean modEnabled = true;

    // جلوگیری از حلقه بی‌نهایت هنگام شکستن زنجیره‌ای یونجه‌ها
    private static final Set<UUID> ACTIVE_HARVESTERS = new HashSet<>();

    @Override
    public void onInitialize() {
        loadConfig();

        // همگام‌سازی مجدد تنظیمات هنگام ورود به دنیا (در صورت تغییر در منوی اصلی بازی یا My Mod)
        ServerLifecycleEvents.SERVER_STARTING.register(server -> loadConfig());

        // دستور /hayreap در چت برای اطمینان از فعال بودن ماد و روشن/خاموش کردن آن
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("hayreap")
                    .then(Commands.literal("on").executes(ctx -> {
                        modEnabled = true;
                        saveConfig();
                        ctx.getSource().sendSuccess(() -> Component.literal("ماد Hay Reap روشن شد.").withStyle(ChatFormatting.GREEN), false);
                        return 1;
                    }))
                    .then(Commands.literal("off").executes(ctx -> {
                        modEnabled = false;
                        saveConfig();
                        ctx.getSource().sendSuccess(() -> Component.literal("ماد Hay Reap خاموش شد.").withStyle(ChatFormatting.RED), false);
                        return 1;
                    }))
                    .executes(ctx -> {
                        modEnabled = !modEnabled;
                        saveConfig();
                        ctx.getSource().sendSuccess(() -> Component.literal(modEnabled ? "ماد Hay Reap روشن است." : "ماد Hay Reap خاموش شد.")
                                .withStyle(modEnabled ? ChatFormatting.GREEN : ChatFormatting.RED), false);
                        return 1;
                    }));
        });

        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer) || !modEnabled) {
                return;
            }

            UUID playerId = serverPlayer.getUUID();
            if (ACTIVE_HARVESTERS.contains(playerId)) {
                return;
            }

            // بررسی اینکه بلوک کنده‌شده یونجه (Hay Bale) باشد
            if (!state.is(Blocks.HAY_BLOCK)) {
                return;
            }

            // اگر بازیکن دکمه Shift را نگه دارد، فقط همان یک بلوک عادی کنده می‌شود
            if (serverPlayer.isShiftKeyDown()) {
                return;
            }

            // بررسی اینکه بازیکن هر نوع «هو» (Hoe) در دست اصلی داشته باشد
            ItemStack heldTool = serverPlayer.getMainHandItem();
            if (!heldTool.is(ItemTags.HOES)) {
                return;
            }

            ACTIVE_HARVESTERS.add(playerId);
            try {
                harvestConnectedHay(level, serverPlayer, pos, heldTool);
            } finally {
                ACTIVE_HARVESTERS.remove(playerId);
            }
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ACTIVE_HARVESTERS.remove(handler.player.getUUID());
        });
    }

    private static void harvestConnectedHay(Level level, ServerPlayer player, BlockPos startPos, ItemStack tool) {
        Queue<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();

        visited.add(startPos);
        enqueueAdjacentHay(level, player, startPos, queue, visited);

        int brokenCount = 0;

        while (!queue.isEmpty() && brokenCount < MAX_HARVEST_BLOCKS) {
            if (!player.isCreative() && (tool.isEmpty() || !tool.is(ItemTags.HOES))) {
                break;
            }

            BlockPos currentPos = queue.poll();
            BlockState currentState = level.getBlockState(currentPos);

            if (!currentState.is(Blocks.HAY_BLOCK)) {
                continue;
            }

            // استفاده از سیستم استاندارد شکستن بلاک بازی (پشتیبانی کامل از دراپ، دوام هو و آمار بازی)
            boolean broken = player.gameMode.destroyBlock(currentPos);
            if (broken) {
                level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, currentPos, Block.getId(currentState));
                brokenCount++;
                enqueueAdjacentHay(level, player, currentPos, queue, visited);
            }
        }
    }

    private static void enqueueAdjacentHay(Level level, ServerPlayer player, BlockPos center, Queue<BlockPos> queue, Set<BlockPos> visited) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }

                    BlockPos neighborPos = center.offset(dx, dy, dz);

                    if (!visited.contains(neighborPos)
                            && level.mayInteract(player, neighborPos)
                            && level.getBlockState(neighborPos).is(Blocks.HAY_BLOCK)) {
                        visited.add(neighborPos);
                        queue.add(neighborPos);
                    }
                }
            }
        }
    }

    private static void loadConfig() {
        try {
            if (Files.exists(CONFIG_PATH)) {
                Properties props = new Properties();
                try (InputStream in = Files.newInputStream(CONFIG_PATH)) {
                    props.load(in);
                }
                modEnabled = Boolean.parseBoolean(props.getProperty("enabled", "true"));
            } else {
                saveConfig();
            }
        } catch (Exception ignored) {
        }
    }

    private static void saveConfig() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Properties props = new Properties();
            props.setProperty("enabled", Boolean.toString(modEnabled));
            try (OutputStream out = Files.newOutputStream(CONFIG_PATH)) {
                props.store(out, "Hay Reap Configuration");
            }
        } catch (Exception ignored) {
        }
    }
}
