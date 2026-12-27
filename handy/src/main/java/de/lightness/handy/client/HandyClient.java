package de.lightness.handy.client;

import com.mojang.blaze3d.platform.InputConstants;
import de.lightness.handy.Net;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

public class HandyClient implements ClientModInitializer {
    enum State { IDLE, INCOMING, OUTGOING, TALKING }

    static State state = State.IDLE;
    static String partner = "";
    static long since;
    static List<String> contacts = new ArrayList<>();
    static final Map<String, List<String>> chats = new HashMap<>();
    static final Map<String, Integer> unread = new HashMap<>();
    private int ticks;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("handy", "main"));
        KeyMapping open = KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.handy.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, category));

        ClientPlayNetworking.registerGlobalReceiver(Net.Event.TYPE, (event, context) -> onEvent(context.client(), event));
        ClientPlayNetworking.registerGlobalReceiver(Net.VoiceDown.TYPE, (payload, context) -> {
            if (state == State.TALKING) Voice.receive(payload.data());
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (open.consumeClick()) {
                if (client.player == null) continue;
                if (!ClientPlayNetworking.canSend(Net.Action.TYPE)) {
                    toast(client, "Dieser Server hat die Handy-Mod nicht");
                    continue;
                }
                send(Net.LIST, "", "");
                client.setScreen(new PhoneScreen());
            }
            ticks++;
            if (state == State.INCOMING && ticks % 20 == 0) beep(client, 1.6F);
            if (state == State.OUTGOING && ticks % 40 == 0) beep(client, 0.8F);
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            Voice.stop();
            state = State.IDLE;
            partner = "";
            contacts = new ArrayList<>();
            chats.clear();
            unread.clear();
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("handy", "call"), (graphics, delta) -> {
            if (state == State.IDLE) return;
            Minecraft client = Minecraft.getInstance();
            String line = switch (state) {
                case INCOMING -> partner + " ruft an - drücke " + open.getTranslatedKeyMessage().getString();
                case OUTGOING -> "Rufe " + partner + " an...";
                default -> "Im Gespräch mit " + partner + "  " + duration() + (Voice.muted ? "  (stumm)" : "");
            };
            int w = client.font.width(line) + 12;
            graphics.fill(graphics.guiWidth() - w - 4, 4, graphics.guiWidth() - 4, 22, 0xCC000000);
            graphics.drawString(client.font, line, graphics.guiWidth() - w + 2, 9, 0xFF55FF55);
        });
    }

    private void onEvent(Minecraft client, Net.Event e) {
        String name = e.name();
        switch (e.kind()) {
            case Net.CONTACTS -> contacts = new ArrayList<>(e.text().isEmpty() ? List.of() : List.of(e.text().split("\n")));
            case Net.INCOMING -> {
                state = State.INCOMING;
                partner = name;
                toast(client, name + " ruft dich an!");
            }
            case Net.OUTGOING -> {
                state = State.OUTGOING;
                partner = name;
            }
            case Net.CONNECTED -> {
                state = State.TALKING;
                partner = name;
                since = System.currentTimeMillis();
                Voice.start();
            }
            case Net.ENDED -> {
                Voice.stop();
                state = State.IDLE;
                addLine(name, "* " + e.text());
                toast(client, e.text() + " (" + name + ")");
            }
            case Net.MESSAGE -> {
                addLine(name, name + ": " + e.text());
                if (!(client.screen instanceof PhoneScreen s && s.isChatWith(name))) {
                    unread.merge(name, 1, Integer::sum);
                    toast(client, "Nachricht von " + name + ": " + e.text());
                    beep(client, 2.0F);
                }
            }
            case Net.SENT -> addLine(name, "Du: " + e.text());
            case Net.INFO -> toast(client, e.text());
            default -> { }
        }
        if (client.screen instanceof PhoneScreen s) s.refresh();
    }

    private static void addLine(String name, String line) {
        List<String> lines = chats.computeIfAbsent(name, k -> new ArrayList<>());
        lines.add(line);
        if (lines.size() > 100) lines.remove(0);
    }

    static String duration() {
        long s = (System.currentTimeMillis() - since) / 1000;
        return String.format("%d:%02d", s / 60, s % 60);
    }

    static void send(int kind, String name, String text) {
        if (ClientPlayNetworking.canSend(Net.Action.TYPE)) {
            ClientPlayNetworking.send(new Net.Action(kind, name, text));
        }
    }

    private static void toast(Minecraft client, String text) {
        if (client.player != null) client.player.displayClientMessage(Component.literal("[Handy] " + text), false);
    }

    private static void beep(Minecraft client, float pitch) {
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), pitch));
    }
}
