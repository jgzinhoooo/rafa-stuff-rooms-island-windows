package com.rafastuffrooms.island;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONObject;

final class ShortcutsPanel extends LinearLayout {
    interface Host {
        void runAction(String action);
        void showMusic();
        void showGaming();
        void close();
    }

    private static final int TEXT = 0xFFF9F8FF;
    private static final int MUTED = 0xFFC5C3DA;
    private static final int LAVENDER = 0xFFD4AFFF;
    private static final int CYAN = 0xFF8EDCFF;
    private final TextView level;
    private final ProgressBar volumeMeter;
    private final Button quieter;
    private final Button louder;
    private final Button mute;
    private final Button print;
    private final Button record;
    private final Button music;
    private final Button gaming;
    private final TextView status;

    ShortcutsPanel(Context context, boolean landscape, Host host) {
        super(context);
        setOrientation(VERTICAL);
        setPadding(dp(landscape ? 22 : 15), dp(14), dp(landscape ? 22 : 15), dp(15));
        setBackground(surface(28, 0xEE28174C, 0xEE0E2045, 0xAA7C78DD));

        LinearLayout header = row();
        TextView heading = label("Controles do PC", landscape ? 28 : 25, TEXT, true);
        heading.setAccessibilityHeading(true);
        header.addView(heading, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        music = button("Música", "Mostrar o player de música", host::showMusic, true);
        gaming = button("Gaming", "Mostrar o painel Gaming", host::showGaming, false);
        if (landscape) {
            header.addView(music, wrapWithRightMargin(6));
            header.addView(gaming, wrapWithRightMargin(6));
        }
        header.addView(button("Voltar", "Voltar ao painel", host::close, false));
        addView(header, fill());

        LinearLayout sections = new LinearLayout(context);
        sections.setOrientation(landscape ? HORIZONTAL : VERTICAL);
        LayoutParams sectionsSize = fill();
        sectionsSize.topMargin = dp(8);
        addView(sections, sectionsSize);

        LinearLayout audio = section();
        LinearLayout audioHeader = row();
        audioHeader.addView(label("Volume do PC", 15, LAVENDER, true),
            new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        level = label("—", 17, TEXT, true);
        level.setFontFeatureSettings("tnum");
        audioHeader.addView(level);
        audio.addView(audioHeader, fill());
        volumeMeter = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
        volumeMeter.setMax(100);
        volumeMeter.setProgressTintList(ColorStateList.valueOf(LAVENDER));
        volumeMeter.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LayoutParams meterSize = new LayoutParams(LayoutParams.MATCH_PARENT, dp(6));
        meterSize.topMargin = dp(8);
        meterSize.bottomMargin = dp(7);
        audio.addView(volumeMeter, meterSize);
        LinearLayout volumeControls = row();
        quieter = button("−", "Diminuir volume do Windows", () -> host.runAction("volume_down"), false);
        louder = button("+", "Aumentar volume do Windows", () -> host.runAction("volume_up"), false);
        mute = button("Silenciar", "Silenciar o Windows", () -> host.runAction("volume_mute"), true);
        volumeControls.addView(quieter, weighted(1, 0));
        volumeControls.addView(louder, weighted(1, 6));
        volumeControls.addView(mute, weighted(2, 6));
        audio.addView(volumeControls, fill());
        sections.addView(audio, landscape ? weighted(1, 0) : fill());

        LinearLayout capture = section();
        capture.addView(label("Tela do PC", 15, CYAN, true));
        LinearLayout captureControls = row();
        print = button("Print", "Capturar a tela principal do Windows",
            () -> host.runAction("screenshot"), false);
        record = button("Iniciar/parar gravação", "Iniciar ou parar a gravação pela Xbox Game Bar",
            () -> host.runAction("record"), false);
        captureControls.addView(print, weighted(1, 0));
        captureControls.addView(record, weighted(2, 6));
        LayoutParams captureSize = fill();
        captureSize.topMargin = dp(landscape ? 12 : 7);
        capture.addView(captureControls, captureSize);
        LayoutParams sectionSize = landscape ? weighted(1, 8) : fill();
        if (!landscape) sectionSize.topMargin = dp(7);
        sections.addView(capture, sectionSize);

        if (!landscape) {
            LinearLayout navigation = row();
            navigation.addView(music, weighted(1, 0));
            navigation.addView(gaming, weighted(1, 7));
            LayoutParams navigationSize = fill();
            navigationSize.topMargin = dp(7);
            addView(navigation, navigationSize);
        }

        status = label("", 12, MUTED, false);
        status.setGravity(Gravity.CENTER);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(status, fill());
    }

    void update(JSONObject capabilities, boolean connected, boolean hasMusic, boolean hasGame,
                boolean pending, boolean unavailable) {
        JSONObject volume = capabilities == null ? null : capabilities.optJSONObject("volume");
        JSONObject screenshot = capabilities == null ? null : capabilities.optJSONObject("screenshot");
        JSONObject bar = capabilities == null ? null : capabilities.optJSONObject("gameBar");
        boolean hasVolume = connected && available(volume);
        boolean hasScreenshot = connected && available(screenshot);
        boolean hasRecording = connected && available(bar) && bar.optBoolean("captureAvailable", true);
        int reported = !hasVolume ? -1 : volume.optInt("level", -1);
        boolean muted = hasVolume && volume.optBoolean("muted");

        String levelLabel = reported < 0 || reported > 100 ? "—" : reported + "%";
        level.setText(muted ? "Mudo · " + levelLabel : levelLabel);
        volumeMeter.setProgress(reported < 0 || reported > 100 ? 0 : reported);
        mute.setText(muted ? "Reativar" : "Silenciar");
        mute.setContentDescription(muted ? "Reativar o som do Windows" : "Silenciar o Windows");
        enable(quieter, hasVolume && !pending);
        enable(louder, hasVolume && !pending);
        enable(mute, hasVolume && !pending);
        enable(print, hasScreenshot && !pending);
        enable(record, hasRecording && !pending);
        enable(music, connected && hasMusic);
        enable(gaming, connected && hasGame);

        String notice = "";
        if (!connected) notice = "Conecte o Island no Windows pelo USB.";
        else if (pending) notice = "Enviando comando…";
        else if (unavailable) notice = "O Windows não informou os atalhos disponíveis.";
        else if (capabilities == null) notice = "Consultando os atalhos disponíveis no Windows…";
        else if (capabilities.optBoolean("upgradeRequired") || volume == null || screenshot == null) {
            notice = "Atualize o Island no Windows para liberar todos os atalhos.";
        } else if (!hasVolume || !hasScreenshot || !hasRecording) {
            notice = "Alguns atalhos estão indisponíveis neste PC.";
        }
        if (!notice.contentEquals(status.getText())) status.setText(notice);
        status.setVisibility(notice.isEmpty() ? GONE : VISIBLE);
    }

    private static boolean available(JSONObject capability) {
        return capability != null && capability.optBoolean("available");
    }

    private static void enable(Button button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : .42f);
    }

    private Button button(String caption, String description, Runnable action, boolean accent) {
        Button button = new Button(getContext());
        button.setText(caption);
        button.setContentDescription(description);
        button.setAllCaps(false);
        button.setTextSize(13);
        button.setTextColor(TEXT);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setMinimumWidth(0);
        button.setMinWidth(0);
        button.setMinHeight(dp(48));
        button.setPadding(dp(9), dp(5), dp(9), dp(5));
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x47FFFFFF),
            accent ? surface(13, 0xE75D3989, 0xE7374185, 0xB19A86EE)
                : surface(13, 0xD5292053, 0xD51A3655, 0x73797EC1),
            null));
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(getContext());
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return view;
    }

    private LinearLayout section() {
        LinearLayout view = new LinearLayout(getContext());
        view.setOrientation(VERTICAL);
        view.setBackground(surface(17, 0x9820163D, 0x9F111F39, 0x6A6568AE));
        view.setPadding(dp(10), dp(9), dp(10), dp(10));
        return view;
    }

    private LinearLayout row() {
        LinearLayout view = new LinearLayout(getContext());
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private GradientDrawable surface(int radius, int first, int last, int border) {
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[] {first, last});
        drawable.setCornerRadius(dp(radius));
        drawable.setStroke(dp(1), border);
        return drawable;
    }

    private LayoutParams fill() {
        return new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
    }

    private LayoutParams weighted(float weight, int margin) {
        LayoutParams params = new LayoutParams(0, LayoutParams.WRAP_CONTENT, weight);
        params.setMarginStart(dp(margin));
        return params;
    }

    private LayoutParams wrapWithRightMargin(int margin) {
        LayoutParams params = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        params.setMarginEnd(dp(margin));
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
