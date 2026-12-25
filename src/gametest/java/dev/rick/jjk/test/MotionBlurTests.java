package dev.rick.jjk.test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.rick.jjk.config.JJKConfig;
import dev.rick.jjk.core.fx.MotionBlurStyle;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The motion-blur table (core/fx/MotionBlurStyle, drawn by client/render/MotionBlur): its config defaults, every rule
 * names at least one real animation clip, and every attack clip has a style (NONE for the ones that never blur). The look itself is proven by client
 * screenshots (docs/screenshots/motion_*.png).
 */
public class MotionBlurTests {
    /** Every clip in assets/jjk/animations: name to its priority (null when the clip doesn't say). */
    private static Map<String, String> clips() throws Exception {
        URL url = MotionBlurTests.class.getClassLoader().getResource("assets/jjk/animations");
        if (url == null) throw new AssertionError("no animations on the classpath");
        Map<String, String> out = new LinkedHashMap<>();
        try (Stream<Path> files = Files.walk(Path.of(url.toURI()))) {
            for (Path p : files.filter(f -> f.toString().endsWith(".json")).toList()) {
                JsonObject o = JsonParser.parseString(Files.readString(p)).getAsJsonObject();
                String name = p.getFileName().toString().replace(".json", "");
                out.put(name, o.has("priority") ? o.get("priority").getAsString() : null);
            }
        }
        return out;
    }

    @GameTest
    public void motionBlurDefaults(GameTestHelper h) {
        JJKConfig.Client c = new JJKConfig.Client();
        h.assertTrue(c.motionBlur == 2, "motion blur defaults to full");
        h.assertTrue(c.screenBlur, "the screen streak defaults on");
        h.succeed();
    }

    @GameTest
    public void everyMotionBlurRuleNamesARealClip(GameTestHelper h) throws Exception {
        Map<String, String> clips = clips();
        List<String> dead = new ArrayList<>();
        for (String rule : MotionBlurStyle.rulePatterns()) {
            // Each alternative of the rule must match a clip (a renamed clip would silently lose its look).
            for (String alt : splitTop(rule)) {
                Pattern p = Pattern.compile(alt);
                if (clips.keySet().stream().noneMatch(n -> p.matcher(n).matches())) dead.add(alt);
            }
        }
        h.assertTrue(dead.isEmpty(), "motion-blur rules naming no clip: " + dead);
        h.succeed();
    }

    @GameTest
    public void everyAttackClipHasAMotionBlurStyle(GameTestHelper h) throws Exception {
        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, String> e : clips().entrySet()) {
            if ("ATTACK".equals(e.getValue()) && MotionBlurStyle.of(e.getKey()) == null) missing.add(e.getKey());
        }
        h.assertTrue(missing.isEmpty(), "attack clips without a motion-blur style: " + missing);
        // The named moves of the prompt each get the layer they need.
        h.assertTrue(MotionBlurStyle.of("light_1").has(MotionBlurStyle.SMEAR), "M1 smears");
        for (String dodge : List.of("dash_forward", "miwa_step_back", "yuta_veilstep", "manji_dodge")) h.assertFalse(MotionBlurStyle.of(dodge).has(MotionBlurStyle.AFTERIMAGE), dodge + " leaves no afterimages");
        h.assertTrue(MotionBlurStyle.of("teleport").has(MotionBlurStyle.STREAK), "teleport streaks");
        h.assertTrue(MotionBlurStyle.of("miwa_rush_1").has(MotionBlurStyle.AFTERIMAGE), "Batto Rush's passes leave afterimages");
        h.assertTrue(MotionBlurStyle.of("rapid_barrage").has(MotionBlurStyle.RUSH), "Rapid Punches is a barrage");
        h.assertTrue(MotionBlurStyle.of("downslam").has(MotionBlurStyle.STREAK), "the downslam streaks");
        h.assertTrue(MotionBlurStyle.of("rika_haymaker").width() > MotionBlurStyle.LIGHT.width(), "Rika's swing is wider than a jab");
        h.succeed();
    }

    /** A regex's top-level alternatives ("a|b(c|d)" -> "a", "b(c|d)"). */
    private static List<String> splitTop(String re) {
        List<String> out = new ArrayList<>();
        int depth = 0, from = 0;
        for (int i = 0; i < re.length(); i++) {
            char ch = re.charAt(i);
            if (ch == '(') depth++;
            else if (ch == ')') depth--;
            else if (ch == '|' && depth == 0) {
                out.add(re.substring(from, i));
                from = i + 1;
            }
        }
        out.add(re.substring(from));
        return out;
    }
}
