package dev.chysalis.unfurl.client;

import dev.chysalis.unfurl.block.BenchControls;
import dev.chysalis.unfurl.block.JoineryBenchBlock;
import dev.chysalis.unfurl.block.JoineryBenchBlockEntity;
import dev.chysalis.unfurl.net.BenchPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * Dragging a slider knob on the Joinery Bench. Right-click on a slider grabs its knob at the clicked
 * spot; while the use button stays down the view is locked and mouse movement moves the knob (up / down
 * for the front sliders, left / right for the scrubber). Releasing the button gives the camera back.
 * Each new value goes to the server once (it moves the frames); the knob shows the dragged value at once.
 */
public final class BenchDrag {
    /** Knob travel in model pixels per degree the mouse would have turned the view. */
    private static final double PX_PER_DEGREE = 0.35;
    private static final double MAX_DIST = 8.0;

    private static BlockPos pos;
    private static BenchControls.Control control;
    private static double startPx, moved;
    private static int baseState, between, value, sent;

    private BenchDrag() {}

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> tick());
    }

    public static boolean active() {
        return pos != null;
    }

    /** Called by the bench block on the client for a click on a slider. */
    public static void grab(BlockPos p, BenchControls.Hit hit) {
        if (pos != null) return; // the held button repeats the click every few ticks: keep the drag
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getBlockEntity(p) instanceof JoineryBenchBlockEntity be)) return;
        control = hit.control();
        moved = 0;
        switch (control) {
            case STATES, BETWEEN -> startPx = hit.v();
            case SCRUB -> {
                startPx = hit.u();
                between = be.between();
                // on the last state the scrubber shows the way there from the state before
                baseState = Math.max(0, Math.min(be.currentState(), be.states() - 2));
            }
            default -> {
                return;
            }
        }
        pos = p.immutable();
        value = valueAt(startPx);
        sent = Integer.MIN_VALUE;
        send();
    }

    /** Mouse movement while dragging (the view turn it would have been). */
    public static void mouse(double yRot, double xRot) {
        double deg = control == BenchControls.Control.SCRUB ? yRot * 0.15 : -xRot * 0.15;
        moved += deg * PX_PER_DEGREE;
    }

    private static void tick() {
        if (pos == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.screen != null || !mc.options.keyUse.isDown()
                || !(mc.level.getBlockState(pos).getBlock() instanceof JoineryBenchBlock)
                || mc.player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) > MAX_DIST * MAX_DIST) {
            pos = null;
            return;
        }
        value = valueAt(startPx + moved);
        send();
    }

    private static int valueAt(double px) {
        return switch (control) {
            case STATES -> BenchControls.statesFrom(px);
            case BETWEEN -> BenchControls.betweenFrom(px);
            case SCRUB -> BenchControls.scrubFrom(px, between);
            default -> 0;
        };
    }

    private static void send() {
        if (value == sent) return;
        sent = value;
        switch (control) {
            case STATES -> ClientPlayNetworking.send(new BenchPayload(pos, BenchPayload.SET_STATES, value));
            case BETWEEN -> ClientPlayNetworking.send(new BenchPayload(pos, BenchPayload.SET_BETWEEN, value));
            case SCRUB -> ClientPlayNetworking.send(new BenchPayload(pos, BenchPayload.SCRUB, baseState * (between + 1) + value));
            default -> {}
        }
    }

    /** The value the knob of control c on the bench at p should show while it is dragged, or null. */
    public static Integer dragged(BlockPos p, BenchControls.Control c) {
        return pos != null && pos.equals(p) && control == c ? value : null;
    }
}
