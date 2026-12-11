package com.rafastuffrooms.island;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.PasswordTransformationMethod;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;


final class AssistantPanel extends LinearLayout {
    interface Host {
        void send(String message);
        void save(String endpoint, String model, String apiKey);
        void close();
    }

    private static final int TEXT = 0xFFF8F5FF;
    private static final int MUTED = 0xFFC6C1D9;
    private static final int LAVENDER = 0xFFD2ABFF;
    private static final int BORDER = 0x776F62AE;
    private static final int ERROR = 0xFFFFC5D2;
    private static final String OPENAI = "https://api.openai.com/v1/chat/completions";
    private static final String GEMINI =
        "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions";

    private final Host host;
    private final boolean landscape;
    private final int baseSide;
    private final int baseTop;
    private final int baseBottom;
    private final Rect visibleFrame = new Rect();
    private final int[] screenLocation = new int[2];
    private final ViewTreeObserver.OnGlobalLayoutListener windowLayout = this::fitVisibleWindow;
    private ViewTreeObserver windowObserver;
    private DisplayCutout cutout;
    private TextView title;
    private TextView error;
    private Button back;
    private Button configure;
    private LinearLayout chat;
    private ScrollView conversation;
    private LinearLayout messages;
    private TextView guide;
    private TextView setupStatus;
    private TextView voiceStatus;
    private LinearLayout waiting;
    private EditText input;
    private Button send;
    private ScrollView settings;
    private EditText endpoint;
    private EditText model;
    private EditText key;
    private boolean busy;
    private boolean settingsVisible;
    private boolean hasKey;
    private boolean configured;
    private boolean connected;
    private String savedEndpoint = OPENAI;
    private String savedModel = "";

    AssistantPanel(Context context, boolean landscape, Host host) {
        super(context);
        this.host = host;
        this.landscape = landscape;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setLayoutParams(new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        setFocusableInTouchMode(true);
        setBackground(new WaveBackground());
        baseSide = dp(landscape ? 36 : 18);
        baseTop = dp(landscape ? 12 : 16);
        baseBottom = dp(10);
        setPadding(baseSide, baseTop, baseSide, baseBottom);
        setOnApplyWindowInsetsListener((view, insets) -> {
            cutout = insets.getDisplayCutout();
            fitVisibleWindow();
            return insets;
        });
        createHeader();
        createChat();
        createSettings();
        showChat();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        windowObserver = getViewTreeObserver();
        windowObserver.addOnGlobalLayoutListener(windowLayout);
        requestApplyInsets();
    }

    @Override protected void onDetachedFromWindow() {
        if (windowObserver != null && windowObserver.isAlive()) {
            windowObserver.removeOnGlobalLayoutListener(windowLayout);
        }
        windowObserver = null;
        super.onDetachedFromWindow();
    }

    private void fitVisibleWindow() {
        if (getWidth() == 0 || getHeight() == 0) return;
        getWindowVisibleDisplayFrame(visibleFrame);
        if (visibleFrame.isEmpty()) return;
        getLocationOnScreen(screenLocation);
        // A resized panel already ends at the visible frame and needs no keyboard padding.
        int left = baseSide + Math.max(0, visibleFrame.left - screenLocation[0]);
        int top = baseTop + Math.max(0, visibleFrame.top - screenLocation[1]);
        int right = baseSide + Math.max(0, screenLocation[0] + getWidth() - visibleFrame.right);
        int bottom = baseBottom + Math.max(0, screenLocation[1] + getHeight() - visibleFrame.bottom);
        if (cutout != null) {
            int gap = dp(8);
            left = Math.max(left, cutout.getSafeInsetLeft() + gap);
            top = Math.max(top, cutout.getSafeInsetTop() + gap);
            right = Math.max(right, cutout.getSafeInsetRight() + gap);
            bottom = Math.max(bottom, cutout.getSafeInsetBottom() + gap);
        }
        if (left == getPaddingLeft() && top == getPaddingTop() && right == getPaddingRight()
            && bottom == getPaddingBottom()) return;
        boolean keyboardCoveredPanel = bottom > getPaddingBottom();
        setPadding(left, top, right, bottom);
        View focus = findFocus();
        if (settingsVisible && keyboardCoveredPanel && focus instanceof EditText) {
            focus.post(() -> {
                if (focus.isFocused()) {
                    focus.requestRectangleOnScreen(new Rect(0, 0, focus.getWidth(), focus.getHeight()), true);
                }
            });
        }
    }

    private void createHeader() {
        LinearLayout bar = new LinearLayout(getContext());
        bar.setGravity(Gravity.CENTER_VERTICAL);
        addView(bar, width(LayoutParams.MATCH_PARENT));
        back = button("Voltar", false);
        back.setOnClickListener(view -> {
            if (settingsVisible) showChat();
            else {
                hideKeyboard();
                host.close();
            }
        });
        bar.addView(back);

        title = text("Assistente", landscape ? 22 : 20, TEXT, true);
        title.setAccessibilityHeading(true);
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(1);
        bar.addView(title, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));

        configure = button("Configurar", false);
        configure.setOnClickListener(view -> showSettings());
        bar.addView(configure);
        error = text("", 13, ERROR, true);
        error.setMaxLines(2);
        error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        error.setVisibility(GONE);
        addView(error, spaced(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 5));
    }

