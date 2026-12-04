package dev.chysalis.unfurl.client;

import dev.chysalis.unfurl.block.ChiseledButtonBlock;
import dev.chysalis.unfurl.block.ChiseledDoorBlock;
import dev.chysalis.unfurl.block.ChiseledFenceGateBlock;
import dev.chysalis.unfurl.block.ChiseledLeverBlock;
import dev.chysalis.unfurl.block.ChiseledPressurePlateBlock;
import dev.chysalis.unfurl.block.ChiseledTrapdoorBlock;
import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.design.Orient;
import dev.chysalis.voxel.VoxelGrid;
import dev.chysalis.voxel.Voxels;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import org.joml.Matrix4f;

import java.util.List;
import java.util.function.IntPredicate;

/**
 * Motion of still designs (no drawn animation) between their two looks, for every vanilla-style piece.
 * Each part is a rigid body: a rotation about a fixed hinge line and / or a slide. For doors, trapdoors and
 * fence gates the rotation ends exactly on the open voxels ({@link Orient#doorOpen},
 * {@link Orient#trapdoorOpen}, {@link dev.chysalis.unfurl.design.PieceLooks#gateOpen}): their remaps are
 * quarter turns about the board's mid-thickness at the hinge edge, so the hinge stays put the whole way
 * (no slide). Buttons and plates slide one voxel, levers turn about their base; those end on their second
 * look within a voxel and the still mesh takes over when the motion ends.
 *
 * <p>Space: "local" = the closed look before the facing / wall transform; {@link Rig#toBlock} maps local
 * block units to the block. Pivots and slides are in local block units.
 */
final class StillMotion {
    private StillMotion() {}

    /** One rigid part: voxels of the local grid where mask is true; axis 0 = x, 1 = y, -1 = no turn. */
    record Part(IntPredicate mask, float px, float py, float pz, int axis, float degrees, float sx, float sy, float sz) {
        static Part turn(IntPredicate mask, float px, float py, float pz, int axis, float degrees) {
            return new Part(mask, px, py, pz, axis, degrees, 0, 0, 0);
        }

        /** A part turning about a hinge (voxel units -> block units). */
        static Part of(IntPredicate mask, dev.chysalis.unfurl.design.Hinge h) {
            return turn(mask, (float) h.px() / 16f, (float) h.py() / 16f, (float) h.pz() / 16f, h.axis(), (float) h.degrees());
        }

        static Part slide(float sx, float sy, float sz) {
            return new Part(null, 0, 0, 0, -1, 0, sx, sy, sz);
        }

        /** Local -> local transform at fraction t (may be outside 0..1 for overshooting easings). */
        Matrix4f at(float t) {
            Matrix4f m = new Matrix4f().translation(sx * t, sy * t, sz * t);
            if (axis >= 0) {
                float rad = (float) Math.toRadians(degrees * t);
                m.translate(px, py, pz);
                m.mul(axis == 0 ? new Matrix4f().rotationX(rad) : new Matrix4f().rotationY(rad));
                m.translate(-px, -py, -pz);
            }
            return m;
        }
    }

    record Rig(VoxelGrid<BlockState> local, Matrix4f toBlock, List<Part> parts) {
        /** The voxels of one part (whole grid when the part has no mask). */
        VoxelGrid<BlockState> partGrid(Part p) {
            if (p.mask() == null) return local;
            byte[] raw = local.raw().clone();
            for (int i = 0; i < raw.length; i++) if (raw[i] != 0 && !p.mask().test(i)) raw[i] = 0;
            return VoxelGrid.of(local.palette(), raw);
        }
    }

    /** Facing: quarter turns about the vertical centre line (Orient.toWorld). */
    static Matrix4f turns(int front) {
        return new Matrix4f().translation(0.5f, 0, 0.5f)
                .rotateY((float) Math.toRadians(90.0 * Orient.turns(front)))
                .translate(-0.5f, 0, -0.5f);
    }

    /** Buttons and levers: canonical (wall at z = 0) onto the floor / ceiling, then the facing. */
    static Matrix4f attached(BlockState st) {
        AttachFace face = st.getValue(ChiseledButtonBlock.FACE);
        var facing = st.getValue(ChiseledButtonBlock.FACING);
        if (face == AttachFace.FLOOR) {
            // PieceLooks.onFloor: (x, y, z) -> (x, z, 1 - y)
            return turns(facing.getOpposite().get2DDataValue()).translate(0, 0, 1).rotateX((float) Math.toRadians(-90));
        }
        if (face == AttachFace.CEILING) {
            // PieceLooks.onCeiling: (x, y, z) -> (x, 1 - z, y)
            return turns(facing.getOpposite().get2DDataValue()).translate(0, 1, 0).rotateX((float) Math.toRadians(90));
        }
        return turns(facing.get2DDataValue());
    }

