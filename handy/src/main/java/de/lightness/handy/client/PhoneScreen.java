package de.lightness.handy.client;

import de.lightness.handy.Net;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public class PhoneScreen extends Screen {
    private static final int W = 180, H = 220, PER_PAGE = 6;
    private String chat; // null = Kontaktliste
    private EditBox input;
    private String draft = "";
    private int page;
    private int left, top;

    public PhoneScreen() {
        super(Component.literal("Handy"));
    }

    boolean isChatWith(String name) { return name.equals(chat) && HandyClient.state == HandyClient.State.IDLE; }

    void refresh() {
        if (input != null) draft = input.getValue();
        rebuildWidgets();
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        input = null;
        if (HandyClient.state != HandyClient.State.IDLE) initCall();
        else if (chat != null) initChat();
        else initContacts();
    }

    private void initCall() {
        int y = top + 170;
        switch (HandyClient.state) {
            case INCOMING -> {
                button("§aAnnehmen", left + 10, y, 78, () -> HandyClient.send(Net.ACCEPT, "", ""));
                button("§cAblehnen", left + 92, y, 78, () -> HandyClient.send(Net.HANGUP, "", ""));
            }
            case OUTGOING -> button("§cAbbrechen", left + 40, y, 100, () -> HandyClient.send(Net.HANGUP, "", ""));
            default -> {
                button(Voice.muted ? "Mikro an" : "Stumm", left + 10, y, 78, () -> {
                    Voice.muted = !Voice.muted;
                    rebuildWidgets();
                });
                button("§cAuflegen", left + 92, y, 78, () -> HandyClient.send(Net.HANGUP, "", ""));
            }
        }
    }

    private void initContacts() {
        List<String> names = HandyClient.contacts;
        int pages = Math.max(1, (names.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.min(page, pages - 1);
        for (int i = page * PER_PAGE; i < Math.min(names.size(), (page + 1) * PER_PAGE); i++) {
            String name = names.get(i);
            int y = top + 28 + (i % PER_PAGE) * 24;
            int count = HandyClient.unread.getOrDefault(name, 0);
            button(name + (count > 0 ? " §e(" + count + ")" : ""), left + 10, y, 116, () -> {
                chat = name;
                draft = "";
                HandyClient.unread.remove(name);
                rebuildWidgets();
            });
            button("§aAnruf", left + 130, y, 40, () -> HandyClient.send(Net.CALL, name, ""));
        }
        button("<", left + 10, top + H - 28, 20, () -> { if (page > 0) page--; rebuildWidgets(); });
        button("Aktualisieren", left + 40, top + H - 28, 100, () -> HandyClient.send(Net.LIST, "", ""));
        button(">", left + 150, top + H - 28, 20, () -> { if (page < pages - 1) page++; rebuildWidgets(); });
    }

    private void initChat() {
        button("< Zurück", left + 10, top + 6, 50, () -> {
            chat = null;
            draft = "";
            HandyClient.send(Net.LIST, "", "");
            rebuildWidgets();
        });
        button("§aAnruf", left + 130, top + 6, 40, () -> HandyClient.send(Net.CALL, chat, ""));
        input = new EditBox(font, left + 10, top + H - 28, 116, 20, Component.literal("Nachricht"));
        input.setMaxLength(Net.MAX_TEXT);
        input.setValue(draft);
        addRenderableWidget(input);
        setInitialFocus(input);
        button("Senden", left + 130, top + H - 28, 40, this::sendMessage);
    }

    private void sendMessage() {
        if (input == null || input.getValue().isBlank()) return;
        HandyClient.send(Net.MSG, chat, input.getValue());
        input.setValue("");
        draft = "";
    }

    private void button(String label, int x, int y, int w, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(x, y, w, 20).build());
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (input != null && input.isFocused()
                && (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER)) {
            sendMessage();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.renderBackground(g, mouseX, mouseY, delta);
        g.fill(left - 4, top - 10, left + W + 4, top + H + 6, 0xFF3A3A3A); // Gehäuse
        g.fill(left, top, left + W, top + H, 0xFF101418);                 // Display
        g.fill(width / 2 - 20, top - 7, width / 2 + 20, top - 3, 0xFF101418);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        if (HandyClient.state != HandyClient.State.IDLE) {
            String status = switch (HandyClient.state) {
                case INCOMING -> "ruft dich an...";
                case OUTGOING -> "wird angerufen...";
                default -> HandyClient.duration();
            };
            g.drawCenteredString(font, HandyClient.partner, width / 2, top + 60, 0xFFFFFFFF);
            g.drawCenteredString(font, status, width / 2, top + 76, 0xFF55FF55);
            g.drawCenteredString(font, Voice.error, width / 2, top + 100, 0xFFFF5555);
        } else if (chat != null) {
            g.drawCenteredString(font, chat, width / 2, top + 12, 0xFFFFFFFF);
            List<String> rows = new ArrayList<>();
            for (String line : HandyClient.chats.getOrDefault(chat, List.of())) rows.addAll(wrap(line, W - 16));
            int y = top + 32;
            for (String row : rows.subList(Math.max(0, rows.size() - 15), rows.size())) {
                g.drawString(font, row, left + 8, y, row.startsWith("Du: ") ? 0xFF88CCFF : 0xFFFFFFFF);
                y += 10;
            }
        } else {
            g.drawCenteredString(font, "Kontakte", width / 2, top + 10, 0xFFFFFFFF);
            if (HandyClient.contacts.isEmpty()) {
                g.drawCenteredString(font, "Niemand sonst online", width / 2, top + 80, 0xFFAAAAAA);
            }
        }
    }

    private List<String> wrap(String text, int max) {
        List<String> out = new ArrayList<>();
        while (!text.isEmpty()) {
            String part = font.plainSubstrByWidth(text, max);
            if (part.isEmpty()) part = text.substring(0, 1);
            int space = part.lastIndexOf(' ');
            if (part.length() < text.length() && space > part.length() / 2) part = part.substring(0, space + 1);
            out.add(part);
            text = text.substring(part.length());
        }
        return out;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
