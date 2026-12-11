package com.rafastuffrooms.island;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.EnumMap;

final class NavigationDrawer extends FrameLayout {
    enum Destination {
        AUTOMATIC("Automático"), MULTIMEDIA("Multimídia"), GAMING("Gaming"), SHORTCUTS("Atalhos"),
        FOOTBALL("Futebol"), PC_CONTROLS("Controles do PC"), ASSISTANT("Assistente"), VOICE("Ativar voz");

        final String caption;
        Destination(String caption) { this.caption = caption; }
    }

    interface Host {
        void navigate(Destination destination);
        void close();
    }

    private static final int TEXT = 0xFFFAF7FF;
    private static final int MUTED = 0xFFC8C5DD;
    private static final int LAVENDER = 0xFFE9C1FF;
    private static final int GREEN = 0xFF7EF6B3;
    private final boolean landscape;
    private final EnumMap<Destination, Tab> tabs = new EnumMap<>(Destination.class);
    private final NeonFrame frame;
    private final FrameLayout content;
    private final FrameLayout statusSlot;
    private final TextView connection;
    private final TextView clock;
    private final TextView date;
    private HorizontalScrollView portraitTabs;
    private ValueAnimator rimAnimation;
    private Destination selected;

    NavigationDrawer(Context context, boolean landscape, Host host) {
        super(context);
        this.landscape = landscape;
        setBackground(new WaveBackground());
        setClickable(true);
        setFocusableInTouchMode(true);
        setAccessibilityPaneTitle("Menu");
        int margin = dp(landscape ? 8 : 7);
        setPadding(margin, margin, margin, margin);
        setOnApplyWindowInsetsListener((view, insets) -> {
            DisplayCutout cutout = insets.getDisplayCutout();
            int safe = dp(5);
            view.setPadding(cutout == null ? margin : Math.max(margin, cutout.getSafeInsetLeft() + safe),
                cutout == null ? margin : Math.max(margin, cutout.getSafeInsetTop() + safe),
                cutout == null ? margin : Math.max(margin, cutout.getSafeInsetRight() + safe),
                cutout == null ? margin : Math.max(margin, cutout.getSafeInsetBottom() + safe));
            return insets;
        });

        LinearLayout shell = column();
        frame = new NeonFrame(dp(landscape ? 27 : 22), dp(1.2f));
        shell.setBackground(frame);
        int inset = dp(landscape ? 8 : 7);
        shell.setPadding(inset, inset, inset, inset);
        addView(shell, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        LinearLayout header = row();
        LinearLayout.LayoutParams headerSize = new LinearLayout.LayoutParams(-1, -2);
        headerSize.bottomMargin = dp(7);
        shell.addView(header, headerSize);

        TextView close = new AccessibleButton(context);
        close.setText("‹");
        close.setTextColor(TEXT);
        close.setTextSize(31);
        close.setIncludeFontPadding(false);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Voltar ao painel");
        close.setTooltipText("Fechar menu");
        close.setFocusable(true);
        close.setBackground(actionBackground(true));
        close.setOnClickListener(view -> host.close());
        header.addView(close, new LinearLayout.LayoutParams(dp(45), dp(44)));

        LinearLayout brand = row();
        LinearLayout.LayoutParams brandSize = new LinearLayout.LayoutParams(0, -2, 1);
        brandSize.setMarginStart(dp(8));
        header.addView(brand, brandSize);
        ImageView mark = glyph(Destination.SHORTCUTS, LAVENDER);
        mark.setPadding(dp(7), dp(7), dp(7), dp(7));
        mark.setBackground(surface(11, 0xF08943CD, 0xCA303691, 0xD9B985FD));
        brand.addView(mark, new LinearLayout.LayoutParams(dp(35), dp(35)));
        LinearLayout brandCopy = column();
        LinearLayout.LayoutParams brandCopySize = new LinearLayout.LayoutParams(-2, -2);
        brandCopySize.setMarginStart(dp(7));
        brand.addView(brandCopy, brandCopySize);
        brandCopy.addView(label("Meu PC", 15, TEXT, true));
        connection = label("Offline", 10, MUTED, true);
        brandCopy.addView(connection);

        LinearLayout clockArea = row();
        LinearLayout.LayoutParams clockSize = new LinearLayout.LayoutParams(-2, -2);
        clockSize.setMarginEnd(dp(8));
        header.addView(clockArea, clockSize);
        clock = label("", landscape ? 20 : 16, TEXT, true);
        clock.setFontFeatureSettings("tnum");
        clockArea.addView(clock);
        if (landscape || getResources().getConfiguration().screenWidthDp >= 430) {
            date = label("", 12, MUTED, false);
            date.setSingleLine(true);
            LinearLayout.LayoutParams dateSize = new LinearLayout.LayoutParams(-2, -2);
            dateSize.setMarginStart(dp(8));
            clockArea.addView(date, dateSize);
        } else {
            date = null;
        }
        statusSlot = new FrameLayout(context);
        header.addView(statusSlot, new LinearLayout.LayoutParams(-2, -2));

        LinearLayout body = new LinearLayout(context);
        body.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        body.setBaselineAligned(false);
        shell.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        addTabs(body, host);
        content = new FrameLayout(context);
        content.setBackground(surface(17, 0x7A14142D, 0xA90B2037, 0x5D617DA9));
        LinearLayout.LayoutParams contentSize = new LinearLayout.LayoutParams(
            landscape ? 0 : -1, landscape ? -1 : 0, 1);
        body.addView(content, contentSize);
        update(Destination.AUTOMATIC, false, false, false, false, false);
    }

    void setContent(View view) {
        replaceChild(content, view, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    void clearContent() {
        setContent(null);
    }

    FrameLayout contentContainer() {
        return content;
    }

    void setStatusView(View view) {
        replaceChild(statusSlot, view, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
    }

    void updateClock(String time, String date) {
        if (!TextUtils.equals(clock.getText(), time)) clock.setText(time);
        if (this.date != null && !TextUtils.equals(this.date.getText(), date)) this.date.setText(date);
    }

    void update(Destination current, boolean connected, boolean hasMusic, boolean hasGame,
                boolean hasFootball, boolean voiceEnabled) {
        String status = connected ? "● Online" : "Offline";
        if (!status.contentEquals(connection.getText())) {
            connection.setText(status);
            connection.setTextColor(connected ? GREEN : MUTED);
        }
        for (Destination destination : Destination.values()) {
            boolean available = destination != Destination.MULTIMEDIA || hasMusic;
            available &= destination != Destination.GAMING || hasGame;
            available &= destination != Destination.FOOTBALL || hasFootball;
            Tab tab = tabs.get(destination);
            tab.update(destination == current, available, voiceEnabled);
        }
        if (selected != current && portraitTabs != null && tabs.containsKey(current)) {
            Tab tab = tabs.get(current);
            portraitTabs.post(() -> {
                if (selected != current || tab.getWidth() == 0) return;
                int target = tab.getLeft() - (portraitTabs.getWidth() - tab.getWidth()) / 2;
                if (ValueAnimator.areAnimatorsEnabled()) portraitTabs.smoothScrollTo(Math.max(0, target), 0);
                else portraitTabs.scrollTo(Math.max(0, target), 0);
            });
        }
        selected = current;
    }

    private void addTabs(LinearLayout body, Host host) {
        LinearLayout rail = landscape ? column() : row();
        rail.setPadding(dp(4), dp(4), dp(4), dp(4));
        if (landscape) {
            ScrollView sidebar = new ScrollView(getContext());
            sidebar.setFillViewport(true);
            sidebar.setVerticalScrollBarEnabled(false);
            sidebar.setBackground(surface(16, 0xB232205A, 0xC0101730, 0x778A64AC));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(141), -1);
            size.setMarginEnd(dp(7));
            body.addView(sidebar, size);
            sidebar.addView(rail, new ScrollView.LayoutParams(-1, -2));
        } else {
            portraitTabs = new HorizontalScrollView(getContext());
            portraitTabs.setHorizontalScrollBarEnabled(false);
            portraitTabs.setBackground(surface(15, 0xAE302050, 0xB8142546, 0x777779AF));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, -2);
            size.bottomMargin = dp(6);
            body.addView(portraitTabs, size);
            portraitTabs.addView(rail, new HorizontalScrollView.LayoutParams(-2, -2));
        }
        for (Destination destination : Destination.values()) {
            Tab tab = new Tab(destination, host);
            tabs.put(destination, tab);
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(
                landscape ? -1 : -2, dp(landscape ? 39 : 43));
            if (rail.getChildCount() > 0) {
                if (landscape) size.topMargin = dp(3);
                else size.setMarginStart(dp(4));
            }
            rail.addView(tab, size);
        }
    }

    private static void replaceChild(FrameLayout slot, View view, LayoutParams size) {
        if (view != null && view.getParent() == slot) return;
        slot.removeAllViews();
        if (view == null) return;
        if (view.getParent() instanceof ViewGroup) ((ViewGroup) view.getParent()).removeView(view);
        slot.addView(view, size);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        requestApplyInsets();
        if (isShown()) startRim();
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible && isAttachedToWindow()) startRim();
        else stopRim();
    }

    @Override protected void onDetachedFromWindow() {
        stopRim();
        super.onDetachedFromWindow();
    }

    private void startRim() {
        if (frame == null || rimAnimation != null || !ValueAnimator.areAnimatorsEnabled()) return;
        rimAnimation = ValueAnimator.ofFloat(0f, 1f, -1f, 0f);
        rimAnimation.setDuration(9800);
        rimAnimation.setRepeatCount(ValueAnimator.INFINITE);
        rimAnimation.setInterpolator(new AccelerateDecelerateInterpolator());
        rimAnimation.addUpdateListener(animation -> frame.moveLight((float) animation.getAnimatedValue()));
        rimAnimation.start();
    }

    private void stopRim() {
        if (rimAnimation == null) return;
        rimAnimation.cancel();
        rimAnimation = null;
        frame.moveLight(0f);
    }

    private RippleDrawable actionBackground(boolean active) {
        GradientDrawable fill = active
            ? surface(12, 0xE88B38C6, 0xDD3D348F, 0xD5B579FF)
            : surface(12, 0x27292146, 0x50203657, 0x357B84B2);
        return new RippleDrawable(ColorStateList.valueOf(0x55C9B5FF), fill,
            surface(12, 0xFFFFFFFF, 0xFFFFFFFF, 0));
    }

    private GradientDrawable surface(int radius, int violet, int blue, int border) {
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[] {violet, blue});
        drawable.setCornerRadius(dp(radius));
        if (border != 0) drawable.setStroke(dp(1), border);
        return drawable;
    }

