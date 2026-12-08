package com.thedynamiclinker.yhwh.tenistime;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

final class TimeTools {
    private static final int INK = 0xff11100f, CARD = 0xff1b1816, BORDER = 0xff3e342c;
    private static final int CREAM = 0xfff8ebdc, MUTED = 0xffc6b09a, SAND = 0xffe7bb82;
    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;
    private static final long[] MULTIPLIERS = { 1000, 60_000, 3_600_000, 10 };

    private final Context context;
    private final TimerAlarm timer;
    private final StopwatchClock stopwatch;
    private final Runnable exactSettings;
    private final Runnable notificationSettings;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = this::tick;
    private Runnable render;
    private Runnable refreshAccess;
    private AlertDialog durationDialog;
    private boolean visible;
    private long interval;

    TimeTools(Context context, Runnable exactSettings, Runnable notificationSettings) {
        this.context = context;
        this.exactSettings = exactSettings;
        this.notificationSettings = notificationSettings;
        timer = new TimerAlarm(context);
        stopwatch = new StopwatchClock(context);
    }

    void clearPage() {
        handler.removeCallbacks(ticker);
        render = null;
        refreshAccess = null;
        if (durationDialog != null) durationDialog.dismiss();
    }

    void pauseUpdates() {
        visible = false;
        handler.removeCallbacks(ticker);
    }

    void resumeUpdates() {
        visible = true;
        timer.reconcile();
        if (refreshAccess != null) refreshAccess.run();
        refresh();
    }

    private void refresh() {
        handler.removeCallbacks(ticker);
        tick();
    }

    private void tick() {
        if (render == null) return;
        render.run();
        if (visible && interval > 0) handler.postDelayed(ticker, interval);
    }

    void showTimer(LinearLayout content) {
        Readout readout = new Readout(content, R.string.timer_remaining);
        Button choose = button(R.string.timer_change, false, null);
        Button main = button(R.string.time_start, true, () -> {
            if (timer.snapshot().stage() == TimerAlarm.Stage.RUNNING) timer.pause();
            else timer.start();
            refresh();
        });
        Button add = button(R.string.timer_add_ten, false, () -> {
            timer.addTen();
            refresh();
        });
        Button reset = button(R.string.time_reset, false, () -> {
            timer.reset();
            refresh();
        });
        choose.setOnClickListener(view -> chooseDuration(() -> refresh()));
        content.addView(main, top(14));
        LinearLayout controls = controls(choose, add, reset);
        content.addView(controls, top(8));

        Button exact = button(R.string.timer_exact_access, false, exactSettings);
        Button notify = button(R.string.timer_notifications, false, notificationSettings);
        content.addView(exact, top(10));
        content.addView(notify, top(8));
        refreshAccess = () -> {
            exact.setVisibility(timer.canScheduleExactly() ? View.GONE : View.VISIBLE);
            notify.setVisibility(timer.canAlert() ? View.GONE : View.VISIBLE);
        };
        refreshAccess.run();

        render = () -> {
            TimerAlarm.Snapshot state = timer.snapshot();
            boolean running = state.stage() == TimerAlarm.Stage.RUNNING;
            boolean paused = state.stage() == TimerAlarm.Stage.PAUSED;
            interval = running ? 125 : 0;
            readout.caption.setText(switch (state.stage()) {
                case READY -> R.string.timer_duration;
                case RUNNING -> R.string.timer_remaining;
                case PAUSED -> R.string.timer_paused;
                case FINISHED -> R.string.timer_finished;
            });
            readout.setTime(state.remaining(), false);
            main.setText(running ? R.string.time_pause : paused ? R.string.time_resume : R.string.time_start);
            choose.setVisibility(running || paused ? View.GONE : View.VISIBLE);
            add.setVisibility(running || paused ? View.VISIBLE : View.GONE);
            add.setEnabled(state.remaining() < TimerAlarm.MAX_MILLIS);
            reset.setVisibility(state.stage() == TimerAlarm.Stage.READY ? View.GONE : View.VISIBLE);
        };
        refresh();
    }

