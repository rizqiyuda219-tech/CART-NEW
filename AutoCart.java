package autocart;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.block.AbstractRailBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.item.*;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import org.lwjgl.glfw.GLFW;

public class AutoCart implements ClientModInitializer {
    private boolean enabled = true;
    private boolean wasDrawingBow, wasCharged;
    private int drawTicks, lastSlot = -1;
    private BlockPos pendingRail;   // rel yang menunggu minecart
    private int returnSlot;

    @Override
    public void onInitializeClient() {
        KeyBinding toggle = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("Auto Cart ON/OFF", GLFW.GLFW_KEY_V, "Auto Cart"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            var player = client.player;
            if (player == null || client.world == null || client.interactionManager == null) {
                pendingRail = null;
                wasDrawingBow = wasCharged = false;
                return;
            }
            while (toggle.wasPressed()) {
                enabled = !enabled;
                player.sendMessage(Text.literal("Auto Cart: " + (enabled ? "ON" : "OFF")), true);
            }
            if (pendingRail != null) {
                placeCart(client);
                return;
            }

            int slot = player.getInventory().selectedSlot;
            ItemStack held = player.getMainHandStack();
            boolean drawing = player.isUsingItem() && player.getActiveItem().getItem() instanceof BowItem;
            boolean charged = held.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(held);

            boolean bowShot = wasDrawingBow && !drawing && drawTicks >= 3;
            boolean crossbowShot = wasCharged && !charged && held.getItem() instanceof CrossbowItem;
            if (enabled && client.currentScreen == null && slot == lastSlot && (bowShot || crossbowShot)) {
                placeRail(client);
            }

            drawTicks = drawing ? player.getItemUseTime() : 0;
            wasDrawingBow = drawing;
            wasCharged = charged;
            lastSlot = slot;
        });
    }

    private void placeRail(MinecraftClient client) {
        var player = client.player;
        HitResult result = player.raycast(4.5, 1.0f, false);
        if (!(result instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;

        int cart = find(client, Items.TNT_MINECART);
        if (cart < 0) return;
        returnSlot = player.getInventory().selectedSlot;

        BlockPos pos = hit.getBlockPos();
        if (client.world.getBlockState(pos).getBlock() instanceof AbstractRailBlock) {
            pendingRail = pos;
            return;
        }
        if (hit.getSide() != Direction.UP) return;

        int rail = find(client, Items.RAIL, Items.POWERED_RAIL, Items.DETECTOR_RAIL, Items.ACTIVATOR_RAIL);
        if (rail < 0) return;
        player.getInventory().selectedSlot = rail;
        client.interactionManager.interactBlock(player, Hand.MAIN_HAND, hit);
        pendingRail = pos.up();
    }

    private void placeCart(MinecraftClient client) {
        var player = client.player;
        int cart = find(client, Items.TNT_MINECART);
        if (cart >= 0 && client.world.getBlockState(pendingRail).getBlock() instanceof AbstractRailBlock) {
            player.getInventory().selectedSlot = cart;
            client.interactionManager.interactBlock(player, Hand.MAIN_HAND,
                    new BlockHitResult(Vec3d.ofCenter(pendingRail), Direction.UP, pendingRail, false));
        }
        player.getInventory().selectedSlot = returnSlot;
        pendingRail = null;
        wasDrawingBow = wasCharged = false;
    }

    private int find(MinecraftClient client, Item... items) {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = client.player.getInventory().getStack(i);
            for (Item item : items) if (stack.isOf(item)) return i;
        }
        return -1;
    }
}
