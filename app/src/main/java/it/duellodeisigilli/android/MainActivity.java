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
    private Future<?> botSearch;
    private int searchGeneration;

    private ArenaView arena;
    private TextView turn;
    private TextView hint;
    private TextView confirm;
    private final TextView[] wallCount = new TextView[2];
    private final LinearLayout[] playerCards = new LinearLayout[2];
    private final TextView[] controls = new TextView[3];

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
            if (modeIndex >= 0 && modeIndex < Duel.Kind.values().length && canPlay()) {
                mode = Duel.Kind.values()[modeIndex];
                if (mode != Duel.Kind.STEP && saved.containsKey("preview")) {
                    preview = Duel.Move.decode(saved.getInt("preview"));
                }
                refresh(null);
            }
        } else {
            showHome();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("match", showingMatch);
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
        if (showingMatch) {
            showHome();
        } else {
            super.onBackPressed();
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
            state = preferences.getBoolean("fullRowGoal", false)
                    ? Duel.restore(playedMoves) : Duel.restoreFixedSeals(playedMoves);
            lastMove = playedMoves.length == 0 ? null : playedMoves[playedMoves.length - 1];
            transcript.append(moves);
        } catch (IllegalArgumentException invalidSave) {
            state = Duel.start();
            lastMove = null;
            hasMatch = false;
            preferences.edit().remove("hasMatch").remove("bot").remove("moves").remove("fullRowGoal").apply();
        }
    }

    private void saveMatch() {
        preferences.edit().putBoolean("hasMatch", hasMatch).putBoolean("bot", againstBot)
                .putBoolean("fullRowGoal", !state.hasFixedSeals())
                .putString("moves", transcript.toString()).apply();
    }

    private void startMatch(boolean bot) {
        if (hasMatch && transcript.length() > 0 && state.winner == Duel.NO_WINNER) {
            new AlertDialog.Builder(this)
                    .setTitle("Iniziare un nuovo duello?")
                    .setMessage("La partita in corso verrà sostituita.")
                    .setNegativeButton("Annulla", null)
                    .setPositiveButton("Nuovo duello", (dialog, button) -> resetMatch(bot))
                    .show();
        } else {
            resetMatch(bot);
        }
    }

    private void resetMatch(boolean bot) {
        cancelBot();
        hasMatch = true;
        againstBot = bot;
        state = Duel.start();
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
            add(button("Contro il bot", false, () -> startMatch(true)), 50, 9);
        } else {
            add(button("Contro il bot", true, () -> startMatch(true)), 52, 24);
        }
        add(button("Due giocatori sullo stesso schermo", false, () -> startMatch(false)), 50, 9);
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

    private void showMatch() {
        showingMatch = true;
        mode = Duel.Kind.STEP;
        preview = null;
        screen();
        LinearLayout toolbar = row();
        toolbar.addView(button("‹ Menu", false, this::showHome), new LinearLayout.LayoutParams(WRAP, dp(42)));
        TextView title = label("Duello dei Sigilli", 21, Palette.TEXT, false);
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
            card.addView(label(i == 1 && againstBot ? "Bot" : "Giocatore", 12, Palette.MUTED, false));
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

        hint = label("", 13, Palette.MUTED, false);
        hint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(hint, WRAP, 7);
        confirm = button("Evoca muro", true, this::confirmWall);
        add(confirm, 46, 8);
        refresh(null);
        scheduleBot();
    }

    private void showRules() {
        boolean fixedSeals = showingMatch && state.hasFixedSeals();
        String victoryRule = fixedSeals
                ? "Vince chi raggiunge uno dei due sigilli del proprio colore sul lato opposto."
                : "Vince chi raggiunge una qualsiasi casella della riga sul lato opposto.";
        String captureRule = fixedSeals ? " Se presidia un tuo sigillo adiacente, puoi raggiungerlo comunque." : "";
        String wallRule = fixedSeals ? "una via verso ciascun sigillo ancora raggiungibile."
                : "almeno una via verso la propria riga di arrivo.";
        new AlertDialog.Builder(this)
                .setTitle("Regole del duello")
                .setMessage(victoryRule + "\n\n"
                        + "A ogni turno puoi avanzare di una casella in orizzontale o in verticale. "
                        + "Se l’avversario è adiacente, puoi saltarlo. Se un muro o il bordo blocca il salto, "
                        + "puoi aggirarlo di lato." + captureRule + "\n\n"
                        + "Ogni mago ha otto muri. Scegli un orientamento, tocca un incrocio e conferma. "
                        + "Un muro copre due passaggi, non può incrociare o sovrapporsi a un altro muro "
                        + "e deve lasciare a entrambi i maghi " + wallRule)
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

    private void play(Duel.Move move) {
        state = Duel.play(state, move);
        lastMove = move;
        transcript.append((char) ('A' + move.encode()));
        mode = Duel.Kind.STEP;
        preview = null;
        saveMatch();
        refresh(null);
        scheduleBot();
    }

    private void scheduleBot() {
        if (!showingMatch || !againstBot || state.turn != 1 || state.winner != Duel.NO_WINNER) {
            return;
        }
        Duel.State position = state;
        int generation = ++searchGeneration;
        botSearch = botExecutor.submit(() -> {
            Duel.Move move = Bot.choose(position);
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
        int color = Palette.color(current);
        boolean finished = state.winner != Duel.NO_WINNER;
        boolean interactive = canPlay();
        turn.setTextColor(color);
        if (finished) {
            turn.setText(getString(R.string.winner, playerNames[current]));
        } else {
            turn.setText(getString(interactive ? R.string.current_turn : R.string.bot_turn, playerNames[current]));
        }
        for (int i = 0; i < 2; i++) {
            playerCards[i].setBackground(surface(Palette.PANEL, current == i ? color : Palette.EDGE, 12));
            int reserve = state.walls(i);
            wallCount[i].setText(getResources().getQuantityString(R.plurals.wall_reserve, reserve, reserve));
        }

        Duel.Error error = preview == null ? Duel.Error.NONE : Duel.check(state, preview);
        arena.present(state, mode, preview, error, lastMove, interactive);
        if (message == null && error != Duel.Error.NONE) {
            message = errorMessage(error);
        }

        for (int i = 0; i < controls.length; i++) {
            TextView control = controls[i];
            boolean active = interactive && (i == 0 || state.walls(current) > 0);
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
            hint.setText(state.hasFixedSeals() ? R.string.hint_seal_win : R.string.hint_win);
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

    private String errorMessage(Duel.Error error) {
        switch (error) {
            case NO_PATH: return state.hasFixedSeals()
                    ? "Quel muro renderebbe irraggiungibile un sigillo."
                    : "Quel muro chiuderebbe l’ultima via verso la riga di arrivo.";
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
