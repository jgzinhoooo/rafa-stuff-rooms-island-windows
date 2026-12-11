package com.rafastuffrooms.island;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** The ambient wallpaper behind the clock and activity scenes. */
final class WaveBackground extends Drawable {
    private static final Shader.TileMode CLAMP = Shader.TileMode.CLAMP;
    private static final float[] RIM_STOPS = {0f, .22f, .41f, .58f, .78f, 1f};
    private static final int[] RIM_COLORS = {
        0x184E34B6, 0xD58F49EF, 0xFFF4B3FF, 0xD39480FF, 0xFF4DCAFF, 0x284895E9
    };

    private final Paint base = new Paint();
    private final Paint violetHaze = new Paint();
    private final Paint cobaltHaze = new Paint();
    private final Paint ribbonFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ribbonReflection = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint upperRim = stroke();
    private final Paint lowerRim = stroke();
    private final Paint bloom = stroke();
    private final Paint[] layers = {
        base, violetHaze, cobaltHaze, ribbonFill, ribbonReflection, upperRim, lowerRim, bloom
    };

    private final Path ribbon = new Path();
    private final Path upperEdge = new Path();
    private final Path lowerEdge = new Path();
    private float width;
    private float height;
    private float unit;
    private int opacity = 255;

    @Override protected void onBoundsChange(Rect bounds) {
        super.onBoundsChange(bounds);
        width = bounds.width();
        height = bounds.height();
        if (bounds.isEmpty()) return;

        unit = Math.min(width, height);
        boolean landscape = width >= height;
        buildRibbon(landscape);

        base.setShader(new LinearGradient(0, 0, width, height,
            new int[] {0xFF0A0618, 0xFF0C1029, 0xFF040915},
            new float[] {0, .48f, 1}, CLAMP));
        violetHaze.setShader(new RadialGradient(x(.18f), y(.66f), unit * .78f,
            new int[] {0x723F1794, 0x372E145F, Color.TRANSPARENT},
            new float[] {0, .42f, 1}, CLAMP));
        cobaltHaze.setShader(new RadialGradient(x(.8f), y(.56f), unit * .71f,
            new int[] {0x68132E89, 0x2A13379C, Color.TRANSPARENT},
            new float[] {0, .5f, 1}, CLAMP));

        ribbonFill.setShader(new LinearGradient(0, y(.22f), width, y(.68f),
            new int[] {0xAF30104F, 0x8E6428B8, 0x6138249B, 0x763643B3, 0xAB114CA9, 0x231365AB},
            new float[] {0, .24f, .47f, .66f, .82f, 1}, CLAMP));
        ribbonReflection.setShader(new LinearGradient(0, y(.2f), 0, y(.82f),
            new int[] {0x7D0A0823, 0x210A102E, Color.TRANSPARENT, 0x514525AA},
            new float[] {0, .42f, .67f, 1}, CLAMP));
        upperRim.setShader(new LinearGradient(0, 0, width, 0,
            new int[] {0x5F8238CE, 0x226A459B, 0x0D3E4A89, 0x4F258BE1, 0x0C1671AD},
            new float[] {0, .29f, .6f, .84f, 1}, CLAMP));
        upperRim.setStrokeWidth(unit * .0020f);

        Shader edgeColor = new LinearGradient(0, 0, width, 0, RIM_COLORS, RIM_STOPS, CLAMP);
        lowerRim.setShader(edgeColor);
        lowerRim.setStrokeWidth(unit * .0026f);
        bloom.setShader(edgeColor);
    }

    private void buildRibbon(boolean landscape) {
        // The portrait profile lowers the first shoulder to keep the area behind the clock quiet.
        float shoulder = landscape ? 0 : .11f;
        upperEdge.reset();
        upperEdge.moveTo(x(-.12f), y(.025f + shoulder));
        upperEdge.cubicTo(x(.16f), y(-.09f + shoulder), x(.23f), y(.12f + shoulder),
            x(.39f), y(.35f + shoulder));
        upperEdge.cubicTo(x(.49f), y(.51f + shoulder), x(.63f), y(.58f),
            x(.73f), y(.44f));
        upperEdge.cubicTo(x(.86f), y(.25f), x(.98f), y(.20f), x(1.12f), y(.20f));

        lowerEdge.reset();
        lowerEdge.moveTo(x(-.12f), y(.68f + shoulder));
        lowerEdge.cubicTo(x(.07f), y(.62f + shoulder), x(.18f), y(.46f + shoulder),
            x(.34f), y(.58f + shoulder));
        lowerEdge.cubicTo(x(.46f), y(.67f + shoulder), x(.55f), y(.82f),
            x(.66f), y(.75f));
        lowerEdge.cubicTo(x(.79f), y(.68f), x(.81f), y(.38f), x(1.12f), y(.31f));

        ribbon.set(upperEdge);
        ribbon.lineTo(x(1.12f), y(.31f));
        ribbon.cubicTo(x(.81f), y(.38f), x(.79f), y(.68f), x(.66f), y(.75f));
        ribbon.cubicTo(x(.55f), y(.82f), x(.46f), y(.67f + shoulder),
            x(.34f), y(.58f + shoulder));
        ribbon.cubicTo(x(.18f), y(.46f + shoulder), x(.07f), y(.62f + shoulder),
            x(-.12f), y(.68f + shoulder));
        ribbon.close();
    }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        if (bounds.isEmpty() || opacity == 0) return;
        int save = canvas.save();
        canvas.clipRect(bounds);
        if (opacity != 255) {
            canvas.saveLayerAlpha(bounds.left, bounds.top, bounds.right, bounds.bottom, opacity);
        }
        canvas.translate(bounds.left, bounds.top);
        canvas.drawPaint(base);
        canvas.drawPaint(violetHaze);
        canvas.drawPaint(cobaltHaze);
        canvas.drawPath(ribbon, ribbonFill);
        canvas.drawPath(ribbon, ribbonReflection);
        canvas.drawPath(upperEdge, upperRim);
        drawGlow(canvas, .066f, 9);
        drawGlow(canvas, .043f, 10);
        drawGlow(canvas, .027f, 17);
        drawGlow(canvas, .016f, 21);
        drawGlow(canvas, .007f, 38);
        canvas.drawPath(lowerEdge, lowerRim);
        canvas.restoreToCount(save);
    }

    private void drawGlow(Canvas canvas, float strokeWidth, int alpha) {
        bloom.setStrokeWidth(unit * strokeWidth);
        bloom.setAlpha(alpha);
        canvas.drawPath(lowerEdge, bloom);
    }

    private static Paint stroke() {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        return paint;
    }

    private float x(float fraction) { return width * fraction; }
    private float y(float fraction) { return height * fraction; }

    @Override public void setAlpha(int alpha) {
        if (opacity == alpha) return;
        opacity = alpha;
        invalidateSelf();
    }

    @Override public void setColorFilter(ColorFilter filter) {
        for (Paint layer : layers) layer.setColorFilter(filter);
        invalidateSelf();
    }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
