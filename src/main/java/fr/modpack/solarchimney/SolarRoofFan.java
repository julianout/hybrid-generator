package fr.modpack.solarchimney;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.phys.Vec3;

// Meshes are shared by all tiers and by the menu. Units are sixteenths of a block.
final class SolarRoofFan {
    static final float HEIGHT = 7F / 16F;
    private static final Quad[] COWL = cowl();
    private static final Quad[] ROTOR = rotor();

    private SolarRoofFan() {}

    static void draw(PoseStack pose, VertexConsumer out, TextureAtlasSprite steel, float angle, int light, int overlay) {
        pose.pushPose();
        pose.scale(.0625F, .0625F, .0625F);
        for (var face : COWL) face.emit(pose.last(), out, steel, light, overlay);
        pose.mulPose(Axis.YP.rotationDegrees(angle * .5F));
        for (var face : ROTOR) face.emit(pose.last(), out, steel, light, overlay);
        pose.popPose();
    }

    private static Quad[] cowl() {
        var mesh = new ArrayList<Quad>();
        // Turn the outside lip over a copper band and step down into the dark throat.
        band(mesh, 21, 0, 21, 3, 0x364459);
        band(mesh, 21, 3, 21, 4, 0xDF8145);
        band(mesh, 21, 4, 21, 5, 0x52667A);
        band(mesh, 21, 5, 20, 6, 0xA7B9C1);
        band(mesh, 20, 6, 18.5, 6, 0x64798B);
        band(mesh, 18.5, 6, 18, 5.5, 0xFFAB5B);
        band(mesh, 18, 5.5, 18, 0, 0x202B3B);
        return mesh.toArray(Quad[]::new);
    }

    private static Quad[] rotor() {
        var mesh = new ArrayList<Quad>();
        // Six swept airfoils. Progressively narrow the chord angle towards the
        // shroud, leaving a clear gap between blades even at oblique angles.
        for (int i = 0; i < 6; i++) {
            double turn = i * 60;
            Vec3[] root = section(turn, 4, -14, 14, .55);
            Vec3[] shoulder = section(turn, 9, -13, 19, .85);
            Vec3[] bend = section(turn, 13.8, -1, 28, 1);
            Vec3[] stripe = section(turn, 15, 3, 30, 1);
            Vec3[] tip = section(turn, 16.7, 12, 31, .9);
            span(mesh, root, shoulder, 0x889EB2, 0xC5D8E0);
            span(mesh, shoulder, bend, 0x9DB4C3, 0xDBE9E9);
            span(mesh, bend, stripe, 0xE8883D, 0xFFBD6A);
            span(mesh, stripe, tip, 0x657D93, 0xA6BECC);
            for (int j = 0; j < 3; j++) side(mesh, tip[j + 1], tip[j], 0x36485C);
        }
        band(mesh, 5, 0, 5, 4, 0x334458);
        band(mesh, 5, 4, 5, 5, 0xF59345);
        band(mesh, 5, 5, 4, 6, 0xAFBBC1);
        band(mesh, 4, 6, 2.5, 6, 0x495D71);
        band(mesh, 2.5, 6, 2.5, 7, 0xA44F32);
        band(mesh, 2.5, 7, 0, 7, 0xFFB267);
        return mesh.toArray(Quad[]::new);
    }

    private static Vec3[] section(double turn, double radius, double start, double end, double pitch) {
        double arc = end - start;
        return new Vec3[] {
            point(radius, turn + start, 3.2 - pitch),
            point(radius, turn + start + .21 * arc, 3.3 - .32 * pitch),
            point(radius, turn + start + .78 * arc, 3.3 + .82 * pitch),
            point(radius, turn + end, 3.2 + .76 * pitch)
        };
    }

    private static Vec3 point(double r, double angle, double y) {
        double theta = Math.toRadians(angle);
        return new Vec3(r * Math.cos(theta), y, r * Math.sin(theta));
    }

    private static void span(List<Quad> mesh, Vec3[] a, Vec3[] b, int body, int bevel) {
        mesh.add(new Quad(a[0], a[1], b[1], b[0], bevel));
        mesh.add(new Quad(a[1], a[2], b[2], b[1], body));
        mesh.add(new Quad(a[2], a[3], b[3], b[2], 0x526B83));
        side(mesh, a[3], b[3], 0x293E52);
        side(mesh, b[0], a[0], 0x3B5268);
    }

    private static void side(List<Quad> mesh, Vec3 a, Vec3 b, int color) {
        mesh.add(new Quad(a, a.add(0, -1, 0), b.add(0, -1, 0), b, color));
    }

    private static void band(List<Quad> mesh, double r, double y, double s, double h, int color) {
        double t = Math.tan(Math.PI / 8);
        for (int i = 0; i < 8; i++) {
            float turn = (float) (i * Math.PI / 4);
            mesh.add(new Quad(new Vec3(r, y, -r*t).yRot(turn), new Vec3(s, h, -s*t).yRot(turn),
                new Vec3(s, h, s*t).yRot(turn), new Vec3(r, y, r*t).yRot(turn), color));
        }
    }

    private record Quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, Vec3 normal) {
        Quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
            this(a, b, c, d, color | 0xFF000000, b.subtract(a).cross(d.subtract(a)).normalize());
        }

        void emit(PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite tex, int light, int overlay) {
            vertex(pose, out, a, tex.getU0(), tex.getV0(), light, overlay);
            vertex(pose, out, b, tex.getU0(), tex.getV1(), light, overlay);
            vertex(pose, out, c, tex.getU1(), tex.getV1(), light, overlay);
            vertex(pose, out, d, tex.getU1(), tex.getV0(), light, overlay);
        }

        private void vertex(PoseStack.Pose pose, VertexConsumer out, Vec3 v, float u, float w, int light, int overlay) {
            out.addVertex(pose, (float) v.x, (float) v.y, (float) v.z).setColor(color).setUv(u, w)
                .setOverlay(overlay).setLight(light).setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
        }
    }
}
