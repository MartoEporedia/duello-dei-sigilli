package it.duellodeisigilli.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import it.duellodeisigilli.engine.Bot;
import it.duellodeisigilli.engine.Duel;

public final class MainActivity extends Activity {
    private static final String[] NAME_KEYS = {"amber_name", "jade_name"};
    private static final int[] DEFAULT_NAMES = {R.string.default_amber_name, R.string.default_jade_name};
    private static final int MAX_NAME_LENGTH = 24;
    private static final int CREAM = 0xff211722;
    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;

    private final ExecutorService botExecutor = Executors.newSingleThreadExecutor();
    private final StringBuilder transcript = new StringBuilder();
    private final String[] playerNames = new String[DEFAULT_NAMES.length];
    private LinearLayout content;
    private SharedPreferences preferences;
    private Duel.State state = Duel.start();
    private Duel.Kind mode = Duel.Kind.STEP;
    private Duel.Move preview;
    private Duel.Move lastMove;
    private boolean hasMatch;
    private boolean againstBot;
    private boolean showingMatch;
    private MenuScreen menuScreen = MenuScreen.HOME;
    private Bot.Difficulty browsingDifficulty;
    private Bot.Difficulty matchDifficulty;
    private Future<?> botSearch;
    private int searchGeneration;

    private ArenaView arena;
    private TextView turn;
    private TextView hint;
    private TextView confirm;
    private TextView leverButton;
    private TextView nextTrial;
    private TextView retryTrial;
    private TextView siegeStatus;
    private final TextView[] wallCount = new TextView[2];
    private final LinearLayout[] playerCards = new LinearLayout[2];
    private final TextView[] controls = new TextView[3];

    private enum MenuScreen { HOME, DIFFICULTIES, TRIALS }

