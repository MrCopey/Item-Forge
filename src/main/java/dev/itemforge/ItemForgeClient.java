package dev.itemforge;

import dev.itemforge.ui.PickerScreen;
import dev.itemforge.ui.UpdateScreen;
import dev.itemforge.update.Updater;
import dev.itemforge.ui.VillagerScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class ItemForgeClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("itemforge", "main"));
        KeyBinding open = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.itemforge.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_I, category));

        KeyBinding villager = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.itemforge.villager", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, category));

        Updater.check();
        boolean[] offered = {false};

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            // Offer an update once per session, from the title screen.
            if (!offered[0] && client.currentScreen instanceof TitleScreen title
                    && Updater.state() == Updater.State.AVAILABLE) {
                offered[0] = true;
                client.setScreen(new UpdateScreen(title));
            }
            while (open.wasPressed()) {
                if (client.player != null && client.currentScreen == null) {
                    client.setScreen(new PickerScreen());
                }
            }
            while (villager.wasPressed()) {
                if (client.player != null && client.currentScreen == null) {
                    client.setScreen(new VillagerScreen());
                }
            }
        });
    }
}
