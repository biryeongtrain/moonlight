package kim.biryeong.moonlight;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * A client-only item model keeps held gear out of the optical pass. The inventory remains
 * authoritative.
 */
final class StowedHands {
    private int selected = -1;
    private ItemStack primary = ItemStack.EMPTY, secondary = ItemStack.EMPTY;

    void update(ServerPlayer p, int tick) {
        var inventory = p.getInventory();
        int slot = inventory.getSelectedSlot();
        if (selected != slot) {
            if (selected >= 0 && !primary.isEmpty()) restore(p, selected);
            selected = slot;
            primary = ItemStack.EMPTY;
        }
        // A vanilla container resync can replace the local display model even if the item is
        // unchanged.
        primary = project(p, slot, primary, tick % 20 == 0);
        secondary = project(p, Inventory.SLOT_OFFHAND, secondary, tick % 20 == 0);
    }

    private static ItemStack project(ServerPlayer p, int slot, ItemStack last, boolean sync) {
        ItemStack item = p.getInventory().getItem(slot);
        if (item.isEmpty()) return ItemStack.EMPTY;
        if (!sync && ItemStack.matches(last, item)) return last;
        ItemStack display = item.copy();
        display.set(DataComponents.ITEM_MODEL, Moonlight.id("stowed"));
        p.connection.send(new ClientboundSetPlayerInventoryPacket(slot, display));
        return item.copy();
    }

    private static void restore(ServerPlayer p, int slot) {
        p.connection.send(p.getInventory().createInventoryUpdatePacket(slot));
    }

    void close(ServerPlayer p) {
        if (selected >= 0) restore(p, selected);
        restore(p, Inventory.SLOT_OFFHAND);
    }
}
