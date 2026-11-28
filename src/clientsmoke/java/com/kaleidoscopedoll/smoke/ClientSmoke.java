package com.kaleidoscopedoll.smoke;

import com.kaleidoscopedoll.client.custom.ClientPackSmoke;
import com.kaleidoscopedoll.client.custom.CustomDollLoader;
import com.kaleidoscopedoll.data.custom.ServerCustomDollLoader;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

public final class ClientSmoke implements ClientModInitializer {
    private static final long TIMEOUT_NANOS = Duration.ofMinutes(2).toNanos();
    private static final String SYNC_ID = "geometry.sync_smoke";
    private static final String PACK_COMMAND = "kaleidoscope_doll packs ";
    private final boolean serverSync = Boolean.getBoolean("kaleidoscopedoll.serverSyncSmoke");
    private long started;
    private int titleTicks;
    private int syncStep;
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
        if (serverSync) {
            tickServerSync(client);
            return;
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

    private void tickServerSync(Minecraft client) {
        if (System.nanoTime() - started > TIMEOUT_NANOS) {
            throw new IllegalStateException("Server doll sync stalled at step " + syncStep);
        }
        var connection = client.getConnection();
        var model = CustomDollLoader.getModel(SYNC_ID);
        var texture = CustomDollLoader.getTexture(SYNC_ID);
        var label = CustomDollLoader.getLanguage("en_us", SYNC_ID);
        boolean listed = ServerCustomDollLoader.getModels().contains(SYNC_ID);
        boolean present = model != null && texture != null && label.equals("Synced Doll");
        boolean absent = model == null && texture == null && label.equals(SYNC_ID);
        if (syncStep == 0 && connection != null && listed && present) {
            syncStep++;
            connection.sendCommand(PACK_COMMAND + "disable sync-smoke");
        } else if (syncStep == 1 && connection != null && !listed && absent) {
            syncStep++;
            connection.sendCommand(PACK_COMMAND + "enable sync-smoke");
        } else if (syncStep == 2 && connection != null && listed && present) {
            syncStep++;
            connection.getConnection().disconnect(Component.literal("Doll sync smoke complete"));
        } else if (syncStep == 3 && connection == null && absent) {
            syncStep++;
            var marker = Path.of(System.getProperty("kaleidoscopedoll.clientSmokeMarker"));
            try {
                Files.writeString(marker, "Server pack synced, disabled, enabled, and unloaded on disconnect.\n");
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            System.out.println("Server doll sync smoke passed.");
            client.stop();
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
