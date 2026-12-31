package timer;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

public class TimerMod implements ClientModInitializer {
    private long timerEnd;      // 0 = no timer
    private long doneUntil;     // how long "Timer done!" stays up
    private long swStart;       // 0 = stopwatch not running
    private long swSaved;       // time kept while stopped

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
            dispatcher.register(ClientCommands.literal("timer")
                .then(ClientCommands.literal("stop").executes(c -> {
                    timerEnd = 0;
                    doneUntil = 0;
                    return 1;
                }))
                .then(ClientCommands.literal("start")
                    .then(ClientCommands.argument("time", StringArgumentType.greedyString())
                        .executes(c -> {
                            long seconds = parse(StringArgumentType.getString(c, "time"));
                            if (seconds <= 0) {
                                c.getSource().sendError(Component.literal(
                                    "Use /timer start 1,30 (min,sec) or 1,15,20 (hr,min,sec)"));
                                return 0;
                            }
                            timerEnd = System.currentTimeMillis() + seconds * 1000;
                            doneUntil = 0;
                            return 1;
                        }))));

            dispatcher.register(ClientCommands.literal("sw")
                .then(ClientCommands.literal("start").executes(c -> {
                    if (swStart == 0) swStart = System.currentTimeMillis();
                    return 1;
                }))
                .then(ClientCommands.literal("stop").executes(c -> {
                    if (swStart != 0) swSaved += System.currentTimeMillis() - swStart;
                    swStart = 0;
                    return 1;
                }))
                .then(ClientCommands.literal("reset").executes(c -> {
                    swStart = 0;
                    swSaved = 0;
                    return 1;
                })));
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            long now = System.currentTimeMillis();
            if (timerEnd != 0 && now >= timerEnd) {
                timerEnd = 0;
                doneUntil = now + 5000;
                if (client.player != null) {
                    client.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f);
                }
            }
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("simpletimer", "hud"), (graphics, delta) -> {
            long now = System.currentTimeMillis();
            var font = Minecraft.getInstance().font;
            int right = graphics.guiWidth() - 5;
            int y = 5;
            String top = null;
            int color = 0xFFFFFFFF;
            if (timerEnd != 0) {
                top = "Timer: " + format(timerEnd - now + 999);
            } else if (now < doneUntil) {
                top = "Timer done!";
                color = 0xFFFF5555;
            }
            if (top != null) {
                graphics.text(font, top, right - font.width(top), y, color);
                y += 12; // stopwatch goes underneath
            }
            long sw = swSaved + (swStart != 0 ? now - swStart : 0);
            if (swStart != 0 || sw > 0) {
                String line = "Stopwatch: " + format(sw);
                graphics.text(font, line, right - font.width(line), y, 0xFF55FF55);
            }
        });
    }

    // "20" = seconds, "1,30" = min,sec, "1,15,20" = hr,min,sec. Returns -1 if invalid.
    private static long parse(String text) {
        String[] parts = text.trim().split("\\s*,\\s*", -1);
        if (parts.length > 3) return -1;
        long total = 0;
        for (String part : parts) {
            if (!part.matches("[0-9]{1,9}")) return -1;
            total = total * 60 + Long.parseLong(part);
        }
        return total;
    }

    private static String format(long ms) {
        long s = ms / 1000;
        return String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
    }
}
