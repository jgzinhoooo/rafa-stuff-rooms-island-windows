package com.rafastuffrooms.island;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

final class FootballPanel extends LinearLayout {
    private static final int TEXT = 0xFFF9F7FF;
    private static final int MUTED = 0xFFC5C3DC;
    private static final int VIOLET = 0xFFCC86FF;
    private static final int CYAN = 0xFF6BD6FF;

    private final boolean landscape;
    private final TextView competition;
    private final TextView event;
    private final TextView matchStatus;
    private final TextView clock;
    private final TextView score;
    private final TextView penalties;
    private final TextView homeName;
    private final TextView awayName;
    private final ImageView homeCrest;
    private final ImageView awayCrest;
    private final LinearLayout scorers;
    private final TextView homeScorers;
    private final TextView awayScorers;
    private final LinearLayout stats;
    private Bitmap shownHome;
    private Bitmap shownAway;
    private String lastStats = "";
    private String homeInitials = "";
    private String awayInitials = "";

    FootballPanel(Context context, boolean landscape, JSONObject match, String heading,
                  String eventDetail, Bitmap homeArtwork, Bitmap awayArtwork) {
        super(context);
        this.landscape = landscape;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setBackground(new Frame(dp(landscape ? 34 : 26), dp(1)));
        int side = dp(landscape ? 20 : 12);
        setPadding(side, dp(landscape ? 14 : 13), side, dp(landscape ? 16 : 13));

        competition = label("", landscape ? 15 : 13, MUTED, true);
        competition.setGravity(Gravity.CENTER);
        competition.setMaxLines(2);
        competition.setEllipsize(TextUtils.TruncateAt.END);
        addView(competition, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        event = label("", landscape ? 17 : 15, VIOLET, true);
        event.setGravity(Gravity.CENTER);
        addView(event, spaced(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 6));

        LinearLayout field = column();
        field.setGravity(Gravity.CENTER_HORIZONTAL);
        field.setPadding(dp(landscape ? 12 : 5), dp(landscape ? 11 : 8),
            dp(landscape ? 12 : 5), dp(landscape ? 10 : 8));
        field.setBackground(surface(landscape ? 25 : 19, 0xB20A0E25, 0x81081737, 0x635F5E9C));
        addView(field, spaced(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, landscape ? 10 : 8));

        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        field.addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        LinearLayout home = teamColumn();
        homeCrest = crest();
        homeName = addTeam(home, homeCrest);
        row.addView(home, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));

        LinearLayout center = column();
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        row.addView(center, new LayoutParams(0, LayoutParams.WRAP_CONTENT, landscape ? 1.2f : 1.4f));
        LinearLayout timing = new LinearLayout(context);
        timing.setOrientation(landscape ? HORIZONTAL : VERTICAL);
        timing.setGravity(Gravity.CENTER);
        center.addView(timing);

        matchStatus = label("", landscape ? 11 : 9, TEXT, true);
        matchStatus.setGravity(Gravity.CENTER);
        matchStatus.setSingleLine();
        matchStatus.setPadding(dp(landscape ? 10 : 7), dp(4), dp(landscape ? 10 : 7), dp(4));
        timing.addView(matchStatus);
        clock = label("", landscape ? 19 : 14, TEXT, true);
        clock.setFontFeatureSettings("tnum");
        clock.setGravity(Gravity.CENTER);
        LayoutParams clockSize = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        if (landscape) clockSize.setMarginStart(dp(9));
        else clockSize.topMargin = dp(4);
        timing.addView(clock, clockSize);

        score = label("", landscape ? 60 : 36, TEXT, true);
        score.setGravity(Gravity.CENTER);
        score.setFontFeatureSettings("tnum");
        score.setMaxLines(1);
        score.setAutoSizeTextTypeUniformWithConfiguration(landscape ? 29 : 20,
            landscape ? 60 : 36, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        center.addView(score, new LayoutParams(LayoutParams.MATCH_PARENT, dp(landscape ? 70 : 50)));
        penalties = label("", landscape ? 13 : 11, MUTED, true);
        penalties.setGravity(Gravity.CENTER);
        center.addView(penalties);

        LinearLayout away = teamColumn();
        awayCrest = crest();
        awayName = addTeam(away, awayCrest);
        row.addView(away, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));

        scorers = new LinearLayout(context);
        scorers.setBaselineAligned(false);
        homeScorers = scorerColumn(VIOLET);
        awayScorers = scorerColumn(CYAN);
        scorers.addView(homeScorers, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        scorers.addView(awayScorers, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        field.addView(scorers, spaced(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 7));

        stats = column();
        stats.setVisibility(View.GONE);
        addView(stats, spaced(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 8));
        setMatch(match, heading, eventDetail);
        setCrests(homeArtwork, awayArtwork);
    }

    void setMatch(JSONObject match, String heading, String eventDetail) {
        JSONObject home = match.optJSONObject("home");
        JSONObject away = match.optJSONObject("away");
        String homeTeam = value(home, "name");
        String awayTeam = value(away, "name");
        homeName.setText(homeTeam);
        awayName.setText(awayTeam);

        String name = value(match, "cup");
        if (name.isEmpty()) name = "Futebol";
        text(competition, pair(name, value(match, "stage"), "  ·  "));
        String alert = heading == null || heading.equals(name) || heading.equals("Futebol") ? "" : heading;
        text(event, pair(alert, eventDetail, "  ·  "));

        String time = value(match, "clock");
        String status = status(match, time);
        if (!status.isEmpty() && !TextUtils.equals(status, matchStatus.getText())) {
            matchStatus.setBackground(status.equals("● AO VIVO")
                ? surface(99, 0xFFF04564, 0xFFD7204F, 0xE6FF8A9C)
                : surface(99, 0xB0403268, 0xA72A3263, 0x857F77B2));
        }
        text(matchStatus, status);
        text(clock, status.equals("INTERVALO") || status.equals("ENCERRADO") ? "" : time);
        String homeGoals = goals(home);
        String awayGoals = goals(away);
        score.setText(homeGoals + " – " + awayGoals);
        score.setContentDescription("Placar. " + homeTeam + " " + homeGoals + ", "
            + awayTeam + " " + awayGoals);
        String homePenalties = value(home, "pen");
        String awayPenalties = value(away, "pen");
        text(penalties, homePenalties.isEmpty() || awayPenalties.isEmpty()
            ? "" : "Pênaltis  " + homePenalties + " – " + awayPenalties);

        JSONObject players = match.optJSONObject("scorers");
        String left = players == null ? "" : scorerNames(players.optJSONArray("home"));
        String right = players == null ? "" : scorerNames(players.optJSONArray("away"));
        homeScorers.setText(left);
        awayScorers.setText(right);
        scorers.setVisibility(left.isEmpty() && right.isEmpty() ? View.GONE : View.VISIBLE);
        updateStats(match.optJSONArray("stats"));
        setCrests(shownHome, shownAway);
    }

    void setCrests(Bitmap home, Bitmap away) {
        String initials = initials(homeName.getText().toString());
        if (home != shownHome || !initials.equals(homeInitials) || homeCrest.getDrawable() == null) {
            crestArtwork(homeCrest, home, initials, VIOLET);
        }
        shownHome = home;
        homeInitials = initials;
        initials = initials(awayName.getText().toString());
        if (away != shownAway || !initials.equals(awayInitials) || awayCrest.getDrawable() == null) {
            crestArtwork(awayCrest, away, initials, CYAN);
        }
        shownAway = away;
        awayInitials = initials;
    }

    private TextView addTeam(LinearLayout team, ImageView emblem) {
        int crestSize = dp(landscape ? 82 : 52);
        team.addView(emblem, new LayoutParams(crestSize, crestSize));
        TextView name = label("", landscape ? 18 : 13, TEXT, true);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        team.addView(name, spaced(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 5));
        return name;
    }

    private LinearLayout teamColumn() {
        LinearLayout team = column();
        team.setGravity(Gravity.CENTER);
        team.setPadding(dp(3), 0, dp(3), 0);
        return team;
    }

    private ImageView crest() {
        ImageView image = new ImageView(getContext());
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return image;
    }

    private static void crestArtwork(ImageView image, Bitmap bitmap, String initials, int tint) {
        if (bitmap != null) image.setImageBitmap(bitmap);
        else image.setImageDrawable(new CrestPlaceholder(initials, tint));
    }

    private TextView scorerColumn(int color) {
        TextView players = label("", landscape ? 12 : 11, color, false);
        players.setPadding(dp(4), 0, dp(4), 0);
        players.setGravity(Gravity.CENTER);
        players.setLineSpacing(dp(2), 1);
        return players;
    }

    private void updateStats(JSONArray values) {
        String signature = values == null ? "" : values.toString();
        if (signature.equals(lastStats)) return;
        lastStats = signature;
        stats.removeAllViews();
        stats.setVisibility(View.GONE);
        if (values == null) return;

        LinearLayout row = null;
        int count = 0;
        int columns = landscape ? 4 : 2;
        for (int index = 0; index < values.length(); index++) {
            JSONObject stat = values.optJSONObject(index);
            String title = value(stat, "label");
            String home = value(stat, "home");
            String away = value(stat, "away");
            if (title.isEmpty() || (home.isEmpty() && away.isEmpty())) continue;
            if (count % columns == 0) {
                row = new LinearLayout(getContext());
                stats.addView(row, spaced(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, count == 0 ? 0 : 6));
            }
            LayoutParams tile = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1);
            if (count % columns != 0) tile.setMarginStart(dp(5));
            row.addView(statTile(title, home, away), tile);
            count++;
        }
        if (count > 0) stats.setVisibility(View.VISIBLE);
    }

    private LinearLayout statTile(String title, String home, String away) {
        LinearLayout tile = column();
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(6), dp(7), dp(6), dp(7));
        tile.setBackground(surface(14, 0x922A2059, 0x76203864, 0x695F62A5));
        TextView label = label(title, landscape ? 11 : 10, MUTED, false);
        label.setGravity(Gravity.CENTER);
        tile.addView(label);
        String left = home.isEmpty() ? "—" : home;
        String right = away.isEmpty() ? "—" : away;
        TextView stat = label(left + " × " + right, landscape ? 16 : 14, TEXT, true);
        stat.setGravity(Gravity.CENTER);
        stat.setFontFeatureSettings("tnum");
        tile.addView(stat, spaced(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, 3));

        double leftAmount = percentage(home);
        double rightAmount = percentage(away);
        double total = leftAmount + rightAmount;
        if (leftAmount >= 0 && rightAmount >= 0 && total > 0) {
            LinearLayout scale = new LinearLayout(getContext());
            scale.setBackground(surface(20, CYAN, CYAN, CYAN));
            scale.setClipToOutline(true);
            View proportion = new View(getContext());
            proportion.setBackgroundColor(VIOLET);
            scale.setWeightSum((float) total);
            scale.addView(proportion, new LayoutParams(0, LayoutParams.MATCH_PARENT, (float) leftAmount));
            tile.addView(scale, spaced(LayoutParams.MATCH_PARENT, dp(3), 5));
        }
        return tile;
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(getContext());
        column.setOrientation(VERTICAL);
        return column;
    }

