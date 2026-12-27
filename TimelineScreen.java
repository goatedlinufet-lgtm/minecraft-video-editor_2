package studio.mc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import studio.Export;
import studio.Timeline;

final class TimelineScreen extends Screen {
    private static final Timeline timeline = new Timeline();
    private static final int[][] SIZES = {{1280, 720}, {1920, 1080}, {2560, 1440}, {3840, 2160}};
    private static final int[] RATES = {30, 60, 120, 240};
    private static int video, music = -1, size = 1, rate = 1;
    private static volatile long playhead;
    private static final net.minecraft.util.Identifier FRAME =
        net.minecraft.util.Identifier.of("oneclientstudio", "preview");
    private net.minecraft.client.texture.NativeImageBackedTexture texture;
    private Preview preview;
    private boolean hasFrame;

    private void stopPreview() {
        if (preview != null) preview.stop();
    }

    private void togglePlay() {
        if (preview != null && preview.playing()) { stopPreview(); return; }
        if (timeline.clips().isEmpty()) { status = "Add a video first"; return; }
        if (playhead >= end()) playhead = 0;
        int w = Math.min(443, 212 * RATIOS[shape][0] / RATIOS[shape][1]);
        int h = w * RATIOS[shape][1] / RATIOS[shape][0];
        texture = new net.minecraft.client.texture.NativeImageBackedTexture(() -> "studio preview", w, h, true);
        client.getTextureManager().registerTexture(FRAME, texture);
        hasFrame = false;
        preview = new Preview(timeline.clips(), playhead, w, h, crop, ms -> playhead = ms);
    }

