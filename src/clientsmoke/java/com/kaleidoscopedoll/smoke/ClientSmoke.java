package com.kaleidoscopedoll.smoke;

import com.kaleidoscopedoll.client.custom.ClientPackSmoke;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

public final class ClientSmoke implements ClientModInitializer {
    private static final long TIMEOUT_NANOS = Duration.ofMinutes(2).toNanos();
    private long started;
    private int titleTicks;
    private Screen onboarding;

    @Override
    public void onInitializeClient() {
        started = System.nanoTime();
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft client) {
        var screen = screenAfterLoad(client);
        if (screen != null && screen != onboarding && screen.getClass().getSimpleName().equals("AccessibilityOnboardingScreen")) {
            onboarding = screen;
            client.execute(screen::onClose);
        }
        titleTicks = screen instanceof TitleScreen ? titleTicks + 1 : 0;
        if (titleTicks == 20) {
            if (!client.getResourceManager().getNamespaces().contains("kaleidoscope_doll")) {
                throw new IllegalStateException("The client did not load the mod's resources");
            }
            var marker = Path.of(System.getProperty("kaleidoscopedoll.clientSmokeMarker"));
            try {
                ClientPackSmoke.verify(marker.getParent());
                Files.writeString(marker, "Title screen, mod resources, and encrypted pack cache passed.\n");
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            System.out.println("Client smoke passed: title screen, mod resources, and encrypted pack cache.");
            client.stop();
        } else if (System.nanoTime() - started > TIMEOUT_NANOS) {
            throw new IllegalStateException("Client did not reach the title screen after resource loading");
        }
    }

    private static Screen screenAfterLoad(Minecraft client) {
        try {
            try {
                // The title screen moved from Minecraft to its GUI in newer versions.
                var screen = Minecraft.class.getField("screen");
                return Minecraft.class.getMethod("getOverlay").invoke(client) == null ? (Screen) screen.get(client) : null;
            } catch (NoSuchFieldException | NoSuchMethodException ignored) {
                var gui = client.gui;
                return gui.getClass().getMethod("overlay").invoke(gui) == null
                        ? (Screen) gui.getClass().getMethod("screen").invoke(gui) : null;
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot inspect the client screen", e);
        }
    }
}
