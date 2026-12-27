package studio;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Builds the FFmpeg commands. No Minecraft imports, so it can be tested alone. */
public final class Export {
    public record Caption(long start, long end, int color, String text) {}
    public static final String[] EFFECTS = {"No effect", "Cinematic", "Blur", "Glow", "B&W", "Glitch"};
    private static final String[] FILTERS = {"null",
        "eq=contrast=1.1:saturation=1.2,colorbalance=bs=0.1:rh=0.08", "gblur=sigma=4",
        "format=gbrp,split[g1][g2];[g2]gblur=sigma=12[g3];[g1][g3]blend=all_mode=screen:all_opacity=0.4",
        "hue=s=0", "rgbashift=rh=8:bh=-8,noise=alls=12:allf=t"};
    public static final String[] COLORS = {"White", "Pink", "Blue", "Purple"};
    private static final String[] ASS_COLORS = {"FFFFFF", "B84DFF", "FFB86C", "FF4D9B"};

    /** Subtitle file for FFmpeg. Times are moved to match the export, which drops gaps. */
    public static String ass(List<Timeline.Clip> clips, List<Caption> captions, int width, int height) {
        var out = new StringBuilder("[Script Info]\nScriptType: v4.00+\nPlayResX: " + 720 * width / Math.min(width, height)
            + "\nPlayResY: " + 720 * height / Math.min(width, height) + "\n"
            + "[V4+ Styles]\nFormat: Name, Fontname, Fontsize, PrimaryColour, Outline, Shadow, Alignment, MarginV\n"
            + "Style: Default,Arial,56,&H00FFFFFF,3,2,2,50\n[Events]\nFormat: Start, End, Style, Text\n");
        for (var c : captions) {
            long a = shift(clips, c.start()), b = shift(clips, c.end());
            if (b > a) out.append("Dialogue: " + time(a) + "," + time(b) + ",Default,{\\an" + (2 + 3 * (c.color() / 4)) + "\\fad(200,200)\\c&H"
                + ASS_COLORS[c.color() % 4] + "&}" + c.text().replaceAll("[{}\\\\\r\n]", "") + "\n");
        }
        return out.toString();
    }

    private static long shift(List<Timeline.Clip> clips, long t) {
        return clips.stream().mapToLong(c -> Math.max(0, Math.min(t, c.end()) - c.start())).sum();
    }

    private static String time(long ms) {
        return String.format(java.util.Locale.ROOT, "%d:%02d:%02d.%02d",
            ms / 3600000, ms / 60000 % 60, ms / 1000 % 60, ms / 10 % 100);
    }
    public static long durationMs(Path file) throws IOException, InterruptedException {
        var p = new ProcessBuilder("ffprobe", "-v", "error", "-show_entries", "format=duration",
            "-of", "csv=p=0", file.toString()).start();
        String out = new String(p.getInputStream().readAllBytes()).trim();
        if (p.waitFor() != 0 || out.isEmpty()) throw new IOException("Cannot read " + file);
        return Math.round(Double.parseDouble(out) * 1000);
    }

    /** Joins clips in timeline order (gaps are dropped). music may be null. */
    public static List<String> command(List<Timeline.Clip> clips, Path music, int width, int height,
                                       int fps, Path out,
                                       int effect, boolean fades, int crf, boolean subtitles, double volume, boolean crop) {
        var sorted = clips.stream().sorted(Comparator.comparingLong(Timeline.Clip::start)).toList();
        var cmd = new ArrayList<>(List.of("ffmpeg", "-y"));
        var filter = new StringBuilder();
        var labels = new StringBuilder();
        double total = 0;
        for (int i = 0; i < sorted.size(); i++) {
            var c = sorted.get(i);
            cmd.addAll(List.of("-ss", "" + c.in() / 1000.0, "-t", "" + c.length() / 1000.0, "-i", c.source()));
            total += c.length() / 1000.0;
            filter.append("[" + i + ":v]scale=" + width + ":" + height + ":force_original_aspect_ratio=" + (crop ? "increase" : "decrease") + ","
                + (crop ? "crop=" + width + ":" + height : "pad=" + width + ":" + height + ":(ow-iw)/2:(oh-ih)/2")
                + ",setsar=1,fps=" + fps
                + (fades ? ",fade=t=in:d=0.3,fade=t=out:st=" + Math.max(0, c.length() / 1000.0 - 0.3) + ":d=0.3" : "")
                + "[v" + i + "];");
            labels.append("[v" + i + "]");
        }
        filter.append(labels + "concat=n=" + sorted.size() + ":v=1:a=0[j];[j]" + FILTERS[effect]
            + (subtitles ? ",subtitles=captions.ass" : "") + "[v]");
        if (music != null) {
            cmd.addAll(List.of("-i", music.toString()));
            filter.append(";[" + sorted.size() + ":a]volume=" + volume + ",apad,atrim=0:" + total + ",afade=t=in:d=1,"
                + "afade=t=out:st=" + Math.max(0, total - 1) + ":d=1[a]");
        }
        cmd.addAll(List.of("-filter_complex", filter.toString(), "-map", "[v]"));
        if (music != null) cmd.addAll(List.of("-map", "[a]", "-c:a", "aac", "-b:a", "192k"));
        cmd.addAll(List.of("-c:v", "libx264", "-crf", "" + crf, "-progress", "pipe:1", "-nostats", "-pix_fmt", "yuv420p", out.toString()));
        return cmd;
    }
}