    private void drawFrame(DrawContext g) {
        if (preview == null) return;
        byte[] data = preview.latest.getAndSet(null);
        if (data != null) {
            var image = texture.getImage();
            for (int y = 0, i = 0; y < preview.height; y++)
                for (int x = 0; x < preview.width; x++, i += 4)
                    image.setColorArgb(x, y, 0xFF000000 | (data[i] & 255) << 16
                        | (data[i + 1] & 255) << 8 | (data[i + 2] & 255));
            texture.upload();
            hasFrame = true;
        }
        if (hasFrame)
            g.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, FRAME,
                555 - preview.width / 2, 191 - preview.height / 2, 0f, 0f,
                preview.width, preview.height, preview.width, preview.height);
    }

    @Override
    public void removed() {
        stopPreview();
    }
    private static volatile String status = "Add a rendered video to begin";
    private static volatile boolean busy;
    private static volatile double progress;
    private static final java.util.ArrayList<Export.Caption> captions = new java.util.ArrayList<>();
    private static int effect, color, quality = 1;
    private static boolean fades, loaded;
    private static String typed = "";
    private static int place, volume = 100, zoom = 1;

    private final Path root = FabricLoader.getInstance().getGameDir();
    private List<Path> videos, songs;
    private int slot;

    TimelineScreen() { super(Text.literal("Timeline")); }

    private List<Path> files(String folder, String types) {
        try {
            Path dir = Files.createDirectories(root.resolve(folder));
            try (var list = Files.list(dir)) {
                return list.filter(p -> p.toString().toLowerCase().matches(".*\\.(" + types + ")")).sorted().toList();
            }
        } catch (IOException e) { return List.of(); }
    }

    private record Hit(int x, int y, int w, int h, Runnable action) {}
    private final java.util.ArrayList<Hit> hits = new java.util.ArrayList<>();
    private static boolean audio = true, musicTab;
    private float scale;
    private static final String[] SHAPES = {"16:9", "9:16", "1:1", "4:5"};
    private static final int[][] RATIOS = {{16, 9}, {9, 16}, {1, 1}, {4, 5}};
    private static int shape;
    private static boolean crop;

    private int[] output() {
        int[] r = RATIOS[shape];
        int side = SIZES[size][1], low = Math.min(r[0], r[1]);
        return new int[] {side * r[0] / low / 2 * 2, side * r[1] / low / 2 * 2};
    }
    private int ox, oy;

    @Override
    protected void init() {
        load();
        videos = files("studio-videos", "mp4|mkv|mov|webm");
        songs = files("studio-music", "mp3|wav|ogg|m4a|flac");
        if (music >= songs.size()) music = -1;
        scale = Math.min(width / 998f, height / 569f);
        ox = (int) ((width - 998 * scale) / 2);
        oy = (int) ((height - 569 * scale) / 2);
        var field = new net.minecraft.client.gui.widget.TextFieldWidget(textRenderer,
            ox + (int) (797 * scale), oy + (int) (94 * scale), (int) (186 * scale), 16, Text.literal("Caption"));
        field.setMaxLength(100);
        field.setText(typed);
        field.setChangedListener(value -> typed = value);
        addDrawableChild(field);
    }

    private void save() {
        var lines = new java.util.ArrayList<String>();
        for (var c : timeline.clips())
            lines.add("clip\t" + c.start() + "\t" + c.in() + "\t" + c.length() + "\t" + c.source());
        for (var c : captions)
            lines.add("text\t" + c.start() + "\t" + c.end() + "\t" + c.color() + "\t" + c.text());
        try {
            Path temp = root.resolve("studio-project.tmp");
            Files.write(temp, lines);
            Files.move(temp, root.resolve("studio-project.txt"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { status = "Could not save project"; }
    }

    private void load() {
        if (loaded) return;
        loaded = true;
        try {
            Path file = root.resolve("studio-project.txt");
            if (!Files.exists(file)) return;
            for (String line : Files.readAllLines(file)) {
                String[] v = line.split("\t", 5);
                long a = Long.parseLong(v[1]), b = Long.parseLong(v[2]), d = Long.parseLong(v[3]);
                if (v[0].equals("clip")) timeline.add(0, v[4], a, b, d);
                else captions.add(new Export.Caption(a, b, (int) d, v[4]));
            }
            timeline.clearHistory();
        } catch (IOException | RuntimeException e) { status = "Could not load the whole project"; }
    }

    private long end() { return timeline.clips().stream().mapToLong(Timeline.Clip::end).max().orElse(0); }

    private Timeline.Clip current() {
        return timeline.clips().stream().filter(c -> playhead >= c.start() && playhead < c.end()).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Put the playhead on a clip"));
    }

    private void addVideo() {
        if (videos.isEmpty()) { status = "No videos in studio-videos"; return; }
        Path file = videos.get(Math.max(0, video));
        status = "Reading video...";
        new Thread(() -> {
            try {
                long ms = Export.durationMs(file);
                client.execute(() -> {
                    timeline.add(0, file.toString(), end(), 0, ms);
                    status = "Added " + file.getFileName();
                    save();
                    if (client.currentScreen == this) clearAndInit();
                });
            } catch (Exception e) { status = "Could not read video. Is FFmpeg on PATH?"; }
        }).start();
    }

    private void export() {
        if (busy || timeline.clips().isEmpty()) { status = busy ? "Already exporting" : "Timeline is empty"; return; }
        Path out = root.resolve("studio-videos/export-" + System.currentTimeMillis() + ".mp4");
        var command = Export.command(timeline.clips(), music < 0 || !audio ? null : songs.get(music),
            output()[0], output()[1], RATES[rate], out,
            effect, fades, new int[] {23, 18, 14}[quality], !captions.isEmpty(), volume / 100.0, crop);
        Path folder = root.resolve("studio-videos");
        try { Files.writeString(folder.resolve("captions.ass"), Export.ass(timeline.clips(), captions, output()[0], output()[1])); }
        catch (IOException e) { status = "Could not write captions"; return; }
        double total = timeline.clips().stream().mapToLong(Timeline.Clip::length).sum() * 1000.0;
        progress = 0;
        busy = true;
        status = "Exporting...";
        new Thread(() -> {
            try {
                var process = new ProcessBuilder(command).directory(folder.toFile())
                    .redirectError(folder.resolve("ffmpeg.log").toFile()).start();
                try (var reader = process.inputReader()) {
                    reader.lines().filter(l -> l.matches("out_time_us=\\d+"))
                        .forEach(l -> progress = Math.min(1, Long.parseLong(l.substring(12)) / total));
                }
                int code = process.waitFor();
                status = code == 0 ? "Saved " + out.getFileName() : "Export failed, see ffmpeg.log";
            } catch (Exception e) { status = "Export failed: " + e.getMessage(); }
            busy = false;
        }).start();
    }

    private void pickFile() {
        status = "Choose a file (look behind the game window)";
        new Thread(() -> {
            String picked = org.lwjgl.util.tinyfd.TinyFileDialogs
                .tinyfd_openFileDialog("Import video or music", "", null, null, false);
            client.execute(() -> {
                if (picked == null) status = "Import cancelled";
                else importFile(Path.of(picked));
            });
        }).start();
    }

    @Override
    public void onFilesDropped(List<Path> dropped) {
        dropped.forEach(this::importFile);
    }

    private void importFile(Path source) {
        String name = source.getFileName().toString();
        boolean isVideo = name.toLowerCase().matches(".*\\.(mp4|mkv|mov|webm)");
        if (!isVideo && !name.toLowerCase().matches(".*\\.(mp3|wav|ogg|m4a|flac)")) {
            status = "Unsupported file type: " + name;
            return;
        }
        status = "Importing " + name + "...";
        new Thread(() -> {
            try {
                Path folder = Files.createDirectories(root.resolve(isVideo ? "studio-videos" : "studio-music"));
                Path target = folder.resolve(name);
                if (Files.exists(target)) target = folder.resolve(System.currentTimeMillis() + "-" + name);
                Files.copy(source, target);
                Path copied = target;
                client.execute(() -> {
                    musicTab = !isVideo;
                    if (client.currentScreen == this) clearAndInit();
                    if (isVideo) { video = videos.indexOf(copied); addVideo(); }
                    else { music = songs.indexOf(copied); status = "Music selected: " + name; }
                });
            } catch (IOException e) { status = "Import failed: " + e.getMessage(); }
        }).start();
    }

    private void box(DrawContext g, int x, int y, int w, int h, int color) {
        g.fill(x + 3, y, x + w - 3, y + h, color);
        g.fill(x + 1, y + 1, x + 3, y + h - 1, color);
        g.fill(x + w - 3, y + 1, x + w - 1, y + h - 1, color);
        g.fill(x, y + 3, x + 1, y + h - 3, color);
        g.fill(x + w - 1, y + 3, x + w, y + h - 3, color);
    }

    private void text(DrawContext g, String value, int x, int y, int color) {
        g.drawText(textRenderer, value, x, y, color, false);
    }

    private void btn(DrawContext g, String label, int x, int y, int w, int h, boolean on, Runnable action) {
        if (on) box(g, x - 2, y - 2, w + 4, h + 4, 0x559B4DFF);
        box(g, x, y, w, h, on ? 0xFF6A22D9 : 0xFF1C1836);
        String shown = textRenderer.trimToWidth(label, w - 4);
        text(g, shown, x + (w - textRenderer.getWidth(shown)) / 2, y + (h - 8) / 2, 0xFFFFFFFF);
        hits.add(new Hit(x, y, w, h, action));
    }

    private void later() { status = "Not built yet"; }

    @Override
    public void render(DrawContext g, int mouseX, int mouseY, float delta) {
        hits.clear();
        g.fill(0, 0, width, height, 0xFF0B0918);
        g.getMatrices().pushMatrix();
        g.getMatrices().translate(ox, oy);
        g.getMatrices().scale(scale, scale);
        box(g, 16, 18, 26, 26, 0xFF8A2BE2);
        text(g, ">", 27, 27, 0xFFFFFFFF);
        text(g, "OneClient Studio", 50, 27, 0xFFFFFFFF);
        btn(g, "Editor", 232, 18, 90, 30, true, () -> {});
        btn(g, "Record", 328, 18, 90, 30, false, () -> client.setScreen(new EditorScreen(StudioMod.director)));
        btn(g, "Projects", 424, 18, 90, 30, false, this::later);
        btn(g, "Media", 520, 18, 90, 30, false, () -> musicTab = false);
        btn(g, "Settings", 616, 18, 90, 30, false, this::later);
        btn(g, "X", 966, 22, 22, 22, false, this::close);

        String[] side = {"Media", "Audio", "SFX", "Captions", "Effects", "Transitions", "Settings"};
        Runnable[] sideRun = {() -> musicTab = false, () -> musicTab = true, this::later,
            () -> status = "Type on the right, then press Apply",
            () -> effect = (effect + 1) % Export.EFFECTS.length, () -> fades = !fades, this::later};
        for (int i = 0; i < side.length; i++)
            btn(g, side[i], 4, 58 + i * 45, 56, 40, i == (musicTab ? 1 : 0), sideRun[i]);

        box(g, 63, 54, 260, 288, 0xFF14112A);
        text(g, musicTab ? "Music (studio-music)" : "Videos (studio-videos)", 74, 66, 0xFFFFFFFF);
        var list = musicTab ? songs : videos;
        for (int i = 0; i < Math.min(8, list.size()); i++) {
            final int n = i;
            btn(g, list.get(i).getFileName().toString(), 72, 88 + i * 28, 242, 24, musicTab && music == i, () -> {
                if (musicTab) music = music == n ? -1 : n;
                else { video = n; addVideo(); }
            });
        }
        if (list.isEmpty()) text(g, "No files yet", 74, 94, 0xFF8884A8);

        btn(g, "Import", 250, 61, 64, 20, true, this::pickFile);

        box(g, 327, 54, 460, 288, 0xFF14112A);
        btn(g, SIZES[size][1] + "p", 538, 60, 50, 18, false, () -> size = (size + 1) % SIZES.length);
        btn(g, RATES[rate] + " FPS", 596, 60, 60, 18, false, () -> rate = (rate + 1) % RATES.length);
        btn(g, "Shape " + SHAPES[shape], 340, 60, 74, 18, true, () -> {
            shape = (shape + 1) % SHAPES.length;
            crop = shape != 0;
        });
        btn(g, crop ? "Fill (crops)" : "Fit (bars)", 420, 60, 90, 18, false, () -> crop = !crop);
        int pw = Math.min(443, 212 * RATIOS[shape][0] / RATIOS[shape][1]);
        int ph = pw * RATIOS[shape][1] / RATIOS[shape][0];
        g.fill(555 - pw / 2, 191 - ph / 2, 555 + pw / 2, 191 + ph / 2, 0xFF000000);
        if (!hasFrame) text(g, "Press Play", 530, 185, 0xFF8884A8);
        drawFrame(g);
        btn(g, preview != null && preview.playing() ? "Pause" : "Play", 420, 306, 48, 22, true, this::togglePlay);
        for (var c : captions)
            if (playhead >= c.start() && playhead < c.end())
                text(g, c.text(), 555 - textRenderer.getWidth(c.text()) / 2, 270 - (c.color() / 4) * 80, 0xFFFFFFFF);
        btn(g, "|<", 476, 306, 26, 22, false, () -> playhead = 0);
        btn(g, "<", 516, 306, 26, 22, false, () -> playhead = Math.max(0, playhead - 500));
        btn(g, ">", 556, 306, 26, 22, false, () -> playhead = Math.min(end(), playhead + 500));
        btn(g, ">|", 596, 306, 26, 22, false, () -> playhead = end());
        text(g, playhead / 1000.0 + "s / " + end() / 1000.0 + "s", 650, 313, 0xFFCCCCEE);

        box(g, 791, 54, 203, 288, 0xFF14112A);
        text(g, "Text", 800, 68, 0xFFB98CFF);
        text(g, "Color", 800, 138, 0xFFCCCCEE);
        int[] swatch = {0xFFFFFFFF, 0xFFFF4DB8, 0xFF6CB8FF, 0xFF9B4DFF};
        for (int i = 0; i < 4; i++) {
            final int n = i;
            if (color == i) box(g, 862 + i * 28, 131, 24, 22, 0xFFB98CFF);
            box(g, 865 + i * 28, 134, 18, 16, swatch[i]);
            hits.add(new Hit(865 + i * 28, 134, 18, 16, () -> color = n));
        }
        text(g, "Position", 800, 176, 0xFFCCCCEE);
        String[] places = {"Bottom", "Middle", "Top"};
        for (int i = 0; i < 3; i++) {
            final int n = i;
            btn(g, places[i], 852 + i * 46, 170, 42, 20, place == i, () -> place = n);
        }
        btn(g, "Apply", 797, 250, 188, 24, true, () -> {
            if (typed.isBlank()) throw new IllegalArgumentException("Type caption text first");
            captions.add(new Export.Caption(playhead, playhead + 3000, color + 4 * place, typed));
        });
        btn(g, "Remove caption", 797, 282, 188, 22, false,
            () -> captions.removeIf(c -> playhead >= c.start() && playhead < c.end()));

        box(g, 63, 348, 765, 190, 0xFF14112A);
        long total = Math.max(15000, end());
        long span = total / zoom, from = Math.max(0, Math.min(playhead - span / 2, total - span));
        java.util.function.LongUnaryOperator at = t -> 147 + Math.max(0, Math.min(673, (t - from) * 673 / span));
        for (int i = 0; i <= 7; i++)
            text(g, (from + span * i / 7) / 1000 + "s", 147 + i * 93, 362, 0xFF8884A8);
        String[] tracks = {"Video", "Text", "Music", "Effect"};
        for (int i = 0; i < 4; i++) {
            g.fill(147, 383 + i * 24, 820, 405 + i * 24, 0xFF1C1836);
            text(g, tracks[i], 76, 390 + i * 24, 0xFFCCCCEE);
        }
        for (var c : timeline.clips()) {
            int x = (int) at.applyAsLong(c.start()), e = (int) at.applyAsLong(c.end());
            if (e > x) box(g, x, 383, Math.max(6, e - x - 1), 22, 0xFF3B5BDB);
        }
        for (var c : captions) {
            int x = (int) at.applyAsLong(c.start()), e = (int) at.applyAsLong(c.end());
            if (e > x) box(g, x, 407, Math.max(6, e - x), 22, 0xFF7B2FF7);
        }
        if (music >= 0 && audio && end() > 0) box(g, 147, 431, (int) at.applyAsLong(end()) - 147, 22, 0xFF5B2BB5);
        if (effect > 0 && end() > 0) box(g, 147, 455, (int) at.applyAsLong(end()) - 147, 22, 0xFF1F9D63);
        int px = (int) at.applyAsLong(playhead);
        g.fill(px, 374, px + 2, 480, 0xFFB98CFF);
        btn(g, "Undo", 72, 510, 44, 22, false, timeline::undo);
        btn(g, "Redo", 120, 510, 44, 22, false, timeline::redo);
        btn(g, "Split", 172, 510, 56, 22, false, () -> timeline.split(current().id(), playhead));
        btn(g, "Trim start", 232, 510, 70, 22, false, () -> timeline.trim(current().id(), 500, 0));
        btn(g, "Trim end", 306, 510, 66, 22, false, () -> timeline.trim(current().id(), 0, 500));
        btn(g, "Delete", 376, 510, 52, 22, false, () -> timeline.delete(current().id()));
        btn(g, "Zoom " + zoom + "x", 740, 510, 80, 22, false, () -> zoom = zoom == 8 ? 1 : zoom * 2);

        box(g, 832, 348, 162, 190, 0xFF14112A);
        text(g, "Export Settings", 842, 358, 0xFFFFFFFF);
        btn(g, output()[0] + "x" + output()[1], 842, 376, 142, 18, false, () -> size = (size + 1) % SIZES.length);
        btn(g, RATES[rate] + " FPS  MP4", 842, 398, 142, 18, false, () -> rate = (rate + 1) % RATES.length);
        btn(g, "Quality: " + new String[] {"small", "high", "ultra"}[quality], 842, 420, 142, 18, false,
            () -> quality = (quality + 1) % 3);
        btn(g, "Export audio: " + (audio ? "yes" : "no"), 842, 442, 142, 18, false, () -> audio = !audio);
        btn(g, "Export Video", 842, 500, 142, 30, true, this::export);
        if (busy) g.fill(842, 490, 842 + (int) (142 * progress), 494, 0xFF6CB8FF);
        text(g, status, 20, 551, 0xFF57E389);
        g.getMatrices().popMatrix();
        super.render(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
        double x = (click.x() - ox) / scale, y = (click.y() - oy) / scale;
        for (var hit : java.util.List.copyOf(hits))
            if (x >= hit.x() && x < hit.x() + hit.w() && y >= hit.y() && y < hit.y() + hit.h()) {
                // Play/Pause manages the preview itself; every other button stops it first.
                boolean isPlay = hit.x() == 420 && hit.y() == 306;
                if (!isPlay) { stopPreview(); preview = null; hasFrame = false; }
                try { hit.action().run(); }
                catch (IllegalArgumentException e) { status = e.getMessage(); }
                save();
                return true;
            }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean shouldPause() { return false; }
}
