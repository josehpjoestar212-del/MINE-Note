package com.buddyapps.minenotes;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.view.ContextThemeWrapper;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

/**
 * Framework-only Material 3 Expressive UI factory and theme helper for MINE Note.
 */
public final class Ui {

    // Light palette constants
    public static final int PRIMARY = 0xFF6750A4;
    public static final int ON_PRIMARY = 0xFFFFFFFF;
    public static final int PRIMARY_CONTAINER = 0xFFEADDFF;
    public static final int ON_PRIMARY_CONTAINER = 0xFF21005D;
    public static final int SECONDARY = 0xFF625B71;
    public static final int ON_SECONDARY = 0xFFFFFFFF;
    public static final int SECONDARY_CONTAINER = 0xFFE8DEF8;
    public static final int ON_SECONDARY_CONTAINER = 0xFF1D192B;
    public static final int TERTIARY = 0xFF7D5260;
    public static final int ON_TERTIARY = 0xFFFFFFFF;
    public static final int TERTIARY_CONTAINER = 0xFFFFD8E4;
    public static final int ON_TERTIARY_CONTAINER = 0xFF31111D;
    public static final int SURFACE = 0xFFFFFBFE;
    public static final int SURFACE_VARIANT = 0xFFE7E0EC;
    public static final int SURFACE_CONTAINER = 0xFFF3EDF7;
    public static final int SURFACE_CONTAINER_HIGH = 0xFFECE6F0;
    public static final int CARD_LIGHT = 0xFFFFFFFF;
    public static final int ON_SURFACE = 0xFF1C1B1F;
    public static final int ON_SURFACE_VARIANT = 0xFF49454F;
    public static final int OUTLINE = 0xFF79747E;
    public static final int OUTLINE_VARIANT = 0xFFCAC4D0;
    public static final int ERROR = 0xFFB3261E;
    public static final int ON_ERROR = 0xFFFFFFFF;

    // Dark palette constants
    public static final int DARK_PRIMARY = 0xFFD0BCFF;
    public static final int DARK_ON_PRIMARY = 0xFF381E72;
    public static final int DARK_PRIMARY_CONTAINER = 0xFF4F378B;
    public static final int DARK_ON_PRIMARY_CONTAINER = 0xFFEADDFF;
    public static final int DARK_SECONDARY = 0xFFCCC2DC;
    public static final int DARK_ON_SECONDARY = 0xFF332D41;
    public static final int DARK_SECONDARY_CONTAINER = 0xFF4A4458;
    public static final int DARK_ON_SECONDARY_CONTAINER = 0xFFE8DEF8;
    public static final int DARK_TERTIARY = 0xFFEFB8C8;
    public static final int DARK_ON_TERTIARY = 0xFF492532;
    public static final int DARK_TERTIARY_CONTAINER = 0xFF633B48;
    public static final int DARK_ON_TERTIARY_CONTAINER = 0xFFFFD8E4;
    public static final int DARK_SURFACE = 0xFF1C1B1F;
    public static final int DARK_SURFACE_VARIANT = 0xFF49454F;
    public static final int DARK_SURFACE_CONTAINER = 0xFF2B2930;
    public static final int DARK_SURFACE_CONTAINER_HIGH = 0xFF36343B;
    public static final int CARD_DARK = 0xFF25232A;
    public static final int DARK_ON_SURFACE = 0xFFE6E1E5;
    public static final int DARK_ON_SURFACE_VARIANT = 0xFFCAC4D0;
    public static final int DARK_OUTLINE = 0xFF938F99;
    public static final int DARK_OUTLINE_VARIANT = 0xFF49454F;
    public static final int DARK_ERROR = 0xFFF2B8B5;
    public static final int DARK_ON_ERROR = 0xFF601410;

    private static volatile Boolean sDarkOverride = null;

    private Ui() {}

    public static final class Palette {
        public final boolean dark;
        public final int primary;
        public final int onPrimary;
        public final int primaryContainer;
        public final int onPrimaryContainer;
        public final int secondary;
        public final int onSecondary;
        public final int secondaryContainer;
        public final int onSecondaryContainer;
        public final int tertiary;
        public final int onTertiary;
        public final int tertiaryContainer;
        public final int onTertiaryContainer;
        public final int surface;
        public final int surfaceVariant;
        public final int surfaceContainer;
        public final int surfaceContainerHigh;
        public final int card;
        public final int onSurface;
        public final int onSurfaceVariant;
        public final int outline;
        public final int outlineVariant;
        public final int error;
        public final int onError;
        public final int ripple;

