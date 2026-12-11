package com.rafastuffrooms.island;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Locale;
import java.util.function.DoubleConsumer;

final class MusicPanel extends LinearLayout {
    private static final int TEXT = 0xFFFDF9FF;
    private static final int MUTED = 0xFFBFBFD9;
    private static final int LAVENDER = 0xFFCDB5FF;
    private static final int TICKS = 1000;

    private final ImageView cover;
    private final ProgressBar progress;
    private final LinearLayout timeline;
    private final TextView elapsed;
    private final TextView duration;
    private final ImageButton toggle;
    private final ImageButton repeat;
    private final TextView controlNotice;
    private Bitmap displayedArtwork;
    private double length;
    private boolean dragging;

    MusicPanel(Context context, boolean landscape, String service, String title, String artist,
               boolean playing, double positionSeconds, double lengthSeconds, Bitmap artwork,
               Runnable previousAction, Runnable toggleAction, Runnable nextAction,
               Runnable repeatAction, DoubleConsumer seekAction) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setBackground(new GlassSurface(dp(landscape ? 34 : 28), dp(1)));
        int outer = dp(landscape ? 24 : 17);
        setPadding(outer, outer, outer, dp(landscape ? 15 : 16));

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(landscape ? HORIZONTAL : VERTICAL);
        content.setGravity(landscape ? Gravity.CENTER_VERTICAL : Gravity.CENTER_HORIZONTAL);
        addView(content, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        cover = new ImageView(context);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setBackground(gradient(GradientDrawable.Orientation.TL_BR, dp(landscape ? 25 : 22),
            0xFF301661, 0xFF151C4E));
        cover.setClipToOutline(true);
        int availableHeight = getResources().getConfiguration().screenHeightDp;
        int artworkSize = dp(landscape ? Math.max(98, Math.min(151, availableHeight * .40f)) : 160);
        content.addView(cover, new LayoutParams(artworkSize, artworkSize));
        setArtwork(artwork);

        LinearLayout details = new LinearLayout(context);
        details.setOrientation(VERTICAL);
        details.setGravity(landscape ? Gravity.START : Gravity.CENTER_HORIZONTAL);
        LayoutParams detailSize = new LayoutParams(landscape ? 0 : LayoutParams.MATCH_PARENT,
            LayoutParams.WRAP_CONTENT, landscape ? 1 : 0);
        if (landscape) detailSize.setMarginStart(dp(24));
        else detailSize.topMargin = dp(15);
        content.addView(details, detailSize);

        TextView source = label(sourceName(service), 13, LAVENDER, true);
        source.setSingleLine(true);
        source.setEllipsize(TextUtils.TruncateAt.END);
        details.addView(source);
        TextView heading = label(title, landscape ? 29 : 23, TEXT, true);
        heading.setMaxLines(2);
        heading.setEllipsize(TextUtils.TruncateAt.END);
        heading.setGravity(landscape ? Gravity.START : Gravity.CENTER);
        LayoutParams headingSize = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        headingSize.topMargin = dp(4);
        details.addView(heading, headingSize);
        if (artist != null && !artist.trim().isEmpty()) {
            TextView subtitle = label(artist, landscape ? 17 : 15, MUTED, false);
            subtitle.setMaxLines(1);
            subtitle.setEllipsize(TextUtils.TruncateAt.END);
            subtitle.setGravity(landscape ? Gravity.START : Gravity.CENTER);
            LayoutParams subtitleSize = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            subtitleSize.topMargin = dp(2);
            details.addView(subtitle, subtitleSize);
        }

        timeline = new LinearLayout(context);
        timeline.setOrientation(VERTICAL);
        LayoutParams timeSize = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        timeSize.topMargin = dp(landscape ? 14 : 12);
        details.addView(timeline, timeSize);
        if (seekAction == null) {
            progress = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
            progress.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            progress.setProgressDrawable(track());
            progress.setContentDescription("Progresso da faixa");
            timeline.addView(progress, new LayoutParams(LayoutParams.MATCH_PARENT, dp(6)));
        } else {
            SeekBar seek = new SeekBar(context);
            seek.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            seek.setProgressDrawable(track());
            seek.setThumb(thumb());
            seek.setThumbOffset(0);
            seek.setSplitTrack(false);
            seek.setPadding(0, 0, 0, 0);
            seek.setContentDescription("Posição da faixa");
            seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onStartTrackingTouch(SeekBar bar) {
                    dragging = true;
                }

                @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                    if (!fromUser) return;
                    double position = length * value / TICKS;
                    elapsed.setText(timestamp(position));
                    if (!dragging) seekAction.accept(position);
                }

                @Override public void onStopTrackingTouch(SeekBar bar) {
                    dragging = false;
                    seekAction.accept(length * bar.getProgress() / TICKS);
                }
            });
            progress = seek;
            timeline.addView(progress, new LayoutParams(LayoutParams.MATCH_PARENT, dp(25)));
        }
        progress.setMax(TICKS);
        LinearLayout times = new LinearLayout(context);
        times.setGravity(Gravity.CENTER_VERTICAL);
        LayoutParams timesSize = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        timesSize.topMargin = dp(seekAction == null ? 5 : 0);
        timeline.addView(times, timesSize);
        elapsed = label("", 12, MUTED, false);
        elapsed.setFontFeatureSettings("tnum");
        times.addView(elapsed, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        duration = label("", 12, MUTED, false);
        duration.setFontFeatureSettings("tnum");
        times.addView(duration);

        LinearLayout controls = new LinearLayout(context);
        controls.setGravity(Gravity.CENTER);
        LayoutParams controlsSize = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        controlsSize.topMargin = dp(landscape ? 16 : 12);
        if (previousAction != null || toggleAction != null || nextAction != null || repeatAction != null) {
            addView(controls, controlsSize);
        }
        addControl(controls, Icon.PREVIOUS, "Faixa anterior", previousAction, false);
        toggle = addControl(controls, Icon.PAUSE, "Pausar", toggleAction, true);
        addControl(controls, Icon.NEXT, "Próxima faixa", nextAction, false);
        repeat = addControl(controls, Icon.REPEAT, "Repetir", repeatAction, false);
        controlNotice = label("", 13, MUTED, false);
        controlNotice.setGravity(Gravity.CENTER);
        controlNotice.setVisibility(View.GONE);
        LayoutParams noticeSize = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        noticeSize.topMargin = dp(12);
        addView(controlNotice, noticeSize);
        setPlayback(playing, positionSeconds, lengthSeconds);
    }

    void setControlNotice(String message) {
        controlNotice.setText(message);
        controlNotice.setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
    }

    void setArtwork(Bitmap artwork) {
        if (cover.getDrawable() != null && displayedArtwork == artwork) return;
        displayedArtwork = artwork;
        if (artwork != null) cover.setImageBitmap(artwork);
        else cover.setImageDrawable(new ArtworkPlaceholder());
    }

    void setPlayback(boolean playing, double positionSeconds, double lengthSeconds) {
        length = Double.isFinite(lengthSeconds) && lengthSeconds > 0 ? lengthSeconds : 0;
        double position = Double.isFinite(positionSeconds) ? Math.max(0, positionSeconds) : 0;
        timeline.setVisibility(length > 0 ? View.VISIBLE : View.GONE);
        if (length > 0) {
            if (!dragging) {
                elapsed.setText(timestamp(Math.min(position, length)));
                progress.setProgress((int) Math.round(TICKS * Math.min(position, length) / length));
            }
            duration.setText(timestamp(length));
        }
        if (toggle != null) {
            String description = playing ? "Pausar" : "Reproduzir";
            if (!description.contentEquals(toggle.getContentDescription())) {
                toggle.setImageDrawable(new Glyph(playing ? Icon.PAUSE : Icon.PLAY, TEXT, false));
                toggle.setContentDescription(description);
                toggle.setTooltipText(description);
            }
        }
    }

    void setRepeatMode(String mode) {
        if (repeat == null) return;
        String value = mode == null ? "" : mode.trim().toLowerCase(Locale.ROOT);
        boolean track = value.equals("track") || value.equals("one");
        boolean all = value.equals("list") || value.equals("all");
        String description = track ? "Repetição de faixa ativada"
            : all ? "Repetição da fila ativada" : "Repetição desativada";
        if (!description.contentEquals(repeat.getContentDescription())) {
            repeat.setContentDescription(description);
            repeat.setTooltipText(description);
            repeat.setImageDrawable(new Glyph(Icon.REPEAT, track || all ? LAVENDER : TEXT, track));
        }
    }

    private ImageButton addControl(LinearLayout controls, Icon icon, String description,
                                   Runnable action, boolean primary) {
        if (action == null) return null;
        ImageButton button = new ImageButton(getContext());
        button.setImageDrawable(new Glyph(icon, TEXT, false));
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.setContentDescription(description);
        button.setTooltipText(description);
        Drawable fill = primary
            ? gradient(GradientDrawable.Orientation.TL_BR, dp(100), 0xFFB967FC, 0xFF673AD9, 0xFF3156C9)
            : null;
        if (fill != null) ((GradientDrawable) fill).setStroke(dp(1), 0xBCDFC1FF);
        Drawable mask = gradient(GradientDrawable.Orientation.TOP_BOTTOM, dp(100), Color.WHITE, Color.WHITE);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x45FFFFFF), fill, mask));
        int padding = dp(primary ? 15 : 12);
        button.setPadding(padding, padding, padding, padding);
        button.setOnClickListener(view -> action.run());
        int size = dp(primary ? 63 : 48);
        LayoutParams params = new LayoutParams(size, size);
        int space = dp(primary ? 8 : 4);
        params.setMargins(space, 0, space, 0);
        controls.addView(button, params);
        return button;
    }

    private Drawable track() {
        int radius = dp(8);
        Drawable empty = gradient(GradientDrawable.Orientation.LEFT_RIGHT, radius, 0x767473A3, 0x76758FBE);
        GradientDrawable fill = gradient(GradientDrawable.Orientation.LEFT_RIGHT, radius,
            0xFFE18CFD, 0xFF9B66F2, 0xFF728DFF);
        ClipDrawable active = new ClipDrawable(fill, Gravity.LEFT, ClipDrawable.HORIZONTAL);
        LayerDrawable result = new LayerDrawable(new Drawable[] {empty, active});
        result.setId(0, android.R.id.background);
        result.setId(1, android.R.id.progress);
        for (int index = 0; index < 2; index++) {
            result.setLayerHeight(index, dp(6));
            result.setLayerGravity(index, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL);
        }
        return result;
    }

    private Drawable thumb() {
        GradientDrawable dot = gradient(GradientDrawable.Orientation.TL_BR, dp(100),
            Color.WHITE, 0xFFDAD5FF);
        dot.setSize(dp(14), dp(14));
        return dot;
    }

    private TextView label(String value, float size, int color, boolean strong) {
        TextView label = new TextView(getContext());
        label.setText(value);
        label.setTextColor(color);
        label.setTextSize(size);
        label.setIncludeFontPadding(false);
        label.setTypeface(Typeface.create(strong ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return label;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static String timestamp(double seconds) {
        long total = (long) seconds;
        if (total >= 3600) return String.format(Locale.ROOT, "%d:%02d:%02d",
            total / 3600, total / 60 % 60, total % 60);
        return String.format(Locale.ROOT, "%d:%02d", total / 60, total % 60);
    }

    private static String sourceName(String value) {
        String service = value == null ? "" : value.trim();
        String key = service.toLowerCase(Locale.ROOT);
        if (key.contains("spotify")) return "Spotify";
        if (key.contains("youtube music")) return "YouTube Music";
        if (key.contains("youtube")) return "YouTube";
        if (key.contains("applemusic") || key.contains("apple music")) return "Apple Music";
        if (key.contains("deezer")) return "Deezer";
        if (key.contains("vlc")) return "VLC";
        if (key.contains("zunemusic") || key.contains("mediaplayer")) return "Media Player";
        if (key.endsWith(".exe") || key.contains("!") || service.length() > 30 || service.isEmpty()) {
            return "Mídia do PC";
        }
        return service;
    }

    private static GradientDrawable gradient(GradientDrawable.Orientation orientation,
                                             float radius, int... colors) {
        GradientDrawable drawable = new GradientDrawable(orientation, colors);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private enum Icon { PREVIOUS, PLAY, PAUSE, NEXT, REPEAT }

    private static final class Glyph extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final Icon icon;
        private final boolean single;

        Glyph(Icon icon, int color, boolean single) {
            this.icon = icon;
            this.single = single;
            paint.setColor(color);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override public int getIntrinsicWidth() { return 24; }
        @Override public int getIntrinsicHeight() { return 24; }

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            int save = canvas.save();
            canvas.translate(bounds.left, bounds.top);
            canvas.scale(bounds.width() / 24f, bounds.height() / 24f);
            paint.setStyle(Paint.Style.FILL);
            if (icon == Icon.PAUSE) {
                canvas.drawRoundRect(6, 4, 10, 20, 1.4f, 1.4f, paint);
                canvas.drawRoundRect(14, 4, 18, 20, 1.4f, 1.4f, paint);
            } else if (icon == Icon.REPEAT) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.8f);
                path.reset();
                path.moveTo(4, 10);
                path.cubicTo(4, 7.5f, 5.4f, 6, 8, 6);
                path.lineTo(20, 6);
                path.moveTo(17, 3);
                path.lineTo(20, 6);
                path.lineTo(17, 9);
                path.moveTo(20, 14);
                path.cubicTo(20, 16.5f, 18.6f, 18, 16, 18);
                path.lineTo(4, 18);
                path.moveTo(7, 15);
                path.lineTo(4, 18);
                path.lineTo(7, 21);
                canvas.drawPath(path, paint);
                if (single) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setTextSize(8);
                    paint.setTypeface(Typeface.DEFAULT_BOLD);
                    paint.setTextAlign(Paint.Align.CENTER);
                    canvas.drawText("1", 12, 15, paint);
                }
            } else {
                if (icon == Icon.PREVIOUS) {
                    canvas.translate(24, 0);
                    canvas.scale(-1, 1);
                }
                boolean skip = icon != Icon.PLAY;
                float left = skip ? 2.5f : 6.5f;
                float tip = skip ? 16.8f : 20;
                path.reset();
                path.moveTo(left, 4.5f);
                path.lineTo(tip, 12);
                path.lineTo(left, 19.5f);
                path.close();
                canvas.drawPath(path, paint);
                if (skip) canvas.drawRoundRect(17.6f, 4, 20.5f, 20, 1, 1, paint);
            }
            canvas.restoreToCount(save);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class ArtworkPlaceholder extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            float x = bounds.exactCenterX();
            float y = bounds.exactCenterY();
            float radius = Math.min(bounds.width(), bounds.height()) * .36f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xB2181336);
            canvas.drawCircle(x, y, radius, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1, radius * .022f));
            paint.setColor(0x677F67CB);
            canvas.drawCircle(x, y, radius * .89f, paint);
            canvas.drawCircle(x, y, radius * .72f, paint);
            canvas.drawCircle(x, y, radius * .57f, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFC299FF);
            canvas.drawCircle(x, y, radius * .29f, paint);
            paint.setColor(0xFF23184B);
            canvas.drawCircle(x, y, radius * .07f, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class GlassSurface extends Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF area = new RectF();
        private final float radius;

        GlassSurface(float radius, float border) {
            this.radius = radius;
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(border);
        }

        @Override protected void onBoundsChange(Rect bounds) {
            area.set(bounds);
            float inset = edge.getStrokeWidth() * .5f;
            area.inset(inset, inset);
            if (bounds.isEmpty()) return;
            fill.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[] {0xD6251247, 0xD4141737, 0xB218214B, 0xD90D153A},
                new float[] {0, .38f, .73f, 1}, Shader.TileMode.CLAMP));
            edge.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[] {0xC0D184F9, 0x6B9B74EA, 0xB46B9DF3, 0x9A9C71F7},
                new float[] {0, .4f, .78f, 1}, Shader.TileMode.CLAMP));
        }

        @Override public void draw(Canvas canvas) {
            canvas.drawRoundRect(area, radius, radius, fill);
            canvas.drawRoundRect(area, radius, radius, edge);
        }

        @Override public void setAlpha(int alpha) {
            fill.setAlpha(alpha);
            edge.setAlpha(alpha);
            invalidateSelf();
        }

        @Override public void setColorFilter(ColorFilter filter) {
            fill.setColorFilter(filter);
            edge.setColorFilter(filter);
            invalidateSelf();
        }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