    /** Null for pieces without a second look (beds, ladders) or animated designs. */
    static Rig of(Design d, BlockState closed) {
        if (d.animated()) return null;
        var block = closed.getBlock();
        if (block instanceof ChiseledDoorBlock) {
            boolean upper = closed.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER;
            boolean right = closed.getValue(DoorBlock.HINGE) == DoorHingeSide.RIGHT;
            VoxelGrid<BlockState> c = d.cell(0, upper ? 1 : 0, 0);
            VoxelGrid<BlockState> local = VoxelGrid.of(c.palette(), Orient.doorClosed(ChiseledDoorBlock.canonical(d, c), right));
            // doorOpen (x' = z - zmin, z' = 15 - x) = a quarter turn about the leaf's mid-thickness at the hinge
            var h = dev.chysalis.unfurl.design.Hinge.door(ChiseledDoorBlock.backZ(d));
            Part p = Part.of(null, right ? h.mirrorX() : h);
            return new Rig(local, turns(ChiseledDoorBlock.front(closed)), List.of(p));
        }
        if (block instanceof ChiseledTrapdoorBlock) {
            boolean top = closed.getValue(TrapDoorBlock.HALF) == Half.TOP;
            VoxelGrid<BlockState> c = d.cell(0, 0, 0);
            VoxelGrid<BlockState> local = VoxelGrid.of(c.palette(), Orient.trapdoorClosed(c.raw(), top));
            // trapdoorOpen (y' = z, z' = ymax - y) = a quarter turn about the board's mid-thickness at the far edge
            var h = dev.chysalis.unfurl.design.Hinge.trapdoor(ChiseledTrapdoorBlock.topY(c));
            Part p = Part.of(null, top ? h.flipY() : h);
            return new Rig(local, turns(ChiseledTrapdoorBlock.front(closed)), List.of(p));
        }
        if (block instanceof ChiseledFenceGateBlock) {
            VoxelGrid<BlockState> c = d.cell(0, 0, 0);
            // gateOpen: left half x' = z - z0, z' = 7 - x; right half x' = 15 - z + z0, z' = x - 8
            int z0 = Math.max(0, Orient.extent(c.raw(), Voxels.AXIS_Z)[0]);
            Part left = Part.of(i -> Voxels.x(i) < 8, dev.chysalis.unfurl.design.Hinge.gateLeft(z0));
            Part right = Part.of(i -> Voxels.x(i) >= 8, dev.chysalis.unfurl.design.Hinge.gateRight(z0));
            return new Rig(c, turns(closed.getValue(FenceGateBlock.FACING).getOpposite().get2DDataValue()), List.of(left, right));
        }
        if (block instanceof ChiseledButtonBlock) {
            VoxelGrid<BlockState> c = d.cell(0, 0, 0);
            return new Rig(c, attached(closed), List.of(Part.slide(0, 0, -1 / 16f))); // pressed into the wall
        }
        if (block instanceof ChiseledLeverBlock) {
            VoxelGrid<BlockState> c = d.cell(0, 0, 0);
            // pulled = flipped top to bottom; as a motion: the arm turns about the base line at the wall so its
            // centroid ends mirrored (exact for straight arms, the still mesh takes over at the end)
            int[] ez = Orient.extent(c.raw(), Voxels.AXIS_Z);
            float zb = Math.max(0, ez[0]);
            double sy = 0, sz = 0;
            int n = 0;
            byte[] raw = c.raw();
            for (int i = 0; i < raw.length; i++) {
                if (raw[i] == 0) continue;
                sy += Voxels.y(i) + 0.5;
                sz += Voxels.z(i) + 0.5;
                n++;
            }
            double phi = n == 0 ? 0 : Math.atan2(sy / n - 8, Math.max(0.5, sz / n - zb));
            return new Rig(c, attached(closed), List.of(Part.turn(null, 0, 0.5f, zb / 16f, 0, (float) Math.toDegrees(2 * phi))));
        }
        if (block instanceof ChiseledPressurePlateBlock) {
            return new Rig(d.cell(0, 0, 0), new Matrix4f(), List.of(Part.slide(0, -1 / 16f, 0))); // stepped on
        }
        return null;
    }
}
