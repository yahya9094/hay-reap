package com.example;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;

/**
 * ماد Hay Reap - برداشت زنجیره‌ای تمام بلوک‌های یونجه (Hay Bale) متصل به هم با هر نوع هو (نسخه 26.3 فابریک)
 */
public class ExampleMod implements ModInitializer {

    private static final int MAX_HARVEST_BLOCKS = 128;

    @Override
    public void onInitialize() {
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            // ۱. اجرا فقط در سمت سرور و بررسی معتبر بودن بازیکن
            if (level.isClientSide() || player == null) {
                return;
            }

            // ۲. بررسی اینکه بلوک کنده‌شده یونجه (Hay Bale) باشد
            if (!state.is(Blocks.HAY_BLOCK)) {
                return;
            }

            // ۳. اگر بازیکن دکمه Shift را نگه دارد، فقط همان یک بلوک عادی کنده می‌شود
            if (player.isShiftKeyDown()) {
                return;
            }

            // ۴. بررسی اینکه بازیکن هر نوع «هو» (Hoe) در دست اصلی داشته باشد
            ItemStack heldTool = player.getMainHandItem();
            if (!heldTool.is(ItemTags.HOES)) {
                return;
            }

            // ۵. شروع برداشت زنجیره‌ای تمام یونجه‌های متصل
            harvestConnectedHay(level, player, pos, heldTool);
        });
    }

    private static void harvestConnectedHay(Level level, Player player, BlockPos startPos, ItemStack tool) {
        Queue<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();

        visited.add(startPos);
        enqueueAdjacentHay(level, player, startPos, queue, visited);

        int brokenCount = 0;

        while (!queue.isEmpty() && brokenCount < MAX_HARVEST_BLOCKS) {
            // اگر در حالت Survival دوام هو تمام شد و شکست، عملیات متوقف شود
            if (!player.isCreative() && (tool.isEmpty() || !tool.is(ItemTags.HOES))) {
                break;
            }

            BlockPos currentPos = queue.poll();
            BlockState currentState = level.getBlockState(currentPos);

            if (!currentState.is(Blocks.HAY_BLOCK)) {
                continue;
            }

            if (!player.isCreative()) {
                Block.dropResources(currentState, level, currentPos, level.getBlockEntity(currentPos), player, tool);
                tool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            }

            level.removeBlock(currentPos, false);
            level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, currentPos, Block.getId(currentState));

            brokenCount++;
            enqueueAdjacentHay(level, player, currentPos, queue, visited);
        }
    }

    private static void enqueueAdjacentHay(Level level, Player player, BlockPos center, Queue<BlockPos> queue, Set<BlockPos> visited) {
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
}
