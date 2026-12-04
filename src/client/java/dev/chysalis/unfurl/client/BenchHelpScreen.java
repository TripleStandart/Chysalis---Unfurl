package dev.chysalis.unfurl.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** The Joinery Bench guide: how building, frames, animation and motion work. Scrolls with the wheel. */
public class BenchHelpScreen extends Screen {
    private static final String[] SECTIONS = {"build", "frame", "contraption", "anim", "tween", "motion"};
    private static final int W = 360;
    private final Screen parent;
    private final List<Line> lines = new ArrayList<>();
    private int scroll, left, top, h;

    private record Line(String text, int color) {}

    public BenchHelpScreen(Screen parent) {
        super(Component.translatable("unfurl.help.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        h = Math.min(height - 8, 300);
        left = (width - W) / 2;
        top = Math.max(4, (height - h) / 2);
        lines.clear();
        for (String s : SECTIONS) {
            lines.add(new Line(Component.translatable("unfurl.help." + s + ".title").getString(), 0xFFFFC830));
            for (String l : UiDraw.wrap(font, Component.translatable("unfurl.help." + s).getString(), W - 20)) {
                lines.add(new Line(l, 0xFFDDDDDD));
            }
            lines.add(new Line("", 0));
        }
        addRenderableWidget(Button.builder(Component.translatable("unfurl.help.back"), b -> onClose())
                .bounds(left + W / 2 - 50, top + h - 26, 100, 20).build());
    }

    private int visible() {
        return (h - 26 - 26) / 10;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, Math.min(Math.max(0, lines.size() - visible()), scroll - (int) Math.signum(scrollY) * 3));
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        UiDraw.fill(g, left, top, left + W, top + h, 0xE0101010);
        UiDraw.frame(g, left, top, W, h, 0xFF6B5030);
        super.extractRenderState(g, mouseX, mouseY, delta);
        UiDraw.text(g, font, getTitle().getString(), left + 10, top + 8, 0xFFFFC830);
        int y = top + 24;
        int n = visible();
        for (int i = scroll; i < Math.min(lines.size(), scroll + n); i++) {
            Line l = lines.get(i);
            if (!l.text().isEmpty()) UiDraw.text(g, font, l.text(), left + 10, y, l.color());
            y += 10;
        }
        if (lines.size() > n) {
            int track = n * 10, bar = Math.max(10, track * n / lines.size());
            int by = top + 24 + (track - bar) * scroll / Math.max(1, lines.size() - n);
            UiDraw.fill(g, left + W - 5, by, left + W - 3, by + bar, 0xFF6B5030);
        }
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
