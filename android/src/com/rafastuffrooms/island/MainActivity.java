package com.rafastuffrooms.island;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.DoubleConsumer;
import java.util.function.Supplier;

public final class MainActivity extends Activity {
    private static final int PROTOCOL = 1;
    private static final String ORIGIN = "http://127.0.0.1:8765";
    private static final String API = "/api/v" + PROTOCOL;
    private static final int SURFACE = 0xDF101229;
    private static final int BORDER = 0xFF343654;
    private static final int TEXT = 0xFFF9F8FF;
    private static final int MUTED = 0xFFC5C3DA;
    private static final int ACCENT = 0xFFC3ADFF;
    private static final int OFFLINE = 0xFFE4BCD9;
    private static final int GAMING = 0xFF8EDCFF;
    private static final long ROTATION_MS = 12_000;
    private static final Locale BRAZIL = new Locale("pt", "BR");

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", BRAZIL);
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("EEE, d 'de' MMM", BRAZIL);
    private final SimpleDateFormat compactDateFormat = new SimpleDateFormat("EEE, dd/MM/yy", BRAZIL);
    private final BroadcastReceiver batteryEvents = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            updateBattery(intent);
        }
    };
    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            updateClock();
            updateWifi();
            ui.postDelayed(this, 1000);
        }
    };

    private ScheduledExecutorService polling;
    private ExecutorService controls;
    private ExecutorService crestRequests;
    private int session;
    private boolean landscape;
    private String shownKey;
    private String shownContent;
    private String selectedGroup;
    private String selectedKey;
    private long selectedAt;
    private TextView clock;
    private TextView date;
    private LinearLayout compactHeader;
    private TextView compactTime;
    private TextView compactDate;
    private TextView connection;
    private TextView battery;
    private Icon wifi;
    private Icon bolt;
    private BatteryFill batteryFill;
    private ConnectivityManager connectivity;
    private ScrollView scroll;
    private LinearLayout stage;
    private MusicPanel musicPanel;
    private FootballPanel footballPanel;
    private String footballContent;
    private String homeCrestPath = "";
    private String awayCrestPath = "";
    private final LruCache<String, Bitmap> crests = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String path, Bitmap bitmap) {
            return bitmap.getAllocationByteCount();
        }
    };
    private final LruCache<String, Long> crestRetryAt = new LruCache<>(48);
    private final Set<String> pendingCrests = new HashSet<>();
    private Bitmap currentArtwork;
    private String artworkPath;
    private String visibleArtworkPath;
    private long retryArtworkAt;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        connectivity = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        createDashboard();
        showStatus("Conectando por USB", MUTED);
        showIdle();
    }

    @Override protected void onStart() {
        super.onStart();
        updateBattery(registerReceiver(batteryEvents, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
        clockTick.run();
        int currentSession = ++session;
        polling = Executors.newSingleThreadScheduledExecutor();
        controls = Executors.newSingleThreadExecutor();
        crestRequests = Executors.newFixedThreadPool(2);
        polling.scheduleWithFixedDelay(() -> refresh(currentSession), 0, 1, TimeUnit.SECONDS);
    }

    @Override protected void onStop() {
        session++;
        polling.shutdownNow();
        controls.shutdownNow();
        crestRequests.shutdownNow();
        pendingCrests.clear();
        if (currentArtwork == null) artworkPath = null;
        ui.removeCallbacks(clockTick);
        unregisterReceiver(batteryEvents);
        super.onStop();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) {
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    private void createDashboard() {
        LinearLayout root = column();
        root.setBackground(new WaveBackground());
        int side = dp(landscape ? 34 : 26);
        int top = dp(landscape ? 17 : 24);
        int bottom = dp(landscape ? 13 : 19);
        root.setPadding(side, top, side, bottom);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            DisplayCutout cutout = insets.getDisplayCutout();
            if (cutout != null) {
                int extra = dp(8);
                view.setPadding(Math.max(side, cutout.getSafeInsetLeft() + extra),
                    Math.max(top, cutout.getSafeInsetTop() + extra),
                    Math.max(side, cutout.getSafeInsetRight() + extra),
                    Math.max(bottom, cutout.getSafeInsetBottom() + extra));
            } else {
                view.setPadding(side, top, side, bottom);
            }
            return insets;
        });

        root.addView(deviceStatus());
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        stage = column();
        stage.setGravity(Gravity.CENTER);
        scroll.addView(stage, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        connection = label("", 12, MUTED, true);
        root.addView(connection, new LinearLayout.LayoutParams(-2, -2));
        setContentView(root);
        root.requestApplyInsets();
    }

    private LinearLayout deviceStatus() {
        LinearLayout status = new LinearLayout(this);
        status.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        compactHeader = new LinearLayout(this);
        compactHeader.setGravity(Gravity.CENTER_VERTICAL);
        compactHeader.setVisibility(View.GONE);
        compactTime = label("", landscape ? 29 : 21, TEXT, false);
        compactTime.setFontFeatureSettings("tnum");
        compactHeader.addView(compactTime);
        TextView divider = label("│", landscape ? 22 : 16, MUTED, false);
        divider.setPadding(dp(landscape ? 8 : 5), 0, dp(landscape ? 8 : 5), 0);
        compactHeader.addView(divider);
        compactDate = label("", landscape ? 18 : 13, MUTED, false);
        compactHeader.addView(compactDate);
        status.addView(compactHeader, new LinearLayout.LayoutParams(0, -2, 1));
        wifi = new Icon(this, Icon.WIFI);
        wifi.setContentDescription("Wi-Fi conectado");
        wifi.setVisibility(View.GONE);
        LinearLayout.LayoutParams wifiSize = new LinearLayout.LayoutParams(dp(27), dp(27));
        wifiSize.rightMargin = dp(11);
        status.addView(wifi, wifiSize);

        LinearLayout capsule = new LinearLayout(this);
        capsule.setGravity(Gravity.CENTER);
        capsule.setPadding(dp(8), 0, dp(8), 0);
        capsule.setMinimumWidth(dp(76));
        batteryFill = new BatteryFill();
        capsule.setBackground(batteryFill);
        bolt = new Icon(this, Icon.BOLT);
        bolt.setVisibility(View.GONE);
        LinearLayout.LayoutParams boltSize = new LinearLayout.LayoutParams(dp(15), dp(15));
        boltSize.rightMargin = dp(3);
        capsule.addView(bolt, boltSize);
        battery = label("—", 17, TEXT, true);
        battery.setFontFeatureSettings("tnum");
        capsule.addView(battery);
        status.addView(capsule, new LinearLayout.LayoutParams(-2, dp(32)));
        return status;
    }

    private void updateBattery(Intent intent) {
        if (intent == null) return;
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        int percent = level >= 0 && scale > 0 ? Math.round(100f * level / scale) : -1;
        boolean charging = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            == BatteryManager.BATTERY_STATUS_CHARGING;
        bolt.setVisibility(charging ? View.VISIBLE : View.GONE);
        battery.setText(percent >= 0 ? percent + "%" : "—");
        battery.setContentDescription(percent >= 0
            ? "Bateria do celular, " + percent + " por cento" + (charging ? ", carregando" : "")
            : "Bateria do celular indisponível");
        batteryFill.update(percent, charging);
    }

    private void updateWifi() {
        Network active = connectivity == null ? null : connectivity.getActiveNetwork();
        NetworkCapabilities signal = active == null ? null : connectivity.getNetworkCapabilities(active);
        boolean connected = signal != null && signal.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        int visibility = connected ? View.VISIBLE : View.GONE;
        if (wifi.getVisibility() != visibility) wifi.setVisibility(visibility);
    }

    private void updateClock() {
        Date now = new Date();
        if ("clock".equals(shownKey)) {
            clock.setText(timeFormat.format(now));
            date.setText(formattedDate(dateFormat, now));
        } else if (compactHeader.getVisibility() == View.VISIBLE) {
            compactTime.setText(timeFormat.format(now));
            compactDate.setText(formattedDate(compactDateFormat, now));
        }
    }

    private static String formattedDate(SimpleDateFormat format, Date date) {
        String text = format.format(date).replace(".", "");
        return text.substring(0, 1).toUpperCase(BRAZIL) + text.substring(1);
    }

    private void showIdle() {
        selectedGroup = null;
        selectedKey = null;
        if ("clock".equals(shownKey)) return;
        LinearLayout time = column();
        time.setGravity(Gravity.START);
        int availableHeight = getResources().getConfiguration().screenHeightDp;
        int clockSize = landscape ? Math.max(64, Math.min(108, Math.round(availableHeight * 0.25f))) : 86;
        clock = label("", clockSize, TEXT, false);
        clock.setFontFeatureSettings("tnum");
        clock.setLetterSpacing(-0.035f);
        time.addView(clock);

        LinearLayout calendar = new LinearLayout(this);
        calendar.setGravity(Gravity.CENTER_VERTICAL);
        calendar.setPadding(dp(3), dp(9), 0, 0);
        int iconSize = dp(landscape ? 23 : 20);
        LinearLayout.LayoutParams calendarIcon = new LinearLayout.LayoutParams(iconSize, iconSize);
        calendarIcon.rightMargin = dp(9);
        calendar.addView(new Icon(this, Icon.CALENDAR), calendarIcon);
        date = label("", landscape ? 22 : 19, TEXT, false);
        calendar.addView(date);
        time.addView(calendar);
        replaceScene("clock", "", time);
        updateClock();
    }

    private void refresh(int currentSession) {
        HttpURLConnection request = null;
        try {
            request = openRequest(API + "/state");
            int status = request.getResponseCode();
            if (status == 404) {
                offline(currentSession, true);
                return;
            }
            if (status != 200) throw new IOException("HTTP " + status);
            String content = new String(readResponse(request, 1024 * 1024), StandardCharsets.UTF_8);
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

    private static HttpURLConnection openRequest(String path) throws IOException {
        HttpURLConnection request = (HttpURLConnection) new URL(ORIGIN + path).openConnection(Proxy.NO_PROXY);
        request.setConnectTimeout(1800);
        request.setReadTimeout(2000);
        request.setInstanceFollowRedirects(false);
        request.setUseCaches(false);
        request.setRequestProperty("X-Island-Client", "android");
        return request;
    }

    private static byte[] readResponse(HttpURLConnection request, int limit) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (InputStream input = request.getInputStream()) {
            byte[] chunk = new byte[4096];
            for (int count; (count = input.read(chunk)) != -1;) {
                if (buffer.size() + count > limit) throw new IOException("Response too large");
                buffer.write(chunk, 0, count);
            }
        }
        return buffer.toByteArray();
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
            showScenes("evento", Collections.singletonList(
                footballScene("evento", event, eventTitle(event), eventDetail(event))));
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
                matchesOnAir.add(footballScene(key, game, competition.isEmpty() ? "Futebol" : competition, ""));
            }
        }
        if (!matchesOnAir.isEmpty()) {
            showScenes("placares", matchesOnAir);
            return;
        }

        List<Scene> activity = new ArrayList<>();
        JSONObject music = state.optJSONObject("music");
        JSONObject capabilities = music == null ? null : music.optJSONObject("controls");
        if (!value(music, "title").isEmpty() && (music.optBoolean("playing")
            || "musica".equals(shownKey) || allowed(capabilities, "playPause"))) {
            String presentation = join(value(music, "track"), value(music, "title"), value(music, "artist"),
                value(music, "service"), capabilities == null ? "" : capabilities.toString());
            activity.add(new Scene("musica", presentation, () -> musicCard(music, capabilities)));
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
            if (musicPanel != null && "musica".equals(shownKey)) updateMusic(music);
        }
    }

    private LinearLayout musicCard(JSONObject music, JSONObject capabilities) {
        String track = value(music, "track");
        DoubleConsumer seek = !track.isEmpty() && allowed(capabilities, "seek")
            ? position -> sendAction("seek", track, position) : null;
        musicPanel = new MusicPanel(this, landscape, playerName(value(music, "service")),
            value(music, "title"), value(music, "artist"), music.optBoolean("playing"),
            music.optDouble("position", 0), music.optDouble("length", 0), null,
            transportAction(capabilities, "previous", track), transportAction(capabilities, "playPause", track),
            transportAction(capabilities, "next", track), transportAction(capabilities, "repeat", track), seek);
        return musicPanel;
    }

    private void updateMusic(JSONObject music) {
        musicPanel.setPlayback(music.optBoolean("playing"), music.optDouble("position", 0),
            music.optDouble("length", 0));
        musicPanel.setRepeatMode(value(music, "repeat"));
        String path = value(music, "art");
        visibleArtworkPath = path;
        loadArtwork(path);
        musicPanel.setArtwork(path.equals(artworkPath) ? currentArtwork : null);
    }

    private void loadArtwork(String path) {
        if (!path.startsWith(API + "/media/art?track=") || path.length() > 512) return;
        long now = SystemClock.elapsedRealtime();
        if (path.equals(artworkPath) && (currentArtwork != null || now < retryArtworkAt)) return;
        artworkPath = path;
        currentArtwork = null;
        retryArtworkAt = now + 15_000;
        int currentSession = session;
        polling.execute(() -> {
            Bitmap art = fetchArtwork(path);
            ui.post(() -> {
                if (currentSession != session || !path.equals(artworkPath)) return;
                currentArtwork = art;
                if (musicPanel != null && path.equals(visibleArtworkPath)) {
                    musicPanel.setArtwork(art);
                }
            });
        });
    }

    private static Bitmap fetchArtwork(String path) {
        HttpURLConnection request = null;
        try {
            request = openRequest(path);
            if (request.getResponseCode() != 200) return null;
            byte[] image = readResponse(request, 8 * 1024 * 1024);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(image, 0, image.length, options);
            if (options.outWidth <= 0 || options.outHeight <= 0) return null;
            options.inSampleSize = 1;
            while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 512) {
                options.inSampleSize *= 2;
            }
            options.inJustDecodeBounds = false;
            return BitmapFactory.decodeByteArray(image, 0, image.length, options);
        } catch (IOException error) {
            return null;
        } finally {
            if (request != null) request.disconnect();
        }
    }

    private static String playerName(String service) {
        String lower = service.toLowerCase(Locale.ROOT);
        if (lower.contains("spotify")) return "Spotify";
        if (lower.contains("youtube")) return "YouTube";
        if (lower.contains("chrome")) return "Google Chrome";
        if (lower.contains("msedge") || lower.equals("edge")) return "Microsoft Edge";
        if (lower.contains("firefox")) return "Firefox";
        if (lower.contains("vlc")) return "VLC";
        if (lower.contains("zunemusic") || lower.contains("mediaplayer")) return "Media Player";
        return "Mídia do PC";
    }

    private static boolean allowed(JSONObject capabilities, String action) {
        return capabilities != null && capabilities.optBoolean(action);
    }

    private Runnable transportAction(JSONObject capabilities, String action, String track) {
        return !track.isEmpty() && allowed(capabilities, action) ? () -> sendAction(action, track, 0) : null;
    }

    private void sendAction(String action, String track, double position) {
        if (controls == null || controls.isShutdown()) return;
        int currentSession = session;
        controls.execute(() -> {
            HttpURLConnection request = null;
            try {
                JSONObject message = new JSONObject().put("action", action).put("track", track);
                if ("seek".equals(action)) message.put("position", position);
                byte[] encoded = message.toString().getBytes(StandardCharsets.UTF_8);
                request = openRequest(API + "/media");
                request.setRequestMethod("POST");
                request.setRequestProperty("Content-Type", "application/json");
                request.setDoOutput(true);
                request.setFixedLengthStreamingMode(encoded.length);
                try (OutputStream output = request.getOutputStream()) {
                    output.write(encoded);
                }
                int response = request.getResponseCode();
                if (response != 202 && response != 409) throw new IOException("HTTP " + response);
            } catch (IOException | org.json.JSONException error) {
                ui.post(() -> {
                    if (currentSession == session) {
                        Toast.makeText(this, "O Island no Windows não recebeu o comando.",
                            Toast.LENGTH_SHORT).show();
                    }
                });
            } finally {
                if (request != null) request.disconnect();
            }
        });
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

    private Scene footballScene(String key, JSONObject match, String heading, String detail) {
        String content = match.toString();
        String home = crestPath(match.optJSONObject("home"));
        String away = crestPath(match.optJSONObject("away"));
        return new Scene(key, "", () -> {
            footballPanel = new FootballPanel(this, landscape, match, heading, detail, crests.get(home), crests.get(away));
            footballContent = content;
            return footballPanel;
        }, () -> {
            if (!content.equals(footballContent)) {
                footballPanel.setMatch(match, heading, detail);
                footballContent = content;
            }
            homeCrestPath = home;
            awayCrestPath = away;
            footballPanel.setCrests(crests.get(home), crests.get(away));
            loadCrest(home);
            loadCrest(away);
        });
    }

    private static String crestPath(JSONObject team) {
        String path = value(team, "crest");
        return path.matches(API + "/football/crest\\?id=[0-9]{1,12}") ? path : "";
    }

    private void loadCrest(String path) {
        if (path.isEmpty() || crests.get(path) != null) return;
        Long nextTry = crestRetryAt.get(path);
        if (nextTry != null && nextTry > SystemClock.elapsedRealtime()) return;
        if (!pendingCrests.add(path)) return;
        int currentSession = session;
        crestRequests.execute(() -> {
            Bitmap crest = fetchArtwork(path);
            ui.post(() -> {
                if (currentSession != session) return;
                pendingCrests.remove(path);
                if (crest == null) {
                    crestRetryAt.put(path, SystemClock.elapsedRealtime() + 15_000);
                } else {
                    crests.put(path, crest);
                    if (footballPanel != null && (path.equals(homeCrestPath) || path.equals(awayCrestPath))) {
                        footballPanel.setCrests(crests.get(homeCrestPath), crests.get(awayCrestPath));
                    }
                }
            });
        });
    }

    private void showStatus(String copy, int color) {
        if (copy.contentEquals(connection.getText())) return;
        connection.setText(copy);
        connection.setTextColor(color);
    }

    private static final class Scene {
        final String key;
        final String content;
        final Supplier<LinearLayout> draw;
        final Runnable update;

        Scene(String key, String content, Supplier<LinearLayout> draw) {
            this(key, content, draw, null);
        }

        Scene(String key, String content, Supplier<LinearLayout> draw, Runnable update) {
            this.key = key;
            this.content = content;
            this.draw = draw;
            this.update = update;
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
        if (selected.update != null) selected.update.run();
    }

    private void replaceScene(String key, String content, LinearLayout view) {
        boolean changed = !key.equals(shownKey);
        boolean idle = "clock".equals(key);
        boolean music = "musica".equals(key);
        boolean football = "evento".equals(key) || key.startsWith("placar-");
        compactHeader.setVisibility(music || football ? View.VISIBLE : View.GONE);
        if (!music) {
            musicPanel = null;
            visibleArtworkPath = null;
        }
        if (!football) {
            footballPanel = null;
            footballContent = null;
            homeCrestPath = "";
            awayCrestPath = "";
        }
        stage.setGravity(idle ? Gravity.TOP | Gravity.START : Gravity.CENTER);
        stage.setPadding(0, dp(idle ? (landscape ? 20 : 32) : 12), 0, dp(12));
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
        if (music || football) updateClock();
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

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static int tint(int base, int accent, float amount) {
        float remaining = 1 - amount;
        return Color.argb(Color.alpha(base),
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

    private static final class Icon extends View {
        static final int WIFI = 0;
        static final int CALENDAR = 1;
        static final int BOLT = 2;
        private final int kind;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arc = new RectF();
        private final Path lightning = new Path();

        Icon(Context context, int kind) {
            super(context);
            this.kind = kind;
            paint.setColor(TEXT);
            paint.setStrokeWidth(1.9f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            lightning.moveTo(14, 1);
            lightning.lineTo(4, 14);
            lightning.lineTo(11, 14);
            lightning.lineTo(9, 23);
            lightning.lineTo(20, 9);
            lightning.lineTo(13, 9);
            lightning.close();
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.save();
            canvas.scale(getWidth() / 24f, getHeight() / 24f);
            paint.setStyle(Paint.Style.STROKE);
            if (kind == WIFI) {
                arc.set(1, 4, 23, 26);
                canvas.drawArc(arc, -135, 90, false, paint);
                arc.set(5, 8, 19, 22);
                canvas.drawArc(arc, -135, 90, false, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(12, 15, 1.7f, paint);
            } else if (kind == CALENDAR) {
                canvas.drawRoundRect(3, 5, 21, 21, 2, 2, paint);
                canvas.drawLine(7, 3, 7, 7, paint);
                canvas.drawLine(17, 3, 17, 7, paint);
                canvas.drawLine(3, 10, 21, 10, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(8, 14, 1, paint);
                canvas.drawCircle(12, 14, 1, paint);
                canvas.drawCircle(16, 14, 1, paint);
                canvas.drawCircle(8, 17.5f, 1, paint);
                canvas.drawCircle(12, 17.5f, 1, paint);
            } else {
                paint.setStyle(Paint.Style.FILL);
                canvas.drawPath(lightning, paint);
            }
            canvas.restore();
        }
    }

    private static final class BatteryFill extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF outline = new RectF();
        private int percent;
        private boolean charging;

        void update(int percent, boolean charging) {
            this.percent = Math.max(0, Math.min(100, percent));
            this.charging = charging;
            invalidateSelf();
        }

        @Override public void draw(Canvas canvas) {
            outline.set(getBounds());
            float edge = outline.height() * 0.07f;
            outline.inset(edge, edge);
            float radius = outline.height() / 2;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xDB343746);
            canvas.drawRoundRect(outline, radius, radius, paint);

            canvas.save();
            canvas.clipRect(outline.left, outline.top,
                outline.left + outline.width() * percent / 100f, outline.bottom);
            paint.setColor(charging ? 0xFF137949 : percent <= 20 ? 0xFFA63D53 : 0xFF4B4277);
            canvas.drawRoundRect(outline, radius, radius, paint);
            canvas.restore();

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(edge * 2);
            paint.setColor(0xC2D9D9E5);
            canvas.drawRoundRect(outline, radius, radius, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
