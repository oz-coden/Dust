package com.oz_coden.dust.benchmark;

import com.oz_coden.dust.client.BatchPlan;
import com.oz_coden.dust.client.DetailPolicy;
import com.oz_coden.dust.client.DetailPolicy.Frame;
import com.oz_coden.dust.client.DetailPolicy.Surface;
import com.oz_coden.dust.client.ClientPolicy;
import java.util.List;
import com.oz_coden.dust.client.Occlusion;
import com.oz_coden.dust.client.GearPolicy;
import com.oz_coden.dust.client.GearPolicy.Display;
import com.oz_coden.dust.client.GearPolicy.Part;
import com.oz_coden.dust.client.GearPolicy.Subject;
import java.util.Random;

final class OcclusionChecks {
    private OcclusionChecks() {}
    private static void frameDisplay() {
        check(DetailPolicy.surface(0, 180, 0) == Surface.SOUTH
                && DetailPolicy.surface(0, -180, 0) == Surface.SOUTH
                && DetailPolicy.surface(0, 0, 0) == Surface.NORTH, "fixed frame orientation");
        check(DetailPolicy.surface(45, 180, 0) == Surface.UNSUPPORTED
                && DetailPolicy.surface(0, 90, 0) == Surface.UNSUPPORTED
                && DetailPolicy.surface(0, 0, 90) == Surface.UNSUPPORTED, "custom orientation fallback");
        for (String preset : List.of("vanilla", "balanced", "aggressive")) {
            check(!ClientPolicy.parse(List.of("preset: " + preset)).hideBorder(), "border opt-in");
            var cfg = ClientPolicy.parse(List.of("preset: " + preset, "frames.hideBorder: true", "frames.detail: flat"));
            check(cfg.hideBorder() && cfg.frameDetail() == Frame.FLAT, "independent frame switches");
        }
        for (Frame detail : Frame.values()) {
            check(!DetailPolicy.omitBorder(true, detail, false, false), "empty frame");
            check(DetailPolicy.omitBorder(true, detail, false, true), "visible item");
            check(DetailPolicy.omitBorder(true, detail, true, false), "rendered map");
            check(!DetailPolicy.omitBorder(false, detail, true, true), "default map border");
            check(DetailPolicy.omitBorder(false, detail, false, true) == (detail == Frame.ICON), "distance mode");
        }
    }

    private static void sweep() {
        frameDisplay();
        for (boolean map : List.of(false, true)) {
            var cases = BatchPlan.batch15(map);
            int n = map ? 44 : 32;
            check(cases.size() == n && cases.stream().filter(x -> x.kind() == BatchPlan.Kind.MAP).count()
                    == (map ? 12 : 0), "batch15 optional maps");
            for (int i = 0; i < n / 2; i++) {
                var a = cases.get(i);
                var b = cases.get(n - i - 1);
                check(a.kind() == b.kind() && a.mode() == b.mode() && a.distance() == b.distance()
                        && a.pass() == 1 && b.pass() == 2, "batch15 reverse order");
            }
        }
        var combined = BatchPlan.batch14();
        check(combined.size() == 48 && !ClientPolicy.parse(List.of()).cacheBorder(), "border defaults");
        check(ClientPolicy.parse(List.of("frames.cacheBorder: true")).cacheBorder(), "border cache override");
        for (int i = 0; i < 24; i++) {
            var a = combined.get(i);
            var b = combined.get(47 - i);
            check(a.kind() == b.kind() && a.mode() == b.mode() && a.pass() == 1 && b.pass() == 2,
                    "batch14 mirrored modes");
        }
        var frames = BatchPlan.batch13();
        check(frames.size() == 40 && ClientPolicy.parse(List.of()).frameDetail() == Frame.VANILLA, "batch13 defaults");
        for (int i = 0; i < 20; i++) {
            var a = frames.get(i);
            var b = frames.get(39 - i);
            check(a.pass() == 1 && b.pass() == 2 && a.mode() == b.mode() && a.kind() == b.kind()
                    && a.distance() == b.distance(), "batch13 mirror");
        }
        for (Frame mode : Frame.values()) {
            var settings = ClientPolicy.parse(List.of("frames.detail: " + mode.name().toLowerCase(java.util.Locale.ROOT)));
            check(settings.frameDetail() == mode && DetailPolicy.frame(mode, true, false, 400) == Frame.VANILLA
                    && DetailPolicy.frame(mode, false, true, 400) == Frame.VANILLA, "protected detail");
        }
        check(DetailPolicy.frame(Frame.AUTO, false, false, 64) == Frame.VANILLA
                && DetailPolicy.frame(Frame.AUTO, false, false, 256) == Frame.FLAT
                && DetailPolicy.frame(Frame.AUTO, false, false, 257) == Frame.ICON, "auto distances");
        var batch = BatchPlan.batch12();
        check(batch.size() == 28 && ClientPolicy.parse(List.of("frames.cache: true",
                "signs.outline: auto")).cacheFrames(), "batch12 options");
        for (int i = 0; i < 14; i++) {
            var a = batch.get(i);
            var b = batch.get(27 - i);
            check(a.pass() == 1 && b.pass() == 2 && a.mode() == b.mode() && a.kind() == b.kind()
                    && a.distance() == b.distance(), "batch12 mirror");
        }
        var plan = BatchPlan.batch11();
        check(plan.size() == 26, "batch11 size");
        for (int i = 0; i < 13; i++) {
            var a = plan.get(i);
            var b = plan.get(25 - i);
            check(a.pass() == 1 && b.pass() == 2 && a.mode() == b.mode() && a.kind() == b.kind(), "batch11 mirror");
        }
        var test = new Occlusion();
        var baseline = new Occlusion();
        for (int frame = 0; frame < 128; frame++) {
            double eye = (Math.abs((frame & 63) - 32) - 16) / 8.0;
            int seam = frame < 64 ? 0 : -1;
            Occlusion.Grid wall = (x, y, z) -> z == 5 && x < seam && x >= -5 && y >= -3 && y < 3;
            baseline.begin(eye, 0, 0, false);
            test.begin(eye, 0, 0, true, false, false, true);
            for (int i = 0; i < 120; i++) {
                double x = i % 10 - 4.5, y = (i % 60) / 10 - 2.5;
                double z = i < 60 ? 10 : 11, radius = i < 60 ? 0.85 : 1;
                check(test.covered(wall, x, y, z, radius) == baseline.covered(wall, x, y, z, radius), "moving eye");
            }
        }
    }

