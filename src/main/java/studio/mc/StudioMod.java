package studio.mc;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public final class StudioMod implements ClientModInitializer {
    static Director director;

    @Override
    public void onInitializeClient() {
        var category = KeyBinding.Category.create(Identifier.of("oneclientstudio", "main"));
        var open = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.oneclientstudio.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, category));
        var stop = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.oneclientstudio.stop", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, category));
        var pause = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.oneclientstudio.pause", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, category));
        director = new Director();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (open.wasPressed()) client.setScreen(new TimelineScreen());
            while (pause.wasPressed()) director.togglePause();
            while (stop.wasPressed()) director.stop();
            if (client.world == null) director.stop();
        });
        // Runs after the world is drawn and before the GUI, so footage has no HUD.
        HudElementRegistry.addFirst(Identifier.of("oneclientstudio", "frame"),
            (context, ticks) -> director.frame());
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof GameMenuScreen
                    || screen instanceof net.minecraft.client.gui.screen.TitleScreen)
                Screens.getButtons(screen).add(ButtonWidget
                    .builder(Text.literal("Video Editor"), b -> client.setScreen(new TimelineScreen()))
                    .dimensions(8, 8, 100, 20).build());
        });
    }
}