    private LayoutParams spaced(int width, int height, int margin) {
        LayoutParams params = new LayoutParams(width, height);
        params.topMargin = dp(margin);
        return params;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView label = new TextView(getContext());
        label.setIncludeFontPadding(false);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setText(value);
        if (bold) label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return label;
    }

    private static void text(TextView label, String text) {
        if (!TextUtils.equals(label.getText(), text)) label.setText(text);
        int visibility = text.isEmpty() ? View.GONE : View.VISIBLE;
        if (label.getVisibility() != visibility) label.setVisibility(visibility);
    }

    private GradientDrawable surface(int radius, int violet, int blue, int stroke) {
        GradientDrawable result = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[] {violet, blue});
        result.setCornerRadius(dp(radius));
        result.setStroke(dp(1), stroke);
        return result;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static String value(JSONObject object, String key) {
        return object == null || object.isNull(key) ? "" : object.optString(key).trim();
    }

    private static String goals(JSONObject side) {
        String value = value(side, "goals");
        return value.isEmpty() ? "—" : value;
    }

    private static String pair(String left, String right, String separator) {
        if (left == null || left.isEmpty()) return right == null ? "" : right;
        return right == null || right.isEmpty() ? left : left + separator + right;
    }

    private static String scorerNames(JSONArray scorers) {
        if (scorers == null) return "";
        StringBuilder names = new StringBuilder();
        for (int index = 0; index < scorers.length(); index++) {
            JSONObject player = scorers.optJSONObject(index);
            String name = value(player, "name");
            if (name.isEmpty()) continue;
            if (names.length() > 0) names.append('\n');
            names.append(pair(name, value(player, "minute"), "  ·  "));
        }
        return names.toString();
    }

