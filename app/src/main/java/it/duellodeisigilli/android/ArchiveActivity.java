package it.duellodeisigilli.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import it.duellodeisigilli.engine.ArchiveGame;
import it.duellodeisigilli.engine.ArchiveGame.Move;
import it.duellodeisigilli.engine.ArchiveGame.State;

public final class ArchiveActivity extends Activity {
    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;
    private static final int LIGHT = 0xffe6baff;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final StringBuilder moves = new StringBuilder();
    private final String[] names = new String[2];
    private final TextView[] players = new TextView[2];
    private LinearLayout content;
    private SharedPreferences preferences;
    private ArchiveStory story;
    private State state;
    private boolean playing;
    private boolean bot;
    private int selected = -1;
    private int lastTile = -1;
    private Future<?> botSearch;
    private int botGeneration;
    private TextView status;
    private TextView hint;
    private TextView alternate;
    private TextView[] tiles;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        preferences = getSharedPreferences("archive", MODE_PRIVATE);
        SharedPreferences duel = getSharedPreferences("duel", MODE_PRIVATE);
        names[0] = duel.getString("amber_name", getString(R.string.default_amber_name));
        names[1] = duel.getString("jade_name", getString(R.string.default_jade_name));
        String game = saved == null ? null : saved.getString("game");
        if (game == null) {
            showGallery();
        } else {
            open(ArchiveStory.valueOf(game));
            if (saved.getBoolean("playing") && state != null) {
                selected = saved.getInt("selected", -1);
                showMatch();
            }
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (story != null) out.putString("game", story.name());
        out.putBoolean("playing", playing);
        out.putInt("selected", selected);
    }

    @Override protected void onDestroy() {
        cancelBot();
        executor.shutdownNow();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (playing) showDetails();
        else if (story != null) showGallery();
        else super.onBackPressed();
    }

