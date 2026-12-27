package studio.mc;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Pipes raw frames into FFmpeg on a background thread. */
final class VideoWriter {
    private final int width, height;
    private final Process ffmpeg;
    private final OutputStream pipe;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private int waiting;
    private boolean closing;

    VideoWriter(Path out, int width, int height, int fps) throws IOException {
        this.width = width;
        this.height = height;
        ffmpeg = new ProcessBuilder("ffmpeg", "-y", "-f", "rawvideo", "-pix_fmt", "rgba",
            "-s", width + "x" + height, "-r", String.valueOf(fps), "-i", "-",
            "-vf", "scale=trunc(iw/2)*2:trunc(ih/2)*2",
            "-c:v", "libx264", "-crf", "18", "-pix_fmt", "yuv420p", out.toString())
            .redirectErrorStream(true)
            .redirectOutput(out.resolveSibling("ffmpeg.log").toFile())
            .start();
        pipe = ffmpeg.getOutputStream();
    }

    boolean fits(int w, int h) { return w == width && h == height; }
    boolean busy() { return ffmpeg.isAlive(); }
    void expect() { waiting++; }

    void add(int[] abgr) {
        waiting--;
        worker.execute(() -> {
            var bytes = ByteBuffer.allocate(abgr.length * 4).order(ByteOrder.LITTLE_ENDIAN);
            bytes.asIntBuffer().put(abgr);
            try { pipe.write(bytes.array()); }
            catch (IOException e) { /* FFmpeg exited; see ffmpeg.log */ }
        });
    }

    void close() {
        closing = true;
        finishIfDone();
    }

    /** Closes the pipe once every requested frame has arrived. */
    void finishIfDone() {
        if (!closing || waiting > 0 || worker.isShutdown()) return;
        worker.execute(() -> {
            try { pipe.close(); }
            catch (IOException e) { /* already closed */ }
        });
        worker.shutdown();
    }
}