    private static String status(JSONObject match, String clock) {
        String state = value(match, "clockState").toUpperCase(Locale.ROOT);
        if (state.contains("POSTPONED")) return "ADIADO";
        if (state.contains("CANCELED") || state.contains("CANCELLED")) return "CANCELADO";
        if (state.contains("SUSPENDED") || state.contains("ABANDONED")) return "INTERROMPIDO";
        if (match.optBoolean("final") || state.contains("FULL_TIME") || state.contains("FINAL")) {
            return "ENCERRADO";
        }
        if (match.optBoolean("pregame") || state.contains("SCHEDULED")) return "PRÉ-JOGO";
        if (state.contains("HALFTIME") || state.contains("HALF_TIME")) return "INTERVALO";
        if (state.endsWith("_HALF") || state.contains("EXTRA_TIME")
            || state.contains("SHOOTOUT") || state.contains("IN_PROGRESS")
            || match.optBoolean("live") || clock.matches("\\d{1,3}(?:[:+]\\d{1,2})?[′']?")) {
            return "● AO VIVO";
        }
        return "";
    }

    private static double percentage(String value) {
        if (!value.endsWith("%")) return -1;
        try {
            double amount = Double.parseDouble(value.substring(0, value.length() - 1).trim().replace(',', '.'));
            return Double.isFinite(amount) && amount >= 0 && amount <= 100 ? amount : -1;
        } catch (NumberFormatException invalid) {
            return -1;
        }
    }