        private Palette(boolean dark) {
            this.dark = dark;
            if (dark) {
                primary = DARK_PRIMARY;
                onPrimary = DARK_ON_PRIMARY;
                primaryContainer = DARK_PRIMARY_CONTAINER;
                onPrimaryContainer = DARK_ON_PRIMARY_CONTAINER;
                secondary = DARK_SECONDARY;
                onSecondary = DARK_ON_SECONDARY;
                secondaryContainer = DARK_SECONDARY_CONTAINER;
                onSecondaryContainer = DARK_ON_SECONDARY_CONTAINER;
                tertiary = DARK_TERTIARY;
                onTertiary = DARK_ON_TERTIARY;
                tertiaryContainer = DARK_TERTIARY_CONTAINER;
                onTertiaryContainer = DARK_ON_TERTIARY_CONTAINER;
                surface = DARK_SURFACE;
                surfaceVariant = DARK_SURFACE_VARIANT;
                surfaceContainer = DARK_SURFACE_CONTAINER;
                surfaceContainerHigh = DARK_SURFACE_CONTAINER_HIGH;
                card = CARD_DARK;
                onSurface = DARK_ON_SURFACE;
                onSurfaceVariant = DARK_ON_SURFACE_VARIANT;
                outline = DARK_OUTLINE;
                outlineVariant = DARK_OUTLINE_VARIANT;
                error = DARK_ERROR;
                onError = DARK_ON_ERROR;
                ripple = 0x33D0BCFF;
            } else {
                primary = PRIMARY;
                onPrimary = ON_PRIMARY;
                primaryContainer = PRIMARY_CONTAINER;
                onPrimaryContainer = ON_PRIMARY_CONTAINER;
                secondary = SECONDARY;
                onSecondary = ON_SECONDARY;
                secondaryContainer = SECONDARY_CONTAINER;
                onSecondaryContainer = ON_SECONDARY_CONTAINER;
                tertiary = TERTIARY;
                onTertiary = ON_TERTIARY;
                tertiaryContainer = TERTIARY_CONTAINER;
                onTertiaryContainer = ON_TERTIARY_CONTAINER;
                surface = SURFACE;
                surfaceVariant = SURFACE_VARIANT;
                surfaceContainer = SURFACE_CONTAINER;
                surfaceContainerHigh = SURFACE_CONTAINER_HIGH;
                card = CARD_LIGHT;
                onSurface = ON_SURFACE;
                onSurfaceVariant = ON_SURFACE_VARIANT;
                outline = OUTLINE;
                outlineVariant = OUTLINE_VARIANT;
                error = ERROR;
                onError = ON_ERROR;
                ripple = 0x266750A4;
            }
        }

        private Palette(
                boolean dark,
                int primary, int onPrimary, int primaryContainer, int onPrimaryContainer,
                int secondary, int onSecondary, int secondaryContainer, int onSecondaryContainer,
                int tertiary, int onTertiary, int tertiaryContainer, int onTertiaryContainer,
                int surface, int surfaceVariant, int surfaceContainer, int surfaceContainerHigh,
                int card, int onSurface, int onSurfaceVariant,
                int outline, int outlineVariant, int error, int onError, int ripple) {
            this.dark = dark;
            this.primary = primary;
            this.onPrimary = onPrimary;
            this.primaryContainer = primaryContainer;
            this.onPrimaryContainer = onPrimaryContainer;
            this.secondary = secondary;
            this.onSecondary = onSecondary;
            this.secondaryContainer = secondaryContainer;
            this.onSecondaryContainer = onSecondaryContainer;
            this.tertiary = tertiary;
            this.onTertiary = onTertiary;
            this.tertiaryContainer = tertiaryContainer;
            this.onTertiaryContainer = onTertiaryContainer;
            this.surface = surface;
            this.surfaceVariant = surfaceVariant;
            this.surfaceContainer = surfaceContainer;
            this.surfaceContainerHigh = surfaceContainerHigh;
            this.card = card;
            this.onSurface = onSurface;
            this.onSurfaceVariant = onSurfaceVariant;
            this.outline = outline;
            this.outlineVariant = outlineVariant;
            this.error = error;
            this.onError = onError;
            this.ripple = ripple;
        }
    }

    private static final Palette LIGHT_PALETTE = new Palette(false);
    private static final Palette DARK_PALETTE = new Palette(true);

    public static Palette palette(boolean dark) {
        return dark ? DARK_PALETTE : LIGHT_PALETTE;
    }

    public static Palette palette(Context ctx) {
        return palette(ctx, isDark(ctx));
    }

    /**
     * Resolves an expressive Material 3 palette for Context, honoring SharedPreferences "accent_color"
     * and Android 12+ (API 31+) dynamic system colors with graceful fallback.
     */
    public static Palette palette(Context ctx, boolean dark) {
        if (ctx == null) {
            return palette(dark);
        }

        int custom = Expressive.customAccent(ctx, 0);
        if (custom != 0) {
            return buildFromAccent(custom, dark);
        }

        int dynAccent = Expressive.dynamicAccent(ctx, 0);
        if (dynAccent != 0 && Build.VERSION.SDK_INT >= 31) {
            return buildSystemDynamicPalette(ctx, dynAccent, dark);
        }

        return palette(dark);
    }