    private static void check(boolean valid, String name) {
        if (!valid) throw new AssertionError(name);
    }

    static void run() {
        batch9();
        rectangles();
        sweep();
        for (boolean map : new boolean[]{false, true}) {
            var plan = BatchPlan.batch7(map);
            check(plan.size() == (map ? 34 : 28), "batch 7 length");
            for (int i = 0; i < plan.size() / 2; i++) {
                var first = plan.get(i);
                var last = plan.get(plan.size() - 1 - i);
                check(first.pass() == 1 && last.pass() == 2 && first.kind() == last.kind()
                        && first.mode() == last.mode() && first.distance() == last.distance(), "pair");
            }
        }
        var c = new Occlusion();
        Occlusion.Grid wall = (x, y, z) -> z == 5 && Math.abs(x) <= 2 && Math.abs(y) <= 2;
        Occlusion.Grid gap = (x, y, z) -> wall.opaque(x, y, z) && !(x == -1 && y == -1);
        c.begin(0, 0, 0, true);
        check(c.covered(wall, 0, 0, 10, 1), "full wall");
        int initial = c.reads();
        check(c.covered(wall, 0, 0, 10, 1) && c.reads() == initial && c.hits() > 0, "shared reads");
        c.begin(0, 0, 0, true);
        check(c.covered(wall, 0, 0, 10, 1) && c.reused() == 1 && c.reads() < initial, "plane hint");
        c.begin(0, 0, 0, true);
        check(!c.covered(gap, 0, 0, 10, 1), "open corner immediately visible");
        c.begin(8, 0, 0, true);
        check(!c.covered(wall, 0, 0, 10, 1), "camera moved");
        c.begin(0, 0, 0, true);
        check(!c.covered(wall, 7, 0, 10, 1), "target moved");
        check(!c.covered(wall, 0, 0, 5, 1), "intersecting wall");
        check(!c.covered(wall, 0, 0, Double.NaN, 1), "invalid distance");
        c.begin(0, 0, 0, false);
        for (int i = 0; i < 512; i++) check(!c.covered((x, y, z) -> false, 0, 0, 24, 1), "empty");
        check(c.reads() == 4096 && !c.covered(wall, 0, 0, 10, 1), "budget keeps targets");
        adaptive();
        equipment();
        randomized();
    }

