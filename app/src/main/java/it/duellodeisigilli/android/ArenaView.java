package it.duellodeisigilli.android;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;

import java.util.Collections;
import java.util.List;

import it.duellodeisigilli.engine.Duel;

@SuppressLint("ViewConstructor") // Created in code with the arena selection callback.
final class ArenaView extends FrameLayout {
    interface Selection {
        void select(int x, int y);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private final View[][] targets = new View[Duel.SIZE][Duel.SIZE];
    private final String[] columns = new String[Duel.SIZE];
    private final String[] rows = new String[Duel.SIZE];
    private final String[] playerNames;
    private final float inset;
    private final int preferredSize;
    private Duel.State state = Duel.start();
    private Duel.Move preview;
    private Duel.Error previewError = Duel.Error.NONE;
    private Duel.Move lastMove;
    private Duel.Kind mode = Duel.Kind.STEP;
    private List<Duel.Move> steps = Collections.emptyList();
    private boolean interactive;
    private float cell;
    private Shader boardGlow;

    ArenaView(Context context, String[] playerNames, Selection selection) {
        super(context);
        this.playerNames = playerNames.clone();
        float density = getResources().getDisplayMetrics().density;
        inset = 24 * density;
        preferredSize = Math.round(496 * density);
        setWillNotDraw(false);
        for (int i = 0; i < Duel.SIZE; i++) {
            columns[i] = String.valueOf((char) ('A' + i));
            rows[i] = String.valueOf(i + 1);
        }
        for (int y = 0; y < Duel.SIZE; y++) {
            for (int x = 0; x < Duel.SIZE; x++) {
                int column = x;
                int row = y;
                View target = new View(context);
                target.setOnClickListener(view -> selection.select(column, row));
                target.setAccessibilityDelegate(new AccessibilityDelegate() {
                    @Override
                    public void onInitializeAccessibilityNodeInfo(View view, AccessibilityNodeInfo info) {
                        super.onInitializeAccessibilityNodeInfo(view, info);
                        info.setClassName("android.widget.Button");
                    }
                });
                GradientDrawable mask = new GradientDrawable();
                mask.setColor(Color.WHITE);
                mask.setCornerRadius(5 * density);
                target.setBackground(new RippleDrawable(ColorStateList.valueOf(0x48ffffff), null, mask));
                targets[y][x] = target;
                addView(target);
            }
        }
    }

