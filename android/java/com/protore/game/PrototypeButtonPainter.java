package com.protore.game;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import java.util.Base64;

/** Approved single-ring artwork, used by stable caches and the brief press transition. */
final class PrototypeButtonPainter {
    private static final String SCAN_PNG = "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";
    private final Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lettering = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scanPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path ring = new Path();
    private final Path shadow = new Path();
    private final RectF bounds = new RectF();
    private Bitmap scan;

    PrototypeButtonPainter() {
        lettering.setTextAlign(Paint.Align.CENTER);
        lettering.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        ring.setFillType(Path.FillType.EVEN_ODD);
        shadow.setFillType(Path.FillType.EVEN_ODD);
    }

    void draw(Canvas c, float x, float y, float radius, float density, String label,
            boolean pressed, String secondLine) {
        draw(c, x, y, radius, density, label, pressed ? 1f : 0f, secondLine);
    }

    void draw(Canvas c, float x, float y, float radius, float density, String label,
            float amount, String secondLine) {
        if (!(radius > 0)) return;
        float p = Math.max(0f, Math.min(1f, amount));
        body.setStyle(Paint.Style.FILL);
        body.setColor(0xffffffff);
        if (p < 1f) {
            float alpha = .50f * (1f - p);
            shadow.reset();
            shadow.addCircle(x, y, radius * 1.14f, Path.Direction.CW);
            shadow.addCircle(x, y, radius * .998f, Path.Direction.CW);
            body.setShader(new RadialGradient(x, y, radius * 1.14f,
                    new int[]{rgba(0, 0, 0, alpha), rgba(0, 0, 0, alpha),
                        rgba(0, 0, 0, alpha * .56f), rgba(0, 0, 0, alpha * .16f), 0},
                    new float[]{0, 1f / 1.14f, 1.049f / 1.14f, 1.098f / 1.14f, 1}, Shader.TileMode.CLAMP));
            c.drawPath(shadow, body);
        }

        float light = (.15f + .57f * p) * 1.6f;
        body.setShader(new RadialGradient(x, y, radius * 1.21f,
                new int[]{0x00ff1810, 0x00ff1810, mix(0x00ff1810, 0x00ff3117, p, light * .53f),
                    mix(0x00ff130c, 0x00ff250e, p, light * .23f), 0x00e2100b},
                new float[]{0, .78f / 1.21f, .9692f / 1.21f, 1.0552f / 1.21f, 1}, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, radius * 1.21f, body);
        body.setShader(new RadialGradient(x, y - radius * .10f, radius,
                new int[]{mix(0x00300505, 0x0070120d, p, .38f + .45f * p),
                    mix(0x00160303, 0x00420908, p, .46f + .44f * p)}, null, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, radius * .995f, body);
        body.setShader(null);

        if (p > 0) {
            if (scan == null) {
                byte[] png = Base64.getDecoder().decode(SCAN_PNG);
                scan = BitmapFactory.decodeByteArray(png, 0, png.length);
            }
            if (scan != null) {
                float extent = radius * .813f;
                bounds.set(x - extent, y - extent, x + extent, y + extent);
                scanPaint.setAlpha(Math.round(255 * .45f * p));
                int saved = c.save();
                ring.reset();
                ring.addCircle(x, y, extent, Path.Direction.CW);
                c.clipPath(ring);
                c.drawBitmap(scan, null, bounds, scanPaint);
                c.restoreToCount(saved);
            }
        }

        buildRing(x, y, radius);
        body.setColor(mix(0x00ff1b15, 0x00ffe2cb, p, .62f + .36f * p));
        c.drawPath(ring, body);
        lettering.setColor(mix(0x00f4d5c4, 0x00fff0d8, p, 1f));
        float fontSize = Math.min(14 * density, radius * .42f);
        if (secondLine != null) fontSize = Math.min(12 * density, radius * .36f);
        lettering.setTextSize(fontSize);
        float measured = lettering.measureText(label);
        if (measured > radius * 1.35f) lettering.setTextSize(fontSize * radius * 1.35f / measured);
        if (secondLine == null) {
            c.drawText(label, x, y + lettering.getTextSize() * .36f, lettering);
        } else {
            c.drawText(label, x, y - 2 * density, lettering);
            c.drawText(secondLine, x, y + lettering.getTextSize() + 2 * density, lettering);
        }
    }

    private void arc(float x, float y, float radius, float start, float sweep, boolean move) {
        bounds.set(x - radius, y - radius, x + radius, y + radius);
        ring.arcTo(bounds, start, sweep, move);
    }

    private void line(float x, float y, float radius, float degrees) {
        double angle = Math.toRadians(degrees);
        ring.lineTo(x + (float) Math.cos(angle) * radius, y + (float) Math.sin(angle) * radius);
    }

    private void buildRing(float x, float y, float radius) {
        ring.reset();
        ring.addCircle(x, y, radius, Path.Direction.CW);
        // One even-odd filled path, never a stack of concentric outlines.
        double start = Math.toRadians(-64);
        ring.moveTo(x + (float) Math.cos(start) * radius * .838f,
                y + (float) Math.sin(start) * radius * .838f);
        for (int i = 0; i < 3; i++) {
            float angle = -64 + i * 120;
            arc(x, y, radius * .838f, angle, 68, false);
            line(x, y, radius * .964f, angle + 68);
            arc(x, y, radius * .964f, angle + 68, 52, false);
            line(x, y, radius * .838f, angle + 120);
        }
        ring.close();
    }

    private static int rgba(int r, int g, int b, float alpha) {
        return Color.argb(Math.round(255 * alpha), r, g, b);
    }

    private static int mix(int from, int to, float amount, float alpha) {
        return rgba(Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * amount),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * amount),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * amount), alpha);
    }
}
