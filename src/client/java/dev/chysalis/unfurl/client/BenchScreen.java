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
        H = Math.min(height - 8, contentHeight(be.mode()) + 82 + KIND_EXTRA);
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
        int y = top + H - 28;
        addRenderableWidget(Button.builder(Component.translatable(shownFrame ? "unfurl.bench.frame_on" : "unfurl.bench.frame_off"),
                b -> send(BenchPayload.TOGGLE_FRAME, 0)).bounds(left + 8, y, 80, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("unfurl.bench.craft"),
                b -> send(BenchPayload.CRAFT, 0)).bounds(left + 92, y, 92, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("unfurl.bench.close"), b -> onClose())
                .bounds(left + 188, y, W - 196, 20).build());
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
        if (be.mode() != shownMode || be.showFrame() != shownFrame) rebuildWidgets();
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
        y += 4;
        for (String line : UiDraw.wrap(font, howto(), W - 16)) {
            if (y > top + H - 36) break;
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
