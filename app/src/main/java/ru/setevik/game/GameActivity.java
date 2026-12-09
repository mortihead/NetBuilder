package ru.setevik.game;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.os.Bundle;
import android.os.SystemClock;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.animation.LinearInterpolator;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.RadioGroup;
import android.widget.RadioButton;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Экран единственного уровня. Сохраняет раскладку и ходы при пересоздании. */
public class GameActivity extends Activity {
    private static final int BG = 0xff152829, ACTIVE = 0xffffce66, MUTED = 0xff9aaead;
    private Network game;
    private final ValueAnimator celebration = ValueAnimator.ofFloat(0f, 1f);
    private float celebrationProgress;
    private Button restart;
    private GridLayout board;
    private android.widget.FrameLayout area;
    private TextView stats, hint;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        int[] savedPorts = state == null ? null : state.getIntArray("ports");
        Difficulty difficulty = savedPorts == null ? Difficulty.LAMER
                : Difficulty.valueOf(state.getString("difficulty", Difficulty.HACKER.name()));
        // В старой партии разъемы были перемешаны, а исходные направления не сохранялись.
        if (savedPorts != null && difficulty == Difficulty.LAMER
                && !state.getBoolean("fixedConnectors") && state.getLong("finishedAt", -1) < 0) {
            savedPorts = null;
        }
        game = new Network(difficulty, savedPorts, savedPorts == null ? 0 : state.getInt("moves"));
        if (savedPorts != null) {
            game.startedAt = state.getLong("startedAt", -1);
            game.finishedAt = state.getLong("finishedAt", -1);
        }
        LinearLayout root = new LinearLayout(this) {
            private final Paint confetti = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final int[] colors = {ACTIVE, 0xff6ce4d9, 0xffff7692, 0xff91b7ff};

            @Override protected void dispatchDraw(Canvas canvas) {
                super.dispatchDraw(canvas);
                if (celebrationProgress <= 0 || celebrationProgress >= 1) return;
                float unit = Math.min(getWidth(), getHeight()) / 100f;
                for (int i = 0; i < 96; i++) {
                    float age = celebrationProgress * 1.5f - (i % 3) * .19f;
                    if (age <= 0 || age >= 1) continue;
                    float speed = .35f + (i * 37 % 59) / 100f;
                    boolean left = i % 2 == 0;
                    float x = left ? .05f + speed * age : .95f - speed * age;
                    float y = .64f - (1.7f + (i * 17 % 81) / 100f) * age + 2.4f * age * age;
                    canvas.save();
                    canvas.translate(x * getWidth(), y * getHeight());
                    canvas.rotate(i * 43 + age * 360);
                    confetti.setColor(colors[i % colors.length]);
                    confetti.setAlpha((int) (255 * Math.min(1f, (1 - age) * 5)));
                    canvas.drawRect(-unit, -unit * .48f, unit, unit * .48f, confetti);
                    canvas.restore();
                }
            }
        };
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = Math.round(12 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            root.setPadding(pad + insets.getSystemWindowInsetLeft(), pad + insets.getSystemWindowInsetTop(),
                    pad + insets.getSystemWindowInsetRight(), pad + insets.getSystemWindowInsetBottom());
            return insets;
        });
        root.setBackgroundColor(BG);
        label(root, "Сетевик", 26).setTypeface(Typeface.SERIF, Typeface.BOLD);
        RadioGroup selector = new RadioGroup(this);
        selector.setOrientation(LinearLayout.HORIZONTAL);
        selector.setGravity(Gravity.CENTER);
        selector.setContentDescription("Сложность");
        for (Difficulty mode : Difficulty.values()) {
            RadioButton option = new RadioButton(this);
            option.setId(View.generateViewId());
            option.setText(mode.label);
            option.setTag(mode);
            selector.addView(option, new RadioGroup.LayoutParams(-2, -2));
            if (mode == difficulty) selector.check(option.getId());
        }
        selector.setOnCheckedChangeListener((group, id) -> {
            Difficulty selected = (Difficulty) group.findViewById(id).getTag();
            if (selected != game.difficulty) startLevel(selected);
        });
        root.addView(selector);
        stats = label(root, "", 16);
        stats.setTypeface(Typeface.MONOSPACE);
        area = new android.widget.FrameLayout(this);
        root.addView(area, new LinearLayout.LayoutParams(-1, 0, 1));
        board = new GridLayout(this);
        area.addView(board, new android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        rebuildBoard();
        area.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> resizeBoard());
        celebration.setDuration(3200);
        celebration.setInterpolator(new LinearInterpolator());
        celebration.addUpdateListener(animation -> {
            celebrationProgress = (float) animation.getAnimatedValue();
            root.invalidate();
            for (int i = 0; i < game.size; i++) {
                if (game.isComputer(i)) board.getChildAt(i).invalidate();
            }
        });
        hint = label(root, "", 15);
        restart = new Button(this);
        restart.setOnClickListener(v -> startLevel(game.difficulty));
        root.addView(restart);
        setContentView(root);
        render();
    }

    private void startLevel(Difficulty difficulty) {
        celebration.cancel();
        celebrationProgress = 0f;
        area.getRootView().invalidate();
        game = new Network(difficulty, null, 0);
        rebuildBoard();
        render();
    }

    private void rebuildBoard() {
        board.removeAllViews();
        board.setColumnCount(game.difficulty.cols);
        for (int i = 0; i < game.size; i++) board.addView(new Tile(i));
        resizeBoard();
    }

    private void resizeBoard() {
        int side = Math.min(area.getWidth() / game.difficulty.cols, area.getHeight() / game.difficulty.rows);
        for (int i = 0; i < board.getChildCount(); i++) {
            View cell = board.getChildAt(i);
            GridLayout.LayoutParams params = (GridLayout.LayoutParams) cell.getLayoutParams();
            if (params.width != side || params.height != side) {
                params.width = params.height = side;
                cell.setLayoutParams(params);
            }
        }
    }

    private TextView label(LinearLayout root, String text, int size) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(0xffe6f4f1);
        v.setGravity(Gravity.CENTER);
        root.addView(v);
        return v;
    }

    private void render() {
        restart.setText(game.won() ? "Следующий уровень" : "Начать заново");
        stats.setText("Очки " + game.score());
        hint.setText(game.won() ? "Все компьютеры в сети! За скорость +" + game.speedBonus()
                : "Коснитесь клетки чтобы повернуть кабель или разъем компьютера");
        for (int i = 0; i < game.size; i++) {
            View v = board.getChildAt(i);
            v.setClickable(game.canRotate(i) && !game.won());
            String kind = i == game.server ? "Сервер" : game.isComputer(i) ? "Компьютер" : "Кабель";
            v.setContentDescription(game.ports[i] == 0 ? null : kind + ", строка " + (i / game.difficulty.cols + 1)
                    + ", столбец " + (i % game.difficulty.cols + 1) + (game.online[i] ? ", в сети" : ", отключен"));
            v.invalidate();
        }
    }

    @Override protected void onDestroy() {
        celebration.cancel();
        super.onDestroy();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("fixedConnectors", game.difficulty == Difficulty.LAMER);
        state.putString("difficulty", game.difficulty.name());
        state.putIntArray("ports", game.ports.clone());
        state.putInt("moves", game.moves);
        state.putLong("startedAt", game.startedAt);
        state.putLong("finishedAt", game.finishedAt);
    }

    private final class Tile extends View {
        final int index;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean clockwise = true;
        private final ValueAnimator rotation = new ValueAnimator();
        private float angleOffset;

        Tile(int index) {
            super(GameActivity.this);
            this.index = index;
            rotation.setDuration(220);
            rotation.addUpdateListener(animation -> {
                angleOffset = (float) animation.getAnimatedValue();
                invalidate();
            });
            setOnClickListener(v -> {
                if (game.turn(index, clockwise, SystemClock.elapsedRealtime())) {
                    rotation.cancel();
                    // Смещение относительно новой ориентации сохраняет текущий угол при повторном касании.
                    angleOffset += clockwise ? -90f : 90f;
                    rotation.setFloatValues(angleOffset, 0f);
                    rotation.start();
                    render();
                    if (game.won()) celebration.start();
                }
                clockwise = true;
            });
        }

        private void resetRotation() {
            rotation.cancel();
            angleOffset = 0f;
        }

        @Override protected void onDetachedFromWindow() {
            resetRotation();
            super.onDetachedFromWindow();
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    clockwise = event.getX() >= getWidth() / 2f;
                    break;
                case MotionEvent.ACTION_CANCEL:
                    clockwise = true;
                    break;
            }
            return super.onTouchEvent(event);
        }

        @Override protected void onDraw(Canvas c) {
            c.save();
            c.scale(getWidth()/100f, getHeight()/100f);
            c.drawColor(0xff101f21);
            rect(c, 1, 1, 98, 98, 0xff8aaba4);
            rect(c, 3, 3, 98, 98, 0xff254543);
            rect(c, 3, 3, 96, 96, 0xff446561);

            c.save();
            c.rotate(angleOffset, 50, 50);
            drawCable(c, 12, 0xff172726);
            drawCable(c, 6, game.online[index] ? ACTIVE : MUTED);
            c.restore();
            if (index == game.server) drawServer(c);
            else if (game.isComputer(index)) {
                c.save();
                if (celebrationProgress > 0 && celebrationProgress < 1) {
                    double beat = celebrationProgress * 8 * Math.PI;
                    float swing = (float) Math.sin(beat) * (index % 2 == 0 ? 1 : -1);
                    c.translate(0, -6 * Math.abs(swing));
                    c.rotate(8 * swing, 50, 75);
                }
                drawComputer(c);
                c.restore();
                drawConnector(c);
            }
            c.restore();
        }

        private void drawCable(Canvas c, int width, int color) {
            paint.setColor(color);
            paint.setStrokeWidth(width);
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int d = 0; d < 4; d++) {
                if ((game.ports[index] & (1 << d)) != 0) {
                    c.drawLine(50, 50, 50 + 50 * Network.DX[d], 50 + 50 * Network.DY[d], paint);
                }
            }
        }

        private void drawConnector(Canvas c) {
            int direction = Integer.numberOfTrailingZeros(game.ports[index]);
            c.save();
            c.rotate(direction * 90f + angleOffset, 50, 50);
            rect(c, 34, 8, 66, 26, 0xff102528);
            rect(c, 39, 3, 61, 13, 0xff102528);
            rect(c, 42, 6, 58, 12, 0xffeff8e4);
            rect(c, 37, 12, 63, 23, 0xff6ce4d9);
            rect(c, 42, 15, 58, 18, 0xff246268);
            c.restore();
        }

        private void drawComputer(Canvas c) {
            rect(c, 16, 16, 86, 72, 0xff233331);
            rect(c, 14, 14, 83, 69, 0xffe6dfc6);
            rect(c, 18, 18, 80, 66, 0xffbdb69e);
            rect(c, 23, 22, 75, 59, 0xff5d685e);
            rect(c, 26, 25, 72, 56, game.online[index] ? 0xff4085dc : 0xff152224);
            if (game.online[index]) {
                rect(c, 31, 31, 42, 34, 0xffd5ecff);
                rect(c, 44, 35, 51, 38, 0xffd5ecff);
            }
            rect(c, 39, 69, 62, 74, 0xff8f907e);
            rect(c, 13, 74, 86, 85, 0xffcec7b0);
            rect(c, 19, 77, 57, 80, 0xff868b7b);
            rect(c, 69, 77, 76, 80, game.online[index] ? ACTIVE : 0xff656e61);
        }

        private void drawServer(Canvas c) {
            rect(c, 30, 9, 75, 92, 0xff233331);
            rect(c, 26, 6, 71, 89, 0xffe6dfc6);
            rect(c, 30, 10, 68, 86, 0xffbcb69e);
            for (int y = 16; y <= 34; y += 9) {
                rect(c, 34, y, 63, y + 5, 0xff657067);
            }
            rect(c, 34, 49, 42, 55, ACTIVE);
            for (int y = 68; y <= 77; y += 4) {
                rect(c, 39, y, 60, y + 2, 0xff737a6c);
            }
        }

        private void rect(Canvas c, int left, int top, int right, int bottom, int color) {
            paint.setColor(color);
            c.drawRect(left, top, right, bottom, paint);
        }
    }
}