    private static void batch9() {
        var plan = BatchPlan.batch9();
        check(plan.size() == 24 && plan.stream().map(BatchPlan.Scene::mode).distinct().count() == 12, "batch 9");
        for (int i = 0; i < 12; i++) {
            check(plan.get(i).mode() == plan.get(23 - i).mode() && plan.get(23 - i).pass() == 2, "reverse");
        }
        var defaults = ClientPolicy.parse(List.of());
        check(!defaults.frames() && !defaults.signs() && !defaults.occlusion() && !defaults.gear().active(), "default");
        var cfg = ClientPolicy.parse(List.of("\ufeffpreset: aggressive", "frames.reduce: false # keep",
                "occlusion.groups: false", "gear.stands.hands: show", "gear.self.armor: hide"));
        check(cfg.signs() && !cfg.frames() && cfg.rest() && !cfg.groups() && cfg.occlusion(), "client overrides");
        check(cfg.gear().mask(Subject.SELF, 0) == GearPolicy.bit(Part.ARMOR)
                && (cfg.gear().mask(Subject.STANDS, 257) & GearPolicy.bit(Part.HANDS)) == 0, "gear YAML");
        for (String bad : List.of("preset: vanilla", "  gear: false", "unknown: true", "gear.self.hands: none",
                "frames.hideBorder: yes", "signs.reduce: 1", "occlusion.rest: [false]", "frames.reduce: false: true")) {
            try {
                ClientPolicy.parse(List.of("preset: balanced", bad));
                throw new AssertionError(bad);
            } catch (IllegalArgumentException expected) {
                check(!expected.getMessage().isEmpty(), "diagnostic");
            }
        }
        for (boolean rest : new boolean[]{true, false}) {
            for (boolean group : new boolean[]{true, false}) {
                var c = new Occlusion();
                for (int i = 0; i < 4; i++) {
                    c.begin(0, 0, 0, true, rest, group);
                    c.covered((x, y, z) -> false, 0, 0, 10, 1);
                }
                check(c.sleeping() == rest, "independent sleep");
                c.begin(0, 0, 0.1, true, rest, group);
                Occlusion.Grid solid = (x, y, z) -> z == 5;
                check(c.covered(solid, -1.5, 0, 10, 1) && c.covered(solid, -0.5, 1, 11, 1)
                        && (c.groupHits() > 0) == group, "independent groups");
            }
        }
    }

    private static void rectangles() {
        var plan = BatchPlan.batch10();
        check(plan.size() == 30 && plan.stream().map(BatchPlan.Scene::mode).distinct().count() == 15, "batch10");
        for (int i = 0; i < 15; i++) check(plan.get(i).mode() == plan.get(29 - i).mode(), "mirror");
        var reference = new Occlusion();
        var test = new Occlusion();
        var random = new Random(1010);
        for (int i = 0; i < 120; i++) {
            int gap = random.nextInt(7) - 3;
            Occlusion.Grid wall = (x, y, z) -> (z == 5 && !(x == gap && y >= 0)) || (x == -5 && y < 2);
            reference.begin(0, 0, 0, true);
            test.begin(0, 0, 0, true, false, false, true);
            for (int n = 0; n < 80; n++) {
                double x = random.nextDouble() * 18 - 12, y = random.nextDouble() * 8 - 4;
                double z = n % 3 == 0 ? 4 : 10;
                check(test.covered(wall, x, y, z, 1) == reference.covered(wall, x, y, z, 1), "gap");
            }
        }
        test.begin(0, 0, 0, true, false, false, true);
        Occlusion.Grid all = (x, y, z) -> z == 5;
        check(test.covered(all, 0, 0, 10, 1) && test.covered(all, 0, 0, 10, 0.85)
                && test.groupHits() == 1, "rectangle hit");
        test.begin(0, 0, 0, true, false, false, true);
        check(!test.covered((x, y, z) -> false, 0, 0, 10, 1), "discard stale wall");
    }

    private static void adaptive() {
        var c = new Occlusion();
        Occlusion.Grid solid = (x, y, z) -> z == 5;
        Occlusion.Grid air = (x, y, z) -> false;
        for (int i = 0; i < 18; i++) {
            c.begin(0, 0, 0, true, true);
            check(!c.covered(air, 0, 0, 10, 1), "keep open");
            check(c.sleeping() == (i >= 3) && (c.reads() == 0) == c.sleeping(), "bounded sampling");
        }
        c.begin(0, 0, 0, true, true);
        check(c.covered(solid, -1.5, 0, 10, 1), "periodic wake");
        check(c.covered(solid, -0.5, 1, 11, 1) && c.groupHits() == 1, "negative cell");
        c.begin(0, 0, 0, true, true);
        check(!c.covered(air, -0.5, 1, 11, 1), "no stale group");
        for (int i = 0; i < 3; i++) {
            c.begin(0, 0, 0, true, true);
            c.covered(air, 0, 0, 10, 1);
        }
        check(c.sleeping(), "asleep");
        c.begin(0.1, 0, 0, true, true);
        check(!c.sleeping() && c.covered(solid, 0, 0, 10, 1), "moving camera");
        c.begin(0.1, 0, 0, true);
        check(!c.sleeping() && c.groupHits() == 0, "manual reset");
    }

