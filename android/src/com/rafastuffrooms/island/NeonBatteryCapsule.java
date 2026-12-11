package com.rafastuffrooms.island;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

final class NeonBatteryCapsule extends LinearLayout {
    private final BatteryFill fill = new BatteryFill();
    private final View bolt;
    private final TextView amount;

    NeonBatteryCapsule(Context context) {
        super(context);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER);
        setMinimumWidth(dp(78));
        setMinimumHeight(dp(32));
        setPadding(dp(10), dp(3), dp(10), dp(3));
        setBackground(fill);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);

        bolt = new ChargeIcon(context);
        bolt.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        LayoutParams boltSize = new LayoutParams(dp(15), dp(16));
        boltSize.setMarginEnd(dp(3));
        addView(bolt, boltSize);

        amount = new TextView(context);
        amount.setSingleLine(true);
        amount.setIncludeFontPadding(false);
        amount.setTextColor(0xFFF5FAFF);
        amount.setTextSize(16);
        amount.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        amount.setFontFeatureSettings("tnum");
        amount.setShadowLayer(dp(2), 0, dp(1), 0xA6001623);
        amount.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(amount, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        update(-1, false);
    }

    void update(int percent, boolean charging) {
        int level = percent < 0 ? -1 : Math.min(100, percent);
        bolt.setVisibility(charging ? VISIBLE : GONE);
        amount.setText(level < 0 ? "—" : level + "%");
        setContentDescription(level < 0 ? "Bateria do celular indisponível"
            : "Bateria do celular, " + level + " por cento" + (charging ? ", carregando" : ""));
        fill.update(level, charging);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final class BatteryFill extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF outline = new RectF();
        private final RectF inner = new RectF();
        private int level = -1;
        private boolean charging;

        void update(int level, boolean charging) {
            if (this.level == level && this.charging == charging) return;
            this.level = level;
            this.charging = charging;
            invalidateSelf();
        }

        @Override public void draw(Canvas canvas) {
            outline.set(getBounds());
            if (outline.isEmpty()) return;
            float stroke = dp(1.5f);
            outline.inset(stroke / 2, stroke / 2);
            inner.set(outline);
            inner.inset(dp(2.8f), dp(2.8f));
            if (inner.isEmpty()) return;
            float radius = outline.height() / 2;
            float innerRadius = inner.height() / 2;

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0, outline.top, 0, outline.bottom,
                0xFF3A4863, 0xFF132138, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(outline, radius, radius, paint);
            paint.setShader(null);
            paint.setColor(0xFF213146);
            canvas.drawRoundRect(inner, innerRadius, innerRadius, paint);

            if (level > 0) {
                int left = charging ? 0xFF007CA5 : level <= 20 ? 0xFFD15478 : 0xFF2F72B2;
                int right = charging ? 0xFF159E4C : level <= 20 ? 0xFF8C3658 : 0xFF6754AE;
                canvas.save();
                canvas.clipRect(inner.left, inner.top, inner.left + inner.width() * level / 100f, inner.bottom);
                paint.setShader(new LinearGradient(inner.left, 0, inner.right, 0,
                    left, right, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(inner, innerRadius, innerRadius, paint);
                paint.setShader(null);
                canvas.restore();
            }

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setColor(0xE2B8C5DA);
            canvas.drawRoundRect(outline, radius, radius, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class ChargeIcon extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mark = new Path();

        ChargeIcon(Context context) {
            super(context);
            paint.setColor(0xFFF5FAFF);
            mark.moveTo(12, 0);
            mark.lineTo(2, 12);
            mark.lineTo(8, 12);
            mark.lineTo(5, 21);
            mark.lineTo(16, 8);
            mark.lineTo(10, 8);
            mark.close();
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.save();
            canvas.scale(getWidth() / 18f, getHeight() / 21f);
            canvas.drawPath(mark, paint);
            canvas.restore();
        }
    }
}