    private LinearLayout row() {
        LinearLayout result = new LinearLayout(getContext());
        result.setGravity(Gravity.CENTER_VERTICAL);
        return result;
    }

    private LinearLayout column() {
        LinearLayout result = new LinearLayout(getContext());
        result.setOrientation(LinearLayout.VERTICAL);
        return result;
    }

    private TextView label(String text, int size, int color, boolean strong) {
        TextView result = new TextView(getContext());
        result.setText(text);
        result.setTextColor(color);
        result.setTextSize(size);
        result.setIncludeFontPadding(false);
        if (strong) result.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return result;
    }

    private ImageView glyph(Destination destination, int color) {
        ImageView view = new ImageView(getContext());
        view.setImageDrawable(new Glyph(destination, color));
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final class Tab extends LinearLayout {
        private final Destination destination;
        private final TextView caption;

        Tab(Destination destination, Host host) {
            super(NavigationDrawer.this.getContext());
            this.destination = destination;
            setGravity(Gravity.CENTER_VERTICAL);
            setFocusable(true);
            setPadding(dp(8), 0, dp(8), 0);
            setBackground(actionBackground(false));
            setOnClickListener(view -> host.navigate(destination));
            LinearLayout.LayoutParams icon = new LinearLayout.LayoutParams(dp(17), dp(17));
            icon.setMarginEnd(dp(6));
            addView(glyph(destination, LAVENDER), icon);
            caption = label(destination.caption, landscape ? 13 : 12, TEXT, true);
            caption.setMaxLines(2);
            caption.setEllipsize(TextUtils.TruncateAt.END);
            caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(caption, new LinearLayout.LayoutParams(landscape ? 0 : -2, -2, landscape ? 1 : 0));
        }

        void update(boolean active, boolean available, boolean voiceEnabled) {
            if (active != isSelected()) {
                setSelected(active);
                setBackground(actionBackground(active));
            }
            setEnabled(available);
            setFocusable(available);
            setAlpha(available ? 1f : .46f);
            String name = destination == Destination.VOICE && voiceEnabled ? "Desativar voz" : destination.caption;
            if (!name.contentEquals(caption.getText())) caption.setText(name);
            String description = available ? name : name + ". " + unavailableReason(destination);
            if (!TextUtils.equals(description, getContentDescription())) setContentDescription(description);
        }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.Button");
        }
    }

