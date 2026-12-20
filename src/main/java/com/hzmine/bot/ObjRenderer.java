package com.hzmine.bot;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;

/**
 * Минимальный software renderer для .obj + текстура (скин 64x64).
 * Ортографическая проекция, z-buffer, nearest-neighbor текстурирование.
 */
public class ObjRenderer {

    // ==== Настройки камеры (можно менять из config.yml) ====
    private double yawDeg   = -15;
    private double pitchDeg = 10;
    private double rollDeg  = -8;
    private double zoom     = 1.15;
    private double offsetX  = 0;
    private double offsetY  = 0;

    public void setCamera(double yaw, double pitch, double roll, double zoom, double offX, double offY) {
        this.yawDeg = yaw;
        this.pitchDeg = pitch;
        this.rollDeg = roll;
        this.zoom = zoom;
        this.offsetX = offX;
        this.offsetY = offY;
    }

    // ==== Модель ====
    private static class Vertex { double x, y, z; }
    private static class Face {
        int[] vIdx;   // индексы вершин
        int[] vtIdx;  // индексы UV
    }

    /**
     * Рендерит .obj с заданной текстурой в BufferedImage заданного размера.
     */
    public BufferedImage render(File objFile, BufferedImage texture, int outW, int outH) throws Exception {
        List<Vertex> vertices = new ArrayList<>();
        List<double[]> uvs = new ArrayList<>();
        List<Face> faces = new ArrayList<>();

        try (BufferedReader br = new BufferedReader(new FileReader(objFile))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;

                if (line.startsWith("v ")) {
                    String[] p = line.split("\\s+");
                    Vertex v = new Vertex();
                    v.x = Double.parseDouble(p[1]);
                    v.y = Double.parseDouble(p[2]);
                    v.z = Double.parseDouble(p[3]);
                    vertices.add(v);
                } else if (line.startsWith("vt ")) {
                    String[] p = line.split("\\s+");
                    uvs.add(new double[]{Double.parseDouble(p[1]), Double.parseDouble(p[2])});
                } else if (line.startsWith("f ")) {
                    String[] p = line.split("\\s+");
                    int n = p.length - 1;
                    // Триангуляция веером (предполагаем выпуклые полигоны)
                    for (int i = 1; i < n; i++) {
                        Face f = new Face();
                        f.vIdx = new int[3];
                        f.vtIdx = new int[3];
                        parseFaceToken(p[1], f.vIdx, f.vtIdx, 0);
                        parseFaceToken(p[1 + i], f.vIdx, f.vtIdx, 1);
                        parseFaceToken(p[1 + ((i % (n - 1)) + 1)], f.vIdx, f.vtIdx, 2);
                        faces.add(f);
                    }
                }
            }
        }

        // ==== Подготовка матрицы поворота ====
        double[][] R = buildRotation(yawDeg, pitchDeg, rollDeg);

        // ==== Проекция вершин ====
        double cx = outW / 2.0;
        double cy = outH / 2.0;

        // Найдём bounding box после поворота для центрирования
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;

        double[][] rotated = new double[vertices.size()][3];
        for (int i = 0; i < vertices.size(); i++) {
            Vertex v = vertices.get(i);
            double x = R[0][0] * v.x + R[0][1] * v.y + R[0][2] * v.z;
            double y = R[1][0] * v.x + R[1][1] * v.y + R[1][2] * v.z;
            double z = R[2][0] * v.x + R[2][1] * v.y + R[2][2] * v.z;
            rotated[i][0] = x;
            rotated[i][1] = y;
            rotated[i][2] = z;
            if (x < minX) minX = x;
            if (x > maxX) maxX = x;
            if (y < minY) minY = y;
            if (y > maxY) maxY = y;
        }

        double modelW = maxX - minX;
        double modelH = maxY - minY;
        double fitScale = Math.min(outW * 0.9 / modelW, outH * 0.9 / modelH) * zoom;

        // ==== Растеризация ====
        BufferedImage out = new BufferedImage(outW, outH, BufferedImage.TYPE_INT_ARGB);
        double[] zBuffer = new double[outW * outH];
        java.util.Arrays.fill(zBuffer, Double.NEGATIVE_INFINITY);

        int texW = texture.getWidth();
        int texH = texture.getHeight();