    private static Palette buildFromAccent(int accent, boolean dark) {
        if (dark) {
            int p = Expressive.toneColor(accent, 200);
            int onP = Expressive.contrastOn(p);
            int pCont = Expressive.toneColor(accent, 700);
            int onPCont = Expressive.toneColor(accent, 100);
            int sec = Expressive.mixColors(p, DARK_SECONDARY, 0.55f);
            int secCont = Expressive.mixColors(DARK_SECONDARY_CONTAINER, accent, 0.22f);
            int tert = Expressive.mixColors(p, DARK_TERTIARY, 0.45f);
            int tertCont = Expressive.mixColors(DARK_TERTIARY_CONTAINER, accent, 0.20f);
            int surf = Expressive.mixColors(DARK_SURFACE, accent, 0.03f);
            int surfVar = Expressive.mixColors(DARK_SURFACE_VARIANT, accent, 0.10f);
            int surfCont = Expressive.mixColors(DARK_SURFACE_CONTAINER, accent, 0.08f);
            int surfContHigh = Expressive.mixColors(DARK_SURFACE_CONTAINER_HIGH, accent, 0.10f);
            int cardBg = Expressive.mixColors(CARD_DARK, accent, 0.06f);
            int outVar = Expressive.mixColors(DARK_OUTLINE_VARIANT, accent, 0.12f);
            return new Palette(
                    true, p, onP, pCont, onPCont,
                    sec, Expressive.contrastOn(sec), secCont, DARK_ON_SECONDARY_CONTAINER,
                    tert, Expressive.contrastOn(tert), tertCont, DARK_ON_TERTIARY_CONTAINER,
                    surf, surfVar, surfCont, surfContHigh, cardBg,
                    DARK_ON_SURFACE, DARK_ON_SURFACE_VARIANT,
                    DARK_OUTLINE, outVar, DARK_ERROR, DARK_ON_ERROR,
                    Expressive.withAlpha(p, 0x38));
        } else {
            int p = accent;
            int onP = Expressive.contrastOn(p);
            int pCont = Expressive.toneColor(accent, 100);
            int onPCont = Expressive.toneColor(accent, 900);
            int sec = Expressive.mixColors(accent, SECONDARY, 0.55f);
            int secCont = Expressive.mixColors(SECONDARY_CONTAINER, accent, 0.18f);
            int tert = Expressive.mixColors(accent, TERTIARY, 0.45f);
            int tertCont = Expressive.mixColors(TERTIARY_CONTAINER, accent, 0.18f);
            int surf = Expressive.mixColors(SURFACE, accent, 0.02f);
            int surfVar = Expressive.mixColors(SURFACE_VARIANT, accent, 0.10f);
            int surfCont = Expressive.mixColors(SURFACE_CONTAINER, accent, 0.07f);
            int surfContHigh = Expressive.mixColors(SURFACE_CONTAINER_HIGH, accent, 0.09f);
            int outVar = Expressive.mixColors(OUTLINE_VARIANT, accent, 0.14f);
            return new Palette(
                    false, p, onP, pCont, onPCont,
                    sec, Expressive.contrastOn(sec), secCont, ON_SECONDARY_CONTAINER,
                    tert, Expressive.contrastOn(tert), tertCont, ON_TERTIARY_CONTAINER,
                    surf, surfVar, surfCont, surfContHigh, CARD_LIGHT,
                    ON_SURFACE, ON_SURFACE_VARIANT,
                    OUTLINE, outVar, ERROR, ON_ERROR,
                    Expressive.withAlpha(p, 0x28));
        }
    }

    private static Palette buildSystemDynamicPalette(Context ctx, int fallbackAccent, boolean dark) {
        if (dark) {
            int p = Expressive.readSystemColor(ctx, "system_accent1_200", DARK_PRIMARY);
            int onP = Expressive.readSystemColor(ctx, "system_accent1_800", Expressive.contrastOn(p));
            int pCont = Expressive.readSystemColor(ctx, "system_accent1_700", DARK_PRIMARY_CONTAINER);
            int onPCont = Expressive.readSystemColor(ctx, "system_accent1_100", DARK_ON_PRIMARY_CONTAINER);
            int sec = Expressive.readSystemColor(ctx, "system_accent2_200", DARK_SECONDARY);
            int onSec = Expressive.readSystemColor(ctx, "system_accent2_800", DARK_ON_SECONDARY);
            int secCont = Expressive.readSystemColor(ctx, "system_accent2_700", DARK_SECONDARY_CONTAINER);
            int onSecCont = Expressive.readSystemColor(ctx, "system_accent2_100", DARK_ON_SECONDARY_CONTAINER);
            int tert = Expressive.readSystemColor(ctx, "system_accent3_200", DARK_TERTIARY);
            int onTert = Expressive.readSystemColor(ctx, "system_accent3_800", DARK_ON_TERTIARY);
            int tertCont = Expressive.readSystemColor(ctx, "system_accent3_700", DARK_TERTIARY_CONTAINER);
            int onTertCont = Expressive.readSystemColor(ctx, "system_accent3_100", DARK_ON_TERTIARY_CONTAINER);
            int surf = Expressive.readSystemColor(ctx, "system_neutral1_900", DARK_SURFACE);
            int surfVar = Expressive.readSystemColor(ctx, "system_neutral2_700", DARK_SURFACE_VARIANT);
            int surfCont = Expressive.mixColors(surf, p, 0.08f);
            int surfContHigh = Expressive.mixColors(surf, p, 0.13f);
            int cardBg = Expressive.mixColors(surf, p, 0.06f);
            int onSurf = Expressive.readSystemColor(ctx, "system_neutral1_100", DARK_ON_SURFACE);
            int onSurfVar = Expressive.readSystemColor(ctx, "system_neutral2_200", DARK_ON_SURFACE_VARIANT);
            int out = Expressive.readSystemColor(ctx, "system_neutral2_400", DARK_OUTLINE);
            int outVar = Expressive.readSystemColor(ctx, "system_neutral2_700", DARK_OUTLINE_VARIANT);
            return new Palette(
                    true, p, onP, pCont, onPCont,
                    sec, onSec, secCont, onSecCont,
                    tert, onTert, tertCont, onTertCont,
                    surf, surfVar, surfCont, surfContHigh, cardBg,
                    onSurf, onSurfVar, out, outVar, DARK_ERROR, DARK_ON_ERROR,
                    Expressive.withAlpha(p, 0x38));
        } else {
            int p = Expressive.readSystemColor(ctx, "system_accent1_600", fallbackAccent);
            int onP = Expressive.contrastOn(p);
            int pCont = Expressive.readSystemColor(ctx, "system_accent1_100", PRIMARY_CONTAINER);
            int onPCont = Expressive.readSystemColor(ctx, "system_accent1_900", ON_PRIMARY_CONTAINER);
            int sec = Expressive.readSystemColor(ctx, "system_accent2_600", SECONDARY);
            int onSec = Expressive.contrastOn(sec);
            int secCont = Expressive.readSystemColor(ctx, "system_accent2_100", SECONDARY_CONTAINER);
            int onSecCont = Expressive.readSystemColor(ctx, "system_accent2_900", ON_SECONDARY_CONTAINER);
            int tert = Expressive.readSystemColor(ctx, "system_accent3_600", TERTIARY);
            int onTert = Expressive.contrastOn(tert);
            int tertCont = Expressive.readSystemColor(ctx, "system_accent3_100", TERTIARY_CONTAINER);
            int onTertCont = Expressive.readSystemColor(ctx, "system_accent3_900", ON_TERTIARY_CONTAINER);
            int surf = Expressive.readSystemColor(ctx, "system_neutral1_10", SURFACE);
            int surfVar = Expressive.readSystemColor(ctx, "system_neutral2_100", SURFACE_VARIANT);
            int surfCont = Expressive.readSystemColor(ctx, "system_neutral1_50", SURFACE_CONTAINER);
            int surfContHigh = Expressive.mixColors(surfCont, p, 0.08f);
            int cardBg = Expressive.readSystemColor(ctx, "system_neutral1_0", CARD_LIGHT);
            int onSurf = Expressive.readSystemColor(ctx, "system_neutral1_900", ON_SURFACE);
            int onSurfVar = Expressive.readSystemColor(ctx, "system_neutral2_700", ON_SURFACE_VARIANT);
            int out = Expressive.readSystemColor(ctx, "system_neutral2_500", OUTLINE);
            int outVar = Expressive.readSystemColor(ctx, "system_neutral2_200", OUTLINE_VARIANT);
            return new Palette(
                    false, p, onP, pCont, onPCont,
                    sec, onSec, secCont, onSecCont,
                    tert, onTert, tertCont, onTertCont,
                    surf, surfVar, surfCont, surfContHigh, cardBg,
                    onSurf, onSurfVar, out, outVar, ERROR, ON_ERROR,
                    Expressive.withAlpha(p, 0x28));
        }
    }

