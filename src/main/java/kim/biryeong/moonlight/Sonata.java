package kim.biryeong.moonlight;

import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** One real-time playback clock per connection, independent of puzzle time and spectator target. */
final class Sonata {
    static final String EVENT = "music.adagio";
    static final long LENGTH_MS = 331_400; // 14,614,740 stereo frames at 44.1 kHz
    static final float MIN_SOUND = 1.0f;
    private long next;
    private boolean playing;

    Sonata(long entered) {
        // Let the initial dimension switch and client sound reset finish.
        next = entered + 1_000;
    }

    boolean due(long now) {
        if (now < next) return false;
        next = now + LENGTH_MS;
        return true;
    }

    void tick(ServerPlayer player, long now) {
        if (!due(now)) return;
        var id = Moonlight.id(EVENT);
        // A delayed stream may still have a tail. Never stop another record or another listener.
        if (playing) player.connection.send(new ClientboundStopSoundPacket(id, SoundSource.RECORDS));
        // /playsound's minimum volume is a server-side fallback, not a packet field.
        // Anchor the stereo stream to its own listener even during long spectator teleports.
        player.connection.send(new ClientboundSoundEntityPacket(
                Holder.direct(SoundEvent.createVariableRangeEvent(id)), SoundSource.RECORDS,
                player, MIN_SOUND, 1.0f, player.getRandom().nextLong()));
        playing = true;
    }
}
