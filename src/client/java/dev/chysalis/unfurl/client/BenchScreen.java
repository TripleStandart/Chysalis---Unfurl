package dev.chysalis.unfurl.client;

import dev.chysalis.unfurl.block.BenchFrame;
import dev.chysalis.unfurl.block.JoineryBenchBlockEntity;
import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.design.Easing;
import dev.chysalis.unfurl.design.Motion;
import dev.chysalis.unfurl.design.PieceKind;
import dev.chysalis.unfurl.design.Size;
import dev.chysalis.unfurl.net.BenchOps;
import dev.chysalis.unfurl.net.BenchPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Joinery Bench screen, in two columns. Left: what the frame builds, where the frame is and how big
 * (contraptions), what each cell holds. Right: the animation (states, frames between them, stepping,
 * tweening) and how crafted pieces move. Every button explains itself in a tooltip; "?" opens a guide.
 * Building itself happens in the world with the normal Chysalis tools.
 */
public class BenchScreen extends Screen {
    private static final int COL = 196, GAP = 12, W = 8 + COL + GAP + COL + 8;
    private static final int KIND_COLS = 3;
    private int H = 280;
    private final BlockPos pos;
    private int left, top, lx, rx;
    /** Settings the widgets were built for: any change rebuilds them. */
    private Object shown;
    private EditBox sizeW, sizeH, sizeD;
    /** Text positions worked out in init (the labels are drawn in extractRenderState). */
    private int frameLabelY, infoY, animLabelY, animStatusY, motionLabelY, bottomY;

    public BenchScreen(BlockPos pos) {
        super(Component.translatable("block.unfurl.joinery_bench"));
        this.pos = pos;
    }

    private JoineryBenchBlockEntity bench() {
        Level level = Minecraft.getInstance().level;
        return level != null && level.getBlockEntity(pos) instanceof JoineryBenchBlockEntity be ? be : null;
    }

    private static Object settings(JoineryBenchBlockEntity be) {
        return List.of(be.mode(), be.showFrame(), be.motion(), be.states(), be.between(), be.frame(), be.frameSize(),
                be.offset(), be.maxSize());
    }

    private static Tooltip tip(String key, Object... args) {
        return Tooltip.create(Component.translatable(key, args));
    }

    private Button button(Component label, int x, int y, int w, Runnable action, String tipKey, Object... args) {
        Button.Builder b = Button.builder(label, x0 -> action.run()).bounds(x, y, w, 20);
        if (tipKey != null) b.tooltip(tip(tipKey, args));
        return addRenderableWidget(b.build());
    }

