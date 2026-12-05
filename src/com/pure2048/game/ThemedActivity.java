package com.pure2048.game;

import android.annotation.TargetApi;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.TextView;

/**
 * Shared chrome for the collection: theme selection, edge-to-edge insets,
 * system bar icons, a palette, the sound engine and button styling.
 */
public abstract class ThemedActivity extends Activity {

    protected Store store;
    protected Palette palette;
    protected Sfx sfx;

    protected abstract int layoutId();

    protected abstract void onReady();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        store = new Store(this);
        setTheme(store.themeRes());
        super.onCreate(savedInstanceState);
        palette = Palette.of(store.isDark());
        configureWindow();
        setContentView(layoutId());
        View root = findViewById(R.id.root);
        if (root != null) {
            root.setBackgroundColor(palette.bg);
            applyInsets(root);
        }
        sfx = new Sfx(this);
        onReady();
    }

    protected void styleButton(TextView view, boolean primary) {
        if (view == null) {
            return;
        }
        float radius = Ui.dp(this, 15f);
        int ripple = primary
                ? (palette.dark ? 0x33000000 : 0x33FFFFFF)
                : (palette.dark ? 0x33FFFFFF : 0x22000000);
        view.setBackground(primary
                ? Ui.ripple(palette.buttonBg, radius, ripple)
                : Ui.ripple(palette.buttonAltBg, radius, ripple));
        view.setTextColor(primary ? palette.buttonText : palette.buttonAltText);
        view.setTypeface(Ui.medium());
        view.setGravity(Gravity.CENTER);
    }

    // ----------------------------------------------------------- window chrome

    @SuppressWarnings("deprecation")
    private void configureWindow() {
        Window window = getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            modernBars(window);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            edgeToEdge(window);
        }
        applyBarIcons();
    }

    @TargetApi(29)
    private void modernBars(Window window) {
        window.setNavigationBarDividerColor(Color.TRANSPARENT);
        window.setStatusBarContrastEnforced(false);
        window.setNavigationBarContrastEnforced(false);
    }

    @TargetApi(30)
    private void edgeToEdge(Window window) {
        window.setDecorFitsSystemWindows(false);
    }

    @SuppressWarnings("deprecation")
    protected void applyBarIcons() {
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!store.isDark()) {
            if (Build.VERSION.SDK_INT >= 23) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private void applyInsets(final View root) {
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View view, WindowInsets insets) {
                if (Build.VERSION.SDK_INT >= 30) {
                    applyModernInsets(view, insets);
                } else {
                    applyLegacyInsets(view, insets);
                }
                return insets;
            }
        });
    }

    @TargetApi(30)
    private void applyModernInsets(View view, WindowInsets insets) {
        Insets bars = insets.getInsets(
                WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
    }

    @SuppressWarnings("deprecation")
    private void applyLegacyInsets(View view, WindowInsets insets) {
        view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
    }

    @Override
    protected void onDestroy() {
        if (sfx != null) {
            sfx.release();
        }
        super.onDestroy();
    }
}
