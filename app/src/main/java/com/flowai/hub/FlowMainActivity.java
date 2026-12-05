package com.flowai.hub;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Drop-in replacement for Flow's launcher activity.
 *
 * It keeps the original Flutter app untouched and adds a discreet text link at the
 * bottom of the screen, styled with Flow's own Google Sans font. There is no floating
 * "AI" bubble anymore: the link looks like a normal footer entry and opens the native
 * settings screen.
 */
public class FlowMainActivity extends com.google.android.apps.labs.whisk.MainActivity {

    public static final String ACTION_OPEN_SETTINGS = "com.flowai.hub.OPEN_SETTINGS";
    private static final String FOOTER_TAG = "flowai_settings_link";

    private boolean footerScheduled;

    @Override
    public void onPostResume() {
        super.onPostResume();
        try {
            handleShortcutIntent();
            scheduleFooter();
        } catch (Throwable ignored) {
        }
    }

    private void handleShortcutIntent() {
        Intent intent = getIntent();
        if (intent != null && ACTION_OPEN_SETTINGS.equals(intent.getAction())) {
            Intent clean = new Intent(intent);
            clean.setAction(null);
            setIntent(clean);
            openSettings();
        }
    }

    private void openSettings() {
        try {
            startActivity(new Intent(this, AiSettingsActivity.class));
        } catch (Throwable error) {
            Toast.makeText(this, "Impossibile aprire le impostazioni AI", Toast.LENGTH_SHORT).show();
        }
    }

    private void scheduleFooter() {
        if (footerScheduled) return;
        footerScheduled = true;
        final View decor = getWindow().getDecorView();
        decor.post(new Runnable() {
            @Override
            public void run() {
                footerScheduled = false;
                installFooter();
            }
        });
    }

    private void installFooter() {
        try {
            final FrameLayout decor = (FrameLayout) getWindow().getDecorView();
            if (decor.findViewWithTag(FOOTER_TAG) != null) return;

            TextView link = new TextView(this);
            link.setTag(FOOTER_TAG);
            link.setText("Impostazioni AI");
            link.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            link.setTextColor(0xB3FFFFFF);
            link.setGravity(Gravity.CENTER);
            link.setPadding(dp(16), dp(10), dp(16), dp(10));
            link.setContentDescription("Apri le impostazioni AI");
            try {
                link.setTypeface(Typeface.createFromAsset(getAssets(),
                        "whisk_prod.assets/GoogleSans-Regular.nohints.ttf"));
            } catch (Throwable ignored) {
                link.setTypeface(Typeface.SANS_SERIF);
            }

            TypedValue ripple = new TypedValue();
            if (getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true)) {
                link.setBackgroundResource(ripple.resourceId);
            }

            link.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openSettings();
                }
            });

            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT);
            params.gravity = Gravity.BOTTOM | Gravity.START;
            params.leftMargin = dp(20);
            params.bottomMargin = navigationBarHeight() + dp(10);
            decor.addView(link, params);
        } catch (Throwable ignored) {
        }
    }

    private int navigationBarHeight() {
        try {
            WindowInsets insets = getWindow().getDecorView().getRootWindowInsets();
            if (insets != null) {
                if (Build.VERSION.SDK_INT >= 30) {
                    return insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
                }
                return insets.getSystemWindowInsetBottom();
            }
        } catch (Throwable ignored) {
        }
        return dp(24);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
