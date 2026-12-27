package studio.mc;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

final class EditorScreen extends Screen {
    private final Director director;
    private int slot;

    EditorScreen(Director director) {
        super(Text.literal("OneClient Studio"));
        this.director = director;
    }

    @Override
    protected void init() {
        slot = 0;
        button("Add keyframe", director::add);
        button("Replace selected", director::replaceSelected);
        button("Next keyframe", director::selectNext);
        button("Delete selected", director::deleteSelected);
        button("Move earlier", director::moveEarlier);
        button("Gap: " + director.seconds + "s", director::cycleSeconds);
        button("Easing: " + (director.smooth ? "smooth" : "linear"), director::toggleSmooth);
        button("Preview path", () -> { close(); director.start(false); });
        button("Render MP4 (" + Director.FPS + " FPS)", () -> { close(); director.start(true); });
        button("Timeline editor", () -> client.setScreen(new TimelineScreen()));
        button("Close", this::close);
    }

    private void button(String label, Runnable action) {
        int i = slot++;
        addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> {
            action.run();
            if (client.currentScreen == this) clearAndInit();
        }).dimensions(width / 2 - 104 + (i % 2) * 106, height / 2 - 50 + (i / 2) * 22, 102, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        int x = width / 2 - 110, y = height / 2 - 86;
        context.fill(x - 2, y - 2, x + 222, y + 190, 0xFF9B4DFF);
        context.fill(x, y, x + 220, y + 188, 0xF0110D1C);
        context.fill(x, y, x + 220, y + 3, 0xFFFF4DB8);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, y + 10, 0xFF6CB8FF);
        context.drawCenteredTextWithShadow(textRenderer,
            "Keyframes: " + director.keyframes()
                + (director.keyframes() > 0 ? "  Selected: " + (director.selected + 1) : ""), width / 2, y + 23, 0xFFFFFFFF);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() { return false; }
}
