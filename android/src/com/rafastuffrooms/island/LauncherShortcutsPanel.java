package com.rafastuffrooms.island;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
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
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

final class LauncherShortcutsPanel extends LinearLayout {
    interface Host {
        void launch(String id);
        void requestIcon(String id, String path);
        void showMusic();
        void showGaming();
        void showControls();
        void close();
    }

    private static final int TEXT = 0xFFF9F6FF;
    private static final int MUTED = 0xFFC4C7DD;
    private static final int LAVENDER = 0xFFE0B3FF;
    private static final int CYAN = 0xFF87DEFF;
    private static final int GREEN = 0xFF78F4B2;
    private static final int GRID_PAGE = 42;
    private static final int FAVORITE_STRIP = 12;
    private static final int ICON_CACHE_KIB = 8 * 1024;
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
    private static final String[] FILTERS = {"", "games", "apps", "folders"};
    private static final String[] FILTER_LABELS = {"Todos", "Jogos", "Apps", "Pastas"};

    private final Host host;
    private final boolean landscape;
    private final int columns;
    private final SharedPreferences preferences;
    private final Set<String> favorites;
    private final Set<String> requestedIcons = new HashSet<>();
    private final List<Shortcut> shortcuts = new ArrayList<>();
    private final List<Card> visibleCards = new ArrayList<>();
    private final LruCache<String, Bitmap> icons = new LruCache<String, Bitmap>(ICON_CACHE_KIB) {
        @Override protected int sizeOf(String id, Bitmap icon) {
            return Math.max(1, icon.getAllocationByteCount() / 1024);
        }
    };
    private final Rect visibleRect = new Rect();
    private final Runnable loadIcons = this::requestVisibleIcons;
    private final ViewTreeObserver.OnScrollChangedListener scrolling = this::queueIconLoad;
    private final ViewTreeObserver.OnGlobalLayoutListener layout = this::queueIconLoad;
    private ViewTreeObserver observer;
    private final TextView connection;
    private final TextView notices;
    private final TextView edit;
    private final TextView music;
    private final TextView gaming;
    private final TextView controls;
    private final TextView favoriteMode;
    private final LinearLayout favoritesRow;
    private final TextView emptyFavorites;
    private final TextView catalogCaption;
    private final LinearLayout grid;
    private final TextView emptyGrid;
    private final TextView previous;
    private final TextView more;
    private final TextView[] filterButtons = new TextView[FILTERS.length];
    private String catalogSignature = "";
    private String filter = "";
    private String query = "";
    private int page;
    private boolean connected;
    private boolean loading;
    private boolean editing;
    private boolean favoritesOnly;
    private boolean iconsQueued;

