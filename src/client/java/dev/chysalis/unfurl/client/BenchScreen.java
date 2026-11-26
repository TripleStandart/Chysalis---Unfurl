package dev.chysalis.unfurl.client;

import dev.chysalis.unfurl.block.BenchFrame;
import dev.chysalis.unfurl.block.JoineryBenchBlock;
import dev.chysalis.unfurl.block.JoineryBenchBlockEntity;
import dev.chysalis.unfurl.design.PieceKind;
import dev.chysalis.unfurl.net.BenchPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Joinery Bench screen: choose what the frame builds, see what each cell holds, Craft.
 * Building itself happens in the world with the normal Chysalis tools.
 */
public class BenchScreen extends Screen {
    private static final int W = 270;
    private int H = 220;
    private final BlockPos pos;
    private PieceKind shownMode;
    private boolean shownFrame;
    private dev.chysalis.unfurl.design.Motion shownMotion;
    /** Height of the motion block (label + buttons) above the bottom buttons. */
    private static final int MOTION_H = 38;
    private int motionY;
    private int left, top;

    public BenchScreen(BlockPos pos) {
        super(Component.translatable("block.unfurl.joinery_bench"));
        this.pos = pos;
    }

    private JoineryBenchBlockEntity bench() {
        Level level = Minecraft.getInstance().level;
        return level != null && level.getBlockEntity(pos) instanceof JoineryBenchBlockEntity be ? be : null;
    }

    /** Kind buttons: four per row; the content moves down by the extra rows. */
    private static final int KIND_COLS = 4;
    private static final int KIND_EXTRA = ((PieceKind.values().length + KIND_COLS - 1) / KIND_COLS - 1) * 22;

    @Override
    protected void init() {
        JoineryBenchBlockEntity be = bench();
        if (be == null) {
            onClose();
            return;
        }
        shownMode = be.mode();
        shownFrame = be.showFrame();
        shownMotion = be.motion();
        H = Math.min(height - 8, contentHeight(be.mode()) + 82 + KIND_EXTRA + MOTION_H);
        left = (width - W) / 2;
        top = Math.max(4, (height - H) / 2);
        int bw = (W - 16 - 4 * (KIND_COLS - 1)) / KIND_COLS;
        PieceKind[] kinds = PieceKind.values();
        for (int n = 0; n < kinds.length; n++) {
            PieceKind k = kinds[n];
            Button b = Button.builder(Component.translatable("unfurl.kind." + k.id()), x -> send(BenchPayload.MODE, k.ordinal()))
                    .bounds(left + 8 + (n % KIND_COLS) * (bw + 4), top + 22 + (n / KIND_COLS) * 22, bw, 20).build();
            b.active = k != shownMode;
            addRenderableWidget(b);
        }
        motionButtons(shownMotion);
        int y = top + H - 28;
        addRenderableWidget(Button.builder(Component.translatable(shownFrame ? "unfurl.bench.frame_on" : "unfurl.bench.frame_off"),
                b -> send(BenchPayload.TOGGLE_FRAME, 0)).bounds(left + 8, y, 80, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("unfurl.bench.craft"),
                b -> send(BenchPayload.CRAFT, 0)).bounds(left + 92, y, 92, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("unfurl.bench.close"), b -> onClose())
                .bounds(left + 188, y, W - 196, 20).build());
    }

    private static Component onOff(String key, boolean on) {
        return Component.translatable(key, Component.translatable(on ? "unfurl.motion.on" : "unfurl.motion.off"));
    }

