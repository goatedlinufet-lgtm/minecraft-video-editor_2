package studio.mc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.text.Text;
import studio.CameraPath;

/** Holds the camera path and drives preview and rendering. All methods run on the client thread. */
final class Director {
    static final int FPS = 60;
    int selected, seconds = 3;
    boolean smooth;

    private final MinecraftClient client = MinecraftClient.getInstance();
    private final Path save = FabricLoader.getInstance().getConfigDir().resolve("oneclientstudio-path.txt");
    private final List<CameraPath.Pose> poses = new ArrayList<>();
    private CameraPath path = new CameraPath();
    private boolean playing, paused;
    private long pausedAt;
    private long started;
    private int frame, pending;
    private VideoWriter writer, last;

    Director() {
        try {
            if (Files.exists(save))
                for (String line : Files.readAllLines(save)) {
                    String[] v = line.split(" ");
                    poses.add(new CameraPath.Pose(Double.parseDouble(v[0]), Double.parseDouble(v[1]),
                        Double.parseDouble(v[2]), Double.parseDouble(v[3]), Double.parseDouble(v[4])));
                }
        } catch (IOException | RuntimeException e) {
            poses.clear();
        }
        rebuild();
    }

    int keyframes() { return poses.size(); }
    private long duration() { return (poses.size() - 1) * seconds * 1000L; }

    void add() {
        var p = client.player;
        if (p == null) return;
        poses.add(new CameraPath.Pose(p.getX(), p.getY(), p.getZ(), p.getYaw(), p.getPitch()));
        changed();
    }

    void selectNext() { if (!poses.isEmpty()) selected = (selected + 1) % poses.size(); }

    void replaceSelected() {
        var p = client.player;
        if (p == null || selected >= poses.size()) return;
        poses.set(selected, new CameraPath.Pose(p.getX(), p.getY(), p.getZ(), p.getYaw(), p.getPitch()));
        changed();
    }

    void deleteSelected() {
        if (selected < poses.size()) poses.remove(selected);
        selected = Math.max(0, Math.min(selected, poses.size() - 1));
        changed();
    }

    void moveEarlier() {
        if (selected <= 0 || selected >= poses.size()) return;
        java.util.Collections.swap(poses, selected, --selected + 1);
        changed();
    }

    void cycleSeconds() { seconds = seconds % 10 + 1; rebuild(); }
    void toggleSmooth() { smooth = !smooth; rebuild(); }

    private void rebuild() {
        path = new CameraPath();
        for (int i = 0; i < poses.size(); i++)
            path.put(i * seconds * 1000L, poses.get(i),
                smooth ? CameraPath.Easing.SMOOTH : CameraPath.Easing.LINEAR);
    }

    private void changed() {
        rebuild();
        var lines = poses.stream()
            .map(p -> p.x() + " " + p.y() + " " + p.z() + " " + p.yaw() + " " + p.pitch()).toList();
        try { Files.write(save, lines); }
        catch (IOException e) { say("Could not save the camera path: " + e.getMessage()); }
    }

    void start(boolean render) {
        stop();
        if (client.player == null || !client.player.isSpectator() || !client.isInSingleplayer()) {
            say("Use a singleplayer world in spectator mode (/gamemode spectator)");
            return;
        }
        if (poses.size() < 2) { say("Add at least 2 keyframes"); return; }
        if (render) {
            if (last != null && last.busy()) { say("Still saving the last video"); return; }
            var fb = client.getFramebuffer();
            try {
                Path dir = FabricLoader.getInstance().getGameDir().resolve("studio-videos");
                Files.createDirectories(dir);
                writer = new VideoWriter(dir.resolve("video-" + System.currentTimeMillis() + ".mp4"),
                    fb.textureWidth, fb.textureHeight, FPS);
            } catch (IOException e) {
                say("Could not start FFmpeg. Is it installed and on PATH?");
                return;
            }
        }
        frame = -1;
        pending = 0;
        started = System.currentTimeMillis();
        playing = true;
        paused = false;
    }

    void frame() {
        if (!playing || paused) return;
        long ms;
        if (writer == null) {
            ms = System.currentTimeMillis() - started;
        } else {
            if (pending >= 3) return; // wait for the GPU to hand frames back
            if (frame >= 0) capture(writer);
            if (!playing) return;
            ms = ++frame * 1000L / FPS;
        }
        if (ms > duration()) { stop(); return; }
        var p = path.sample(ms);
        client.player.setVelocity(0, 0, 0);
        client.player.refreshPositionAndAngles(p.x(), p.y(), p.z(), (float) p.yaw(), (float) p.pitch());
    }

    private void capture(VideoWriter target) {
        var fb = client.getFramebuffer();
        if (!target.fits(fb.textureWidth, fb.textureHeight)) {
            say("Window size changed, render stopped");
            stop();
            return;
        }
        pending++;
        target.expect();
        ScreenshotRecorder.takeScreenshot(fb, image -> {
            try (image) {
                target.add(image.copyPixelsAbgr());
            }
            if (writer == target) pending--;
            target.finishIfDone();
        });
    }

    void togglePause() {
        if (!playing) return;
        paused = !paused;
        if (paused) pausedAt = System.currentTimeMillis();
        else started += System.currentTimeMillis() - pausedAt;
        say(paused ? "Paused" : "Resumed");
    }

    void stop() {
        if (!playing) return;
        playing = false;
        if (writer != null) {
            writer.close();
            last = writer;
            writer = null;
            say("Saving video to the studio-videos folder");
        }
    }

    private void say(String message) {
        if (client.player != null) client.player.sendMessage(Text.literal("[Studio] " + message), false);
    }
}