    private void createChat() {
        chat = column();
        addView(chat, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));

        conversation = new ScrollView(getContext());
        conversation.setFillViewport(true);
        conversation.setClipToPadding(false);
        conversation.setVerticalScrollBarEnabled(false);
        chat.addView(conversation, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        messages = column();
        messages.setPadding(0, dp(8), 0, dp(7));
        conversation.addView(messages, new ScrollView.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        guide = text("Mande uma mensagem para começar.", 15, MUTED, false);
        guide.setGravity(Gravity.CENTER);
        guide.setPadding(dp(12), dp(16), dp(12), dp(16));
        messages.addView(guide, width(LayoutParams.MATCH_PARENT));

        waiting = new LinearLayout(getContext());
        waiting.setGravity(Gravity.CENTER_VERTICAL);
        waiting.setVisibility(GONE);
        waiting.setPadding(dp(4), dp(4), dp(4), dp(6));
        ProgressBar animation = new ProgressBar(getContext(), null, android.R.attr.progressBarStyleSmall);
        animation.setIndeterminateTintList(ColorStateList.valueOf(LAVENDER));
        animation.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        waiting.addView(animation, new LayoutParams(dp(13), dp(13)));
        TextView waitLabel = text("Aguardando resposta…", 13, MUTED, false);
        waitLabel.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LayoutParams waitSize = width(LayoutParams.WRAP_CONTENT);
        waitSize.setMarginStart(dp(8));
        waiting.addView(waitLabel, waitSize);
        chat.addView(waiting, width(LayoutParams.MATCH_PARENT));

        setupStatus = text("", 13, MUTED, false);
        setupStatus.setPadding(dp(4), dp(4), dp(4), dp(7));
        setupStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        chat.addView(setupStatus, width(LayoutParams.MATCH_PARENT));

        voiceStatus = text("", 13, LAVENDER, true);
        voiceStatus.setVisibility(GONE);
        voiceStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        voiceStatus.setPadding(dp(4), dp(4), dp(4), dp(6));
        chat.addView(voiceStatus, width(LayoutParams.MATCH_PARENT));

        LinearLayout composer = new LinearLayout(getContext());
        composer.setGravity(Gravity.CENTER_VERTICAL);
        composer.setPadding(dp(6), dp(4), dp(5), dp(4));
        composer.setBackground(surface(21, 0xF0221742, 0xF00F193B, BORDER));
        chat.addView(composer, width(LayoutParams.MATCH_PARENT));

        input = new EditText(getContext());
        input.setHint("Mensagem");
        input.setTextColor(TEXT);
        input.setHintTextColor(MUTED);
        input.setTextSize(16);
        input.setBackground(null);
        input.setPadding(dp(10), dp(7), dp(10), dp(7));
        input.setMinHeight(dp(46));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMaxLines(landscape ? 2 : 3);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        input.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEND) return false;
            submit();
            return true;
        });
        input.setSaveEnabled(false);
        composer.addView(input, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));

        send = button("Enviar", true);
        send.setOnClickListener(view -> submit());
        composer.addView(send);
        watch(input, this::syncSend);
        syncSend();
    }

    private void createSettings() {
        settings = new ScrollView(getContext());
        settings.setFillViewport(true);
        settings.setVerticalScrollBarEnabled(false);
        addView(settings, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout outer = column();
        outer.setPadding(0, dp(8), 0, dp(7));
        settings.addView(outer, new ScrollView.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        LinearLayout form = column();
        int gutter = dp(landscape ? 18 : 13);
        form.setPadding(gutter, gutter, gutter, gutter);
        form.setBackground(surface(24, 0xEB251843, 0xEA121B3A, BORDER));
        outer.addView(form, width(LayoutParams.MATCH_PARENT));

        TextView providers = text("Provedor", 13, MUTED, true);
        form.addView(providers);
        LinearLayout presets = new LinearLayout(getContext());
        LayoutParams presetSize = spaced(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 4);
        form.addView(presets, presetSize);
        addPreset(presets, "OpenAI", OPENAI);
        addPreset(presets, "Gemini", GEMINI);

        endpoint = field(form, "Endpoint de Chat Completions",
            "https://provedor.example/v1/chat/completions", InputType.TYPE_TEXT_VARIATION_URI);
        model = field(form, "Modelo", "Nome do modelo no seu provedor", InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        key = field(form, "Chave da API", "Chave do provedor",
            InputType.TYPE_TEXT_VARIATION_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        key.setTransformationMethod(PasswordTransformationMethod.getInstance());
        key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        key.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        watch(endpoint, this::updateKeyHint);

        Button save = button("Salvar", true);
        save.setOnClickListener(view -> {
            if (value(endpoint).isEmpty() || value(model).isEmpty()) {
                setError("Preencha o endpoint e o modelo.");
                return;
            }
            if ((!hasKey || !savedEndpoint.equals(value(endpoint))) && value(key).isEmpty()) {
                setError("Informe a chave para este endpoint.");
                key.requestFocus();
                return;
            }
            setError("");
            host.save(value(endpoint), value(model), value(key));
        });
        LayoutParams saveSize = spaced(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 13);
        saveSize.gravity = Gravity.END;
        form.addView(save, saveSize);
    }

    private void addPreset(LinearLayout presets, String name, String url) {
        Button preset = button(name, false);
        preset.setOnClickListener(view -> {
            if (url.equals(value(endpoint))) return;
            endpoint.setText(url);
            model.setText(url.equals(savedEndpoint) ? savedModel : "");
            key.setText("");
            updateKeyHint();
            setError("");
        });
        LayoutParams size = width(LayoutParams.WRAP_CONTENT);
        size.setMarginEnd(dp(6));
        presets.addView(preset, size);
    }

    private EditText field(LinearLayout form, String title, String hint, int type) {
        TextView caption = text(title, 13, MUTED, true);
        form.addView(caption, spaced(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 10));
        EditText edit = new EditText(getContext());
        edit.setId(View.generateViewId());
        caption.setLabelFor(edit.getId());
        edit.setSingleLine(true);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | type);
        edit.setImeOptions(EditorInfo.IME_ACTION_NEXT | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        edit.setSaveEnabled(false);
        edit.setTextSize(15);
        edit.setTextColor(TEXT);
        edit.setHintTextColor(MUTED);
        edit.setHint(hint);
        edit.setBackground(surface(13, 0xB71A1433, 0xBF101733, BORDER));
        edit.setPadding(dp(12), dp(10), dp(12), dp(10));
        edit.setMinHeight(dp(46));
        form.addView(edit, spaced(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 4));
        return edit;
    }

    void setConfiguration(String endpoint, String model, boolean hasKey) {
        boolean keepDraft = settingsVisible && (!savedEndpoint.contentEquals(this.endpoint.getText())
            || !savedModel.contentEquals(this.model.getText()) || key.length() > 0);
        savedEndpoint = endpoint == null || endpoint.isEmpty() ? OPENAI : endpoint;
        savedModel = model == null ? "" : model;
        this.hasKey = hasKey;
        configured = hasKey && endpoint != null && !endpoint.isEmpty() && !savedModel.isEmpty();
        if (!keepDraft) {
            if (!savedEndpoint.contentEquals(this.endpoint.getText())) this.endpoint.setText(savedEndpoint);
            if (!savedModel.contentEquals(this.model.getText())) this.model.setText(savedModel);
        }
        updateKeyHint();
        syncSetupStatus();
        syncSend();
    }

    void setConnectionAvailable(boolean value) {
        if (connected == value) return;
        connected = value;
        syncSetupStatus();
        syncSend();
    }

    void showSettings() {
        if (settingsVisible) return;
        hideKeyboard();
        settingsVisible = true;
        settings.setVisibility(VISIBLE);
        chat.setVisibility(GONE);
        title.setText("Configuração");
        back.setContentDescription("Voltar à conversa");
        configure.setVisibility(INVISIBLE);
        endpoint.setText(savedEndpoint);
        model.setText(savedModel);
        key.setText("");
        updateKeyHint();
        settings.scrollTo(0, 0);
        requestFocus();
    }

    void showChat() {
        hideKeyboard();
        settingsVisible = false;
        settings.setVisibility(GONE);
        chat.setVisibility(VISIBLE);
        key.setText("");
        title.setText("Assistente");
        back.setContentDescription("Voltar ao painel");
        configure.setVisibility(VISIBLE);
        requestFocus();
    }

    void addMessage(String role, String content) {
        if (content == null || content.isEmpty()) return;
        guide.setVisibility(GONE);
        boolean user = "user".equals(role);
        LinearLayout bubble = column();
        bubble.setPadding(dp(12), dp(9), dp(12), dp(9));
        bubble.setBackground(user
            ? surface(18, 0xEF452671, 0xEE2A2862, 0x87915CED)
            : surface(18, 0xF11B1937, 0xEE111E40, BORDER));
        LayoutParams bubbleSize = spaced(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 6);
        bubbleSize.gravity = user ? Gravity.END : Gravity.START;
        messages.addView(bubble, bubbleSize);

        TextView author = text(user ? "Você" : "Island", 11, LAVENDER, true);
        bubble.addView(author);
        TextView message = text(content, landscape ? 15 : 16, TEXT, false);
        message.setMaxWidth(Math.max(dp(95), getResources().getDisplayMetrics().widthPixels * 7 / 10));
        message.setTextIsSelectable(true);
        message.setLineSpacing(dp(2), 1);
        bubble.addView(message, spaced(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 4));
        conversation.post(() -> conversation.smoothScrollTo(0, messages.getBottom()));
    }

    void clearMessages() {
        int count = messages.getChildCount() - 1;
        if (count > 0) messages.removeViews(1, count);
        guide.setVisibility(VISIBLE);
    }

    void setBusy(boolean value) {
        busy = value;
        waiting.setVisibility(value ? VISIBLE : GONE);
        syncSend();
    }

    void setDraft(String draft) {
        input.setText(draft == null ? "" : draft);
        input.setSelection(input.length());
    }

    void setError(String value) {
        error.setText(value == null ? "" : value);
        error.setVisibility(value == null || value.isEmpty() ? GONE : VISIBLE);
    }

    void setVoiceStatus(String status) {
        voiceStatus.setText(status == null ? "" : status);
        voiceStatus.setVisibility(status == null || status.isEmpty() ? GONE : VISIBLE);
    }

    private void submit() {
        String message = value(input);
        if (!canSend()) return;
        input.setText("");
        hideKeyboard();
        setError("");
        host.send(message);
    }

    private void syncSend() {
        boolean enabled = canSend();
        send.setEnabled(enabled);
        send.setAlpha(enabled ? 1f : .55f);
    }

    private boolean canSend() {
        return connected && configured && !busy && !value(input).isEmpty();
    }

    private void syncSetupStatus() {
        String notice = !connected ? "Conecte o Island no Windows pelo USB."
            : !configured ? "Configure o assistente no Island do Windows ou aqui no celular." : "";
        if (!notice.contentEquals(setupStatus.getText())) setupStatus.setText(notice);
        setupStatus.setVisibility(notice.isEmpty() ? GONE : VISIBLE);
    }

    private void updateKeyHint() {
        if (key == null) return;
        key.setHint(hasKey && savedEndpoint.equals(value(endpoint))
            ? "Deixe em branco para manter" : "Chave do provedor");
    }

    private void hideKeyboard() {
        InputMethodManager keyboard =
            (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        View focused = findFocus();
        if (keyboard != null && focused != null) {
            keyboard.hideSoftInputFromWindow(focused.getWindowToken(), 0);
            focused.clearFocus();
        }
    }

    private LinearLayout column() {
        LinearLayout result = new LinearLayout(getContext());
        result.setOrientation(VERTICAL);
        return result;
    }

    private Button button(String label, boolean accent) {
        Button button = new Button(getContext());
        button.setText(label);
        button.setTextColor(TEXT);
        button.setTextSize(13);
        button.setAllCaps(false);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setPadding(dp(12), 0, dp(12), 0);
        GradientDrawable fill = accent
            ? surface(15, 0xFF723DC0, 0xFF3C52B7, 0xFFF2C9FF)
            : surface(14, 0x7B332652, 0x6E1E2F58, BORDER);
        GradientDrawable mask = surface(14, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
            ColorStateList.valueOf(0x47FFFFFF), fill, mask));
        return button;
    }

    private TextView text(String value, float size, int color, boolean strong) {
        TextView text = new TextView(getContext());
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setIncludeFontPadding(false);
        if (strong) text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return text;
    }

    private GradientDrawable surface(int radius, int violet, int blue, int border) {
        GradientDrawable fill = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[] {violet, blue});
        fill.setCornerRadius(dp(radius));
        fill.setStroke(dp(1), border);
        return fill;
    }

    private LayoutParams width(int width) {
        return new LayoutParams(width, LayoutParams.WRAP_CONTENT);
    }

    private LayoutParams spaced(int width, int height, int top) {
        LayoutParams params = new LayoutParams(width, height);
        params.topMargin = dp(top);
        return params;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static String value(EditText edit) {
        return edit.getText().toString().trim();
    }

    private static void watch(EditText edit, Runnable changed) {
        edit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable value) { changed.run(); }
        });
    }
}
