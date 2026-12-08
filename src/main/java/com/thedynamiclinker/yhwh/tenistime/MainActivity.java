package com.thedynamiclinker.yhwh.tenistime;

import android.Manifest;
import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.window.OnBackInvokedDispatcher;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int INK = 0xff111317;
    private static final int CARD = 0xff1b1816;
    private static final int BORDER = 0xff3e342c;
    private static final int CREAM = 0xfff8ebdc;
    private static final int MUTED = 0xffc6b09a;
    private static final int EMBER = 0xffe7bb82;
    private static final int CLOUD = 0xffaec8d9;
    private static final Typeface SERIF = Typeface.create("serif", Typeface.NORMAL);
    private static final Typeface SERIF_ITALIC = Typeface.create("serif", Typeface.ITALIC);
    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final String SUBSCRIPTS = "₀₁₂₃₄₅₆₇₈₉";
    private static final String SHI = "shi";
    private static final String ASKED_NOTIFICATIONS = "asked_notifications";
    private static final int[] SNOOZE_DURATIONS = { 0, 5, 10, 15, 20, 30 };
    private static final int ASK_NOTIFICATIONS = 1;
    private static final int ASK_CORRECTION_NOTIFICATION = 2;
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private enum Page { ALARMS, WORLD, STOPWATCH, TIMER, SETTINGS, ADVANCED, ABOUT }

    private final BroadcastReceiver ringingChanges = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { syncRinging(); }
    };

    private AlarmClock alarmClock;
    private TimeTools timeTools;
    private SharedPreferences appearance;
    private ScrollView scroll;
    private LinearLayout content;
    private LinearLayout alarmList;
    private Page page = Page.ALARMS;
    private long ringingAt;

    private AlertDialog editor;
    private AlertDialog secondaryDialog;
    private Object backCallback;
    private NumberPicker hourPicker;
    private NumberPicker minutePicker;
    private int editingId;
    private boolean editingEnabled;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        alarmClock = new AlarmClock(this);
        timeTools = new TimeTools(this, this::openExactAlarmSettings, this::offerNotifications);
        appearance = getSharedPreferences("appearance", MODE_PRIVATE);
        if (state != null) page = Page.valueOf(state.getString("page", Page.ALARMS.name()));
        else if (TimerAlarm.ACTION_OPEN_TIMER.equals(getIntent().getAction())) page = Page.TIMER;

        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        scroll = new ScrollView(this);
        scroll.setBackgroundColor(INK);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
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

        FrameLayout viewport = new FrameLayout(this);
        scroll.addView(viewport, new ScrollView.LayoutParams(MATCH, WRAP));
        content = column();
        content.setPadding(dp(20), dp(4), dp(20), dp(28));
        viewport.addView(content, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        viewport.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int width = Math.min(dp(540), right - left);
            if (width > 0 && content.getLayoutParams().width != width) {
                ViewGroup.LayoutParams params = content.getLayoutParams();
                params.width = width;
                content.setLayoutParams(params);
            }
        });

        setContentView(scroll);
        renderPage();
        syncRinging();
        if (ringingAt == 0 && page == Page.ALARMS && state != null && state.containsKey("editor_id")) {
            openEditor(state.getInt("editor_id"), state.getInt("editor_hour"),
                    state.getInt("editor_minute"), state.getBoolean("editor_enabled"));
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (TimerAlarm.ACTION_OPEN_TIMER.equals(intent.getAction())) {
            if (editor != null) editor.dismiss();
            if (secondaryDialog != null) secondaryDialog.dismiss();
            openPage(Page.TIMER);
        }
        syncRinging();
    }

    @Override protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter(AlarmClock.ACTION_RING_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(ringingChanges, filter, RECEIVER_NOT_EXPORTED);
        else registerLegacyRingReceiver(filter);
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private void registerLegacyRingReceiver(IntentFilter filter) {
        // Before API 33, the signature permission restricts who can send ring updates.
        registerReceiver(ringingChanges, filter, getPackageName() + ".RING_STATE", null);
    }

    @Override protected void onResume() {
        super.onResume();
        timeTools.resumeUpdates();
        alarmClock.reschedule();
        syncRinging();
        renderAlarmList();
        if (ringingAt == 0) requestInitialNotifications();
    }

    @Override protected void onPause() {
        super.onPause();
        timeTools.pauseUpdates();
    }

    @Override protected void onStop() {
        unregisterReceiver(ringingChanges);
        super.onStop();
    }

    @Override protected void onDestroy() {
        timeTools.clearPage();
        if (secondaryDialog != null) secondaryDialog.dismiss();
        if (editor != null) editor.dismiss();
        super.onDestroy();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("page", page.name());
        if (editor != null) {
            state.putInt("editor_id", editingId);
            state.putInt("editor_hour", pickerValue(hourPicker));
            state.putInt("editor_minute", pickerValue(minutePicker));
            state.putBoolean("editor_enabled", editingEnabled);
        }
    }

    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        if (page == Page.ALARMS || ringingAt != 0) super.onBackPressed();
        else navigateBack();
    }

    private void navigateBack() {
        openPage(page == Page.ADVANCED || page == Page.ABOUT ? Page.SETTINGS : Page.ALARMS);
    }

    private void openPage(Page nextPage) {
        page = nextPage;
        renderPage();
    }

    private void syncRinging() {
        long occurrence = alarmClock.ringingAt();
        if (ringingAt == occurrence) return;
        ringingAt = occurrence;
        boolean active = ringingAt != 0;
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(active);
            setTurnScreenOn(active);
        } else {
            int flags = WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON;
            if (active) getWindow().addFlags(flags);
            else getWindow().clearFlags(flags);
        }
        if (active && secondaryDialog != null) secondaryDialog.dismiss();
        if (active && editor != null) editor.dismiss();
        renderPage();
    }

    private void renderPage() {
        timeTools.clearPage();
        alarmList = null;
        content.removeAllViews();
        scroll.scrollTo(0, 0);
        scroll.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            cloudMode() ? new int[] { 0xff1c2933, 0xff11161e, INK }
                : new int[] { 0xff2b221d, 0xff17171b, INK }));
        if (ringingAt != 0) renderRinging();
        else switch (page) {
            case ALARMS -> renderHome();
            case WORLD, STOPWATCH, TIMER -> renderClockTool();
            case SETTINGS, ADVANCED, ABOUT -> renderSettings();
        }

        if (Build.VERSION.SDK_INT >= 33) updateBackCallback();
    }

    @TargetApi(33)
    private void updateBackCallback() {
        if (backCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                    (android.window.OnBackInvokedCallback) backCallback);
            backCallback = null;
        }
        if (page != Page.ALARMS && ringingAt == 0) {
            android.window.OnBackInvokedCallback callback = this::navigateBack;
            backCallback = callback;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
        }
    }

    private boolean cloudMode() {
        return appearance.getBoolean(SHI, false);
    }

    private int accentColor() {
        return cloudMode() ? CLOUD : EMBER;
    }

    private void addClockHeader(boolean home) {
        LinearLayout header = row();
        if (!home) {
            header.addView(iconButton(R.drawable.ui_back, R.string.back, view -> navigateBack()),
                new LinearLayout.LayoutParams(dp(48), dp(48)));
        }
        LinearLayout identity = column();
        identity.setPadding(dp(home ? 0 : 12), 0, 0, 0);
        LinearLayout name = row();
        TextView wordmark = label(R.string.brand, 12, accentColor(), MEDIUM);
        wordmark.setLetterSpacing(.17f);
        name.addView(wordmark);
        TextView glyph = label(cloudMode() ? R.string.mode_shi : R.string.mode_shaddai, 15, MUTED, SERIF);
        LinearLayout.LayoutParams glyphSpace = new LinearLayout.LayoutParams(WRAP, WRAP);
        glyphSpace.setMarginStart(dp(10));
        name.addView(glyph, glyphSpace);
        identity.addView(name);
        header.addView(identity, new LinearLayout.LayoutParams(0, WRAP, 1));
        header.addView(iconButton(R.drawable.ui_more, R.string.clock_menu, this::showClockMenu),
                new LinearLayout.LayoutParams(dp(48), dp(48)));
        content.addView(header, full());
    }

    private void showClockMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        addClockMenuItem(menu, R.string.alarms, Page.ALARMS);
        addClockMenuItem(menu, R.string.world_tab, Page.WORLD);
        addClockMenuItem(menu, R.string.stopwatch_name, Page.STOPWATCH);
        addClockMenuItem(menu, R.string.timer_name, Page.TIMER);
        addClockMenuItem(menu, R.string.settings, Page.SETTINGS);
        menu.show();
    }

    private void addClockMenuItem(PopupMenu menu, int title, Page target) {
        if (page == target) return;
        menu.getMenu().add(title).setOnMenuItemClickListener(item -> {
            openPage(target);
            return true;
        });
    }

    private void renderClockTool() {
        addClockHeader(false);
        switch (page) {
            case WORLD -> content.addView(new WorldClockView(this), marginTop(12));
            case STOPWATCH -> timeTools.showStopwatch(content);
            case TIMER -> timeTools.showTimer(content);
            default -> { }
        }
    }

    private void renderHome() {
        addClockHeader(true);
        content.addView(label(R.string.premise, 17, CREAM, MEDIUM), marginTop(8));
        content.addView(label(R.string.premise_answer, 15, accentColor(), SERIF_ITALIC), marginTop(2));

        LinearLayout actions = row();
        TextView heading = label(alarmClock.isElarm() ? R.string.elarm : R.string.alarms, 34, CREAM, SERIF);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        actions.addView(heading, new LinearLayout.LayoutParams(0, WRAP, 1));
        Button add = button(R.string.add_alarm_button, true);
        add.setContentDescription(getString(R.string.add_alarm));
        add.setOnClickListener(view -> openEditor(0, 7, 0, true));
        actions.addView(add, new LinearLayout.LayoutParams(WRAP, WRAP));
        content.addView(actions, marginTop(12));

        if (alarmClock.isElarm()) {
            content.addView(label(R.string.elarm_active, 14, MUTED, Typeface.DEFAULT), marginTop(4));
        }
        alarmList = column();
        content.addView(alarmList, marginTop(12));
        renderAlarmList();
    }

    private void renderAlarmList() {
        if (alarmList == null) return;
        alarmList.removeAllViews();
        List<AlarmClock.Alarm> alarms = alarmClock.alarms();
        boolean enabled = !alarmClock.isElarm() && alarms.stream().anyMatch(alarm -> alarm.enabled);
        if (enabled && !alarmClock.canSchedule()) {
            alarmList.addView(accessCard(R.string.allow_exact_title, R.string.allow_exact_hint,
                    R.string.allow_exact, this::openExactAlarmSettings));
        } else if (enabled && !alarmClock.canNotifyAlarm()) {
            Button notifications = button(R.string.allow_notifications, false);
            notifications.setOnClickListener(view -> offerNotifications());
            alarmList.addView(notifications, full());
        }

        if (alarms.isEmpty()) alarmList.addView(emptyState(), full());
        for (AlarmClock.Alarm alarm : alarms) {
            LinearLayout.LayoutParams params = full();
            if (alarmList.getChildCount() > 0) params.topMargin = dp(8);
            alarmList.addView(alarmCard(alarm), params);
        }
    }

    private View emptyState() {
        TextView hint = label(R.string.empty, 16, MUTED, Typeface.DEFAULT);
        hint.setPadding(dp(2), dp(14), dp(2), dp(14));
        return hint;
    }

    private View alarmCard(AlarmClock.Alarm alarm) {
        LinearLayout card = row();
        card.setPadding(dp(5), 0, dp(16), 0);
        card.setBackground(shape(cloudMode() ? 0xff1b222a : CARD, BORDER, 16));
        String time = decimalTime(alarm.hour, alarm.minute);
        LinearLayout tap = column();
        tap.setPadding(dp(13), dp(12), dp(6), dp(12));
        tap.setBackground(pressable(0, 0, 18, 0x20ffffff));
        tap.addView(label(time, 35, alarm.enabled ? CREAM : MUTED, SERIF));
        String radix = baseDigits(alarm.hour) + " : " + baseDigits(alarm.minute);
        tap.addView(label(getString(R.string.daily_time, radix), 13, MUTED, Typeface.DEFAULT), marginTop(2));
        String description = getString(R.string.edit_time, time);
        if (alarm.enabled && alarm.snoozedUntil > System.currentTimeMillis()) {
            ZonedDateTime until = Instant.ofEpochMilli(alarm.snoozedUntil).atZone(ZoneId.systemDefault());
            String snooze = getString(R.string.snoozed_until, decimalTime(until.getHour(), until.getMinute()));
            tap.addView(label(snooze, 13, accentColor(), Typeface.DEFAULT), marginTop(2));
            description += ". " + snooze;
        }
        tap.setContentDescription(description);
        tap.setFocusable(true);
        tap.setOnClickListener(view -> openEditor(alarm.id, alarm.hour, alarm.minute, alarm.enabled));
        card.addView(tap, new LinearLayout.LayoutParams(0, WRAP, 1));

        Switch on = toggle(alarm.enabled);
        on.setMinimumHeight(dp(48));
        on.setMinimumWidth(dp(48));
        on.setContentDescription(getString(R.string.alarm_switch, time));
        on.setOnCheckedChangeListener((control, checked) -> {
            alarmClock.save(alarm.id, alarm.hour, alarm.minute, checked);
            renderAlarmList();
            if (checked) requestInitialNotifications();
        });
        card.addView(on, new LinearLayout.LayoutParams(WRAP, WRAP));
        return card;
    }

    private void openEditor(int id, int hour, int minute, boolean enabled) {
        editingId = id;
        editingEnabled = enabled;
        LinearLayout form = column();
        form.setPadding(dp(24), dp(8), dp(24), dp(16));
        LinearLayout wheels = row();
        hourPicker = picker(23, hour, R.string.hour_base);
        minutePicker = picker(59, minute, R.string.minute_base);
        TextView preview = label(editorPreview(), 23, accentColor(), SERIF);
        preview.setGravity(Gravity.CENTER);
        preview.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        Runnable updatePreview = () -> preview.setText(editorPreview());
        addPickerColumn(wheels, hourPicker, R.string.hour_base_label, R.string.hour_base, updatePreview);
        addPickerColumn(wheels, minutePicker, R.string.minute_base_label, R.string.minute_base, updatePreview);
        form.addView(wheels, full());
        form.addView(preview, marginTop(12));
        NumberPicker.OnValueChangeListener update = (picker, old, value) -> updatePreview.run();
        hourPicker.setOnValueChangedListener(update);
        minutePicker.setOnValueChangedListener(update);
        if (!alarmClock.isElarm()) {
            form.addView(label(R.string.base_one, 14, MUTED, SERIF_ITALIC), marginTop(11));
        }

        ScrollView body = new ScrollView(this);
        body.addView(form, new ScrollView.LayoutParams(MATCH, WRAP));
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle(id == 0 ? R.string.add_alarm : R.string.edit_alarm)
                .setView(body)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save_alarm, (view, action) -> {
                    alarmClock.save(id, pickerValue(hourPicker), pickerValue(minutePicker), enabled);
                    renderAlarmList();
                    if (enabled) requestInitialNotifications();
                });
        if (id != 0) dialog.setNeutralButton(R.string.delete_alarm, (view, action) -> confirmDelete(id, hour, minute));

        editor = dialog.create();
        editor.setOnDismissListener(view -> editor = null);
        editor.show();
    }

    private NumberPicker picker(int maximum, int value, int field) {
        NumberPicker picker = new NumberPicker(this);
        picker.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);
        picker.setMinValue(0);
        picker.setMaxValue(maximum - 1);
        String[] labels = new String[maximum];
        for (int index = 0; index < labels.length; index++) labels[index] = baseDigits(index == 0 ? 0 : index + 1);
        picker.setDisplayedValues(labels);
        picker.setValue(value == 0 ? 0 : value - 1);
        picker.setContentDescription(getString(field));
        if (Build.VERSION.SDK_INT >= 29) {
            picker.setTextColor(CREAM);
            picker.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 25, getResources().getDisplayMetrics()));
            picker.setSelectionDividerHeight(dp(1));
        }
        return picker;
    }

    private void addPickerColumn(LinearLayout wheels, NumberPicker picker, int caption, int field,
                                 Runnable updatePreview) {
        LinearLayout column = column();
        column.setGravity(Gravity.CENTER);
        TextView label = label(caption, 11, MUTED, MEDIUM);
        label.setGravity(Gravity.CENTER);
        label.setLetterSpacing(.12f);
        column.addView(label, full());
        column.addView(picker, new LinearLayout.LayoutParams(MATCH, dp(124)));
        Button choose = button(getString(R.string.choose_base, getString(field)), false);
        choose.setTextSize(12);
        choose.setPadding(dp(6), 0, dp(6), 0);
        choose.setOnClickListener(view -> chooseBase(picker, field, updatePreview));
        LinearLayout.LayoutParams button = full();
        button.setMargins(dp(4), 0, dp(4), 0);
        column.addView(choose, button);
        wheels.addView(column, new LinearLayout.LayoutParams(0, WRAP, 1));
    }

    private void chooseBase(NumberPicker picker, int field, Runnable updatePreview) {
        String[] choices = new String[picker.getMaxValue() + 1];
        choices[0] = getString(R.string.zero_choice);
        for (int index = 1; index < choices.length; index++) {
            int base = index + 1;
            choices[index] = getString(R.string.base_choice, base, baseDigits(base));
        }
        showSecondary(new AlertDialog.Builder(this)
                .setTitle(getString(R.string.choose_base, getString(field)))
                .setSingleChoiceItems(choices, picker.getValue(), (dialog, selected) -> {
                    picker.setValue(selected);
                    updatePreview.run();
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void showSecondary(AlertDialog.Builder builder) {
        secondaryDialog = builder.create();
        secondaryDialog.setOnDismissListener(dialog -> secondaryDialog = null);
        secondaryDialog.show();
    }

    private static int pickerValue(NumberPicker picker) {
        int index = picker.getValue();
        return index == 0 ? 0 : index + 1;
    }

    private String editorPreview() {
        return getString(R.string.local_time, decimalTime(pickerValue(hourPicker), pickerValue(minutePicker)));
    }

    private void confirmDelete(int id, int hour, int minute) {
        showSecondary(new AlertDialog.Builder(this)
                .setMessage(getString(R.string.delete_alarm_prompt, decimalTime(hour, minute)))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.delete_alarm, (view, action) -> {
                    alarmClock.delete(id);
                    renderAlarmList();
                }));
    }

    private void renderSettings() {
        boolean elarm = alarmClock.isElarm();
        if (elarm && page == Page.ADVANCED) page = Page.SETTINGS;
        LinearLayout header = row();
        header.addView(iconButton(R.drawable.ui_back, R.string.back, view -> navigateBack()),
                new LinearLayout.LayoutParams(dp(48), dp(48)));
        int titleLabel = switch (page) {
            case ADVANCED -> R.string.advanced;
            case ABOUT -> R.string.about_ten;
            default -> R.string.settings;
        };
        TextView heading = label(titleLabel, 29, CREAM, SERIF);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        LinearLayout.LayoutParams title = new LinearLayout.LayoutParams(0, WRAP, 1);
        title.setMarginStart(dp(12));
        header.addView(heading, title);
        content.addView(header, full());
        if (page == Page.ABOUT) {
            TextView chineseTitle = label(R.string.title_shi, 26, accentColor(), SERIF);
            chineseTitle.setTextLocale(Locale.TRADITIONAL_CHINESE);
            chineseTitle.setLetterSpacing(.12f);
            content.addView(chineseTitle, marginTop(16));
            content.addView(label(R.string.premise, 21, CREAM, SERIF), marginTop(10));
            content.addView(label(R.string.premise_answer, 16, accentColor(), SERIF_ITALIC), marginTop(4));
            ImageView hourglass = new ImageView(this);
            hourglass.setImageResource(R.drawable.hourglass);
            hourglass.setContentDescription(getString(R.string.about_hourglass));
            hourglass.setAdjustViewBounds(true);
            hourglass.setBackground(shape(CARD, 0, 16));
            hourglass.setClipToOutline(true);
            content.addView(hourglass, marginTop(16));
            content.addView(label(R.string.sleepy, 16, MUTED, SERIF_ITALIC), marginTop(18));
            if (cloudMode()) content.addView(label(R.string.languages, 16, MUTED, SERIF_ITALIC), marginTop(14));
            return;
        }
        if (page == Page.ADVANCED) {
            content.addView(accessCard(R.string.advanced_hint, R.string.correction_promises,
                    R.string.correction, this::beginCorrection), marginTop(18));
            return;
        }

        Switch mode = toggle(elarm);
        mode.setOnCheckedChangeListener((view, enabled) -> {
            if (enabled) {
                view.setChecked(false);
                showSecondary(new AlertDialog.Builder(this)
                        .setTitle(R.string.elarm)
                        .setMessage(R.string.elarm_warning)
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton(R.string.enable_elarm, (dialog, action) -> changeElarm(true)));
            } else {
                changeElarm(false);
            }
        });
        content.addView(settingsSwitch(R.string.elarm, R.string.elarm_hint, mode), marginTop(18));
        content.addView(settingsRow(R.string.mo_sleep, snoozeDuration(alarmClock.snoozeMinutes()),
                this::chooseSnooze), marginTop(8));
        content.addView(settingsRow(R.string.appearance, getString(cloudMode() ? R.string.cloud_appearance : R.string.ember_appearance),
                this::chooseAppearance), marginTop(8));
        if (!elarm) {
            content.addView(settingsRow(R.string.notification_setting, getString(R.string.notification_setting_hint),
                    this::offerNotifications), marginTop(8));
            content.addView(settingsRow(R.string.yhwh_message_settings, getString(R.string.yhwh_message_settings_hint),
                    this::openMessageSettings), marginTop(8));
            if (Build.VERSION.SDK_INT >= 34 && !alarmClock.canUseFullScreenIntent()) {
                content.addView(settingsRow(R.string.lock_screen_setting, getString(R.string.lock_screen_hint),
                        () -> startActivity(systemSettings(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT))), marginTop(8));
            }
            content.addView(settingsRow(R.string.advanced, getString(R.string.advanced_hint),
                    () -> openPage(Page.ADVANCED)), marginTop(8));
        }
        content.addView(settingsRow(R.string.about_ten, "", () -> openPage(Page.ABOUT)), marginTop(8));
    }

    private void chooseAppearance() {
        String[] choices = { getString(R.string.ember_appearance), getString(R.string.cloud_appearance) };
        showSecondary(new AlertDialog.Builder(this)
            .setTitle(R.string.appearance)
            .setSingleChoiceItems(choices, cloudMode() ? 1 : 0, (dialog, index) -> {
                appearance.edit().putBoolean(SHI, index == 1).apply();
                dialog.dismiss();
                renderPage();
            })
            .setNegativeButton(android.R.string.cancel, null));
    }

    private void changeElarm(boolean enabled) {
        alarmClock.setElarm(enabled);
        openPage(Page.SETTINGS);
    }

    private String snoozeDuration(int minutes) {
        return minutes == 0 ? getString(R.string.snooze_off)
                : getResources().getQuantityString(R.plurals.snooze_duration, minutes, minutes);
    }

    private void chooseSnooze() {
        int current = alarmClock.snoozeMinutes();
        int selected = -1;
        String[] choices = new String[SNOOZE_DURATIONS.length];
        for (int index = 0; index < choices.length; index++) {
            int duration = SNOOZE_DURATIONS[index];
            choices[index] = snoozeDuration(duration);
            if (current == duration) selected = index;
        }
        showSecondary(new AlertDialog.Builder(this)
                .setTitle(R.string.mo_sleep)
                .setSingleChoiceItems(choices, selected, (dialog, index) -> {
                    alarmClock.setSnoozeMinutes(SNOOZE_DURATIONS[index]);
                    dialog.dismiss();
                    renderPage();
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private View settingsSwitch(int title, int hint, Switch control) {
        LinearLayout row = row();
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.setBackground(shape(CARD, BORDER, 18));
        row.addView(settingsCopy(title, getString(hint)), new LinearLayout.LayoutParams(0, WRAP, 1));
        control.setMinHeight(dp(48));
        control.setContentDescription(getString(title));
        row.addView(control, new LinearLayout.LayoutParams(WRAP, WRAP));
        return row;
    }

    private View settingsRow(int title, String hint, Runnable open) {
        LinearLayout row = row();
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        row.setBackground(pressable(CARD, BORDER, 18, 0x25ffffff));
        row.setFocusable(true);
        row.setOnClickListener(view -> open.run());
        row.addView(settingsCopy(title, hint), new LinearLayout.LayoutParams(0, WRAP, 1));
        TextView arrow = label("›", 27, accentColor(), Typeface.DEFAULT);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(arrow);
        return row;
    }

    private LinearLayout settingsCopy(int title, String hint) {
        LinearLayout copy = column();
        copy.addView(label(title, 17, CREAM, MEDIUM));
        if (!hint.isEmpty()) copy.addView(label(hint, 14, MUTED, Typeface.DEFAULT), marginTop(4));
        return copy;
    }

    private View accessCard(int title, int hint, int cta, Runnable action) {
        LinearLayout card = settingsCopy(title, getString(hint));
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(shape(CARD, BORDER, 18));
        Button button = button(cta, false);
        button.setOnClickListener(view -> action.run());
        card.addView(button, marginTop(10));
        return card;
    }

    private void renderRinging() {
        LinearLayout ring = column();
        ring.setGravity(Gravity.CENTER);
        ring.setPadding(dp(24), dp(32), dp(24), dp(28));
        ring.setBackground(shape(CARD, BORDER, 24));
        ring.addView(icon(R.drawable.ui_bell), new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView wake = label(R.string.ringing, 49, CREAM, SERIF);
        wake.setGravity(Gravity.CENTER);
        if (Build.VERSION.SDK_INT >= 28) wake.setAccessibilityHeading(true);
        ring.addView(wake, marginTop(22));
        Button dismiss = button(R.string.dismiss_alarm, true);
        dismiss.setOnClickListener(view -> {
            alarmClock.dismiss();
            syncRinging();
        });
        ring.addView(dismiss, marginTop(24));
        if (alarmClock.snoozeMinutes() > 0) {
            long occurrence = ringingAt;
            Button snooze = button(R.string.mo_sleep, false);
            snooze.setOnClickListener(view -> {
                if (!alarmClock.snooze(occurrence) && alarmClock.ringingAt() == occurrence) {
                    Toast.makeText(this, R.string.snooze_failed, Toast.LENGTH_SHORT).show();
                }
                syncRinging();
            });
            ring.addView(snooze, marginTop(10));
        }
        content.addView(ring, marginTop(28));
    }

    private void openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= 31) startActivity(systemSettings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM));
    }

    private Intent systemSettings(String action) {
        return new Intent(action, Uri.fromParts("package", getPackageName(), null));
    }

    private boolean missingRuntimeNotificationPermission() {
        return Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED;
    }

    private boolean canPromptNotifications() {
        return Build.VERSION.SDK_INT >= 33 && missingRuntimeNotificationPermission()
                && (!appearance.getBoolean(ASKED_NOTIFICATIONS, false)
                    || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS));
    }

    private void requestInitialNotifications() {
        if (!alarmClock.isElarm() && missingRuntimeNotificationPermission()
                && !appearance.getBoolean(ASKED_NOTIFICATIONS, false)) {
            requestNotificationPermission(ASK_NOTIFICATIONS);
        }
    }

    private void offerNotifications() {
        if (canPromptNotifications()) {
            requestNotificationPermission(ASK_NOTIFICATIONS);
        } else {
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        }
    }

    private void openMessageSettings() {
        if (missingRuntimeNotificationPermission()) {
            offerNotifications();
            return;
        }
        startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
            .putExtra(Settings.EXTRA_CHANNEL_ID, YhwhMessages.CHANNEL_ID));
    }

    private void requestNotificationPermission(int request) {
        if (Build.VERSION.SDK_INT < 33) return;
        appearance.edit().putBoolean(ASKED_NOTIFICATIONS, true).apply();
        requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, request);
    }

    private void beginCorrection() {
        if (canPromptNotifications()) requestNotificationPermission(ASK_CORRECTION_NOTIFICATION);
        else correctMath();
    }

    private void correctMath() {
        if (alarmClock.isElarm()) return;
        alarmClock.correctMath();
        openPage(Page.ALARMS);
        if (alarmClock.canNotifyMath()) {
            Toast.makeText(this, R.string.correction_result, Toast.LENGTH_SHORT).show();
        } else {
            showSecondary(new AlertDialog.Builder(this)
                    .setTitle(R.string.correction_result)
                    .setMessage(AlarmClock.MATH_REBUKE)
                    .setPositiveButton(android.R.string.ok, null));
        }
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        alarmClock.rescheduleMessages();
        if (request == ASK_CORRECTION_NOTIFICATION) correctMath();
        else if (request == ASK_NOTIFICATIONS) renderAlarmList();
    }

    private static String decimalTime(int hour, int minute) {
        return String.format(Locale.ROOT, "%02d:%02d", hour, minute);
    }

    private static String baseDigits(int value) {
        if (value == 0) return "00";
        StringBuilder result = new StringBuilder("10");
        if (value >= 10) result.append(SUBSCRIPTS.charAt(value / 10));
        return result.append(SUBSCRIPTS.charAt(value % 10)).toString();
    }

    private int dp(float amount) {
        return Math.round(amount * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable shape(int fill, int stroke, int corners) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(fill);
        if (stroke != 0) background.setStroke(dp(1), stroke);
        background.setCornerRadius(dp(corners));
        return background;
    }

    private RippleDrawable pressable(int fill, int stroke, int corners, int ripple) {
        return new RippleDrawable(ColorStateList.valueOf(ripple), shape(fill, stroke, corners),
                shape(0xffffffff, 0, corners));
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private LinearLayout.LayoutParams full() {
        return new LinearLayout.LayoutParams(MATCH, WRAP);
    }

    private LinearLayout.LayoutParams marginTop(int margin) {
        LinearLayout.LayoutParams params = full();
        params.topMargin = dp(margin);
        return params;
    }

    private TextView label(int text, float size, int color, Typeface typeface) {
        return label(getString(text), size, color, typeface);
    }

    private TextView label(String text, float size, int color, Typeface typeface) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setTypeface(typeface);
        return label;
    }

    private ImageView icon(int resource) {
        ImageView view = new ImageView(this);
        view.setImageResource(resource);
        view.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }

    private ImageButton iconButton(int resource, int description, View.OnClickListener click) {
        ImageButton view = new ImageButton(this);
        view.setImageResource(resource);
        view.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        view.setBackground(pressable(CARD, BORDER, 24, 0x25ffffff));
        view.setContentDescription(getString(description));
        view.setOnClickListener(click);
        return view;
    }

    private Button button(int text, boolean accent) {
        return button(getString(text), accent);
    }

    private Button button(String text, boolean accent) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTypeface(MEDIUM);
        button.setTextSize(14);
        button.setTextColor(accent ? 0xff24180d : accentColor());
        button.setPadding(dp(15), 0, dp(15), 0);
        button.setMinWidth(0);
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setStateListAnimator(null);
        button.setBackground(pressable(accent ? accentColor() : 0xff2b2119, accent ? 0 : BORDER, 15,
                accent ? 0x3024180d : 0x30ffffff));
        return button;
    }

    private Switch toggle(boolean checked) {
        Switch toggle = new Switch(this);
        toggle.setShowText(false);
        toggle.setChecked(checked);
        int[][] states = { { android.R.attr.state_checked }, { } };
        toggle.setThumbTintList(new ColorStateList(states, new int[] { accentColor(), 0xffc0a88c }));
        toggle.setTrackTintList(new ColorStateList(states, new int[] { 0xff916840, 0xff5a4e43 }));
        return toggle;
    }
}
