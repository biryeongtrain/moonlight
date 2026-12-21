package kim.biryeong.moonlight;

import eu.pb4.polymer.resourcepack.api.ResourcePackBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Optional adapter for the installed QFX 0.18 pack. No edits to the engine JAR. Both graphs must
 * match. An incompatible graph keeps its native QFX shadows.
 */
final class MoonShadows {
    private static final String BODY = "float shadeBodies(vec3 p,vec3 dir,float dist){";
    private static final String AXIS = "ivec3 param=chromaWord(address+5);";
    private static final String BOUNDS = "float r=float(min(x.r,y.r))*.015625;";
    private static final String SKIP = "if(kind==2||kind==4)continue;";
    private static final String PEDESTAL =
            """
            // Physical stands sit under optical objects but aren't optical sensors.
            if(moonLight && (kind==1||kind==2)){
                vec3 stand=opPoint(k+2);
                float height=kind==2?1.89:(abs(opPoint(k+5).x-.775)<.002?3.:1.85);
                stand.y+=.51-height;
                vec3 q=stand-p;
                vec3 ds=q-d*clamp(dot(q,d)/dd,0.,1.);
                if(dot(ds,ds)<.8){
                    vec3 iv=opInv(d),hw=vec3(.50,.508,.50);
                    vec3 a=(q-hw)*iv,b=(q+hw)*iv;
                    vec3 lo=min(a,b),hi=max(a,b);
                    if(max(.0002,moonMax(lo))<min(.9998,-moonMax(-hi)))return true;
                }
            }
            """;

    private static final String SUM =
            "reachLum+=min(dot(col,CH_LUMA)*surfaceWeight,1.)*visibility;";

    static String adapt(String original, String shapes, String lines) {
        if (original == null || original.contains("float moonPlayer(")) return null;
        for (String hook : List.of(BODY, AXIS, BOUNDS, SKIP, SUM))
            if (original.indexOf(hook) < 0 || original.indexOf(hook) != original.lastIndexOf(hook))
                return null;
        return original.replace(BODY, shapes + "\n" + BODY)
                .replace(AXIS, AXIS + "\n" + lines)
                .replace(
                        BOUNDS,
                        "if(moonLight && tag.b==1)return"
                                + " moonPlayer(c,dir,dist,float(y.r)*.015625);\n"
                                + BOUNDS)
                .replace(
                        SUM,
                        "reachLum+=min((beam?.19+.81*dot(col,CH_LUMA):dot(col,CH_LUMA))*surfaceWeight,1.)*visibility;")
                .replace(SKIP, PEDESTAL + SKIP);
    }

    static void install(ResourcePackBuilder builder) {
        var cast = "assets/qfx/shaders/post/optical_cast.fsh";
        var live = "assets/qfx/shaders/post/optical_live.fsh";
        try (var stream = MoonShadows.class.getResourceAsStream("/moonlight-shadow.glsl");
                var line = MoonShadows.class.getResourceAsStream("/moonlight-line.glsl")) {
            if (line == null) throw new IOException("missing moonlight-line.glsl");
            var lines = new String(line.readAllBytes(), StandardCharsets.UTF_8);
            if (stream == null) throw new IOException("missing moonlight-shadow.glsl");
            String source = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            String a = adapt(builder.getStringData(cast), source, lines);
            String b = adapt(builder.getStringData(live), source, lines);
            if (a == null || b == null) {
                Moonlight.LOG.warn("Unknown QFX optical shader layout. Keeping engine shadows.");
                return;
            }
            if (!builder.addStringData(cast, a) || !builder.addStringData(live, b))
                throw new IllegalStateException("Polymer failed to write optical shaders");
            Moonlight.LOG.info(
                    "Moonlight installed QFX line lighting and player and instrument shadows");
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private MoonShadows() {}
}