    public static boolean isDark(Context ctx) {
        if (sDarkOverride != null) {
            return sDarkOverride;
        }
        if (ctx == null) {
            return false;
        }
        int mode = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    /** Sistemin açık/koyu tercihini, uygulama içi geçici geçersiz kılmadan okur. */
    public static boolean isSystemDark(Context ctx) {
        if (ctx == null) {
            return false;
        }
        int mode = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    public static void setDarkMode(boolean dark) {
        sDarkOverride = dark;
    }

    public static void clearDarkModeOverride() {
        sDarkOverride = null;
    }

    /**
     * Applies expressive light/dark theme colors (including dynamic/custom accent tonal surfaces)
     * to Activity window bars and rootView background.
     */
    @SuppressWarnings("deprecation")
    public static void applyTheme(Activity activity, View rootView, boolean dark) {
        sDarkOverride = dark;
        Palette p = palette(activity, dark);
        if (rootView != null) {
            rootView.setBackgroundColor(p.surface);
            rootView.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public android.view.WindowInsets onApplyWindowInsets(View v, android.view.WindowInsets insets) {
                    if (Build.VERSION.SDK_INT >= 30) {
                        android.graphics.Insets sys = insets.getInsets(
                                android.view.WindowInsets.Type.systemBars()
                                        | android.view.WindowInsets.Type.ime());
                        v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
                    } else {
                        v.setPadding(insets.getSystemWindowInsetLeft(),
                                insets.getSystemWindowInsetTop(),
                                insets.getSystemWindowInsetRight(),
                                insets.getSystemWindowInsetBottom());
                    }
                    return insets;
                }
            });
            rootView.requestApplyInsets();
        }
        if (activity == null) {
            return;
        }
        Window window = activity.getWindow();
        if (window == null) {
            return;
        }
        window.setBackgroundDrawable(new ColorDrawable(p.surface));
        window.setStatusBarColor(p.surface);
        window.setNavigationBarColor(p.surfaceContainer);

        View decor = window.getDecorView();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController ctrl = decor.getWindowInsetsController();
            if (ctrl != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                ctrl.setSystemBarsAppearance(dark ? 0 : mask, mask);
            }
        } else {
            int flags = decor.getSystemUiVisibility();
            int lightFlags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                    | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            if (dark) {
                flags &= ~lightFlags;
            } else {
                flags |= lightFlags;
            }
            decor.setSystemUiVisibility(flags);
        }
    }

    /**
     * Dialogs use the same light/dark base theme and tonal palette as the activity.
     * The builder styles both create()-then-show() and direct show() call sites.
     */
    public static AlertDialog.Builder dialogBuilder(Context context) {
        boolean dark = isDark(context);
        Context themed = new ContextThemeWrapper(context,
                dark ? android.R.style.Theme_DeviceDefault_NoActionBar
                        : android.R.style.Theme_DeviceDefault_Light_NoActionBar);
        return new ThemedAlertDialogBuilder(themed, dark);
    }

    private static final class ThemedAlertDialogBuilder extends AlertDialog.Builder {
        private final boolean dark;

        ThemedAlertDialogBuilder(Context context, boolean dark) {
            super(context);
            this.dark = dark;
        }

        @Override
        public AlertDialog create() {
            AlertDialog dialog = super.create();
            styleDialog(dialog, dark);
            return dialog;
        }

        @Override
        public AlertDialog show() {
            AlertDialog dialog = super.show();
            styleDialog(dialog, dark);
            return dialog;
        }
    }

    private static void styleDialog(AlertDialog dialog, boolean dark) {
        if (dialog == null) {
            return;
        }
        Context context = dialog.getContext();
        Palette p = palette(context, dark);
        Window window = dialog.getWindow();
        if (window != null) {
            styleDialogText(dialog.findViewById(android.R.id.title), p.onSurface);
            styleDialogText(dialog.findViewById(android.R.id.message), p.onSurfaceVariant);
            styleDialogButtons(dialog, p);
            styleDialogList(dialog, p);
            View decor = window.getDecorView();
            if (decor != null) {
                styleDialogEditTexts(decor, p);
            }
        }
    }

    private static void styleDialogText(View view, int color) {
        if (view instanceof TextView) {
            ((TextView) view).setTextColor(color);
        }
    }

    private static void styleDialogButtons(AlertDialog dialog, Palette p) {
        Context context = dialog.getContext();
        int[] ids = {android.R.id.button1, android.R.id.button2, android.R.id.button3};
        for (int i = 0; i < ids.length; i++) {
            View view = dialog.findViewById(ids[i]);
            if (!(view instanceof Button)) {
                continue;
            }
            Button button = (Button) view;
            boolean filled = i == 0;
            button.setAllCaps(false);
            button.setTextColor(filled ? p.onPrimary : p.primary);
            button.setBackground(rippleDrawable(context,
                    filled ? p.primary : Color.TRANSPARENT, p.ripple, 24, Color.TRANSPARENT, 0));
            button.setMinHeight(dp(context, 48));
            button.setMinimumHeight(dp(context, 48));
            button.setStateListAnimator(null);
        }
    }

    private static void styleDialogList(final AlertDialog dialog, final Palette p) {
        final ListView list = dialog.getListView();
        if (list == null) {
            return;
        }
        list.setDivider(new ColorDrawable(p.outlineVariant));
        list.setDividerHeight(Math.max(1, dp(list.getContext(), 1)));
        list.post(new Runnable() {
            @Override
            public void run() {
                for (int i = 0; i < list.getChildCount(); i++) {
                    styleTextTree(list.getChildAt(i), p.onSurface);
                }
            }
        });
    }

    private static void styleTextTree(View view, int color) {
        if (view instanceof TextView && !(view instanceof Button) && !(view instanceof EditText)) {
            ((TextView) view).setTextColor(color);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                styleTextTree(group.getChildAt(i), color);
            }
        }
    }

    private static void styleDialogEditTexts(View view, Palette p) {
        if (view instanceof EditText) {
            EditText input = (EditText) view;
            input.setTextColor(p.onSurface);
            input.setHintTextColor(p.onSurfaceVariant);
            input.setBackground(roundedDrawable(view.getContext(), p.surfaceContainer, 18, p.outlineVariant, 1));
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                styleDialogEditTexts(group.getChildAt(i), p);
            }
        }
    }

    // --- Dimensions & layout params ---

    public static int dp(Context ctx, int n) {
        if (ctx == null) {
            return n;
        }
        float density = ctx.getResources().getDisplayMetrics().density;
        return Math.round(n * density);
    }

    public static float dpf(Context ctx, float n) {
        if (ctx == null) {
            return n;
        }
        return n * ctx.getResources().getDisplayMetrics().density;
    }

    public static LinearLayout.LayoutParams lp(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    public static LinearLayout.LayoutParams lp(int width, int height, float weight) {
        return new LinearLayout.LayoutParams(width, height, weight);
    }

    public static void setPaddingDp(View view, int allDp) {
        int p = dp(view.getContext(), allDp);
        view.setPadding(p, p, p, p);
    }

    public static void setPaddingDp(View view, int leftDp, int topDp, int rightDp, int bottomDp) {
        Context c = view.getContext();
        view.setPadding(dp(c, leftDp), dp(c, topDp), dp(c, rightDp), dp(c, bottomDp));
    }

    public static void setMarginsDp(View view, int leftDp, int topDp, int rightDp, int bottomDp) {
        ViewGroup.LayoutParams raw = view.getLayoutParams();
        if (raw instanceof ViewGroup.MarginLayoutParams) {
            Context c = view.getContext();
            ((ViewGroup.MarginLayoutParams) raw).setMargins(
                    dp(c, leftDp), dp(c, topDp), dp(c, rightDp), dp(c, bottomDp));
            view.setLayoutParams(raw);
        }
    }

    // --- Drawable & background helpers ---

    public static GradientDrawable roundedDrawable(Context ctx, int fillColor, int radiusDp) {
        return roundedDrawable(ctx, fillColor, radiusDp, Color.TRANSPARENT, 0);
    }

    public static GradientDrawable roundedDrawable(
            Context ctx, int fillColor, int radiusDp, int strokeColor, int strokeWidthDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(fillColor);
        gd.setCornerRadius(dpf(ctx, radiusDp));
        if (strokeWidthDp > 0 && strokeColor != Color.TRANSPARENT) {
            gd.setStroke(Math.max(1, dp(ctx, strokeWidthDp)), strokeColor);
        }
        return gd;
    }

    public static Drawable rippleDrawable(
            Context ctx, int fillColor, int rippleColor, int radiusDp, int strokeColor, int strokeWidthDp) {
        GradientDrawable content = roundedDrawable(ctx, fillColor, radiusDp, strokeColor, strokeWidthDp);
        GradientDrawable mask = roundedDrawable(ctx, Color.WHITE, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    public static void bg(View view, int color) {
        view.setBackgroundColor(color);
    }

    public static void bgRounded(View view, int fillColor, int radiusDp) {
        view.setBackground(roundedDrawable(view.getContext(), fillColor, radiusDp));
    }

    public static void bgRounded(
            View view, int fillColor, int radiusDp, int strokeColor, int strokeWidthDp) {
        view.setBackground(roundedDrawable(view.getContext(), fillColor, radiusDp, strokeColor, strokeWidthDp));
    }

    public static void bgRipple(View view, int fillColor, int rippleColor, int radiusDp) {
        view.setBackground(rippleDrawable(view.getContext(), fillColor, rippleColor, radiusDp, Color.TRANSPARENT, 0));
    }

    // --- Card & container helpers ---

    public static LinearLayout makeCard(Context ctx) {
        return makeCard(ctx, isDark(ctx));
    }

    public static LinearLayout makeCard(Context ctx, boolean dark) {
        Palette p = palette(ctx, dark);
        return makeCard(ctx, p.card, p.outlineVariant, 20, 16);
    }

    public static LinearLayout makeCard(
            Context ctx, int fillColor, int strokeColor, int radiusDp, int paddingDp) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundedDrawable(ctx, fillColor, radiusDp, strokeColor, 1));
        setPaddingDp(card, paddingDp);
        card.setElevation(dpf(ctx, 1.5f));
        return card;
    }

    /**
     * Expressive Material 3 card with generous 22dp corners, subtle tonal border, and soft elevation.
     */
    public static LinearLayout expressiveCard(Context ctx, int baseColor) {
        Palette p = palette(ctx);
        float density = ctx != null ? ctx.getResources().getDisplayMetrics().density : 1f;
        int stroke = Expressive.mixColors(baseColor, p.outlineVariant, 0.45f);
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Expressive.expressiveShape(baseColor, 24f, density, stroke));
        setPaddingDp(card, 18);
        card.setElevation(dpf(ctx, 3f));
        return card;
    }

    public static LinearLayout expressiveCard(Context ctx) {
        return expressiveCard(ctx, palette(ctx).surfaceContainer);
    }

    public static LinearLayout expressiveCard(Context ctx, boolean dark) {
        return expressiveCard(ctx, palette(ctx, dark).surfaceContainer);
    }

    public static LinearLayout makeRow(Context ctx) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    public static LinearLayout makeColumn(Context ctx) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        return col;
    }

    public static View divider(Context ctx) {
        return divider(ctx, isDark(ctx));
    }

    public static View divider(Context ctx, boolean dark) {
        View v = new View(ctx);
        v.setBackgroundColor(palette(ctx, dark).outlineVariant);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(ctx, 1))));
        return v;
    }

    // --- Typography & TextView helpers ---

    public static TextView text(Context ctx, CharSequence value, float sp, int color, boolean bold) {
        TextView tv = new TextView(ctx);
        tv.setText(value);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        if (bold) {
            tv.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return tv;
    }

    public static TextView display(Context ctx, CharSequence value) {
        return display(ctx, value, isDark(ctx));
    }

    public static TextView display(Context ctx, CharSequence value, boolean dark) {
        TextView tv = text(ctx, value, 28f, palette(ctx, dark).onSurface, true);
        tv.setLetterSpacing(-0.015f);
        return tv;
    }

    public static TextView headline(Context ctx, CharSequence value) {
        return headline(ctx, value, isDark(ctx));
    }

    public static TextView headline(Context ctx, CharSequence value, boolean dark) {
        TextView tv = text(ctx, value, 22f, palette(ctx, dark).onSurface, true);
        tv.setLetterSpacing(-0.01f);
        return tv;
    }

    public static TextView title(Context ctx, CharSequence value) {
        return title(ctx, value, isDark(ctx));
    }

    public static TextView title(Context ctx, CharSequence value, boolean dark) {
        return text(ctx, value, 20f, palette(ctx, dark).onSurface, true);
    }

    public static TextView titleMedium(Context ctx, CharSequence value) {
        return titleMedium(ctx, value, isDark(ctx));
    }

    public static TextView titleMedium(Context ctx, CharSequence value, boolean dark) {
        return text(ctx, value, 16f, palette(ctx, dark).onSurface, true);
    }

    public static TextView subtitle(Context ctx, CharSequence value) {
        return subtitle(ctx, value, isDark(ctx));
    }

    public static TextView subtitle(Context ctx, CharSequence value, boolean dark) {
        return text(ctx, value, 16f, palette(ctx, dark).onSurface, true);
    }

    public static TextView bodyLarge(Context ctx, CharSequence value) {
        return bodyLarge(ctx, value, isDark(ctx));
    }

    public static TextView bodyLarge(Context ctx, CharSequence value, boolean dark) {
        TextView tv = text(ctx, value, 16f, palette(ctx, dark).onSurface, false);
        tv.setLineSpacing(0f, 1.25f);
        return tv;
    }

    public static TextView body(Context ctx, CharSequence value) {
        return body(ctx, value, isDark(ctx));
    }

    public static TextView body(Context ctx, CharSequence value, boolean dark) {
        return text(ctx, value, 14f, palette(ctx, dark).onSurface, false);
    }

    public static TextView label(Context ctx, CharSequence value) {
        return label(ctx, value, isDark(ctx));
    }

    public static TextView label(Context ctx, CharSequence value, boolean dark) {
        TextView tv = text(ctx, value, 12f, palette(ctx, dark).onSurfaceVariant, true);
        tv.setLetterSpacing(0.03f);
        return tv;
    }

    public static TextView caption(Context ctx, CharSequence value) {
        return caption(ctx, value, isDark(ctx));
    }

    public static TextView caption(Context ctx, CharSequence value, boolean dark) {
        return text(ctx, value, 12f, palette(ctx, dark).onSurfaceVariant, false);
    }

    public static TextView sectionHeader(Context ctx, String title) {
        return sectionHeader(ctx, title, isDark(ctx));
    }

    public static TextView sectionHeader(Context ctx, String title, boolean dark) {
        Palette p = palette(ctx, dark);
        TextView tv = text(ctx, title, 13f, p.primary, true);
        tv.setLetterSpacing(0.05f);
        setPaddingDp(tv, 4, 14, 4, 6);
        return tv;
    }

    public static TextView avatarBadge(Context ctx, String text, int color) {
        return avatarBadge(ctx, text, color, 40);
    }

    public static TextView avatarBadge(Context ctx, String text, int color, int sizeDp) {
        String initials = "?";
        if (text != null) {
            String trimmed = text.trim();
            if (!trimmed.isEmpty()) {
                initials = trimmed.length() >= 2
                        ? trimmed.substring(0, 2).toUpperCase()
                        : trimmed.substring(0, 1).toUpperCase();
            }
        }
        int fg = Expressive.contrastOn(color);
        int sizePx = dp(ctx, Math.max(24, sizeDp));
        TextView badge = text(ctx, initials, Math.max(12f, sizeDp * 0.38f), fg, true);
        badge.setGravity(Gravity.CENTER);
        badge.setSingleLine(true);
        badge.setBackground(roundedDrawable(ctx, color, 999, Expressive.withAlpha(fg, 40), 1));
        badge.setLayoutParams(new LinearLayout.LayoutParams(sizePx, sizePx));
        return badge;
    }

    public static TextView chip(Context ctx, CharSequence label, boolean dark) {
        Palette p = palette(ctx, dark);
        TextView tv = text(ctx, label, 12f, p.onSecondaryContainer, true);
        tv.setBackground(roundedDrawable(ctx, p.secondaryContainer, 16));
        setPaddingDp(tv, 10, 4, 10, 4);
        return tv;
    }

    // --- Button & Expressive action helpers ---

    public static Button expressiveFAB(
            Context ctx, String label, int color, final Runnable action) {
        int fg = Expressive.contrastOn(color);
        int rippleColor = Expressive.withAlpha(fg, 0x38);
        Button fab = new Button(ctx);
        fab.setAllCaps(false);
        fab.setText(label);
        fab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        fab.setTypeface(Typeface.DEFAULT_BOLD);
        fab.setTextColor(fg);
        fab.setMinHeight(dp(ctx, 52));
        fab.setMinimumHeight(dp(ctx, 52));
        fab.setMinWidth(dp(ctx, 56));
        fab.setMinimumWidth(dp(ctx, 56));
        setPaddingDp(fab, 20, 12, 20, 12);
        fab.setBackground(rippleDrawable(ctx, color, rippleColor, 18, Color.TRANSPARENT, 0));
        fab.setElevation(dpf(ctx, 6f));
        fab.setStateListAnimator(null);
        if (action != null) {
            fab.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    action.run();
                }
            });
        }
        return fab;
    }

    public static Button expressiveFAB(Context ctx, String label, Runnable action) {
        Palette p = palette(ctx);
        return expressiveFAB(ctx, label, p.primaryContainer, action);
    }

    public static Button expressivePillButton(
            Context ctx, CharSequence label, int color, View.OnClickListener onClick) {
        int fg = Expressive.contrastOn(color);
        int rippleColor = Expressive.withAlpha(fg, 0x33);
        Button b = new Button(ctx);
        b.setAllCaps(false);
        b.setText(label);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(fg);
        b.setMinHeight(dp(ctx, 44));
        b.setMinimumHeight(dp(ctx, 44));
        b.setMinWidth(dp(ctx, 56));
        b.setMinimumWidth(dp(ctx, 56));
        setPaddingDp(b, 20, 10, 20, 10);
        b.setBackground(rippleDrawable(ctx, color, rippleColor, 999, Color.TRANSPARENT, 0));
        b.setStateListAnimator(null);
        if (onClick != null) {
            b.setOnClickListener(onClick);
        }
        return b;
    }

    public static Button expressivePillButton(
            Context ctx, CharSequence label, int color, final Runnable action) {
        return expressivePillButton(ctx, label, color, action == null ? null : new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
    }

    public static Button expressivePillButton(
            Context ctx, CharSequence label, boolean primary, View.OnClickListener onClick) {
        Palette p = palette(ctx);
        return expressivePillButton(ctx, label, primary ? p.primary : p.secondaryContainer, onClick);
    }

    public static Button button(Context ctx, CharSequence label, View.OnClickListener onClick) {
        return button(ctx, label, true, isDark(ctx), onClick);
    }

    public static Button button(
            Context ctx, CharSequence label, boolean primary, boolean dark, View.OnClickListener onClick) {
        Palette p = palette(ctx, dark);
        int fill = primary ? p.primary : p.secondaryContainer;
        int fg = primary ? p.onPrimary : p.onSecondaryContainer;
        int rippleColor = primary ? Expressive.withAlpha(fg, 0x44) : p.ripple;
        Button b = new Button(ctx);
        b.setAllCaps(false);
        b.setText(label);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(fg);
        b.setMinHeight(dp(ctx, 40));
        b.setMinimumHeight(dp(ctx, 40));
        b.setMinWidth(dp(ctx, 48));
        b.setMinimumWidth(dp(ctx, 48));
        setPaddingDp(b, 16, 8, 16, 8);
        b.setBackground(rippleDrawable(ctx, fill, rippleColor, 20, Color.TRANSPARENT, 0));
        b.setStateListAnimator(null);
        if (onClick != null) {
            b.setOnClickListener(onClick);
        }
        return b;
    }

    public static Button tonalButton(Context ctx, CharSequence label, View.OnClickListener onClick) {
        return button(ctx, label, false, isDark(ctx), onClick);
    }

    public static Button outlinedButton(Context ctx, CharSequence label, View.OnClickListener onClick) {
        return outlinedButton(ctx, label, isDark(ctx), onClick);
    }

    public static Button outlinedButton(
            Context ctx, CharSequence label, boolean dark, View.OnClickListener onClick) {
        Palette p = palette(ctx, dark);
        Button b = new Button(ctx);
        b.setAllCaps(false);
        b.setText(label);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(p.primary);
        b.setMinHeight(dp(ctx, 40));
        b.setMinimumHeight(dp(ctx, 40));
        b.setMinWidth(dp(ctx, 48));
        b.setMinimumWidth(dp(ctx, 48));
        setPaddingDp(b, 16, 8, 16, 8);
        b.setBackground(rippleDrawable(ctx, Color.TRANSPARENT, p.ripple, 20, p.outline, 1));
        b.setStateListAnimator(null);
        if (onClick != null) {
            b.setOnClickListener(onClick);
        }
        return b;
    }

    public static Button textButton(Context ctx, CharSequence label, View.OnClickListener onClick) {
        return textButton(ctx, label, isDark(ctx), onClick);
    }

    public static Button textButton(
            Context ctx, CharSequence label, boolean dark, View.OnClickListener onClick) {
        Palette p = palette(ctx, dark);
        Button b = new Button(ctx);
        b.setAllCaps(false);
        b.setText(label);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(p.primary);
        b.setMinHeight(dp(ctx, 36));
        b.setMinimumHeight(dp(ctx, 36));
        b.setMinWidth(dp(ctx, 40));
        b.setMinimumWidth(dp(ctx, 40));
        setPaddingDp(b, 12, 6, 12, 6);
        b.setBackground(rippleDrawable(ctx, Color.TRANSPARENT, p.ripple, 18, Color.TRANSPARENT, 0));
        b.setStateListAnimator(null);
        if (onClick != null) {
            b.setOnClickListener(onClick);
        }
        return b;
    }

    public static Button iconButton(Context ctx, CharSequence symbol, View.OnClickListener onClick) {
        return iconButton(ctx, symbol, isDark(ctx), onClick);
    }

    public static Button iconButton(
            Context ctx, CharSequence symbol, boolean dark, View.OnClickListener onClick) {
        Palette p = palette(ctx, dark);
        Button b = new Button(ctx);
        b.setAllCaps(false);
        b.setText(symbol);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        b.setTextColor(p.onSurface);
        int size = dp(ctx, 40);
        b.setMinWidth(size);
        b.setMinimumWidth(size);
        b.setMinHeight(size);
        b.setMinimumHeight(size);
        b.setPadding(0, 0, 0, 0);
        b.setGravity(Gravity.CENTER);
        b.setBackground(rippleDrawable(ctx, Color.TRANSPARENT, p.ripple, 20, Color.TRANSPARENT, 0));
        b.setStateListAnimator(null);
        if (onClick != null) {
            b.setOnClickListener(onClick);
        }
        return b;
    }

    // --- EditText helpers ---

    public static EditText editText(Context ctx, CharSequence hint) {
        return editText(ctx, hint, isDark(ctx));
    }

    public static EditText editText(Context ctx, CharSequence hint, boolean dark) {
        Palette p = palette(ctx, dark);
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        et.setTextColor(p.onSurface);
        et.setHintTextColor(p.onSurfaceVariant);
        et.setBackground(roundedDrawable(ctx, p.surfaceContainer, 18, p.outlineVariant, 1));
        setPaddingDp(et, 16, 12, 16, 12);
        return et;
    }

    public static EditText multilineEditText(Context ctx, CharSequence hint, int minLines) {
        return multilineEditText(ctx, hint, minLines, isDark(ctx));
    }

    public static EditText multilineEditText(Context ctx, CharSequence hint, int minLines, boolean dark) {
        EditText et = editText(ctx, hint, dark);
        et.setSingleLine(false);
        et.setMinLines(Math.max(1, minLines));
        et.setGravity(Gravity.TOP | Gravity.START);
        return et;
    }

    // --- Toolbar builder ---

    public static LinearLayout toolbar(Context ctx, CharSequence titleText, View.OnClickListener onBack) {
        return toolbar(ctx, titleText, isDark(ctx), onBack);
    }

    public static LinearLayout toolbar(
            Context ctx, CharSequence titleText, boolean dark, View.OnClickListener onBack) {
        Palette p = palette(ctx, dark);
        LinearLayout bar = new LinearLayout(ctx);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(p.surface);
        bar.setMinimumHeight(dp(ctx, 56));
        setPaddingDp(bar, 8, 6, 8, 6);
        bar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (onBack != null) {
            Button backBtn = iconButton(ctx, "\u2190", dark, onBack);
            bar.addView(backBtn);
        }

        TextView titleView = text(ctx, titleText, 19f, p.onSurface, true);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.setMargins(dp(ctx, onBack != null ? 6 : 8), 0, dp(ctx, 8), 0);
        bar.addView(titleView, titleLp);

        return bar;
    }

    public static Button addToolbarAction(
            LinearLayout toolbar, CharSequence label, View.OnClickListener onClick) {
        Button btn = textButton(toolbar.getContext(), label, isDark(toolbar.getContext()), onClick);
        toolbar.addView(btn);
        return btn;
    }
}