    private static String unavailableReason(Destination destination) {
        switch (destination) {
            case MULTIMEDIA: return "Nenhuma faixa disponível";
            case GAMING: return "Nenhum jogo ativo";
            case FOOTBALL: return "Nenhuma partida disponível";
            default: return "Indisponível";
        }
    }

    private static final class AccessibleButton extends TextView {
        AccessibleButton(Context context) { super(context); }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.Button");
        }
    }

    private static final class Glyph extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final Destination destination;

        Glyph(Destination destination, int color) {
            this.destination = destination;
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.6f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            switch (destination) {
                case MULTIMEDIA:
                    path.moveTo(9, 16);
                    path.lineTo(9, 6);
                    path.lineTo(19, 4);
                    path.lineTo(19, 14);
                    break;
                case GAMING:
                    path.moveTo(8, 6.5f);
                    path.lineTo(16, 6.5f);
                    path.cubicTo(19, 6.5f, 20.8f, 9, 21.6f, 13);
                    path.cubicTo(22.9f, 18.6f, 20.6f, 19.4f, 17.4f, 16.4f);
                    path.lineTo(15.7f, 15);
                    path.lineTo(8.2f, 15);
                    path.cubicTo(3.9f, 19.5f, 1.1f, 19, 2.4f, 13);
                    path.cubicTo(3.2f, 9, 5, 6.5f, 8, 6.5f);
                    path.close();
                    break;
                case AUTOMATIC:
                    path.moveTo(12.6f, 2.7f);
                    path.lineTo(5.4f, 13.6f);
                    path.lineTo(11.5f, 13.6f);
                    path.lineTo(10.8f, 21);
                    path.lineTo(18.6f, 10);
                    path.lineTo(12.9f, 10);
                    path.close();
                    break;
                case ASSISTANT:
                    path.moveTo(7.2f, 17.8f);
                    path.lineTo(4.5f, 20.5f);
                    path.lineTo(4.5f, 15.7f);
                    path.cubicTo(3.8f, 14.8f, 3.2f, 13.4f, 3.2f, 11.9f);
                    path.cubicTo(3.2f, 7.3f, 7.2f, 4.3f, 12.1f, 4.3f);
                    path.cubicTo(17, 4.3f, 20.8f, 7.5f, 20.8f, 11.9f);
                    path.cubicTo(20.8f, 16.5f, 17.2f, 18.9f, 12.1f, 18.9f);
                    path.cubicTo(10, 18.9f, 8.3f, 18.5f, 7.2f, 17.8f);
                    break;
                default:
                    break;
            }
        }

        @Override public void draw(Canvas canvas) {
            Rect box = getBounds();
            int saved = canvas.save();
            canvas.translate(box.left, box.top);
            canvas.scale(box.width() / 24f, box.height() / 24f);
            switch (destination) {
                case SHORTCUTS:
                    for (int y = 4; y <= 14; y += 10) {
                        for (int x = 4; x <= 14; x += 10) canvas.drawRoundRect(x, y, x + 6, y + 6, 1, 1, paint);
                    }
                    break;
                case MULTIMEDIA:
                    canvas.drawOval(4.4f, 15.2f, 9, 19, paint);
                    canvas.drawOval(14.4f, 13.2f, 19, 17, paint);
                    break;
                case GAMING:
                    canvas.drawLine(6, 11.1f, 9.6f, 11.1f, paint);
                    canvas.drawLine(7.8f, 9.3f, 7.8f, 12.9f, paint);
                    canvas.drawPoint(15.4f, 10.3f, paint);
                    canvas.drawPoint(17.7f, 12, paint);
                    break;
                case FOOTBALL:
                    canvas.drawCircle(12, 12, 8.4f, paint);
                    canvas.drawCircle(12, 12, 2.7f, paint);
                    canvas.drawLine(12, 3.6f, 12, 9.3f, paint);
                    canvas.drawLine(4, 14.7f, 9.4f, 12.9f, paint);
                    canvas.drawLine(15.6f, 19.6f, 13.2f, 14.4f, paint);
                    break;
                case PC_CONTROLS:
                    canvas.drawLine(3.5f, 6, 20.5f, 6, paint);
                    canvas.drawLine(3.5f, 12, 20.5f, 12, paint);
                    canvas.drawLine(3.5f, 18, 20.5f, 18, paint);
                    canvas.drawPoint(8, 6, paint);
                    canvas.drawLine(8, 4.2f, 8, 7.8f, paint);
                    canvas.drawLine(15.4f, 10.2f, 15.4f, 13.8f, paint);
                    canvas.drawLine(10.5f, 16.2f, 10.5f, 19.8f, paint);
                    break;
                case ASSISTANT:
                    canvas.drawPoint(8.7f, 11.9f, paint);
                    canvas.drawPoint(12, 11.9f, paint);
                    canvas.drawPoint(15.3f, 11.9f, paint);
                    break;
                case VOICE:
                    canvas.drawRoundRect(9, 3.4f, 15, 14.5f, 3, 3, paint);
                    canvas.drawArc(6.2f, 7.1f, 17.8f, 17.8f, 0, 180, false, paint);
                    canvas.drawLine(12, 17.8f, 12, 21, paint);
                    canvas.drawLine(9, 21, 15, 21, paint);
                    break;
                default:
                    break;
            }
            canvas.drawPath(path, paint);
            canvas.restoreToCount(saved);
        }

        @Override public int getIntrinsicWidth() { return 24; }
        @Override public int getIntrinsicHeight() { return 24; }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class NeonFrame extends Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF area = new RectF();
        private final Matrix shift = new Matrix();
        private final float radius;
        private LinearGradient trim;
        private float phase;

        NeonFrame(float radius, float width) {
            this.radius = radius;
            light.setStyle(Paint.Style.STROKE);
            light.setStrokeWidth(width);
        }

        @Override protected void onBoundsChange(Rect bounds) {
            area.set(bounds);
            float inset = light.getStrokeWidth() * .5f;
            area.inset(inset, inset);
            if (bounds.isEmpty()) return;
            fill.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[] {0xED27123F, 0xEA0D152D, 0xF50B2340}, null, Shader.TileMode.CLAMP));
            trim = new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[] {0xFFD973FF, 0xD5BD62FF, 0xC7768EFF, 0xFF42C8FF},
                new float[] {0, .22f, .62f, 1}, Shader.TileMode.CLAMP);
            light.setShader(trim);
            shift.setTranslate(phase * area.width() * .09f, 0);
            trim.setLocalMatrix(shift);
        }

        void moveLight(float phase) {
            this.phase = phase;
            if (trim == null) return;
            shift.setTranslate(phase * area.width() * .09f, 0);
            trim.setLocalMatrix(shift);
            invalidateSelf();
        }

        @Override public void draw(Canvas canvas) {
            canvas.drawRoundRect(area, radius, radius, fill);
            canvas.drawRoundRect(area, radius, radius, light);
        }

        @Override public void setAlpha(int alpha) {
            fill.setAlpha(alpha);
            light.setAlpha(alpha);
            invalidateSelf();
        }

        @Override public void setColorFilter(ColorFilter filter) {
            fill.setColorFilter(filter);
            light.setColorFilter(filter);
            invalidateSelf();
        }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
