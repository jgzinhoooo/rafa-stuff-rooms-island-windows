package com.rafastuffrooms.island;

import android.app.AlertDialog;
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
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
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
    private static final String[] FIRST_SHORTCUTS = {
        "documentos", "downloads", "videos", "imagens", "microsoft edge", "google chrome",
        "obs studio", "nvidia app", "nvidia control panel", "epic games launcher",
        "xbox", "blender", "audacity", "notion", "github desktop", "7-zip file manager"
    };
    private static final String[][] DEFAULT_FAVORITES = {
        {"ea sports fc 27", "fc 27"}, {"roblox player", "roblox"}, {"steam"}, {"discord"},
        {"visual studio code", "vs code"}, {"roblox studio"}, {"spotify"}, {"youtube"}
    };

    private final Host host;
    private final boolean landscape;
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
    private final ViewTreeObserver.OnGlobalLayoutListener layout = this::onVisibleLayout;
    private ViewTreeObserver observer;
    private final LinearLayout computer;
    private final Drawable standaloneFrame;
    private final TextView connection;
    private final TextView notices;
    private final ToolbarAction add;
    private final ToolbarAction edit;
    private final ToolbarAction layoutMode;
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
    private int columns;
    private int compactRows = 2;
    private int favoriteWidth;
    private boolean connected;
    private boolean loading;
    private boolean editing;
    private boolean favoritesOnly;
    private boolean compact;
    private boolean iconsQueued;

    LauncherShortcutsPanel(Context context, boolean landscape, Host host) {
        super(context);
        this.host = host;
        this.landscape = landscape;
        preferences = context.getSharedPreferences("island_launcher_shortcuts", Context.MODE_PRIVATE);
        favorites = loadFavorites();
        compact = preferences.getBoolean("compact", landscape);
        columns = landscape ? (compact ? 8 : 6) : (compact ? 3 : 2);
        favoriteWidth = dp(landscape ? 66 : 78);
        setOrientation(VERTICAL);
        setFocusableInTouchMode(true);
        standaloneFrame = new NeonFrame(dp(landscape ? 32 : 25), dp(1.25f));
        setBackground(standaloneFrame);
        setPadding(dp(landscape ? 10 : 12), dp(landscape ? 8 : 12),
            dp(landscape ? 10 : 12), dp(landscape ? 8 : 12));
        LinearLayout header = row();
        addView(header, fill());
        ImageView emblem = icon(Glyph.GRID, LAVENDER);
        LayoutParams emblemSize = new LayoutParams(dp(landscape ? 32 : 25), dp(landscape ? 32 : 25));
        emblemSize.setMarginEnd(dp(8));
        header.addView(emblem, emblemSize);
        LinearLayout titleBlock = column();
        TextView title = label("Atalhos", landscape ? 24 : 23, TEXT, true);
        title.setAccessibilityHeading(true);
        titleBlock.addView(title);
        TextView subtitle = label(landscape ? "Acesse seus apps, jogos e pastas favoritas."
            : "Apps, jogos e pastas do PC", 11, MUTED, false);
        subtitle.setMaxLines(1);
        subtitle.setEllipsize(TextUtils.TruncateAt.END);
        titleBlock.addView(subtitle);
        header.addView(titleBlock, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1.12f));
        LinearLayout search = createSearch();
        if (landscape) {
            LayoutParams searchSize = new LayoutParams(0, dp(31), 1f);
            searchSize.setMarginEnd(dp(8));
            header.addView(search, searchSize);
        }
        LinearLayout tools = row();
        add = new ToolbarAction("Adicionar", Glyph.PLUS, this::chooseFavorite);
        edit = new ToolbarAction("Editar", Glyph.PENCIL, this::toggleEditing);
        layoutMode = new ToolbarAction("Layout", Glyph.GRID, this::toggleLayout);
        tools.addView(add, toolbarSize(0));
        tools.addView(edit, toolbarSize(3));
        tools.addView(layoutMode, toolbarSize(3));
        if (landscape) header.addView(tools);
        computer = column();
        computer.setPadding(dp(7), dp(4), dp(7), dp(4));
        computer.setBackground(surface(13, 0xB02E1750, 0x9A19294B, 0x67745AAB));
        computer.addView(label("Meu PC", 12, TEXT, true));
        connection = label("Offline", 10, MUTED, true);
        computer.addView(connection);
        LayoutParams computerSize = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        computerSize.setMarginStart(dp(6));
        header.addView(computer, computerSize);
        if (!landscape) {
            LinearLayout toolbarRow = row();
            LayoutParams toolbarSize = fill();
            toolbarSize.topMargin = dp(7);
            toolbarRow.addView(search, new LayoutParams(0, dp(38), 1));
            LayoutParams toolsSize = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            toolsSize.setMarginStart(dp(6));
            toolbarRow.addView(tools, toolsSize);
            addView(toolbarRow, toolbarSize);
        }

        notices = label("", 12, MUTED, false);
        notices.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        notices.setVisibility(GONE);
        addSection(this, notices);

        LinearLayout favoriteBox = section(true);
        addSection(this, favoriteBox);
        LinearLayout favoriteHeader = row();
        favoriteBox.addView(favoriteHeader, fill());
        favoriteHeader.addView(heading(label("Favoritos", landscape ? 15 : 14, TEXT, true), Glyph.STAR),
            new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        favoriteMode = button("Ver todos →", () -> {
            favoritesOnly = !favoritesOnly;
            page = 0;
            rebuild();
        });
        favoriteMode.setMinHeight(dp(24));
        favoriteMode.setTextColor(LAVENDER);
        favoriteMode.setBackground(ripple(surface(8, 0x00000000, 0x00000000, 0), 8));
        favoriteHeader.addView(favoriteMode);
        emptyFavorites = label("Adicione os atalhos que você mais usa.", 12, MUTED, false);
        LayoutParams emptyFavoritesSize = fill();
        emptyFavoritesSize.topMargin = dp(9);
        favoriteBox.addView(emptyFavorites, emptyFavoritesSize);
        HorizontalScrollView favoriteScroll = new HorizontalScrollView(context);
        favoriteScroll.setHorizontalScrollBarEnabled(false);
        favoriteScroll.setClipToPadding(false);
        LayoutParams favoriteScrollSize = fill();
        favoriteScrollSize.topMargin = dp(5);
        favoriteBox.addView(favoriteScroll, favoriteScrollSize);
        favoritesRow = row();
        favoriteScroll.addView(favoritesRow);

        LinearLayout catalog = section(false);
        addSection(this, catalog);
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
            chip.setMinHeight(dp(landscape ? 27 : 35));
            chip.setPadding(dp(landscape ? 9 : 5), dp(3), dp(landscape ? 9 : 5), dp(3));
            if (index > 0) {
                Glyph glyph = index == 1 ? Glyph.GAME : index == 2 ? Glyph.GRID : Glyph.FOLDER;
                Drawable mark = new Icon(glyph, TEXT);
                mark.setBounds(0, 0, dp(13), dp(13));
                chip.setCompoundDrawablesRelative(mark, null, null, null);
                chip.setCompoundDrawablePadding(dp(4));
            }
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
        if (landscape) {
            LayoutParams pageControls = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            pageControls.setMarginStart(dp(6));
            catalogHeader.addView(pages, pageControls);
        } else {
            addSection(catalog, pages);
        }
        previous = button(landscape ? "‹" : "Página anterior", () -> changePage(-1));
        previous.setContentDescription("Página anterior");
        previous.setMinHeight(dp(landscape ? 29 : 38));
        pages.addView(previous);
        more = button(landscape ? "›" : "Próxima página", () -> changePage(1));
        more.setContentDescription("Próxima página");
        more.setMinHeight(dp(landscape ? 29 : 38));
        LayoutParams moreSize = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        moreSize.setMarginStart(dp(6));
        pages.addView(more, moreSize);
        rebuild();
        update(null, false, false, false, "");
    }

    void setEmbedded(boolean embedded) {
        int visibility = embedded ? GONE : VISIBLE;
        if (computer.getVisibility() == visibility) return;
        computer.setVisibility(visibility);
        setBackground(embedded ? null : standaloneFrame);
        int horizontal = dp(landscape ? (embedded ? 8 : 10) : 12);
        int vertical = dp(landscape ? (embedded ? 5 : 8) : 12);
        setPadding(horizontal, vertical, horizontal, vertical);
        if (getWidth() > 0 && updateGridWidth(getWidth())) rebuild();
    }

    void update(JSONArray items, boolean connected, boolean loading, boolean upgradeRequired,
                String error) {
        boolean connectionChanged = this.connected != connected;
        if (!this.connected && connected) requestedIcons.clear();
        if (this.connected != connected) {
            this.connected = connected;
            setText(connection, connected ? "● Online" : "Offline");
            connection.setTextColor(connected ? GREEN : MUTED);
            for (Card card : visibleCards) card.updateAvailability();
        }
        if (this.loading != loading) this.loading = loading;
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
        } else if (connectionChanged && !shortcuts.isEmpty()) {
            rebuild();
        } else {
            updateEmptyGrid();
            updateActions();
            queueIconLoad();
        }
    }

    void setIcon(String id, Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled()) return;
        icons.put(id, bitmap);
        for (Card card : visibleCards) {
            if (id.equals(card.item.id) && !card.isFolder()) card.art.setImageBitmap(bitmap);
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        observer = getViewTreeObserver();
        observer.addOnScrollChangedListener(scrolling);
        observer.addOnGlobalLayoutListener(layout);
        queueIconLoad();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (width > 0 && updateGridWidth(width)) post(this::rebuild);
    }

    private void onVisibleLayout() {
        if (landscape && compact) {
            ViewParent parent = getParent();
            while (parent != null && !(parent instanceof ScrollView)) parent = parent.getParent();
            if (parent instanceof ScrollView) {
                int required = emptyFavorites.getVisibility() == GONE ? 405 : 355;
                if (notices.getVisibility() == VISIBLE) required += 26;
                int nextRows = ((ScrollView) parent).getHeight() >= dp(required) ? 3 : 2;
                if (nextRows != compactRows) {
                    int add = hasAddTile() ? 1 : 0;
                    page = page * (columns * compactRows - add) / (columns * nextRows - add);
                    compactRows = nextRows;
                    post(this::rebuild);
                }
            }
        }
        queueIconLoad();
    }

    private boolean updateGridWidth(int width) {
        int available = Math.max(0, width - getPaddingLeft() - getPaddingRight() - dp(12));
        int minimumWidth = dp(landscape ? (compact ? 56 : 86) : (compact ? 88 : 110));
        int maxColumns = landscape ? (compact ? 8 : 6) : (compact ? 4 : 3);
        int nextColumns = Math.max(2, Math.min(maxColumns, (available + dp(5)) / (minimumWidth + dp(5))));
        int nextFavoriteWidth = Math.max(dp(45), (available - dp(5) * (nextColumns - 1)) / nextColumns);
        if (columns == nextColumns && favoriteWidth == nextFavoriteWidth) return false;
        columns = nextColumns;
        favoriteWidth = nextFavoriteWidth;
        return true;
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
            if (!card.isFolder() && !item.icon.isEmpty() && icons.get(item.id) == null && card.isShown()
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
        seedFavorites();
    }

    private Set<String> loadFavorites() {
        Set<String> previous = new HashSet<>(preferences.getStringSet("favorites", Collections.emptySet()));
        Set<String> ordered = new LinkedHashSet<>();
        try {
            JSONArray saved = new JSONArray(preferences.getString("favorite_order", "[]"));
            for (int index = 0; index < saved.length(); index++) {
                String id = saved.optString(index);
                if (previous.remove(id)) ordered.add(id);
            }
        } catch (org.json.JSONException ignored) {
            // Earlier versions saved a set without ordering.
        }
        ordered.addAll(previous);
        return ordered;
    }

    private void persistFavorites() {
        preferences.edit().putStringSet("favorites", new HashSet<>(favorites))
            .putString("favorite_order", new JSONArray(favorites).toString()).apply();
    }

    private void seedFavorites() {
        if (preferences.contains("favorites")) return;
        boolean hasApps = false;
        for (Shortcut item : shortcuts) {
            if (!"folders".equals(item.group)) {
                hasApps = true;
                break;
            }
        }
        if (!hasApps) return;
        for (String[] aliases : DEFAULT_FAVORITES) {
            Shortcut match = findDefaultFavorite(aliases);
            if (match != null) favorites.add(match.id);
        }
        persistFavorites();
    }

    private Shortcut findDefaultFavorite(String[] aliases) {
        Shortcut prefixed = null;
        for (Shortcut item : shortcuts) {
            if ("folders".equals(item.group) || favorites.contains(item.id)) continue;
            for (String alias : aliases) {
                if (item.search.equals(alias)) return item;
                if (prefixed == null && !"roblox".equals(alias) && item.search.startsWith(alias + " ")) {
                    prefixed = item;
                }
            }
        }
        return prefixed;
    }

    private void chooseFavorite() {
        if (!connected) return;
        List<Shortcut> choices = new ArrayList<>();
        for (Shortcut item : shortcuts) {
            if (!favorites.contains(item.id)) choices.add(item);
        }
        if (choices.isEmpty()) return;
        choices.sort((left, right) -> left.search.compareTo(right.search));
        String[] labels = new String[choices.size()];
        for (int index = 0; index < choices.size(); index++) labels[index] = choices.get(index).name;
        new AlertDialog.Builder(getContext()).setTitle("Adicionar favorito")
            .setItems(labels, (dialog, index) -> {
                String id = choices.get(index).id;
                if (!connected) return;
                for (Shortcut available : shortcuts) {
                    if (id.equals(available.id) && favorites.add(id)) {
                        persistFavorites();
                        rebuild();
                        break;
                    }
                }
            })
            .setNegativeButton("Cancelar", null).show();
    }

    private void toggleLayout() {
        compact = !compact;
        preferences.edit().putBoolean("compact", compact).apply();
        page = 0;
        if (getWidth() > 0) updateGridWidth(getWidth());
        rebuild();
    }

    private void updateActions() {
        add.setAvailable(canAddFavorite());
        edit.setAvailable(!shortcuts.isEmpty());
        layoutMode.setPresentation("Layout", compact ? "Layout compacto. Alternar para espaçado"
            : "Layout espaçado. Alternar para compacto", false);
    }

    private boolean canAddFavorite() {
        if (!connected) return false;
        for (Shortcut item : shortcuts) if (!favorites.contains(item.id)) return true;
        return false;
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
        edit.setPresentation(editing ? "Concluir" : "Editar",
            editing ? "Concluir a edição dos favoritos" : "Editar favoritos", editing);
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
        persistFavorites();
        rebuild();
    }

    private void rebuild() {
        visibleCards.clear();
        favoritesRow.removeAllViews();
        grid.removeAllViews();
        int renderedFavorites = 0;
        for (String id : favorites) {
            if (renderedFavorites >= FAVORITE_STRIP) break;
            for (Shortcut item : shortcuts) {
                if (!id.equals(item.id)) continue;
                LayoutParams size = new LayoutParams(favoriteWidth, dp(tileHeight()));
                if (renderedFavorites > 0) size.setMarginStart(dp(5));
                addCard(favoritesRow, item, size);
                renderedFavorites++;
                break;
            }
        }

        List<Shortcut> eligible = new ArrayList<>();
        for (Shortcut item : shortcuts) {
            boolean favorite = favorites.contains(item.id);
            if ((!favoritesOnly || favorite) && (filter.isEmpty() || item.group.equals(filter))
                && item.search.contains(query)) {
                eligible.add(item);
            }
        }
        eligible.sort((left, right) -> {
            int priority = Integer.compare(catalogPriority(left), catalogPriority(right));
            return priority == 0 ? left.search.compareTo(right.search) : priority;
        });
        boolean hasFavorites = renderedFavorites > 0;
        emptyFavorites.setVisibility(hasFavorites ? GONE : VISIBLE);
        ((View) favoritesRow.getParent()).setVisibility(hasFavorites ? VISIBLE : GONE);
        favoriteMode.setVisibility(hasFavorites || favoritesOnly ? VISIBLE : GONE);
        setText(favoriteMode, favoritesOnly ? "Ver catálogo ←" : "Ver todos →");
        setText(catalogCaption, favoritesOnly ? "Atalhos favoritos" : "Todos os atalhos");

        boolean addTile = hasAddTile();
        int pageSize = landscape && compact ? columns * compactRows : GRID_PAGE;
        if (addTile) pageSize--;
        int totalPages = Math.max(1, (eligible.size() + pageSize - 1) / pageSize);
        page = Math.max(0, Math.min(page, totalPages - 1));
        int firstIndex = pageSize * page;
        int lastIndex = Math.min(eligible.size(), firstIndex + pageSize);
        int shown = 0;
        LinearLayout line = null;
        for (int index = firstIndex; index < lastIndex + (addTile ? 1 : 0); index++) {
            if (shown % columns == 0) {
                line = row();
                line.setBaselineAligned(false);
                LayoutParams rowSize = fill();
                if (shown > 0) rowSize.topMargin = dp(5);
                grid.addView(line, rowSize);
            }
            LayoutParams size = new LayoutParams(0, dp(tileHeight()), 1);
            if (shown % columns > 0) size.setMarginStart(dp(5));
            if (index < lastIndex) addCard(line, eligible.get(index), size);
            else line.addView(addTile(), size);
            shown++;
        }
        if (line != null) {
            while (line.getChildCount() < columns) {
                View spacer = new View(getContext());
                spacer.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                LayoutParams size = new LayoutParams(0, 1, 1);
                size.setMarginStart(dp(5));
                line.addView(spacer, size);
            }
        }
        previous.setVisibility(page > 0 ? VISIBLE : GONE);
        more.setVisibility(page + 1 < totalPages ? VISIBLE : GONE);
        ((View) more.getParent()).setVisibility(totalPages > 1 ? VISIBLE : GONE);
        updateEmptyGrid();
        updateActions();
        queueIconLoad();
    }

    private int catalogPriority(Shortcut item) {
        for (int index = 0; index < FIRST_SHORTCUTS.length; index++) {
            if (FIRST_SHORTCUTS[index].equals(item.search)) return index;
        }
        if ("folders".equals(item.group)) return FIRST_SHORTCUTS.length;
        return FIRST_SHORTCUTS.length + (favorites.contains(item.id) ? 2 : 1);
    }

    private int tileHeight() {
        return landscape ? (compact ? 58 : 70) : (compact ? 65 : 78);
    }

    private boolean hasAddTile() {
        return filter.isEmpty() && query.isEmpty() && !favoritesOnly && canAddFavorite();
    }

    private View addTile() {
        ToolbarAction tile = new ToolbarAction("Adicionar atalho", Glyph.PLUS, this::chooseFavorite);
        tile.setPadding(dp(3), dp(3), dp(3), dp(5));
        tile.glyph.setBackground(null);
        tile.glyph.setPadding(0, 0, 0, 0);
        tile.glyph.setLayoutParams(new LayoutParams(dp(21), dp(21)));
        tile.caption.setText("Adicionar\natalho");
        tile.caption.setTextSize(landscape && compact ? 10 : 11);
        tile.caption.setMaxLines(2);
        GradientDrawable outline = surface(13, 0xD01E3355, 0xD00B1D35, 0);
        outline.setStroke(dp(1), 0xB980A9EF, dp(3), dp(2));
        tile.setBackground(ripple(outline, 13));
        return tile;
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

    private LinearLayout section(boolean favorite) {
        LinearLayout box = column();
        box.setBackground(favorite ? surface(16, 0xB025164B, 0xAB082139, 0xA85668B2)
            : surface(16, 0xA0171735, 0x9D071B31, 0x70627BAC));
        int padding = dp(landscape ? 6 : 8);
        box.setPadding(padding, padding, padding, padding);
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

    private LayoutParams toolbarSize(int margin) {
        LayoutParams size = new LayoutParams(dp(landscape ? 54 : 46), LayoutParams.WRAP_CONTENT);
        size.setMarginStart(dp(margin));
        return size;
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

    private final class ToolbarAction extends LinearLayout {
        final ImageView glyph;
        final TextView caption;
        private boolean highlighted;

        ToolbarAction(String title, Glyph symbol, Runnable action) {
            super(LauncherShortcutsPanel.this.getContext());
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER);
            setMinimumHeight(dp(43));
            setFocusable(true);
            setOnClickListener(view -> {
                hideKeyboard();
                action.run();
            });
            glyph = icon(symbol, TEXT);
            glyph.setPadding(dp(6), dp(6), dp(6), dp(6));
            glyph.setBackground(surface(9, 0xE1233B69, 0xCA071626, 0x8B4387CC));
            int side = dp(landscape ? 30 : 27);
            addView(glyph, new LayoutParams(side, side));
            caption = label(title, landscape ? 11 : 10, TEXT, false);
            caption.setGravity(Gravity.CENTER);
            caption.setMaxLines(1);
            caption.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            LayoutParams captionSize = fill();
            captionSize.topMargin = dp(3);
            addView(caption, captionSize);
            setContentDescription(title);
        }

        void setPresentation(String title, String description, boolean selected) {
            setText(caption, title);
            if (!TextUtils.equals(description, getContentDescription())) setContentDescription(description);
            if (highlighted != selected) {
                highlighted = selected;
                glyph.setBackground(selected ? surface(9, 0xE6753FE0, 0xDC3D3276, 0xD4C689FF)
                    : surface(9, 0xE1233B69, 0xCA071626, 0x8B4387CC));
            }
        }

        void setAvailable(boolean available) {
            setEnabled(available);
            setAlpha(available ? 1f : .48f);
        }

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
                ? surface(13, 0xD4262343, 0xD20C203A, 0xB36965AE)
                : surface(13, 0xDC19263B, 0xDB091828, 0x70476693), 13));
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
            copy.setPadding(dp(3), dp(3), dp(3), dp(3));
            addView(copy, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            boolean folder = isFolder();
            Glyph kind = "games".equals(item.group) ? Glyph.GAME : Glyph.GRID;
            art = icon(kind, kind == Glyph.GAME ? LAVENDER : CYAN);
            if (folder) art.setImageDrawable(new FolderArt(item.search));
            Bitmap bitmap = icons.get(item.id);
            if (!folder && bitmap != null) art.setImageBitmap(bitmap);
            int iconSize = dp(landscape && compact ? 29 : 34);
            copy.addView(art, new LinearLayout.LayoutParams(iconSize, iconSize));
            String name = item.search.equals("visual studio code") ? "VS Code"
                : item.search.equals("roblox player") ? "Roblox" : item.name;
            TextView title = label(name, landscape && compact ? 11 : 12, TEXT, true);
            title.setGravity(Gravity.CENTER);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setMaxLines(landscape && compact ? 1 : 2);
            title.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams titleSize = fill();
            titleSize.topMargin = dp(4);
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

        boolean isFolder() {
            return "folders".equals(item.group);
        }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.Button");
        }
    }

    private enum Glyph { GRID, FOLDER, GAME, SEARCH, STAR, PLUS, PENCIL }

    private static final class FolderArt extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path back = new Path();
        private final Path play = new Path();
        private final LinearGradient face;
        private final String folder;
        private final int tabColor;
        private int alpha = 255;

        FolderArt(String folder) {
            this.folder = folder;
            int light;
            int dark;
            switch (folder) {
                case "downloads":
                    tabColor = 0xFFFFD55A;
                    light = 0xFF6CE1F7;
                    dark = 0xFF21A8C1;
                    break;
                case "videos":
                    tabColor = 0xFFDA9FFF;
                    light = 0xFFAB77F7;
                    dark = 0xFF663EBC;
                    break;
                case "imagens":
                    tabColor = 0xFFFFCA68;
                    light = 0xFFFF8A9E;
                    dark = 0xFFD9527C;
                    break;
                case "area de trabalho":
                    tabColor = 0xFF98D7FF;
                    light = 0xFF71BBF9;
                    dark = 0xFF3D79D0;
                    break;
                case "musicas":
                    tabColor = 0xFFA6F8CB;
                    light = 0xFF70E6B7;
                    dark = 0xFF38A786;
                    break;
                default:
                    tabColor = 0xFFFFDA61;
                    light = 0xFFFFE28D;
                    dark = 0xFFFFBD40;
                    break;
            }
            face = new LinearGradient(4, 9, 19, 21, light, dark, Shader.TileMode.CLAMP);
            back.moveTo(2.4f, 6.3f);
            back.quadTo(2.4f, 4.2f, 4.4f, 4.2f);
            back.lineTo(9, 4.2f);
            back.quadTo(10.2f, 4.2f, 11.2f, 5.5f);
            back.lineTo(12.4f, 6.8f);
            back.lineTo(20.2f, 6.8f);
            back.quadTo(21.8f, 6.8f, 21.8f, 8.8f);
            back.lineTo(21.8f, 18.4f);
            back.lineTo(2.4f, 18.4f);
            back.close();
            play.moveTo(10, 11.3f);
            play.lineTo(16, 14.6f);
            play.lineTo(10, 18);
            play.close();
            paint.setStrokeWidth(1.3f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            int saved = canvas.save();
            canvas.translate(bounds.left, bounds.top);
            canvas.scale(bounds.width() / 24f, bounds.height() / 24f);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(tabColor);
            paint.setAlpha(alpha);
            canvas.drawPath(back, paint);
            paint.setShader(face);
            canvas.drawRoundRect(2.2f, 8.6f, 21.8f, 20.7f, 1.8f, 1.8f, paint);
            paint.setShader(null);
            drawMark(canvas);
            canvas.restoreToCount(saved);
        }

        private void drawMark(Canvas canvas) {
            paint.setColor("downloads".equals(folder) ? 0xFF176275 : 0xFFF6F7FF);
            paint.setAlpha(alpha);
            paint.setStyle(Paint.Style.STROKE);
            switch (folder) {
                case "downloads":
                    canvas.drawLine(12, 11.7f, 12, 16.8f, paint);
                    canvas.drawLine(9.7f, 14.6f, 12, 16.8f, paint);
                    canvas.drawLine(14.3f, 14.6f, 12, 16.8f, paint);
                    canvas.drawLine(9.3f, 18.4f, 14.7f, 18.4f, paint);
                    break;
                case "videos":
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawPath(play, paint);
                    break;
                case "imagens":
                    canvas.drawRoundRect(8.1f, 12.4f, 15.9f, 17.9f, 1, 1, paint);
                    canvas.drawLine(10.5f, 11.4f, 13.5f, 11.4f, paint);
                    canvas.drawCircle(12, 15.2f, 1.2f, paint);
                    break;
                case "area de trabalho":
                    canvas.drawRoundRect(8, 11.7f, 16, 16.4f, .8f, .8f, paint);
                    canvas.drawLine(12, 16.5f, 12, 18.2f, paint);
                    canvas.drawLine(10.2f, 18.2f, 13.8f, 18.2f, paint);
                    break;
                case "musicas":
                    canvas.drawLine(12.2f, 11, 12.2f, 17.3f, paint);
                    canvas.drawLine(12.2f, 11, 15.2f, 12, paint);
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawOval(8.7f, 16.2f, 12.8f, 18.9f, paint);
                    break;
                default:
                    break;
            }
        }

        @Override public int getIntrinsicWidth() { return 24; }
        @Override public int getIntrinsicHeight() { return 24; }
        @Override public void setAlpha(int alpha) { this.alpha = alpha; invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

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
            } else if (glyph == Glyph.PENCIL) {
                path.moveTo(4, 19.5f);
                path.lineTo(5.5f, 14.5f);
                path.lineTo(15.5f, 4.5f);
                path.quadTo(17, 3, 18.5f, 4.5f);
                path.lineTo(19.5f, 5.5f);
                path.quadTo(21, 7, 19.5f, 8.5f);
                path.lineTo(9.5f, 18.5f);
                path.close();
                path.moveTo(13.5f, 6.5f);
                path.lineTo(17.5f, 10.5f);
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
            } else if (glyph == Glyph.PLUS) {
                canvas.drawLine(5, 12, 19, 12, paint);
                canvas.drawLine(12, 5, 12, 19, paint);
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
