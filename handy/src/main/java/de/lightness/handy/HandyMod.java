package de.lightness.handy;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Läuft auf dem Server (auch bei "Im LAN öffnen") und leitet alles weiter. */
public class HandyMod implements ModInitializer {
    private final CallManager calls = new CallManager();
    private final Map<String, Long> lastMessage = new HashMap<>();

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playC2S().register(Net.Action.TYPE, Net.Action.CODEC);
        PayloadTypeRegistry.playC2S().register(Net.VoiceUp.TYPE, Net.VoiceUp.CODEC);
        PayloadTypeRegistry.playS2C().register(Net.Event.TYPE, Net.Event.CODEC);
        PayloadTypeRegistry.playS2C().register(Net.VoiceDown.TYPE, Net.VoiceDown.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(Net.Action.TYPE,
                (payload, context) -> onAction(context.server(), context.player(), payload));

        ServerPlayNetworking.registerGlobalReceiver(Net.VoiceUp.TYPE, (payload, context) -> {
            String me = context.player().getScoreboardName();
            CallManager.Call call = calls.get(me);
            if (call == null || !call.active()) return;
            ServerPlayer other = context.server().getPlayerList().getPlayerByName(call.other(me));
            if (other != null) ServerPlayNetworking.send(other, new Net.VoiceDown(payload.data()));
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            String name = handler.player.getScoreboardName();
            hangUp(server, name, "Verbindung getrennt");
            lastMessage.remove(name);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (CallManager.Call c : calls.expire(System.currentTimeMillis())) {
                send(server, c.caller(), Net.ENDED, c.callee(), "Keine Antwort");
                send(server, c.callee(), Net.ENDED, c.caller(), "Verpasster Anruf");
            }
        });

        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            calls.clear();
            lastMessage.clear();
        });
    }

    private void onAction(MinecraftServer server, ServerPlayer player, Net.Action a) {
        String me = player.getScoreboardName();
        switch (a.kind()) {
            case Net.LIST -> {
                String names = server.getPlayerList().getPlayers().stream()
                        .filter(p -> p != player && ServerPlayNetworking.canSend(p, Net.Event.TYPE))
                        .map(ServerPlayer::getScoreboardName)
                        .sorted(String.CASE_INSENSITIVE_ORDER)
                        .collect(Collectors.joining("\n"));
                send(server, me, Net.CONTACTS, "", names);
            }
            case Net.MSG -> {
                String text = a.text().strip();
                long now = System.currentTimeMillis();
                if (text.isEmpty() || text.length() > Net.MAX_TEXT) return;
                if (now - lastMessage.getOrDefault(me, 0L) < 500) {
                    send(server, me, Net.INFO, "", "Nicht so schnell!");
                    return;
                }
                lastMessage.put(me, now);
                if (!reachable(server, a.name())) {
                    send(server, me, Net.INFO, "", a.name() + " ist nicht erreichbar");
                    return;
                }
                send(server, a.name(), Net.MESSAGE, me, text);
                send(server, me, Net.SENT, a.name(), text);
            }
            case Net.CALL -> {
                if (!reachable(server, a.name())) {
                    send(server, me, Net.INFO, "", a.name() + " ist nicht erreichbar");
                } else if (!calls.start(me, a.name(), System.currentTimeMillis())) {
                    send(server, me, Net.INFO, "", "Besetzt");
                } else {
                    send(server, me, Net.OUTGOING, a.name(), "");
                    send(server, a.name(), Net.INCOMING, me, "");
                }
            }
            case Net.ACCEPT -> {
                CallManager.Call c = calls.accept(me);
                if (c != null) {
                    send(server, c.caller(), Net.CONNECTED, c.callee(), "");
                    send(server, c.callee(), Net.CONNECTED, c.caller(), "");
                }
            }
            case Net.HANGUP -> hangUp(server, me, "Aufgelegt");
            default -> { }
        }
    }

    private void hangUp(MinecraftServer server, String name, String reason) {
        CallManager.Call c = calls.end(name);
        if (c == null) return;
        send(server, c.caller(), Net.ENDED, c.callee(), reason);
        send(server, c.callee(), Net.ENDED, c.caller(), reason);
    }

    private boolean reachable(MinecraftServer server, String name) {
        ServerPlayer p = server.getPlayerList().getPlayerByName(name);
        return p != null && ServerPlayNetworking.canSend(p, Net.Event.TYPE);
    }

    private void send(MinecraftServer server, String to, int kind, String name, String text) {
        ServerPlayer p = server.getPlayerList().getPlayerByName(to);
        if (p != null && ServerPlayNetworking.canSend(p, Net.Event.TYPE)) {
            ServerPlayNetworking.send(p, new Net.Event(kind, name, text));
        }
    }
}
