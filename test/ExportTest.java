import java.nio.file.Path;
import studio.*;

public class ExportTest {
    public static void main(String[] args) throws Exception {
        var t = new Timeline();
        int a = t.add(0, "a.mp4", 0, 0, 3000);
        t.split(a, 1000);
        java.nio.file.Files.writeString(Path.of("captions.ass"),
            Export.ass(t.clips(), java.util.List.of(new Export.Caption(0, 2000, 9, "Hello")), 720, 1280));
        for (int i = 0; i < Export.EFFECTS.length; i++) {
        var cmd = Export.command(t.clips(), Path.of("m.wav"), 720, 1280, 60, Path.of("out.mp4"),
            i, true, 18, true, 0.5, i % 2 == 0);
        if (new ProcessBuilder(cmd).inheritIO().start().waitFor() != 0) throw new AssertionError("ffmpeg");
        long ms = Export.durationMs(Path.of("out.mp4"));
        if (Math.abs(ms - 3000) > 100) throw new AssertionError("duration " + ms);
        }
        System.out.println("Export test passed");
    }
}
