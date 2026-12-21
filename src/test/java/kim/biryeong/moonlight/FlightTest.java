package kim.biryeong.moonlight;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;

import net.minecraft.world.entity.player.Abilities;

import org.junit.jupiter.api.Test;

class FlightTest {
    @Test
    void restoreSavedFlightIndependentlyOfGameMode() {
        for (boolean allowed : new boolean[] {true, false})
            for (boolean airborne : new boolean[] {true, false}) {
                if (airborne && !allowed) continue;
                var a = new Abilities();
                var s = new Records.Save();
                s.mode = "adventure";
                a.mayfly = allowed;
                a.flying = airborne;
                s.rememberFlight(a);
                a.mayfly = true;
                a.flying = !airborne;
                new Gson().fromJson(new Gson().toJson(s), Records.Save.class).restoreFlight(a);
                assertEquals(allowed, a.mayfly);
                assertEquals(airborne, a.flying);
                assertFalse(a.instabuild);
            }
    }

    @Test
    void oldSavesCannotExportFlightToSurvival() {
        for (String mode : new String[] {"adventure", "survival", "creative", "spectator"}) {
            var save = new Records.Save();
            save.mode = mode;
            var a = new Abilities();
            a.flying = a.mayfly = true;
            save.restoreFlight(a);
            assertEquals(mode.equals("creative") || mode.equals("spectator"), a.mayfly);
            assertEquals(mode.equals("spectator"), a.flying);
        }
    }
}
