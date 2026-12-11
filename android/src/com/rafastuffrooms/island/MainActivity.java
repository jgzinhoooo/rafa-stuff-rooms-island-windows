package com.rafastuffrooms.island;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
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
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.DoubleConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.rafastuffrooms.island.NavigationDrawer.Destination;

public final class MainActivity extends Activity {
    private static final int PROTOCOL = 1;
    private static final int VOICE_PERMISSION = 36;
    private static final String SELECTED_GAME_KEY = "selectedGame";
    private static final String GAME_VIEW_KEY = "selectedGameGaming";
    private static final String SHORTCUTS_OPEN_KEY = "shortcutsOpen";
    private static final String PC_CONTROLS_OPEN_KEY = "pcControlsOpen";
    private static final String DRAWER_PREVIEW_KEY = "drawerPreview";
    private static final String INTRO_TRACK_KEY = "introTrack";
    private static final String INTRO_PENDING_KEY = "introPending";
    private static final String ORIGIN = "http://127.0.0.1:8765";
    private static final String API = "/api/v" + PROTOCOL;
    private static final int SURFACE = 0xDF101229;
    private static final int BORDER = 0xFF343654;
    private static final int TEXT = 0xFFF9F8FF;
    private static final int MUTED = 0xFFC5C3DA;
    private static final int ACCENT = 0xFFC3ADFF;
    private static final int OFFLINE = 0xFFE4BCD9;
    private static final long ROTATION_MS = 12_000;
    private static final double IDLE_SECONDS = 60;
    private static final long MEDIA_GAP_GRACE_MS = 2200;
    private static final long ASSISTANT_SETTINGS_REFRESH_MS = 2500;
    private static final long GAMING_CONTROLS_REFRESH_MS = 5000;
    private static final long LAUNCHER_REFRESH_MS = 6000;
    private static final long DUPLICATE_LAUNCH_MS = 900;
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
    private ExecutorService gamingRequests;
    private ExecutorService launcherRequests;
    private ExecutorService crestRequests;
    private ExecutorService assistantRequests;
    private ExecutorService assistantSettingsRequests;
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
    private TextView voiceIndicator;
    private Icon wifi;
    private NeonBatteryCapsule battery;
    private NeonBatteryCapsule drawerBattery;
    private int batteryPercent = -1;
    private boolean charging;
    private ConnectivityManager connectivity;
    private ScrollView scroll;
    private FrameLayout screens;
    private LinearLayout dashboard;
    private LinearLayout stage;
    private FrameLayout activityRoot;
    private LinearLayout shell;
    private NavigationDrawer navigationDrawer;
    private Destination drawerPreview;
    private View drawerContent;
    private boolean mediaTouchActive;
    private long mediaHoldUntil;
    private String introTrack = "";
    private boolean introPending;
    private JSONObject latestPcState;
    private JSONObject observedMusic;
    private long lastMediaSnapshotAt;
    private AssistantSession assistantSession = new AssistantSession();
    private AssistantPanel assistantPanel;
    private boolean assistantBusy;
    private boolean assistantSettingsInFlight;
    private boolean assistantSettingsKnown;
    private long nextAssistantSettingsAt;
    private int assistantSettingsRevision;
    private String pendingAssistantMessage;
    private String pendingVoiceQuery;
    private IslandVoice voice;
    private IslandVoice.State voiceState = IslandVoice.State.OFF;
    private boolean resumed;
    private String voiceStatus = "";
    private MusicPanel musicPanel;
    private GamingPanel gamingPanel;
    private ShortcutsPanel shortcutsPanel;
    private LauncherShortcutsPanel launcherPanel;
    private boolean shortcutsOpen;
    private boolean pcControlsOpen;
    private JSONArray launcherItems;
    private final JSONArray emptyLauncherItems = new JSONArray();
    private final Map<String, String> launcherItemsById = new HashMap<>();
    private boolean launcherCatalogInFlight;
    private boolean launcherLaunchPending;
    private boolean launcherUpgradeRequired;
    private String launcherError = "";
    private long nextLauncherRefreshAt;
    private int launcherConnection;
    private String lastLauncherId = "";
    private long lastLauncherTapAt;
    private final LruCache<String, Bitmap> launcherIcons = new LruCache<String, Bitmap>(4 * 1024 * 1024) {
        @Override protected int sizeOf(String path, Bitmap bitmap) {
            return bitmap.getAllocationByteCount();
        }
    };
    private final Set<String> pendingLauncherIcons = new HashSet<>();
    private String selectedGame;
    private boolean selectedGameGaming;
    private JSONObject gamingCapabilities;
    private boolean gamingControlsUnavailable;
    private boolean gamingSettingsInFlight;
    private boolean gamingActionPending;
    private long nextGamingSettingsAt;
    private final GamingPanel.Host gamingHost = new GamingPanel.Host() {
        @Override public void openQuickControls() { showGameControls(); }
        @Override public void runAction(String action) { runGamingAction(action); }
    };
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
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        connectivity = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        Object retained = getLastNonConfigurationInstance();
        if (retained instanceof AssistantSession) assistantSession = (AssistantSession) retained;
        if (saved != null) {
            selectedGame = saved.getString(SELECTED_GAME_KEY);
            selectedGameGaming = saved.getBoolean(GAME_VIEW_KEY);
            shortcutsOpen = saved.getBoolean(SHORTCUTS_OPEN_KEY);
            pcControlsOpen = saved.getBoolean(PC_CONTROLS_OPEN_KEY);
            introTrack = saved.getString(INTRO_TRACK_KEY, "");
            introPending = saved.getBoolean(INTRO_PENDING_KEY);
        }
        createDashboard();
        voice = new IslandVoice(this, new IslandVoice.Callback() {
            @Override public void onRequest(String text) { onVoiceRequest(text); }
            @Override public void onStatus(IslandVoice.State state) { onVoiceStatus(state); }
        });
        updateVoiceEntry();
        showStatus("Conectando por USB", MUTED);
        showDashboard();
        if (assistantSession.open) openAssistant();
        if (saved != null) {
            String preview = saved.getString(DRAWER_PREVIEW_KEY);
            if (preview != null) openDrawer(Destination.valueOf(preview));
        }
    }

    @Override protected void onStart() {
        super.onStart();
        updateBattery(registerReceiver(batteryEvents, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
        clockTick.run();
        int currentSession = ++session;
        polling = Executors.newSingleThreadScheduledExecutor();
        controls = Executors.newSingleThreadExecutor();
        gamingRequests = Executors.newSingleThreadExecutor();
        launcherRequests = Executors.newFixedThreadPool(2);
        crestRequests = Executors.newFixedThreadPool(2);
        assistantRequests = Executors.newSingleThreadExecutor();
        assistantSettingsRequests = Executors.newSingleThreadExecutor();
        polling.scheduleWithFixedDelay(() -> refresh(currentSession), 0, 1, TimeUnit.SECONDS);
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        syncVoice();
        syncAssistantSettings(true);
    }

    @Override protected void onPause() {
        resumed = false;
        mediaTouchActive = false;
        syncVoice();
        super.onPause();
    }

    @Override protected void onStop() {
        session++;
        polling.shutdownNow();
        controls.shutdownNow();
        gamingRequests.shutdownNow();
        launcherRequests.shutdownNow();
        crestRequests.shutdownNow();
        assistantRequests.shutdownNow();
        assistantSettingsRequests.shutdownNow();
        assistantBusy = false;
        assistantSettingsInFlight = false;
        gamingSettingsInFlight = false;
        gamingActionPending = false;
        gamingCapabilities = null;
        gamingControlsUnavailable = false;
        clearLauncherCatalog();
        nextGamingSettingsAt = 0;
        markAssistantDisconnected();
        if (assistantPanel != null) {
            refreshAssistantMessages();
            assistantPanel.setBusy(false);
            if (pendingAssistantMessage != null) {
                assistantSession.interruptedDraft = pendingAssistantMessage;
                assistantPanel.setDraft(pendingAssistantMessage);
                assistantPanel.setError("O pedido anterior foi interrompido.");
            }
        }
        pendingAssistantMessage = null;
        pendingVoiceQuery = null;
        pendingCrests.clear();
        if (currentArtwork == null) artworkPath = null;
        ui.removeCallbacks(clockTick);
        unregisterReceiver(batteryEvents);
        super.onStop();
    }

    @Override public Object onRetainNonConfigurationInstance() {
        return assistantSession;
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (selectedGame != null) {
            outState.putString(SELECTED_GAME_KEY, selectedGame);
            outState.putBoolean(GAME_VIEW_KEY, selectedGameGaming);
        }
        outState.putBoolean(SHORTCUTS_OPEN_KEY, shortcutsOpen);
        outState.putBoolean(PC_CONTROLS_OPEN_KEY, pcControlsOpen);
        outState.putString(INTRO_TRACK_KEY, introTrack);
        outState.putBoolean(INTRO_PENDING_KEY, introPending);
        if (navigationDrawer != null && drawerPreview != null) {
            outState.putString(DRAWER_PREVIEW_KEY, drawerPreview.name());
        }
    }

    @Override public void onBackPressed() {
        if (navigationDrawer != null) closeDrawer();
        else if (assistantVisible()) closeAssistant();
        else if (shortcutsOpen || selectedGame != null) navigateTo(Destination.AUTOMATIC);
        else super.onBackPressed();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            Rect visible = new Rect();
            mediaTouchActive = musicPanel != null && musicPanel.isShown()
                && musicPanel.getGlobalVisibleRect(visible)
                && visible.contains(Math.round(event.getRawX()), Math.round(event.getRawY()));
        }
        boolean handled = super.dispatchTouchEvent(event);
        if (mediaTouchActive && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)) {
            mediaTouchActive = false;
            mediaHoldUntil = SystemClock.elapsedRealtime() + ROTATION_MS;
        }
        return handled;
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != VOICE_PERMISSION) return;
        if (results.length == 0 || results[0] != PackageManager.PERMISSION_GRANTED) {
            assistantSession.voiceEnabled = false;
            voiceStatus = "Permissão de microfone não concedida.";
            Toast.makeText(this, voiceStatus, Toast.LENGTH_SHORT).show();
        }
        syncVoice();
        updateVoiceEntry();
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
        dashboard = root;
        root.setBackground(new WaveBackground());
        int side = dp(landscape ? 34 : 26);
        int top = dp(landscape ? 17 : 24);
        root.setPadding(side, top, side, 0);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            DisplayCutout cutout = insets.getDisplayCutout();
            if (cutout != null) {
                int extra = dp(8);
                view.setPadding(Math.max(side, cutout.getSafeInsetLeft() + extra),
                    Math.max(top, cutout.getSafeInsetTop() + extra),
                    Math.max(side, cutout.getSafeInsetRight() + extra), 0);
            } else {
                view.setPadding(side, top, side, 0);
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
        screens = new FrameLayout(this);
        screens.addView(root, new FrameLayout.LayoutParams(-1, -1));
        shell = column();
        shell.setBackgroundColor(0xFF0B1026);
        shell.addView(screens, new LinearLayout.LayoutParams(-1, 0, 1));
        shell.addView(createFooter(side), new LinearLayout.LayoutParams(-1, -2));
        activityRoot = new FrameLayout(this);
        activityRoot.addView(shell, new FrameLayout.LayoutParams(-1, -1));
        setContentView(activityRoot);
        activityRoot.requestApplyInsets();
    }

    private LinearLayout createFooter(int side) {
        LinearLayout footer = new LinearLayout(this);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(side, dp(3), side, dp(5));
        footer.setOnApplyWindowInsetsListener((view, insets) -> {
            DisplayCutout cutout = insets.getDisplayCutout();
            int extra = dp(8);
            view.setPadding(cutout == null ? side : Math.max(side, cutout.getSafeInsetLeft() + extra),
                dp(3), cutout == null ? side : Math.max(side, cutout.getSafeInsetRight() + extra),
                cutout == null ? dp(5) : Math.max(dp(5), cutout.getSafeInsetBottom() + extra));
            return insets;
        });
        LinearLayout status = column();
        connection = label("", 12, MUTED, true);
        connection.setSingleLine(true);
        connection.setEllipsize(TextUtils.TruncateAt.END);
        status.addView(connection);
        voiceIndicator = label("", 12, ACCENT, true);
        voiceIndicator.setSingleLine(true);
        voiceIndicator.setEllipsize(TextUtils.TruncateAt.END);
        voiceIndicator.setVisibility(View.GONE);
        status.addView(voiceIndicator);
        footer.addView(status, new LinearLayout.LayoutParams(0, -2, 1));

        TextView menu = label(">", 22, TEXT, true);
        GradientDrawable surface = new GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT, new int[] {0xE04C346F, 0xE027397B});
        surface.setCornerRadius(dp(14));
        surface.setStroke(dp(1), 0xA0928CE1);
        menu.setBackground(surface);
        menu.setContentDescription("Abrir menu");
        menu.setGravity(Gravity.CENTER);
        menu.setFocusable(true);
        menu.setOnClickListener(view -> openDrawer(Destination.SHORTCUTS));
        LinearLayout.LayoutParams menuSize = new LinearLayout.LayoutParams(dp(44), dp(44));
        menuSize.setMarginStart(dp(8));
        footer.addView(menu, menuSize);
        return footer;
    }

    private void openDrawer(Destination preview) {
        if (navigationDrawer != null) return;
        View focused = getCurrentFocus();
        InputMethodManager keyboard = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (focused != null && keyboard != null) keyboard.hideSoftInputFromWindow(focused.getWindowToken(), 0);
        drawerPreview = preview;
        navigationDrawer = new NavigationDrawer(this, landscape, new NavigationDrawer.Host() {
            @Override public void navigate(Destination destination) { navigateTo(destination); }
            @Override public void close() { closeDrawer(); }
        });
        drawerBattery = new NeonBatteryCapsule(this);
        drawerBattery.update(batteryPercent, charging);
        navigationDrawer.setStatusView(drawerBattery);
        activityRoot.addView(navigationDrawer, new FrameLayout.LayoutParams(-1, -1));
        shell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        updateAssistantVisibility(latestPcState);
        if (!assistantVisible()) showDashboard();
        attachDrawerContent();
        updateDrawer();
        updateClock();
        navigationDrawer.requestApplyInsets();
    }

    private void attachDrawerContent() {
        if (navigationDrawer == null) return;
        if (launcherPanel != null) launcherPanel.setEmbedded(true);
        View content = assistantVisible() ? assistantPanel : scroll;
        if (drawerContent == content) return;
        restoreDrawerContent();
        navigationDrawer.setContent(content);
        drawerContent = content;
    }

    private void restoreDrawerContent() {
        View content = drawerContent;
        if (content == null) return;
        navigationDrawer.clearContent();
        drawerContent = null;
        if (content == scroll) {
            dashboard.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        } else if (content == assistantPanel) {
            screens.addView(assistantPanel, new FrameLayout.LayoutParams(-1, -1));
        }
    }

    private void closeDrawer() {
        if (navigationDrawer == null) return;
        restoreDrawerContent();
        activityRoot.removeView(navigationDrawer);
        navigationDrawer = null;
        drawerPreview = null;
        drawerBattery = null;
        if (launcherPanel != null) launcherPanel.setEmbedded(false);
        shell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        selectedAt = SystemClock.elapsedRealtime();
        updateAssistantVisibility(latestPcState);
        if (!assistantVisible()) showDashboard();
    }

    private void updateDrawer() {
        if (navigationDrawer == null) return;
        boolean connected = latestPcState != null;
        navigationDrawer.update(drawerPreview == null ? currentDestination() : drawerPreview, connected,
            destinationAvailable(Destination.MULTIMEDIA), destinationAvailable(Destination.GAMING),
            destinationAvailable(Destination.FOOTBALL), assistantSession.voiceEnabled);
    }

    private boolean destinationAvailable(Destination destination) {
        if (destination == Destination.MULTIMEDIA) return latestPcState != null && observedMusic != null;
        if (destination == Destination.GAMING) {
            return latestPcState != null && isGameActive(latestPcState.optJSONObject("gaming"));
        }
        if (destination == Destination.FOOTBALL) return hasFootball(latestPcState);
        return true;
    }

    private Destination currentDestination() {
        if (assistantVisible()) return Destination.ASSISTANT;
        if ("atalhos-controles".equals(shownKey)) return Destination.PC_CONTROLS;
        if ("atalhos".equals(shownKey)) return Destination.SHORTCUTS;
        if ("musica".equals(shownKey)) return Destination.MULTIMEDIA;
        if ("jogo".equals(shownKey)) return Destination.GAMING;
        if (shownKey != null && ("evento".equals(shownKey) || shownKey.startsWith("placar-"))) return Destination.FOOTBALL;
        return Destination.AUTOMATIC;
    }

    private void navigateTo(Destination destination) {
        if (!destinationAvailable(destination)) return;
        if (destination == Destination.VOICE) {
            toggleVoice();
            return;
        }
        if (navigationDrawer != null) drawerPreview = destination;
        if (destination == Destination.ASSISTANT) {
            openAssistant();
            updateAssistantVisibility(latestPcState);
            attachDrawerContent();
            updateDrawer();
            return;
        }
        detachAssistant();
        shortcutsOpen = destination == Destination.SHORTCUTS || destination == Destination.PC_CONTROLS;
        pcControlsOpen = destination == Destination.PC_CONTROLS;
        if (destination == Destination.AUTOMATIC || destination == Destination.FOOTBALL) {
            selectedGame = null;
        } else if (destination == Destination.MULTIMEDIA || destination == Destination.GAMING) {
            JSONObject game = latestPcState.optJSONObject("gaming");
            selectedGame = isGameActive(game) ? value(game, "game") : "";
            selectedGameGaming = destination == Destination.GAMING;
        }
        showDashboard();
        attachDrawerContent();
        updateDrawer();
        updateClock();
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

        battery = new NeonBatteryCapsule(this);
        status.addView(battery, new LinearLayout.LayoutParams(-2, -2));
        return status;
    }

    private void updateBattery(Intent intent) {
        if (intent == null) return;
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        batteryPercent = level >= 0 && scale > 0 ? Math.round(100f * level / scale) : -1;
        charging = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            == BatteryManager.BATTERY_STATUS_CHARGING;
        battery.update(batteryPercent, charging);
        if (drawerBattery != null) drawerBattery.update(batteryPercent, charging);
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
        if (navigationDrawer != null) {
            navigationDrawer.updateClock(timeFormat.format(now), formattedDate(compactDateFormat, now));
        }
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
                boolean connected = latestPcState != null;
                JSONObject currentMusic = musicForSnapshot(state.optJSONObject("music"));
                observedMusic = currentMusic;
                latestPcState = state;
                JSONObject gaming = state.optJSONObject("gaming");
                String activeGame = isGameActive(gaming) ? value(gaming, "game") : "";
                if (selectedGame != null && (!selectedGame.equals(activeGame)
                    || (activeGame.isEmpty() && currentMusic == null))) selectedGame = null;
                showStatus(join("USB conectado", value(state, "version")), ACCENT);
                if (assistantPanel != null) {
                    assistantPanel.setConnectionAvailable(true);
                    syncAssistantSettings(!connected);
                    updateAssistantVisibility(state);
                }
                if (!assistantVisible()) render(state, currentMusic);
                updateDrawer();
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
        return readResponse(request.getInputStream(), limit);
    }

    private static byte[] readResponse(InputStream stream, int limit) throws IOException {
        if (stream == null) return new byte[0];
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (InputStream input = stream) {
            byte[] chunk = new byte[4096];
            for (int count; (count = input.read(chunk)) != -1;) {
                if (buffer.size() + count > limit) throw new IOException("Response too large");
                buffer.write(chunk, 0, count);
            }
        }
        return buffer.toByteArray();
    }

    private void openAssistant() {
        if (assistantPanel != null) return;
        assistantSession.open = true;
        assistantPanel = new AssistantPanel(this, landscape, new AssistantPanel.Host() {
            @Override public void send(String text) { sendAssistantMessage(text); }
            @Override public void save(String endpoint, String model, String key) {
                saveAssistantSettings(endpoint, model, key);
            }
            @Override public void close() { closeAssistant(); }
        });
        setAssistantConfiguration();
        refreshAssistantMessages();
        if (assistantSession.interruptedDraft != null) {
            assistantPanel.setDraft(assistantSession.interruptedDraft);
            assistantSession.interruptedDraft = null;
        }
        if (pendingAssistantMessage != null) assistantPanel.addMessage("user", pendingAssistantMessage);
        assistantPanel.setBusy(assistantBusy);
        assistantPanel.setConnectionAvailable(latestPcState != null);
        assistantPanel.setVoiceStatus(assistantSession.voiceEnabled ? voiceStatus : "");
        screens.addView(assistantPanel, new FrameLayout.LayoutParams(-1, -1));
        if (navigationDrawer != null) drawerPreview = Destination.ASSISTANT;
        updateAssistantVisibility(latestPcState);
        if (navigationDrawer != null) {
            attachDrawerContent();
            updateDrawer();
        }
        syncAssistantSettings(true);
    }

    private boolean assistantVisible() {
        return assistantPanel != null && assistantPanel.getVisibility() == View.VISIBLE;
    }

    private void updateAssistantVisibility(JSONObject state) {
        if (assistantPanel == null) return;
        boolean visible = navigationDrawer == null ? !hasFootball(state) : drawerPreview == Destination.ASSISTANT;
        if (!visible && assistantVisible()) {
            InputMethodManager keyboard = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (keyboard != null) keyboard.hideSoftInputFromWindow(assistantPanel.getWindowToken(), 0);
        }
        assistantPanel.setVisibility(visible ? View.VISIBLE : View.GONE);
        dashboard.setVisibility(visible ? View.GONE : View.VISIBLE);
    }

    private void toggleVoice() {
        if (assistantSession.voiceEnabled) {
            assistantSession.voiceEnabled = false;
            pendingVoiceQuery = null;
            syncVoice();
        } else if (!assistantSession.voiceExplained) {
            new AlertDialog.Builder(this)
                .setTitle("Ativar a escuta de Island?")
                .setMessage("Com o app aberto, o microfone escuta pela palavra Island. "
                    + "O serviço de reconhecimento do Android pode usar a internet, dependendo do aparelho.")
                .setNegativeButton("Agora não", null)
                .setPositiveButton("Ativar voz", (dialog, button) -> {
                    assistantSession.voiceExplained = true;
                    enableVoice();
                })
                .show();
        } else {
            enableVoice();
        }
    }

    private void enableVoice() {
        assistantSession.voiceEnabled = true;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, VOICE_PERMISSION);
        } else {
            syncVoice();
        }
    }

    private void syncVoice() {
        if (voice == null) return;
        if (resumed && assistantSession.voiceEnabled && pendingAssistantMessage == null
            && pendingVoiceQuery == null
            && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            voice.start();
        } else {
            voice.stop();
        }
        updateVoiceEntry();
    }

    private void onVoiceStatus(IslandVoice.State state) {
        voiceState = state;
        if (!assistantSession.voiceEnabled) {
            updateVoiceEntry();
            return;
        }
        switch (state) {
            case LISTENING:
                voiceStatus = "Escutando por Island";
                break;
            case WAKE_DETECTED:
                if (!resumed) return;
                voiceStatus = "Preparando o microfone…";
                openAssistant();
                break;
            case WAITING_FOR_REQUEST:
                voiceStatus = "Ouvindo seu pedido…";
                break;
            case FOLLOWUP_EXPIRED:
                voiceStatus = "Não ouvi o pedido. Diga Island e tente novamente.";
                break;
            case UNAVAILABLE:
                voiceStatus = "Reconhecimento de voz indisponível";
                break;
            case ERROR:
                voiceStatus = "Não foi possível ouvir. Tente novamente.";
                break;
            default:
                voiceStatus = "Escuta em pausa";
                break;
        }
        updateVoiceEntry();
    }

    private void updateVoiceEntry() {
        boolean enabled = assistantSession.voiceEnabled;
        boolean unavailable = voiceState == IslandVoice.State.UNAVAILABLE || voiceState == IslandVoice.State.ERROR;
        String label = "Voz";
        if (enabled) {
            switch (voiceState) {
                case LISTENING:
                case WAKE_DETECTED:
                case FOLLOWUP_EXPIRED:
                case WAITING_FOR_REQUEST:
                    label = "Ouvindo";
                    break;
                case UNAVAILABLE:
                case ERROR:
                    label = "Voz indisponível";
                    break;
                default:
                    label = "Voz em pausa";
                    break;
            }
        }
        voiceIndicator.setText(label);
        voiceIndicator.setTextColor(unavailable ? OFFLINE : ACCENT);
        voiceIndicator.setVisibility(enabled ? View.VISIBLE : View.GONE);
        voiceIndicator.setContentDescription(enabled ? voiceStatus : "");
        if (assistantPanel != null) assistantPanel.setVoiceStatus(enabled ? voiceStatus : "");
        updateDrawer();
    }

    private void onVoiceRequest(String text) {
        if (!resumed || !assistantSession.voiceEnabled || pendingAssistantMessage != null) return;
        openAssistant();
        if (assistantBusy || (latestPcState != null && !assistantSettingsKnown)) {
            pendingVoiceQuery = text;
            syncVoice();
            syncAssistantSettings(true);
        } else {
            sendAssistantMessage(text);
        }
    }

    private void sendPendingVoiceQuery() {
        if (pendingVoiceQuery == null) return;
        String recognized = pendingVoiceQuery;
        pendingVoiceQuery = null;
        if (resumed && assistantSession.voiceEnabled && assistantPanel != null) {
            sendAssistantMessage(recognized);
        }
        syncVoice();
    }

    private void restorePendingVoiceQuery() {
        if (pendingVoiceQuery == null) return;
        if (assistantPanel != null) assistantPanel.setDraft(pendingVoiceQuery);
        pendingVoiceQuery = null;
        syncVoice();
    }

    private void closeAssistant() {
        if (assistantPanel == null) return;
        detachAssistant();
        if (navigationDrawer != null) drawerPreview = currentDestination();
        showDashboard();
        attachDrawerContent();
        updateDrawer();
        updateClock();
    }

    private void detachAssistant() {
        if (assistantPanel == null) return;
        InputMethodManager keyboard = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(assistantPanel.getWindowToken(), 0);
        if (drawerContent == assistantPanel) {
            navigationDrawer.clearContent();
            drawerContent = null;
        } else {
            screens.removeView(assistantPanel);
        }
        assistantPanel = null;
        assistantSession.open = false;
        pendingVoiceQuery = null;
        voice.stop();
        syncVoice();
        dashboard.setVisibility(View.VISIBLE);
    }

    private void setAssistantConfiguration() {
        if (assistantPanel != null) {
            assistantPanel.setConfiguration(assistantSession.endpoint, assistantSession.model, assistantSession.hasKey);
        }
    }

    private void refreshAssistantMessages() {
        if (assistantPanel == null) return;
        assistantPanel.clearMessages();
        for (ChatMessage message : assistantSession.history) {
            assistantPanel.addMessage(message.role, message.text);
        }
    }

    private void syncAssistantSettings(boolean force) {
        if (!resumed || latestPcState == null || assistantPanel == null || assistantBusy
            || assistantSettingsInFlight || assistantSettingsRequests == null || assistantSettingsRequests.isShutdown()) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (!force && now < nextAssistantSettingsAt) return;
        nextAssistantSettingsAt = now + ASSISTANT_SETTINGS_REFRESH_MS;
        assistantSettingsInFlight = true;
        int currentSession = session;
        int revision = assistantSettingsRevision;
        AssistantPanel requestingPanel = assistantPanel;
        assistantSettingsRequests.execute(() -> {
            JSONObject settings = null;
            try {
                settings = exchangeAssistant("/assistant/settings", null);
            } catch (IOException | org.json.JSONException | AssistantFailure ignored) {
                // Passive refresh should leave drafts and errors from requests alone.
            }
            JSONObject response = settings;
            ui.post(() -> {
                if (currentSession != session) return;
                assistantSettingsInFlight = false;
                if (!resumed || latestPcState == null || assistantPanel != requestingPanel
                    || assistantBusy || revision != assistantSettingsRevision) return;
                if (response != null) {
                    assistantSettingsKnown = true;
                    applyAssistantSettings(response);
                    sendPendingVoiceQuery();
                } else if (!assistantSettingsKnown && pendingVoiceQuery != null) {
                    restorePendingVoiceQuery();
                    showAssistantError("Não foi possível ler a configuração do assistente no Windows.");
                }
            });
        });
    }

    private void markAssistantDisconnected() {
        assistantSettingsKnown = false;
        if (latestPcState == null && !assistantSession.hasKey) return;
        if (latestPcState != null) assistantSettingsRevision++;
        latestPcState = null;
        assistantSession.hasKey = false;
        if (assistantPanel != null) {
            assistantPanel.setConnectionAvailable(false);
            setAssistantConfiguration();
        }
    }

    private void applyAssistantSettings(JSONObject response) {
        String endpoint = value(response, "endpoint");
        String model = value(response, "model");
        boolean hasKey = response.optBoolean("hasKey");
        if (endpoint.equals(assistantSession.endpoint) && model.equals(assistantSession.model)
            && hasKey == assistantSession.hasKey) return;
        assistantSession.endpoint = endpoint;
        assistantSession.model = model;
        assistantSession.hasKey = hasKey;
        setAssistantConfiguration();
    }

    private void saveAssistantSettings(String endpoint, String model, String key) {
        if (!assistantReady()) return;
        endpoint = endpoint.trim();
        model = model.trim();
        key = key.trim();
        if (!endpoint.startsWith("https://") || endpoint.length() > 2048 || model.isEmpty()
            || model.length() > 128 || key.length() > 2048) {
            showAssistantError("Informe um endereço HTTPS e um modelo válido.");
            return;
        }
        try {
            JSONObject settings = new JSONObject().put("endpoint", endpoint).put("model", model);
            if (!key.isEmpty()) settings.put("apiKey", key);
            assistantSettingsRevision++;
            requestAssistant("/assistant/settings", settings, response -> {
                assistantSettingsKnown = true;
                applyAssistantSettings(response);
                if (assistantPanel != null) assistantPanel.showChat();
            }, this::showAssistantError);
        } catch (org.json.JSONException error) {
            showAssistantError("Não foi possível preparar a configuração.");
        }
    }

    private void sendAssistantMessage(String requested) {
        String text = requested.trim();
        if (text.isEmpty()) return;
        assistantSession.interruptedDraft = null;
        if (!assistantReady()) {
            if (assistantPanel != null) assistantPanel.setDraft(text);
            return;
        }
        if (!assistantSession.hasKey || assistantSession.endpoint.isEmpty() || assistantSession.model.isEmpty()) {
            if (assistantPanel != null) assistantPanel.setDraft(text);
            showAssistantError("Configure o provedor, o modelo e a chave no Island do Windows ou aqui no celular.");
            return;
        }
        if (text.length() > 4000) {
            if (assistantPanel != null) assistantPanel.setDraft(text);
            showAssistantError("A mensagem deve ter até 4.000 caracteres.");
            return;
        }
        try {
            JSONObject request = new JSONObject().put("messages", assistantHistory(text));
            pendingAssistantMessage = text;
            syncVoice();
            if (assistantPanel != null) assistantPanel.addMessage("user", text);
            requestAssistant("/assistant", request, response -> {
                String reply = value(response, "reply");
                if (reply.trim().isEmpty()) {
                    assistantSendFailed(text, "O provedor não retornou uma resposta.");
                    return;
                }
                pendingAssistantMessage = null;
                syncVoice();
                assistantSession.history.add(new ChatMessage("user", text));
                assistantSession.history.add(new ChatMessage("assistant", reply));
                while (assistantSession.history.size() > 60) {
                    assistantSession.history.subList(0, 2).clear();
                }
                refreshAssistantMessages();
            }, error -> assistantSendFailed(text, error));
        } catch (org.json.JSONException error) {
            assistantSendFailed(text, "Não foi possível preparar a mensagem.");
        }
    }

    private JSONArray assistantHistory(String text) throws org.json.JSONException {
        List<ChatMessage> history = assistantSession.history;
        int start = history.size();
        int remaining = 16000 - text.length();
        while (start >= 2 && history.size() - start < 18) {
            int turnLength = history.get(start - 2).outgoing().length() + history.get(start - 1).outgoing().length();
            if (turnLength > remaining) break;
            remaining -= turnLength;
            start -= 2;
        }
        JSONArray messages = new JSONArray();
        for (int index = start; index < history.size(); index++) {
            ChatMessage message = history.get(index);
            messages.put(new JSONObject().put("role", message.role).put("content", message.outgoing()));
        }
        return messages.put(new JSONObject().put("role", "user").put("content", text));
    }

    private void assistantSendFailed(String text, String error) {
        pendingAssistantMessage = null;
        syncVoice();
        refreshAssistantMessages();
        if (assistantPanel != null) assistantPanel.setDraft(text);
        showAssistantError(error);
    }

    private boolean assistantReady() {
        if (latestPcState == null || assistantRequests == null || assistantRequests.isShutdown()) {
            showAssistantError("Conecte o celular por USB para usar o assistente.");
            return false;
        }
        return !assistantBusy;
    }

    private void showAssistantError(String error) {
        if (assistantPanel != null) assistantPanel.setError(error);
    }

    private void requestAssistant(String path, JSONObject body, Consumer<JSONObject> success, Consumer<String> failure) {
        if (!assistantReady()) return;
        assistantBusy = true;
        if (assistantPanel != null) {
            assistantPanel.setError("");
            assistantPanel.setBusy(true);
        }
        int currentSession = session;
        assistantRequests.execute(() -> {
            try {
                JSONObject response = exchangeAssistant(path, body);
                ui.post(() -> {
                    if (finishAssistantRequest(currentSession)) {
                        success.accept(response);
                        sendPendingVoiceQuery();
                    }
                });
            } catch (AssistantFailure error) {
                String description = error.getMessage();
                ui.post(() -> {
                    if (finishAssistantRequest(currentSession)) {
                        failure.accept(description);
                        restorePendingVoiceQuery();
                    }
                });
            } catch (IOException | org.json.JSONException error) {
                String description = error instanceof SocketTimeoutException
                    ? "A resposta demorou demais. Tente novamente."
                    : "Não foi possível receber a resposta do Island no Windows.";
                ui.post(() -> {
                    if (finishAssistantRequest(currentSession)) {
                        failure.accept(description);
                        restorePendingVoiceQuery();
                    }
                });
            }
        });
    }

    private boolean finishAssistantRequest(int currentSession) {
        if (currentSession != session) return false;
        assistantBusy = false;
        if (assistantPanel != null) assistantPanel.setBusy(false);
        return true;
    }

    private static JSONObject exchangeAssistant(String path, JSONObject body)
        throws IOException, org.json.JSONException, AssistantFailure {
        HttpURLConnection request = openRequest(API + path);
        if (body != null) request.setReadTimeout(32_000);
        try {
            if (body != null) {
                byte[] data = body.toString().getBytes(StandardCharsets.UTF_8);
                request.setRequestMethod("POST");
                request.setRequestProperty("Content-Type", "application/json");
                request.setDoOutput(true);
                request.setFixedLengthStreamingMode(data.length);
                try (OutputStream output = request.getOutputStream()) {
                    output.write(data);
                }
            }
            int status = request.getResponseCode();
            if (status == 404 && path.endsWith("/settings")) {
                throw new AssistantFailure("Atualize o Island no Windows para usar o assistente.");
            }
            boolean ok = status >= 200 && status < 300;
            byte[] data = readResponse(ok ? request.getInputStream() : request.getErrorStream(), 256 * 1024);
            if (ok) return new JSONObject(new String(data, StandardCharsets.UTF_8));
            String message = "";
            try {
                message = value(new JSONObject(new String(data, StandardCharsets.UTF_8)), "error");
            } catch (org.json.JSONException ignored) {
                // Older Island versions may return a plain HTTP error.
            }
            throw new AssistantFailure(message.isEmpty() ? "O assistente não respondeu." : message);
        } finally {
            request.disconnect();
        }
    }

    private void offline(int currentSession, boolean incompatible) {
        ui.post(() -> {
            if (currentSession != session) return;
            if (latestPcState != null) clearLauncherCatalog();
            markAssistantDisconnected();
            selectedGame = null;
            gamingCapabilities = null;
            gamingControlsUnavailable = false;
            nextGamingSettingsAt = 0;
            if (incompatible) {
                showStatus("Versão incompatível", OFFLINE);
            } else {
                showStatus("Aguardando o Island", OFFLINE);
            }
            updateAssistantVisibility(null);
            if (!assistantVisible()) showDashboard();
            if (assistantPanel != null && pendingVoiceQuery != null) {
                restorePendingVoiceQuery();
                showAssistantError("A conexão USB caiu antes que o pedido por voz fosse enviado.");
            }
            updateDrawer();
        });
    }

    private JSONObject musicForSnapshot(JSONObject current) {
        long now = SystemClock.elapsedRealtime();
        if (!value(current, "title").isEmpty()) {
            lastMediaSnapshotAt = now;
            return current;
        }
        // Windows may briefly publish an empty value while its media session updates.
        return observedMusic != null && now - lastMediaSnapshotAt < MEDIA_GAP_GRACE_MS ? observedMusic : null;
    }

    private void render(JSONObject state, JSONObject music) {
        JSONObject gaming = state.optJSONObject("gaming");
        boolean activeGame = isGameActive(gaming);
        if (navigationDrawer != null && renderDrawerPreview(state, music, gaming)) return;
        if (renderFootball(state)) return;
        // Older Windows versions do not report idleness; use their activity data as before.
        if (!shortcutsOpen && selectedGame == null && state.optDouble("idleSeconds", -1) >= IDLE_SECONDS) {
            showIdle();
            return;
        }
        if (shortcutsOpen) {
            if (pcControlsOpen) showPcControls();
            else showLauncher();
            return;
        }
        if (activeGame && selectedGame == null && music != null && music.optBoolean("playing")) {
            List<Scene> active = new ArrayList<>(2);
            active.add(musicScene(music));
            active.add(gamingScene(gaming));
            showScenes("rodizio-midia-jogo", active);
            return;
        }
        boolean holdMedia = "musica".equals(shownKey) && mediaInteractionInProgress(SystemClock.elapsedRealtime());
        if (activeGame && (music == null || (selectedGame == null ? !holdMedia : selectedGameGaming))) {
            showScenes("jogo", Collections.singletonList(gamingScene(gaming)));
            return;
        }
        if (music != null) {
            showScenes("musica", Collections.singletonList(musicScene(music)));
            return;
        }
        String alert = value(state, "alert");
        if (!alert.isEmpty()) {
            showScenes("alerta", Collections.singletonList(new Scene("alerta", alert,
                () -> card("Alerta", alert, OFFLINE, true))));
            return;
        }

        List<Scene> activity = new ArrayList<>();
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

    private boolean renderDrawerPreview(JSONObject state, JSONObject music, JSONObject gaming) {
        if (drawerPreview == null) return false;
        switch (drawerPreview) {
            case SHORTCUTS:
                showLauncher();
                return true;
            case PC_CONTROLS:
                showPcControls();
                return true;
            case MULTIMEDIA:
                if (music == null) return false;
                showScenes("musica", Collections.singletonList(musicScene(music)));
                return true;
            case GAMING:
                if (!isGameActive(gaming)) return false;
                showScenes("jogo", Collections.singletonList(gamingScene(gaming)));
                return true;
            case FOOTBALL:
                return renderFootball(state);
            default:
                return false;
        }
    }

    private boolean renderFootball(JSONObject state) {
        JSONObject event = state.optJSONObject("event");
        if (hasScore(event)) {
            showScenes("evento", Collections.singletonList(
                footballScene("evento", event, eventTitle(event), eventDetail(event))));
            return true;
        }
        List<Scene> live = new ArrayList<>();
        JSONArray matches = state.optJSONArray("matches");
        if (matches != null) {
            for (int index = 0; index < matches.length(); index++) {
                JSONObject game = matches.optJSONObject(index);
                if (!hasScore(game)) continue;
                String id = value(game, "id");
                String competition = value(game, "cup");
                String key = "placar-" + (id.isEmpty() ? index : id);
                live.add(footballScene(key, game, competition.isEmpty() ? "Futebol" : competition, ""));
            }
        }
        if (live.isEmpty()) return false;
        showScenes("placares", live);
        return true;
    }

    private static boolean hasFootball(JSONObject state) {
        if (state == null) return false;
        if (hasScore(state.optJSONObject("event"))) return true;
        JSONArray matches = state.optJSONArray("matches");
        if (matches != null) {
            for (int index = 0; index < matches.length(); index++) {
                if (hasScore(matches.optJSONObject(index))) return true;
            }
        }
        return false;
    }

    private boolean mediaInteractionInProgress(long now) {
        return mediaTouchActive || now < mediaHoldUntil;
    }

    private Scene musicScene(JSONObject music) {
        JSONObject capabilities = music.optJSONObject("controls");
        String presentation = join(value(music, "track"), value(music, "title"), value(music, "artist"),
            value(music, "service"), capabilities == null ? "" : capabilities.toString());
        return new Scene("musica", presentation, () -> musicCard(music, capabilities), () -> {
            updateMusic(music);
            String identity = value(music, "track");
            if (identity.isEmpty()) {
                String metadata = new JSONArray().put(value(music, "service")).put(value(music, "title"))
                    .put(value(music, "artist")).toString();
                identity = UUID.nameUUIDFromBytes(metadata.getBytes(StandardCharsets.UTF_8)).toString();
            }
            if (!identity.equals(introTrack)) {
                introTrack = identity;
                introPending = true;
            }
            if (introPending && music.optBoolean("playing")) {
                introPending = false;
                musicPanel.playEntrance();
            }
        });
    }

    private void showDashboard() {
        if (latestPcState != null) render(latestPcState, observedMusic);
        else if (navigationDrawer != null && drawerPreview == Destination.SHORTCUTS) showLauncher();
        else if (navigationDrawer != null && drawerPreview == Destination.PC_CONTROLS) showPcControls();
        else if (shortcutsOpen && pcControlsOpen) showPcControls();
        else if (shortcutsOpen) showLauncher();
        else showIdle();
    }

    private void showLauncher() {
        if (launcherPanel == null) {
            nextLauncherRefreshAt = 0;
            launcherPanel = new LauncherShortcutsPanel(this, landscape, new LauncherShortcutsPanel.Host() {
                @Override public void launch(String id) { launchShortcut(id); }
                @Override public void requestIcon(String id, String path) { loadLauncherIcon(id, path); }
            });
        }
        if (!"atalhos".equals(shownKey)) {
            replaceScene("atalhos", "", launcherPanel);
        }
        boolean embedded = navigationDrawer != null;
        launcherPanel.setEmbedded(embedded);
        int verticalPadding = dp(embedded && landscape ? 3 : 12);
        stage.setPadding(0, verticalPadding, 0, verticalPadding);
        syncLauncherCatalog();
        updateLauncherPanel();
    }

    private void showPcControls() {
        if (shortcutsPanel == null) {
            shortcutsPanel = new ShortcutsPanel(this, landscape, this::runShortcutAction);
            nextGamingSettingsAt = 0;
            replaceScene("atalhos-controles", "", shortcutsPanel);
        }
        updateShortcuts();
        syncGamingControls();
    }

    private void syncLauncherCatalog() {
        if (!resumed || latestPcState == null || assistantVisible() || !"atalhos".equals(shownKey)
            || launcherCatalogInFlight || launcherRequests == null || launcherRequests.isShutdown()) return;
        long now = SystemClock.elapsedRealtime();
        if (now < nextLauncherRefreshAt) return;
        nextLauncherRefreshAt = now + LAUNCHER_REFRESH_MS;
        launcherCatalogInFlight = true;
        int currentSession = session;
        int connection = launcherConnection;
        launcherRequests.execute(() -> {
            JSONObject response;
            try {
                response = exchangeLauncher(null);
            } catch (IOException | org.json.JSONException error) {
                response = null;
            }
            JSONObject result = response;
            ui.post(() -> {
                if (currentSession != session || connection != launcherConnection) return;
                launcherCatalogInFlight = false;
                launcherUpgradeRequired = result != null && result.optBoolean("upgradeRequired");
                launcherError = launcherUpgradeRequired ? "Atualize o Island no Windows para a versão 2.5.0."
                    : result == null ? "O Windows não informou a lista de atalhos." : value(result, "error");
                JSONArray entries = result == null ? null : result.optJSONArray("items");
                if (entries != null) {
                    applyLauncherItems(entries);
                } else if (launcherUpgradeRequired) {
                    launcherItems = null;
                    launcherItemsById.clear();
                } else if (launcherError.isEmpty()) {
                    launcherError = "O Windows não informou a lista de atalhos.";
                }
                updateLauncherPanel();
            });
        });
    }

    private void applyLauncherItems(JSONArray entries) {
        Map<String, String> allowed = new HashMap<>();
        JSONArray items = new JSONArray();
        for (int index = 0; index < Math.min(entries.length(), 512); index++) {
            JSONObject item = entries.optJSONObject(index);
            String id = value(item, "id");
            String name = value(item, "name");
            String category = value(item, "category");
            if (!id.matches("[a-f0-9]{24}") || name.isEmpty() || name.length() > 256 || allowed.containsKey(id)
                || !("games".equals(category) || "apps".equals(category) || "folders".equals(category))) continue;
            String icon = value(item, "icon");
            if (!(API + "/shortcuts/icon?id=" + id).equals(icon)) {
                item.remove("icon");
                icon = "";
            }
            allowed.put(id, icon);
            items.put(item);
        }
        if (launcherItems == null || !items.toString().equals(launcherItems.toString())) {
            launcherItems = items;
            launcherItemsById.clear();
            launcherItemsById.putAll(allowed);
        }
    }

    private void updateLauncherPanel() {
        if (launcherPanel == null) return;
        boolean connected = latestPcState != null;
        launcherPanel.update(launcherItems == null ? emptyLauncherItems : launcherItems, connected,
            connected && launcherCatalogInFlight && launcherItems == null && launcherError.isEmpty(),
            launcherUpgradeRequired, launcherError);
    }

    private void clearLauncherCatalog() {
        launcherConnection++;
        launcherCatalogInFlight = false;
        launcherLaunchPending = false;
        launcherItems = null;
        launcherItemsById.clear();
        launcherUpgradeRequired = false;
        launcherError = "";
        nextLauncherRefreshAt = 0;
        lastLauncherId = "";
        launcherIcons.evictAll();
        pendingLauncherIcons.clear();
    }

    private void loadLauncherIcon(String id, String path) {
        if (!resumed || latestPcState == null || launcherPanel == null || assistantVisible() || !"atalhos".equals(shownKey)
            || path == null || path.isEmpty() || !path.equals(launcherItemsById.get(id))) return;
        Bitmap cached = launcherIcons.get(path);
        if (cached != null) {
            launcherPanel.setIcon(id, cached);
            return;
        }
        if (!pendingLauncherIcons.add(path)) return;
        int currentSession = session;
        int connection = launcherConnection;
        crestRequests.execute(() -> {
            Bitmap icon = fetchArtwork(path, 256 * 1024);
            ui.post(() -> {
                if (currentSession != session || connection != launcherConnection) return;
                pendingLauncherIcons.remove(path);
                if (icon != null) launcherIcons.put(path, icon);
                if (launcherPanel != null && path.equals(launcherItemsById.get(id))) {
                    launcherPanel.setIcon(id, icon);
                }
            });
        });
    }

    private void launchShortcut(String id) {
        if (!resumed || latestPcState == null || launcherPanel == null || assistantVisible() || !"atalhos".equals(shownKey)
            || launcherLaunchPending || !launcherItemsById.containsKey(id)
            || launcherRequests == null || launcherRequests.isShutdown()) return;
        long now = SystemClock.elapsedRealtime();
        if (id.equals(lastLauncherId) && now - lastLauncherTapAt < DUPLICATE_LAUNCH_MS) return;
        lastLauncherId = id;
        lastLauncherTapAt = now;
        launcherLaunchPending = true;
        int currentSession = session;
        int connection = launcherConnection;
        launcherRequests.execute(() -> {
            String feedback;
            try {
                JSONObject result = exchangeLauncher(new JSONObject().put("id", id));
                feedback = value(result, "error");
                if (feedback.isEmpty()) feedback = value(result, "message");
                if (feedback.isEmpty()) feedback = "O Windows não confirmou a abertura do atalho.";
            } catch (IOException | org.json.JSONException error) {
                feedback = "O Island no Windows não respondeu ao pedido para abrir o atalho.";
            }
            String result = feedback;
            ui.post(() -> {
                if (currentSession != session || connection != launcherConnection) return;
                launcherLaunchPending = false;
                gamingFeedback(result);
            });
        });
    }

    private static JSONObject exchangeLauncher(JSONObject body) throws IOException, org.json.JSONException {
        HttpURLConnection request = openRequest(API + "/shortcuts");
        request.setReadTimeout(body == null ? 6000 : 8000);
        try {
            if (body != null) {
                byte[] data = body.toString().getBytes(StandardCharsets.UTF_8);
                request.setRequestMethod("POST");
                request.setRequestProperty("Content-Type", "application/json");
                request.setDoOutput(true);
                request.setFixedLengthStreamingMode(data.length);
                try (OutputStream output = request.getOutputStream()) {
                    output.write(data);
                }
            }
            int status = request.getResponseCode();
            boolean success = status >= 200 && status < 300;
            if (status == 404 && body == null) return new JSONObject().put("upgradeRequired", true);
            byte[] data = readResponse(success ? request.getInputStream() : request.getErrorStream(),
                body == null ? 512 * 1024 : 16 * 1024);
            return new JSONObject(new String(data, StandardCharsets.UTF_8));
        } finally {
            request.disconnect();
        }
    }

    private void updateShortcuts() {
        if (shortcutsPanel == null) return;
        boolean connected = latestPcState != null;
        shortcutsPanel.update(gamingCapabilities, connected, gamingActionPending, gamingControlsUnavailable);
    }

    private void runShortcutAction(String action) {
        if (!shortcutsOpen || assistantPanel != null || gamingCapabilities == null) return;
        String capability;
        switch (action) {
            case "volume_down":
            case "volume_up":
            case "volume_mute":
                capability = "volume";
                break;
            case "screenshot":
                capability = "screenshot";
                break;
            case "record":
                capability = "gameBar";
                break;
            default:
                return;
        }
        JSONObject state = gamingCapabilities.optJSONObject(capability);
        if (state == null || !state.optBoolean("available")
            || ("record".equals(action) && !state.optBoolean("captureAvailable", true))) {
            gamingFeedback("Este atalho não está disponível no Windows.");
            return;
        }
        sendPcAction(action, null, false);
    }

    private static boolean isGameActive(JSONObject gaming) {
        return gaming != null && gaming.optBoolean("active");
    }

    private Scene gamingScene(JSONObject gaming) {
        return new Scene("jogo", "", () -> {
            gamingPanel = new GamingPanel(this, landscape, gaming);
            gamingPanel.setControls(gamingCapabilities, gamingHost);
            nextGamingSettingsAt = 0;
            return gamingPanel;
        }, () -> {
            gamingPanel.setGaming(gaming);
            syncGamingControls();
        });
    }

    private void showGameControls() {
        JSONObject gaming = latestPcState == null ? null : latestPcState.optJSONObject("gaming");
        if (!isGameActive(gaming)) {
            gamingFeedback("Nenhum jogo ativo no Windows.");
            return;
        }
        String name = value(gaming, "game");
        List<GameControls.Entry> entries = GameControls.forGame(name);
        StringBuilder layout = new StringBuilder();
        if (entries.isEmpty()) {
            layout.append("Ainda não há um guia de controles para este jogo.");
        } else {
            layout.append("Atalhos padrão de teclado e mouse. Você pode alterá-los no jogo.");
            for (GameControls.Entry entry : entries) {
                layout.append("\n\n").append(entry.action).append("  ·  ").append(entry.keys);
            }
        }
        new AlertDialog.Builder(this)
            .setTitle(name.isEmpty() ? "Controles do jogo" : "Controles · " + name)
            .setMessage(layout.toString())
            .setPositiveButton("Fechar", null)
            .show();
    }

    private void syncGamingControls() {
        if (!resumed || latestPcState == null || (gamingPanel == null && shortcutsPanel == null) || assistantPanel != null
            || gamingSettingsInFlight || gamingActionPending || gamingRequests == null || gamingRequests.isShutdown()) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (now < nextGamingSettingsAt) return;
        nextGamingSettingsAt = now + GAMING_CONTROLS_REFRESH_MS;
        gamingSettingsInFlight = true;
        int currentSession = session;
        GamingPanel requestingPanel = gamingPanel;
        ShortcutsPanel requestingShortcuts = shortcutsPanel;
        gamingRequests.execute(() -> {
            JSONObject reply = null;
            try {
                reply = exchangeGaming(null);
            } catch (IOException | org.json.JSONException ignored) {
                // A missing or temporarily unavailable endpoint leaves the guide usable.
            }
            JSONObject response = reply;
            ui.post(() -> {
                if (currentSession != session) return;
                gamingSettingsInFlight = false;
                if (gamingPanel != requestingPanel || shortcutsPanel != requestingShortcuts
                    || latestPcState == null || gamingActionPending) return;
                if (response != null && !response.has("error")) {
                    gamingCapabilities = response;
                    gamingControlsUnavailable = false;
                    if (gamingPanel != null) gamingPanel.setControls(gamingCapabilities, gamingHost);
                } else if (gamingCapabilities == null) {
                    gamingControlsUnavailable = true;
                }
                updateShortcuts();
            });
        });
    }

    private void runGamingAction(String action) {
        if ("thermal".equals(action)) {
            showThermalModes();
        } else if ("vantage".equals(action)) {
            JSONObject thermal = gamingCapabilities == null ? null : gamingCapabilities.optJSONObject("thermal");
            if (thermal == null || !thermal.optBoolean("vantageAvailable")) {
                gamingFeedback("O Lenovo Vantage não está disponível no Windows.");
                return;
            }
            sendGamingAction(action, null);
        } else if ("overlay".equals(action) || "record".equals(action) || "capture".equals(action)) {
            JSONObject gameBar = gamingCapabilities == null ? null : gamingCapabilities.optJSONObject("gameBar");
            if (gameBar == null || !gameBar.optBoolean("available")) {
                gamingFeedback("A Xbox Game Bar não está disponível no Windows.");
                return;
            }
            if (!"overlay".equals(action) && !gameBar.optBoolean("captureAvailable", true)) {
                gamingFeedback("A gravação e as capturas estão desativadas no Windows.");
                return;
            }
            sendGamingAction(action, null);
        }
    }

    private void showThermalModes() {
        JSONObject thermal = gamingCapabilities == null ? null : gamingCapabilities.optJSONObject("thermal");
        JSONArray modes = thermal == null ? null : thermal.optJSONArray("modes");
        if (modes == null || !thermal.optBoolean("available")) {
            String reason = value(thermal, "reason");
            gamingFeedback(reason.isEmpty() ? "O Windows não informou modos térmicos disponíveis." : reason);
            return;
        }
        List<String> options = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int index = 0; index < modes.length(); index++) {
            String mode = modes.optString(index);
            String label = thermalModeLabel(mode);
            if (label.isEmpty() || options.contains(mode)) continue;
            options.add(mode);
            labels.add(label);
        }
        if (options.isEmpty()) {
            gamingFeedback("O Windows não informou modos térmicos disponíveis.");
            return;
        }
        new AlertDialog.Builder(this)
            .setTitle("Modo térmico do Lenovo LOQ")
            .setSingleChoiceItems(labels.toArray(new String[0]), options.indexOf(value(thermal, "mode")), (dialog, which) -> {
                dialog.dismiss();
                sendGamingAction("thermal", options.get(which));
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    private static String thermalModeLabel(String mode) {
        switch (mode) {
            case "quiet": return "Silencioso";
            case "balanced": return "Equilibrado";
            case "performance": return "Desempenho";
            default: return "";
        }
    }

    private void sendGamingAction(String action, String mode) {
        sendPcAction(action, mode, true);
    }

    private void sendPcAction(String action, String mode, boolean requiresGame) {
        JSONObject gaming = latestPcState == null ? null : latestPcState.optJSONObject("gaming");
        if (!resumed || latestPcState == null || (requiresGame && !isGameActive(gaming))
            || gamingRequests == null || gamingRequests.isShutdown()) {
            gamingFeedback(requiresGame ? "Conecte o Island no Windows e mantenha o jogo aberto."
                : "Conecte o Island no Windows pelo USB.");
            return;
        }
        if (gamingActionPending) {
            gamingFeedback("Aguarde o comando anterior.");
            return;
        }
        gamingActionPending = true;
        updateShortcuts();
        int currentSession = session;
        gamingRequests.execute(() -> {
            String result;
            JSONObject volumeReadback = null;
            try {
                JSONObject body = new JSONObject().put("action", action);
                if (mode != null) body.put("mode", mode);
                JSONObject response = exchangeGaming(body);
                volumeReadback = response.optJSONObject("volume");
                result = value(response, "error");
                if (result.isEmpty()) result = value(response, "message");
                if (result.isEmpty()) result = "O Windows não confirmou o envio do comando.";
            } catch (IOException | org.json.JSONException error) {
                result = "O Island no Windows não respondeu ao comando.";
            }
            String feedback = result;
            JSONObject updatedVolume = volumeReadback;
            ui.post(() -> {
                if (currentSession != session) return;
                gamingActionPending = false;
                if (mode != null) nextGamingSettingsAt = 0;
                if (updatedVolume != null && gamingCapabilities != null) {
                    try {
                        gamingCapabilities.put("volume", updatedVolume);
                    } catch (org.json.JSONException ignored) {
                        // The next status request refreshes the displayed value.
                    }
                }
                updateShortcuts();
                gamingFeedback(feedback);
            });
        });
    }

    private static JSONObject exchangeGaming(JSONObject body) throws IOException, org.json.JSONException {
        HttpURLConnection request = openRequest(API + "/gaming");
        try {
            if (body != null) {
                request.setReadTimeout(8000);
                byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
                request.setRequestMethod("POST");
                request.setRequestProperty("Content-Type", "application/json");
                request.setDoOutput(true);
                request.setFixedLengthStreamingMode(payload.length);
                try (OutputStream output = request.getOutputStream()) {
                    output.write(payload);
                }
            }
            int status = request.getResponseCode();
            boolean success = status >= 200 && status < 300;
            if (status == 404 && body == null) return new JSONObject().put("upgradeRequired", true);
            if (!success && body == null) return null;
            byte[] response = readResponse(success ? request.getInputStream() : request.getErrorStream(), 16 * 1024);
            return new JSONObject(new String(response, StandardCharsets.UTF_8));
        } finally {
            request.disconnect();
        }
    }

    private void gamingFeedback(String message) {
        if (resumed) Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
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
        if (capabilities == null) {
            musicPanel.setControlNotice("Atualize o Island no Windows para liberar os controles.");
        } else if (!allowed(capabilities, "playPause") && !allowed(capabilities, "previous")
            && !allowed(capabilities, "next") && !allowed(capabilities, "repeat") && seek == null) {
            musicPanel.setControlNotice("O player do Windows não liberou os controles desta faixa.");
        }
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
        return fetchArtwork(path, 8 * 1024 * 1024);
    }

    private static Bitmap fetchArtwork(String path, int byteLimit) {
        HttpURLConnection request = null;
        try {
            request = openRequest(path);
            if (request.getResponseCode() != 200) return null;
            byte[] image = readResponse(request, byteLimit);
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
        } else if (scenes.size() > 1 && navigationDrawer == null && now - selectedAt >= ROTATION_MS
            && (!"rodizio-midia-jogo".equals(group) || !"musica".equals(shownKey)
                || !mediaInteractionInProgress(now))) {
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
        boolean gaming = "jogo".equals(key);
        boolean pcControls = "atalhos-controles".equals(key);
        boolean shortcuts = "atalhos".equals(key) || pcControls;
        boolean football = "evento".equals(key) || key.startsWith("placar-");
        compactHeader.setVisibility(usesCompactHeader(key) ? View.VISIBLE : View.GONE);
        if (!music) {
            musicPanel = null;
            visibleArtworkPath = null;
            mediaTouchActive = false;
        }
        if (!gaming) gamingPanel = null;
        if (!pcControls) shortcutsPanel = null;
        if (!shortcuts) launcherPanel = null;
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
        if (music || gaming || football || shortcuts) updateClock();
    }

    private static boolean usesCompactHeader(String key) {
        return key != null && ("musica".equals(key) || "jogo".equals(key) || "atalhos".equals(key)
            || "atalhos-controles".equals(key) || "evento".equals(key) || key.startsWith("placar-"));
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

    private static final class AssistantSession {
        final List<ChatMessage> history = new ArrayList<>();
        boolean open;
        String endpoint = "";
        String model = "";
        boolean hasKey;
        String interruptedDraft;
        boolean voiceExplained;
        boolean voiceEnabled;
    }

    private static final class ChatMessage {
        final String role;
        final String text;

        ChatMessage(String role, String text) {
            this.role = role;
            this.text = text;
        }

        String outgoing() {
            if (text.length() <= 4000) return text;
            int end = Character.isHighSurrogate(text.charAt(3999)) ? 3999 : 4000;
            return text.substring(0, end);
        }
    }

    private static final class AssistantFailure extends Exception {
        AssistantFailure(String message) { super(message); }
    }

    private static final class Icon extends View {
        static final int WIFI = 0;
        static final int CALENDAR = 1;
        private final int kind;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arc = new RectF();

        Icon(Context context, int kind) {
            super(context);
            this.kind = kind;
            paint.setColor(TEXT);
            paint.setStrokeWidth(1.9f);
            paint.setStrokeCap(Paint.Cap.ROUND);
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
            } else {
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
            }
            canvas.restore();
        }
    }

}
