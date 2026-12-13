package fr.modpack.solarchimney;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Small prebuilt meshes for the exposed hydroelectric mechanics. Z is the depth into the housing. */
final class HydroMesh {
    private final List<Face> faces;

    private HydroMesh(List<Face> faces) {
        this.faces = List.copyOf(faces);
    }

    void draw(VertexConsumer output, PoseStack.Pose pose, TextureAtlasSprite sprite, int color, int light, int overlay) {
        float u0 = sprite.getU(0.20F);
        float u1 = sprite.getU(0.80F);
        float v0 = sprite.getV(0.20F);
        float v1 = sprite.getV(0.80F);
        var position = new Vector3f();
        var normal = new Vector3f();
        for (var face : faces) {
            var n = face.normal();
            pose.transformNormal((float) n.x, (float) n.y, (float) n.z, normal);
            vertex(output, pose, face.a(), position, normal, color, light, overlay, u0, v1);
            vertex(output, pose, face.b(), position, normal, color, light, overlay, u0, v0);
            vertex(output, pose, face.c(), position, normal, color, light, overlay, u1, v0);
            vertex(output, pose, face.d(), position, normal, color, light, overlay, u1, v1);
        }
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, Vec3 point, Vector3f position, Vector3f normal,
                               int rgb, int light, int overlay, float u, float v) {
        pose.pose().transformPosition((float) point.x, (float) point.y, (float) point.z, position);
        out.addVertex(position.x, position.y, position.z, 0xFF000000 | rgb, u, v, overlay, light,
            normal.x, normal.y, normal.z);
    }

    private record Face(Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 normal) {}

    static final class Builder {
        private final List<Face> faces = new ArrayList<>();

        Builder box(double x, double y, double z, double right, double top, double back) {
            return section(new Vec3(x, y, z), new Vec3(x, top, z), new Vec3(right, top, z), new Vec3(right, y, z), back - z);
        }

        Builder ring(int sides, double outer, double inner, double front, double back, double turn) {
            double[] outline = new double[sides];
            java.util.Arrays.fill(outline, outer);
            return profile(outline, inner, front, back, turn);
        }

        Builder gear(int teeth, double outer, double root, double hole, double front, double back) {
            double[] outline = new double[teeth * 4];
            for (int tooth = 0; tooth < teeth; tooth++) {
                int start = tooth * 4;
                outline[start] = outline[start + 3] = root;
                outline[start + 1] = outline[start + 2] = outer;
            }
            // Centre the first tooth on +X so the two wheels can share a pitch reference.
            return profile(outline, hole, front, back, -1.5 * Math.TAU / outline.length);
        }

        private Builder profile(double[] outer, double inner, double front, double back, double turn) {
            for (int i = 0; i < outer.length; i++) {
                int next = (i + 1) % outer.length;
                double start = turn + i * Math.TAU / outer.length;
                double end = turn + (i + 1) * Math.TAU / outer.length;
                Vec3 a = polar(outer[i], start, front);
                Vec3 b = polar(inner, start, front);
                Vec3 c = polar(inner, end, front);
                Vec3 d = polar(outer[next], end, front);
                Vec3 A = a.add(0, 0, back - front);
                Vec3 B = b.add(0, 0, back - front);
                Vec3 C = c.add(0, 0, back - front);
                Vec3 D = d.add(0, 0, back - front);
                face(a, b, c, d);
                face(D, C, B, A);
                face(d, D, A, a);
                if (inner > 0) face(b, B, C, c);
            }
            return this;
        }

        private static Vec3 polar(double r, double angle, double z) {
            return new Vec3(Math.cos(angle) * r, Math.sin(angle) * r, z);
        }

        Builder section(Vec3 lowerLeft, Vec3 upperLeft, Vec3 upperRight, Vec3 lowerRight, double thickness) {
            Vec3 backLeft = lowerLeft.add(0, 0, thickness);
            Vec3 backTopLeft = upperLeft.add(0, 0, thickness);
            Vec3 backTopRight = upperRight.add(0, 0, thickness);
            Vec3 backRight = lowerRight.add(0, 0, thickness);
            face(lowerLeft, upperLeft, upperRight, lowerRight);
            face(backRight, backTopRight, backTopLeft, backLeft);
            face(backLeft, backTopLeft, upperLeft, lowerLeft);
            face(lowerRight, upperRight, backTopRight, backRight);
            face(upperLeft, backTopLeft, backTopRight, upperRight);
            face(backLeft, lowerLeft, lowerRight, backRight);
            return this;
        }

        private void face(Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
            var normal = b.subtract(a).cross(c.subtract(a)).normalize();
            if (normal.lengthSqr() == 0) normal = c.subtract(a).cross(d.subtract(a)).normalize();
            if (normal.lengthSqr() > 0) faces.add(new Face(a, b, c, d, normal));
        }

        // At a distance the thin parts use the double-sided front surface. Keep the
        // outer wall of the rim so the turbine still has depth seen from the side.
        HydroMesh buildDistant(boolean keepOuterWall) {
            var visible = new ArrayList<Face>();
            for (var face : faces) {
                var n = face.normal();
                if (n.z < -.999 || keepOuterWall && n.z == 0 && n.dot(face.a()) > 0) visible.add(face);
            }
            return new HydroMesh(visible);
        }

        // Parts mounted flush on the housing never expose their rear faces.
        HydroMesh buildMounted() {
            return new HydroMesh(faces.stream().filter(face -> face.normal().z < .999).toList());
        }

        HydroMesh build() { return new HydroMesh(faces); }
    }
}
