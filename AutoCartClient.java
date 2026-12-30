package id.autocart;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class AutoCartClient implements ClientModInitializer {
    private static final int MIN_DRAW_TICKS = 5;
    private boolean bowMode = true;
    private boolean drawing = false;
    private int drawTicks = 0;
    private int drawSlot = -1;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("autocart", "main"));
        KeyMapping crossbowKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.autocart.crossbow", InputConstants.KEY_V, category));
        KeyMapping toggleKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.autocart.toggle_bow", InputConstants.KEY_B, category));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            LocalPlayer player = mc.player;
            if (player == null || mc.gameMode == null) {
                drawing = false;
                return;
            }
            while (toggleKey.consumeClick()) {
                bowMode = !bowMode;
                player.sendOverlayMessage(Component.literal("Auto Cart Bow: " + (bowMode ? "ON" : "OFF")));
            }
            while (crossbowKey.consumeClick()) {
                crossbowCart(mc, player);
            }
            trackBow(mc, player);
        });
    }

    /** Begitu busur dilepas: pasang rail + TNT minecart di tick yang sama. */
    private void trackBow(Minecraft mc, LocalPlayer player) {
        int slot = player.getInventory().getSelectedSlot();
        if (player.isUsingItem() && player.getUseItem().is(Items.BOW)) {
            drawing = true;
            drawTicks = player.getTicksUsingItem();
            drawSlot = slot;
            return;
        }
        boolean released = drawing && slot == drawSlot && drawTicks >= MIN_DRAW_TICKS;
        drawing = false;
        if (released && bowMode) {
            placeCart(mc, player);
        }
    }

    /** Rail -> TNT minecart -> api -> tembak crossbow. */
    private void crossbowCart(Minecraft mc, LocalPlayer player) {
        int crossbow = -1;
        for (int i = 0; i < 9; i++) {
            var stack = player.getInventory().getItem(i);
            if (stack.is(Items.CROSSBOW) && CrossbowItem.isCharged(stack)) {
                crossbow = i;
                break;
            }
        }
        int flint = find(player, Items.FLINT_AND_STEEL);
        if (crossbow < 0 || flint < 0) {
            player.sendOverlayMessage(Component.literal("Butuh crossbow terisi + flint and steel di hotbar"));
            return;
        }
        BlockPos rail = placeCart(mc, player);
        if (rail == null) return;

        // Api satu blok di depan rail (ke arah pemain), supaya panah terbakar saat lewat
        Direction toPlayer = player.getDirection().getOpposite();
        BlockPos ground = rail.relative(toPlayer).below();
        player.getInventory().setSelectedSlot(flint);
        mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, topOf(ground));

        player.getInventory().setSelectedSlot(crossbow);
        mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
    }

    /** Pasang rail di blok yang dilihat, lalu TNT minecart. Null kalau gagal. */
    private BlockPos placeCart(Minecraft mc, LocalPlayer player) {
        if (!(mc.hitResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK
                || hit.getDirection() != Direction.UP) {
            return null;
        }
        int rail = find(player, Items.RAIL);
        int cart = find(player, Items.TNT_MINECART);
        if (rail < 0 || cart < 0) return null;

        int previous = player.getInventory().getSelectedSlot();
        BlockPos railPos = hit.getBlockPos().above();

        player.getInventory().setSelectedSlot(rail);
        boolean placed = mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit).consumesAction();
        if (placed) {
            player.getInventory().setSelectedSlot(cart);
            mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, topOf(railPos));
        }
        player.getInventory().setSelectedSlot(previous);
        return placed ? railPos : null;
    }

    private static BlockHitResult topOf(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
    }

    private static int find(LocalPlayer player, Item item) {
        for (int i = 0; i < 9; i++) {
            if (player.getInventory().getItem(i).is(item)) return i;
        }
        return -1;
    }
}
