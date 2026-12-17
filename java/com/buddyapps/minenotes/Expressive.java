package com.buddyapps.minenotes;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.view.animation.AnimationSet;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.ScaleAnimation;
import android.view.animation.TranslateAnimation;

import java.lang.reflect.Field;
import java.util.Map;

/**
 * Material You 3 Expressive helpers: dynamic system colors (API 31+),
 * HSL tonal palette derivation, expressive shapes, and entrance motion.
 */
public final class Expressive {

    private static final String PREFS_NAME = "notecraft";
    private static final String KEY_ACCENT_COLOR = "accent_color";

    private Expressive() {}

    /**
     * Reads API 31+ system_accent1_500 dynamic color if available, otherwise returns fallback.
     */
    public static int dynamicAccent(Context ctx, int fallback) {
        return readSystemColor(ctx, "system_accent1_500", fallback);
    }

    /**
     * Reads custom user accent color from SharedPreferences ("accent_color"), if configured.
     */
    public static int customAccent(Context ctx, int fallback) {
        if (ctx == null) {
            return fallback;
        }
        int found = readAccentFromPrefs(ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE));
        if (found != 0) {
            return found;
        }
        String defaultPrefs = ctx.getPackageName() + "_preferences";
        found = readAccentFromPrefs(ctx.getSharedPreferences(defaultPrefs, Context.MODE_PRIVATE));
        return found != 0 ? found : fallback;
    }

    private static int readAccentFromPrefs(SharedPreferences prefs) {
        if (prefs == null) {
            return 0;
        }
        try {
            Map<String, ?> all = prefs.getAll();
            Object raw = all != null ? all.get(KEY_ACCENT_COLOR) : null;
            if (raw instanceof Integer) {
                return (Integer) raw;
            }
            if (raw instanceof Long) {
                return ((Long) raw).intValue();
            }
            if (raw instanceof String) {
                String s = ((String) raw).trim();
                if (!s.isEmpty()) {
                    return Color.parseColor(s);
                }
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    /**
     * Safely reads an android.R.color.system_* resource on API 31+.
     */
    public static int readSystemColor(Context ctx, String colorName, int fallback) {
        if (ctx == null || colorName == null || Build.VERSION.SDK_INT < 31) {
            return fallback;
        }
        try {
            int resId = 0;
            try {
                Field f = android.R.color.class.getField(colorName);
                resId = f.getInt(null);
            } catch (Throwable ignored) {
            }
            if (resId == 0) {
                resId = ctx.getResources().getIdentifier(colorName, "color", "android");
            }
            if (resId != 0) {
                if (Build.VERSION.SDK_INT >= 23) return ctx.getColor(resId);
                return ctx.getResources().getColor(resId);
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    /**
     * Returns an accent tone in the Material 0..1000 scale (100=light, 500=mid, 900=dark).
     * Uses API 31+ system_accent1_<tone> when no custom accent override is active,
     * otherwise derives the tone via HSL conversion.
     */
    public static int accentWithTone(Context ctx, int tone) {
        int clamped = Math.max(0, Math.min(1000, tone));
        int custom = customAccent(ctx, 0);
        if (custom == 0 && Build.VERSION.SDK_INT >= 31 && isStandardSystemTone(clamped)) {
            int sys = readSystemColor(ctx, "system_accent1_" + clamped, 0);
            if (sys != 0) {
                return sys;
            }
        }
        int base = custom != 0 ? custom : dynamicAccent(ctx, Ui.PRIMARY);
        return toneColor(base, clamped);
    }

    private static boolean isStandardSystemTone(int tone) {
        return tone == 0 || tone == 10 || tone == 50
                || tone == 100 || tone == 200 || tone == 300 || tone == 400
                || tone == 500 || tone == 600 || tone == 700 || tone == 800
                || tone == 900 || tone == 1000;
    }

    /**
     * Derives a tonal variant of baseColor (tone 0=white, 100=light, 500=mid, 900=dark, 1000=black)
     * using RGB <-> HSL conversion.
     */
    public static int toneColor(int baseColor, int tone) {
        int clamped = Math.max(0, Math.min(1000, tone));
        if (clamped == 0) {
            return Color.WHITE;
        }
        if (clamped == 1000) {
            return Color.BLACK;
        }
        float[] hsl = rgbToHsl(baseColor);
        hsl[2] = 1.0f - (clamped / 1000.0f);
        // Slightly tame saturation at extreme light/dark ends for Material tonal harmony
        if (clamped <= 100 || clamped >= 900) {
            hsl[1] = Math.min(hsl[1], 0.65f);
        }
        return hslToRgb(hsl, Color.alpha(baseColor));
    }

    /**
     * Builds an expressive rounded shape drawable with optional 1dp-scaled stroke.
     */
    public static Drawable expressiveShape(
            int color, float cornerRadiusDp, float density, int strokeColor) {
        float d = density > 0f ? density : 1f;
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(color);
        gd.setCornerRadius(Math.max(0f, cornerRadiusDp) * d);
        if (strokeColor != 0) {
            gd.setStroke(Math.max(1, Math.round(d)), strokeColor);
        }
        return gd;
    }

    /**
     * Asymmetric corner overload for expressive organic containers.
     */
    public static Drawable expressiveShape(
            int color,
            float topLeftDp,
            float topRightDp,
            float bottomRightDp,
            float bottomLeftDp,
            float density,
            int strokeColor) {
        float d = density > 0f ? density : 1f;
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(color);
        gd.setCornerRadii(new float[] {
                Math.max(0f, topLeftDp) * d, Math.max(0f, topLeftDp) * d,
                Math.max(0f, topRightDp) * d, Math.max(0f, topRightDp) * d,
                Math.max(0f, bottomRightDp) * d, Math.max(0f, bottomRightDp) * d,
                Math.max(0f, bottomLeftDp) * d, Math.max(0f, bottomLeftDp) * d
        });
        if (strokeColor != 0) {
            gd.setStroke(Math.max(1, Math.round(d)), strokeColor);
        }
        return gd;
    }

    /**
     * Short, restrained Material entrance animation (fade + vertical slide, 180ms).
     */
    public static void animateIn(View v) {
        if (v == null) {
            return;
        }
        float density = v.getResources() != null
                ? v.getResources().getDisplayMetrics().density
                : 1f;
        AnimationSet set = new AnimationSet(true);
        AlphaAnimation alpha = new AlphaAnimation(0f, 1f);
        TranslateAnimation slide = new TranslateAnimation(
                Animation.RELATIVE_TO_SELF, 0f,
                Animation.RELATIVE_TO_SELF, 0f,
                Animation.ABSOLUTE, 10f * density,
                Animation.ABSOLUTE, 0f);
        set.addAnimation(alpha);
        set.addAnimation(slide);
        set.setDuration(180L);
        set.setInterpolator(new DecelerateInterpolator());
        v.startAnimation(set);
    }

    // --- Screen / element motion ---

    /** Her ekran için farklı, sakin bir giriş animasyonu. */
    public static void animateScreen(View v, int kind) {
        if (v == null) return;
        float d = v.getResources() != null ? v.getResources().getDisplayMetrics().density : 1f;
        AnimationSet set = new AnimationSet(true);
        AlphaAnimation alpha = new AlphaAnimation(0f, 1f);
        set.addAnimation(alpha);
        if (kind == 1) {            // Defterler — soldan kayarak
            set.addAnimation(new TranslateAnimation(Animation.RELATIVE_TO_SELF, -0.12f,
                    Animation.RELATIVE_TO_SELF, 0f, Animation.ABSOLUTE, 0, Animation.ABSOLUTE, 0));
        } else if (kind == 2) {     // Notlar — sağdan kayarak
            set.addAnimation(new TranslateAnimation(Animation.RELATIVE_TO_SELF, 0.12f,
                    Animation.RELATIVE_TO_SELF, 0f, Animation.ABSOLUTE, 0, Animation.ABSOLUTE, 0));
        } else if (kind == 3) {     // Not düzenleyici — aşağıdan yükselerek
            set.addAnimation(new TranslateAnimation(Animation.ABSOLUTE, 0, Animation.ABSOLUTE, 0,
                    Animation.RELATIVE_TO_SELF, 0.10f, Animation.RELATIVE_TO_SELF, 0f));
        } else if (kind == 4) {     // Ayarlar — hafif büyüyerek
            ScaleAnimation sc = new ScaleAnimation(0.94f, 1f, 0.94f, 1f,
                    Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0.5f);
            set.addAnimation(sc);
        } else {                    // Varsayılan — yumuşak kayma
            set.addAnimation(new TranslateAnimation(Animation.ABSOLUTE, 0, Animation.ABSOLUTE, 0,
                    Animation.ABSOLUTE, 12f * d, Animation.ABSOLUTE, 0));
        }
        set.setDuration(300L);
        set.setInterpolator(new DecelerateInterpolator(1.6f));
        v.startAnimation(set);
    }

    /** Liste öğeleri için kademeli giriş (startOffset geciktirmeli). */
    public static void animateListItem(View v, int index) {
        if (v == null) return;
        float d = v.getResources() != null ? v.getResources().getDisplayMetrics().density : 1f;
        AnimationSet set = new AnimationSet(true);
        AlphaAnimation a = new AlphaAnimation(0f, 1f);
        TranslateAnimation t = new TranslateAnimation(Animation.ABSOLUTE, 0, Animation.ABSOLUTE, 0,
                Animation.ABSOLUTE, 14f * d, Animation.ABSOLUTE, 0);
        set.addAnimation(a); set.addAnimation(t);
        set.setDuration(260L);
        set.setStartOffset(Math.min(index, 12) * 34L);
        set.setInterpolator(new DecelerateInterpolator(1.8f));
        v.startAnimation(set);
    }

    /** Buton dokunuşuna kısa, yaylı bir geri bildirim. */
    public static void tapBounce(final View v) {
        if (v == null) return;
        ScaleAnimation sc = new ScaleAnimation(1f, 0.90f, 1f, 0.90f,
                Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0.5f);
        sc.setDuration(90L);
        sc.setInterpolator(new DecelerateInterpolator());
        v.startAnimation(sc);
        v.post(new Runnable() {
            public void run() {
                ScaleAnimation back = new ScaleAnimation(0.90f, 1f, 0.90f, 1f,
                        Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0.5f);
                back.setDuration(260L);
                back.setInterpolator(new OvershootInterpolator(1.4f));
                v.startAnimation(back);
            }
        });
    }

    // --- Color math helpers ---

    public static int mixColors(int c1, int c2, float ratio) {
        float r = Math.max(0f, Math.min(1f, ratio));
        float inv = 1f - r;
        int a = Math.round(Color.alpha(c1) * inv + Color.alpha(c2) * r);
        int red = Math.round(Color.red(c1) * inv + Color.red(c2) * r);
        int green = Math.round(Color.green(c1) * inv + Color.green(c2) * r);
        int blue = Math.round(Color.blue(c1) * inv + Color.blue(c2) * r);
        return Color.argb(a, red, green, blue);
    }

    public static int withAlpha(int color, int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        return (color & 0x00FFFFFF) | (a << 24);
    }

    public static double relativeLuminance(int color) {
        double r = linearize(Color.red(color) / 255.0);
        double g = linearize(Color.green(color) / 255.0);
        double b = linearize(Color.blue(color) / 255.0);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double linearize(double c) {
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    /**
     * Picks a high-contrast foreground color (white or dark ink) for bgColor.
     */
    public static int contrastOn(int bgColor) {
        return relativeLuminance(bgColor) > 0.36 ? 0xFF1C1B1F : 0xFFFFFFFF;
    }

    private static float[] rgbToHsl(int color) {
        float r = Color.red(color) / 255f;
        float g = Color.green(color) / 255f;
        float b = Color.blue(color) / 255f;

        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float d = max - min;

        float h = 0f;
        float s = 0f;
        float l = (max + min) * 0.5f;

        if (d > 1e-5f) {
            s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
            if (max == r) {
                h = ((g - b) / d) + (g < b ? 6f : 0f);
            } else if (max == g) {
                h = ((b - r) / d) + 2f;
            } else {
                h = ((r - g) / d) + 4f;
            }
            h /= 6f;
        }
        return new float[] { h, Math.max(0f, Math.min(1f, s)), Math.max(0f, Math.min(1f, l)) };
    }

    private static int hslToRgb(float[] hsl, int alpha) {
        float h = hsl[0];
        float s = Math.max(0f, Math.min(1f, hsl[1]));
        float l = Math.max(0f, Math.min(1f, hsl[2]));

        float r, g, b;
        if (s < 1e-5f) {
            r = g = b = l;
        } else {
            float q = l < 0.5f ? l * (1f + s) : l + s - l * s;
            float p = 2f * l - q;
            r = hueToRgb(p, q, h + 1f / 3f);
            g = hueToRgb(p, q, h);
            b = hueToRgb(p, q, h - 1f / 3f);
        }
        return Color.argb(
                Math.max(0, Math.min(255, alpha)),
                clampByte(Math.round(r * 255f)),
                clampByte(Math.round(g * 255f)),
                clampByte(Math.round(b * 255f)));
    }

    private static float hueToRgb(float p, float q, float t) {
        float v = t;
        if (v < 0f) v += 1f;
        if (v > 1f) v -= 1f;
        if (v < 1f / 6f) return p + (q - p) * 6f * v;
        if (v < 0.5f) return q;
        if (v < 2f / 3f) return p + (q - p) * (2f / 3f - v) * 6f;
        return p;
    }

    private static int clampByte(int v) {
        return Math.max(0, Math.min(255, v));
    }
}