    @Override
    protected void init() {
        JoineryBenchBlockEntity be = bench();
        if (be == null) {
            onClose();
            return;
        }
        shown = settings(be);
        PieceKind mode = be.mode();
        int kindRows = (PieceKind.values().length + KIND_COLS - 1) / KIND_COLS;
        H = Math.min(height - 8, 20 + kindRows * 22 + 168 + 28);
        left = (width - W) / 2;
        top = Math.max(4, (height - H) / 2);
        lx = left + 8;
        rx = left + 8 + COL + GAP;

        // ---- left column: kind, frame position and size
        int bw = (COL - 4 * (KIND_COLS - 1)) / KIND_COLS;
        PieceKind[] kinds = PieceKind.values();
        for (int n = 0; n < kinds.length; n++) {
            PieceKind k = kinds[n];
            Button b = button(Component.translatable("unfurl.kind." + k.id()), lx + (n % KIND_COLS) * (bw + 4),
                    top + 20 + (n / KIND_COLS) * 22, bw, () -> send(BenchPayload.MODE, k.ordinal()), "unfurl.hint." + k.id());
            b.active = k != mode;
        }
        int y = top + 20 + kindRows * 22 + 2;
        frameLabelY = y;
        y += 11;
        String[] arrows = {"→", "←", "↑", "↓", "unfurl.bench.far", "unfurl.bench.near"};
        int mw = (COL - 5 * 2) / 6;
        for (int d = 0; d < 6; d++) {
            int dir = d;
            Component label = d < 4 ? Component.literal(arrows[d]) : Component.translatable(arrows[d]);
            button(label, lx + d * (mw + 2), y, mw, () -> send(BenchPayload.MOVE_FRAME, dir), "unfurl.bench.move.tip." + d);
        }
        y += 22;
        sizeW = sizeH = sizeD = null;
        if (mode.resizable()) {
            Size s = be.frameSize();
            int ew = 26;
            int x = lx + font.width("W") + 3;
            sizeW = sizeBox(x, y, ew, s.w(), "unfurl.bench.size.w");
            x += ew + font.width("H") + 7;
            sizeH = sizeBox(x, y, ew, s.h(), "unfurl.bench.size.h");
            x += ew + font.width("D") + 7;
            sizeD = sizeBox(x, y, ew, s.d(), "unfurl.bench.size.d");
            x += ew + 4;
            button(Component.translatable("unfurl.bench.size.set"), x, y, lx + COL - x, this::applySize,
                    "unfurl.bench.size.tip", be.maxSize());
            y += 22;
        }
        infoY = y + 2;

        // ---- right column: animation and motion
        y = top + 20;
        animLabelY = y;
        animStatusY = y + 11;
        y += 24;
        int half = (COL - 2) / 2;
        Button prev = button(Component.translatable("unfurl.bench.prev_state"), rx, y, half,
                () -> send(BenchPayload.PREV, 0), "unfurl.bench.prev_state.tip");
        Button next = button(Component.translatable("unfurl.bench.next_state"), rx + half + 2, y, half,
                () -> send(BenchPayload.NEXT, 0), "unfurl.bench.next_state.tip");
        prev.active = be.frame() > 0;
        next.active = be.currentState() < be.states() - 1;
        y += 22;
        Button pf = button(Component.translatable("unfurl.bench.prev_frame"), rx, y, half,
                () -> send(BenchPayload.SCRUB, be.frame() - 1), "unfurl.bench.prev_frame.tip");
        Button nf = button(Component.translatable("unfurl.bench.next_frame"), rx + half + 2, y, half,
                () -> send(BenchPayload.SCRUB, be.frame() + 1), "unfurl.bench.next_frame.tip");
        pf.active = be.frame() > 0 && be.between() > 0;
        nf.active = be.frame() < be.frameCount() - 1 && be.between() > 0;
        y += 22;
        int third = (COL - 4) / 3;
        button(Component.translatable("unfurl.bench.add_state"), rx, y, third, () -> send(BenchPayload.ADD_STATE, 0),
                "unfurl.bench.add_state.tip").active = be.states() < Design.Animation.MAX_STATES;
        button(Component.translatable("unfurl.bench.remove_state"), rx + third + 2, y, third,
                () -> send(BenchPayload.REMOVE_STATE, 0), "unfurl.bench.remove_state.tip").active = be.states() > 2;
        button(Component.translatable("unfurl.bench.tween"), rx + 2 * (third + 2), y, COL - 2 * (third + 2),
                () -> send(BenchPayload.TWEEN, 0), "unfurl.bench.tween.tip").active = be.between() > 0;
        y += 22;
        // frames between two states: [-] n [+]
        String betweenLabel = Component.translatable("unfurl.bench.between", be.between()).getString();
        int blw = font.width(betweenLabel) + 6;
        button(Component.literal("-"), rx, y, 16, () -> send(BenchPayload.SET_BETWEEN, be.between() - 1),
                "unfurl.bench.between.tip").active = be.between() > 0;
        Button bl = button(Component.literal(betweenLabel), rx + 18, y, blw, () -> {}, "unfurl.bench.between.tip");
        bl.active = false;
        button(Component.literal("+"), rx + 20 + blw, y, 16, () -> send(BenchPayload.SET_BETWEEN, be.between() + 1),
                "unfurl.bench.between.tip").active = be.between() < Design.Animation.MAX_BETWEEN;
        y += 24;
        motionLabelY = y;
        y += 12;
        motionButtons(be.motion(), y);

        // ---- bottom
        bottomY = top + H - 26;
        int fourth = (W - 16 - 6) / 4;
        button(Component.translatable(be.showFrame() ? "unfurl.bench.frame_on" : "unfurl.bench.frame_off"), lx, bottomY, fourth,
                () -> send(BenchPayload.TOGGLE_FRAME, 0), "unfurl.bench.frame.tip");
        button(Component.translatable("unfurl.bench.craft"), lx + fourth + 2, bottomY, fourth,
                () -> send(BenchPayload.CRAFT, 0), "unfurl.bench.craft.tip");
        button(Component.translatable("unfurl.bench.help"), lx + 2 * (fourth + 2), bottomY, fourth,
                () -> Minecraft.getInstance().gui.setScreen(new BenchHelpScreen(this)), null);
        button(Component.translatable("unfurl.bench.close"), lx + 3 * (fourth + 2), bottomY, W - 16 - 3 * (fourth + 2),
                this::onClose, null);
    }