    private static void equipment() {
        var plan = BatchPlan.batch8();
        check(plan.size() == 34, "batch 8 length");
        for (int i = 0; i < 17; i++) {
            var scene = plan.get(i);
            check(plan.get(33 - i).equals(new BatchPlan.Scene(2, scene.kind(), 10, scene.mode())), "reverse");
        }
        var policy = new GearPolicy();
        check(!policy.active(), "default gear");
        policy.set(Subject.OTHERS, Part.GLINT, Display.NEAR);
        policy.set(Subject.OTHERS, Part.HANDS, Display.HIDE);
        check(policy.mask(Subject.SELF, 257) == 0 && policy.mask(Subject.STANDS, 257) == 0, "scope");
        check(policy.mask(Subject.OTHERS, 256) == GearPolicy.bit(Part.HANDS), "near boundary");
        check(policy.mask(Subject.OTHERS, 257) == (GearPolicy.bit(Part.GLINT) | GearPolicy.bit(Part.HANDS)), "far mask");
        var draft = policy.copy();
        check(draft.display(Subject.OTHERS, Part.GLINT) == Display.NEAR
                && draft.display(Subject.OTHERS, Part.HANDS) == Display.HIDE, "gear draft");
        draft.reset();
        check(policy.active() && !draft.active(), "discard draft");
        policy.set(Subject.OTHERS, Part.HANDS, Display.SHOW);
        check(policy.mask(Subject.OTHERS, 256) == 0 && policy.active(), "restore single layer");
        policy.reset();
        check(!policy.active(), "connection reset");
    }

    private static void randomized() {
        // Independent reference: intersect every corner ray with a single finite wall.
        var random = new Random(707);
        var cached = new Occlusion();
        var scan = new Occlusion();
        var grouped = new Occlusion();
        int covered = 0;
        for (int i = 0; i < 6000; i++) {
            int axis = i % 3;
            int sign = i % 2 == 0 ? 1 : -1;
            int plane = sign > 0 ? 5 : -6;
            double[] eye = {random.nextDouble() - 0.5, random.nextDouble() - 0.5, random.nextDouble() - 0.5};
            double[] target = {random.nextDouble() * 12 - 6, random.nextDouble() * 12 - 6, random.nextDouble() * 12 - 6};
            target[axis] = 10 * sign;
            double radius = i % 4 == 0 ? 0.85 : 1;
            Occlusion.Grid grid = (x, y, z) -> {
                int a = axis == 0 ? x : axis == 1 ? y : z;
                int b = axis == 0 ? y : axis == 1 ? z : x;
                int d = axis == 0 ? z : axis == 1 ? x : y;
                return a == plane && b >= -2 && b < 3 && d >= -3 && d < 2;
            };
            cached.begin(eye[0], eye[1], eye[2], true);
            scan.begin(eye[0], eye[1], eye[2], false);
            boolean result = cached.covered(grid, target[0], target[1], target[2], radius);
            check(result == scan.covered(grid, target[0], target[1], target[2], radius), "cache parity");
            grouped.begin(eye[0], eye[1], eye[2], true, true);
            check(result == grouped.covered(grid, target[0], target[1], target[2], radius), "group parity");
            if (!result) continue;
            covered++;
            for (int corner = 0; corner < 8; corner++) {
                double[] vertex = target.clone();
                for (int j = 0; j < 3; j++) vertex[j] += (corner & (1 << j)) == 0 ? radius : -radius;
                double t = (plane + 0.5 - eye[axis]) / (vertex[axis] - eye[axis]);
                int u = (axis + 1) % 3, v = (axis + 2) % 3;
                double s = eye[u] + t * (vertex[u] - eye[u]);
                double h = eye[v] + t * (vertex[v] - eye[v]);
                check(t > 0 && t < 1 && s > -2 && s < 3 && h > -3 && h < 2, "exposed vertex");
            }
        }
        check(covered > 500 && covered < 5500, "both outcomes");
    }
}