    private void screen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Palette.BACKGROUND);
        scroll.setFillViewport(true);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            } else {
                view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        LinearLayout outer = column();
        outer.setGravity(Gravity.CENTER_HORIZONTAL);
        outer.setPadding(dp(16), dp(12), dp(16), dp(20));
        scroll.addView(outer, new ScrollView.LayoutParams(MATCH, WRAP));
        content = new LinearLayout(this) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int width = Math.min(MeasureSpec.getSize(widthSpec), dp(500));
                super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightSpec);
            }
        };
        content.setOrientation(LinearLayout.VERTICAL);
        outer.addView(content, new LinearLayout.LayoutParams(MATCH, WRAP));
        setContentView(scroll);
        scroll.requestApplyInsets();
    }

    private void showGallery() {
        cancelBot();
        story = null;
        playing = false;
        screen();
        add(button("‹ Menu principale", this::finish), 44, 0);
        add(title("Altri giochi"), WRAP, 16);
        add(label("Dopo la tregua, le Due Scuole continuano a sfidarsi nei luoghi della torre.", 16, Palette.MUTED),
                WRAP, 8);
        for (ArchiveStory entry : ArchiveStory.values()) {
            LinearLayout card = column();
            card.setPadding(dp(14), dp(10), dp(14), dp(12));
            card.setBackground(surface(Palette.PANEL, Palette.EDGE));
            card.addView(label(entry.title, 20, Palette.TEXT));
            card.addView(label("Ispirato a " + entry.inspiration, 14, Palette.AMBER));
            card.addView(label(entry.story, 14, Palette.MUTED));
            LinearLayout.LayoutParams play = new LinearLayout.LayoutParams(MATCH, dp(44));
            play.topMargin = dp(8);
            card.addView(button("Apri " + entry.title, () -> open(entry)), play);
            add(card, WRAP, 12);
        }
    }

    private void open(ArchiveStory entry) {
        story = entry;
        moves.setLength(0);
        state = null;
        selected = -1;
        lastTile = -1;
        String transcript = preferences.getString("moves." + story.name(), null);
        bot = preferences.getBoolean("bot." + story.name(), false);
        if (transcript != null) {
            try {
                state = ArchiveGame.restore(story.game, transcript);
                moves.append(transcript);
            } catch (IllegalArgumentException invalid) {
                preferences.edit().remove("moves." + story.name()).remove("bot." + story.name()).apply();
            }
        }
        showDetails();
    }

    private void showDetails() {
        cancelBot();
        playing = false;
        screen();
        add(button("‹ Altri giochi", this::showGallery), 44, 0);
        add(title(story.title), WRAP, 16);
        add(label(story.story, 16, Palette.AMBER), WRAP, 8);
        add(label(story.rules + " " + endRule(), 15, Palette.MUTED), WRAP, 12);
        if (state != null && state.winner == ArchiveGame.NO_WINNER) {
            add(button("Riprendi la partita", this::showMatch), 48, 16);
        }
        add(button("Contro il bot", () -> start(true)), 48, 10);
        add(button("Due giocatori sullo stesso schermo", () -> start(false)), 48, 8);
    }

    private String endRule() {
        if (story.game == ArchiveGame.Game.EXILE) return "A parità di risultato, la partita è pari.";
        String limit = " La partita è pari dopo 120 mosse senza un vincitore.";
        if (story.game == ArchiveGame.Game.EMBERS) return limit.trim();
        return "Perdi se rimani senza mosse legali." + limit;
    }

    private void start(boolean againstBot) {
        if (state != null && state.winner == ArchiveGame.NO_WINNER && moves.length() > 0) {
            new AlertDialog.Builder(this).setTitle("Iniziare una nuova partita?")
                    .setMessage("La partita salvata per questo gioco verrà sostituita.")
                    .setNegativeButton("Annulla", null)
                    .setPositiveButton("Nuova partita", (dialog, button) -> reset(againstBot)).show();
        } else {
            reset(againstBot);
        }
    }

    private void reset(boolean againstBot) {
        bot = againstBot;
        state = ArchiveGame.start(story.game);
        moves.setLength(0);
        selected = -1;
        lastTile = -1;
        save();
        showMatch();
    }

    private void save() {
        preferences.edit().putString("moves." + story.name(), moves.toString())
                .putBoolean("bot." + story.name(), bot).apply();
    }

    private void showMatch() {
        playing = true;
        screen();
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.addView(button("‹ Menu", this::showDetails), new LinearLayout.LayoutParams(0, dp(44), 1));
        TextView rules = button("Regole", () -> new AlertDialog.Builder(this).setTitle(story.title)
                .setMessage(story.rules + " " + endRule()).setPositiveButton("Chiudi", null).show());
        toolbar.addView(rules, new LinearLayout.LayoutParams(0, dp(44), 1));
        add(toolbar, WRAP, 0);
        add(title(story.title), WRAP, 12);
        LinearLayout score = new LinearLayout(this);
        for (int player = 0; player <= 1; player++) {
            TextView card = label("", 14, Palette.color(player));
            card.setPadding(dp(10), dp(10), dp(10), dp(10));
            card.setGravity(Gravity.CENTER);
            card.setBackground(surface(Palette.PANEL, Palette.EDGE));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, WRAP, 1);
            if (player == 1) params.leftMargin = dp(8);
            score.addView(card, params);
            players[player] = card;
        }
        add(score, WRAP, 10);
        status = label("", 18, Palette.TEXT);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(status, WRAP, 10);
        add(board(), WRAP, 8);
        hint = label("", 14, Palette.MUTED);
        add(hint, WRAP, 8);
        alternate = button("", () -> {
            if (state.winner != ArchiveGame.NO_WINNER) showDetails();
            else {
                selected = -1;
                refresh(null);
            }
        });
        add(alternate, 46, 8);
        refresh(null);
        scheduleBot();
    }

    private LinearLayout board() {
        boolean cups = story.game == ArchiveGame.Game.EMBERS;
        int columns = cups ? 4 : ArchiveGame.BOARD_SIZE;
        int rows = cups ? 2 : ArchiveGame.BOARD_SIZE;
        tiles = new TextView[columns * rows];
        int screenWidth = getResources().getConfiguration().screenWidthDp;
        int height = cups ? dp(72) : dp(Math.min(64, Math.max(40, (screenWidth - 48) / columns)));
        LinearLayout grid = column();
        grid.setPadding(dp(5), dp(5), dp(5), dp(5));
        grid.setBackground(surface(0xff171420, Palette.EDGE));
        for (int row = 0; row < rows; row++) {
            LinearLayout line = new LinearLayout(this);
            for (int column = 0; column < columns; column++) {
                int tile = cups && row == 1 ? 7 - column : row * columns + column;
                TextView view = button("", () -> touch(tile));
                view.setTextSize(cups ? 16 : 21);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, height, 1);
                params.setMargins(dp(2), dp(2), dp(2), dp(2));
                line.addView(view, params);
                tiles[tile] = view;
            }
            grid.addView(line, new LinearLayout.LayoutParams(MATCH, WRAP));
        }
        return grid;
    }

    private boolean interactive() {
        return state.winner == ArchiveGame.NO_WINNER && (!bot || state.turn == 0);
    }

    private void touch(int tile) {
        if (!interactive()) return;
        if (story.game != ArchiveGame.Game.EMBERS && state.ownerAt(tile) == state.turn) {
            selected = selected == tile ? -1 : tile;
            refresh(null);
            return;
        }
        int source = story.game == ArchiveGame.Game.EMBERS ? tile : selected;
        List<Move> matches = new ArrayList<>();
        for (Move move : ArchiveGame.moves(state)) {
            if (move.from == source && move.to == tile) matches.add(move);
        }
        if (matches.size() == 1) apply(matches.get(0));
        else if (!matches.isEmpty()) choose(matches);
        else refresh(story.game == ArchiveGame.Game.EMBERS ? "Scegli una coppa piena sulla tua riga."
                : selected < 0 ? "Seleziona una tua pedina." : "Scegli una destinazione evidenziata.");
    }

    private void choose(List<Move> matches) {
        String[] options = new String[matches.size()];
        for (int i = 0; i < options.length; i++) {
            int choice = matches.get(i).choice;
            options[i] = story.game == ArchiveGame.Game.FORGES ? "Accendi fucina " + (choice + 1)
                    : choice == 0 ? "Cattura avanzando" : "Cattura arretrando";
        }
        new AlertDialog.Builder(this).setTitle("Scegli l’azione").setItems(options,
                (dialog, index) -> apply(matches.get(index))).setNegativeButton("Annulla", null).show();
    }

    private void apply(Move move) {
        int escort = state.escort;
        state = ArchiveGame.play(state, move);
        moves.append((char) ('A' + move.encode()));
        selected = -1;
        lastTile = escort == state.escort ? move.to : -1;
        save();
        refresh(null);
        scheduleBot();
    }

    private void refresh(String message) {
        boolean finished = state.winner != ArchiveGame.NO_WINNER;
        boolean active = interactive();
        for (int player = 0; player <= 1; player++) {
            String name = names[player] + (player == 1 && bot ? " · Bot" : "");
            players[player].setText(getString(R.string.archive_player_score, name, score(player)));
        }
        if (finished) {
            status.setText(state.winner == ArchiveGame.DRAW ? "Pareggio" : names[state.winner] + " vince");
        } else {
            status.setText(active ? "Turno di " + names[state.turn] : names[state.turn] + " sta pensando…");
        }

        boolean[] targets = new boolean[tiles.length];
        if (active) {
            for (Move move : ArchiveGame.moves(state)) {
                if (story.game == ArchiveGame.Game.EMBERS || move.from == selected) targets[move.to] = true;
            }
        }
        for (int tile = 0; tile < tiles.length; tile++) presentTile(tile, targets[tile], active);

        if (message != null) hint.setText(message);
        else if (finished && story.game == ArchiveGame.Game.EXILE) hint.setText(getString(R.string.archive_escort_result,
                names[0], escapeTime(state.firstEscortResult), names[1], escapeTime(state.secondEscortResult)));
        else if (finished) hint.setText(R.string.archive_match_end);
        else if (!active) hint.setText(R.string.hint_bot);
        else hint.setText(moveHint());

        boolean mayPlace = active && story.game == ArchiveGame.Game.FORGES && selected >= 0
                && state.stock(state.turn) > 0;
        alternate.setVisibility(finished || mayPlace ? View.VISIBLE : View.GONE);
        alternate.setText(finished ? R.string.archive_back : R.string.archive_place);
    }

    private String score(int player) {
        switch (story.game) {
            case EXILE:
                if (player == state.escort) {
                    return "Scorta · " + (ArchiveGame.ESCORT_LIMIT - state.escortTurns) + " turni rimasti";
                }
                return state.escort == 0 ? "Accerchiamento"
                        : "Accerchiamento\nPrima manche · " + escapeTime(state.firstEscortResult);
            case FORGES: return state.objectives(player) + "/2 fucine · " + state.stock(player) + " in riserva";
            case EMBERS: return state.objectives(player) + "/2 bracieri";
            case CLOISTER: return state.objectives(player) + "/2 lanterne";
            default: return state.objectives(player) + "/2 sigilli";
        }
    }

    private String escapeTime(int elapsed) {
        return elapsed > ArchiveGame.ESCORT_LIMIT ? "fuga fallita" : elapsed + " turni";
    }

    private String moveHint() {
        if (story.game == ArchiveGame.Game.EMBERS) return "Scegli una coppa evidenziata per distribuire le sue braci.";
        if (selected >= 0) return "Tocca una destinazione evidenziata.";
        if (story.game == ArchiveGame.Game.EXILE) {
            return "Manche " + (state.escort + 1) + "/2 · varco " + coordinate(state.openExit()) + " aperto. Seleziona una pedina.";
        }
        if (story.game == ArchiveGame.Game.FORGES && state.stock(state.turn) > 0) {
            return "Tocca una casella evidenziata per posare o seleziona un tuo apprendista.";
        }
        return "Seleziona una tua pedina.";
    }

    private void presentTile(int tile, boolean target, boolean active) {
        TextView view = tiles[tile];
        int objective = state.target(tile);
        int targetOwner = state.targetOwner(tile);
        boolean cups = story.game == ArchiveGame.Game.EMBERS;
        int owner = state.ownerAt(tile);
        int value = state.valueAt(tile);
        int face = owner >= 0 && cups ? (owner == 0 ? 0xff403023 : 0xff1d403b)
                : ArchiveGame.isJunction(tile) ? 0xff30283e : 0xff252035;
        int edge = Palette.EDGE;
        String glyph;
        String description;
        if (cups) {
            int needed = state.temperature(tile);
            glyph = (tile + 1) + " · " + value + (needed > 0 ? "\nBraciere " + needed : "");
            description = "Coppa " + (tile + 1) + ", " + value + " braci";
            if (needed > 0) description += ", braciere con soglia " + needed;
        } else {
            glyph = value == ArchiveGame.MESSENGER ? "✦" : owner == 0 ? "◆" : owner == 1 ? "●" : "";
            description = coordinate(tile);
            if (state.isExit(tile)) {
                boolean open = tile == state.openExit();
                if (glyph.isEmpty()) glyph = open ? "◇" : "×";
                face = open ? 0xff4b3b58 : face;
                description += open ? ", varco aperto" : ", varco chiuso";
            }
            if (objective >= 0) {
                if (glyph.isEmpty()) glyph = String.valueOf(objective + 1);
                face = 0xff4a325e;
                description += ", " + targetName() + " " + (objective + 1);
            }
            if (owner >= 0) description += ", " + (value == ArchiveGame.MESSENGER ? "messaggero di " : "") + names[owner];
        }
        if (targetOwner >= 0) {
            edge = Palette.color(targetOwner);
            description += ", controllato da " + names[targetOwner];
        }
        if (tile == lastTile) face = 0xff423653;
        if (tile == selected || target) edge = Palette.TEXT;
        if (target) {
            description += ", mossa disponibile";
            if (glyph.isEmpty()) glyph = "·";
        }
        view.setText(glyph);
        view.setTextColor(owner >= 0 ? Palette.color(owner) : objective >= 0 ? LIGHT : Palette.TEXT);
        view.setBackground(ripple(face, edge));
        view.setContentDescription(description);
        view.setClickable(active);
        view.setSelected(tile == selected);
    }

    private String targetName() {
        if (story.game == ArchiveGame.Game.FORGES) return "fucina";
        if (story.game == ArchiveGame.Game.CLOISTER) return "lanterna";
        return "sigillo";
    }

    private String coordinate(int tile) {
        return String.valueOf((char) ('A' + tile % ArchiveGame.BOARD_SIZE)) + (tile / ArchiveGame.BOARD_SIZE + 1);
    }

    private void scheduleBot() {
        if (!playing || !bot || state.turn != 1 || state.winner != ArchiveGame.NO_WINNER) return;
        State position = state;
        int generation = ++botGeneration;
        botSearch = executor.submit(() -> {
            Move move = ArchiveGame.botMove(position);
            runOnUiThread(() -> {
                if (generation != botGeneration || !playing || state != position || isDestroyed()) return;
                botSearch = null;
                if (move != null) apply(move);
            });
        });
    }

    private void cancelBot() {
        botGeneration++;
        if (botSearch != null) {
            botSearch.cancel(true);
            botSearch = null;
        }
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView title(String text) {
        TextView view = label(text, 28, Palette.TEXT);
        view.setTypeface(Typeface.create("serif", Typeface.BOLD));
        return view;
    }

    private TextView label(String text, int sp, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(sp);
        view.setTextColor(color);
        return view;
    }

    private TextView button(String text, Runnable action) {
        TextView view = new TextView(this) {
            @Override public CharSequence getAccessibilityClassName() {
                return "android.widget.Button";
            }
        };
        view.setText(text);
        view.setTextSize(15);
        view.setTextColor(Palette.TEXT);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(2), dp(2), dp(2), dp(2));
        view.setBackground(ripple(Palette.PANEL, Palette.EDGE));
        view.setFocusable(true);
        view.setOnClickListener(v -> action.run());
        return view;
    }

    private RippleDrawable ripple(int face, int edge) {
        return new RippleDrawable(ColorStateList.valueOf(0x40ffffff), surface(face, edge),
                surface(Color.WHITE, Color.WHITE));
    }

    private GradientDrawable surface(int face, int edge) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(face);
        shape.setStroke(dp(1), edge);
        shape.setCornerRadius(dp(8));
        return shape;
    }

    private void add(View item, int height, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH, height == WRAP ? WRAP : dp(height));
        params.topMargin = dp(margin);
        content.addView(item, params);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
