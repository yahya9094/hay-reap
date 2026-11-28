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
 * ماد برداشت سریع یونجه (Hay Veinminer) برای ماینکرفت 26.3 (فابریک)
 * با شکستن یک بلاک یونجه با هر نوع هو (Hoe)، تمام یونجه‌های متصل به آن نیز جمع‌آوری می‌شوند.
 */
public class ExampleMod implements ModInitializer {

    // حداکثر تعداد بلاک یونجه‌ای که در یک حرکت کنده می‌شود (برای جلوگیری از لگ)
    private static final int MAX_HARVEST_BLOCKS = 128;

    @Override
    public void onInitialize() {
        // ثبت رویداد پس از شکسته شدن بلاک توسط بازیکن
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            // اجرا فقط در سمت سرور و اطمینان از معتبر بودن بازیکن
            if (level.isClientSide() || player == null) {
                return;
            }

            // بررسی اینکه بلاک شکسته شده یونجه باشد و بازیکن دکمه Shift را نگرفته باشد
            if (!state.is(Blocks.HAY_BLOCK) || player.isShiftKeyDown()) {
                return;
            }

            // بررسی اینکه ابزار دست اصلی بازیکن یکی از انواع هو (Hoe) باشد
            ItemStack heldTool = player.getMainHandItem();
            if (!heldTool.is(ItemTags.HOES)) {
                return;
            }

            // شروع جست‌وجو و برداشتن تمام یونجه‌های متصل
            harvestConnectedHay(level, player, pos, heldTool);
        });
    }

    /**
     * پیدا کردن و شکستن زنجیره‌ای تمام بلاک‌های یونجه متصل به نقطه شروع با الگوریتم BFS
     */
    private static void harvestConnectedHay(Level level, Player player, BlockPos startPos, ItemStack tool) {
        Queue<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();

        // ثبت نقطه شروع و اضافه کردن همسایه‌های آن به صف بررسی
        visited.add(startPos);
        enqueueAdjacentHay(level, startPos, queue, visited);

        int brokenCount = 0;

        while (!queue.isEmpty() && brokenCount < MAX_HARVEST_BLOCKS) {
            // در حالت بقا (Survival)، اگر هو شکست یا از دست بازیکن خارج شد، عملیات متوقف شود
            if (!player.isCreative() && (tool.isEmpty() || !tool.is(ItemTags.HOES))) {
                break;
            }

            BlockPos currentPos = queue.poll();
            BlockState currentState = level.getBlockState(currentPos);

            // اطمینان مجدد از اینکه بلاک فعلی هنوز یونجه است
            if (!currentState.is(Blocks.HAY_BLOCK)) {
                continue;
            }

            // انداختن آیتم یونجه و کم کردن یک واحد از دوام ابزار در حالت غیر کریتیو
            if (!player.isCreative()) {
                Block.dropResources(currentState, level, currentPos, level.getBlockEntity(currentPos), player, tool);
                tool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            }

            // حذف بلاک و پخش صدا و ذرات شکستن بلاک
            level.removeBlock(currentPos, false);
            level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, currentPos, Block.getId(currentState));

            brokenCount++;
            enqueueAdjacentHay(level, currentPos, queue, visited);
        }
    }

    /**
     * بررسی تمام ۲۶ جهت اطراف یک بلاک (مکعب ۳×۳×۳) و افزودن یونجه‌های جدید به صف
     */
    private static void enqueueAdjacentHay(Level level, BlockPos center, Queue<BlockPos> queue, Set<BlockPos> visited) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }

                    BlockPos neighborPos = center.offset(dx, dy, dz);

                    if (!visited.contains(neighborPos) && level.getBlockState(neighborPos).is(Blocks.HAY_BLOCK)) {
                        visited.add(neighborPos);
                        queue.add(neighborPos);
                    }
                }
            }
        }
    }
}