        for (Face f : faces) {
            double x0 = (rotated[f.vIdx[0]][0]) * fitScale + cx + offsetX;
            double y0 = -(rotated[f.vIdx[0]][1]) * fitScale + cy + offsetY;
            double z0 = rotated[f.vIdx[0]][2];

            double x1 = (rotated[f.vIdx[1]][0]) * fitScale + cx + offsetX;
            double y1 = -(rotated[f.vIdx[1]][1]) * fitScale + cy + offsetY;
            double z1 = rotated[f.vIdx[1]][2];

            double x2 = (rotated[f.vIdx[2]][0]) * fitScale + cx + offsetX;
            double y2 = -(rotated[f.vIdx[2]][1]) * fitScale + cy + offsetY;
            double z2 = rotated[f.vIdx[2]][2];

            double[] uv0 = uvs.get(f.vtIdx[0]);
            double[] uv1 = uvs.get(f.vtIdx[1]);
            double[] uv2 = uvs.get(f.vtIdx[2]);

            // Bounding box треугольника
            int minPx = (int) Math.floor(Math.min(x0, Math.min(x1, x2)));
            int maxPx = (int) Math.ceil(Math.max(x0, Math.max(x1, x2)));
            int minPy = (int) Math.floor(Math.min(y0, Math.min(y1, y2)));
            int maxPy = (int) Math.ceil(Math.max(y0, Math.max(y1, y2)));

            minPx = Math.max(0, minPx);
            maxPx = Math.min(outW - 1, maxPx);
            minPy = Math.max(0, minPy);
            maxPy = Math.min(outH - 1, maxPy);

            double area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0);
            if (Math.abs(area) < 1e-9) continue;

            for (int py = minPy; py <= maxPy; py++) {
                for (int px = minPx; px <= maxPx; px++) {
                    double sx = px + 0.5;
                    double sy = py + 0.5;

                    double w0 = ((x1 - sx) * (y2 - sy) - (x2 - sx) * (y1 - sy)) / area;
                    double w1 = ((x2 - sx) * (y0 - sy) - (x0 - sx) * (y2 - sy)) / area;
                    double w2 = 1.0 - w0 - w1;

                    if (w0 < 0 || w1 < 0 || w2 < 0) continue;

                    double z = w0 * z0 + w1 * z1 + w2 * z2;
                    int idx = py * outW + px;
                    if (z <= zBuffer[idx]) continue;

                    double u = w0 * uv0[0] + w1 * uv1[0] + w2 * uv2[0];
                    double v = w0 * uv0[1] + w1 * uv1[1] + w2 * uv2[1];

                    // OBJ: v снизу вверх, изображение — сверху вниз
                    int tx = (int) Math.floor(u * texW);
                    int ty = (int) Math.floor((1.0 - v) * texH);
                    tx = ((tx % texW) + texW) % texW;
                    ty = ((ty % texH) + texH) % texH;

                    int argb = texture.getRGB(tx, ty);
                    int alpha = (argb >> 24) & 0xFF;
                    if (alpha < 10) continue;

                    out.setRGB(px, py, argb);
                    zBuffer[idx] = z;
                }
            }
        }

        return out;
    }

    private void parseFaceToken(String token, int[] vIdx, int[] vtIdx, int slot) {
        String[] parts = token.split("/");
        int v = Integer.parseInt(parts[0]);
        int vt = (parts.length > 1 && !parts[1].isEmpty()) ? Integer.parseInt(parts[1]) : 0;

        vIdx[slot] = (v > 0) ? v - 1 : vIdx.length + v;
        vtIdx[slot] = (vt > 0) ? vt - 1 : 0;
    }

    private double[][] buildRotation(double yawDeg, double pitchDeg, double rollDeg) {
        double yaw = Math.toRadians(yawDeg);
        double pitch = Math.toRadians(pitchDeg);
        double roll = Math.toRadians(rollDeg);

        double cy = Math.cos(yaw), sy = Math.sin(yaw);
        double cp = Math.cos(pitch), sp = Math.sin(pitch);
        double cr = Math.cos(roll), sr = Math.sin(roll);

        // R = Rz(roll) * Rx(pitch) * Ry(yaw)
        double[][] ry = {
                { cy, 0, sy},
                { 0,  1, 0},
                {-sy, 0, cy}
        };
        double[][] rx = {
                {1, 0, 0},
                {0, cp, -sp},
                {0, sp, cp}
        };
        double[][] rz = {
                {cr, -sr, 0},
                {sr,  cr, 0},
                {0,    0, 1}
        };

        double[][] rxy = mul(rx, ry);
        return mul(rz, rxy);
    }

    private double[][] mul(double[][] a, double[][] b) {
        double[][] r = new double[3][3];
        for (int i = 0; i < 3; i++)
            for (int j = 0; j < 3; j++)
                for (int k = 0; k < 3; k++)
                    r[i][j] += a[i][k] * b[k][j];
        return r;
    }
}