    void showStopwatch(LinearLayout content) {
        Readout readout = new Readout(content, R.string.stopwatch_elapsed);
        LinearLayout laps = new LinearLayout(context);
        laps.setOrientation(LinearLayout.VERTICAL);

        Button main = button(R.string.time_start, true, () -> {
            if (stopwatch.running()) stopwatch.pause();
            else stopwatch.start();
            refresh();
        });
        Button lap = button(R.string.stopwatch_lap, false, () -> {
            stopwatch.lap();
            showLaps(laps);
            refresh();
        });
        Button reset = button(R.string.time_reset, false, () -> {
            stopwatch.reset();
            showLaps(laps);
            refresh();
        });
        content.addView(main, top(14));
        content.addView(controls(lap, reset), top(8));
        content.addView(laps, top(20));
        showLaps(laps);

        render = () -> {
            long elapsed = stopwatch.elapsed();
            boolean running = stopwatch.running();
            interval = running ? 50 : 0;
            readout.setTime(elapsed, true);
            main.setText(running ? R.string.time_pause : elapsed > 0 ? R.string.time_resume : R.string.time_start);
            lap.setEnabled(running);
            reset.setEnabled(!running && elapsed > 0);
        };
        refresh();
    }

    private void showLaps(LinearLayout rows) {
        rows.removeAllViews();
        List<Long> recorded = stopwatch.laps();
        if (recorded.isEmpty()) return;
        rows.addView(label(context.getString(R.string.stopwatch_laps), 18, CREAM, Typeface.DEFAULT_BOLD), top(0));
        int count = recorded.size();
        for (int i = count - 1; i >= 0; i--) {
            long end = recorded.get(i);
            long split = end - (i == 0 ? 0 : recorded.get(i - 1));
            String splitTime = TimeDisplay.clock(split, true, locale());
            String totalTime = TimeDisplay.clock(end, true, locale());
            TextView lap = label(context.getString(R.string.stopwatch_lap_row, i + 1, splitTime, totalTime),
                    15, MUTED, Typeface.MONOSPACE);
            lap.setContentDescription(context.getString(R.string.stopwatch_lap_accessible, i + 1, splitTime, totalTime));
            lap.setPadding(dp(12), dp(10), dp(12), dp(10));
            lap.setBackground(shape(CARD, BORDER, 10));
            rows.addView(lap, top(6));
        }
    }

