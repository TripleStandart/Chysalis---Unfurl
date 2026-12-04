package dev.chysalis.unfurl.design;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Generates in-between frames from two key frames (volumes of material ids, 0 = empty).
 *
 * <p>Parts are connected voxels of one material. Each part of A is matched with a part of B of the same
 * material and similar size, looking for the rigid move that turns it into the B part (one of the 24 cube
 * rotations about a pivot, plus a slide). Matched parts move by that fraction of the move (rotation about
 * the pivot, so a hinged leaf swings instead of melting). Parts without a good match, and new parts,
 * blend through signed distance fields (they shrink / grow). Pure Java: no Minecraft classes.
 */
public final class Tween {
    /** Minimum overlap (intersection over union) for a rigid match. */
    static final double MATCH = 0.6;
    /** Distance assumed for a material missing from one key frame (how fast it fades). */
    static final double FAR = 12;
    /** How much worse a leader's move may fit a detail and still be preferred over its own best move. */
    static final double FOLLOW = 0.15;

    private Tween() {}

    public record Volume(int w, int h, int d, int[] v) {
        public int idx(int x, int y, int z) { return x + w * (y + h * z); }
        boolean inside(int x, int y, int z) { return x >= 0 && y >= 0 && z >= 0 && x < w && y < h && z < d; }
    }

    record Part(int material, int[] cells, double cx, double cy, double cz) {}

    record Move(double[] r, double[] t, double score) {}

    /** n in-between frames from a to b (exclusive of both). */
    public static List<int[]> between(Volume a, Volume b, int n) {
        return between(a, b, n, false);
    }

    /** As {@link #between(Volume, Volume, int)}; splitCells: see {@link #plan(Volume, Volume, boolean)}. */
    public static List<int[]> between(Volume a, Volume b, int n, boolean splitCells) {
        List<int[]> out = new ArrayList<>();
        if (n <= 0) return out;
        Plan plan = plan(a, b, splitCells);
        for (int k = 1; k <= n; k++) out.add(plan.frame(k / (double) (n + 1), true));
        return out;
    }

    /**
     * A cluster of bits that keeps its shape from A to B: its voxels in A (indices into A's volume) and its
     * move. At fraction f a point x of the part is at {@code R(axis, angle * f) (x - pivot) + pivot + f * slide}
     * (voxel units, voxel centres at +0.5), which is A at f = 0 and exactly B at f = 1.
     */
    public record Rigid(int material, int[] cells, double[] pivot, double[] axis, double angle, double[] slide) {
        /** Row-major 3x3 rotation at fraction f. */
        public double[] rotation(double f) {
            return angle > 1e-6 ? Tween.rotation(axis, angle * f) : new double[]{1, 0, 0, 0, 1, 0, 0, 0, 1};
        }
    }

    /** Everything needed to make any in-between pose from A to B. */
    public static final class Plan {
        final Volume a;
        final List<Part> rigidA;
        final List<Move> moves;
        final List<Integer> mats;
        final List<double[]> sdA, sdB, order;
        final List<Rigid> rigid;

        Plan(Volume a, List<Part> rigidA, List<Move> moves, List<Integer> mats, List<double[]> sdA, List<double[]> sdB,
             List<double[]> order) {
            this.a = a;
            this.rigidA = rigidA;
            this.moves = moves;
            this.mats = mats;
            this.sdA = sdA;
            this.sdB = sdB;
            this.order = order;
            List<Rigid> r = new ArrayList<>();
            for (int i = 0; i < rigidA.size(); i++) r.add(rigidOf(rigidA.get(i), moves.get(i)));
            this.rigid = List.copyOf(r);
        }

        /** The parts that move as one piece (renderers draw these with continuous transforms). */
        public List<Rigid> rigid() {
            return rigid;
        }

        /** True if every bit belongs to a rigid part (nothing morphs). */
        public boolean fullyRigid() {
            return mats.isEmpty();
        }

        /** Pose at fraction f (0 = A, 1 = B); withRigid false leaves the rigid parts out (only what morphs). */
        public int[] frame(double f, boolean withRigid) {
            int size = a.v().length;
            int[] frame = new int[size];
            for (int mi = 0; mi < mats.size(); mi++) {
                int m = mats.get(mi);
                double[] key = order.get(mi);
                if (key != null) {
                    boolean grows = sdB.get(mi)[0] == 1;
                    for (int i = 0; i < size; i++) {
                        if (Double.isNaN(key[i]) || frame[i] != 0) continue;
                        if (grows ? key[i] < f : key[i] < 1 - f) frame[i] = m;
                    }
                    continue;
                }
                double[] da = sdA.get(mi), db = sdB.get(mi);
                for (int i = 0; i < size; i++) {
                    if ((1 - f) * da[i] + f * db[i] <= 0 && frame[i] == 0) frame[i] = m;
                }
            }
            if (withRigid) for (int r = 0; r < rigidA.size(); r++) place(a, rigidA.get(r), moves.get(r), f, frame);
            return frame;
        }
    }

