package studio;

import java.util.Map;
import java.util.TreeMap;

/** Keyframed camera path: Catmull-Rom for position, shortest-turn blend for angles. */
public final class CameraPath {
    public record Pose(double x, double y, double z, double yaw, double pitch) {}
    public enum Easing {
        LINEAR, SMOOTH;
        double apply(double t) { return this == LINEAR ? t : t * t * (3 - 2 * t); }
    }
    private record Key(Pose pose, Easing easing) {}

    private final TreeMap<Long, Key> keys = new TreeMap<>();

    public void put(long ms, Pose pose, Easing easing) { keys.put(ms, new Key(pose, easing)); }
    public boolean remove(long ms) { return keys.remove(ms) != null; }
    public int size() { return keys.size(); }

    /** Moves a keyframe in time; refuses to overwrite another one. */
    public boolean move(long from, long to) {
        if (!keys.containsKey(from) || keys.containsKey(to)) return false;
        keys.put(to, keys.remove(from));
        return true;
    }

    public Pose sample(long ms) {
        if (keys.isEmpty()) throw new IllegalStateException("No keyframes");
        Map.Entry<Long, Key> a = keys.floorEntry(ms), b = keys.higherEntry(ms);
        if (a == null) return keys.firstEntry().getValue().pose();
        if (b == null) return a.getValue().pose();
        var before = keys.lowerEntry(a.getKey());
        var after = keys.higherEntry(b.getKey());
        Pose p1 = a.getValue().pose(), p2 = b.getValue().pose();
        Pose p0 = before == null ? p1 : before.getValue().pose();
        Pose p3 = after == null ? p2 : after.getValue().pose();
        double t = a.getValue().easing().apply((ms - a.getKey()) / (double) (b.getKey() - a.getKey()));
        return new Pose(
            spline(p0.x(), p1.x(), p2.x(), p3.x(), t),
            spline(p0.y(), p1.y(), p2.y(), p3.y(), t),
            spline(p0.z(), p1.z(), p2.z(), p3.z(), t),
            angle(p1.yaw(), p2.yaw(), t),
            p1.pitch() + (p2.pitch() - p1.pitch()) * t);
    }

    private static double spline(double a, double b, double c, double d, double t) {
        return 0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t
            + (3 * b - a - 3 * c + d) * t * t * t);
    }

    private static double angle(double from, double to, double t) {
        double delta = ((to - from) % 360 + 540) % 360 - 180;
        return from + delta * t;
    }
}
