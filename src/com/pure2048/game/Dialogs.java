package com.pure2048.game;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import com.pure2048.core.Stats;

import java.text.NumberFormat;
import java.util.Locale;

/** Programmatic, palette aware dialogs (no AppCompat, no XML needed). */
final class Dialogs {

    private static final int BOARD_SIZE = Store.BOARD_SIZE;

    interface SettingsCallback {
        void onTheme(int theme);

        void onHaptics(boolean enabled);

        void onHapticStrength(int strength);

        void onSound(boolean enabled);

        void onClearRecords();
    }

    private Dialogs() {
    }

    // -------------------------------------------------------------- settings

    static void settings(final Activity activity, final Palette palette, final Store store,
                         Stats stats, final SettingsCallback callback) {
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        final LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.rounded(palette.cardBg, Ui.dp(activity, 22f)));
        int padH = Ui.dpi(activity, 22f);
        card.setPadding(padH, Ui.dpi(activity, 18f), padH, Ui.dpi(activity, 16f));

        TextView title = text(activity, activity.getString(R.string.settings_title), 21f, palette.text);
        title.setTypeface(Ui.black());
        card.addView(title);

        card.addView(section(activity, palette, R.string.section_theme));
        LinearLayout themeRow = new LinearLayout(activity);
        themeRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams themeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        themeParams.topMargin = Ui.dpi(activity, 8f);
        card.addView(themeRow, themeParams);
        String[] themeLabels = {
                activity.getString(R.string.theme_system),
                activity.getString(R.string.theme_light),
                activity.getString(R.string.theme_dark)
        };
        for (int i = 0; i < themeLabels.length; i++) {
            final int theme = i;
            TextView chip = chip(activity, palette, themeLabels[i], store.theme() == theme);
            LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(
                    0, Ui.dpi(activity, 42f), 1f);
            chipParams.setMargins(i == 0 ? 0 : Ui.dpi(activity, 8f), 0, 0, 0);
            chip.setLayoutParams(chipParams);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    callback.onTheme(theme);
                }
            });
            themeRow.addView(chip);
        }

        card.addView(section(activity, palette, R.string.section_feedback));
        card.addView(toggleRow(activity, palette,
                activity.getString(R.string.haptics),
                activity.getString(R.string.haptics_desc),
                store.haptics(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        store.setHaptics(isChecked);
                        callback.onHaptics(isChecked);
                    }
                }));
        card.addView(toggleRow(activity, palette,
                activity.getString(R.string.sound),
                activity.getString(R.string.sound_desc),
                store.sound(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        store.setSound(isChecked);
                        callback.onSound(isChecked);
                    }
                }));
        card.addView(strengthRow(activity, palette, store, callback));

        if (stats != null) {
            card.addView(section(activity, palette, R.string.section_stats));
            NumberFormat numbers = NumberFormat.getIntegerInstance(Locale.getDefault());
            card.addView(statRow(activity, palette,
                    activity.getString(R.string.board_size_item, BOARD_SIZE, BOARD_SIZE),
                    activity.getString(R.string.stat_size_value,
                            numbers.format(stats.bestScore(BOARD_SIZE)),
                            String.valueOf(stats.bestTile(BOARD_SIZE)))));
            card.addView(statRow(activity, palette, activity.getString(R.string.stat_games),
                    numbers.format(stats.gamesStarted)));
            card.addView(statRow(activity, palette, activity.getString(R.string.stat_wins),
                    numbers.format(stats.gamesWon)));
            card.addView(statRow(activity, palette, activity.getString(R.string.stat_moves),
                    numbers.format(stats.totalMoves)));
            card.addView(statRow(activity, palette, activity.getString(R.string.stat_undos),
                    numbers.format(stats.undos)));
            card.addView(statRow(activity, palette, activity.getString(R.string.stat_time),
                    duration(stats.playMillis)));
        }

        card.addView(section(activity, palette, R.string.section_about));
        TextView about = text(activity,
                activity.getString(R.string.about_text, MainActivity.VERSION), 12f, palette.textDim);
        about.setLineSpacing(Ui.dp(activity, 3f), 1f);
        card.addView(about);

        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams buttonsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        buttonsParams.topMargin = Ui.dpi(activity, 20f);
        card.addView(buttons, buttonsParams);

        TextView clear = button(activity, palette, activity.getString(R.string.clear_records), false);
        clear.setTextColor(palette.dark ? 0xFFE8A197 : 0xFFC0503F);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                confirm(activity, palette,
                        activity.getString(R.string.clear_records),
                        activity.getString(R.string.clear_confirm),
                        activity.getString(R.string.confirm),
                        new Runnable() {
                            @Override
                            public void run() {
                                callback.onClearRecords();
                            }
                        });
            }
        });
        buttons.addView(clear, new LinearLayout.LayoutParams(0,
                Ui.dpi(activity, 48f), 1f));

        TextView close = button(activity, palette, activity.getString(R.string.close), true);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(0,
                Ui.dpi(activity, 48f), 1f);
        closeParams.leftMargin = Ui.dpi(activity, 8f);
        buttons.addView(close, closeParams);

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.setClipToPadding(false);
        scroll.addView(card, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dialog.setContentView(scroll);
        dialog.setCanceledOnTouchOutside(true);
        sizeAndShow(activity, dialog, card, 0.94f, 500f, 0.9f);
    }

    static void result(final Activity activity, Palette palette, String title, String message,
                       String primaryLabel, final Runnable primary,
                       String secondaryLabel, final Runnable secondary) {
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.rounded(palette.cardBg, Ui.dp(activity, 20f)));
        int pad = Ui.dpi(activity, 22f);
        card.setPadding(pad, pad, pad, Ui.dpi(activity, 16f));

        TextView heading = text(activity, title, 20f, palette.text);
        heading.setTypeface(Ui.black());
        card.addView(heading);

        TextView body = text(activity, message, 13f, palette.textDim);
        body.setLineSpacing(Ui.dp(activity, 3f), 1f);
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyParams.topMargin = Ui.dpi(activity, 8f);
        card.addView(body, bodyParams);

        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams buttonsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        buttonsParams.topMargin = Ui.dpi(activity, 18f);
        card.addView(buttons, buttonsParams);

        TextView second = button(activity, palette, secondaryLabel, false);
        second.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                if (secondary != null) {
                    secondary.run();
                }
            }
        });
        buttons.addView(second, new LinearLayout.LayoutParams(0, Ui.dpi(activity, 46f), 1f));

        TextView first = button(activity, palette, primaryLabel, true);
        first.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                if (primary != null) {
                    primary.run();
                }
            }
        });
        LinearLayout.LayoutParams firstParams = new LinearLayout.LayoutParams(0,
                Ui.dpi(activity, 46f), 1f);
        firstParams.leftMargin = Ui.dpi(activity, 8f);
        buttons.addView(first, firstParams);

        dialog.setContentView(card);
        dialog.setCanceledOnTouchOutside(false);
        sizeAndShow(activity, dialog, card, 0.86f, 380f, 0.85f);
    }

    // --------------------------------------------------------------- confirm

    static void confirm(final Activity activity, Palette palette, String title, String message,
                        String positive, final Runnable onConfirm) {
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.rounded(palette.cardBg, Ui.dp(activity, 20f)));
        int pad = Ui.dpi(activity, 22f);
        card.setPadding(pad, pad, pad, Ui.dpi(activity, 16f));

        TextView heading = text(activity, title, 18f, palette.text);
        heading.setTypeface(Ui.black());
        card.addView(heading);

        TextView body = text(activity, message, 13f, palette.textDim);
        body.setLineSpacing(Ui.dp(activity, 3f), 1f);
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyParams.topMargin = Ui.dpi(activity, 10f);
        card.addView(body, bodyParams);

        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams buttonsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        buttonsParams.topMargin = Ui.dpi(activity, 20f);
        card.addView(buttons, buttonsParams);

        TextView cancel = button(activity, palette, activity.getString(R.string.cancel), false);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, Ui.dpi(activity, 46f), 1f));

        TextView ok = button(activity, palette, positive, true);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                onConfirm.run();
            }
        });
        LinearLayout.LayoutParams okParams = new LinearLayout.LayoutParams(0,
                Ui.dpi(activity, 46f), 1f);
        okParams.leftMargin = Ui.dpi(activity, 8f);
        buttons.addView(ok, okParams);

        dialog.setContentView(card);
        dialog.setCanceledOnTouchOutside(true);
        sizeAndShow(activity, dialog, card, 0.86f, 360f, 0.85f);
    }

    // --------------------------------------------------------------- helpers

    private static void sizeAndShow(Activity activity, Dialog dialog, View card,
                                    float widthFraction, float maxWidthDp, float maxHeightFraction) {
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params = window.getAttributes();
            params.dimAmount = 0.45f;
            params.gravity = Gravity.CENTER;
            int screenWidth = activity.getResources().getDisplayMetrics().widthPixels;
            int screenHeight = activity.getResources().getDisplayMetrics().heightPixels;
            int width = Math.min((int) (screenWidth * widthFraction), Ui.dpi(activity, maxWidthDp));
            params.width = width;
            card.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            params.height = Math.min(card.getMeasuredHeight(),
                    (int) (screenHeight * maxHeightFraction));
            window.setAttributes(params);
        }
        dialog.show();
    }

    private static View strengthRow(final Activity activity, final Palette palette,
                                    final Store store, final SettingsCallback callback) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = Ui.dpi(activity, 10f);
        row.setLayoutParams(params);

        TextView label = text(activity, activity.getString(R.string.haptics_strength), 14f, palette.text);
        label.setTypeface(Ui.medium());
        row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final String[] labels = {
                activity.getString(R.string.strength_light),
                activity.getString(R.string.strength_medium),
                activity.getString(R.string.strength_strong)
        };
        final TextView[] chips = new TextView[labels.length];
        final Runnable refresh = new Runnable() {
            @Override
            public void run() {
                for (int i = 0; i < chips.length; i++) {
                    boolean selected = store.hapticStrength() == i;
                    chips[i].setBackground(chipBackground(activity, palette, selected));
                    chips[i].setTextColor(selected ? 0xFF2A2015 : palette.text);
                }
            }
        };
        for (int i = 0; i < labels.length; i++) {
            final int strength = i;
            TextView chip = chip(activity, palette, labels[i], store.hapticStrength() == i);
            LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(
                    Ui.dpi(activity, 52f), Ui.dpi(activity, 38f));
            chipParams.leftMargin = Ui.dpi(activity, 6f);
            chip.setLayoutParams(chipParams);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    store.setHapticStrength(strength);
                    refresh.run();
                    Haptics.fire(activity, store, Haptics.MERGE);
                    callback.onHapticStrength(strength);
                }
            });
            chips[i] = chip;
            row.addView(chip);
        }
        return row;
    }

    private static View toggleRow(Activity activity, Palette palette, String title, String description,
                                  boolean checked, CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = Ui.dpi(activity, 12f);
        row.setLayoutParams(params);

        LinearLayout labels = new LinearLayout(activity);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView heading = text(activity, title, 15f, palette.text);
        heading.setTypeface(Ui.medium());
        labels.addView(heading);
        labels.addView(text(activity, description, 12f, palette.textDim));
        row.addView(labels, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch toggle = new Switch(activity);
        toggle.setChecked(checked);
        toggle.setOnCheckedChangeListener(listener);
        row.addView(toggle);
        return row;
    }

    private static TextView text(Activity activity, CharSequence content, float sizeSp, int color) {
        TextView view = new TextView(activity);
        view.setText(content);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        return view;
    }

    private static TextView section(Activity activity, Palette palette, int stringRes) {
        TextView view = text(activity, activity.getString(stringRes), 10.5f, palette.textDim);
        view.setTypeface(Ui.medium());
        view.setLetterSpacing(0.12f);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = Ui.dpi(activity, 18f);
        params.bottomMargin = Ui.dpi(activity, 6f);
        view.setLayoutParams(params);
        return view;
    }

    private static android.graphics.drawable.Drawable chipBackground(Activity activity, Palette palette, boolean selected) {
        float radius = Ui.dp(activity, 12f);
        return selected
                ? Ui.ripple(palette.accent, radius, 0x33000000)
                : Ui.ripple(palette.buttonAltBg, radius, palette.dark ? 0x33FFFFFF : 0x22000000);
    }

    private static TextView chip(Activity activity, Palette palette, String label, boolean selected) {
        TextView view = new TextView(activity);
        view.setText(label);
        view.setTextSize(14f);
        view.setTypeface(Ui.medium());
        view.setGravity(Gravity.CENTER);
        view.setClickable(true);
        view.setTextColor(selected ? 0xFF2A2015 : palette.text);
        float radius = Ui.dp(activity, 12f);
        view.setBackground(chipBackground(activity, palette, selected));
        return view;
    }

    private static TextView button(Activity activity, Palette palette, String label, boolean primary) {
        TextView view = new TextView(activity);
        view.setText(label);
        view.setTextSize(14f);
        view.setTypeface(Ui.medium());
        view.setGravity(Gravity.CENTER);
        view.setClickable(true);
        view.setTextColor(primary ? palette.buttonText : palette.buttonAltText);
        float radius = Ui.dp(activity, 14f);
        view.setBackground(primary
                ? Ui.ripple(palette.buttonBg, radius, palette.dark ? 0x33000000 : 0x33FFFFFF)
                : Ui.ripple(palette.buttonAltBg, radius, palette.dark ? 0x33FFFFFF : 0x22000000));
        return view;
    }

    private static LinearLayout statRow(Activity activity, Palette palette, String label, String value) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = Ui.dpi(activity, 8f);
        row.setLayoutParams(params);

        TextView left = text(activity, label, 13f, palette.textDim);
        TextView right = text(activity, value, 13f, palette.text);
        right.setTypeface(Ui.medium());
        row.addView(left, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(right);
        return row;
    }

    // ---------------------------------------------------------------- doudizhu

    interface DdzSettingsCallback {
        void onSound(boolean on);

        void onCounter(boolean on);

        void onSort(boolean on);

        void onShuffle(boolean on);
    }

    /** The four switches the official client keeps behind its cog. */
    static void ddzSettings(final Activity activity, final Store store,
                            final DdzSettingsCallback callback) {
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.rounded(0xFF1B5E3F, Ui.dp(activity, 20f),
                0x80EFC96E, Ui.dp(activity, 1.2f)));
        int pad = Ui.dpi(activity, 20f);
        card.setPadding(pad, Ui.dpi(activity, 16f), pad, Ui.dpi(activity, 14f));

        TextView heading = text(activity, activity.getString(R.string.ddz_settings),
                18f, DdzArt.CREAM);
        heading.setTypeface(Ui.black());
        card.addView(heading);

        card.addView(ddzToggle(activity, activity.getString(R.string.ddz_sound_toggle),
                store.ddzSound(), new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        store.setDdzSound(isChecked);
                        callback.onSound(isChecked);
                    }
                }));
        card.addView(ddzToggle(activity, activity.getString(R.string.ddz_counter_toggle),
                store.ddzCounter(), new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        store.setDdzCounter(isChecked);
                        callback.onCounter(isChecked);
                    }
                }));
        card.addView(ddzToggle(activity, activity.getString(R.string.ddz_sort_toggle),
                store.ddzAutoSort(), new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        store.setDdzAutoSort(isChecked);
                        callback.onSort(isChecked);
                    }
                }));
        card.addView(ddzToggle(activity, activity.getString(R.string.ddz_shuffle_toggle),
                store.ddzShuffle(), new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        store.setDdzShuffle(isChecked);
                        callback.onShuffle(isChecked);
                    }
                }));

        TextView close = text(activity, activity.getString(R.string.close), 14f, 0xFF3A2410);
        close.setTypeface(Ui.black());
        close.setGravity(Gravity.CENTER);
        close.setClickable(true);
        close.setBackground(Ui.ripple(0xFFE9BE55, Ui.dp(activity, 16f), 0x55FFFFFF));
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dpi(activity, 44f));
        closeParams.topMargin = Ui.dpi(activity, 18f);
        card.addView(close, closeParams);

        dialog.setContentView(card);
        dialog.setCanceledOnTouchOutside(true);
        sizeAndShow(activity, dialog, card, 0.8f, 380f, 0.85f);
    }

    private static View ddzToggle(Activity activity, String label, boolean checked,
                                  CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = Ui.dpi(activity, 12f);
        row.setLayoutParams(params);
        TextView name = text(activity, label, 14f, DdzArt.CREAM);
        name.setTypeface(Ui.medium());
        row.addView(name, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch toggle = new Switch(activity);
        toggle.setChecked(checked);
        toggle.setOnCheckedChangeListener(listener);
        row.addView(toggle);
        return row;
    }

    /**
     * Rules sheet for Doudizhu: how the bid stages work, the card order, the
     * legal combinations and how the score is multiplied.
     */
    static void ddzRules(final Activity activity, Palette palette) {
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.rounded(palette.cardBg, Ui.dp(activity, 20f)));
        int pad = Ui.dpi(activity, 20f);
        card.setPadding(pad, Ui.dpi(activity, 16f), pad, Ui.dpi(activity, 14f));

        TextView heading = text(activity, activity.getString(R.string.ddz_rules_title),
                19f, palette.text);
        heading.setTypeface(Ui.black());
        card.addView(heading);

        addRule(card, activity, palette, R.string.ddz_rule_bid_title, R.string.ddz_rule_bid);
        addRule(card, activity, palette, R.string.ddz_rule_order_title, R.string.ddz_rule_order);
        addRule(card, activity, palette, R.string.ddz_rule_combo_title, R.string.ddz_rule_combo);
        addRule(card, activity, palette, R.string.ddz_rule_score_title, R.string.ddz_rule_score);
        addRule(card, activity, palette, R.string.ddz_rule_controls_title, R.string.ddz_rule_controls);

        TextView close = button(activity, palette, activity.getString(R.string.close), true);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dpi(activity, 46f));
        closeParams.topMargin = Ui.dpi(activity, 16f);
        card.addView(close, closeParams);

        ScrollView scroll = new ScrollView(activity);
        scroll.setClipToPadding(false);
        scroll.addView(card, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dialog.setContentView(scroll);
        dialog.setCanceledOnTouchOutside(true);
        sizeAndShow(activity, dialog, card, 0.9f, 520f, 0.9f);
    }

    private static void addRule(LinearLayout card, Activity activity, Palette palette,
                                int titleRes, int bodyRes) {
        TextView title = text(activity, activity.getString(titleRes), 13f, palette.text);
        title.setTypeface(Ui.medium());
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = Ui.dpi(activity, 12f);
        card.addView(title, titleParams);
        TextView body = text(activity, activity.getString(bodyRes), 12.5f, palette.textDim);
        body.setLineSpacing(Ui.dp(activity, 4f), 1f);
        card.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    static String duration(long millis) {
        long seconds = Math.max(0L, millis) / 1000L;
        long hours = seconds / 3600L;
        long minutes = (seconds % 3600L) / 60L;
        long secs = seconds % 60L;
        if (hours > 0L) {
            return String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, secs);
        }
        return String.format(Locale.getDefault(), "%d:%02d", minutes, secs);
    }
}