    /** Matches the parts of A and B and prepares the blend of the rest. */
    public static Plan plan(Volume a, Volume b) {
        return plan(a, b, false);
    }

    /**
     * splitCells: parts end at block borders (every 16 voxels), for pieces whose blocks move apart
     * (the halves of a sliding window are separate bodies even when they touch and share a material).
     */
    public static Plan plan(Volume a, Volume b, boolean splitCells) {
        List<Part> pa = parts(a, splitCells), pb = parts(b, splitCells);
        boolean[] usedB = new boolean[pb.size()];
        List<Part> rigidA = new ArrayList<>();
        List<Move> moves = new ArrayList<>();
        boolean[] matchedA = new boolean[pa.size()];
        // largest parts first
        Integer[] bySize = new Integer[pa.size()];
        for (int i = 0; i < bySize.length; i++) bySize[i] = i;
        Arrays.sort(bySize, (x, y) -> pa.get(y).cells().length - pa.get(x).cells().length);
        // first what stays where it is: a still part is not explained by some other move that happens to fit
        // (symmetric designs), and a moving part can't take its place
        int size = a.v().length;
        boolean[] claimed = new boolean[size];
        double[] still = {1, 0, 0, 0, 1, 0, 0, 0, 1}, zero = {0, 0, 0};
        for (int ia : bySize) {
            Part p = pa.get(ia);
            int hits = 0;
            for (int c : p.cells()) if (b.v()[c] == p.material()) hits++;
            if (hits < p.cells().length * CONTAIN) continue;
            matchedA[ia] = true;
            rigidA.add(p);
            moves.add(new Move(still, zero, hits / (double) p.cells().length));
            for (int c : p.cells()) if (b.v()[c] == p.material()) claimed[c] = true;
        }
        int[] partOf = new int[size];
        java.util.Arrays.fill(partOf, -1);
        for (int j = 0; j < pb.size(); j++) for (int c : pb.get(j).cells()) partOf[c] = j;
        for (int c = 0; c < size; c++) if (claimed[c] && partOf[c] >= 0) usedB[partOf[c]] = true;
        for (int ia : bySize) {
            if (matchedA[ia]) continue;
            Part p = pa.get(ia);
            Move best = null;
            int bestJ = -1;
            for (int j = 0; j < pb.size(); j++) {
                if (usedB[j]) continue;
                Part q = pb.get(j);
                if (q.material() != p.material()) continue;
                double ratio = q.cells().length / (double) p.cells().length;
                if (ratio < 0.7 || ratio > 1.43) continue;
                Move m = bestMove(a, p, b, q);
                // a detail on a part that already moves (a handle on a leaf) follows that part's move when
                // it fits about as well: one rigid body instead of pieces turning their own ways
                for (Move lead : moves) {
                    double[] r = lead.r(), lt = lead.t();
                    double rx = r[0] * p.cx() + r[1] * p.cy() + r[2] * p.cz();
                    double ry = r[3] * p.cx() + r[4] * p.cy() + r[5] * p.cz();
                    double rz = r[6] * p.cx() + r[7] * p.cy() + r[8] * p.cz();
                    // the leader's move must bring the detail (nearly) to its place in B ...
                    double dx = rx + lt[0] - q.cx(), dy = ry + lt[1] - q.cy(), dz = rz + lt[2] - q.cz();
                    if (dx * dx + dy * dy + dz * dz > 1.5 * 1.5) continue;
                    // ... and with the leader's turn (centred on the detail) the shapes must agree
                    double[] t = {q.cx() - rx, q.cy() - ry, q.cz() - rz};
                    double sc = score(a, p, b, q, r, t);
                    if (sc >= MATCH && (m == null || sc >= m.score() - FOLLOW)) {
                        m = new Move(r, t, sc);
                        break;
                    }
                }
                if (m != null && (best == null || m.score() > best.score())) {
                    best = m;
                    bestJ = j;
                }
            }
            if (best != null && best.score() >= MATCH) {
                usedB[bestJ] = true;
                for (int c : pb.get(bestJ).cells()) claimed[c] = true;
                matchedA[ia] = true;
                rigidA.add(p);
                moves.add(best);
            }
        }
        // containment: a part of A may be a piece of a bigger part of B (parts that meet in B merge, e.g. a
        // sash sliding against the other one): place it by aligning bounding box corners, claim what it covers
        for (int ia : bySize) {
            if (matchedA[ia]) continue;
            Part p = pa.get(ia);
            Move m = containedMove(a, p, b, pb, usedB, claimed);
            if (m == null) continue;
            matchedA[ia] = true;
            rigidA.add(p);
            moves.add(m);
            for (int c : p.cells()) {
                int t = mapped(a, b, c, m.r(), m.t());
                if (t >= 0) claimed[t] = true;
            }
        }
        // residual voxels per material: blended
        int[] resA = new int[size], resB = new int[size];
        for (int i = 0; i < pa.size(); i++) if (!matchedA[i]) for (int c : pa.get(i).cells()) resA[c] = pa.get(i).material();
        for (int j = 0; j < pb.size(); j++) if (!usedB[j]) for (int c : pb.get(j).cells()) if (!claimed[c]) resB[c] = pb.get(j).material();
        int maxMat = 0;
        for (int m : a.v()) maxMat = Math.max(maxMat, m);
        for (int m : b.v()) maxMat = Math.max(maxMat, m);
        List<Integer> mats = new ArrayList<>();
        boolean[] seen = new boolean[maxMat + 1];
        for (int i = 0; i < size; i++) {
            if (resA[i] > 0 && !seen[resA[i]]) { seen[resA[i]] = true; mats.add(resA[i]); }
            if (resB[i] > 0 && !seen[resB[i]]) { seen[resB[i]] = true; mats.add(resB[i]); }
        }
        // shared materials blend through signed distances; a material only in B grows out of what is
        // already there (nearest first), one only in A shrinks away the same way
        List<double[]> sdA = new ArrayList<>(), sdB = new ArrayList<>();
        List<double[]> order = new ArrayList<>();
        boolean[] occA = new boolean[size], occB = new boolean[size];
        for (int i = 0; i < size; i++) { occA[i] = a.v()[i] != 0; occB[i] = b.v()[i] != 0; }
        double[] toA = null, toB = null;
        for (int m : mats) {
            boolean inA = false, inB = false;
            for (int i = 0; i < size; i++) { if (resA[i] == m) inA = true; if (resB[i] == m) inB = true; }
            if (inA && inB) {
                sdA.add(signedDistance(a, resA, m));
                sdB.add(signedDistance(b, resB, m));
                order.add(null);
                continue;
            }
            int[] res = inB ? resB : resA;
            double[] dist;
            if (inB) dist = toA != null ? toA : (toA = edtOrCentre(a, occA, res, m));
            else dist = toB != null ? toB : (toB = edtOrCentre(b, occB, res, m));
            double max = 0;
            for (int i = 0; i < size; i++) if (res[i] == m) max = Math.max(max, dist[i]);
            double[] key = new double[size];
            Arrays.fill(key, Double.NaN);
            for (int i = 0; i < size; i++) if (res[i] == m) key[i] = max <= 0 ? 0 : dist[i] / max;
            sdA.add(null);
            sdB.add(inB ? new double[]{1} : new double[]{0});
            order.add(key);
        }
        return new Plan(a, rigidA, moves, mats, sdA, sdB, order);
    }

