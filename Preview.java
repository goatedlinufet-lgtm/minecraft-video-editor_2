package studio.mc;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongConsumer;
import studio.Timeline;

/** Decodes the timeline with FFmpeg on a background thread, 30 frames a second, without sound. */
final class Preview {
    final int width, height;
    final AtomicReference<byte[]> latest = new AtomicReference<>();
    private volatile boolean stopped, done;
    private volatile Process process;

    Preview(List<Timeline.Clip> clips, long from, int width, int height, boolean crop, LongConsumer position) {
        this.width = width;
        this.height = height;
        var sorted = clips.stream().sorted(Comparator.comparingLong(Timeline.Clip::start)).toList();
        String size = width + ":" + height;
        String filter = "fps=30,scale=" + size + ":force_original_aspect_ratio=" + (crop ? "increase,crop=" + size
            : "decrease,pad=" + size + ":(ow-iw)/2:(oh-ih)/2");
        var thread = new Thread(() -> {
            try {
                for (var c : sorted) {
                    if (stopped || c.end() <= from) continue;
                    long skip = Math.max(0, from - c.start());
                    process = new ProcessBuilder("ffmpeg", "-v", "quiet", "-ss", "" + (c.in() + skip) / 1000.0,
                        "-i", c.source(), "-t", "" + (c.length() - skip) / 1000.0, "-vf", filter,
                        "-f", "rawvideo", "-pix_fmt", "rgba", "-")
                        .redirectError(ProcessBuilder.Redirect.DISCARD).start();
                    try (var in = process.getInputStream()) {
                        long began = System.nanoTime();
                        for (int n = 0; !stopped; n++) {
                            byte[] frame = in.readNBytes(width * height * 4);
                            if (frame.length < width * height * 4) break;
                            long wait = began + n * 1_000_000_000L / 30 - System.nanoTime();
                            if (wait > 0) Thread.sleep(wait / 1_000_000);
                            if (stopped) break;
                            latest.set(frame);
                            position.accept(c.start() + skip + n * 1000L / 30);
                        }
                    } finally {
                        process.destroy();
                    }
                }
                if (!stopped) position.accept(sorted.stream().mapToLong(Timeline.Clip::end).max().orElse(0));
            } catch (IOException | InterruptedException e) {
                // FFmpeg missing or interrupted: playback just ends.
            }
            done = true;
        });
        thread.setDaemon(true);
        thread.start();
    }

    boolean playing() { return !stopped && !done; }

    void stop() {
        stopped = true;
        if (process != null) process.destroy();
    }
}