    private EditBox sizeBox(int x, int y, int w, int value, String tipKey) {
        EditBox e = new EditBox(font, x, y, w, 20, Component.translatable(tipKey));
        e.setMaxLength(2);
        e.setValue(Integer.toString(value));
        e.setTooltip(tip(tipKey));
        return addRenderableWidget(e);
    }

    private static int parse(EditBox e, int fallback) {
        try {
            return Integer.parseInt(e.getValue().replaceAll("[^0-9]", ""));
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private void applySize() {
        JoineryBenchBlockEntity be = bench();
        if (be == null || sizeW == null) return;
        Size cur = be.frameSize();
        int max = be.maxSize();
        Size s = new Size(Math.min(max, parse(sizeW, cur.w())), Math.min(max, parse(sizeH, cur.h())), Math.min(max, parse(sizeD, cur.d())));
        send(BenchPayload.SET_SIZE, s.pack());
    }

    private static Component onOff(String key, boolean on) {
        return Component.translatable(key, Component.translatable(on ? "unfurl.motion.on" : "unfurl.motion.off"));
    }

    /** Motion rows: style and easing type (with arrows); ease in / out and duration. */
    private void motionButtons(Motion m, int y) {
        int x = rx;
        button(Component.translatable(m.smooth() ? "unfurl.motion.smooth" : "unfurl.motion.frames"), x, y, 56,
                () -> setMotion(new Motion(!m.smooth(), m.easing(), m.easeIn(), m.easeOut(), m.durationMs())),
                m.smooth() ? "unfurl.motion.smooth.tip" : "unfurl.motion.frames.tip");
        x += 58;
        int ew = COL - 58 - 28;
        button(Component.literal("<"), x, y, 14, () -> setMotion(new Motion(m.smooth(), Easing.byOrdinal(m.easing().ordinal() - 1),
                m.easeIn(), m.easeOut(), m.durationMs())), "unfurl.motion.easing.tip");
        button(Component.translatable("unfurl.easing." + m.easing().id()), x + 14, y, ew,
                () -> setMotion(new Motion(m.smooth(), Easing.byOrdinal(m.easing().ordinal() + 1), m.easeIn(), m.easeOut(), m.durationMs())),
                "unfurl.motion.easing.tip");
        button(Component.literal(">"), x + 14 + ew, y, 14, () -> setMotion(new Motion(m.smooth(), Easing.byOrdinal(m.easing().ordinal() + 1),
                m.easeIn(), m.easeOut(), m.durationMs())), "unfurl.motion.easing.tip");
        y += 22;
        int third = (COL - 4) / 3;
        button(onOff("unfurl.motion.in", m.easeIn()), rx, y, third,
                () -> setMotion(new Motion(m.smooth(), m.easing(), !m.easeIn(), m.easeOut(), m.durationMs())), "unfurl.motion.in.tip");
        button(onOff("unfurl.motion.out", m.easeOut()), rx + third + 2, y, third,
                () -> setMotion(new Motion(m.smooth(), m.easing(), m.easeIn(), !m.easeOut(), m.durationMs())), "unfurl.motion.out.tip");
        int next = (m.durationIndex() + 1) % Motion.DURATIONS.length;
        Component time = m.durationMs() == 0 ? Component.translatable("unfurl.motion.auto")
                : Component.literal(m.durationMs() >= 1000 ? (m.durationMs() / 1000.0) + "s" : m.durationMs() + "ms");
        button(time, rx + 2 * (third + 2), y, COL - 2 * (third + 2),
                () -> setMotion(new Motion(m.smooth(), m.easing(), m.easeIn(), m.easeOut(), Motion.DURATIONS[next])),
                "unfurl.motion.duration.tip");
    }

    private void setMotion(Motion m) {
        send(BenchPayload.SET_MOTION, m.pack());
    }

    private void send(int op, int arg) {
        ClientPlayNetworking.send(new BenchPayload(pos, op, arg));
    }

    @Override
    public void tick() {
        super.tick();
        JoineryBenchBlockEntity be = bench();
        var player = Minecraft.getInstance().player;
        if (be == null || player == null || player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) > 64) {
            onClose();
            return;
        }
        if (!settings(be).equals(shown)) {
            boolean editing = sizeW != null && (sizeW.isFocused() || sizeH.isFocused() || sizeD.isFocused());
            Size before = shown instanceof List<?> l && l.size() > 6 && l.get(6) instanceof Size sz ? sz : null;
            String[] keep = editing && be.frameSize().equals(before) ? new String[]{sizeW.getValue(), sizeH.getValue(), sizeD.getValue()} : null;
            rebuildWidgets();
            if (keep != null && sizeW != null) {
                sizeW.setValue(keep[0]);
                sizeH.setValue(keep[1]);
                sizeD.setValue(keep[2]);
            }
        }
    }

    private void header(GuiGraphicsExtractor g, String text, int x, int y) {
        UiDraw.text(g, font, text, x, y, 0xFFFFC830);
        UiDraw.fill(g, x + font.width(text) + 4, y + 4, x + COL, y + 5, 0xFF6B5030);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        JoineryBenchBlockEntity be = bench();
        if (be == null) return;
        UiDraw.fill(g, left, top, left + W, top + H, 0xD0101010);
        UiDraw.frame(g, left, top, W, H, 0xFF6B5030);
        UiDraw.fill(g, left + 8 + COL + GAP / 2, top + 20, left + 8 + COL + GAP / 2 + 1, bottomY - 4, 0xFF3A2C1C);
        super.extractRenderState(g, mouseX, mouseY, delta);
        UiDraw.text(g, font, getTitle().getString(), lx, top + 7, 0xFFFFC830);

        PieceKind kind = be.mode();
        Size size = be.frameSize();
        header(g, Component.translatable("unfurl.bench.frame_header", size.w(), size.h(), size.d()).getString(), lx, frameLabelY);
        if (sizeW != null) {
            UiDraw.text(g, font, "W", sizeW.getX() - font.width("W") - 2, sizeW.getY() + 6, 0xFFDDDDDD);
            UiDraw.text(g, font, "H", sizeH.getX() - font.width("H") - 2, sizeH.getY() + 6, 0xFFDDDDDD);
            UiDraw.text(g, font, "D", sizeD.getX() - font.width("D") - 2, sizeD.getY() + 6, 0xFFDDDDDD);
        }
        int y = infoY;
        int bottom = bottomY - 4;
        // what the cells hold first (it changes while building), then the kind's hint (also its button's tooltip)
        y = cells(g, be, y, bottom) + 3;
        for (String line : UiDraw.wrap(font, Component.translatable("unfurl.hint." + kind.id()).getString(), COL)) {
            if (y > bottom - 10) break;
            UiDraw.text(g, font, line, lx, y, 0xFFAAAAAA);
            y += 10;
        }

        // animation
        header(g, Component.translatable("unfurl.bench.anim_header").getString(), rx, animLabelY);
        int s = be.currentState();
        String status = be.scrub() == 0
                ? Component.translatable("unfurl.bench.anim_at_state", s + 1, be.states()).getString()
                : Component.translatable("unfurl.bench.anim_at_frame", s + 1, s + 2, be.scrub(), be.between()).getString();
        UiDraw.text(g, font, status, rx, animStatusY, 0xFFDDDDDD);

        // motion: label and a plot of the easing curve (overshoot shows above / below the box)
        Motion m = be.motion();
        header(g, Component.translatable("unfurl.motion.header").getString(), rx, motionLabelY);
        int pw = 40, ph = 9, px = rx + COL - pw, py = motionLabelY - 1;
        UiDraw.fill(g, px - 2, py - 1, px + pw + 1, py + ph + 1, 0xFF101010);
        UiDraw.frame(g, px - 1, py, pw + 1, ph, 0xFF404040);
        for (int i = 0; i < pw; i++) {
            double e = m.ease(i / (double) (pw - 1));
            int yy = py + ph - 1 - (int) Math.round(e * (ph - 1));
            UiDraw.fill(g, px + i, yy, px + i + 1, yy + 1, 0xFF60D0FF);
        }
    }

    /** What each frame cell holds: every cell of a small frame, a summary for a contraption frame. */
    private int cells(GuiGraphicsExtractor g, JoineryBenchBlockEntity be, int y, int bottom) {
        Level level = Minecraft.getInstance().level;
        List<BenchFrame.Cell> cells = be.frameCells();
        if (cells.size() <= 4) {
            for (BenchFrame.Cell c : cells) {
                if (y > bottom - 10) break;
                FrameStatus st = FrameStatus.of(level, c.pos());
                String label = BenchOps.cellName(be.mode(), be.frameSize(), c.index()).getString();
                UiDraw.fill(g, lx, y + 1, lx + 6, y + 7, st.color | 0xFF000000);
                UiDraw.text(g, font, label + ": " + what(level, st, c.pos()).getString(), lx + 10, y, 0xFFDDDDDD);
                y += 11;
            }
            return y;
        }
        int[] n = new int[3];
        BenchFrame.Cell blocked = null;
        for (BenchFrame.Cell c : cells) {
            FrameStatus st = FrameStatus.of(level, c.pos());
            n[st.ordinal()]++;
            if (st == FrameStatus.BLOCKED && blocked == null) blocked = c;
        }
        String sum = Component.translatable("unfurl.bench.cells_summary", n[1], n[0], n[2]).getString();
        for (String line : UiDraw.wrap(font, sum, COL - 10)) {
            if (y > bottom - 10) break;
            UiDraw.fill(g, lx, y + 1, lx + 6, y + 7, (n[2] > 0 ? FrameStatus.BLOCKED : n[1] > 0 ? FrameStatus.USABLE : FrameStatus.EMPTY).color | 0xFF000000);
            UiDraw.text(g, font, line, lx + 10, y, 0xFFDDDDDD);
            y += 10;
        }
        if (blocked != null && y <= bottom - 10) {
            String b = BenchOps.cellName(be.mode(), be.frameSize(), blocked.index()).getString() + ": "
                    + what(level, FrameStatus.BLOCKED, blocked.pos()).getString();
            while (b.length() > 1 && font.width(b) > COL) b = b.substring(0, b.length() - 1);
            UiDraw.text(g, font, b, lx, y, 0xFFFF8080);
            y += 10;
        }
        return y;
    }

    private static Component what(Level level, FrameStatus s, BlockPos p) {
        return switch (s) {
            case EMPTY -> Component.translatable("unfurl.bench.cell_empty");
            case USABLE -> Component.translatable("unfurl.bench.cell_ok", materialName(level, p));
            case BLOCKED -> Component.translatable("unfurl.bench.cell_blocked", level.getBlockState(p).getBlock().getName());
        };
    }

    /** "Oak Planks" for a plain block, "chiseled Oak Planks" for a chiseled one (its main material). */
    private static Component materialName(Level level, BlockPos p) {
        BlockState st = level.getBlockState(p);
        if (dev.chysalis.api.ChysalisApi.isChiseled(st)) {
            BlockState main = dev.chysalis.api.ChysalisApi.mainMaterial(level, p);
            if (main != null) return Component.translatable("unfurl.bench.chiseled_of", main.getBlock().getName());
        }
        return st.getBlock().getName();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
