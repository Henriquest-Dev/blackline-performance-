package mz.blackline.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Lightweight drawn map (no map SDK, no network): streets, the bay, and the roundabout where the workshop is (shown offline). */
final class MapArt extends View {
    private final T t;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();

    private final Path clip = new Path();
    private final float radius;

    MapArt(Context c, T t, float radiusPx) { super(c); this.t = t; this.radius = radiusPx; }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        clip.reset();
        r.set(0, 0, w, h);
        clip.addRoundRect(r, radius, radius, Path.Direction.CW);
        c.clipPath(clip);
        c.drawColor(t.map);

        // bay (water) along the bottom-left
        p.setStyle(Paint.Style.FILL);
        p.setColor(t.light ? 0xFFD9E1E6 : 0xFF0F1216);
        path.reset();
        path.moveTo(0, h * 0.62f);
        path.cubicTo(w * 0.12f, h * 0.70f, w * 0.20f, h * 0.86f, w * 0.34f, h);
        path.lineTo(0, h);
        path.close();
        c.drawPath(path, p);

        // city blocks
        p.setColor(t.mapBlock);
        float[][] blocks = {{.06f,.08f,.24f,.30f},{.30f,.06f,.52f,.22f},{.60f,.10f,.80f,.30f},{.84f,.06f,.98f,.40f},
                {.08f,.38f,.22f,.54f},{.56f,.40f,.74f,.58f},{.80f,.50f,.96f,.74f},{.42f,.66f,.62f,.86f},{.70f,.78f,.92f,.96f}};
        for (float[] b : blocks) { r.set(w * b[0], h * b[1], w * b[2], h * b[3]); c.drawRoundRect(r, U.px(6), U.px(6), p); }

        // roads
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(t.mapRoad2);
        p.setStrokeWidth(U.px(5));
        c.drawLine(w * .27f, 0, w * .27f, h * .60f, p);
        c.drawLine(w * .55f, h * .32f, w, h * .36f, p);
        c.drawLine(w * .40f, h * .62f, w * .98f, h * .62f, p);
        c.drawLine(w * .66f, h * .62f, w * .66f, h, p);
        c.drawLine(w * .82f, 0, w * .78f, h * .45f, p);

        p.setColor(t.mapRoad);
        p.setStrokeWidth(U.px(10));
        float rx = w * .54f, ry = h * .34f, rr = Math.min(w, h) * .085f; // the roundabout
        c.drawLine(0, h * .34f, rx - rr, ry, p);           // avenue west
        c.drawLine(rx + rr, ry, w, h * .22f, p);           // avenue east
        c.drawLine(rx, 0, rx, ry - rr, p);                 // north
        path.reset();                                      // south, curving down to the driver
        path.moveTo(rx, ry + rr);
        path.cubicTo(rx, h * .54f, w * .40f, h * .54f, w * .40f, h * .66f);
        path.lineTo(w * .40f, h);
        c.drawPath(path, p);
        p.setStrokeWidth(U.px(9));
        c.drawCircle(rx, ry, rr, p);

        // workshop pin on the roundabout
        p.setStyle(Paint.Style.FILL);
        p.setColor(U.alpha(T.RED, .22f));
        c.drawCircle(rx, ry, U.px(16), p);
        p.setColor(T.RED);
        c.drawCircle(rx, ry, U.px(8), p);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(rx, ry, U.px(3), p);

        // label
        String label = "Blackline Performance";
        p.setTextSize(U.px(13));
        p.setTypeface(U.MED);
        float tw = p.measureText(label), ph = U.px(30), pw = tw + U.px(24);
        float lx = Math.min(Math.max(U.px(8), rx - pw / 2), w - pw - U.px(8)), ly = ry + U.px(24);
        r.set(lx, ly, lx + pw, ly + ph);
        p.setColor(t.card);
        c.drawRoundRect(r, ph / 2, ph / 2, p);
        p.setColor(t.tx);
        c.drawText(label, lx + U.px(12), ly + ph / 2 - (p.descent() + p.ascent()) / 2, p);
    }
}
