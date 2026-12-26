package com.twix.visuals;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public class TwixClient implements ClientModInitializer {
private static KeyBinding menuKey;

@Override
public void onInitializeClient() {
    menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.twixvisuals.menu", InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_RIGHT_SHIFT, "category.twixvisuals"));

    // Открытие меню по Right Shift + постоянное обновление строк песни
    ClientTickEvents.END_CLIENT_TICK.register(client -> {
        while (menuKey.wasPressed()) {
            client.setScreen(new TwixScreen());
        }
        Lyrics.tick();
    });

    // World Lyrics: строки песни на HUD, не в чате
    HudRenderCallback.EVENT.register((context, tickCounter) -> {
        if (TwixState.currentLine == null || TwixState.currentLine.isEmpty()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        int w = mc.getWindow().getScaledWidth();
        int h = mc.getWindow().getScaledHeight();
        context.drawCenteredTextWithShadow(mc.textRenderer,
                Text.literal(TwixState.currentLine), w / 2, h - 70, 0x8F6FE0);
        if (TwixState.nextLine != null && !TwixState.nextLine.isEmpty()) {
            context.drawCenteredTextWithShadow(mc.textRenderer,
                    Text.literal(TwixState.nextLine), w / 2, h - 55, 0x60FFFFFF);
        }
    });
}
}
