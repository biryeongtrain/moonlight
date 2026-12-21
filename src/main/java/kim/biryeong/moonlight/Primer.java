package kim.biryeong.moonlight;

import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.attachment.ManualAttachment;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.common.ClientboundPostEffectsPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;

import org.joml.Vector3f;

import java.util.List;

/**
 * Run the two real optical programs separately, without a light, caster or surface. The empty
 * post-effect list on the server remains authoritative.
 */
final class Primer implements AutoCloseable {
    private final ServerPlayer player;
    private ElementHolder holder;
    private int frame;
    private boolean sent;

    Primer(ServerPlayer player) {
        this.player = player;
    }

    boolean done() {
        if (player.hasDisconnected() || !player.getPostEffects().isEmpty()) {
            close();
            return true;
        }
        if (!player.connection.hasClientLoaded()) return false;
        frame++;
        if (frame == 1 || frame == 11) {
            String effect = frame == 1 ? "optical_cast" : "optical_live";
            player.connection.send(
                    new ClientboundPostEffectsPacket(List.of(Identifier.parse("qfx:" + effect))));
            sent = true;
            if (Boolean.getBoolean("moonlight.qa"))
                Moonlight.LOG.info("MOON_PRIME {} {}", effect, System.currentTimeMillis());
        }
        if (frame == 6) {
            var at = player.getEyePosition().add(player.getLookAngle().scale(1.2));
            holder = new ElementHolder();
            new ManualAttachment(holder, player.level(), () -> at);
            for (String name :
                    List.of(
                            "qfx:prime",
                            "qfx:optical_frame",
                            "qfx:optical_rays",
                            "moonlight:brass",
                            "moonlight:astrolabe")) {
                var node = new ItemDisplayElement();
                var icon = new ItemStack(Items.PAPER);
                icon.set(DataComponents.ITEM_MODEL, Identifier.parse(name));
                node.setItem(icon);
                node.setItemDisplayContext(ItemDisplayContext.NONE);
                node.setOverridePos(at);
                node.setScale(new Vector3f(.00001f));
                holder.addElement(node);
            }
            holder.startWatching(player.connection);
            holder.tick();
        }
        if (frame < 20) return false;
        close();
        return true;
    }

    public void close() {
        if (holder != null) {
            holder.destroy();
            holder = null;
        }
        if (sent && !player.hasDisconnected())
            player.connection.send(
                    new ClientboundPostEffectsPacket(List.copyOf(player.getPostEffects())));
        sent = false;
    }
}
