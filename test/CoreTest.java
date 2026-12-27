import studio.*;

public class CoreTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    public static void main(String[] args) {
        var path = new CameraPath();
        path.put(0, new CameraPath.Pose(0, 64, 0, 170, 0), CameraPath.Easing.LINEAR);
        path.put(1000, new CameraPath.Pose(10, 64, 0, -170, 0), CameraPath.Easing.LINEAR);
        check(Math.abs(path.sample(500).x() - 5) < 1e-9, "midpoint");
        check(Math.abs(path.sample(500).yaw() - 180) < 1e-9, "yaw takes short turn");
        check(path.move(1000, 2000) && path.sample(2000).x() == 10, "move key");

        var t = new Timeline();
        int a = t.add(0, "clip.mp4", 0, 0, 1000);
        int b = t.split(a, 400);
        check(t.get(a).length() == 400 && t.get(b).in() == 400, "split");
        t.undo();
        check(t.clips().size() == 1 && t.get(a).length() == 1000, "undo split");
        t.redo();
        check(t.clips().size() == 2, "redo split");
        try { t.move(b, 0, 100); check(false, "overlap allowed"); }
        catch (IllegalArgumentException expected) {}
        check(t.get(b).start() == 400, "failed edit changed nothing");
        System.out.println("All core tests passed");
    }
}
