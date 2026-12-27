package de.lightness.handy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Server-Seite: wer ruft wen an. Ohne Minecraft-Code, damit testbar. */
public final class CallManager {
    public static final long RING_TIMEOUT_MS = 30_000;

    public record Call(String caller, String callee, long started, boolean active) {
        public String other(String name) { return name.equals(caller) ? callee : caller; }
    }

    private final Map<String, Call> calls = new HashMap<>();

    public Call get(String name) { return calls.get(name); }

    /** false, wenn man sich selbst anruft oder einer schon telefoniert. */
    public boolean start(String caller, String callee, long now) {
        if (caller.equals(callee) || calls.containsKey(caller) || calls.containsKey(callee)) return false;
        put(new Call(caller, callee, now, false));
        return true;
    }

    /** Nur der Angerufene kann annehmen. */
    public Call accept(String name) {
        Call c = calls.get(name);
        if (c == null || c.active() || !c.callee().equals(name)) return null;
        Call active = new Call(c.caller(), c.callee(), c.started(), true);
        put(active);
        return active;
    }

    public Call end(String name) {
        Call c = calls.get(name);
        if (c != null) {
            calls.remove(c.caller());
            calls.remove(c.callee());
        }
        return c;
    }

    /** Beendet Anrufe, die zu lange klingeln. */
    public List<Call> expire(long now) {
        List<Call> old = new ArrayList<>();
        for (Call c : calls.values()) {
            if (!c.active() && now - c.started() > RING_TIMEOUT_MS && !old.contains(c)) old.add(c);
        }
        old.forEach(c -> end(c.caller()));
        return old;
    }

    public void clear() { calls.clear(); }

    private void put(Call c) {
        calls.put(c.caller(), c);
        calls.put(c.callee(), c);
    }
}
