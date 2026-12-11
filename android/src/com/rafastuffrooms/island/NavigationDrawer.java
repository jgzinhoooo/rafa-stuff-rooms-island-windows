package com.rafastuffrooms.island;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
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
    private final View connectionLight;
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
        int margin = dp(landscape ? 5 : 7);
        setPadding(margin, margin, margin, margin);

        LinearLayout page = column();
        addView(page, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        LinearLayout header = row();
        int headerStart = dp(landscape ? 14 : 2);
        int headerEnd = dp(landscape ? 11 : 2);
        header.setPadding(headerStart, 0, headerEnd, 0);
        page.addView(header, new LinearLayout.LayoutParams(-1, dp(landscape ? 39 : 46)));
        if (!landscape) {
            LinearLayout.LayoutParams closeSize = new LinearLayout.LayoutParams(dp(42), dp(40));
            closeSize.setMarginEnd(dp(8));
            header.addView(closeButton(host, false), closeSize);
        }
        clock = label("", landscape ? 27 : 22, TEXT, true);
        clock.setFontFeatureSettings("tnum");
        header.addView(clock);
        if (landscape || getResources().getConfiguration().screenWidthDp >= 430) {
            View divider = new View(context);
            divider.setBackgroundColor(0xBACEC5DF);
            LinearLayout.LayoutParams dividerSize = new LinearLayout.LayoutParams(dp(1.2f), dp(24));
            dividerSize.setMargins(dp(11), 0, dp(11), 0);
            header.addView(divider, dividerSize);
            date = label("", landscape ? 16 : 12, MUTED, false);
            date.setSingleLine(true);
            date.setEllipsize(TextUtils.TruncateAt.END);
            header.addView(date, new LinearLayout.LayoutParams(0, -2, 1));
        } else {
            date = null;
            header.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1));
        }
        statusSlot = new FrameLayout(context);
        header.addView(statusSlot, new LinearLayout.LayoutParams(-2, -2));

        LinearLayout shell = new LinearLayout(context);
        shell.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        shell.setBaselineAligned(false);
        int shellInset = dp(1);
        shell.setPadding(shellInset, shellInset, shellInset, shellInset);
        frame = new NeonFrame(dp(landscape ? 34 : 22), dp(1.45f));
        shell.setBackground(frame);
        shell.setClipToOutline(true);
        LinearLayout.LayoutParams shellSize = new LinearLayout.LayoutParams(-1, 0, 1);
        shellSize.topMargin = dp(landscape ? 2 : 5);
        page.addView(shell, shellSize);
        connection = label("Offline", 11, MUTED, false);
        connectionLight = new View(context);
        connectionLight.setBackground(surface(20, 0xFF81819D, 0xFF81819D, 0));
        addTabs(shell, host);
        content = new FrameLayout(context);
        int contentPad = dp(landscape ? 8 : 6);
        content.setPadding(contentPad, contentPad, contentPad, contentPad);
        LinearLayout.LayoutParams contentSize = new LinearLayout.LayoutParams(
            landscape ? 0 : -1, landscape ? -1 : 0, landscape ? .82f : 1);
        shell.addView(content, contentSize);
        setOnApplyWindowInsetsListener((view, insets) -> {
            DisplayCutout cutout = insets.getDisplayCutout();
            int safe = dp(5);
            int left = cutout == null ? margin : Math.max(margin, cutout.getSafeInsetLeft() + safe);
            int top = cutout == null ? margin : Math.max(margin, cutout.getSafeInsetTop() + safe);
            int right = cutout == null ? margin : Math.max(margin, cutout.getSafeInsetRight() + safe);
            int bottom = cutout == null ? margin : Math.max(margin, cutout.getSafeInsetBottom() + safe);
            // Extend only the frame into the landscape cutout margins. Header and content keep their safe bounds.
            int innerLeft = landscape ? left - margin : 0;
            int innerRight = landscape ? right - margin : 0;
            view.setPadding(left - innerLeft, top, right - innerRight, bottom);
            header.setPadding(headerStart + innerLeft, 0, headerEnd + innerRight, 0);
            shell.setPadding(shellInset + innerLeft, shellInset, shellInset + innerRight, shellInset);
            return insets;
        });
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
        String status = connected ? "Online" : "Offline";
        if (!status.contentEquals(connection.getText())) {
            connection.setText(status);
            int color = connected ? GREEN : 0xFF81819D;
            connectionLight.setBackground(surface(20, color, color, 0));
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
        if (landscape) {
            LinearLayout side = column();
            side.setPadding(dp(12), dp(9), dp(9), dp(8));
            side.setBackground(surface(0, 0x9F241238, 0xB80D1027, 0));
            body.addView(side, new LinearLayout.LayoutParams(0, -1, .18f));
            LinearLayout.LayoutParams brandSize = new LinearLayout.LayoutParams(-1, -2);
            brandSize.bottomMargin = dp(7);
            side.addView(brand(), brandSize);
            ScrollView sidebar = new ScrollView(getContext());
            sidebar.setVerticalScrollBarEnabled(false);
            side.addView(sidebar, new LinearLayout.LayoutParams(-1, 0, 1));
            sidebar.addView(rail, new ScrollView.LayoutParams(-1, -2));
            LinearLayout.LayoutParams closeSize = new LinearLayout.LayoutParams(-1, dp(34));
            closeSize.topMargin = dp(5);
            side.addView(closeButton(host, true), closeSize);
            View barrier = new View(getContext());
            barrier.setBackgroundColor(0x663D3866);
            body.addView(barrier, new LinearLayout.LayoutParams(dp(1), -1));
        } else {
            LinearLayout.LayoutParams brandSize = new LinearLayout.LayoutParams(-1, -2);
            brandSize.setMargins(dp(10), dp(8), dp(10), dp(4));
            body.addView(brand(), brandSize);
            rail.setPadding(dp(4), dp(3), dp(4), dp(3));
            portraitTabs = new HorizontalScrollView(getContext());
            portraitTabs.setHorizontalScrollBarEnabled(false);
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, -2);
            size.setMargins(dp(5), 0, dp(5), dp(3));
            body.addView(portraitTabs, size);
            portraitTabs.addView(rail, new HorizontalScrollView.LayoutParams(-2, -2));
        }
        Destination[] order = landscape
            ? new Destination[] {Destination.GAMING, Destination.SHORTCUTS, Destination.MULTIMEDIA,
                Destination.FOOTBALL, Destination.PC_CONTROLS, Destination.AUTOMATIC,
                Destination.ASSISTANT, Destination.VOICE}
            : Destination.values();
        for (Destination destination : order) {
            Tab tab = new Tab(destination, host);
            if (landscape) tab.setMinimumHeight(dp(30));
            tabs.put(destination, tab);
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(
                landscape ? -1 : -2, landscape ? -2 : dp(42));
            if (rail.getChildCount() > 0) {
                if (landscape) size.topMargin = dp(2);
                else size.setMarginStart(dp(4));
            }
            rail.addView(tab, size);
        }
    }

    private LinearLayout brand() {
        LinearLayout brand = row();
        ImageView mark = glyph(Destination.SHORTCUTS, TEXT);
        int iconSize = dp(landscape ? 37 : 32);
        int iconPad = dp(landscape ? 8 : 6);
        mark.setPadding(iconPad, iconPad, iconPad, iconPad);
        mark.setBackground(surface(11, 0xFFBF58EB, 0xEA3C37AC, 0xFFD1A8FF));
        brand.addView(mark, new LinearLayout.LayoutParams(iconSize, iconSize));
        LinearLayout copy = column();
        LinearLayout.LayoutParams copySize = new LinearLayout.LayoutParams(0, -2, 1);
        copySize.setMarginStart(dp(8));
        brand.addView(copy, copySize);
        copy.addView(label("Meu PC", landscape ? 16 : 14, TEXT, true));
        LinearLayout status = row();
        LinearLayout.LayoutParams statusSize = new LinearLayout.LayoutParams(-2, -2);
        statusSize.topMargin = dp(3);
        copy.addView(status, statusSize);
        LinearLayout.LayoutParams lightSize = new LinearLayout.LayoutParams(dp(6), dp(6));
        lightSize.setMarginEnd(dp(5));
        status.addView(connectionLight, lightSize);
        status.addView(connection);
        return brand;
    }

    private TextView closeButton(Host host, boolean caption) {
        TextView close = new AccessibleButton(getContext());
        close.setText(caption ? "‹  Fechar menu" : "‹");
        close.setTextColor(TEXT);
        close.setTextSize(caption ? 13 : 27);
        close.setIncludeFontPadding(false);
        close.setGravity(caption ? Gravity.START | Gravity.CENTER_VERTICAL : Gravity.CENTER);
        if (caption) close.setPadding(dp(9), 0, dp(7), 0);
        close.setContentDescription("Voltar ao painel");
        close.setTooltipText("Fechar menu");
        close.setFocusable(true);
        close.setBackground(new RippleDrawable(ColorStateList.valueOf(0x46DDC2FF),
            surface(12, 0x9B4F2A63, 0xA4232149, 0x745C4E8C), surface(12, -1, -1, 0)));
        close.setOnClickListener(view -> host.close());
        return close;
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
            ? surface(11, 0xDDA633DA, 0xBD342681, 0xEBC668FF)
            : null;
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
        private final Paint haze = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF area = new RectF();
        private final Matrix shift = new Matrix();
        private final float radius;
        private LinearGradient trim;
        private Bitmap softGlow;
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
            if (bounds.isEmpty()) {
                softGlow = null;
                return;
            }
            fill.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[] {0xED250D37, 0xF0081028, 0xF9061935}, null, Shader.TileMode.CLAMP));
            trim = new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[] {0xFFEE6EFF, 0xFFBD56FD, 0xFF7D7CFF, 0xFF439FFF, 0xFF34BAFF},
                new float[] {0, .23f, .49f, .78f, 1}, Shader.TileMode.CLAMP);
            light.setShader(trim);
            shift.setTranslate(phase * area.width() * .09f, 0);
            trim.setLocalMatrix(shift);
            softGlow = renderGlow(bounds);
        }

        private Bitmap renderGlow(Rect bounds) {
            // Cache the software blur at half resolution so the animated outline needs no GPU blur support.
            Bitmap bitmap = Bitmap.createBitmap(Math.max(1, bounds.width() / 2),
                Math.max(1, bounds.height() / 2), Bitmap.Config.ARGB_8888);
            Canvas buffer = new Canvas(bitmap);
            buffer.scale(bitmap.getWidth() / (float) bounds.width(), bitmap.getHeight() / (float) bounds.height());
            buffer.translate(-bounds.left, -bounds.top);
            Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
            glow.setStyle(Paint.Style.STROKE);
            glow.setStrokeWidth(light.getStrokeWidth() * 5.0f);
            glow.setMaskFilter(new BlurMaskFilter(light.getStrokeWidth() * 7.5f, BlurMaskFilter.Blur.NORMAL));
            glow.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.top,
                new int[] {0xF9FC4FFF, 0xCF9C3CF8, 0x896D6EFE, 0xDA2387F8, 0xF535B9FF},
                new float[] {0, .22f, .50f, .79f, 1}, Shader.TileMode.CLAMP));
            buffer.drawRoundRect(area, radius, radius, glow);
            return bitmap;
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
            if (softGlow != null) canvas.drawBitmap(softGlow, null, getBounds(), haze);
            canvas.drawRoundRect(area, radius, radius, light);
        }

        @Override public void getOutline(Outline outline) {
            if (!getBounds().isEmpty()) outline.setRoundRect(getBounds(), radius);
        }

        @Override public void setAlpha(int alpha) {
            fill.setAlpha(alpha);
            light.setAlpha(alpha);
            haze.setAlpha(alpha);
            invalidateSelf();
        }

        @Override public void setColorFilter(ColorFilter filter) {
            fill.setColorFilter(filter);
            light.setColorFilter(filter);
            haze.setColorFilter(filter);
            invalidateSelf();
        }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
