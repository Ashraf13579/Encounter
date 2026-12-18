package com.ashraf.encounter.boss.anim;

/**
 * Pure logic: forward kinematics of a {@link Rig}, the same order of operations as GeckoLib 4.9.6's renderer
 * ({@code RenderUtil.prepMatrixForBone}: translate by the animated position, to the pivot, rotate Z then Y then X with the file's x and y
 * negated, back from the pivot), in GeckoLib's model space (x mirrored from the file, model units). The Blender kit's {@code fk()} does
 * the same in Python and was checked against the game (CHANGE.md C42); {@code RigPoseTest} checks this class against numbers from it.
 *
 * <p>Results are in the boss's own frame in blocks, the frame hitbox part offsets already use: +z is the boss's front, -x its right,
 * y up from its feet, before the body turn ({@code PartLayout.rotate} applies that).
 */
public final class RigPose {
    private RigPose() {}

    /** What a clip says about one bone at one time: rotation in degrees (added to the rest rotation) and position in model units. */
    public interface Sample {
        double[] rotation(String bone);
        double[] position(String bone);
    }

    /** The rest pose (no clip). */
    public static final Sample REST = new Sample() {
        @Override public double[] rotation(String bone) { return null; }
        @Override public double[] position(String bone) { return null; }
    };

    /** A clip at {@code seconds} (clamped to the clip; looping is the caller's job). Bones the clip does not move are at rest. */
    public static Sample of(Rig.Clip clip, double seconds) {
        if (clip == null) return REST;
        return new Sample() {
            @Override public double[] rotation(String bone) {
                Rig.Channel c = clip.rotation().get(bone);
                return c == null ? null : c.sample(seconds);
            }
            @Override public double[] position(String bone) {
                Rig.Channel c = clip.position().get(bone);
                return c == null ? null : c.sample(seconds);
            }
        };
    }

    /** The bone's world matrix in model space (row-major 4x4). */
    public static double[] boneMatrix(Rig rig, Sample sample, int bone) {
        if (bone < 0 || bone >= rig.bones().size()) return identity();
        Rig.Bone b = rig.bones().get(bone);
        double[] parent = b.parent() < 0 ? identity() : boneMatrix(rig, sample, b.parent());
        double[] piv = {-b.pivot()[0], b.pivot()[1], b.pivot()[2]};
        double[] r = b.rest().clone();
        double[] ar = sample.rotation(b.name());
        if (ar != null) for (int k = 0; k < 3; k++) r[k] += ar[k];
        double[] d = sample.position(b.name());
        double[] local = translate(d == null ? 0 : -d[0], d == null ? 0 : d[1], d == null ? 0 : d[2]);
        local = mul(local, translate(piv[0], piv[1], piv[2]));
        local = mul(local, rotation(r));
        local = mul(local, translate(-piv[0], -piv[1], -piv[2]));
        return mul(parent, local);
    }

    /**
     * Where a point on a bone is, in the boss's frame (blocks). {@code offset} is in blocks in the same frame, measured from the bone's
     * pivot in the rest pose, so a part with offset [0, 0, 0] sits on the pivot and an offset turns and moves with the bone.
     * {@code scale} is the boss model scale ({@code model.scale}: 16 model units are one block at scale 1).
     */
    public static double[] point(Rig rig, Sample sample, int bone, double[] offset, double scale) {
        if (bone < 0 || bone >= rig.bones().size()) return offset.clone();
        Rig.Bone b = rig.bones().get(bone);
        double unitsPerBlock = 16.0 / Math.max(1e-6, scale);
        // boss frame -> model space: x and z flip (the renderer turns the model 180 degrees), blocks -> units
        double mx = -b.pivot()[0] + -offset[0] * unitsPerBlock;
        double my = b.pivot()[1] + offset[1] * unitsPerBlock;
        double mz = b.pivot()[2] + -offset[2] * unitsPerBlock;
        double[] m = boneMatrix(rig, sample, bone);
        double wx = m[0] * mx + m[1] * my + m[2] * mz + m[3];
        double wy = m[4] * mx + m[5] * my + m[6] * mz + m[7];
        double wz = m[8] * mx + m[9] * my + m[10] * mz + m[11];
        return new double[] {-wx / unitsPerBlock, wy / unitsPerBlock, -wz / unitsPerBlock};
    }

    // ---- 4x4 maths (row-major) ----

    static double[] identity() {
        return new double[] {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
    }

    static double[] translate(double x, double y, double z) {
        double[] m = identity();
        m[3] = x;
        m[7] = y;
        m[11] = z;
        return m;
    }

    /** GeckoLib: x and y negated, then Z * Y * X. */
    static double[] rotation(double[] fileDegrees) {
        double x = Math.toRadians(-fileDegrees[0]), y = Math.toRadians(-fileDegrees[1]), z = Math.toRadians(fileDegrees[2]);
        double cx = Math.cos(x), sx = Math.sin(x), cy = Math.cos(y), sy = Math.sin(y), cz = Math.cos(z), sz = Math.sin(z);
        double[] rx = {1, 0, 0, 0, 0, cx, -sx, 0, 0, sx, cx, 0, 0, 0, 0, 1};
        double[] ry = {cy, 0, sy, 0, 0, 1, 0, 0, -sy, 0, cy, 0, 0, 0, 0, 1};
        double[] rz = {cz, -sz, 0, 0, sz, cz, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
        return mul(mul(rz, ry), rx);
    }

    static double[] mul(double[] a, double[] b) {
        double[] o = new double[16];
        for (int r = 0; r < 4; r++)
            for (int c = 0; c < 4; c++)
                o[r * 4 + c] = a[r * 4] * b[c] + a[r * 4 + 1] * b[4 + c] + a[r * 4 + 2] * b[8 + c] + a[r * 4 + 3] * b[12 + c];
        return o;
    }
}