    private void chooseDuration(Runnable changed) {
        long duration = timer.snapshot().duration();
        int unit = switch (TimeDisplay.countdownBase(duration).unit()) {
            case SECONDS -> 0;
            case MINUTES -> 1;
            case HOURS -> 2;
            case CENTISECONDS -> 3;
        };
        LinearLayout form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(22), dp(12), dp(22), 0);
        form.addView(label(context.getString(R.string.timer_base_prompt), 18, CREAM, Typeface.DEFAULT_BOLD), top(0));
        EditText input = new EditText(context);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setFilters(new InputFilter[] { new InputFilter.LengthFilter(8) });
        input.setHint(R.string.timer_base);
        input.setContentDescription(context.getString(R.string.timer_base));
        input.setText(Long.toString(duration / MULTIPLIERS[unit]));
        input.selectAll();
        form.addView(input, top(8));
        Spinner units = new Spinner(context);
        units.setContentDescription(context.getString(R.string.timer_unit));
        ArrayAdapter<CharSequence> options = ArrayAdapter.createFromResource(context,
                R.array.timer_units, android.R.layout.simple_spinner_item);
        options.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        units.setAdapter(options);
        units.setSelection(unit);
        form.addView(units, top(6));
        AlertDialog dialog = new AlertDialog.Builder(context).setTitle(R.string.timer_change)
                .setView(form).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.timer_save, null).create();
        durationDialog = dialog;
        dialog.setOnDismissListener(dismissed -> {
            if (durationDialog == dismissed) durationDialog = null;
        });
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            long base;
            try { base = Long.parseLong(input.getText().toString()); }
            catch (NumberFormatException invalid) { base = 0; }
            long value = base * MULTIPLIERS[units.getSelectedItemPosition()];
            if (base < 2 || value < 1000 || value > TimerAlarm.MAX_MILLIS || value % 1000 != 0) {
                input.setError(context.getString(R.string.timer_invalid_base));
                return;
            }
            timer.choose(value);
            dialog.dismiss();
            changed.run();
        });
    }

    private final class Readout {
        final TextView caption;
        final TextView numeral;
        final TextView base;
        final TextView conventional;
        final NumberFormat baseFormat = NumberFormat.getIntegerInstance(locale());

        Readout(LinearLayout parent, int initialCaption) {
            LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            card.setPadding(dp(16), dp(20), dp(16), dp(20));
            card.setBackground(shape(CARD, BORDER, 24));
            caption = label(context.getString(initialCaption), 16, MUTED, Typeface.DEFAULT);
            numeral = label("", 76, CREAM, Typeface.SERIF);
            base = label("", 16, SAND, Typeface.DEFAULT_BOLD);
            conventional = label("", 28, CREAM, Typeface.MONOSPACE);
            conventional.setGravity(Gravity.CENTER);
            conventional.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            card.addView(caption);
            card.addView(numeral);
            card.addView(base);
            card.addView(conventional, top(12));
            parent.addView(card, top(16));
        }

        void setTime(long milliseconds, boolean stopwatch) {
            TimeDisplay.Base mark = stopwatch ? TimeDisplay.stopwatchBase(milliseconds)
                    : TimeDisplay.countdownBase(milliseconds);
            numeral.setText(mark.value() >= 2 ? "10" : Long.toString(mark.value()));
            if (mark.value() < 2) base.setText(R.string.time_literal);
            else base.setText(context.getString(R.string.time_base_line,
                    baseFormat.format(mark.value()), context.getString(switch (mark.unit()) {
                        case SECONDS -> R.string.time_seconds;
                        case MINUTES -> R.string.time_minutes;
                        case HOURS -> R.string.time_hours;
                        case CENTISECONDS -> R.string.time_centiseconds;
                    })));
            conventional.setText(TimeDisplay.clock(milliseconds, stopwatch, locale()));
        }
    }

    private Button button(int caption, boolean primary, Runnable action) {
        Button button = new Button(context);
        button.setAllCaps(false);
        button.setText(caption);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextSize(15);
        button.setTextColor(new ColorStateList(new int[][] { {-android.R.attr.state_enabled}, {} },
                new int[] { MUTED, primary ? INK : CREAM }));
        button.setMinHeight(dp(50));
        button.setMinimumHeight(dp(50));
        button.setPadding(dp(10), dp(8), dp(10), dp(8));
        button.setStateListAnimator(null);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x30e7bb82),
                shape(primary ? SAND : CARD, primary ? SAND : BORDER, 14), null));
        if (action != null) button.setOnClickListener(view -> action.run());
        return button;
    }

    private LinearLayout controls(Button... buttons) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER);
        for (Button button : buttons) {
            LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(0, WRAP, 1);
            slot.setMarginStart(dp(3));
            slot.setMarginEnd(dp(3));
            row.addView(button, slot);
        }
        return row;
    }

    private GradientDrawable shape(int color, int stroke, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(1), stroke);
        return shape;
    }

    private TextView label(String text, int size, int color, Typeface face) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(face);
        return view;
    }

    private LinearLayout.LayoutParams top(int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH, WRAP);
        params.topMargin = dp(margin);
        return params;
    }

    private Locale locale() { return context.getResources().getConfiguration().getLocales().get(0); }

    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
}
