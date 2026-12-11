package com.rafastuffrooms.island;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

public final class MainActivity extends Activity {
    private static final int PROTOCOL = 1;
    private static final String ENDPOINT = "http://127.0.0.1:8765/api/v" + PROTOCOL + "/state";
    private static final int BACKGROUND = 0xFF0A1010;
    private static final int SURFACE = 0xFF141F1E;
    private static final int BORDER = 0xFF283835;
    private static final int TEXT = 0xFFF4F8F3;
    private static final int MUTED = 0xFFABBAB4;
    private static final int ACCENT = 0xFFC7FA72;
    private static final int OFFLINE = 0xFFFFBF80;
    private static final int MUSIC = 0xFFD2C0FF;
    private static final int GAMING = 0xFF89DBFA;
    private static final long ROTATION_MS = 12_000;
    private static final Locale BRAZIL = new Locale("pt", "BR");

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", BRAZIL);
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("EEEE, d 'de' MMMM", BRAZIL);
    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            updateClock();
            ui.postDelayed(this, 1000);
        }
    };

    private ScheduledExecutorService polling;
    private int session;
    private boolean landscape;
    private String shownKey;
    private String shownContent;
    private String selectedGroup;
    private String selectedKey;
    private long selectedAt;
    private TextView clock;
    private TextView date;
    private TextView connection;
    private ScrollView scroll;
    private LinearLayout stage;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        createDashboard();
        showStatus("Conectando por USB", MUTED);
        showIdle();
    }

    @Override protected void onStart() {
        super.onStart();
        clockTick.run();
        int currentSession = ++session;
        polling = Executors.newSingleThreadScheduledExecutor();
        polling.scheduleWithFixedDelay(() -> refresh(currentSession), 0, 1, TimeUnit.SECONDS);
    }

    @Override protected void onStop() {
        session++;
        polling.shutdownNow();
        ui.removeCallbacks(clockTick);
        super.onStop();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) {
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    private void createDashboard() {
        LinearLayout root = column();
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[] {0xFF142321, BACKGROUND, BACKGROUND}));
        int side = dp(landscape ? 42 : 20);
        root.setPadding(side, dp(landscape ? 14 : 24), side, dp(10));

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand = label("Island", 17, TEXT, true);
        brand.setLetterSpacing(0.03f);
        bar.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        connection = label("", 12, MUTED, true);
        connection.setPadding(dp(12), dp(7), dp(12), dp(7));
        bar.addView(connection, new LinearLayout.LayoutParams(-2, -2));
        root.addView(bar);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        stage = column();
        stage.setGravity(Gravity.CENTER);
        stage.setPadding(0, dp(12), 0, dp(12));
        scroll.addView(stage, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    private void updateClock() {
        if (!"clock".equals(shownKey)) return;
        Date now = new Date();
        clock.setText(timeFormat.format(now));
        date.setText(dateFormat.format(now));
    }

    private void showIdle() {
        selectedGroup = null;
        selectedKey = null;
        if ("clock".equals(shownKey)) return;
        LinearLayout time = column();
        time.setGravity(Gravity.CENTER);
        clock = label("", landscape ? 116 : 84, TEXT, false);
        clock.setFontFeatureSettings("tnum");
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        time.addView(clock);
        date = label("", 18, ACCENT, false);
        date.setGravity(Gravity.CENTER);
        time.addView(date);
        replaceScene("clock", "", time);
        updateClock();
    }

    private void refresh(int currentSession) {
        HttpURLConnection request = null;
        try {
            request = (HttpURLConnection) new URL(ENDPOINT).openConnection(Proxy.NO_PROXY);
            request.setConnectTimeout(1800);
            request.setReadTimeout(2000);
            request.setInstanceFollowRedirects(false);
            request.setUseCaches(false);
            request.setRequestProperty("X-Island-Client", "android");
            int status = request.getResponseCode();
            if (status == 404) {
                offline(currentSession, true);
                return;
            }
            if (status != 200) throw new IOException("HTTP " + status);
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            try (InputStream input = request.getInputStream()) {
                byte[] chunk = new byte[4096];
                for (int count; (count = input.read(chunk)) != -1;) {
                    if (buffer.size() + count > 1024 * 1024) throw new IOException("Response too large");
                    buffer.write(chunk, 0, count);
                }
            }
            String content = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
            JSONObject state = new JSONObject(content);
            if (state.optInt("protocol") != PROTOCOL) {
                offline(currentSession, true);
                return;
            }
            ui.post(() -> {
                if (currentSession != session) return;
                showStatus(join("USB conectado", value(state, "version")), ACCENT);
                render(state);
            });
        } catch (IOException | org.json.JSONException error) {
            offline(currentSession, false);
        } finally {
            if (request != null) request.disconnect();
        }
    }

    private void offline(int currentSession, boolean incompatible) {
        ui.post(() -> {
            if (currentSession != session) return;
            if (incompatible) {
                showStatus("Versão incompatível", OFFLINE);
            } else {
                showStatus("Aguardando o Island", OFFLINE);
            }
            showIdle();
        });
    }

    private void render(JSONObject state) {
        JSONObject event = state.optJSONObject("event");
        if (hasScore(event)) {
            showScenes("evento", Collections.singletonList(new Scene("evento", event.toString(),
                () -> matchCard(event, eventTitle(event), eventDetail(event), true))));
            return;
        }
        String alert = value(state, "alert");
        if (!alert.isEmpty()) {
            showScenes("alerta", Collections.singletonList(new Scene("alerta", alert,
                () -> card("Alerta", alert, OFFLINE, true))));
            return;
        }

        List<Scene> matchesOnAir = new ArrayList<>();
        JSONArray matches = state.optJSONArray("matches");
        if (matches != null) {
            for (int index = 0; index < matches.length(); index++) {
                JSONObject game = matches.optJSONObject(index);
                if (!hasScore(game)) continue;
                String id = value(game, "id");
                String competition = value(game, "cup");
                String key = "placar-" + (id.isEmpty() ? index : id);
                matchesOnAir.add(new Scene(key, game.toString(),
                    () -> matchCard(game, competition.isEmpty() ? "Futebol" : competition, "", false)));
            }
        }
        if (!matchesOnAir.isEmpty()) {
            showScenes("placares", matchesOnAir);
            return;
        }

        List<Scene> activity = new ArrayList<>();
        JSONObject music = state.optJSONObject("music");
        if (!value(music, "title").isEmpty() && music.optBoolean("playing")) {
            activity.add(new Scene("musica", music.toString(), () -> musicCard(music)));
        }

        JSONObject gaming = state.optJSONObject("gaming");
        if (gaming != null && gaming.optBoolean("active")) {
            String name = value(gaming, "game");
            String stats = join(metric(gaming, "cpu", "CPU ", "%"), metric(gaming, "gpu", "GPU ", "%"),
                metric(gaming, "ram", "RAM ", "%"), metric(gaming, "fps", "", " FPS"));
            activity.add(new Scene("jogo", join(name, stats),
                () -> card(name.isEmpty() ? "Modo Gaming" : name, stats, GAMING, false)));
        }
        JSONArray devices = state.optJSONArray("devices");
        if (devices != null) {
            for (int index = 0; index < devices.length(); index++) {
                JSONObject device = devices.optJSONObject(index);
                if (device == null || ("pc".equals(value(device, "kind")) && device.optInt("battery") == 100)) {
                    continue;
                }
                String battery = metric(device, "battery", "Bateria ", "%");
                String name = value(device, "name");
                if (!battery.isEmpty()) {
                    activity.add(new Scene("bateria-" + name, battery, () -> card(name, battery, OFFLINE, false)));
                }
            }
        }
        if (activity.isEmpty()) {
            showIdle();
        } else {
            showScenes("atividade", activity);
        }
    }

    private LinearLayout musicCard(JSONObject music) {
        LinearLayout nowPlaying = card(value(music, "title"), value(music, "artist"), MUSIC, false);
        double duration = music.optDouble("length", 0);
        double position = music.optDouble("position", 0);
        if (Double.isFinite(duration) && Double.isFinite(position) && duration > 0) {
            ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            progress.setMax(1000);
            progress.setProgress((int) Math.min(1000, Math.max(0, 1000 * position / duration)));
            progress.setProgressTintList(ColorStateList.valueOf(MUSIC));
            progress.setContentDescription("Progresso da faixa");
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(8));
            params.topMargin = dp(18);
            nowPlaying.addView(progress, params);
        }
        return nowPlaying;
    }

    private static boolean hasScore(JSONObject match) {
        return match != null && match.optJSONObject("home") != null && match.optJSONObject("away") != null;
    }

    private static String eventTitle(JSONObject event) {
        JSONObject goal = event.optJSONObject("goal");
        if (goal != null) return join("Gol", value(goal, "club"));
        if (event.optBoolean("final")) return "Fim de jogo";
        if (event.optJSONObject("booking") != null) return "Cartão";
        JSONObject substitution = event.optJSONObject("substitution");
        if (substitution != null) return substitution.optBoolean("incoming") ? "Entrou" : "Saiu";
        if (event.optJSONObject("review") != null) return "Revisão do VAR";
        if (event.optBoolean("pregame")) return "Pré-jogo";
        return "Evento da partida";
    }

    private static String eventDetail(JSONObject event) {
        JSONObject goal = event.optJSONObject("goal");
        if (goal != null) return join(value(goal, "player"), value(goal, "minute"));
        JSONObject booking = event.optJSONObject("booking");
        if (booking != null) {
            String kind = value(booking, "kind");
            String color = "yellow".equals(kind) ? "Amarelo" : "red".equals(kind) ? "Vermelho"
                : "second".equals(kind) ? "Segundo amarelo" : "";
            return join(color, value(booking, "player"), value(booking, "club"), value(booking, "minute"));
        }
        JSONObject substitution = event.optJSONObject("substitution");
        if (substitution != null) {
            return join(value(substitution, "player"), value(substitution, "club"), value(substitution, "minute"));
        }
        JSONObject review = event.optJSONObject("review");
        return join(value(review, "player"), value(review, "minute"), value(review, "reason"));
    }

    private LinearLayout matchCard(JSONObject game, String title, String detail, boolean highlighted) {
        LinearLayout box = card(title, join(value(game, "stage"), value(game, "clock")), ACCENT, highlighted);
        JSONObject home = game.optJSONObject("home");
        JSONObject away = game.optJSONObject("away");
        LinearLayout score = new LinearLayout(this);
        score.setGravity(Gravity.CENTER_VERTICAL);
        score.setPadding(0, dp(12), 0, 0);
        TextView homeName = label(value(home, "name"), landscape ? 28 : 19, TEXT, true);
        TextView awayName = label(value(away, "name"), landscape ? 28 : 19, TEXT, true);
        homeName.setGravity(Gravity.END);
        homeName.setMaxLines(2);
        awayName.setMaxLines(2);
        homeName.setEllipsize(TextUtils.TruncateAt.END);
        awayName.setEllipsize(TextUtils.TruncateAt.END);
        TextView result = label(value(home, "goals") + " × " + value(away, "goals"),
            landscape ? 62 : 44, TEXT, true);
        result.setFontFeatureSettings("tnum");
        result.setPadding(dp(10), 0, dp(10), 0);
        score.addView(homeName, new LinearLayout.LayoutParams(0, -2, 1));
        score.addView(result);
        score.addView(awayName, new LinearLayout.LayoutParams(0, -2, 1));
        box.addView(score);
        if (!detail.isEmpty()) subtitle(box, detail);
        return box;
    }

    private void showStatus(String copy, int color) {
        if (copy.contentEquals(connection.getText())) return;
        connection.setText(copy);
        connection.setTextColor(color);
        connection.setBackground(background(0xFF172321, BORDER, 28));
    }

    private static final class Scene {
        final String key;
        final String content;
        final Supplier<LinearLayout> draw;

        Scene(String key, String content, Supplier<LinearLayout> draw) {
            this.key = key;
            this.content = content;
            this.draw = draw;
        }
    }

    private void showScenes(String group, List<Scene> scenes) {
        int current = -1;
        if (group.equals(selectedGroup)) {
            for (int index = 0; index < scenes.size(); index++) {
                if (scenes.get(index).key.equals(selectedKey)) {
                    current = index;
                    break;
                }
            }
        }
        long now = SystemClock.elapsedRealtime();
        if (current < 0) {
            current = 0;
            selectedAt = now;
        } else if (scenes.size() > 1 && now - selectedAt >= ROTATION_MS) {
            current = (current + 1) % scenes.size();
            selectedAt = now;
        }
        Scene selected = scenes.get(current);
        selectedGroup = group;
        selectedKey = selected.key;
        if (!selected.key.equals(shownKey) || !selected.content.equals(shownContent)) {
            replaceScene(selected.key, selected.content, selected.draw.get());
        }
    }

    private void replaceScene(String key, String content, LinearLayout view) {
        boolean changed = !key.equals(shownKey);
        stage.removeAllViews();
        stage.addView(view, new LinearLayout.LayoutParams(-1, -2));
        if (changed) {
            scroll.scrollTo(0, 0);
            if (shownKey != null && ValueAnimator.areAnimatorsEnabled()) {
                view.setAlpha(0f);
                view.animate().alpha(1f).setDuration(220).start();
            }
        }
        shownKey = key;
        shownContent = content;
    }

    private LinearLayout card(String title, String detail, int accent, boolean highlighted) {
        LinearLayout box = column();
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        int horizontal = dp(landscape ? 30 : 14);
        int vertical = dp(landscape ? 28 : 26);
        box.setPadding(horizontal, vertical, horizontal, vertical);
        GradientDrawable surface = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[] {tint(SURFACE, accent, highlighted ? 0.13f : 0.07f), SURFACE});
        surface.setStroke(dp(1), tint(BORDER, accent, highlighted ? 0.46f : 0.21f));
        surface.setCornerRadius(dp(24));
        box.setBackground(surface);
        TextView titleView = label(title, landscape ? 30 : 24, accent, true);
        titleView.setGravity(Gravity.CENTER);
        box.addView(titleView);
        if (!detail.isEmpty()) subtitle(box, detail);
        return box;
    }

    private void subtitle(LinearLayout box, String detail) {
        TextView subtitle = label(detail, 16, MUTED, false);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, dp(8), 0, 0);
        box.addView(subtitle);
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView label = new TextView(this);
        label.setIncludeFontPadding(false);
        label.setText(text);
        label.setTextSize(size);
        label.setTextColor(color);
        if (bold) label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return label;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private GradientDrawable background(int fill, int stroke, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setStroke(dp(1), stroke);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static int tint(int base, int accent, float amount) {
        float remaining = 1 - amount;
        return Color.rgb(
            Math.round(Color.red(base) * remaining + Color.red(accent) * amount),
            Math.round(Color.green(base) * remaining + Color.green(accent) * amount),
            Math.round(Color.blue(base) * remaining + Color.blue(accent) * amount));
    }

    private static String value(JSONObject object, String key) {
        return object == null || object.isNull(key) ? "" : object.optString(key, "");
    }

    private static String join(String... values) {
        StringBuilder parts = new StringBuilder();
        for (String value : values) {
            if (value.isEmpty()) continue;
            if (parts.length() > 0) parts.append(" · ");
            parts.append(value);
        }
        return parts.toString();
    }

    private static String metric(JSONObject object, String key, String prefix, String suffix) {
        double reading = object == null ? Double.NaN : object.optDouble(key);
        return Double.isFinite(reading) ? prefix + Math.round(reading) + suffix : "";
    }
}