    void present(Duel.State state, Duel.Kind mode, Duel.Move preview, Duel.Error error,
                 Duel.Move lastMove, boolean interactive) {
        boolean changedMode = (this.mode == Duel.Kind.STEP) != (mode == Duel.Kind.STEP);
        this.state = state;
        this.mode = mode;
        this.preview = preview;
        previewError = error;
        this.lastMove = lastMove;
        this.interactive = interactive;
        steps = interactive && mode == Duel.Kind.STEP ? Duel.steps(state) : Collections.emptyList();

        for (int y = 0; y < Duel.SIZE; y++) {
            for (int x = 0; x < Duel.SIZE; x++) {
                View target = targets[y][x];
                boolean onBoard = mode == Duel.Kind.STEP || (x < Duel.SIZE - 1 && y < Duel.SIZE - 1);
                boolean active = interactive && onBoard;
                target.setEnabled(active);
                target.setFocusable(active);
                target.setVisibility(onBoard ? VISIBLE : INVISIBLE);
                target.setImportantForAccessibility(active
                        ? IMPORTANT_FOR_ACCESSIBILITY_YES : IMPORTANT_FOR_ACCESSIBILITY_NO);
                String coordinate = columns[x] + rows[y];
                if (mode == Duel.Kind.STEP) {
                    if (x == state.x(0) && y == state.y(0)) {
                        coordinate += ", " + playerNames[0];
                    } else if (x == state.x(1) && y == state.y(1)) {
                        coordinate += ", " + playerNames[1];
                    }
                    int goalPlayer = state.mode() == Duel.Mode.SIEGE ? state.siegeAttacker() : state.turn;
                    if (state.isGoal(x, y, goalPlayer)) {
                        coordinate += state.mode() == Duel.Mode.SIEGE ? ", torre"
                                : state.hasFixedSeals() ? ", sigillo da spezzare" : ", riga di arrivo";
                    }
                    if (state.hasRune(x, y)) coordinate += ", runa da raccogliere";
                    int lever = state.lever(x, y);
                    if (lever != 0) coordinate += ", leva " + (Integer.numberOfTrailingZeros(lever) + 1);
                    int gate = state.gate(x, y);
                    if (gate != 0) coordinate += state.isGateClosed(gate) ? ", porta chiusa sotto" : ", porta aperta sotto";
                    if (steps.contains(new Duel.Move(Duel.Kind.STEP, x, y))) {
                        coordinate += ", mossa disponibile";
                    }
                } else {
                    coordinate = "Muro " + (mode == Duel.Kind.HORIZONTAL ? "orizzontale" : "verticale")
                            + " da " + coordinate;
                    if (preview != null && preview.x == x && preview.y == y) {
                        coordinate += ", anteprima selezionata";
                    }
                }
                target.setContentDescription(coordinate);
            }
        }
        if (changedMode) {
            requestLayout();
        }
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int size = Math.min(MeasureSpec.getSize(widthSpec), preferredSize);
        setMeasuredDimension(size, size);
        cell = (size - 2 * inset) / Duel.SIZE;
        int targetSpec = MeasureSpec.makeMeasureSpec(Math.max(1, Math.round(cell)), MeasureSpec.EXACTLY);
        for (View[] row : targets) {
            for (View target : row) {
                target.measure(targetSpec, targetSpec);
            }
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        float offset = mode == Duel.Kind.STEP ? 0 : 0.5f;
        for (int y = 0; y < Duel.SIZE; y++) {
            for (int x = 0; x < Duel.SIZE; x++) {
                int startX = Math.round(inset + (x + offset) * cell);
                int startY = Math.round(inset + (y + offset) * cell);
                int endX = Math.round(inset + (x + offset + 1) * cell);
                int endY = Math.round(inset + (y + offset + 1) * cell);
                targets[y][x].layout(startX, startY, endX, endY);
            }
        }
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        boardGlow = width > 0 ? new RadialGradient(width / 2f, width * 0.46f, width * 0.63f,
                0xff292337, 0xff15121f, Shader.TileMode.CLAMP) : null;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (cell <= 0) {
            return;
        }
        int dimension = getWidth();
        float gridEnd = inset + Duel.SIZE * cell;
        float round = inset * 0.56f;
        paint.setShader(boardGlow);
        canvas.drawRoundRect(0, 0, dimension, dimension, round, round, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.3f);
        paint.setColor(Palette.EDGE);
        canvas.drawRoundRect(0.8f, 0.8f, dimension - 0.8f, dimension - 0.8f, round, round, paint);
        paint.setStyle(Paint.Style.FILL);

        paint.setColor(0xffaaa0ba);
        paint.setTypeface(Typeface.MONOSPACE);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(inset * 0.39f);
        float gridMiddle = (gridEnd + dimension) / 2f;
        for (int i = 0; i < Duel.SIZE; i++) {
            float center = inset + (i + 0.5f) * cell;
            canvas.drawText(columns[i], center, gridMiddle + inset * 0.13f, paint);
            canvas.drawText(rows[i], inset * 0.48f, center + inset * 0.13f, paint);
        }

        float gap = cell * 0.082f;
        boolean fixedSeals = state.hasFixedSeals();
        for (int y = 0; y < Duel.SIZE; y++) {
            for (int x = 0; x < Duel.SIZE; x++) {
                float left = inset + x * cell;
                float top = inset + y * cell;
                int goalOwner = state.isGoal(x, y, 0) ? 0 : state.isGoal(x, y, 1) ? 1 : -1;
                int color = (x + y) % 2 == 0 ? 0xff30283e : 0xff2b2538;
                if (goalOwner >= 0) {
                    color = goalOwner == 0 ? 0xff4e3a2f : 0xff28443f;
                }
                if (lastMove != null && lastMove.kind == Duel.Kind.STEP && lastMove.x == x && lastMove.y == y) {
                    color = (1 - state.turn) == 0 ? 0xff634a3a : 0xff355952;
                }
                paint.setColor(color);
                canvas.drawRoundRect(left + gap, top + gap, left + cell - gap, top + cell - gap,
                        cell * 0.1f, cell * 0.1f, paint);
                float centerX = left + cell / 2;
                float centerY = top + cell / 2;
                if (fixedSeals && goalOwner >= 0) {
                    jewel(canvas, centerX, centerY, cell * 0.245f, Palette.color(goalOwner), goalOwner == 0);
                } else if (state.mode() == Duel.Mode.SIEGE && goalOwner >= 0) {
                    tower(canvas, centerX, centerY, Palette.color(goalOwner));
                }
                if (state.hasRune(x, y)) {
                    paint.setColor(0xff4d3a60);
                    canvas.drawCircle(centerX, centerY, cell * 0.33f, paint);
                    jewel(canvas, centerX, centerY, cell * 0.22f, 0xffe5bcff, true);
                }
                int lever = state.lever(x, y);
                if (lever != 0) lever(canvas, centerX, centerY, lever);
            }
        }

        if (state.mode() == Duel.Mode.GATES) {
            for (int y = 0; y < Duel.SIZE - 1; y++) {
                for (int x = 0; x < Duel.SIZE; x++) {
                    int gate = state.gate(x, y);
                    if (gate != 0) gate(canvas, inset + (x + 0.5f) * cell, inset + (y + 1) * cell,
                            gate, state.isGateClosed(gate));
                }
            }
        }

        if (mode != Duel.Kind.STEP && interactive) {
            paint.setColor(0xff857b97);
            for (int y = 1; y < Duel.SIZE; y++) {
                for (int x = 1; x < Duel.SIZE; x++) {
                    canvas.drawCircle(inset + x * cell, inset + y * cell, cell * 0.043f, paint);
                }
            }
        }
        for (Duel.Move step : steps) {
            float x = inset + (step.x + 0.5f) * cell;
            float y = inset + (step.y + 0.5f) * cell;
            paint.setColor(0x52ffffff);
            canvas.drawCircle(x, y, cell * 0.125f, paint);
            paint.setColor(Palette.TEXT);
            canvas.drawCircle(x, y, cell * 0.045f, paint);
        }
        for (int y = 0; y < Duel.SIZE - 1; y++) {
            for (int x = 0; x < Duel.SIZE - 1; x++) {
                int across = state.wallOwner(Duel.Kind.HORIZONTAL, x, y);
                int down = state.wallOwner(Duel.Kind.VERTICAL, x, y);
                if (across >= 0) {
                    wall(canvas, x, y, true, wallColor(across));
                }
                if (down >= 0) {
                    wall(canvas, x, y, false, wallColor(down));
                }
            }
        }
        if (preview != null) {
            wall(canvas, preview.x, preview.y, preview.kind == Duel.Kind.HORIZONTAL,
                    previewError == Duel.Error.NONE ? 0xfffaf4ff : Palette.ERROR);
        }
        for (int player = 0; player < 2; player++) {
            float centerX = inset + (state.x(player) + 0.5f) * cell;
            float centerY = inset + (state.y(player) + 0.5f) * cell;
            paint.setColor(Palette.color(player));
            canvas.drawCircle(centerX, centerY, cell * 0.33f, paint);
            paint.setColor(0xff1c1826);
            canvas.drawCircle(centerX, centerY, cell * 0.25f, paint);
            jewel(canvas, centerX, centerY, cell * 0.14f, Palette.color(player), player == 0);
        }
    }

    private void tower(Canvas canvas, float x, float y, int color) {
        paint.setColor(color);
        canvas.drawRect(x - cell * 0.20f, y - cell * 0.14f, x + cell * 0.20f, y + cell * 0.22f, paint);
        for (int offset = -1; offset <= 1; offset++) {
            float center = x + offset * cell * 0.15f;
            canvas.drawRect(center - cell * 0.05f, y - cell * 0.23f,
                    center + cell * 0.05f, y, paint);
        }
        paint.setColor(0xff211a29);
        canvas.drawRect(x - cell * 0.06f, y + cell * 0.04f, x + cell * 0.06f, y + cell * 0.22f, paint);
    }

    private void lever(Canvas canvas, float x, float y, int lever) {
        paint.setColor(gateColor(lever));
        canvas.drawCircle(x, y, cell * 0.24f, paint);
        paint.setColor(0xff211a29);
        paint.setTextSize(cell * 0.28f);
        canvas.drawText(lever == 1 ? "1" : "2", x, y + cell * 0.10f, paint);
    }

    private void gate(Canvas canvas, float x, float y, int gate, boolean closed) {
        float width = cell * 0.47f;
        float thickness = cell * 0.085f;
        paint.setColor(0xff15121d);
        canvas.drawRoundRect(x - width, y - thickness * 1.5f, x + width, y + thickness * 1.5f,
                thickness, thickness, paint);
        paint.setColor(gateColor(gate));
        if (closed) {
            canvas.drawRoundRect(x - width, y - thickness, x + width, y + thickness, thickness, thickness, paint);
        } else {
            canvas.drawRoundRect(x - width, y - thickness, x - cell * 0.21f, y + thickness,
                    thickness, thickness, paint);
            canvas.drawRoundRect(x + cell * 0.21f, y - thickness, x + width, y + thickness,
                    thickness, thickness, paint);
        }
    }

    private int gateColor(int gate) {
        return gate == 1 ? 0xffd8acff : 0xff80bdff;
    }

    private int wallColor(int owner) {
        return state.winner == Duel.NO_WINNER ? Palette.color(owner) : 0xff766580;
    }

    private void jewel(Canvas canvas, float x, float y, float radius, int color, boolean diamond) {
        paint.setColor(color);
        if (!diamond) {
            canvas.drawCircle(x, y, radius, paint);
            return;
        }
        shape.reset();
        shape.moveTo(x, y - radius);
        shape.lineTo(x + radius, y);
        shape.lineTo(x, y + radius);
        shape.lineTo(x - radius, y);
        shape.close();
        canvas.drawPath(shape, paint);
    }

    private void wall(Canvas canvas, int x, int y, boolean horizontal, int color) {
        canvas.save();
        canvas.translate(inset + (x + 1) * cell, inset + (y + 1) * cell);
        if (!horizontal) {
            canvas.rotate(90);
        }
        float halfLength = cell * 0.94f;
        float halfWidth = cell * 0.082f;
        paint.setColor(0xff0c0a12);
        canvas.drawRoundRect(-halfLength - halfWidth, -halfWidth * 1.45f, halfLength + halfWidth,
                halfWidth * 1.45f, halfWidth, halfWidth, paint);
        paint.setColor(color);
        canvas.drawRoundRect(-halfLength, -halfWidth, halfLength, halfWidth, halfWidth, halfWidth, paint);
        jewel(canvas, 0, 0, halfWidth * 1.65f, color, true);
        paint.setColor(0xff211a29);
        canvas.drawCircle(0, 0, halfWidth * 0.42f, paint);
        canvas.restore();
    }
}