    /** Distance to the occupied voxels of the other key frame, or (if it is empty) to the part's centre. */
    private static double[] edtOrCentre(Volume vol, boolean[] occ, int[] res, int m) {
        boolean any = false;
        for (boolean o : occ) if (o) { any = true; break; }
        double[] out = new double[occ.length];
        if (any) {
            double[] sq = edt(vol, occ, true);
            for (int i = 0; i < out.length; i++) out[i] = Math.sqrt(sq[i]);
            return out;
        }
        double cx = 0, cy = 0, cz = 0;
        int n = 0;
        for (int i = 0; i < res.length; i++) {
            if (res[i] != m) continue;
            cx += i % vol.w(); cy += (i / vol.w()) % vol.h(); cz += i / (vol.w() * vol.h());
            n++;
        }
        cx /= Math.max(1, n); cy /= Math.max(1, n); cz /= Math.max(1, n);
        for (int i = 0; i < out.length; i++) {
            double dx = i % vol.w() - cx, dy = (i / vol.w()) % vol.h() - cy, dz = i / (vol.w() * vol.h()) - cz;
            out[i] = Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        return out;
    }

    /** Minimum share of a part that must land on unclaimed bits of its material for a containment match. */
    static final double CONTAIN = 0.9;

    /** Index in b where voxel c of a goes under (r, t), or -1 outside. */
    static int mapped(Volume a, Volume b, int c, double[] r, double[] t) {
        double x = c % a.w() + 0.5, y = (c / a.w()) % a.h() + 0.5, z = c / (a.w() * a.h()) + 0.5;
        int nx = (int) Math.floor(r[0] * x + r[1] * y + r[2] * z + t[0]);
        int ny = (int) Math.floor(r[3] * x + r[4] * y + r[5] * z + t[1]);
        int nz = (int) Math.floor(r[6] * x + r[7] * y + r[8] * z + t[2]);
        return b.inside(nx, ny, nz) ? b.idx(nx, ny, nz) : -1;
    }

    /**
     * Best move putting part p (nearly) entirely onto unclaimed voxels of one B part of its material, with
     * the moved bounding box sharing a corner with that part's box. Ties: the smaller turn, then the
     * shorter slide. Null if nothing covers at least {@link #CONTAIN} of p.
     */
    static Move containedMove(Volume a, Part p, Volume b, List<Part> pb, boolean[] usedB, boolean[] claimed) {
        int[] box = bbox(a, p.cells());
        Move best = null;
        double bestLen = Double.MAX_VALUE;
        for (int j = 0; j < pb.size(); j++) {
            Part q = pb.get(j);
            if (q.material() != p.material() || q.cells().length < p.cells().length * 0.9) continue; // claimed voxels decide
            int[] qb = bbox(b, q.cells());
            java.util.Set<Integer> qs = new java.util.HashSet<>();
            for (int c : q.cells()) if (!claimed[c]) qs.add(c);
            if (qs.size() < p.cells().length * CONTAIN) continue;
            for (double[] r : ROTATIONS) {
                // rotated box of p (voxel-centre coordinates of its extreme voxels)
                double[] lo = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE}, hi = {-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
                for (int cx = 0; cx < 2; cx++) for (int cy = 0; cy < 2; cy++) for (int cz = 0; cz < 2; cz++) {
                    double x = (cx == 0 ? box[0] : box[3]) + 0.5, y = (cy == 0 ? box[1] : box[4]) + 0.5, z = (cz == 0 ? box[2] : box[5]) + 0.5;
                    double[] v = {r[0] * x + r[1] * y + r[2] * z, r[3] * x + r[4] * y + r[5] * z, r[6] * x + r[7] * y + r[8] * z};
                    for (int k = 0; k < 3; k++) { lo[k] = Math.min(lo[k], v[k]); hi[k] = Math.max(hi[k], v[k]); }
                }
                for (int corner = 0; corner < 8; corner++) {
                    double[] t = new double[3];
                    for (int k = 0; k < 3; k++) {
                        boolean high = ((corner >> k) & 1) != 0;
                        t[k] = high ? (qb[3 + k] + 0.5) - hi[k] : (qb[k] + 0.5) - lo[k];
                    }
                    int hits = 0;
                    java.util.Set<Integer> seen = new java.util.HashSet<>();
                    for (int c : p.cells()) {
                        int m = mapped(a, b, c, r, t);
                        if (m >= 0 && qs.contains(m) && seen.add(m)) hits++;
                    }
                    double score = hits / (double) p.cells().length;
                    if (score < CONTAIN) continue;
                    double len = Math.sqrt(t[0] * t[0] + t[1] * t[1] + t[2] * t[2]) + (trace(r) < 2.999 ? 1000 : 0);
                    if (best == null || score > best.score() + 1e-9 || (Math.abs(score - best.score()) < 1e-9 && len < bestLen)) {
                        best = new Move(r, t, score);
                        bestLen = len;
                    }
                }
            }
        }
        return best;
    }

    /** {x0, y0, z0, x1, y1, z1} of voxel indices. */
    static int[] bbox(Volume v, int[] cells) {
        int[] o = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (int c : cells) {
            int x = c % v.w(), y = (c / v.w()) % v.h(), z = c / (v.w() * v.h());
            o[0] = Math.min(o[0], x); o[1] = Math.min(o[1], y); o[2] = Math.min(o[2], z);
            o[3] = Math.max(o[3], x); o[4] = Math.max(o[4], y); o[5] = Math.max(o[5], z);
        }
        return o;
    }

    // ------------------------------------------------------------------ parts

    static List<Part> parts(Volume vol) {
        return parts(vol, false);
    }

    static List<Part> parts(Volume vol, boolean splitCells) {
        int[] v = vol.v();
        boolean[] seen = new boolean[v.length];
        List<Part> out = new ArrayList<>();
        int[] stack = new int[v.length];
        for (int s = 0; s < v.length; s++) {
            if (v[s] == 0 || seen[s]) continue;
            int m = v[s];
            int top = 0, count = 0;
            int[] cells = new int[16];
            stack[top++] = s;
            seen[s] = true;
            double sx = 0, sy = 0, sz = 0;
            while (top > 0) {
                int c = stack[--top];
                if (count == cells.length) cells = Arrays.copyOf(cells, count * 2);
                cells[count++] = c;
                int x = c % vol.w(), y = (c / vol.w()) % vol.h(), z = c / (vol.w() * vol.h());
                sx += x;
                sy += y;
                sz += z;
                int[][] nb = {{x + 1, y, z}, {x - 1, y, z}, {x, y + 1, z}, {x, y - 1, z}, {x, y, z + 1}, {x, y, z - 1}};
                for (int[] p : nb) {
                    if (!vol.inside(p[0], p[1], p[2])) continue;
                    if (splitCells && ((p[0] >> 4) != (x >> 4) || (p[1] >> 4) != (y >> 4) || (p[2] >> 4) != (z >> 4))) continue;
                    int i = vol.idx(p[0], p[1], p[2]);
                    if (!seen[i] && v[i] == m) {
                        seen[i] = true;
                        stack[top++] = i;
                    }
                }
            }
            cells = Arrays.copyOf(cells, count);
            out.add(new Part(m, cells, sx / count + 0.5, sy / count + 0.5, sz / count + 0.5));
        }
        return out;
    }

    // ------------------------------------------------------------------ rigid moves

    /** The 24 rotation matrices of the cube (row-major 3x3). */
    static final List<double[]> ROTATIONS = rotations();

    private static List<double[]> rotations() {
        List<double[]> out = new ArrayList<>();
        int[][] perms = {{0, 1, 2}, {0, 2, 1}, {1, 0, 2}, {1, 2, 0}, {2, 0, 1}, {2, 1, 0}};
        for (int[] p : perms) {
            for (int s = 0; s < 8; s++) {
                double[] r = new double[9];
                for (int row = 0; row < 3; row++) r[row * 3 + p[row]] = ((s >> row) & 1) == 0 ? 1 : -1;
                if (Math.abs(det(r) - 1) < 1e-9) out.add(r);
            }
        }
        // identity first so ties keep parts still
        out.sort((x, y) -> Double.compare(trace(y), trace(x)));
        return out;
    }

    static double det(double[] r) {
        return r[0] * (r[4] * r[8] - r[5] * r[7]) - r[1] * (r[3] * r[8] - r[5] * r[6]) + r[2] * (r[3] * r[7] - r[4] * r[6]);
    }

    static double trace(double[] r) {
        return r[0] + r[4] + r[8];
    }

    /** Overlap (IoU) of part p moved by (r, t) with part q. */
    static double score(Volume a, Part p, Volume b, Part q, double[] r, double[] t) {
        java.util.Set<Integer> target = new java.util.HashSet<>();
        for (int c : q.cells()) target.add(c);
        int hits = 0;
        java.util.Set<Integer> moved = new java.util.HashSet<>();
        for (int c : p.cells()) {
            double x = c % a.w() + 0.5, y = (c / a.w()) % a.h() + 0.5, z = c / (a.w() * a.h()) + 0.5;
            int nx = (int) Math.floor(r[0] * x + r[1] * y + r[2] * z + t[0]);
            int ny = (int) Math.floor(r[3] * x + r[4] * y + r[5] * z + t[1]);
            int nz = (int) Math.floor(r[6] * x + r[7] * y + r[8] * z + t[2]);
            if (!b.inside(nx, ny, nz)) continue;
            int i = b.idx(nx, ny, nz);
            if (moved.add(i) && target.contains(i)) hits++;
        }
        double union = p.cells().length + q.cells().length - hits;
        return union <= 0 ? 0 : hits / union;
    }

    static Move bestMove(Volume a, Part p, Volume b, Part q) {
        java.util.Set<Integer> target = new java.util.HashSet<>();
        for (int c : q.cells()) target.add(c);
        List<Move> all = new ArrayList<>();
        Move best = null;
        for (double[] r : ROTATIONS) {
            double tx = q.cx() - (r[0] * p.cx() + r[1] * p.cy() + r[2] * p.cz());
            double ty = q.cy() - (r[3] * p.cx() + r[4] * p.cy() + r[5] * p.cz());
            double tz = q.cz() - (r[6] * p.cx() + r[7] * p.cy() + r[8] * p.cz());
            int hits = 0;
            java.util.Set<Integer> moved = new java.util.HashSet<>();
            for (int c : p.cells()) {
                double x = c % a.w() + 0.5, y = (c / a.w()) % a.h() + 0.5, z = c / (a.w() * a.h()) + 0.5;
                int nx = (int) Math.floor(r[0] * x + r[1] * y + r[2] * z + tx);
                int ny = (int) Math.floor(r[3] * x + r[4] * y + r[5] * z + ty);
                int nz = (int) Math.floor(r[6] * x + r[7] * y + r[8] * z + tz);
                if (!b.inside(nx, ny, nz)) continue;
                int i = b.idx(nx, ny, nz);
                if (moved.add(i) && target.contains(i)) hits++;
            }
            double union = p.cells().length + q.cells().length - hits;
            double score = union <= 0 ? 0 : hits / union;
            Move m = new Move(r, new double[]{tx, ty, tz}, score);
            all.add(m);
            if (best == null || score > best.score() + 1e-9) best = m;
        }
        // symmetric parts fit several ways: prefer the move under which the rest of the design lands on
        // matching bits too (a leaf turns so its handle ends up where B has it), then the one whose
        // half-way pose stays inside the piece most (ties keep the smaller turn)
        if (best != null && best.score() > 0) {
            Move pick = best;
            long bestKey = Long.MIN_VALUE;
            java.util.Set<Integer> own = new java.util.HashSet<>();
            for (int c : p.cells()) own.add(c);
            for (Move m : all) {
                if (m.score() < best.score() - 1e-9) continue;
                int follow = follow(a, b, own, m);
                int[] tmp = new int[a.v().length];
                place(a, p, m, 0.5, tmp);
                int n = 0;
                for (int c : tmp) if (c != 0) n++;
                n = Math.min(n, p.cells().length); // only clipping counts against a move
                long key = ((long) follow << 32) | n;
                if (key > bestKey) {
                    bestKey = key;
                    pick = m;
                }
            }
            best = pick;
        }
        return best;
    }

    /** The continuous form of a part's move (pivot, axis, angle, slide; see {@link Rigid}). */
    static Rigid rigidOf(Part p, Move m) {
        double[] r = m.r(), t = m.t();
        double angle = Math.acos(Math.max(-1, Math.min(1, (trace(r) - 1) / 2)));
        double[] axis = axisOf(r, angle);
        double[] centre = {p.cx(), p.cy(), p.cz()};
        double[] pivot = centre, slide = t;
        if (angle > 1e-6) {
            double[] mI = {1 - r[0], -r[1], -r[2], -r[3], 1 - r[4], -r[5], -r[6], -r[7], 1 - r[8]};
            double eps = 1e-3;
            double[] ata = new double[9], atb = new double[3];
            for (int i = 0; i < 3; i++) {
                for (int j = 0; j < 3; j++) {
                    double s = 0;
                    for (int k = 0; k < 3; k++) s += mI[k * 3 + i] * mI[k * 3 + j];
                    ata[i * 3 + j] = s + (i == j ? eps : 0);
                }
                double s = 0;
                for (int k = 0; k < 3; k++) s += mI[k * 3 + i] * t[k];
                atb[i] = s + eps * centre[i];
            }
            pivot = solve(ata, atb);
            double along = t[0] * axis[0] + t[1] * axis[1] + t[2] * axis[2];
            slide = new double[]{axis[0] * along, axis[1] * along, axis[2] * along};
        } else {
            angle = 0;
        }
        return new Rigid(p.material(), p.cells(), pivot, axis, angle, slide);
    }

    /**
     * Bits of A outside the part that a move takes onto the same material in B. Bits that stay where they
     * are (same material in A and B) say nothing about how the part moves and don't count: otherwise a
     * symmetric base under a sliding crate made a half turn look better than the slide.
     */
    static int follow(Volume a, Volume b, java.util.Set<Integer> own, Move m) {
        double[] r = m.r(), t = m.t();
        int n = 0;
        int[] v = a.v();
        for (int c = 0; c < v.length; c++) {
            if (v[c] == 0 || own.contains(c) || b.v()[c] == v[c]) continue;
            double x = c % a.w() + 0.5, y = (c / a.w()) % a.h() + 0.5, z = c / (a.w() * a.h()) + 0.5;
            int nx = (int) Math.floor(r[0] * x + r[1] * y + r[2] * z + t[0]);
            int ny = (int) Math.floor(r[3] * x + r[4] * y + r[5] * z + t[1]);
            int nz = (int) Math.floor(r[6] * x + r[7] * y + r[8] * z + t[2]);
            if (b.inside(nx, ny, nz) && b.v()[b.idx(nx, ny, nz)] == v[c]) n++;
        }
        return n;
    }

    /** Writes part p moved by fraction f of the move into the frame (inverse mapping: no holes). */
    static void place(Volume a, Part p, Move m, double f, int[] frame) {
        double[] r = m.r(), t = m.t();
        double angle = Math.acos(Math.max(-1, Math.min(1, (trace(r) - 1) / 2)));
        double[] axis = axisOf(r, angle);
        // pivot: the point the rotation turns about (closest to the part's centre), and the slide along the axis
        double[] centre = {p.cx(), p.cy(), p.cz()};
        double[] pivot = centre, slide = t;
        if (angle > 1e-6) {
            double[] mI = {1 - r[0], -r[1], -r[2], -r[3], 1 - r[4], -r[5], -r[6], -r[7], 1 - r[8]};
            double eps = 1e-3;
            double[] ata = new double[9], atb = new double[3];
            for (int i = 0; i < 3; i++) {
                for (int j = 0; j < 3; j++) {
                    double s = 0;
                    for (int k = 0; k < 3; k++) s += mI[k * 3 + i] * mI[k * 3 + j];
                    ata[i * 3 + j] = s + (i == j ? eps : 0);
                }
                double s = 0;
                for (int k = 0; k < 3; k++) s += mI[k * 3 + i] * t[k];
                atb[i] = s + eps * centre[i];
            }
            pivot = solve(ata, atb);
            double along = t[0] * axis[0] + t[1] * axis[1] + t[2] * axis[2];
            slide = new double[]{axis[0] * along, axis[1] * along, axis[2] * along};
        }
        double[] rf = angle > 1e-6 ? rotation(axis, angle * f) : new double[]{1, 0, 0, 0, 1, 0, 0, 0, 1};
        // forward-transform the part's bounding box to find where to look
        int x0 = Integer.MAX_VALUE, y0 = x0, z0 = x0, x1 = Integer.MIN_VALUE, y1 = x1, z1 = x1;
        java.util.Set<Integer> src = new java.util.HashSet<>();
        for (int c : p.cells()) {
            src.add(c);
            double x = c % a.w() + 0.5, y = (c / a.w()) % a.h() + 0.5, z = c / (a.w() * a.h()) + 0.5;
            double[] q = apply(rf, pivot, slide, f, x, y, z);
            x0 = Math.min(x0, (int) Math.floor(q[0]) - 1);
            y0 = Math.min(y0, (int) Math.floor(q[1]) - 1);
            z0 = Math.min(z0, (int) Math.floor(q[2]) - 1);
            x1 = Math.max(x1, (int) Math.floor(q[0]) + 1);
            y1 = Math.max(y1, (int) Math.floor(q[1]) + 1);
            z1 = Math.max(z1, (int) Math.floor(q[2]) + 1);
        }
        x0 = Math.max(0, x0); y0 = Math.max(0, y0); z0 = Math.max(0, z0);
        x1 = Math.min(a.w() - 1, x1); y1 = Math.min(a.h() - 1, y1); z1 = Math.min(a.d() - 1, z1);
        double[] inv = transpose(rf);
        for (int z = z0; z <= z1; z++) {
            for (int y = y0; y <= y1; y++) {
                for (int x = x0; x <= x1; x++) {
                    // source = R^-1 (q - pivot - f*slide) + pivot
                    double qx = x + 0.5 - pivot[0] - f * slide[0];
                    double qy = y + 0.5 - pivot[1] - f * slide[1];
                    double qz = z + 0.5 - pivot[2] - f * slide[2];
                    if (angle <= 1e-6) {
                        qx = x + 0.5 - f * t[0] - pivot[0];
                        qy = y + 0.5 - f * t[1] - pivot[1];
                        qz = z + 0.5 - f * t[2] - pivot[2];
                    }
                    int sx = (int) Math.floor(inv[0] * qx + inv[1] * qy + inv[2] * qz + pivot[0]);
                    int sy = (int) Math.floor(inv[3] * qx + inv[4] * qy + inv[5] * qz + pivot[1]);
                    int sz = (int) Math.floor(inv[6] * qx + inv[7] * qy + inv[8] * qz + pivot[2]);
                    if (!a.inside(sx, sy, sz) || !src.contains(a.idx(sx, sy, sz))) continue;
                    frame[a.idx(x, y, z)] = p.material();
                }
            }
        }
    }

    private static double[] apply(double[] rf, double[] pivot, double[] slide, double f, double x, double y, double z) {
        double px = x - pivot[0], py = y - pivot[1], pz = z - pivot[2];
        return new double[]{
                rf[0] * px + rf[1] * py + rf[2] * pz + pivot[0] + f * slide[0],
                rf[3] * px + rf[4] * py + rf[5] * pz + pivot[1] + f * slide[1],
                rf[6] * px + rf[7] * py + rf[8] * pz + pivot[2] + f * slide[2]};
    }

    static double[] axisOf(double[] r, double angle) {
        if (angle < 1e-6) return new double[]{0, 1, 0};
        double[] a;
        if (Math.abs(angle - Math.PI) < 1e-6) {
            // 180 degrees: axis from R + I (the column with the largest diagonal)
            int k = r[0] >= r[4] && r[0] >= r[8] ? 0 : r[4] >= r[8] ? 1 : 2;
            a = new double[]{r[k] + (k == 0 ? 1 : 0), r[3 + k] + (k == 1 ? 1 : 0), r[6 + k] + (k == 2 ? 1 : 0)};
        } else {
            a = new double[]{r[7] - r[5], r[2] - r[6], r[3] - r[1]};
        }
        double l = Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
        return l < 1e-9 ? new double[]{0, 1, 0} : new double[]{a[0] / l, a[1] / l, a[2] / l};
    }

    /** Rotation matrix about a unit axis (Rodrigues). */
    static double[] rotation(double[] u, double th) {
        double c = Math.cos(th), s = Math.sin(th), C = 1 - c;
        double x = u[0], y = u[1], z = u[2];
        return new double[]{
                c + x * x * C, x * y * C - z * s, x * z * C + y * s,
                y * x * C + z * s, c + y * y * C, y * z * C - x * s,
                z * x * C - y * s, z * y * C + x * s, c + z * z * C};
    }

    static double[] transpose(double[] r) {
        return new double[]{r[0], r[3], r[6], r[1], r[4], r[7], r[2], r[5], r[8]};
    }

    /** Solves a 3x3 system (Cramer). */
    static double[] solve(double[] m, double[] b) {
        double d = det(m);
        if (Math.abs(d) < 1e-12) return b.clone();
        double[] out = new double[3];
        for (int c = 0; c < 3; c++) {
            double[] mc = m.clone();
            for (int r = 0; r < 3; r++) mc[r * 3 + c] = b[r];
            out[c] = det(mc) / d;
        }
        return out;
    }

    // ------------------------------------------------------------------ blending

    /** Signed distance to the voxels of material m (negative inside), FAR if there are none. */
    static double[] signedDistance(Volume vol, int[] v, int m) {
        int n = v.length;
        boolean[] in = new boolean[n];
        boolean any = false;
        for (int i = 0; i < n; i++) if (v[i] == m) { in[i] = true; any = true; }
        double[] out = new double[n];
        if (!any) {
            Arrays.fill(out, FAR);
            return out;
        }
        double[] toIn = edt(vol, in, true), toOut = edt(vol, in, false);
        for (int i = 0; i < n; i++) out[i] = in[i] ? -Math.sqrt(toOut[i]) + 0.5 : Math.sqrt(toIn[i]) - 0.5;
        return out;
    }

    /** Squared Euclidean distance to the nearest voxel where mask == target (separable, Felzenszwalb). */
    static double[] edt(Volume vol, boolean[] mask, boolean target) {
        int w = vol.w(), h = vol.h(), d = vol.d();
        double inf = 1e12;
        double[] g = new double[mask.length];
        for (int i = 0; i < g.length; i++) g[i] = mask[i] == target ? 0 : inf;
        int max = Math.max(w, Math.max(h, d));
        double[] f = new double[max], r = new double[max];
        int[] vv = new int[max];
        double[] zz = new double[max + 1];
        for (int z = 0; z < d; z++) for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) f[x] = g[vol.idx(x, y, z)];
            dt1(f, w, r, vv, zz);
            for (int x = 0; x < w; x++) g[vol.idx(x, y, z)] = r[x];
        }
        for (int z = 0; z < d; z++) for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) f[y] = g[vol.idx(x, y, z)];
            dt1(f, h, r, vv, zz);
            for (int y = 0; y < h; y++) g[vol.idx(x, y, z)] = r[y];
        }
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            for (int z = 0; z < d; z++) f[z] = g[vol.idx(x, y, z)];
            dt1(f, d, r, vv, zz);
            for (int z = 0; z < d; z++) g[vol.idx(x, y, z)] = r[z];
        }
        return g;
    }

    private static void dt1(double[] f, int n, double[] out, int[] v, double[] z) {
        int k = 0;
        v[0] = 0;
        z[0] = Double.NEGATIVE_INFINITY;
        z[1] = Double.POSITIVE_INFINITY;
        for (int q = 1; q < n; q++) {
            double s = ((f[q] + (double) q * q) - (f[v[k]] + (double) v[k] * v[k])) / (2.0 * q - 2.0 * v[k]);
            while (s <= z[k]) {
                k--;
                s = ((f[q] + (double) q * q) - (f[v[k]] + (double) v[k] * v[k])) / (2.0 * q - 2.0 * v[k]);
            }
            k++;
            v[k] = q;
            z[k] = s;
            z[k + 1] = Double.POSITIVE_INFINITY;
        }
        k = 0;
        for (int q = 0; q < n; q++) {
            while (z[k + 1] < q) k++;
            double dq = q - v[k];
            out[q] = dq * dq + f[v[k]];
        }
    }
}