    @Override
    public void onCreate(Bundle saved) {
        super.onCreate(saved);
        preferences = getSharedPreferences("duel", MODE_PRIVATE);
        for (int i = 0; i < playerNames.length; i++) {
            playerNames[i] = preferences.getString(NAME_KEYS[i], getString(DEFAULT_NAMES[i]));
        }
        loadMatch();
        if (saved != null && saved.getBoolean("match") && hasMatch) {
            showMatch();
            int modeIndex = saved.getInt("mode");
            if (modeIndex >= 0 && modeIndex < controls.length && canPlay()) {
                mode = Duel.Kind.values()[modeIndex];
                if (mode != Duel.Kind.STEP && saved.containsKey("preview")) {
                    preview = Duel.Move.decode(saved.getInt("preview"));
                }
                refresh(null);
            }
        } else {
            restoreMenu(saved);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("match", showingMatch);
        out.putString("menuScreen", menuScreen.name());
        if (browsingDifficulty != null) out.putString("browsingDifficulty", browsingDifficulty.name());
        out.putInt("mode", mode.ordinal());
        if (preview != null) {
            out.putInt("preview", preview.encode());
        }
    }

    @Override
    protected void onDestroy() {
        cancelBot();
        botExecutor.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (!showingMatch && menuScreen == MenuScreen.TRIALS && browsingDifficulty != null) {
            showDifficulties();
        } else if (showingMatch || menuScreen != MenuScreen.HOME) {
            showHome();
        } else {
            super.onBackPressed();
        }
    }

    private void restoreMenu(Bundle saved) {
        String screen = saved == null ? null : saved.getString("menuScreen");
        if (MenuScreen.DIFFICULTIES.name().equals(screen)) {
            showDifficulties();
        } else if (MenuScreen.TRIALS.name().equals(screen)) {
            String difficulty = saved.getString("browsingDifficulty");
            showTournament(difficulty == null ? null : Bot.Difficulty.valueOf(difficulty));
        } else {
            showHome();
        }
    }

    private void loadMatch() {
        hasMatch = preferences.getBoolean("hasMatch", false);
        againstBot = preferences.getBoolean("bot", true);
        if (!hasMatch) {
            return;
        }
        try {
            String moves = preferences.getString("moves", "");
            Duel.Move[] playedMoves = new Duel.Move[moves.length()];
            for (int i = 0; i < playedMoves.length; i++) {
                playedMoves[i] = Duel.Move.decode(moves.charAt(i) - 'A');
            }
            String fallback = (preferences.getBoolean("fullRowGoal", false)
                    ? Duel.Mode.CLASSIC : Duel.Mode.FIXED_SEALS).name();
            Duel.Mode savedMode = Duel.Mode.valueOf(preferences.getString("duelMode", fallback));
            state = savedMode == Duel.Mode.SIEGE && !preferences.getBoolean("rebalancedSiege", false)
                    ? Duel.restoreLegacySiege(playedMoves) : Duel.restore(savedMode, playedMoves);
            String difficulty = preferences.getString("matchDifficulty", null);
            matchDifficulty = againstBot && difficulty != null ? Bot.Difficulty.valueOf(difficulty) : null;
            boolean newSiegeRound = savedMode == Duel.Mode.SIEGE && state.siegeTurns() == 0;
            lastMove = playedMoves.length == 0 || newSiegeRound ? null : playedMoves[playedMoves.length - 1];
            transcript.append(moves);
        } catch (IllegalArgumentException invalidSave) {
            state = Duel.start();
            lastMove = null;
            hasMatch = false;
            matchDifficulty = null;
            preferences.edit().remove("hasMatch").remove("bot").remove("moves")
                    .remove("fullRowGoal").remove("duelMode").remove("matchDifficulty").remove("rebalancedSiege").apply();
        }
    }

    private void saveMatch() {
        SharedPreferences.Editor update = preferences.edit()
                .putBoolean("hasMatch", hasMatch).putBoolean("bot", againstBot)
                .putString("duelMode", state.mode().name()).putString("moves", transcript.toString());
        if (state.mode() == Duel.Mode.SIEGE) {
            update.putBoolean("rebalancedSiege", state.siegeWallLimit() == Duel.SIEGE_WALLS);
        } else {
            update.remove("rebalancedSiege");
        }
        if (matchDifficulty == null) {
            update.remove("matchDifficulty");
        } else {
            update.putString("matchDifficulty", matchDifficulty.name());
            int cleared = trialsCleared(matchDifficulty);
            int chapter = Tournament.forMode(state.mode()).ordinal();
            if (state.winner == 0 && chapter == cleared) {
                update.putInt(progressKey(matchDifficulty), cleared + 1);
            }
        }
        update.apply();
    }

    private static String progressKey(Bot.Difficulty difficulty) {
        return "trialsCleared." + difficulty.name();
    }

    private int trialsCleared(Bot.Difficulty difficulty) {
        int cleared = preferences.getInt(progressKey(difficulty), 0);
        return Math.max(0, Math.min(cleared, Tournament.values().length));
    }

    private boolean canStart(Tournament trial, Bot.Difficulty difficulty) {
        return difficulty == null || trial.ordinal() <= trialsCleared(difficulty);
    }

    private void startMatch(Tournament trial, Bot.Difficulty difficulty) {
        if (!canStart(trial, difficulty)) return;
        if (hasMatch && transcript.length() > 0 && state.winner == Duel.NO_WINNER) {
            new AlertDialog.Builder(this)
                    .setTitle("Iniziare un nuovo duello?")
                    .setMessage("La partita in corso verrà sostituita.")
                    .setNegativeButton("Annulla", null)
                    .setPositiveButton("Nuovo duello", (dialog, button) -> resetMatch(trial, difficulty))
                    .show();
        } else {
            resetMatch(trial, difficulty);
        }
    }

    private void resetMatch(Tournament trial, Bot.Difficulty difficulty) {
        cancelBot();
        hasMatch = true;
        againstBot = difficulty != null;
        matchDifficulty = difficulty;
        state = Duel.start(trial.mode);
        lastMove = null;
        transcript.setLength(0);
        saveMatch();
        showMatch();
    }

    private void screen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setBackgroundColor(Palette.BACKGROUND);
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
        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        center.setPadding(dp(16), dp(8), dp(16), dp(18));
        scroll.addView(center, new ScrollView.LayoutParams(MATCH, WRAP));
        content = new LinearLayout(this) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                int max = Math.min(MeasureSpec.getSize(widthSpec), dp(496));
                super.onMeasure(MeasureSpec.makeMeasureSpec(max, MeasureSpec.EXACTLY), heightSpec);
            }
        };
        content.setOrientation(LinearLayout.VERTICAL);
        center.addView(content, new LinearLayout.LayoutParams(MATCH, WRAP));
        setContentView(scroll);
        scroll.requestApplyInsets();
    }

    private void showHome() {
        showingMatch = false;
        menuScreen = MenuScreen.HOME;
        browsingDifficulty = null;
        cancelBot();
        screen();
        add(label("Torneo delle due scuole", 13, Palette.AMBER, true), WRAP, 18);
        content.getChildAt(0).setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        add(new SigilView(this), 205, 6);
        TextView title = label("Duello dei Sigilli", 44, Palette.TEXT, false);
        title.setTypeface(Typeface.create("serif", Typeface.BOLD));
        title.setGravity(Gravity.CENTER);
        add(title, WRAP, 0);
        TextView premise = label(getString(R.string.duel_premise), 16, Palette.MUTED, false);
        premise.setGravity(Gravity.CENTER);
        add(premise, WRAP, 10);
        if (hasMatch && state.winner == Duel.NO_WINNER) {
            add(button("Riprendi il duello", true, this::showMatch), 52, 24);
            add(button("Contro il bot", false, this::showDifficulties), 50, 9);
        } else {
            add(button("Contro il bot", true, this::showDifficulties), 52, 24);
        }
        add(button("Due giocatori sullo stesso schermo", false, () -> showTournament(null)), 50, 9);
        add(button("Altri giochi", true, () -> startActivity(new Intent(this, ArchiveActivity.class))), 50, 9);
        add(button(getString(R.string.customize_names), false, this::showNameEditor), 48, 9);
        add(button("Regole del duello", false, this::showRules), 48, 9);
    }

    private void showNameEditor() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(24), dp(12), dp(24), dp(16));
        EditText[] fields = new EditText[playerNames.length];
        for (int i = 0; i < fields.length; i++) {
            String defaultName = getString(DEFAULT_NAMES[i]);
            EditText field = new EditText(this);
            field.setId(View.generateViewId());
            field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
            field.setSingleLine(true);
            field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAX_NAME_LENGTH)});
            field.setSelectAllOnFocus(true);
            field.setHint(defaultName);
            field.setText(playerNames[i]);
            fields[i] = field;

            TextView caption = label(getString(R.string.player_name_label, defaultName), 14, Palette.color(i), true);
            caption.setLabelFor(field.getId());
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH, WRAP);
            if (i > 0) {
                params.topMargin = dp(12);
            }
            form.addView(caption, params);
            form.addView(field, new LinearLayout.LayoutParams(MATCH, WRAP));
        }
        TextView hint = label(getString(R.string.default_name_hint), 13, Palette.MUTED, false);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(MATCH, WRAP);
        hintParams.topMargin = dp(8);
        form.addView(hint, hintParams);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        new AlertDialog.Builder(this)
                .setTitle(R.string.customize_names)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save_names, (dialog, button) -> {
                    SharedPreferences.Editor editor = preferences.edit();
                    for (int i = 0; i < fields.length; i++) {
                        String name = fields[i].getText().toString().replace('\n', ' ').replace('\r', ' ').trim();
                        if (name.isEmpty()) {
                            playerNames[i] = getString(DEFAULT_NAMES[i]);
                            editor.remove(NAME_KEYS[i]);
                        } else {
                            playerNames[i] = name;
                            editor.putString(NAME_KEYS[i], name);
                        }
                    }
                    editor.apply();
                })
                .show();
    }

    private void showDifficulties() {
        showingMatch = false;
        menuScreen = MenuScreen.DIFFICULTIES;
        browsingDifficulty = null;
        cancelBot();
        screen();
        add(button("‹ Menu", false, this::showHome), 42, 2);
        add(menuTitle(getString(R.string.choose_difficulty)), WRAP, 18);
        add(label(getString(R.string.campaign_rule), 15, Palette.MUTED, false), WRAP, 8);
        for (Bot.Difficulty difficulty : Bot.Difficulty.values()) {
            String title = getString(R.string.difficulty_progress, difficultyName(difficulty),
                    trialsCleared(difficulty), Tournament.values().length);
            add(button(title, false, () -> showTournament(difficulty)), 52, 12);
        }
    }

    private TextView menuTitle(String title) {
        TextView view = label(title, 29, Palette.TEXT, true);
        view.setTypeface(Typeface.create("serif", Typeface.BOLD));
        return view;
    }

    private String difficultyName(Bot.Difficulty difficulty) {
        switch (difficulty) {
            case EASY: return getString(R.string.difficulty_easy);
            case MEDIUM: return getString(R.string.difficulty_medium);
            case HARD: return getString(R.string.difficulty_hard);
        }
        throw new AssertionError(difficulty);
    }

    private void showTournament(Bot.Difficulty difficulty) {
        showingMatch = false;
        menuScreen = MenuScreen.TRIALS;
        browsingDifficulty = difficulty;
        cancelBot();
        screen();
        if (difficulty == null) {
            add(button("‹ Menu", false, this::showHome), 42, 2);
        } else {
            add(button(getString(R.string.back_to_difficulties), false, this::showDifficulties), 42, 2);
        }
        add(menuTitle("Torneo delle Due Scuole"), WRAP, 18);
        if (difficulty != null) {
            add(label(getString(R.string.difficulty_progress, difficultyName(difficulty),
                    trialsCleared(difficulty), Tournament.values().length), 15, Palette.AMBER, true), WRAP, 8);
        }
        Tournament previous = null;
        for (Tournament event : Tournament.values()) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            card.setBackground(surface(Palette.PANEL, Palette.EDGE, 12));
            card.addView(label(event.chapter, 13, Palette.AMBER, true));
            card.addView(label(event.title, 21, Palette.TEXT, true));
            if (canStart(event, difficulty)) {
                card.addView(label(event.story, 14, Palette.MUTED, false));
                boolean cleared = difficulty != null && event.ordinal() < trialsCleared(difficulty);
                String action = getString(cleared ? R.string.replay_chapter : R.string.play_chapter, event.title);
                LinearLayout.LayoutParams play = new LinearLayout.LayoutParams(MATCH, dp(46));
                play.topMargin = dp(9);
                card.addView(button(action, false, () -> startMatch(event, difficulty)), play);
            } else {
                card.addView(label(getString(R.string.locked_chapter, previous.title), 14, Palette.MUTED, false));
            }
            add(card, WRAP, 12);
            previous = event;
        }
    }

    private void showMatch() {
        showingMatch = true;
        menuScreen = MenuScreen.HOME;
        browsingDifficulty = null;
        mode = Duel.Kind.STEP;
        preview = null;
        screen();
        LinearLayout toolbar = row();
        toolbar.addView(button("‹ Menu", false, this::showHome), new LinearLayout.LayoutParams(WRAP, dp(42)));
        Tournament event = Tournament.forMode(state.mode());
        String caption = event == Tournament.CLASSIC ? "Duello dei Sigilli" : event.title;
        TextView title = label(caption, 21, Palette.TEXT, false);
        title.setTypeface(Typeface.create("serif", Typeface.BOLD));
        title.setGravity(Gravity.CENTER);
        toolbar.addView(title, new LinearLayout.LayoutParams(0, WRAP, 1));
        toolbar.addView(button("Regole", false, this::showRules), new LinearLayout.LayoutParams(WRAP, dp(42)));
        add(toolbar, WRAP, 2);

        LinearLayout players = row();
        for (int i = 0; i < 2; i++) {
            int color = Palette.color(i);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(7), dp(12), dp(7));
            playerCards[i] = card;
            TextView name = label((i == 0 ? "◆ " : "● ") + playerNames[i], 15, color, true);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(name);
            String role = "Giocatore";
            if (i == 1 && againstBot) {
                role = matchDifficulty == null ? "Bot" : getString(R.string.bot_difficulty, difficultyName(matchDifficulty));
            }
            card.addView(label(role, 12, Palette.MUTED, false));
            wallCount[i] = label("", 12, Palette.TEXT, true);
            card.addView(wallCount[i]);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, WRAP, 1);
            if (i == 1) {
                params.leftMargin = dp(8);
            }
            players.addView(card, params);
        }
        add(players, WRAP, 12);
        turn = label("", 19, Palette.TEXT, true);
        turn.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(turn, WRAP, 11);
        if (state.mode() == Duel.Mode.SIEGE) {
            siegeStatus = label("", 13, Palette.MUTED, false);
            add(siegeStatus, WRAP, 5);
        } else {
            siegeStatus = null;
        }
        arena = new ArenaView(this, playerNames, this::select);
        add(arena, WRAP, 8);

        LinearLayout actions = row();
        String[] names = {"Avanza", "Orizzontale", "Verticale"};
        for (int i = 0; i < controls.length; i++) {
            Duel.Kind choice = Duel.Kind.values()[i];
            controls[i] = button(names[i], false, () -> setMode(choice));
            if (choice != Duel.Kind.STEP) {
                controls[i].setContentDescription("Muro " + names[i].toLowerCase(java.util.Locale.ITALIAN));
            }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(44), 1);
            if (i > 0) {
                params.leftMargin = dp(6);
            }
            actions.addView(controls[i], params);
        }
        add(actions, WRAP, 10);
        if (state.mode() == Duel.Mode.GATES) {
            leverButton = button("Aziona la leva", false, this::operateLever);
            add(leverButton, 44, 7);
        } else {
            leverButton = null;
        }

        hint = label("", 13, Palette.MUTED, false);
        hint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(hint, WRAP, 7);
        confirm = button("Evoca muro", true, this::confirmWall);
        add(confirm, 46, 8);
        nextTrial = button("Prossima prova", true, () -> {
            Tournament next = unlockedNextTrial();
            if (next != null) startMatch(next, matchDifficulty);
        });
        add(nextTrial, 46, 8);
        retryTrial = button(getString(R.string.retry_trial), true, () -> {
            if (mayRetryTrial()) startMatch(Tournament.forMode(state.mode()), matchDifficulty);
        });
        add(retryTrial, 46, 8);
        refresh(null);
        scheduleBot();
    }

    private void showRules() {
        boolean fixedSeals = showingMatch && state.hasFixedSeals();
        Tournament event = Tournament.forMode(showingMatch ? state.mode() : Duel.Mode.CLASSIC);
        String victoryRule = fixedSeals
                ? "Vince chi raggiunge uno dei due sigilli del proprio colore sul lato opposto."
                : event.rule;
        String captureRule = fixedSeals ? " Se presidia un tuo sigillo adiacente, puoi raggiungerlo comunque." : "";
        String walls = event == Tournament.SIEGE
                ? getString(R.string.siege_walls_rule, state.siegeWallLimit())
                : "Ogni mago dispone di otto muri.";
        if (event == Tournament.SIEGE) {
            victoryRule = getString(R.string.siege_victory_rule, state.siegeLimit());
        }
        if (fixedSeals) walls += " Deve restare una via verso ciascun sigillo ancora raggiungibile.";
        new AlertDialog.Builder(this)
                .setTitle("Regole del duello")
                .setMessage(victoryRule + "\n\n"
                        + "A ogni turno puoi avanzare di una casella in orizzontale o in verticale. "
                        + "Se l’avversario è adiacente, puoi saltarlo. Se un muro o il bordo blocca il salto, "
                        + "puoi aggirarlo di lato." + captureRule + "\n\n"
                        + walls + " Per evocare un muro, scegli un orientamento, tocca un incrocio e conferma. "
                        + "I muri non possono incrociarsi o sovrapporsi.")
                .setPositiveButton("Chiudi", null)
                .show();
    }

    private boolean canPlay() {
        return state.winner == Duel.NO_WINNER && (!againstBot || state.turn == 0);
    }

    private void setMode(Duel.Kind selection) {
        if (canPlay() && selection != mode) {
            preview = null;
            mode = selection;
            refresh(null);
        }
    }

    private void select(int x, int y) {
        if (!canPlay()) {
            return;
        }
        Duel.Move move = new Duel.Move(mode, x, y);
        Duel.Error error = Duel.check(state, move);
        if (mode == Duel.Kind.STEP && error == Duel.Error.NONE) {
            play(move);
        } else if (mode == Duel.Kind.STEP) {
            refresh(errorMessage(error));
        } else {
            preview = move;
            refresh(error == Duel.Error.NONE ? null : errorMessage(error));
        }
    }

    private void confirmWall() {
        if (state.winner != Duel.NO_WINNER) {
            showHome();
            return;
        }
        if (canPlay() && preview != null && Duel.check(state, preview) == Duel.Error.NONE) {
            play(preview);
        }
    }

    private void operateLever() {
        if (!canPlay()) return;
        Duel.Move move = Duel.leverMove(state);
        if (move == null) return;
        Duel.Error error = Duel.check(state, move);
        if (error == Duel.Error.NONE) play(move);
        else refresh(errorMessage(error));
    }

    private void play(Duel.Move move) {
        int attacker = state.siegeAttacker();
        state = Duel.play(state, move);
        boolean swapped = attacker != state.siegeAttacker();
        lastMove = swapped ? null : move;
        transcript.append((char) ('A' + move.encode()));
        mode = Duel.Kind.STEP;
        preview = null;
        saveMatch();
        refresh(null);
        if (swapped) turn.announceForAccessibility("Seconda manche. I ruoli si invertono.");
        scheduleBot();
    }

    private void scheduleBot() {
        if (!showingMatch || !againstBot || state.turn != 1 || state.winner != Duel.NO_WINNER) {
            return;
        }
        Duel.State position = state;
        Bot.Difficulty difficulty = matchDifficulty == null ? Bot.Difficulty.HARD : matchDifficulty;
        int generation = ++searchGeneration;
        botSearch = botExecutor.submit(() -> {
            Duel.Move move = Bot.choose(position, difficulty);
            runOnUiThread(() -> {
                if (generation != searchGeneration || !showingMatch || state != position) {
                    return;
                }
                botSearch = null;
                if (move != null) {
                    play(move);
                } else {
                    refresh("Torna al menu e riprendi il duello per riprovare.");
                }
            });
        });
    }

    private void cancelBot() {
        searchGeneration++;
        if (botSearch != null) {
            botSearch.cancel(true);
            botSearch = null;
        }
    }

    private void refresh(String message) {
        int current = state.winner == Duel.NO_WINNER ? state.turn : state.winner;
        boolean draw = state.winner == Duel.DRAW;
        int color = draw ? Palette.TEXT : Palette.color(current);
        boolean finished = state.winner != Duel.NO_WINNER;
        boolean interactive = canPlay();
        turn.setTextColor(color);
        if (draw) {
            turn.setText(R.string.siege_draw);
        } else if (finished) {
            turn.setText(getString(R.string.winner, playerNames[current]));
        } else {
            turn.setText(getString(interactive ? R.string.current_turn : R.string.bot_turn, playerNames[current]));
        }
        for (int i = 0; i < 2; i++) {
            playerCards[i].setBackground(surface(Palette.PANEL, current == i ? color : Palette.EDGE, 12));
            int reserve = state.walls(i);
            String walls = getResources().getQuantityString(R.plurals.wall_reserve, reserve, reserve);
            wallCount[i].setText(state.mode() == Duel.Mode.RUNES
                    ? getString(R.string.runes_and_walls, state.collectedRunes(i), Duel.RUNES_TO_WIN, walls)
                    : walls);
        }

        if (siegeStatus != null) siegeStatus.setText(siegeSummary(finished));
        if (leverButton != null) {
            Duel.Move lever = Duel.leverMove(state);
            if (lever == null) {
                leverButton.setText(R.string.gate_step_onto_lever);
            } else {
                int gate = state.lever(lever.x, lever.y);
                leverButton.setText(getString(state.isGateClosed(gate) ? R.string.open_gate : R.string.close_gate,
                        Integer.numberOfTrailingZeros(gate) + 1));
            }
            styleButton(leverButton, false, interactive && lever != null);
        }
        nextTrial.setVisibility(unlockedNextTrial() == null ? View.GONE : View.VISIBLE);
        retryTrial.setVisibility(mayRetryTrial() ? View.VISIBLE : View.GONE);

        Duel.Error error = preview == null ? Duel.Error.NONE : Duel.check(state, preview);
        arena.present(state, mode, preview, error, lastMove, interactive);
        if (message == null && error != Duel.Error.NONE) {
            message = errorMessage(error);
        }

        for (int i = 0; i < controls.length; i++) {
            TextView control = controls[i];
            boolean active = interactive && (i == 0 || state.canPlaceWall());
            boolean selected = Duel.Kind.values()[i] == mode && interactive;
            styleButton(control, selected, active);
            control.setSelected(selected);
        }
        confirm.setVisibility(mode != Duel.Kind.STEP || finished ? View.VISIBLE : View.GONE);
        confirm.setText(finished ? "Torna al menu" : "Evoca muro");
        styleButton(confirm, true, finished || (interactive && preview != null && error == Duel.Error.NONE));
        hint.setTextColor(message == null ? Palette.MUTED : Palette.ERROR);
        if (message != null) {
            hint.setText(message);
        } else if (finished) {
            hint.setText(endingText(draw));
        } else if (!interactive) {
            hint.setText(R.string.hint_bot);
        } else if (preview != null) {
            hint.setText(R.string.hint_confirm_wall);
        } else if (mode != Duel.Kind.STEP) {
            hint.setText(R.string.hint_preview_wall);
        } else {
            hint.setText(R.string.hint_move);
        }
    }

    private Tournament unlockedNextTrial() {
        if (state.winner == Duel.NO_WINNER) return null;
        Tournament next = Tournament.forMode(state.mode()).next();
        if (!againstBot) return next;
        return next != null && matchDifficulty != null && state.winner == 0 && canStart(next, matchDifficulty)
                ? next : null;
    }

    private boolean mayRetryTrial() {
        return matchDifficulty != null && state.winner != Duel.NO_WINNER && state.winner != 0;
    }

    private String endingText(boolean draw) {
        if (state.hasFixedSeals()) return getString(R.string.hint_seal_win);
        if (draw && state.mode() == Duel.Mode.SIEGE) {
            int result = state.firstSiegeResult();
            String reason = result > state.siegeLimit() ? getString(R.string.siege_both_timeout)
                    : getString(R.string.siege_same_time,
                            getResources().getQuantityString(R.plurals.attack_turns, result, result));
            return mayRetryTrial() ? reason + "\n" + getString(R.string.campaign_draw) : reason;
        }
        if (mayRetryTrial()) return getString(R.string.campaign_loss);
        String ending = Tournament.forMode(state.mode()).ending;
        if (matchDifficulty != null && state.mode() == Duel.Mode.SIEGE) {
            return ending + "\n" + getString(R.string.campaign_complete, difficultyName(matchDifficulty));
        }
        return ending;
    }

    private String siegeSummary(boolean finished) {
        int attacker = state.siegeAttacker();
        String first = siegeResult(state.firstSiegeResult());
        if (finished) {
            int second = state.isGoal(state.x(1), state.y(1), 1) ? state.siegeTurns() : state.siegeLimit() + 1;
            return getString(R.string.siege_results, playerNames[0], first, playerNames[1], siegeResult(second));
        }
        String status = getString(R.string.siege_status, attacker + 1, playerNames[attacker],
                state.siegeLimit() - state.siegeTurns());
        if (attacker == 1) status += "\n" + getString(R.string.siege_first, playerNames[0], first);
        int player = againstBot ? 0 : state.turn;
        String instruction = player == attacker ? getString(R.string.siege_attacking)
                : getString(state.walls(player) == 0 ? R.string.siege_defending_no_walls : R.string.siege_defending);
        return status + "\n" + instruction;
    }

    private String siegeResult(int turns) {
        return turns > state.siegeLimit() ? getString(R.string.siege_timeout)
                : getResources().getQuantityString(R.plurals.attack_turns, turns, turns);
    }

    private String errorMessage(Duel.Error error) {
        switch (error) {
            case NO_PATH:
                if (state.mode() == Duel.Mode.RUNES) return "Quel muro renderebbe irraggiungibile una runa.";
                if (state.mode() == Duel.Mode.SIEGE) return "Quel muro chiuderebbe l’ultima via verso la torre.";
                return state.hasFixedSeals() ? "Quel muro renderebbe irraggiungibile un sigillo."
                        : "L’ultima via verso la riga di arrivo deve restare aperta.";
            case ILLEGAL_LEVER: return "Per azionare una leva devi trovarti sulla sua casella.";
            case OVERLAP: return "Qui il muro ne incrocerebbe o coprirebbe un altro.";
            case NO_WALLS: return "Hai esaurito i muri.";
            case OUT_OF_BOUNDS: return "Scegli una posizione all’interno dell’arena.";
            default: return "Scegli una casella illuminata.";
        }
    }

    private TextView label(String text, float size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return view;
    }

    private TextView button(String text, boolean primary, Runnable action) {
        TextView view = new TextView(this) {
            @Override
            public CharSequence getAccessibilityClassName() {
                return "android.widget.Button";
            }
        };
        view.setText(text);
        view.setTextSize(13);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(8), dp(2), dp(8), dp(2));
        view.setFocusable(true);
        view.setOnClickListener(button -> action.run());
        styleButton(view, primary, true);
        return view;
    }

    private void styleButton(TextView view, boolean primary, boolean enabled) {
        int face = primary && enabled ? Palette.AMBER : Palette.PANEL;
        int edge = primary && enabled ? Palette.AMBER : Palette.EDGE;
        int text = primary && enabled ? CREAM : enabled ? Palette.TEXT : Palette.MUTED;
        GradientDrawable shape = surface(face, edge, 9);
        GradientDrawable mask = surface(Color.WHITE, Color.WHITE, 9);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(primary && enabled
                ? 0x30000000 : 0x40ffffff), shape, mask));
        view.setTextColor(text);
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1f : 0.58f);
    }

    private GradientDrawable surface(int color, int edge, int corners) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setStroke(dp(1), edge);
        drawable.setCornerRadius(dp(corners));
        return drawable;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private void add(View item, int height, int margin) {
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(MATCH, height == WRAP ? WRAP : dp(height));
        params.topMargin = dp(margin);
        content.addView(item, params);
    }

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }
}