    /** Motion row: style, easing type (with arrows), ease in / out, duration. */
    private void motionButtons(dev.chysalis.unfurl.design.Motion m) {
        motionY = top + H - 28 - MOTION_H;
        int y = motionY + 12, x = left + 8;
        addRenderableWidget(Button.builder(Component.translatable(m.smooth() ? "unfurl.motion.smooth" : "unfurl.motion.frames"),
                b -> setMotion(new dev.chysalis.unfurl.design.Motion(!m.smooth(), m.easing(), m.easeIn(), m.easeOut(), m.durationMs())))
                .bounds(x, y, 48, 20).build());
        x += 50;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> setMotion(new dev.chysalis.unfurl.design.Motion(
                m.smooth(), dev.chysalis.unfurl.design.Easing.byOrdinal(m.easing().ordinal() - 1), m.easeIn(), m.easeOut(), m.durationMs())))
                .bounds(x, y, 12, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("unfurl.easing." + m.easing().id()), b -> setMotion(new dev.chysalis.unfurl.design.Motion(
                m.smooth(), dev.chysalis.unfurl.design.Easing.byOrdinal(m.easing().ordinal() + 1), m.easeIn(), m.easeOut(), m.durationMs())))
                .bounds(x + 12, y, 48, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> setMotion(new dev.chysalis.unfurl.design.Motion(
                m.smooth(), dev.chysalis.unfurl.design.Easing.byOrdinal(m.easing().ordinal() + 1), m.easeIn(), m.easeOut(), m.durationMs())))
                .bounds(x + 60, y, 12, 20).build());
        x += 74;
        addRenderableWidget(Button.builder(onOff("unfurl.motion.in", m.easeIn()), b -> setMotion(new dev.chysalis.unfurl.design.Motion(
                m.smooth(), m.easing(), !m.easeIn(), m.easeOut(), m.durationMs()))).bounds(x, y, 36, 20).build());
        x += 38;
        addRenderableWidget(Button.builder(onOff("unfurl.motion.out", m.easeOut()), b -> setMotion(new dev.chysalis.unfurl.design.Motion(
                m.smooth(), m.easing(), m.easeIn(), !m.easeOut(), m.durationMs()))).bounds(x, y, 36, 20).build());
        x += 38;
        int di = m.durationIndex();
        int next = (di + 1) % dev.chysalis.unfurl.design.Motion.DURATIONS.length;
        Component time = m.durationMs() == 0 ? Component.translatable("unfurl.motion.auto")
                : Component.literal(m.durationMs() >= 1000 ? (m.durationMs() / 1000.0) + "s" : m.durationMs() + "ms");
        addRenderableWidget(Button.builder(time, b -> setMotion(new dev.chysalis.unfurl.design.Motion(
                m.smooth(), m.easing(), m.easeIn(), m.easeOut(), dev.chysalis.unfurl.design.Motion.DURATIONS[next])))
                .bounds(x, y, left + W - 8 - x, 20).build());
    }

    private void setMotion(dev.chysalis.unfurl.design.Motion m) {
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
        if (be.mode() != shownMode || be.showFrame() != shownFrame || !be.motion().equals(shownMotion)) rebuildWidgets();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        JoineryBenchBlockEntity be = bench();
        if (be == null) return;
        UiDraw.fill(g, left, top, left + W, top + H, 0xD0101010);
        UiDraw.frame(g, left, top, W, H, 0xFF6B5030);
        super.extractRenderState(g, mouseX, mouseY, delta);
        UiDraw.text(g, font, getTitle().getString(), left + 8, top + 8, 0xFFFFC830);

        PieceKind kind = be.mode();
        int y = top + 48 + KIND_EXTRA;
        for (String line : UiDraw.wrap(font, frameSize(kind), W - 16)) {
            UiDraw.text(g, font, line, left + 8, y, 0xFFDDDDDD);
            y += 10;
        }
        y += 2;
        for (String line : UiDraw.wrap(font, Component.translatable("unfurl.hint." + kind.id()).getString(), W - 16)) {
            UiDraw.text(g, font, line, left + 8, y, 0xFFAAAAAA);
            y += 10;
        }
        y += 4;
        Level level = Minecraft.getInstance().level;
        BlockState st = level.getBlockState(pos);
        if (st.getBlock() instanceof JoineryBenchBlock) {
            Direction facing = st.getValue(JoineryBenchBlock.FACING);
            List<BenchFrame.Cell> cells = BenchFrame.cells(pos, facing, kind);
            for (BenchFrame.Cell c : cells) {
                FrameStatus s = FrameStatus.of(level, c.pos());
                Component what = switch (s) {
                    case EMPTY -> Component.translatable("unfurl.bench.cell_empty");
                    case USABLE -> Component.translatable("unfurl.bench.cell_ok", materialName(level, c.pos()));
                    case BLOCKED -> Component.translatable("unfurl.bench.cell_blocked", level.getBlockState(c.pos()).getBlock().getName());
                };
                String label = Component.translatable("unfurl.cell." + kind.id() + "." + c.index()).getString();
                UiDraw.fill(g, left + 8, y + 1, left + 14, y + 7, s.color | 0xFF000000);
                UiDraw.text(g, font, label + ": " + what.getString(), left + 18, y, 0xFFDDDDDD);
                y += 11;
            }
        }
        // motion: label and a plot of the easing curve (overshoot shows above / below the box)
        dev.chysalis.unfurl.design.Motion m = be.motion();
        UiDraw.text(g, font, Component.translatable("unfurl.motion.label").getString(), left + 8, motionY + 1, 0xFFDDDDDD);
        int px = left + W - 8 - 60, py = motionY - 3, pw = 60, ph = 13;
        UiDraw.frame(g, px, py, pw, ph, 0xFF404040);
        for (int i = 0; i < pw; i++) {
            double e = m.ease(i / (double) (pw - 1));
            int yy = py + ph - 1 - (int) Math.round(e * (ph - 1));
            UiDraw.fill(g, px + i, yy, px + i + 1, yy + 1, 0xFF60D0FF);
        }
        y += 4;
        for (String line : UiDraw.wrap(font, howto(), W - 16)) {
            if (y > motionY - 10) break;
            UiDraw.text(g, font, line, left + 8, y, 0xFF888888);
            y += 10;
        }
    }

    private static String howto() {
        return Component.translatable("unfurl.bench.howto").getString() + " " + Component.translatable("unfurl.bench.howto_anim").getString();
    }

    private static String frameSize(PieceKind kind) {
        return Component.translatable("unfurl.bench.frame_size", kind.width, kind.height, kind.depth).getString();
    }

    /** Height of the text between the mode buttons and the bottom buttons, to size the panel. */
    private int contentHeight(PieceKind kind) {
        int h = 10 * UiDraw.wrap(font, frameSize(kind), W - 16).size() + 2;
        h += 10 * UiDraw.wrap(font, Component.translatable("unfurl.hint." + kind.id()).getString(), W - 16).size() + 4;
        h += 11 * kind.cells() + 4;
        h += 10 * UiDraw.wrap(font, howto(), W - 16).size();
        return h + 6;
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