    LauncherShortcutsPanel(Context context, boolean landscape, Host host) {
        super(context);
        this.host = host;
        this.landscape = landscape;
        int widthDp = getResources().getConfiguration().screenWidthDp;
        columns = landscape ? (widthDp >= 770 ? 7 : 5) : (widthDp >= 355 ? 3 : 2);
        preferences = context.getSharedPreferences("island_launcher_shortcuts", Context.MODE_PRIVATE);
        favorites = new LinkedHashSet<>(preferences.getStringSet("favorites", Collections.emptySet()));
        setOrientation(landscape ? HORIZONTAL : VERTICAL);
        setFocusableInTouchMode(true);
        setBackground(new NeonFrame(dp(landscape ? 32 : 25), dp(1.25f)));
        setPadding(dp(landscape ? 11 : 12), dp(landscape ? 11 : 12),
            dp(landscape ? 11 : 12), dp(landscape ? 11 : 12));
        setBaselineAligned(false);

        LinearLayout navigation = new LinearLayout(context);
        navigation.setOrientation(landscape ? VERTICAL : HORIZONTAL);
        navigation.setGravity(landscape ? Gravity.TOP : Gravity.CENTER_VERTICAL);
        navigation.setBaselineAligned(false);
        if (landscape) {
            navigation.setPadding(dp(7), dp(6), dp(9), dp(6));
            navigation.setBackground(surface(19, 0xB02E1750, 0x6B12192F, 0x4E875BC9));
        }
        LayoutParams navigationSize = new LayoutParams(
            landscape ? dp(126) : LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        if (landscape) navigationSize.setMarginEnd(dp(11));
        else navigationSize.bottomMargin = dp(9);
        addView(navigation, navigationSize);

        LinearLayout computer = landscape ? column() : row();
        computer.setGravity(Gravity.CENTER_VERTICAL);
        TextView computerName = label("Meu PC", landscape ? 17 : 15, TEXT, true);
        computerName.setPadding(0, 0, dp(6), 0);
        computer.addView(computerName);
        connection = label("Offline", 11, MUTED, true);
        computer.addView(connection);
        navigation.addView(computer, landscape ? fill() : new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));

        music = navigationButton("Música", host::showMusic);
        gaming = navigationButton("Gaming", host::showGaming);
        controls = navigationButton("Controles do PC", host::showControls);
        TextView back = navigationButton("Voltar", host::close);
        if (landscape) {
            TextView selected = label("Atalhos", 14, TEXT, true);
            selected.setGravity(Gravity.CENTER_VERTICAL);
            selected.setPadding(dp(9), dp(8), dp(9), dp(8));
            selected.setBackground(surface(12, 0xCB8134CB, 0xCD352781, 0xC2926EF5));
            LayoutParams selectedSize = fill();
            selectedSize.topMargin = dp(15);
            navigation.addView(selected, selectedSize);
            for (TextView link : new TextView[] {music, gaming, controls, back}) {
                LayoutParams linkSize = fill();
                linkSize.topMargin = dp(6);
                navigation.addView(link, linkSize);
            }
        } else {
            navigation.addView(back);
        }

        LinearLayout workspace = column();
        addView(workspace, new LayoutParams(landscape ? 0 : LayoutParams.MATCH_PARENT,
            LayoutParams.WRAP_CONTENT, landscape ? 1 : 0));
        LinearLayout header = row();
        workspace.addView(header, fill());
        ImageView emblem = icon(Glyph.GRID, LAVENDER);
        LayoutParams emblemSize = new LayoutParams(dp(landscape ? 25 : 22), dp(landscape ? 25 : 22));
        emblemSize.setMarginEnd(dp(8));
        header.addView(emblem, emblemSize);
        TextView title = label("Atalhos", landscape ? 25 : 23, TEXT, true);
        title.setAccessibilityHeading(true);
        header.addView(title, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        LinearLayout search = createSearch();
        if (landscape) {
            LayoutParams searchSize = new LayoutParams(0, dp(42), 1.5f);
            searchSize.setMarginEnd(dp(8));
            header.addView(search, searchSize);
        }
        edit = button("Editar", this::toggleEditing);
        header.addView(edit);
        if (!landscape) {
            LayoutParams searchSize = new LayoutParams(LayoutParams.MATCH_PARENT, dp(43));
            searchSize.topMargin = dp(8);
            workspace.addView(search, searchSize);
            LinearLayout links = row();
            for (TextView link : new TextView[] {music, gaming, controls}) {
                LayoutParams linkSize = new LayoutParams(0, LayoutParams.WRAP_CONTENT,
                    link == controls ? 1.4f : 1);
                if (links.getChildCount() > 0) linkSize.setMarginStart(dp(4));
                links.addView(link, linkSize);
            }
            addSection(workspace, links);
        }

        notices = label("", 12, MUTED, false);
        notices.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        notices.setVisibility(GONE);
        addSection(workspace, notices);

        LinearLayout favoriteBox = section();
        addSection(workspace, favoriteBox);
        LinearLayout favoriteHeader = row();
        favoriteBox.addView(favoriteHeader, fill());
        favoriteHeader.addView(heading(label("Favoritos", landscape ? 15 : 14, TEXT, true), Glyph.STAR),
            new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        favoriteMode = button("Ver todos", () -> {
            favoritesOnly = !favoritesOnly;
            page = 0;
            rebuild();
        });
        favoriteMode.setMinHeight(dp(37));
        favoriteHeader.addView(favoriteMode);
        emptyFavorites = label("Segure um atalho para adicioná-lo aos favoritos.", 12, MUTED, false);
        LayoutParams emptyFavoritesSize = fill();
        emptyFavoritesSize.topMargin = dp(9);
        favoriteBox.addView(emptyFavorites, emptyFavoritesSize);
        HorizontalScrollView favoriteScroll = new HorizontalScrollView(context);
        favoriteScroll.setHorizontalScrollBarEnabled(false);
        favoriteScroll.setClipToPadding(false);
        LayoutParams favoriteScrollSize = fill();
        favoriteScrollSize.topMargin = dp(8);
        favoriteBox.addView(favoriteScroll, favoriteScrollSize);
        favoritesRow = row();
        favoriteScroll.addView(favoritesRow);

        LinearLayout catalog = section();
        addSection(workspace, catalog);
        LinearLayout catalogHeader = landscape ? row() : column();
        catalog.addView(catalogHeader, fill());
        catalogCaption = label("Todos os atalhos", landscape ? 15 : 14, TEXT, true);
        LinearLayout heading = heading(catalogCaption, Glyph.GRID);
        catalogHeader.addView(heading, new LayoutParams(landscape ? 0 : LayoutParams.MATCH_PARENT,
            LayoutParams.WRAP_CONTENT, landscape ? 1 : 0));
        LinearLayout chips = row();
        LayoutParams chipsSize = new LayoutParams(landscape ? LayoutParams.WRAP_CONTENT : LayoutParams.MATCH_PARENT,
            LayoutParams.WRAP_CONTENT);
        if (!landscape) chipsSize.topMargin = dp(6);
        catalogHeader.addView(chips, chipsSize);
        for (int index = 0; index < FILTERS.length; index++) {
            String category = FILTERS[index];
            TextView chip = button(FILTER_LABELS[index], () -> setFilter(category));
            chip.setMinHeight(dp(36));
            chip.setPadding(dp(landscape ? 10 : 5), dp(4), dp(landscape ? 10 : 5), dp(4));
            filterButtons[index] = chip;
            LayoutParams chipSize = new LayoutParams(landscape ? LayoutParams.WRAP_CONTENT : 0,
                LayoutParams.WRAP_CONTENT, landscape ? 0 : 1);
            if (index > 0) chipSize.setMarginStart(dp(4));
            chips.addView(chip, chipSize);
        }
        applyFilterStyle();
        grid = column();
        addSection(catalog, grid);
        emptyGrid = label("", 13, MUTED, false);
        catalog.addView(emptyGrid, fill());
        LinearLayout pages = row();
        pages.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        addSection(catalog, pages);
        previous = button("Página anterior", () -> changePage(-1));
        pages.addView(previous);
        more = button("Próxima página", () -> changePage(1));
        LayoutParams moreSize = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        moreSize.setMarginStart(dp(6));
        pages.addView(more, moreSize);
        rebuild();
        update(null, false, false, false, "", false, false);
    }

    void update(JSONArray items, boolean connected, boolean loading, boolean upgradeRequired,
                String error, boolean hasMusic, boolean hasGame) {
        if (!this.connected && connected) requestedIcons.clear();
        if (this.connected != connected) {
            this.connected = connected;
            setText(connection, connected ? "● Online" : "Offline");
            connection.setTextColor(connected ? GREEN : MUTED);
            for (Card card : visibleCards) card.updateAvailability();
        }
        if (this.loading != loading) this.loading = loading;
        enableLink(music, connected && hasMusic);
        enableLink(gaming, connected && hasGame);
        enableLink(controls, true);
        String status = error == null ? "" : error.trim();
        if (status.isEmpty()) {
            if (!connected) status = "Conecte o Island no Windows pelo USB.";
            else if (upgradeRequired) status = "Atualize o Island no Windows para abrir atalhos.";
            else if (loading && shortcuts.isEmpty()) status = "Buscando os atalhos do Windows…";
            else if (editing) status = "Toque nos cards para escolher seus favoritos.";
        }
        setText(notices, status);
        notices.setVisibility(status.isEmpty() ? GONE : VISIBLE);
        String updated = items == null ? "" : items.toString();
        if (!updated.equals(catalogSignature)) {
            catalogSignature = updated;
            importCatalog(items);
            rebuild();
        } else {
            updateEmptyGrid();
            queueIconLoad();
        }
    }

    void setIcon(String id, Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled()) return;
        icons.put(id, bitmap);
        for (Card card : visibleCards) {
            if (id.equals(card.item.id)) card.art.setImageBitmap(bitmap);
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        observer = getViewTreeObserver();
        observer.addOnScrollChangedListener(scrolling);
        observer.addOnGlobalLayoutListener(layout);
        queueIconLoad();
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(loadIcons);
        iconsQueued = false;
        if (observer != null && observer.isAlive()) {
            observer.removeOnScrollChangedListener(scrolling);
            observer.removeOnGlobalLayoutListener(layout);
        }
        observer = null;
        super.onDetachedFromWindow();
    }

    private void queueIconLoad() {
        if (!connected || iconsQueued || !isAttachedToWindow()) return;
        iconsQueued = post(loadIcons);
    }

    private void requestVisibleIcons() {
        iconsQueued = false;
        if (!connected || !isShown()) return;
        for (Card card : visibleCards) {
            Shortcut item = card.item;
            if (!item.icon.isEmpty() && icons.get(item.id) == null && card.isShown()
                && card.getGlobalVisibleRect(visibleRect) && requestedIcons.add(item.id)) {
                host.requestIcon(item.id, item.icon);
            }
        }
    }

    private void importCatalog(JSONArray entries) {
        shortcuts.clear();
        if (entries == null) return;
        Set<String> ids = new HashSet<>();
        for (int index = 0; index < entries.length(); index++) {
            JSONObject item = entries.optJSONObject(index);
            if (item == null) continue;
            String id = value(item, "id");
            String name = value(item, "name");
            String group = value(item, "category");
            if (id.isEmpty() || name.isEmpty() || id.length() > 200 || !ids.add(id)
                || !("games".equals(group) || "apps".equals(group) || "folders".equals(group))) {
                continue;
            }
            shortcuts.add(new Shortcut(id, name, group, value(item, "icon")));
        }
        requestedIcons.retainAll(ids);
    }

    private LinearLayout createSearch() {
        LinearLayout box = row();
        box.setPadding(dp(9), 0, dp(9), 0);
        box.setBackground(surface(24, 0xC01A1C42, 0xCC123451, 0x9D779DD2));
        ImageView loupe = icon(Glyph.SEARCH, MUTED);
        box.addView(loupe, new LayoutParams(dp(17), dp(17)));
        EditText input = new EditText(getContext());
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        input.setTextColor(TEXT);
        input.setHintTextColor(MUTED);
        input.setTextSize(13);
        input.setHint("Buscar atalho");
        input.setPadding(dp(7), 0, 0, 0);
        input.setBackground(null);
        input.setSaveEnabled(false);
        box.addView(input, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1));
        input.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            hideKeyboard();
            return true;
        });
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable text) {
                String normalized = fold(text.toString().trim());
                if (query.equals(normalized)) return;
                query = normalized;
                page = 0;
                rebuild();
            }
        });
        return box;
    }

    private void hideKeyboard() {
        InputMethodManager keyboard =
            (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(getWindowToken(), 0);
    }

    private void setFilter(String category) {
        if (filter.equals(category)) return;
        filter = category;
        page = 0;
        applyFilterStyle();
        rebuild();
    }

    private void applyFilterStyle() {
        for (int index = 0; index < FILTERS.length; index++) {
            TextView chip = filterButtons[index];
            boolean selected = filter.equals(FILTERS[index]);
            chip.setSelected(selected);
            chip.setBackground(buttonSurface(selected));
        }
    }

    private void toggleEditing() {
        editing = !editing;
        setText(edit, editing ? "Concluir" : "Editar");
        edit.setContentDescription(editing ? "Concluir a edição dos favoritos" : "Editar favoritos");
        edit.setBackground(buttonSurface(editing));
        if (editing) {
            setText(notices, "Toque nos cards para escolher seus favoritos.");
            notices.setVisibility(VISIBLE);
        } else if ("Toque nos cards para escolher seus favoritos.".contentEquals(notices.getText())) {
            notices.setVisibility(GONE);
        }
        rebuild();
    }

    private void toggleFavorite(Shortcut item) {
        if (!favorites.remove(item.id)) favorites.add(item.id);
        preferences.edit().putStringSet("favorites", new HashSet<>(favorites)).apply();
        rebuild();
    }

    private void rebuild() {
        visibleCards.clear();
        favoritesRow.removeAllViews();
        grid.removeAllViews();
        int renderedFavorites = 0;
        List<Shortcut> eligible = new ArrayList<>();
        for (Shortcut item : shortcuts) {
            boolean favorite = favorites.contains(item.id);
            if (favorite && renderedFavorites < FAVORITE_STRIP) {
                LayoutParams size = new LayoutParams(dp(landscape ? 86 : 83), dp(landscape ? 76 : 80));
                if (renderedFavorites > 0) size.setMarginStart(dp(6));
                addCard(favoritesRow, item, size);
                renderedFavorites++;
            }
            if ((!favoritesOnly || favorite) && (filter.isEmpty() || item.group.equals(filter))
                && item.search.contains(query)) {
                eligible.add(item);
            }
        }
        boolean hasFavorites = renderedFavorites > 0;
        emptyFavorites.setVisibility(hasFavorites ? GONE : VISIBLE);
        ((View) favoritesRow.getParent()).setVisibility(hasFavorites ? VISIBLE : GONE);
        favoriteMode.setVisibility(hasFavorites || favoritesOnly ? VISIBLE : GONE);
        setText(favoriteMode, favoritesOnly ? "Ver catálogo" : "Ver todos");
        setText(catalogCaption, favoritesOnly ? "Atalhos favoritos" : "Todos os atalhos");

        int totalPages = Math.max(1, (eligible.size() + GRID_PAGE - 1) / GRID_PAGE);
        page = Math.max(0, Math.min(page, totalPages - 1));
        int firstIndex = GRID_PAGE * page;
        int lastIndex = Math.min(eligible.size(), firstIndex + GRID_PAGE);
        int shown = 0;
        LinearLayout line = null;
        for (int index = firstIndex; index < lastIndex; index++) {
            if (shown % columns == 0) {
                line = row();
                line.setBaselineAligned(false);
                if (shown == 0) grid.addView(line, fill());
                else addSection(grid, line);
            }
            LayoutParams size = new LayoutParams(0, dp(landscape ? 78 : 84), 1);
            if (shown % columns > 0) size.setMarginStart(dp(6));
            addCard(line, eligible.get(index), size);
            shown++;
        }
        if (line != null) {
            while (line.getChildCount() < columns) {
                View spacer = new View(getContext());
                spacer.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                LayoutParams size = new LayoutParams(0, 1, 1);
                size.setMarginStart(dp(6));
                line.addView(spacer, size);
            }
        }
        previous.setVisibility(page > 0 ? VISIBLE : GONE);
        more.setVisibility(page + 1 < totalPages ? VISIBLE : GONE);
        ((View) more.getParent()).setVisibility(totalPages > 1 ? VISIBLE : GONE);
        updateEmptyGrid();
        queueIconLoad();
    }

    private void changePage(int offset) {
        page += offset;
        rebuild();
        grid.post(() -> grid.requestRectangleOnScreen(new Rect(0, 0, 1, dp(78))));
    }

    private void addCard(LinearLayout row, Shortcut item, LayoutParams size) {
        Card card = new Card(item);
        visibleCards.add(card);
        row.addView(card, size);
    }

    private void updateEmptyGrid() {
        boolean empty = grid.getChildCount() == 0;
        emptyGrid.setVisibility(empty && connected && !loading ? VISIBLE : GONE);
        if (empty) setText(emptyGrid, shortcuts.isEmpty() ? "O PC não enviou atalhos." : "Nenhum atalho encontrado.");
    }

    private LinearLayout section() {
        LinearLayout box = column();
        box.setBackground(surface(19, 0x881C1541, 0x9D081C34, 0x885D63A5));
        box.setPadding(dp(8), dp(8), dp(8), dp(8));
        return box;
    }

    private LinearLayout heading(TextView text, Glyph glyph) {
        LinearLayout line = row();
        ImageView image = icon(glyph, CYAN);
        LayoutParams size = new LayoutParams(dp(16), dp(16));
        size.setMarginEnd(dp(6));
        line.addView(image, size);
        text.setAccessibilityHeading(true);
        line.addView(text);
        return line;
    }

    private TextView navigationButton(String title, Runnable action) {
        TextView button = button(title, action);
        if (landscape) button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        return button;
    }

    private TextView button(String caption, Runnable action) {
        TextView button = new Link();
        button.setText(caption);
        button.setTextSize(12);
        button.setTextColor(TEXT);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(44));
        button.setPadding(dp(8), dp(4), dp(8), dp(4));
        button.setBackground(buttonSurface(false));
        button.setFocusable(true);
        button.setOnClickListener(view -> {
            hideKeyboard();
            action.run();
        });
        return button;
    }

    private Drawable buttonSurface(boolean highlighted) {
        return ripple(highlighted
            ? surface(12, 0xDF8A36C5, 0xCB43419C, 0xD2B78BFF)
            : surface(12, 0x8A28214E, 0xA0193657, 0x80677DB6), 12);
    }

    private Drawable ripple(Drawable background, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x51CDB7FF), background,
            surface(radius, 0xFFFFFFFF, 0xFFFFFFFF, 0));
    }

    private static void enableLink(TextView button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1 : .46f);
    }

    private ImageView icon(Glyph glyph, int color) {
        ImageView image = new ImageView(getContext());
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setImageDrawable(new Icon(glyph, color));
        image.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        return image;
    }

    private GradientDrawable surface(int radius, int start, int end, int edge) {
        GradientDrawable result = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[] {start, end});
        result.setCornerRadius(dp(radius));
        if (edge != 0) result.setStroke(dp(1), edge);
        return result;
    }

    private TextView label(String content, int size, int color, boolean medium) {
        TextView label = new TextView(getContext());
        label.setIncludeFontPadding(false);
        label.setText(content);
        label.setTextSize(size);
        label.setTextColor(color);
        if (medium) label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return label;
    }

    private LinearLayout row() {
        LinearLayout view = new LinearLayout(getContext());
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(getContext());
        view.setOrientation(VERTICAL);
        return view;
    }

    private void addSection(LinearLayout parent, View view) {
        LayoutParams size = fill();
        size.topMargin = dp(7);
        parent.addView(view, size);
    }

    private static LayoutParams fill() {
        return new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static void setText(TextView view, String text) {
        if (!TextUtils.equals(view.getText(), text)) view.setText(text);
    }

    private static String value(JSONObject object, String key) {
        return object.isNull(key) ? "" : object.optString(key, "").trim();
    }

    private static String fold(String text) {
        return ACCENTS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD))
            .replaceAll("").toLowerCase(Locale.ROOT);
    }

    private static final class Shortcut {
        final String id;
        final String name;
        final String group;
        final String icon;
        final String search;

        Shortcut(String id, String name, String group, String icon) {
            this.id = id;
            this.name = name;
            this.group = group;
            this.icon = icon;
            search = fold(name);
        }
    }

    private final class Link extends TextView {
        Link() { super(LauncherShortcutsPanel.this.getContext()); }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.Button");
        }
    }

    private final class Card extends FrameLayout {
        final Shortcut item;
        final ImageView art;

        Card(Shortcut item) {
            super(LauncherShortcutsPanel.this.getContext());
            this.item = item;
            boolean favorite = favorites.contains(item.id);
            setBackground(ripple(favorite
                ? surface(15, 0xC8422159, 0xC4213157, 0xAB986CC9)
                : surface(15, 0xB6232450, 0xB4112742, 0x746783AC), 15));
            setFocusable(true);
            setOnClickListener(view -> {
                hideKeyboard();
                if (editing) toggleFavorite(item);
                else if (connected) host.launch(item.id);
            });
            setOnLongClickListener(view -> {
                toggleFavorite(item);
                return true;
            });
            updateAvailability();
            setContentDescription((editing ? "Alternar favorito: " : "Abrir no PC: ") + item.name
                + (favorite ? ". Favorito." : ""));

            LinearLayout copy = column();
            copy.setGravity(Gravity.CENTER);
            copy.setPadding(dp(4), dp(4), dp(4), dp(4));
            addView(copy, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            Glyph kind = "folders".equals(item.group) ? Glyph.FOLDER
                : "games".equals(item.group) ? Glyph.GAME : Glyph.GRID;
            int hue = kind == Glyph.FOLDER ? 0xFFFFCF80 : kind == Glyph.GAME ? LAVENDER : CYAN;
            art = icon(kind, hue);
            Bitmap bitmap = icons.get(item.id);
            if (bitmap != null) art.setImageBitmap(bitmap);
            copy.addView(art, new LinearLayout.LayoutParams(dp(landscape ? 33 : 35), dp(landscape ? 33 : 35)));
            TextView title = label(item.name, 12, TEXT, true);
            title.setGravity(Gravity.CENTER);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setMaxLines(2);
            title.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams titleSize = fill();
            titleSize.topMargin = dp(5);
            copy.addView(title, titleSize);

            if (favorite || editing) {
                ImageView star = icon(Glyph.STAR, favorite ? 0xFFFFD58A : MUTED);
                FrameLayout.LayoutParams starSize =
                    new FrameLayout.LayoutParams(dp(13), dp(13), Gravity.TOP | Gravity.END);
                starSize.topMargin = dp(4);
                starSize.setMarginEnd(dp(5));
                addView(star, starSize);
            }
        }

        void updateAvailability() {
            setEnabled(connected || editing);
            setAlpha(connected || editing ? 1 : .56f);
        }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.Button");
        }
    }

    private enum Glyph { GRID, FOLDER, GAME, SEARCH, STAR }

    private static final class Icon extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final Glyph glyph;

        Icon(Glyph glyph, int color) {
            this.glyph = glyph;
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.7f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            if (glyph == Glyph.FOLDER) {
                path.moveTo(3, 7);
                path.lineTo(9, 7);
                path.lineTo(11, 9);
                path.lineTo(20, 9);
                path.lineTo(20, 19);
                path.lineTo(3, 19);
                path.close();
            } else if (glyph == Glyph.GAME) {
                path.moveTo(8, 6);
                path.lineTo(16, 6);
                path.cubicTo(19, 6, 20.2f, 8.2f, 21.3f, 12);
                path.cubicTo(23.3f, 18, 20.7f, 20, 17.4f, 16.7f);
                path.lineTo(15.5f, 15);
                path.lineTo(8.5f, 15);
                path.cubicTo(3.2f, 20.5f, 1.4f, 18.8f, 2.7f, 12);
                path.cubicTo(3.8f, 8.2f, 5, 6, 8, 6);
                path.close();
            } else if (glyph == Glyph.STAR) {
                for (int index = 0; index < 10; index++) {
                    double angle = -Math.PI / 2 + Math.PI * index / 5;
                    float radius = index % 2 == 0 ? 9 : 4.2f;
                    float x = 12 + radius * (float) Math.cos(angle);
                    float y = 12 + radius * (float) Math.sin(angle);
                    if (index == 0) path.moveTo(x, y);
                    else path.lineTo(x, y);
                }
                path.close();
            }
        }

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            int save = canvas.save();
            canvas.translate(bounds.left, bounds.top);
            canvas.scale(bounds.width() / 24f, bounds.height() / 24f);
            if (glyph == Glyph.GRID) {
                canvas.drawRoundRect(3.5f, 3.5f, 10, 10, 1.2f, 1.2f, paint);
                canvas.drawRoundRect(14, 3.5f, 20.5f, 10, 1.2f, 1.2f, paint);
                canvas.drawRoundRect(3.5f, 14, 10, 20.5f, 1.2f, 1.2f, paint);
                canvas.drawRoundRect(14, 14, 20.5f, 20.5f, 1.2f, 1.2f, paint);
            } else if (glyph == Glyph.SEARCH) {
                canvas.drawCircle(10.6f, 10.7f, 5.9f, paint);
                canvas.drawLine(15.1f, 15.1f, 20.5f, 20.5f, paint);
            } else {
                canvas.drawPath(path, paint);
                if (glyph == Glyph.GAME) {
                    canvas.drawLine(6.5f, 10.7f, 10.2f, 10.7f, paint);
                    canvas.drawLine(8.3f, 8.9f, 8.3f, 12.5f, paint);
                    canvas.drawPoint(15.7f, 9.8f, paint);
                    canvas.drawPoint(17.7f, 11.8f, paint);
                }
            }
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
                new int[] {0xE92B124A, 0xEF0C122B, 0xF0092440},
                new float[] {0, .48f, 1}, Shader.TileMode.CLAMP));
            rim.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[] {0xFFE384FF, 0xDE996EFF, 0xE4749BFA, 0xFF47CFFF}, null, Shader.TileMode.CLAMP));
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
