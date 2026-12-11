package com.rafastuffrooms.island;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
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
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

final class GamingPanel extends LinearLayout {
    interface Host {
        void openQuickControls();
        void runAction(String action);
    }

    private static final int TEXT = 0xFFFAF7FF;
    private static final int MUTED = 0xFFC6C3DD;
    private static final int VIOLET = 0xFFD68AFF;
    private static final int CYAN = 0xFF65DCFF;
    private static final int GREEN = 0xFF75F6AE;
    private static final Locale BRAZIL = new Locale("pt", "BR");

    private final boolean landscape;
    private final TextView badge;
    private final TextView game;
    private final TextView session;
    private final Meter cpu;
    private final Meter gpu;
    private final Meter ram;
    private final LinearLayout meters;
    private final LinearLayout frequency;
    private final LinearLayout fpsGroup;
    private final LinearLayout hzGroup;
    private final TextView fps;
    private final TextView hz;
    private final ActionTile quick;
    private final ActionTile thermal;
    private final ActionTile overlay;
    private final ActionTile record;
    private final ActionTile capture;
    private Host controlsHost;
    private boolean launchVantage;

    GamingPanel(Context context, boolean landscape, JSONObject gaming) {
        super(context);
        this.landscape = landscape;
        setOrientation(VERTICAL);
        setPadding(dp(landscape ? 19 : 13), dp(landscape ? 16 : 14),
            dp(landscape ? 19 : 13), dp(landscape ? 17 : 13));
        setBackground(new NeonFrame(dp(landscape ? 33 : 25), dp(1.2f)));

        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        addView(header, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        ImageView emblem = gamepad(TEXT);
        LayoutParams emblemSize = new LayoutParams(dp(landscape ? 28 : 23), dp(landscape ? 28 : 23));
        emblemSize.setMarginEnd(dp(8));
        header.addView(emblem, emblemSize);
        TextView title = label("Modo Gaming", landscape ? 23 : 20, TEXT, true);
        title.setAccessibilityHeading(true);
        header.addView(title, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        badge = label("", 12, GREEN, true);
        badge.setPadding(dp(11), dp(6), dp(11), dp(6));
        badge.setBackground(surface(18, 0x98433376, 0x9A26284E, 0x887664B8));
        header.addView(badge);

        LinearLayout body = new LinearLayout(context);
        body.setOrientation(landscape ? HORIZONTAL : VERTICAL);
        body.setBaselineAligned(false);
        LayoutParams bodySize = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        bodySize.topMargin = dp(12);
        addView(body, bodySize);

        LinearLayout identity = column();
        identity.setGravity(Gravity.CENTER_VERTICAL);
        identity.setPadding(dp(12), dp(11), dp(12), dp(11));
        identity.setBackground(surface(20, 0xB3181239, 0xCB101733, 0x796849A1));
        body.addView(identity, sectionSize(1.02f, false));
        LinearLayout identityInfo = new LinearLayout(context);
        identityInfo.setGravity(Gravity.CENTER_VERTICAL);
        identity.addView(identityInfo, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        ImageView icon = gamepad(0xFFF4D6FF);
        icon.setBackground(surface(20, 0xE15D2392, 0xEB1B396E, 0xABAA75E3));
        icon.setPadding(dp(11), dp(11), dp(11), dp(11));
        int iconSize = dp(landscape ? 64 : 57);
        identityInfo.addView(icon, new LayoutParams(iconSize, iconSize));

        LinearLayout identityCopy = column();
        identityCopy.setGravity(Gravity.CENTER_VERTICAL);
        LayoutParams identityCopySize = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1);
        identityCopySize.setMarginStart(dp(11));
        identityInfo.addView(identityCopy, identityCopySize);
        game = label("", landscape ? 22 : 20, TEXT, true);
        game.setGravity(Gravity.START);
        game.setMaxLines(2);
        game.setEllipsize(TextUtils.TruncateAt.END);
        identityCopy.addView(game, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        session = label("", 12, MUTED, false);
        LayoutParams sessionSize = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        sessionSize.topMargin = dp(5);
        identityCopy.addView(session, sessionSize);

        quick = new ActionTile("Controles rápidos", "Controles rápidos", TileIcon.GAMEPAD, false, true,
            () -> {
                if (controlsHost != null) controlsHost.openQuickControls();
            });
        LayoutParams quickSize = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        quickSize.topMargin = dp(9);
        identity.addView(quick, quickSize);

        meters = column();
        meters.setGravity(Gravity.CENTER_VERTICAL);
        body.addView(meters, sectionSize(1.22f, true));
        cpu = addMeter("CPU", VIOLET, 0xFF9561EE);
        gpu = addMeter("GPU", GREEN, 0xFF3CC79F);
        ram = addMeter("RAM", CYAN, 0xFF6B90FA);

        frequency = new LinearLayout(context);
        frequency.setOrientation(landscape ? VERTICAL : HORIZONTAL);
        frequency.setBaselineAligned(false);
        frequency.setGravity(Gravity.CENTER);
        frequency.setPadding(dp(10), dp(12), dp(10), dp(12));
        frequency.setBackground(surface(20, 0xAF13234E, 0xCF071837, 0xAD4C9DE9));
        body.addView(frequency, sectionSize(.86f, true));
        fpsGroup = frequencyGroup(frequency, "FPS do compositor");
        fps = addFrequencyNumber(fpsGroup, landscape ? 38 : 30);
        hzGroup = frequencyGroup(frequency, "Hz do monitor");
        hz = addFrequencyNumber(hzGroup, landscape ? 28 : 27);

        thermal = new ActionTile("Modo LOQ", "Selecionar modo do Lenovo LOQ", TileIcon.GAMEPAD,
            true, false, () -> {
                if (controlsHost != null) controlsHost.runAction(launchVantage ? "vantage" : "thermal");
            });
        overlay = action("Overlay", "Abrir Xbox Game Bar", TileIcon.MONITOR, "overlay", false);
        record = action("Gravar / parar", "Iniciar ou parar gravação", TileIcon.VIDEO, "record", false);
        capture = action("Capturar tela", "Capturar tela pela Xbox Game Bar", TileIcon.CAMERA, "capture", false);
        if (landscape) addActionRow(thermal, overlay, record, capture);
        else {
            addActionRow(thermal, overlay);
            addActionRow(record, capture);
        }
        setControls(null, null);
        setGaming(gaming);
    }

    void setControls(JSONObject capabilities, Host host) {
        controlsHost = host;
        boolean connected = host != null && capabilities != null;
        JSONObject thermalInfo = connected ? capabilities.optJSONObject("thermal") : null;
        JSONObject gameBar = connected ? capabilities.optJSONObject("gameBar") : null;
        JSONArray modes = thermalInfo == null ? null : thermalInfo.optJSONArray("modes");
        boolean canChangeMode = thermalInfo != null && thermalInfo.optBoolean("available")
            && modes != null && modes.length() > 0;
        boolean canUseGameBar = gameBar != null && gameBar.optBoolean("available");
        boolean canCapture = canUseGameBar
            && (!gameBar.has("captureAvailable") || gameBar.optBoolean("captureAvailable"));
        launchVantage = thermalInfo != null && !thermalInfo.optBoolean("available")
            && thermalInfo.optBoolean("vantageAvailable");
        String thermalReason = thermalInfo == null ? "" : thermalInfo.optString("reason").trim();
        String thermalStatus = connected
            ? (thermalReason.isEmpty() ? "Indisponível" : thermalReason) : "Aguardando o PC";
        if (canChangeMode) thermalStatus = thermalMode(thermalInfo.optString("mode"));
        else if (launchVantage) thermalStatus = "Abrir no Windows";
        quick.update(host != null, "");
        thermal.setPresentation(launchVantage ? "Lenovo Vantage" : "Modo LOQ",
            launchVantage ? "Abrir Lenovo Vantage no Windows" : "Selecionar modo do Lenovo LOQ");
        thermal.update(canChangeMode || launchVantage, thermalStatus);
        overlay.update(canUseGameBar, canUseGameBar ? "Xbox Game Bar"
            : connected ? "Game Bar indisponível" : "Aguardando o PC");
        record.update(canCapture, canCapture ? "Xbox Game Bar"
            : connected ? "Gravação indisponível" : "Aguardando o PC");
        capture.update(canCapture, canCapture ? "Xbox Game Bar"
            : connected ? "Captura indisponível" : "Aguardando o PC");
    }

    private static String thermalMode(String key) {
        switch (key) {
            case "quiet": return "Silencioso";
            case "balanced": return "Equilibrado";
            case "performance": return "Desempenho";
            default: return "Escolher modo";
        }
    }

    private ActionTile action(String label, String description, TileIcon icon, String command, boolean highlight) {
        return new ActionTile(label, description, icon, highlight, false, () -> {
            if (controlsHost != null) controlsHost.runAction(command);
        });
    }

    private void addActionRow(ActionTile... tiles) {
        LinearLayout row = new LinearLayout(getContext());
        row.setBaselineAligned(false);
        LayoutParams rowSize = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        rowSize.topMargin = dp(8);
        addView(row, rowSize);
        for (ActionTile tile : tiles) {
            LayoutParams size = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1);
            if (row.getChildCount() > 0) size.setMarginStart(dp(8));
            row.addView(tile, size);
        }
    }

    void setGaming(JSONObject gaming) {
        boolean active = gaming.optBoolean("active");
        setText(badge, active ? "● Ativo" : "Inativo");
        badge.setTextColor(active ? GREEN : MUTED);
        String name = gaming.optString("game", "").trim();
        setText(game, name.isEmpty() ? (active ? "Jogo em execução" : "Aguardando um jogo") : name);
        double seconds = sample(gaming, "session_sec");
        showText(session, active && seconds >= 0 ? elapsed((long) seconds) + " de sessão" : "");

        double cpuValue = sample(gaming, "cpu");
        double gpuValue = sample(gaming, "gpu");
        double ramValue = sample(gaming, "ram");
        if ((gaming.has("gpu_available") && !gaming.optBoolean("gpu_available"))
            || (gpuValue == 0 && !gaming.optBoolean("gpu_available"))) {
            gpuValue = Double.NaN;
        }
        double clock = sample(gaming, "cpu_ghz");
        double ramUsed = sample(gaming, "ram_used");
        double ramTotal = sample(gaming, "ram_total");
        cpu.update(active && gaming.has("cpu"), cpuValue,
            clock > 0 ? decimal(clock) + " GHz" : "");
        gpu.update(active && gaming.has("gpu"), gpuValue, "");
        ram.update(active && gaming.has("ram"), ramValue,
            ramUsed >= 0 && ramTotal > 0 ? decimal(ramUsed) + " de " + decimal(ramTotal) + " GiB" : "");
        meters.setVisibility(cpu.getVisibility() == GONE && gpu.getVisibility() == GONE
            && ram.getVisibility() == GONE ? GONE : VISIBLE);

        double fpsValue = sample(gaming, "fps");
        double hzValue = sample(gaming, "hz");
        boolean showFps = active && fpsValue > 0;
        boolean showHz = active && hzValue > 0;
        fpsGroup.setVisibility(showFps ? VISIBLE : GONE);
        hzGroup.setVisibility(showHz ? VISIBLE : GONE);
        frequency.setVisibility(showFps || showHz ? VISIBLE : GONE);
        if (showFps) setText(fps, Long.toString(Math.round(fpsValue)));
        if (showHz) setText(hz, Long.toString(Math.round(hzValue)));
        LayoutParams hzSize = (LayoutParams) hzGroup.getLayoutParams();
        int spacing = landscape && showFps && showHz ? dp(10) : 0;
        if (hzSize.topMargin != spacing) {
            hzSize.topMargin = spacing;
            hzGroup.setLayoutParams(hzSize);
        }
    }

    private LinearLayout frequencyGroup(LinearLayout parent, String title) {
        LinearLayout group = column();
        group.setGravity(Gravity.CENTER);
        TextView label = label(title, landscape ? 12 : 13, MUTED, true);
        label.setGravity(Gravity.CENTER);
        group.addView(label);
        parent.addView(group, new LayoutParams(landscape ? LayoutParams.MATCH_PARENT : 0,
            LayoutParams.WRAP_CONTENT, landscape ? 0 : 1));
        return group;
    }

    private TextView addFrequencyNumber(LinearLayout group, int size) {
        TextView number = label("", size, TEXT, true);
        number.setFontFeatureSettings("tnum");
        LayoutParams params = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(2);
        group.addView(number, params);
        return number;
    }

    private Meter addMeter(String name, int start, int end) {
        Meter meter = new Meter(name, start, end);
        LayoutParams size = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        if (meters.getChildCount() > 0) size.topMargin = dp(6);
        meters.addView(meter, size);
        return meter;
    }

    private LayoutParams sectionSize(float weight, boolean afterFirst) {
        LayoutParams size = new LayoutParams(landscape ? 0 : LayoutParams.MATCH_PARENT,
            landscape ? LayoutParams.MATCH_PARENT : LayoutParams.WRAP_CONTENT, landscape ? weight : 0);
        if (afterFirst) {
            if (landscape) size.setMarginStart(dp(8));
            else size.topMargin = dp(8);
        }
        return size;
    }

    private LinearLayout column() {
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(VERTICAL);
        return box;
    }

    private TextView label(String text, int size, int color, boolean strong) {
        TextView label = new TextView(getContext());
        label.setIncludeFontPadding(false);
        label.setText(text);
        label.setTextColor(color);
        label.setTextSize(size);
        if (strong) label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return label;
    }

    private ImageView gamepad(int color) {
        ImageView image = new ImageView(getContext());
        image.setImageDrawable(new Controller(color));
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return image;
    }

    private GradientDrawable surface(int radius, int start, int end, int border) {
        GradientDrawable fill = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[] {start, end});
        fill.setCornerRadius(dp(radius));
        if (border != 0) fill.setStroke(dp(1), border);
        return fill;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static void setText(TextView view, String value) {
        if (!TextUtils.equals(view.getText(), value)) view.setText(value);
    }

    private static void showText(TextView view, String value) {
        setText(view, value);
        view.setVisibility(value.isEmpty() ? GONE : VISIBLE);
    }

    private static double sample(JSONObject object, String key) {
        double value = object.optDouble(key, Double.NaN);
        return Double.isFinite(value) && value >= 0 ? value : Double.NaN;
    }

    private static String decimal(double value) {
        double rounded = Math.round(value * 10) / 10.0;
        return String.format(BRAZIL, rounded == Math.floor(rounded) ? "%.0f" : "%.1f", rounded);
    }

    private static String elapsed(long seconds) {
        long hours = seconds / 3600;
        return hours > 0
            ? String.format(Locale.ROOT, "%d:%02d:%02d", hours, seconds / 60 % 60, seconds % 60)
            : String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }

    private enum TileIcon { GAMEPAD, MONITOR, VIDEO, CAMERA, CHEVRON }

    private final class ActionTile extends LinearLayout {
        private String description;
        private final TextView title;
        private final TextView detail;

        ActionTile(String text, String description, TileIcon icon, boolean highlight, boolean chevron,
                   Runnable action) {
            super(GamingPanel.this.getContext());
            this.description = description;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(10), dp(8), dp(10), dp(8));
            setMinimumHeight(dp(chevron ? 46 : 60));
            setFocusable(true);
            setOnClickListener(view -> action.run());
            Drawable finish = highlight ? surface(17, 0xC43F2080, 0xB92C3880, 0xC18469E6)
                : surface(17, 0xB0261D46, 0xBA14264D, 0x7D686EA5);
            Drawable mask = surface(17, 0xFFFFFFFF, 0xFFFFFFFF, 0);
            setBackground(new RippleDrawable(ColorStateList.valueOf(0x4DB8A2FF), finish, mask));
            addView(buttonIcon(icon, highlight ? 0xFFF0C2FF : 0xFFDBDAF4),
                new LayoutParams(dp(landscape ? 25 : 22), dp(landscape ? 25 : 22)));

            LinearLayout copy = column();
            LayoutParams copySize = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1);
            copySize.setMarginStart(dp(8));
            addView(copy, copySize);
            title = label(text, landscape ? 13 : 12, TEXT, true);
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            copy.addView(title);
            detail = label("", 11, MUTED, false);
            detail.setMaxLines(2);
            detail.setEllipsize(TextUtils.TruncateAt.END);
            detail.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LayoutParams detailSize = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            detailSize.topMargin = dp(3);
            copy.addView(detail, detailSize);
            if (chevron) addView(buttonIcon(TileIcon.CHEVRON, TEXT), new LayoutParams(dp(15), dp(15)));
        }

        void setPresentation(String text, String description) {
            setText(title, text);
            this.description = description;
        }

        void update(boolean enabled, String status) {
            setEnabled(enabled);
            setAlpha(enabled ? 1f : .62f);
            showText(detail, status);
            String access = status.isEmpty() ? description : description + ". " + status;
            if (!TextUtils.equals(getContentDescription(), access)) setContentDescription(access);
        }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.Button");
        }
    }

    private ImageView buttonIcon(TileIcon icon, int color) {
        if (icon == TileIcon.GAMEPAD) return gamepad(color);
        ImageView image = new ImageView(getContext());
        image.setImageDrawable(new ActionGlyph(icon, color));
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return image;
    }

    private static final class ActionGlyph extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path outline = new Path();
        private final TileIcon icon;

        ActionGlyph(TileIcon icon, int color) {
            this.icon = icon;
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.7f);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeCap(Paint.Cap.ROUND);
            switch (icon) {
                case MONITOR:
                    outline.moveTo(12, 16);
                    outline.lineTo(12, 20);
                    outline.moveTo(7.7f, 20);
                    outline.lineTo(16.3f, 20);
                    break;
                case VIDEO:
                    outline.moveTo(15.5f, 9);
                    outline.lineTo(21.5f, 6.8f);
                    outline.lineTo(21.5f, 17.2f);
                    outline.lineTo(15.5f, 15);
                    break;
                case CHEVRON:
                    outline.moveTo(9, 5.5f);
                    outline.lineTo(15, 12);
                    outline.lineTo(9, 18.5f);
                    break;
                default:
                    break;
            }
        }

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            int save = canvas.save();
            canvas.translate(bounds.left, bounds.top);
            canvas.scale(bounds.width() / 24f, bounds.height() / 24f);
            switch (icon) {
                case MONITOR:
                    canvas.drawRoundRect(2.8f, 5f, 21.2f, 16, 1.5f, 1.5f, paint);
                    break;
                case VIDEO:
                    canvas.drawRoundRect(2.5f, 6.5f, 15.5f, 17.5f, 1.9f, 1.9f, paint);
                    break;
                case CAMERA:
                    canvas.drawRoundRect(2.5f, 6.3f, 21.5f, 18.5f, 2, 2, paint);
                    canvas.drawCircle(12, 12.5f, 3.1f, paint);
                    canvas.drawLine(8.7f, 3.8f, 15.3f, 3.8f, paint);
                    break;
                default:
                    break;
            }
            canvas.drawPath(outline, paint);
            canvas.restoreToCount(save);
        }

        @Override public int getIntrinsicWidth() { return 24; }
        @Override public int getIntrinsicHeight() { return 24; }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private final class Meter extends LinearLayout {
        private final String name;
        private final TextView value;
        private final TextView details;
        private final ProgressBar bar;

        Meter(String name, int start, int end) {
            super(GamingPanel.this.getContext());
            this.name = name;
            setOrientation(VERTICAL);
            setPadding(dp(10), dp(8), dp(10), dp(8));
            setBackground(surface(15, 0xA8281C54, 0xAC112747, 0x735D62A3));
            LinearLayout row = new LinearLayout(getContext());
            row.setGravity(Gravity.CENTER_VERTICAL);
            addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            TextView title = label(name, 13, MUTED, true);
            row.addView(title, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
            value = label("", 16, TEXT, true);
            value.setFontFeatureSettings("tnum");
            row.addView(value);

            details = label("", 10, MUTED, false);
            details.setMaxLines(1);
            details.setEllipsize(TextUtils.TruncateAt.END);
            LayoutParams detailSize = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            detailSize.topMargin = dp(2);
            addView(details, detailSize);

            bar = new ProgressBar(getContext(), null, android.R.attr.progressBarStyleHorizontal);
            bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            Drawable track = surface(9, 0xFF352E57, 0xFF223957, 0);
            Drawable fill = surface(9, start, end, 0);
            LayerDrawable colors = new LayerDrawable(new Drawable[] {
                track, new ClipDrawable(fill, Gravity.LEFT, ClipDrawable.HORIZONTAL)
            });
            colors.setId(0, android.R.id.background);
            colors.setId(1, android.R.id.progress);
            bar.setProgressDrawable(colors);
            bar.setMax(100);
            LayoutParams barSize = new LayoutParams(LayoutParams.MATCH_PARENT, dp(5));
            barSize.topMargin = dp(5);
            addView(bar, barSize);
        }

        void update(boolean visible, double percent, String description) {
            setVisibility(visible ? VISIBLE : GONE);
            if (!visible) return;
            boolean available = percent >= 0 && percent <= 100;
            String measurement = available ? Math.round(percent) + "%" : "—";
            setText(value, measurement);
            value.setContentDescription(available ? measurement : name + " sem leitura");
            showText(details, description);
            bar.setVisibility(available ? VISIBLE : GONE);
            if (available) bar.setProgress((int) Math.round(percent), isLaidOut());
        }
    }

    private static final class Controller extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shell = new Path();

        Controller(int color) {
            paint.setColor(color);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(1.6f);
            shell.moveTo(7.3f, 6f);
            shell.lineTo(16.7f, 6f);
            shell.cubicTo(19, 6, 20.6f, 8.3f, 21.5f, 11.5f);
            shell.lineTo(22.1f, 15.2f);
            shell.cubicTo(22.6f, 17.8f, 20.4f, 18.5f, 18.9f, 17.1f);
            shell.lineTo(16.4f, 14.8f);
            shell.lineTo(7.6f, 14.8f);
            shell.lineTo(5.1f, 17.1f);
            shell.cubicTo(3.6f, 18.5f, 1.4f, 17.8f, 1.9f, 15.2f);
            shell.lineTo(2.5f, 11.5f);
            shell.cubicTo(3.4f, 8.3f, 5, 6, 7.3f, 6);
            shell.close();
        }

        @Override public void draw(Canvas canvas) {
            Rect area = getBounds();
            int save = canvas.save();
            canvas.translate(area.left, area.top);
            canvas.scale(area.width() / 24f, area.height() / 24f);
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawPath(shell, paint);
            canvas.drawLine(6.4f, 10.7f, 10.2f, 10.7f, paint);
            canvas.drawLine(8.3f, 8.8f, 8.3f, 12.6f, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(15.5f, 9.7f, .9f, paint);
            canvas.drawCircle(17.9f, 11.8f, .9f, paint);
            canvas.restoreToCount(save);
        }

        @Override public int getIntrinsicWidth() { return 24; }
        @Override public int getIntrinsicHeight() { return 24; }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class NeonFrame extends Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF area = new RectF();
        private final float radius;

        NeonFrame(float radius, float width) {
            this.radius = radius;
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(width);
        }

        @Override protected void onBoundsChange(Rect bounds) {
            area.set(bounds);
            float inset = rim.getStrokeWidth() * .5f;
            area.inset(inset, inset);
            if (bounds.isEmpty()) return;
            fill.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[] {0xE52E154E, 0xE4111232, 0xE512284E, 0xEC081A38},
                new float[] {0, .38f, .73f, 1}, Shader.TileMode.CLAMP));
            rim.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[] {0xFFDB77FF, 0xC4986CFE, 0xCE78A4FF, 0xFF49CDFB},
                null, Shader.TileMode.CLAMP));
        }

        @Override public void draw(Canvas canvas) {
            canvas.drawRoundRect(area, radius, radius, fill);
            canvas.drawRoundRect(area, radius, radius, rim);
        }

        @Override public void setAlpha(int alpha) {
            fill.setAlpha(alpha);
            rim.setAlpha(alpha);
            invalidateSelf();
        }

        @Override public void setColorFilter(ColorFilter filter) {
            fill.setColorFilter(filter);
            rim.setColorFilter(filter);
            invalidateSelf();
        }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