    private static String initials(String team) {
        StringBuilder result = new StringBuilder(2);
        for (String word : team.split("\\s+")) {
            if (word.isEmpty()) continue;
            result.appendCodePoint(word.codePointAt(0));
            if (result.codePointCount(0, result.length()) == 2) break;
        }
        return result.toString().toUpperCase(Locale.ROOT);
    }

    private static final class CrestPlaceholder extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String text;
        private final int accent;

        CrestPlaceholder(String text, int accent) {
            this.text = text;
            this.accent = accent;
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }

        @Override public void draw(Canvas canvas) {
            Rect rect = getBounds();
            float cx = rect.exactCenterX();
            float cy = rect.exactCenterY();
            float size = Math.min(rect.width(), rect.height());
            paint.setColor((accent & 0x00FFFFFF) | 0x23000000);
            canvas.drawCircle(cx, cy, size * .46f, paint);
            paint.setColor(accent);
            paint.setTextSize(size * .29f);
            canvas.drawText(text, cx, cy - (paint.ascent() + paint.descent()) * .5f, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class Frame extends Drawable {
        private final Paint background = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF panel = new RectF();
        private final float radius;

        Frame(float radius, float border) {
            this.radius = radius;
            outline.setStyle(Paint.Style.STROKE);
            outline.setStrokeWidth(border);
        }

        @Override protected void onBoundsChange(Rect bounds) {
            panel.set(bounds);
            float half = outline.getStrokeWidth() * .5f;
            panel.inset(half, half);
            if (bounds.isEmpty()) return;
            background.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[] {0xD235135C, 0xCE111534, 0xC2182C61, 0xDB092243},
                new float[] {0, .38f, .68f, 1}, Shader.TileMode.CLAMP));
            outline.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.bottom,
                new int[] {0xFFE27AFF, 0xA39B7AEA, 0xBD7C88FE, 0xE26BC9FF},
                null, Shader.TileMode.CLAMP));
        }

        @Override public void draw(Canvas canvas) {
            canvas.drawRoundRect(panel, radius, radius, background);
            canvas.drawRoundRect(panel, radius, radius, outline);
        }

        @Override public void setAlpha(int alpha) {
            background.setAlpha(alpha);
            outline.setAlpha(alpha);
            invalidateSelf();
        }

        @Override public void setColorFilter(ColorFilter filter) {
            background.setColorFilter(filter);
            outline.setColorFilter(filter);
            invalidateSelf();
        }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
