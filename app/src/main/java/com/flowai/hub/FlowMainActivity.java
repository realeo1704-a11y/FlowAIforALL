package com.flowai.hub;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Drop-in replacement for Flow's launcher activity.
 * It keeps 100% of the original Flutter app and only overlays a small draggable "AI" chip
 * that opens the native "Aggiungi la tua AI" screen.
 */
public class FlowMainActivity extends com.google.android.apps.labs.whisk.MainActivity {

    public static final String ACTION_OPEN_SETTINGS = "com.flowai.hub.OPEN_SETTINGS";
    private static final String CHIP_TAG = "flowai_chip";

    private boolean chipScheduled;
    private int lastWidth;
    private int lastHeight;

    @Override
    public void onPostResume() {
        super.onPostResume();
        try {
            handleShortcutIntent();
            scheduleChip();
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
            Toast.makeText(this, "Impossibile aprire Aggiungi la tua AI", Toast.LENGTH_SHORT).show();
        }
    }

    private void scheduleChip() {
        if (chipScheduled) return;
        chipScheduled = true;
        final View decor = getWindow().getDecorView();
        decor.post(new Runnable() {
            @Override
            public void run() {
                chipScheduled = false;
                installChip();
            }
        });
    }

    private void installChip() {
        try {
            final FrameLayout decor = (FrameLayout) getWindow().getDecorView();
            final AiStore store = new AiStore(this);
            View existing = decor.findViewWithTag(CHIP_TAG);

            if (store.chipHidden()) {
                if (existing != null) decor.removeView(existing);
                return;
            }

            int width = decor.getWidth();
            int height = decor.getHeight();
            if (width <= 0 || height <= 0) {
                decor.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        installChip();
                    }
                }, 300);
                return;
            }

            if (existing != null) {
                // Keep the chip on screen after a rotation.
                clampChip(decor, existing, width, height);
                return;
            }

            final TextView chip = new TextView(this);
            chip.setTag(CHIP_TAG);
            chip.setText("AI");
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            chip.setTextColor(Color.WHITE);
            chip.setTypeface(Typeface.DEFAULT_BOLD);
            chip.setGravity(Gravity.CENTER);
            chip.setAlpha(0.94f);
            chip.setContentDescription("Aggiungi la tua AI");
            GradientDrawable background = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{0xFF8B5CF6, 0xFF6366F1});
            background.setShape(GradientDrawable.OVAL);
            background.setStroke(dp(1), 0x66FFFFFF);
            chip.setBackground(background);
            chip.setElevation(dp(10));

            final int size = dp(46);
            final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(size, size);
            params.gravity = Gravity.TOP | Gravity.START;
            int x = store.chipX();
            int y = store.chipY();
            if (x < 0 || y < 0) {
                x = width - size - dp(12);
                y = (int) (height * 0.60f);
            }
            params.leftMargin = clamp(x, dp(4), width - size - dp(4));
            params.topMargin = clamp(y, dp(4), height - size - dp(4));
            decor.addView(chip, params);

            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openSettings();
                }
            });

            chip.setOnTouchListener(new View.OnTouchListener() {
                private float downRawX;
                private float downRawY;
                private int startX;
                private int startY;
                private boolean moved;

                @Override
                public boolean onTouch(View view, MotionEvent event) {
                    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) view.getLayoutParams();
                    switch (event.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            downRawX = event.getRawX();
                            downRawY = event.getRawY();
                            startX = lp.leftMargin;
                            startY = lp.topMargin;
                            moved = false;
                            view.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80).start();
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            float dx = event.getRawX() - downRawX;
                            float dy = event.getRawY() - downRawY;
                            if (!moved && (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6))) moved = true;
                            if (moved) {
                                lp.leftMargin = clamp(startX + (int) dx, dp(2), decor.getWidth() - view.getWidth() - dp(2));
                                lp.topMargin = clamp(startY + (int) dy, dp(2), decor.getHeight() - view.getHeight() - dp(2));
                                view.setLayoutParams(lp);
                            }
                            return true;
                        case MotionEvent.ACTION_UP:
                        case MotionEvent.ACTION_CANCEL:
                            view.animate().scaleX(1f).scaleY(1f).setDuration(80).start();
                            if (moved) {
                                new AiStore(FlowMainActivity.this)
                                        .setChipPosition(lp.leftMargin, lp.topMargin);
                            } else {
                                view.performClick();
                            }
                            return true;
                        default:
                            return false;
                    }
                }
            });

            lastWidth = width;
            lastHeight = height;
        } catch (Throwable ignored) {
        }
    }

    private void clampChip(FrameLayout decor, View chip, int width, int height) {
        if (width == lastWidth && height == lastHeight) return;
        lastWidth = width;
        lastHeight = height;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) chip.getLayoutParams();
        lp.leftMargin = clamp(lp.leftMargin, dp(2), width - chip.getWidth() - dp(2));
        lp.topMargin = clamp(lp.topMargin, dp(2), height - chip.getHeight() - dp(2));
        chip.setLayoutParams(lp);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static int clamp(int value, int min, int max) {
        if (max < min) return min;
        return Math.max(min, Math.min(max, value));
    }
}
