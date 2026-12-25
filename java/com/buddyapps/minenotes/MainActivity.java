package com.buddyapps.minenotes;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.lang.reflect.*;

public class MainActivity extends Activity {
    private static final int REQ_PICK_IMAGE = 101;
    private static final int REQ_EXPORT_JSON = 102;
    private static final int REQ_EXPORT_MD = 103;
    private static final int REQ_EXPORT_HTML = 104;
    private static final int REQ_EXPORT_ZIP = 105;
    private static final int REQ_IMPORT_JSON = 106;
    private static final int REQ_IMPORT_ZIP = 107;
    private static final int REQ_EXPORT_BACKUP_ZIP = 108;
    private static final int REQ_PICK_AUDIO = 109;
    private static final int REQ_PICK_PDF = 110;
    private static final int REQ_EXPORT_ANNOTATED_PDF = 111;

    private Store store;
    private NoteAudioController audioController;
    private PdfViewer pdfViewer;
    private boolean pdfViewerClosing;
    private boolean pdfViewerNeedsRefresh;
    private SharedPreferences prefs;
    private LinearLayout root;
    private FrameLayout content;
    private TextView toolbarTitle;
    private TextView toolbarSub;
    private LinearLayout toolbarActions;
    private View bottomBar;

    private String currentNotebookId = null;
    private String currentNoteId = null;
    private Models.NoteDoc currentDoc = null;
    private String currentScreen = "notebooks";
    private boolean advancedMode = false;
    /** true = izleme (salt okunur, bloklar sabit) modu; false = düzenleme modu. */
    private boolean viewMode = false;
    private boolean darkMode = false;
    private String themeMode = "system";
    private String searchQuery = "";
    private boolean showFavoritesOnly = false;
    private String onboardingLanguage = "";

    @Override protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(I18n.wrap(newBase));
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable pendingSave = null;
    private boolean dirty = false;
    private Models.Block pendingImageBlock = null;
    private String pendingExportNoteId = null;
    private String pendingAudioNoteId = null;
    private String pendingPdfNoteId = null;
    private String pendingPdfExportNoteId = null;
    private String pendingPdfExportBlockId = null;
    private boolean destroyed = false;
    private final BlockEditor.PdfOpener pdfOpener = new BlockEditor.PdfOpener() {
        public void open(Models.Block block) { openPdfViewer(block); }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("notecraft", MODE_PRIVATE);
        I18n.migrateExistingInstall(this);
        if (I18n.isFirstRun(this)) {
            onboardingLanguage = I18n.getLanguage(this);
            showLanguageOnboarding();
            return;
        }
        themeMode = prefs.getString("theme_mode", "");
        if (themeMode == null || themeMode.isEmpty()) {
            themeMode = prefs.contains("dark")
                    ? (prefs.getBoolean("dark", false) ? "dark" : "light")
                    : "system";
        }
        darkMode = resolveDarkMode();
        advancedMode = prefs.getBoolean("advanced", false);
        applyActivityTheme();
        store = new Store(this);
        audioController = new NoteAudioController(this, store);
        store.purgeExpiredTrash();
        ReminderScheduler.rescheduleAll(this);
        Onboarding.createIfNeeded(this, store);
        // Android 13+ (API 33): predictive back callback. Android 6-12 uses onBackPressed() below.
        // Reflection kullanılıyor: API 23-32 Dalvik doğrulamasında eksik sınıf hatası olmasın.
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            try {
                final Object dispatcher = Activity.class.getMethod("getOnBackInvokedDispatcher").invoke(this);
                Class<?> cbClass = Class.forName("android.window.OnBackInvokedCallback");
                final Object callback = java.lang.reflect.Proxy.newProxyInstance(
                        cbClass.getClassLoader(), new Class<?>[]{cbClass},
                        new java.lang.reflect.InvocationHandler() {
                            public Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args) {
                                String name = method.getName();
                                if ("onBackInvoked".equals(name)) { handleBackNavigation(); return null; }
                                if ("hashCode".equals(name)) return System.identityHashCode(proxy);
                                if ("equals".equals(name)) return args != null && args.length == 1 && proxy == args[0];
                                if ("toString".equals(name)) return "MINE Note back callback";
                                return null;
                            }
                        });
                java.lang.reflect.Method reg = dispatcher.getClass().getMethod(
                        "registerOnBackInvokedCallback", int.class, cbClass);
                java.lang.reflect.Field prio = Class.forName("android.window.OnBackInvokedDispatcher")
                        .getField("PRIORITY_DEFAULT");
                reg.invoke(dispatcher, prio.getInt(null), callback);
            } catch (Throwable ignored) {
                // Geri tuşu onBackPressed() ile çalışmaya devam eder.
            }
        }

        // Durability: SAF picker / rotation / low-memory recreation can destroy the
        // in-memory pending state. Restore it before onActivityResult is delivered.
        if (savedInstanceState != null) {
            pendingExportNoteId = savedInstanceState.getString("pendingExportNoteId");
            pendingAudioNoteId = savedInstanceState.getString("pendingAudioNoteId");
            pendingPdfNoteId = savedInstanceState.getString("pendingPdfNoteId");
            pendingPdfExportNoteId = savedInstanceState.getString("pendingPdfExportNoteId");
            pendingPdfExportBlockId = savedInstanceState.getString("pendingPdfExportBlockId");
            currentNoteId = savedInstanceState.getString("currentNoteId");
            currentNotebookId = savedInstanceState.getString("currentNotebookId");
            currentScreen = savedInstanceState.getString("currentScreen", "notebooks");
            searchQuery = savedInstanceState.getString("searchQuery", "");
            showFavoritesOnly = savedInstanceState.getBoolean("showFavoritesOnly", false);
            viewMode = savedInstanceState.getBoolean("viewMode", false);
        }

        buildUi(savedInstanceState == null);
    }

    private void showLanguageOnboarding() {
        darkMode = resolveDarkMode();
        applyActivityTheme();
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(24), dp(36), dp(24), dp(24));
        Ui.Palette pal = Ui.palette(this, darkMode);
        page.setBackgroundColor(pal.surface);
        TextView title = Ui.headline(this, getString(R.string.first_launch_title), darkMode);
        title.setTextColor(pal.onSurface);
        page.addView(title);
        TextView subtitle = Ui.bodyLarge(this, getString(R.string.first_launch_subtitle), darkMode);
        subtitle.setTextColor(pal.onSurfaceVariant);
        subtitle.setPadding(0, dp(12), 0, dp(24));
        page.addView(subtitle);
        String[] values = I18n.LANGUAGES;
        int[] labels = {R.string.language_tr, R.string.language_en, R.string.language_es, R.string.language_ru};
        for (int i = 0; i < values.length; i++) {
            final String value = values[i];
            boolean selected = value.equals(onboardingLanguage);
            Button choice = Ui.button(this, getString(labels[i]) + (selected ? "  ✓" : ""), selected, darkMode,
                    new View.OnClickListener() {
                        public void onClick(View v) {
                            onboardingLanguage = value;
                            showLanguageOnboarding();
                        }
                    });
            choice.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            choice.setPadding(dp(16), dp(12), dp(16), dp(12));
            page.addView(choice);
            View gap = new View(this);
            gap.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(8)));
            page.addView(gap);
        }
        Button continueButton = Ui.button(this, getString(R.string.continue_action), new View.OnClickListener() {
            public void onClick(View v) {
                I18n.completeFirstRun(MainActivity.this, onboardingLanguage);
                recreate();
            }
        });
        continueButton.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(continueButton);
        setContentView(page);
    }

    private void applyActivityTheme() {
        setTheme(darkMode
                ? android.R.style.Theme_DeviceDefault_NoActionBar
                : android.R.style.Theme_DeviceDefault_Light_NoActionBar);
    }

    private boolean resolveDarkMode() {
        if ("dark".equals(themeMode)) {
            return true;
        }
        if ("light".equals(themeMode)) {
            return false;
        }
        return Ui.isSystemDark(this);
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (store == null) {
            if (I18n.isFirstRun(this)) showLanguageOnboarding();
            return;
        }
        if ("system".equals(themeMode)) {
            int nightMode = newConfig.uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
            boolean resolved = nightMode == android.content.res.Configuration.UI_MODE_NIGHT_YES;
            if (resolved != darkMode) {
                darkMode = resolved;
                Ui.clearDarkModeOverride();
                applyActivityTheme();
                buildUi(false);
            }
        }
    }

    /**
     * Rebuilds the whole view tree with the active theme, then restores the right screen.
     * Used on launch/recreation and, instead of recreate(), after appearance changes so
     * the user keeps the current screen, open notebook, note and navigation state.
     */
    private void buildUi(boolean freshLaunch) {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        Ui.applyTheme(this, root, darkMode);

        // Toolbar — Material You 3 Expressive tonal surface + typography
        Ui.Palette pal = Ui.palette(this, darkMode);
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(20), dp(14), dp(10), dp(14));
        toolbar.setBackgroundColor(pal.surfaceContainer);
        LinearLayout titleBox = new LinearLayout(this); titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        toolbarTitle = Ui.headline(this, "MINE Note", darkMode);
        toolbarTitle.setSingleLine(true);
        toolbarTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        toolbarTitle.setTextColor(pal.onSurface);
        toolbarTitle.setClickable(true);
        toolbarTitle.setOnClickListener(new View.OnClickListener(){ public void onClick(View v){ eggOnTitleTap(); }});
        toolbarSub = Ui.label(this, getString(R.string.toolbar_subtitle), darkMode);
        toolbarSub.setTextColor(pal.onSurfaceVariant);
        titleBox.addView(toolbarTitle); titleBox.addView(toolbarSub);
        toolbar.addView(titleBox);
        toolbarActions = new LinearLayout(this); toolbarActions.setOrientation(LinearLayout.HORIZONTAL); toolbarActions.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        toolbar.addView(toolbarActions);
        root.addView(toolbar);

        // İnce vurgu şeridi (tasarım dokunuşu — işlevi değiştirmez).
        View accentLine = new View(this);
        accentLine.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));
        accentLine.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{pal.primary, pal.secondary, pal.tertiary}));
        root.addView(accentLine);

        content = new FrameLayout(this);
        content.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(content);

        bottomBar = buildBottomBar();
        root.addView(bottomBar);

        setContentView(root);
        if (freshLaunch) {
            // Widget'tan gelen tıklamalar doğrudan ilgili notu/defteri açar.
            Intent launch = getIntent();
            String widgetNoteId = launch == null ? null : launch.getStringExtra(NotesWidgetProvider.EXTRA_OPEN_NOTE);
            String widgetNotebookId = launch == null ? null : launch.getStringExtra(NotebooksWidgetProvider.EXTRA_OPEN_NOTEBOOK);
            if (widgetNoteId != null && store.loadNote(widgetNoteId) != null) {
                openNoteFromList(widgetNoteId);
            } else if (widgetNotebookId != null && findNotebook(widgetNotebookId) != null) {
                showNotes(widgetNotebookId);
            } else if (currentNoteId != null && store.loadNote(currentNoteId) != null) {
                openNote(currentNoteId);
            } else if (currentNotebookId != null) {
                showNotes(currentNotebookId);
            } else {
                showNotebooks();
            }
        } else {
            restoreScreenState();
        }
    }

    /** Bellekteki durum alanlarıyla kullanıcının kaldığı ekranı yeniden kurar. */
    private void restoreScreenState() {
        if ("editor".equals(currentScreen)) {
            if (currentDoc != null) renderEditor();
            else if (currentNoteId != null && store.loadNote(currentNoteId) != null) openNote(currentNoteId);
            else showNotebooks();
        } else if ("notes".equals(currentScreen)) {
            if (currentNotebookId != null) showNotes(currentNotebookId);
            else showNotebooks();
        } else if ("settings".equals(currentScreen)) {
            showSettings();
        } else if ("trash".equals(currentScreen)) {
            showTrash();
        } else {
            showNotebooks();
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent == null || store == null) return;
        String noteId = intent.getStringExtra(NotesWidgetProvider.EXTRA_OPEN_NOTE);
        if (noteId != null && store.loadNote(noteId) != null) {
            currentScreen = "editor";
            openNote(noteId);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        ReminderScheduler.rescheduleAll(this);
        pdfViewerClosing = false;
        if (pdfViewerNeedsRefresh) {
            pdfViewerNeedsRefresh = false;
            if (currentDoc != null && "editor".equals(currentScreen)) renderEditor();
        }
        if (audioController != null) audioController.onHostResume();
        refreshWidgets();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("pendingExportNoteId", pendingExportNoteId);
        out.putString("pendingAudioNoteId", pendingAudioNoteId);
        out.putString("pendingPdfNoteId", pendingPdfNoteId);
        out.putString("pendingPdfExportNoteId", pendingPdfExportNoteId);
        out.putString("pendingPdfExportBlockId", pendingPdfExportBlockId);
        out.putString("currentNoteId", currentDoc != null ? currentDoc.meta.id : currentNoteId);
        out.putString("currentNotebookId", currentNotebookId);
        out.putString("currentScreen", currentScreen);
        out.putString("searchQuery", searchQuery);
        out.putBoolean("showFavoritesOnly", showFavoritesOnly);
        out.putBoolean("viewMode", viewMode);
    }

    @Override protected void onPause() {
        saveNowIfDirty();
        pdfViewerClosing = true;
        if (pdfViewer != null) {
            pdfViewer.dismiss();
            pdfViewer = null;
        }
        BlockEditor.releaseVideoPlayback();
        if (audioController != null) audioController.onHostPause();
        saveNowIfDirty();
        super.onPause();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        pdfViewerClosing = true;
        if (pdfViewer != null) {
            pdfViewer.dismiss();
            pdfViewer = null;
        }
        BlockEditor.clearVideoPlayback();
        if (audioController != null) audioController.release();
        super.onDestroy();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (audioController != null) audioController.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == ReminderScheduler.REQUEST_NOTIFICATION_PERMISSION) {
            boolean granted = grantResults.length > 0 && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
            Toast.makeText(this, granted ? R.string.reminders_permission_granted : R.string.reminders_permission_denied,
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override public void onBackPressed() {
        if (!handleBackNavigation()) {
            super.onBackPressed();
        }
    }

    private boolean handleBackNavigation() {
        if (currentDoc != null || "editor".equals(currentScreen)) {
            saveNowIfDirty();
            showNotes(currentNotebookId);
            return true;
        }
        if ("notes".equals(currentScreen) || "settings".equals(currentScreen) || "trash".equals(currentScreen) || currentNotebookId != null) {
            showNotebooks();
            return true;
        }
        finish();
        return true;
    }

    private View buildBottomBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        Ui.Palette p = Ui.palette(this, darkMode);
        bar.setBackground(Expressive.expressiveShape(p.surfaceContainer, 20, getResources().getDisplayMetrics().density, 0));
        bar.setPadding(dp(8), dp(10), dp(8), dp(10));
        bar.addView(navBtn(getString(R.string.nav_notebooks), new Runnable(){ public void run(){ eggOnNavSequence(1); saveNowIfDirty(); showNotebooks(); }}));
        bar.addView(navBtn(getString(R.string.nav_notes), new Runnable(){ public void run(){ saveNowIfDirty(); if (currentNotebookId==null) { List<Models.Notebook> nbs = store.listNotebooks(); if(!nbs.isEmpty()) currentNotebookId=nbs.get(0).id; } showNotes(currentNotebookId); }}));
        bar.addView(navBtn(getString(R.string.nav_settings), new Runnable(){ public void run(){ saveNowIfDirty(); showSettings(); }}));
        return bar;
    }

    private View navBtn(String label, final Runnable action) {
        Button b = Ui.textButton(this, label, darkMode, new View.OnClickListener(){ public void onClick(View v){ action.run(); }});
        b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return b;
    }

    private void setToolbar(String title, String sub) {
        toolbarTitle.setText(title);
        toolbarSub.setText(sub);
        toolbarActions.removeAllViews();
    }
    private void addAction(String label, final Runnable action) {
        Button b = Ui.textButton(this, label, darkMode, new View.OnClickListener() {
            public void onClick(View v) {
                Expressive.tapBounce(v);
                action.run();
            }
        });
        toolbarActions.addView(b);
    }

    private void addFabAction(String label, final Runnable action) {
        Button b = Ui.expressiveFAB(this, "+", new Runnable() {
            public void run() {
                action.run();
            }
        });
        b.setContentDescription(label);
        toolbarActions.addView(b);
    }

    // --- Easter egg'ler (gizli, davranışı değiştirmez) ---
    private int eggTitleTaps = 0;
    private long eggTitleFirstTap = 0;
    private int eggNavCode = 0; // ↑ yukarı, ↓ aşağı, ↑, ↑, ←, → konami benzeri

    /** Başlığa 7 hızlı dokunuş → konfetli sürpriz. */
    private void eggOnTitleTap() {
        long now = System.currentTimeMillis();
        if (now - eggTitleFirstTap > 2500) { eggTitleTaps = 0; eggTitleFirstTap = now; }
        eggTitleTaps++;
        Expressive.tapBounce(toolbarTitle);
        if (eggTitleTaps == 7) {
            eggTitleTaps = 0;
            showEasterEgg("🎉 MINE Note gizli modu!", "Başlığa yedi dokunuş... Buldun! ✨");
        }
    }

    /** Alt gezinmede gizli yön dizisi (yukarı-yukarı-aşağı-aşağı) ile sürpriz. */
    private void eggOnNavSequence(int dir) {
        eggNavCode = ((eggNavCode << 2) | dir) & 0xFFFF;
        if (eggNavCode == 0x55) { // 01 01 01 01 → ↑ ↑ ↑ ↑
            eggNavCode = 0;
            showEasterEgg("🚀 Hızlı not modu!", "Dört kez yukarı... Gizli sıralama açıldı!");
        }
    }

    /** Ayarlar'daki sürüm satırına uzun basınca sürpriz. */
    private void eggOnAboutLongPress() {
        showEasterEgg("💜 MINE Note", "Küçük bir not uygulamasının büyük yolculuğu. 2026");
    }

    private void showEasterEgg(String title, String message) {
        try {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(24), dp(28), dp(24), dp(24));
            Ui.Palette pal = Ui.palette(this, darkMode);
            box.setBackground(Expressive.expressiveShape(pal.primaryContainer, 28, getResources().getDisplayMetrics().density, 0));
            TextView t = Ui.title(this, title, darkMode);
            t.setTextColor(pal.onPrimaryContainer);
            t.setGravity(Gravity.CENTER_HORIZONTAL);
            t.setPadding(0, 0, 0, dp(8));
            box.addView(t);
            TextView m = Ui.bodyLarge(this, message, darkMode);
            m.setTextColor(pal.onPrimaryContainer);
            m.setGravity(Gravity.CENTER_HORIZONTAL);
            box.addView(m);
            AlertDialog dlg = Ui.dialogBuilder(this).setView(box).setPositiveButton(getString(R.string.common_ok), null).create();
            dlg.show();
            View win = dlg.getWindow() != null ? dlg.getWindow().getDecorView() : null;
            if (win != null) Expressive.animateScreen(win, 4);
            confetti(root);
        } catch (Exception ignored) { Toast.makeText(this, title, Toast.LENGTH_LONG).show(); }
    }

    /** Ekranın üzerinde kısa, hafif konfeti yağmuru (animasyon, etkileşime engel değil). */
    private void confetti(final ViewGroup host) {
        if (host == null) return;
        final int[] colors = new int[]{0xFF6750A4, 0xFFD0BCFF, 0xFF625B71, 0xFFFFD8E4, 0xFF7D5260, 0xFFD0F4F5};
        final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        for (int i = 0; i < 18; i++) {
            final View bit = new View(this);
            int size = dp(6 + (i % 4) * 3);
            bit.setLayoutParams(new FrameLayout.LayoutParams(size, size * 2));
            bit.setBackground(Expressive.expressiveShape(colors[i % colors.length], 2, getResources().getDisplayMetrics().density, 0));
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) bit.getLayoutParams();
            lp.leftMargin = dp(20 + (i * 47) % 640);
            lp.topMargin = -dp(40 + (i % 5) * 24);
            host.addView(bit);
            final long delay = i * 45L;
            h.postDelayed(new Runnable(){ public void run(){
                Expressive.animateListItem(bit, 0);
                android.animation.ObjectAnimator fall = android.animation.ObjectAnimator.ofFloat(bit, "translationY", 0f, dp(1400));
                fall.setDuration(1600L);
                fall.setInterpolator(new android.view.animation.DecelerateInterpolator(0.6f));
                android.animation.ObjectAnimator spin = android.animation.ObjectAnimator.ofFloat(bit, "rotation", 0f, 540f);
                spin.setDuration(1600L);
                android.animation.AnimatorSet set = new android.animation.AnimatorSet();
                set.playTogether(fall, spin);
                set.addListener(new android.animation.AnimatorListenerAdapter(){ public void onAnimationEnd(android.animation.Animator a){ host.removeView(bit); }});
                set.start();
            }}, delay);
        }
    }

    /** Ekran geçişleri: her sayfa kendi animasyonuyla girer. */
    private void setContent(View v, int kind) {
        // Editör zaten renderBlocks içinde video player'larını yeniliyor; diğer sayfaya geçişte durdur.
        if (kind != 3) BlockEditor.releaseVideoPlayback();
        content.removeAllViews();
        content.addView(v);
        Expressive.animateScreen(v, kind);
    }

    private void showNotebooks() {
        currentDoc = null; currentNoteId = null; currentNotebookId = null; currentScreen = "notebooks";
        setToolbar(getString(R.string.app_name), getString(R.string.notebooks_title));
        addFabAction(getString(R.string.add_notebook), new Runnable(){ public void run(){ promptNewNotebook(); }});
        addAction(getString(R.string.trash), new Runnable(){ public void run(){ showTrash(); }});
        addAction(getString(R.string.import_action), new Runnable(){ public void run(){ importJson(); }});

        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(12), dp(12), dp(12), dp(24));
        List<Models.Notebook> nbs = store.listNotebooks();
        if (nbs.isEmpty()) {
            list.addView(infoText(getString(R.string.notebooks_empty)));
        }
        for (final Models.Notebook nb : nbs) {
            LinearLayout card = card();
            LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView t = new TextView(this); t.setText(nb.name); t.setTextSize(17); t.setTextColor(Ui.palette(this, darkMode).onSurface); t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
            int count = store.listNotes(nb.id).size();
            TextView s = new TextView(this); s.setText(I18n.noteCount(this, count)); s.setTextSize(12); s.setTextColor(Ui.palette(this, darkMode).onSurfaceVariant);
            col.addView(t); col.addView(s);
            row.addView(col);
            row.addView(smallBtn(getString(R.string.open), new Runnable(){ public void run(){ showNotes(nb.id); }}));
            row.addView(smallBtn(getString(R.string.rename), new Runnable(){ public void run(){ renameNotebook(nb); }}));
            row.addView(smallBtn(getString(R.string.delete), new Runnable(){ public void run(){ deleteNotebook(nb); }}));
            card.addView(row);
            card.setOnClickListener(new View.OnClickListener(){ public void onClick(View v){ showNotes(nb.id); }});
            list.addView(card);
            Expressive.animateListItem(card, nbs.indexOf(nb));
        }
        sv.addView(list);
        setContent(sv, 1); // Defterler: soldan
    }

    private void showNotes(final String notebookId) {
        saveNowIfDirty();
        currentDoc = null; currentNoteId = null; currentNotebookId = notebookId; currentScreen = "notes";
        Models.Notebook nb = findNotebook(notebookId);
        String nbName = nb == null ? "Notlar" : nb.name;
        setToolbar(nbName, getString(R.string.nav_notes));
        addFabAction(getString(R.string.add_note), new Runnable(){ public void run(){ createNote(notebookId); }});

        LinearLayout wrap = new LinearLayout(this); wrap.setOrientation(LinearLayout.VERTICAL);
        // search/filter row
        LinearLayout filter = new LinearLayout(this); filter.setOrientation(LinearLayout.HORIZONTAL); filter.setPadding(dp(12),dp(8),dp(12),0);
        final EditText search = Ui.editText(this, getString(R.string.search_hint)); search.setSingleLine(true);
        search.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        search.setText(searchQuery);
        filter.addView(search);
        final CheckBox fav = new CheckBox(this); fav.setText(getString(R.string.favorite)); fav.setChecked(showFavoritesOnly);
        Ui.Palette filterPalette = Ui.palette(this, darkMode);
        fav.setTextColor(filterPalette.onSurface);
        fav.setButtonTintList(android.content.res.ColorStateList.valueOf(filterPalette.primary));
        filter.addView(fav);
        wrap.addView(filter);

        final ScrollView sv = new ScrollView(this);
        final LinearLayout list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(12), dp(8), dp(12), dp(24));
        sv.addView(list);
        wrap.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final Runnable reload = new Runnable(){ public void run(){
            list.removeAllViews();
            List<Models.NoteMeta> notes = store.search(searchQuery, notebookId);
            List<Models.NoteMeta> filtered = new ArrayList<Models.NoteMeta>();
            for (Models.NoteMeta m: notes) if (!showFavoritesOnly || m.favorite) filtered.add(m);
            if (filtered.isEmpty()) list.addView(infoText(getString(R.string.no_notes)));
            for (final Models.NoteMeta m: filtered) {
                LinearLayout card = card();
                TextView t = new TextView(MainActivity.this); t.setText((m.favorite?"★ ":"") + m.title); t.setTextSize(16); t.setTextColor(Ui.palette(MainActivity.this, darkMode).onSurface); t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
                TextView p = new TextView(MainActivity.this); p.setText(m.preview==null||m.preview.isEmpty()?getString(R.string.empty_note):m.preview); p.setTextSize(12); p.setTextColor(Ui.palette(MainActivity.this, darkMode).onSurfaceVariant); p.setMaxLines(2);
                TextView meta = new TextView(MainActivity.this); meta.setText(formatDate(m.updatedAt)); meta.setTextSize(10); meta.setTextColor(Ui.palette(MainActivity.this, darkMode).outline);
                card.addView(t); card.addView(p); card.addView(meta);
                LinearLayout row = new LinearLayout(MainActivity.this); row.setOrientation(LinearLayout.HORIZONTAL);
                row.addView(smallBtn(getString(R.string.open), new Runnable(){ public void run(){ openNoteFromList(m.id); }}));
                row.addView(smallBtn(m.favorite?"Fav-":"Fav", new Runnable(){ public void run(){ toggleFavorite(m.id); showNotes(notebookId); }}));
                row.addView(smallBtn(getString(R.string.move), new Runnable(){ public void run(){ moveNoteDialog(m); }}));
                row.addView(smallBtn(getString(R.string.delete), new Runnable(){ public void run(){ deleteNoteConfirm(m); }}));
                card.addView(row);
                card.setOnClickListener(new View.OnClickListener(){ public void onClick(View v){ openNoteFromList(m.id); }});
                list.addView(card);
                Expressive.animateListItem(card, filtered.indexOf(m));
            }
        }};
        search.addTextChangedListener(new TextWatcher(){ public void beforeTextChanged(CharSequence s,int a,int b,int c){} public void onTextChanged(CharSequence s,int a,int b,int c){} public void afterTextChanged(Editable s){ searchQuery = s.toString(); reload.run(); }});
        fav.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener(){ public void onCheckedChanged(CompoundButton b, boolean isChecked){ showFavoritesOnly = isChecked; reload.run(); }});
        reload.run();
        setContent(wrap, 2); // Notlar: sağdan
    }
    private void openNote(String noteId) {
        saveNowIfDirty();
        Models.NoteDoc doc = store.loadNote(noteId);
        if (doc == null) { Toast.makeText(this, getString(R.string.note_load_failed), Toast.LENGTH_SHORT).show(); return; }
        currentDoc = doc; currentNoteId = noteId; currentNotebookId = doc.meta.notebookId;
        dirty = false;
        renderEditor();
    }

    private void renderEditor() {
        if (currentDoc == null) return;
        currentScreen = "editor";
        setToolbar(currentDoc.meta.title, viewMode ? getString(R.string.view_mode) : getString(R.string.edit_mode));

        // Tek kompakt buton: menü (kaydet/izle/dışa aktar vb. bunun içinde).
        addAction(viewMode ? getString(R.string.edit_action) : getString(R.string.done_action), new Runnable(){ public void run(){
            if (viewMode) {
                viewMode = false;
            } else {
                saveNowIfDirty();
                viewMode = true;
                Toast.makeText(MainActivity.this, getString(R.string.saved_view_mode), Toast.LENGTH_SHORT).show();
            }
            renderEditor();
        }});
        addAction("⋯", new Runnable(){ public void run(){ showNoteMenu(); }});

        LinearLayout wrap = new LinearLayout(this); wrap.setOrientation(LinearLayout.VERTICAL);
        // title + tags — izleme modunda salt okunur (kompakt üst alan, boşluk yok)
        LinearLayout top = new LinearLayout(this); top.setOrientation(LinearLayout.VERTICAL); top.setPadding(dp(12),dp(4),dp(12),dp(0));
        int fg = darkMode ? 0xFFE6E1E5 : 0xFF1C1B1F;
        int muted = darkMode ? 0xFFCAC4D0 : 0xFF49454F;
        if (viewMode) {
            TextView titleTv = new TextView(this);
            titleTv.setText(currentDoc.meta.title);
            titleTv.setTextSize(22); titleTv.setTextColor(fg);
            titleTv.setTypeface(titleTv.getTypeface(), android.graphics.Typeface.BOLD);
            titleTv.setPadding(0, dp(6), 0, dp(2));
            top.addView(titleTv);
            String tags = joinTags(currentDoc.meta.tags);
            if (!tags.isEmpty()) {
                TextView tagsTv = new TextView(this);
                tagsTv.setText(tags); tagsTv.setTextSize(13); tagsTv.setTextColor(muted);
                tagsTv.setPadding(0, 0, 0, dp(4));
                top.addView(tagsTv);
            }
        } else {
            final EditText titleEt = Ui.editText(this, getString(R.string.note_title_hint)); titleEt.setText(currentDoc.meta.title); titleEt.setTextSize(22); titleEt.setTypeface(titleEt.getTypeface(), android.graphics.Typeface.BOLD);
            titleEt.addTextChangedListener(simpleWatcher(new Runnable(){ public void run(){ currentDoc.meta.title = titleEt.getText().toString().trim().isEmpty()?getString(R.string.untitled_note):titleEt.getText().toString().trim(); scheduleSave(); }}));
            top.addView(titleEt);
            final EditText tagsEt = Ui.editText(this, getString(R.string.tags_hint)); tagsEt.setTextSize(13);
            tagsEt.setText(joinTags(currentDoc.meta.tags));
            tagsEt.addTextChangedListener(simpleWatcher(new Runnable(){ public void run(){ currentDoc.meta.tags = parseTags(tagsEt.getText().toString()); scheduleSave(); }}));
            top.addView(tagsEt);
        }
        wrap.addView(top);
        addReminderStatus(wrap);

        // Blok ekleme: tek büyük buton → 4 ana seçenek (kalabalık araç çubuğu yerine).
        if (!viewMode) {
            Ui.Palette pal = Ui.palette(this, darkMode);
            Button addBig = new Button(this);
            addBig.setText(getString(R.string.editor_add_content));
            addBig.setAllCaps(false);
            addBig.setTextSize(16);
            addBig.setTextColor(pal.onPrimaryContainer);
            addBig.setTypeface(addBig.getTypeface(), android.graphics.Typeface.BOLD);
            addBig.setBackground(Ui.rippleDrawable(this, pal.primaryContainer, pal.ripple, 20,
                    Expressive.mixColors(pal.primaryContainer, pal.primary, 0.18f), 1));
            addBig.setStateListAnimator(null);
            addBig.setPadding(dp(16), dp(14), dp(16), dp(14));
            addBig.setOnClickListener(new View.OnClickListener(){ public void onClick(View v){ showAddBlockChooser(); }});
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
            alp.leftMargin = dp(12); alp.rightMargin = dp(12); alp.topMargin = dp(6); alp.bottomMargin = dp(4);
            addBig.setLayoutParams(alp);
            wrap.addView(addBig);
        }

        final ScrollView sv = new ScrollView(this);
        final LinearLayout blocksList = new LinearLayout(this); blocksList.setOrientation(LinearLayout.VERTICAL);
        blocksList.setPadding(dp(12),dp(4),dp(12),dp(40));
        sv.addView(blocksList);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        wrap.addView(sv, slp);

        renderBlocks(blocksList);
        setContent(wrap, 3); // Not editörü: aşağıdan
    }

    private void renderBlocks(final LinearLayout blocksList) {
        BlockEditor.releaseVideoPlayback();
        blocksList.removeAllViews();
        if (currentDoc == null) return;
        for (int i=0;i<currentDoc.blocks.size();i++) {
            final int idx = i;
            final Models.Block block = currentDoc.blocks.get(i);
            View v = BlockEditor.renderBlock(this, store, block,
                new Runnable(){ public void run(){ scheduleSave(); }},
                new Runnable(){ public void run(){ confirmDeleteBlock(idx); }},
                new Runnable(){ public void run(){ moveBlock(idx, -1); }},
                new Runnable(){ public void run(){ moveBlock(idx, 1); }},
                advancedMode, viewMode,
                new Runnable(){ public void run(){ renderBlocks(blocksList); }}, audioController, pdfOpener);
            blocksList.addView(v);
            Expressive.animateListItem(v, i);
        }
        if (currentDoc.blocks.isEmpty()) {
            blocksList.addView(infoText(viewMode ? getString(R.string.empty_note_view) : getString(R.string.empty_note_edit)));
        }
    }

    /** 4 büyük seçenekli içerik ekleme paneli (metin / tablo / görsel / daha fazlası). */
    private void showAddBlockChooser() {
        if (currentDoc == null || viewMode) return;
        if (!advancedMode) {
            showSimpleAddBlockChooser();
            return;
        }
        Ui.Palette pal = Ui.palette(this, darkMode);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(20), dp(20), dp(12));
        panel.setBackgroundColor(pal.surface);

        TextView title = Ui.title(this, getString(R.string.add_content_title), darkMode);
        title.setPadding(0,0,0,dp(6));
        panel.addView(title);
        TextView hint = Ui.subtitle(this, getString(R.string.add_content_question), darkMode);
        hint.setPadding(0,0,0,dp(14));
        panel.addView(hint);

        final AlertDialog[] dlg = new AlertDialog[1];

        LinearLayout row1 = new LinearLayout(this); row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.addView(bigAddChoice(pal, "📝", getString(R.string.block_paragraph), getString(R.string.text_subtitle), new Runnable(){ public void run(){ if(dlg[0]!=null) dlg[0].dismiss(); addBlock(BlockRegistry.PARAGRAPH); }}));
        row1.addView(spaceH());
        row1.addView(bigAddChoice(pal, "📊", getString(R.string.block_table), getString(R.string.table_subtitle), new Runnable(){ public void run(){ if(dlg[0]!=null) dlg[0].dismiss(); addBlock(BlockRegistry.TABLE); }}));
        panel.addView(row1);

        LinearLayout row2 = new LinearLayout(this); row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2.topMargin = dp(10); row2.setLayoutParams(r2);
        row2.addView(bigAddChoice(pal, "🎬", getString(R.string.photo_video), getString(R.string.photo_video_subtitle), new Runnable(){ public void run(){ if(dlg[0]!=null) dlg[0].dismiss(); pickImage(); }}));
        row2.addView(spaceH());
        row2.addView(bigAddChoice(pal, "➕", getString(R.string.other), getString(R.string.other_subtitle), new Runnable(){ public void run(){ if(dlg[0]!=null) dlg[0].dismiss(); showMoreBlockTypes(); }}));
        panel.addView(row2);

        dlg[0] = Ui.dialogBuilder(this).setView(panel).create();
        dlg[0].show();
    }

    private void showSimpleAddBlockChooser() {
        Ui.Palette pal = Ui.palette(this, darkMode);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20), dp(20), dp(20), dp(12));
        panel.setBackgroundColor(pal.surface);

        TextView title = Ui.title(this, getString(R.string.add_content_title), darkMode);
        title.setPadding(0, 0, 0, dp(6));
        panel.addView(title);
        TextView hint = Ui.subtitle(this, getString(R.string.simple_mode_hint), darkMode);
        hint.setPadding(0, 0, 0, dp(14));
        panel.addView(hint);

        String[] icons = {"H", "T", "L", "N", "Y", "A"};
        String[] labels = {getString(R.string.block_heading), getString(R.string.block_paragraph), getString(R.string.block_bullets), getString(R.string.block_numbered), getString(R.string.block_todo), getString(R.string.block_quote)};
        String[] types = {BlockRegistry.HEADING, BlockRegistry.PARAGRAPH, BlockRegistry.BULLETS,
                BlockRegistry.NUMBERED, BlockRegistry.TODO, BlockRegistry.QUOTE};
        final AlertDialog[] dlg = new AlertDialog[1];
        for (int r = 0; r < 3; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (r > 0) rowLp.topMargin = dp(10);
            row.setLayoutParams(rowLp);
            for (int c = 0; c < 2; c++) {
                final int index = r * 2 + c;
                final String type = types[index];
                row.addView(bigAddChoice(pal, icons[index], labels[index], getString(R.string.basic_block), new Runnable() {
                    public void run() {
                        if (dlg[0] != null) dlg[0].dismiss();
                        addBlock(type);
                    }
                }));
                if (c == 0) row.addView(spaceH());
            }
            panel.addView(row);
        }
        dlg[0] = Ui.dialogBuilder(this).setView(panel).create();
        dlg[0].show();
    }

    private View bigAddChoice(Ui.Palette pal, String icon, String label, String sub, final Runnable action) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(10), dp(18), dp(10), dp(18));
        card.setBackground(Ui.rippleDrawable(this, pal.surfaceContainerHigh, pal.ripple, 20,
                Expressive.mixColors(pal.surfaceContainerHigh, pal.outlineVariant, 0.35f), 1));
        card.setClickable(true);
        card.setOnClickListener(new View.OnClickListener(){ public void onClick(View v){ action.run(); }});
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(120), 1f);
        card.setLayoutParams(lp);
        TextView ic = new TextView(this); ic.setText(icon); ic.setTextSize(28); ic.setGravity(Gravity.CENTER_HORIZONTAL);
        card.addView(ic);
        TextView t = new TextView(this); t.setText(label); t.setTextSize(16); t.setTextColor(pal.onSurface);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD); t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setPadding(0, dp(8), 0, dp(2)); card.addView(t);
        TextView s = new TextView(this); s.setText(sub); s.setTextSize(11); s.setTextColor(pal.onSurfaceVariant); s.setGravity(Gravity.CENTER_HORIZONTAL);
        card.addView(s);
        return card;
    }

    private View spaceH() { View v = new View(this); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(10),1); v.setLayoutParams(lp); return v; }

    private void showMoreBlockTypes() {
        List<BlockRegistry.Definition> definitions = new ArrayList<BlockRegistry.Definition>();
        for (BlockRegistry.Definition definition : BlockRegistry.more()) {
            if (advancedMode || BlockRegistry.isSimpleType(definition.id)) {
                definitions.add(definition);
            }
        }
        if (definitions.isEmpty()) return;
        final String[] labels = new String[definitions.size()];
        final String[] types = new String[definitions.size()];
        for (int i = 0; i < definitions.size(); i++) {
            labels[i] = BlockRegistry.label(this, definitions.get(i).id);
            types[i] = definitions.get(i).id;
        }
        Ui.dialogBuilder(this).setTitle("Diğer içerik türleri").setItems(labels, new android.content.DialogInterface.OnClickListener(){ public void onClick(android.content.DialogInterface d,int which){
            if (BlockRegistry.AUDIO.equals(types[which])) showAudioSourceChooser();
            else if (BlockRegistry.PDF.equals(types[which])) pickPdf();
            else addBlock(types[which]);
        }}).show();
    }

    private void addBlock(String type) {
        if (viewMode || currentDoc == null) return;
        if (!advancedMode && !BlockRegistry.isSimpleType(type)) {
            toast("Bu blok kapsamlı modda kullanılabilir");
            return;
        }
        currentDoc.blocks.add(BlockRegistry.create(type));
        dirty = true;
        renderEditor();
    }

    private void showAudioSourceChooser() {
        Ui.dialogBuilder(this).setTitle("Ses ekle")
            .setItems(new String[]{"Ses kaydet", "Dosyadan ekle"}, new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface d, int which) {
                    if (which == 0) addBlock(BlockRegistry.AUDIO);
                    else pickAudio();
                }
            }).show();
    }

    private void onAudioNoteChanged(Models.NoteDoc note) {
        if (note == null) return;
        if (currentDoc == note) {
            dirty = true;
            scheduleSave();
        } else {
            store.saveNote(note);
        }
    }

    private void pickAudio() {
        if (viewMode || currentDoc == null) return;
        if (!advancedMode) { toast("Ses ekleme kapsamlı modda kullanılabilir"); return; }
        pendingAudioNoteId = currentDoc.meta.id;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*", "application/ogg", "application/x-ogg",
                "application/flac", "application/x-flac", "application/opus", "application/mp4"});
        try {
            startActivityForResult(intent, REQ_PICK_AUDIO);
        } catch (ActivityNotFoundException | SecurityException e) {
            Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
            fallback.addCategory(Intent.CATEGORY_OPENABLE);
            fallback.setType("*/*");
            try {
                startActivityForResult(fallback, REQ_PICK_AUDIO);
            } catch (ActivityNotFoundException | SecurityException fallbackError) {
                toast("Ses seçici açılamadı");
            }
        }
    }

    private void handlePickedAudio(Uri uri, int flags) throws Exception {
        final String noteId = pendingAudioNoteId;
        pendingAudioNoteId = null;
        if (noteId == null) {
            toast("Ses eklenecek not bulunamadı");
            return;
        }
        String mime = getContentResolver().getType(uri);
        String displayName = queryDisplayName(uri);
        final String extension = extForAudio(mime, displayName);
        if (mime != null && !isAudioMime(mime) && !"application/octet-stream".equals(mime)
                && !isAudioExtension(extension)) {
            throw new IOException("Seçilen dosya ses dosyası değil");
        }
        takePersistableReadPermission(uri, flags);
        new Thread(new Runnable() {
            public void run() {
                File copied;
                try {
                    copied = copyUriToTemp(uri, extension);
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        public void run() { toast("Ses dosyası kopyalanamadı: " + e.getMessage()); }
                    });
                    return;
                }
                final File temp = copied;
                handler.post(new Runnable() {
                    public void run() {
                        if (destroyed || isFinishing()) {
                            store.discardAttachment(temp);
                            return;
                        }
                        audioController.validateAudioDetailed(temp, new MediaInspector.ValidationCallback() {
                            @Override public void onValid(MediaInspector.Info info) {
                                if (destroyed || isFinishing()) {
                                    store.discardAttachment(temp);
                                    return;
                                }
                                File committed;
                                try {
                                    committed = store.commitAttachment(temp);
                                } catch (Exception e) {
                                    store.discardAttachment(temp);
                                    toast("Ses dosyası kalıcı yapılamadı: " + e.getMessage());
                                    return;
                                }
                                info.file = committed;
                                Models.NoteDoc doc = currentDoc != null && noteId.equals(currentDoc.meta.id)
                                        ? currentDoc : store.loadNote(noteId);
                                if (doc == null) {
                                    store.discardAttachment(committed);
                                    toast("Not bulunamadı; ses dosyası eklenmedi");
                                    return;
                                }
                                Models.Block block = BlockRegistry.create(BlockRegistry.AUDIO);
                                try {
                                    block.data.put("name", committed.getName());
                                    block.data.put("duration", info.durationMs);
                                    block.data.put("source", "file");
                                    block.data.put("media", info.toJson());
                                    block.data.put("container", info.container);
                                    block.data.put("codecSummary", info.codecSummary());
                                } catch (Exception ignored) {}
                                doc.blocks.add(block);
                                onAudioNoteChanged(doc);
                                if (currentDoc == doc) renderEditor();
                                toast("Ses dosyası eklendi: " + info.container);
                            }
                            @Override public void onInvalid(String message) {
                                store.discardAttachment(temp);
                                if (!destroyed && !isFinishing() && !MediaInspector.CANCELLED.equals(message)) toast(message);
                            }
                        });
                    }
                });
            }
        }).start();
    }

    private File copyUriToTemp(Uri uri, String extension) throws IOException {
        InputStream in = getContentResolver().openInputStream(uri);
        if (in == null) throw new IOException("Dosya açılamadı");
        try {
            return store.writeAttachmentTemp(in, extension);
        } finally {
            try { in.close(); } catch (Exception ignored) {}
        }
    }

    private void pickPdf() {
        if (viewMode || currentDoc == null) return;
        if (!advancedMode) { toast("PDF ekleme kapsamlı modda kullanılabilir"); return; }
        pendingPdfNoteId = currentDoc.meta.id;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/pdf"});
        try {
            startActivityForResult(intent, REQ_PICK_PDF);
        } catch (ActivityNotFoundException | SecurityException e) {
            Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
            fallback.addCategory(Intent.CATEGORY_OPENABLE);
            fallback.setType("*/*");
            try {
                startActivityForResult(fallback, REQ_PICK_PDF);
            } catch (ActivityNotFoundException | SecurityException fallbackError) {
                toast("PDF seçici açılamadı");
            }
        }
    }

    private void handlePickedPdf(final Uri uri, int flags) {
        final String noteId = pendingPdfNoteId;
        pendingPdfNoteId = null;
        if (noteId == null) {
            toast("PDF eklenecek not bulunamadı");
            return;
        }
        String mime = getContentResolver().getType(uri);
        String displayName = queryDisplayName(uri);
        String extension = extensionOf(displayName);
        boolean pdfMime = mime != null && ("application/pdf".equals(mime) || "application/x-pdf".equals(mime));
        if (mime != null && !pdfMime && !"pdf".equals(extension) && !"application/octet-stream".equals(mime)) {
            toast("Seçilen dosya PDF değil");
            return;
        }
        takePersistableReadPermission(uri, flags);
        final File[] imported = new File[1];
        new Thread(new Runnable() {
            public void run() {
                try {
                    InputStream in = getContentResolver().openInputStream(uri);
                    if (in == null) throw new IOException("PDF dosyası açılamadı");
                    try {
                        imported[0] = store.importAttachment(in, "pdf");
                    } finally {
                        try { in.close(); } catch (Exception ignored) {}
                    }
                    final int pages = PdfExport.getPageCount(imported[0]);
                    if (pages <= 0) throw new IOException("PDF'de sayfa bulunamadı");
                    handler.post(new Runnable() {
                        public void run() {
                            Models.NoteDoc doc = currentDoc != null && noteId.equals(currentDoc.meta.id)
                                    ? currentDoc : store.loadNote(noteId);
                            if (doc == null) {
                                store.discardAttachment(imported[0]);
                                toast("Not bulunamadı; PDF eklenmedi");
                                return;
                            }
                            Models.Block block = BlockRegistry.create(BlockRegistry.PDF);
                            try {
                                block.data.put("name", imported[0].getName());
                                block.data.put("pageCount", pages);
                                block.data.put("caption", "");
                                block.data.put("source", "file");
                            } catch (Exception ignored) {}
                            doc.blocks.add(block);
                            if (currentDoc == doc) {
                                dirty = true;
                                scheduleSave();
                                renderEditor();
                            } else {
                                store.saveNote(doc);
                            }
                            toast("PDF eklendi: " + pages + " sayfa");
                        }
                    });
                } catch (final Exception e) {
                    if (imported[0] != null) store.discardAttachment(imported[0]);
                    handler.post(new Runnable() {
                        public void run() {
                            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                            toast("PDF eklenemedi: " + message);
                        }
                    });
                }
            }
        }).start();
    }

    private void openPdfViewer(final Models.Block block) {
        if (block == null || currentDoc == null) return;
        final Models.NoteDoc note = currentDoc;
        File file = store.attachmentFile(BlockRegistry.attachmentName(block));
        if (!file.exists()) {
            toast("PDF dosyası bulunamadı");
            return;
        }
        if (pdfViewer != null) pdfViewer.dismiss();
        pdfViewer = new PdfViewer(this, store, block, advancedMode && !viewMode, new PdfViewer.Callback() {
            public void onChanged() { onPdfBlockChanged(note, block); }
            public void onExport(Models.Block pdfBlock) {
                startAnnotatedPdfExport(note.meta.id, pdfBlock);
            }
            public void onDismiss() {
                if (currentDoc != null && "editor".equals(currentScreen)
                        && note.meta.id.equals(currentDoc.meta.id)) {
                    if (pdfViewerClosing) pdfViewerNeedsRefresh = true;
                    else if (!isFinishing() && !isDestroyed()) renderEditor();
                }
            }
        });
        pdfViewer.show();
    }

    private void onPdfBlockChanged(Models.NoteDoc original, Models.Block changed) {
        if (original == null || changed == null) return;
        Models.NoteDoc targetDoc = currentDoc;
        if (targetDoc == null || !original.meta.id.equals(targetDoc.meta.id)) {
            targetDoc = store.loadNote(original.meta.id);
        }
        if (targetDoc == null) return;
        Models.Block target = null;
        for (Models.Block block : targetDoc.blocks) {
            if (changed.id.equals(block.id)) {
                target = block;
                break;
            }
        }
        if (target != null && target != changed) {
            try {
                JSONArray annotations = changed.data.optJSONArray("annotations");
                target.data.put("annotations", annotations == null ? new JSONArray() : annotations);
                target.data.put("pageCount", changed.data.optInt("pageCount", 0));
            } catch (Exception ignored) {}
        }
        if (currentDoc != null && original.meta.id.equals(currentDoc.meta.id)) {
            dirty = true;
            saveNowIfDirty();
        } else {
            store.saveNote(targetDoc);
        }
    }

    private void startAnnotatedPdfExport(String noteId, Models.Block block) {
        if (block == null || BlockRegistry.attachmentName(block).isEmpty()) return;
        saveNowIfDirty();
        pendingPdfExportNoteId = noteId;
        pendingPdfExportBlockId = block.id;
        try {
            createDoc("application/pdf", safeName(noteId) + "-aciklamali.pdf", REQ_EXPORT_ANNOTATED_PDF);
        } catch (Exception e) {
            pendingPdfExportNoteId = null;
            pendingPdfExportBlockId = null;
            toast("PDF dışa aktarma penceresi açılamadı");
        }
    }

    private void exportAnnotatedPdf(final Uri uri) {
        final String noteId = pendingPdfExportNoteId;
        final String blockId = pendingPdfExportBlockId;
        pendingPdfExportNoteId = null;
        pendingPdfExportBlockId = null;
        if (noteId == null || blockId == null) {
            toast("PDF dışa aktarma bilgileri bulunamadı");
            return;
        }
        new Thread(new Runnable() {
            public void run() {
                OutputStream output = null;
                File temp = null;
                try {
                    Models.NoteDoc doc = store.loadNote(noteId);
                    Models.Block selected = null;
                    if (doc != null) {
                        for (Models.Block block : doc.blocks) {
                            if (blockId.equals(block.id) && BlockRegistry.PDF.equals(block.type)) {
                                selected = block;
                                break;
                            }
                        }
                    }
                    if (selected == null) throw new IOException("PDF bloğu bulunamadı");
                    File file = store.attachmentFile(BlockRegistry.attachmentName(selected));
                    if (!file.exists()) throw new IOException("PDF dosyası bulunamadı");
                    JSONArray copy = new JSONArray();
                    JSONArray source = selected.data.optJSONArray("annotations");
                    if (source != null) copy = new JSONArray(source.toString());
                    temp = File.createTempFile("mine_pdf_", ".pdf", getCacheDir());
                    output = new FileOutputStream(temp);
                    PdfExport.exportAnnotated(file, copy, output);
                    output.close();
                    output = null;
                    commitExport(temp, uri);
                    handler.post(new Runnable() {
                        public void run() { toast("Açıklamalı PDF dışa aktarıldı"); }
                    });
                } catch (final Exception e) {
                    pdfExportError(e);
                } catch (final OutOfMemoryError e) {
                    pdfExportError(new IOException("PDF çok büyük; bellek yetmedi"));
                } finally {
                    if (output != null) {
                        try { output.close(); } catch (Exception ignored) {}
                    }
                    if (temp != null) temp.delete();
                }
            }
        }).start();
    }

    private void pdfExportError(final Throwable error) {
        handler.post(new Runnable() {
            public void run() {
                String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
                toast("Açıklamalı PDF oluşturulamadı: " + message);
            }
        });
    }

    private String queryDisplayName(Uri uri) {
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        } catch (Exception ignored) {} finally {
            if (cursor != null) cursor.close();
        }
        return null;
    }

    private static String extForAudio(String mime, String displayName) {
        String name = displayName == null ? "" : displayName.toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        if (dot >= 0 && dot + 1 < name.length()) {
            String ext = name.substring(dot + 1).replaceAll("[^a-z0-9]", "");
            if (isAudioExtension(ext)) return ext;
        }
        if (mime != null) {
            String sub = mime.toLowerCase(Locale.ROOT);
            if (sub.contains("mpeg") || sub.contains("mp3")) return "mp3";
            if (sub.contains("mp4") || sub.contains("m4a") || sub.contains("latm")) return "m4a";
            if (sub.contains("wav")) return "wav";
            if (sub.contains("opus")) return "opus";
            if (sub.contains("flac")) return "flac";
            if (sub.contains("vorbis") || sub.contains("ogg")) return "ogg";
            if (sub.contains("aac")) return "aac";
            if (sub.contains("amr")) return "amr";
            if (sub.contains("eac3")) return "eac3";
            if (sub.contains("ac3")) return "ac3";
            if (sub.contains("dts")) return "dts";
        }
        return "audio";
    }

    private static boolean isAudioMime(String mime) {
        String value = mime.toLowerCase(Locale.ROOT);
        if (value.startsWith("audio/midi") || value.startsWith("audio/x-midi")) return false;
        return value.startsWith("audio/") || "application/ogg".equals(value)
                || "application/x-ogg".equals(value) || "application/x-flac".equals(value)
                || "application/flac".equals(value) || "application/opus".equals(value)
                || "application/mp4".equals(value);
    }

    private static boolean isAudioExtension(String ext) {
        return "mp3".equals(ext) || "mp2".equals(ext) || "m4a".equals(ext) || "aac".equals(ext)
                || "wav".equals(ext) || "wave".equals(ext) || "ogg".equals(ext) || "oga".equals(ext)
                || "opus".equals(ext) || "weba".equals(ext) || "flac".equals(ext)
                || "3gp".equals(ext) || "3g2".equals(ext) || "amr".equals(ext) || "awb".equals(ext)
                || "webm".equals(ext) || "ac3".equals(ext) || "eac3".equals(ext)
                || "dts".equals(ext) || "mka".equals(ext);
    }

    private void takePersistableReadPermission(Uri uri, int flags) {
        try {
            if ((flags & Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) == 0) return;
            int readFlag = flags & Intent.FLAG_GRANT_READ_URI_PERMISSION;
            if (readFlag != 0) getContentResolver().takePersistableUriPermission(uri, readFlag);
        } catch (Exception ignored) {
            // Kalıcı özel kopya zaten saklandığı için URI izni zorunlu değildir.
        }
    }

    private void confirmDeleteBlock(final int idx) {
        if (viewMode || currentDoc == null || idx < 0 || idx >= currentDoc.blocks.size()) return;
        if (audioController != null && audioController.isRecording(currentDoc.blocks.get(idx))) {
            toast("Önce kaydı durdurun veya vazgeçin");
            return;
        }
        Ui.dialogBuilder(this).setTitle("Bloğu sil").setMessage("Bu blok silinsin mi?")
            .setPositiveButton(getString(R.string.common_delete), new android.content.DialogInterface.OnClickListener(){ public void onClick(android.content.DialogInterface d,int w){ if (idx>=0 && idx<currentDoc.blocks.size()){ currentDoc.blocks.remove(idx); dirty=true; saveNowIfDirty(); store.cleanupOrphanAttachments(); renderEditor(); } }})
            .setNegativeButton(getString(R.string.common_cancel), null).show();
    }

    private void moveBlock(int idx, int delta) {
        if (viewMode || currentDoc == null) return;
        int n = idx + delta;
        if (idx < 0 || idx >= currentDoc.blocks.size() || n < 0 || n >= currentDoc.blocks.size()) return;
        Models.Block b = currentDoc.blocks.remove(idx);
        currentDoc.blocks.add(n, b);
        dirty = true; renderEditor();
    }

    private void addReminderStatus(LinearLayout parent) {
        if (currentDoc == null) return;
        List<Reminder> reminders = store.reminders().listForNote(currentDoc.meta.id);
        if (reminders.isEmpty()) return;
        StringBuilder text = new StringBuilder(getString(reminders.size() == 1 ? R.string.reminders_status_count_one : R.string.reminders_status_count, reminders.size()));
        Reminder next = null;
        long now = System.currentTimeMillis();
        for (Reminder reminder : reminders) {
            if (reminder.enabled && reminder.triggerAt >= now && (next == null || reminder.triggerAt < next.triggerAt)) next = reminder;
        }
        if (next != null) text.append(" • ").append(getString(R.string.reminders_next))
                .append(" ").append(ReminderDialog.formatDateTime(this, next.triggerAt));
        TextView status = Ui.label(this, text.toString(), darkMode);
        status.setTextColor(Ui.palette(this, darkMode).primary);
        status.setPadding(dp(12), dp(2), dp(12), dp(4));
        status.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showNoteReminders(); }
        });
        parent.addView(status);
    }

    private void showNoteReminders() {
        if (currentDoc == null) return;
        final String noteId = currentDoc.meta.id;
        final List<Reminder> reminders = store.reminders().listForNote(noteId);
        if (reminders.isEmpty()) {
            ReminderDialog.showForNote(this, store, noteId, null, new Runnable() {
                public void run() { renderEditor(); }
            });
            return;
        }
        String[] items = new String[reminders.size() + 1];
        for (int i = 0; i < reminders.size(); i++) {
            Reminder reminder = reminders.get(i);
            items[i] = reminder.title + " • " + ReminderDialog.formatDateTime(this, reminder.triggerAt);
        }
        items[reminders.size()] = getString(R.string.reminders_add_another);
        Ui.dialogBuilder(this).setTitle(getString(R.string.reminders_manage)).setItems(items,
                new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        if (which == reminders.size()) {
                            ReminderDialog.showForNote(MainActivity.this, store, noteId, null, new Runnable() {
                                public void run() { renderEditor(); }
                            });
                        } else if (which >= 0 && which < reminders.size()) {
                            ReminderDialog.showForNote(MainActivity.this, store, noteId, reminders.get(which), new Runnable() {
                                public void run() { renderEditor(); }
                            });
                        }
                    }
                }).show();
    }

    private void openReminderManager() {
        startActivity(new Intent(this, ReminderActivity.class));
    }

    private void showNoteMenu() {
        if (currentDoc == null) return;
        // Tüm not işlemleri tek menüde (üstteki kocaman boşluğu kaplayan butonlar yerine).
        java.util.ArrayList<String> items = new java.util.ArrayList<String>();
        items.add(viewMode ? "Düzenlemeye geç" : "Kaydet ve izleme moduna geç");
        items.add("Kaydet");
        items.add("Yeniden adlandır");
        items.add("Etiket düzenle");
        items.add("Favori değiştir");
        items.add("Deftere taşı");
        items.add("Yazım denetimi");
        items.add("Önerileri uygula");
        items.add("Dışa aktar...");
        items.add("Widget'a ekle/çıkar");
        items.add("Notu sil");
        items.add(getString(R.string.reminders_manage));
        final String[] arr = items.toArray(new String[0]);
        Ui.dialogBuilder(this).setTitle("Not seçenekleri").setItems(arr, new android.content.DialogInterface.OnClickListener(){ public void onClick(android.content.DialogInterface d,int which){
            if (currentDoc == null) return;
            String sel = arr[which];
            if (sel.startsWith("Düzenlemeye geç")) { viewMode=false; renderEditor(); }
            else if (sel.startsWith("Kaydet ve izleme")) { saveNowIfDirty(); viewMode=true; renderEditor(); Toast.makeText(MainActivity.this,"Kaydedildi",Toast.LENGTH_SHORT).show(); }
            else if (sel.equals("Kaydet")) { saveNowIfDirty(); Toast.makeText(MainActivity.this,"Kaydedildi",Toast.LENGTH_SHORT).show(); }
            else if (sel.equals("Yeniden adlandır")) { promptRenameNote(); }
            else if (sel.equals("Etiket düzenle")) { promptEditTags(); }
            else if (sel.equals("Favori değiştir")) { toggleFavorite(currentDoc.meta.id); openNote(currentDoc.meta.id); }
            else if (sel.equals("Deftere taşı")) { moveNoteDialog(currentDoc.meta); }
            else if (sel.equals("Yazım denetimi")) { showSpellCheck(); }
            else if (sel.equals("Önerileri uygula")) { applySpellFixes(); }
            else if (sel.equals("Dışa aktar...")) { showExportMenu(currentDoc.meta.id); }
            else if (sel.equals("Widget'a ekle/çıkar")) { toggleWidgetSelection(currentDoc.meta.id); }
            else if (sel.equals("Notu sil")) { deleteNoteConfirm(currentDoc.meta); }
            else if (sel.equals(getString(R.string.reminders_manage))) { showNoteReminders(); }
        }}).show();
    }
    private String notePlainText() {
        if (currentDoc == null) return "";
        StringBuilder sb = new StringBuilder();
        for (Models.Block b: currentDoc.blocks) sb.append(BlockRegistry.plainText(b));
        return sb.toString();
    }
    private void showSpellCheck() {
        String report = SpellCheck.summarize(notePlainText());
        Dialogs.info(this, "Yazım denetimi (çevrimdışı)", report);
    }
    private void applySpellFixes() {
        if (currentDoc == null) return;
        Ui.dialogBuilder(this).setTitle("Güvenli düzeltmeleri uygula")
            .setMessage("Boşluk ve noktalama gibi güvenli düzeltmeler uygulanacak. Türkçe karakter dönüşümü yapılmaz. Devam edilsin mi?")
            .setPositiveButton("Uygula", new android.content.DialogInterface.OnClickListener(){ public void onClick(android.content.DialogInterface d,int w){
                for (Models.Block b: currentDoc.blocks) {
                    if (BlockRegistry.hasText(b)) {
                        try { b.data.put("text", SpellCheck.applySafeFixes(b.data.optString("text",""))); } catch(Exception e){}
                    }
                    JSONArray items = b.data.optJSONArray("items");
                    if (items != null) for(int i=0;i<items.length();i++) {
                        Object it=items.opt(i);
                        try {
                            if (it instanceof JSONObject) { JSONObject o=(JSONObject)it; o.put("text", SpellCheck.applySafeFixes(o.optString("text",""))); }
                            else items.put(i, SpellCheck.applySafeFixes(String.valueOf(it)));
                        } catch(Exception e){}
                    }
                }
                dirty=true; saveNowIfDirty(); renderEditor(); toast("Güvenli yazım düzeltmeleri uygulandı");
            }}).setNegativeButton(getString(R.string.common_cancel), null).show();
    }

    // --- Widgets ---
    private void toggleWidgetSelection(String noteId) {
        boolean added = NotesWidgetProvider.toggle(this, noteId);
        Toast.makeText(this, added ? getString(R.string.widget_added) : getString(R.string.widget_removed), Toast.LENGTH_SHORT).show();
        refreshWidgets();
    }
    private void refreshWidgets() {
        NotesWidgetProvider.refresh(this);
        NotebooksWidgetProvider.refresh(this);
    }
    /** Listeden/widget'tan açılan notlar izleme modunda başlar; düzenlemeye köşedeki düğmeyle geçilir. */
    private void openNoteFromList(String noteId) {
        viewMode = true;
        openNote(noteId);
    }

    // --- CRUD helpers ---
    private void promptNewNotebook() {
        final EditText et = Ui.editText(this, getString(R.string.notebook_name_hint));
        Ui.dialogBuilder(this).setTitle(getString(R.string.new_notebook_title)).setView(pad(et)).setPositiveButton(getString(R.string.create), new android.content.DialogInterface.OnClickListener(){ public void onClick(android.content.DialogInterface d,int w){ store.addNotebook(et.getText().toString()); showNotebooks(); }}).setNegativeButton(getString(R.string.common_cancel),null).show();
    }
    private void renameNotebook(final Models.Notebook nb) {
        final EditText et = Ui.editText(this, getString(R.string.notebook_name_hint)); et.setText(nb.name);
        Ui.dialogBuilder(this).setTitle(getString(R.string.rename_notebook)).setView(pad(et)).setPositiveButton(getString(R.string.common_save), new android.content.DialogInterface.OnClickListener(){ public void onClick(android.content.DialogInterface d,int w){ store.renameNotebook(nb.id, et.getText().toString().trim().isEmpty()?nb.name:et.getText().toString().trim()); showNotebooks(); }}).setNegativeButton(getString(R.string.common_cancel),null).show();
    }
    private void deleteNotebook(final Models.Notebook nb) {
        Ui.dialogBuilder(this).setTitle(getString(R.string.delete_notebook_title)).setMessage(getString(R.string.delete_notebook_message, nb.name))
            .setPositiveButton(getString(R.string.common_delete), new android.content.DialogInterface.OnClickListener(){ public void onClick(android.content.DialogInterface d,int w){ store.deleteNotebook(nb.id); showNotebooks(); }})
            .setNegativeButton(getString(R.string.common_cancel), null).show();
    }
    private void createNote(String notebookId) {
        if (notebookId == null) { List<Models.Notebook> nbs=store.listNotebooks(); if(nbs.isEmpty()) return; notebookId=nbs.get(0).id; }
        Models.NoteDoc doc = store.createNote(notebookId, getString(R.string.new_note_title));
        viewMode = false; // yeni not doğrudan düzenleme modunda açılır
        openNote(doc.meta.id);
    }
    private void promptRenameNote() {
        if (currentDoc == null) return;
        final EditText et = Ui.editText(this, getString(R.string.note_title_hint)); et.setText(currentDoc.meta.title);
        Ui.dialogBuilder(this).setTitle(getString(R.string.rename_note_title)).setView(pad(et)).setPositiveButton(getString(R.string.common_save), new android.content.DialogInterface.OnClickListener(){ public void onClick(android.content.DialogInterface d,int w){ currentDoc.meta.title = et.getText().toString().trim().isEmpty()?currentDoc.meta.title:et.getText().toString().trim(); dirty=true; saveNowIfDirty(); renderEditor(); }}).setNegativeButton(getString(R.string.common_cancel),null).show();
    }
    private void promptEditTags() {
        if (currentDoc == null) return;
        final EditText et = Ui.editText(this, getString(R.string.tags_hint_example)); et.setText(joinTags(currentDoc.meta.tags));
        Ui.dialogBuilder(this).setTitle(getString(R.string.tags_title)).setView(pad(et)).setPositiveButton(getString(R.string.common_save), new android.content.DialogInterface.OnClickListener(){ public void onClick(android.content.DialogInterface d,int w){ currentDoc.meta.tags = parseTags(et.getText().toString()); dirty=true; saveNowIfDirty(); renderEditor(); }}).setNegativeButton(getString(R.string.common_cancel),null).show();
    }
    private void toggleFavorite(String noteId) {
        Models.NoteDoc d = store.loadNote(noteId); if (d==null) return; d.meta.favorite = !d.meta.favorite; store.saveNote(d);
        if (currentDoc != null && currentDoc.meta.id.equals(noteId)) currentDoc.meta.favorite = d.meta.favorite;
    }
    private void moveNoteDialog(final Models.NoteMeta m) {
        final List<Models.Notebook> nbs = store.listNotebooks();
        String[] names = new String[nbs.size()];
        for (int i=0;i<nbs.size();i++) names[i]=nbs.get(i).name;
        Ui.dialogBuilder(this).setTitle(getString(R.string.move_to_notebook)).setItems(names, new android.content.DialogInterface.OnClickListener(){ public void onClick(android.content.DialogInterface d,int which){ store.moveNote(m.id, nbs.get(which).id); if (currentDoc!=null && currentDoc.meta.id.equals(m.id)) { currentDoc.meta.notebookId=nbs.get(which).id; currentNotebookId=nbs.get(which).id; } showNotes(currentNotebookId!=null?currentNotebookId:nbs.get(which).id); }}).show();
    }
    private void deleteNoteConfirm(final Models.NoteMeta m) {
        Ui.dialogBuilder(this).setTitle(getString(R.string.move_to_trash_title))
            .setMessage(getString(R.string.move_to_trash_message, m.title))
            .setPositiveButton(getString(R.string.move_action), new android.content.DialogInterface.OnClickListener(){ public void onClick(android.content.DialogInterface d,int w){
                store.moveToTrash(m.id);
                if (currentDoc!=null && currentDoc.meta.id.equals(m.id)) { currentDoc=null; currentNoteId=null; }
                refreshWidgets();
                showNotes(m.notebookId);
                toast(getString(R.string.note_moved_trash));
            }})
            .setNegativeButton(getString(R.string.common_cancel), null).show();
    }

    private void showTrash() {
        saveNowIfDirty();
        currentDoc = null; currentNoteId = null; currentNotebookId = null; currentScreen = "trash";
        setToolbar(getString(R.string.trash_title), getString(R.string.trash_subtitle));
        final List<Models.NoteMeta> trashed = store.listTrashedNotes();
        if (!trashed.isEmpty()) {
            addAction(getString(R.string.clear_trash), new Runnable(){ public void run(){
                Ui.dialogBuilder(MainActivity.this)
                    .setTitle(getString(R.string.clear_trash_title))
                    .setMessage(getString(R.string.clear_trash_message))
                    .setPositiveButton(getString(R.string.delete_permanently), new android.content.DialogInterface.OnClickListener(){ public void onClick(android.content.DialogInterface d, int w){
                        int n = store.emptyTrash();
                        toast(I18n.noteCount(MainActivity.this, n) + " • " + getString(R.string.note_deleted_permanently));
                        showTrash();
                    }})
                    .setNegativeButton(getString(R.string.common_cancel), null).show();
            }});
        }

        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(12), dp(12), dp(12), dp(24));
        if (trashed.isEmpty()) {
            list.addView(infoText(getString(R.string.trash_empty)));
        }
        long now = System.currentTimeMillis();
        for (final Models.NoteMeta m : trashed) {
            LinearLayout card = card();
            TextView t = new TextView(this); t.setText(m.title); t.setTextSize(16); t.setTextColor(Ui.palette(this, darkMode).onSurface); t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
            long remMs = Math.max(0L, Store.TRASH_RETENTION_MS - (now - m.deletedAt));
            int remDays = (int) Math.ceil(remMs / (24.0 * 60.0 * 60.0 * 1000.0));
            TextView meta = new TextView(this); meta.setText(getString(R.string.trash_days_left, formatDate(m.deletedAt), remDays));
            meta.setTextSize(11); meta.setTextColor(Ui.palette(this, darkMode).onSurfaceVariant);
            card.addView(t); card.addView(meta);
            LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
            row.addView(smallBtn(getString(R.string.restore), new Runnable(){ public void run(){
                if (store.restoreFromTrash(m.id)) toast(getString(R.string.note_restored));
                refreshWidgets();
                showTrash();
            }}));
            row.addView(smallBtn(getString(R.string.delete_permanently), new Runnable(){ public void run(){
                Ui.dialogBuilder(MainActivity.this)
                    .setTitle(getString(R.string.delete_permanently_title))
                    .setMessage(getString(R.string.delete_permanently_message, m.title))
                    .setPositiveButton(getString(R.string.common_delete), new android.content.DialogInterface.OnClickListener(){ public void onClick(android.content.DialogInterface d, int w){
                        store.deleteNotePermanently(m.id);
                        toast(getString(R.string.note_deleted_permanently));
                        showTrash();
                    }})
                    .setNegativeButton(getString(R.string.common_cancel), null).show();
            }}));
            card.addView(row);
            list.addView(card);
            Expressive.animateListItem(card, trashed.indexOf(m));
        }
        sv.addView(list);
        setContent(sv, 2);
    }

    // --- Save ---
    private void scheduleSave() {
        if (currentDoc == null) return;
        dirty = true;
        if (pendingSave != null) handler.removeCallbacks(pendingSave);
        pendingSave = new Runnable(){ public void run(){ saveNowIfDirty(); }};
        handler.postDelayed(pendingSave, 800);
    }
    private void saveNowIfDirty() {
        if (!dirty || currentDoc == null) return;
        if (pendingSave != null) { handler.removeCallbacks(pendingSave); pendingSave=null; }
        boolean ok = store.saveNote(currentDoc);
        if (ok) {
            dirty = false;
            // Widget'ta gösterilen not değiştiyse içeriği hemen yenile.
            if (NotesWidgetProvider.selectedIds(this).contains(currentDoc.meta.id)) refreshWidgets();
        } else Toast.makeText(this, getString(R.string.save_error), Toast.LENGTH_LONG).show();
    }

    // --- Settings ---
    /** Sürümü tek kaynaktan (app.properties -> manifest -> PackageManager) okur. */
    private String appVersionName() {
        try {
            String v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            return (v == null || v.isEmpty()) ? "?" : v;
        } catch (Exception e) {
            return "?";
        }
    }

    private void showSettings() {
        currentDoc = null; currentScreen = "settings";
        setToolbar(getString(R.string.settings_title), getString(R.string.app_name));
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(16),dp(16),dp(16),dp(24));

        box.addView(sectionTitle(getString(R.string.appearance)));
        LinearLayout themeRow = new LinearLayout(this);
        themeRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] themeValues = {"system", "light", "dark"};
        String[] themeLabels = {getString(R.string.system), getString(R.string.light), getString(R.string.dark)};
        for (int i = 0; i < themeValues.length; i++) {
            final String value = themeValues[i];
            boolean selected = value.equals(themeMode);
            Button themeButton = Ui.button(this, themeLabels[i], selected, darkMode,
                    new View.OnClickListener() {
                        public void onClick(View v) {
                            themeMode = value;
                            darkMode = resolveDarkMode();
                            prefs.edit().putString("theme_mode", themeMode).putBoolean("dark", darkMode).apply();
                            saveNowIfDirty();
                            applyActivityTheme();
                            buildUi(false);
                        }
                    });
            LinearLayout.LayoutParams themeLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            themeLp.rightMargin = dp(6);
            themeButton.setLayoutParams(themeLp);
            themeRow.addView(themeButton);
        }
        box.addView(themeRow);
        final Button adv = Ui.button(this,
                advancedMode ? getString(R.string.comprehensive_mode_on) : getString(R.string.comprehensive_mode_off),
                advancedMode, darkMode, new View.OnClickListener() {
                    public void onClick(View v) {
                        advancedMode = !advancedMode;
                        prefs.edit().putBoolean("advanced", advancedMode).apply();
                        saveNowIfDirty();
                        Toast.makeText(MainActivity.this,
                                advancedMode ? getString(R.string.simple_mode_off) : getString(R.string.simple_mode_on),
                                Toast.LENGTH_SHORT).show();
                        showSettings();
                    }
                });
        box.addView(adv);

        box.addView(sectionTitle(getString(R.string.accent_color)));
        box.addView(accentRow());

        box.addView(sectionTitle(getString(R.string.language)));
        box.addView(actionRow(getString(R.string.language_choice), new Runnable() {
            public void run() { showLanguageDialog(); }
        }));
        box.addView(actionRow(getString(R.string.reminders_title), new Runnable() {
            public void run() { openReminderManager(); }
        }));

        box.addView(sectionTitle(getString(R.string.media_codec_support)));
        box.addView(actionRow(getString(R.string.show_decoder_list), new Runnable() {
            public void run() { showMediaCapabilities(); }
        }));

        box.addView(sectionTitle(getString(R.string.data_and_export)));
        TextView info = new TextView(this);
        info.setText(getString(R.string.storage_info));
        info.setTextSize(13); info.setPadding(0,0,0,dp(8));
        box.addView(info);
        box.addView(actionRow(getString(R.string.export_all_json), new Runnable(){ public void run(){ exportAllJson(); }}));
        box.addView(actionRow(getString(R.string.export_all_zip), new Runnable(){ public void run(){ exportAllZip(); }}));
        box.addView(actionRow(getString(R.string.import_json), new Runnable(){ public void run(){ importJson(); }}));
        box.addView(actionRow(getString(R.string.import_zip), new Runnable(){ public void run(){ importZip(); }}));

        box.addView(actionRow(getString(R.string.trash_settings), new Runnable(){ public void run(){ showTrash(); }}));

        box.addView(sectionTitle(getString(R.string.about)));
        TextView about = new TextView(this);
        about.setText(getString(R.string.about_text, appVersionName(), getFilesDir().getAbsolutePath() + "/notecraft"));
        about.setTextSize(12); about.setTextColor(Ui.palette(this, darkMode).onSurfaceVariant);
        about.setOnLongClickListener(new View.OnLongClickListener(){ public boolean onLongClick(View v){ eggOnAboutLongPress(); return true; }});
        box.addView(about);

        sv.addView(box);
        setContent(sv, 4); // Ayarlar: büyüyerek
    }

    private void showLanguageDialog() {
        final String[] values = I18n.LANGUAGES;
        String[] labels = {
                getString(R.string.language_tr), getString(R.string.language_en),
                getString(R.string.language_es), getString(R.string.language_ru)
        };
        Ui.dialogBuilder(this).setTitle(getString(R.string.language_choice)).setItems(labels,
                new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        if (which >= 0 && which < values.length) {
                            prefs.edit().putString(I18n.KEY_LANGUAGE, values[which]).apply();
                            recreate();
                        }
                    }
                }).show();
    }

    private void showMediaCapabilities() {
        toast("Codec listesi yükleniyor...");
        new Thread(new Runnable() {
            public void run() {
                final String report = MediaInspector.decoderReport();
                handler.post(new Runnable() {
                    public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        ScrollView scroll = new ScrollView(MainActivity.this);
                        TextView text = new TextView(MainActivity.this);
                        text.setText(report.length() > 20000 ? report.substring(0, 20000) + "\n..." : report);
                        text.setTextSize(12);
                        text.setPadding(dp(16), dp(12), dp(16), dp(12));
                        scroll.addView(text);
                        Ui.dialogBuilder(MainActivity.this)
                                .setTitle("Medya codec desteği")
                                .setView(scroll)
                                .setPositiveButton(getString(R.string.common_close), null)
                                .show();
                    }
                });
            }
        }).start();
    }

    private View accentRow() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        final Object[][] presets = new Object[][]{
            {0, getString(R.string.system)},
            {0xFF6750A4, getString(R.string.color_purple)},
            {0xFF3F63C0, getString(R.string.color_blue)},
            {0xFF3F6E45, getString(R.string.color_green)},
            {0xFFA55015, getString(R.string.color_orange)},
            {0xFF9C4147, getString(R.string.color_pink)}
        };
        int custom = Expressive.customAccent(this, 0);
        for (int r = 0; r < 2; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < 3; c++) {
                final Object[] pset = presets[r * 3 + c];
                final int color = (Integer) pset[0];
                boolean selected = color == 0 ? custom == 0 : custom == color;
                Button b = Ui.button(this, (String) pset[1], selected, darkMode,
                        new View.OnClickListener() {
                            public void onClick(View v) {
                                if (color == 0) prefs.edit().remove("accent_color").apply();
                                else prefs.edit().putInt("accent_color", color).apply();
                                saveNowIfDirty();
                                buildUi(false);
                            }
                        });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.rightMargin = dp(6);
                if (r > 0) lp.topMargin = dp(6);
                b.setLayoutParams(lp);
                row.addView(b);
            }
            container.addView(row);
        }
        return container;
    }
    // --- Export / Import ---
    private void showExportMenu(final String noteId) {
        String[] items = new String[]{"JSON","Markdown","HTML","ZIP (JSON+ekler)"};
        Ui.dialogBuilder(this).setTitle(getString(R.string.common_export)).setItems(items, new android.content.DialogInterface.OnClickListener(){ public void onClick(android.content.DialogInterface d,int which){
            if (which==0) exportNoteJson(noteId);
            else if (which==1) exportNoteMarkdown(noteId);
            else if (which==2) exportNoteHtml(noteId);
            else exportNoteZip(noteId);
        }}).show();
    }
    private void exportNoteJson(String noteId) { pendingExportNoteId = noteId; createDoc("application/json", safeName(noteId)+".json", REQ_EXPORT_JSON); }
    private void exportNoteMarkdown(String noteId) { pendingExportNoteId = noteId; createDoc("text/markdown", safeName(noteId)+".md", REQ_EXPORT_MD); }
    private void exportNoteHtml(String noteId) { pendingExportNoteId = noteId; createDoc("text/html", safeName(noteId)+".html", REQ_EXPORT_HTML); }
    private void exportNoteZip(String noteId) { pendingExportNoteId = noteId; createDoc("application/zip", safeName(noteId)+".zip", REQ_EXPORT_ZIP); }
    private void exportAllJson() { pendingExportNoteId = "__all__"; createDoc("application/json", "mine-notes-backup.json", REQ_EXPORT_JSON); }
    private void importJson() { Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*"); String[] mimes = new String[]{"application/json","text/plain","*/*"}; i.putExtra(Intent.EXTRA_MIME_TYPES, mimes); startActivityForResult(i, REQ_IMPORT_JSON); }
    private void importZip() { Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*"); String[] mimes = new String[]{"application/zip","application/x-zip-compressed","*/*"}; i.putExtra(Intent.EXTRA_MIME_TYPES, mimes); startActivityForResult(i, REQ_IMPORT_ZIP); }
    private void exportAllZip() { pendingExportNoteId = "__allzip__"; createDoc("application/zip", "mine-notes-backup.zip", REQ_EXPORT_BACKUP_ZIP); }

    private void createDoc(String mime, String name, int req) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(mime);
        i.putExtra(Intent.EXTRA_TITLE, name);
        startActivityForResult(i, req);
    }

    private String safeName(String noteId) {
        Models.NoteDoc d = "__all__".equals(noteId) ? null : store.loadNote(noteId);
        String base = d!=null ? d.meta.title : "mine-note";
        base = base.replaceAll("[^a-zA-Z0-9._ -]","_").trim();
        if (base.isEmpty()) base = "note";
        return base;
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) {
            if (requestCode == REQ_PICK_AUDIO) pendingAudioNoteId = null;
            if (requestCode == REQ_PICK_IMAGE) pendingImageBlock = null;
            if (requestCode == REQ_PICK_PDF) pendingPdfNoteId = null;
            if (requestCode == REQ_EXPORT_ANNOTATED_PDF) {
                pendingPdfExportNoteId = null;
                pendingPdfExportBlockId = null;
            }
            return;
        }
        Uri uri = data.getData();
        if (uri == null) {
            if (requestCode == REQ_PICK_AUDIO) pendingAudioNoteId = null;
            if (requestCode == REQ_PICK_IMAGE) pendingImageBlock = null;
            if (requestCode == REQ_PICK_PDF) pendingPdfNoteId = null;
            if (requestCode == REQ_EXPORT_ANNOTATED_PDF) {
                pendingPdfExportNoteId = null;
                pendingPdfExportBlockId = null;
            }
            return;
        }
        try {
            final Uri target = uri;
            if (requestCode == REQ_PICK_IMAGE) {
                handlePickedImage(uri, data.getFlags());
            } else if (requestCode == REQ_PICK_AUDIO) {
                handlePickedAudio(uri, data.getFlags());
            } else if (requestCode == REQ_PICK_PDF) {
                handlePickedPdf(uri, data.getFlags());
            } else if (requestCode == REQ_EXPORT_ANNOTATED_PDF) {
                exportAnnotatedPdf(uri);
            } else if (requestCode == REQ_EXPORT_JSON) {
                final String noteId = pendingExportNoteId;
                pendingExportNoteId = null;
                runBackground(new BackgroundTask() {
                    public void run() throws Exception {
                        if ("__all__".equals(noteId)) writeAllJson(target);
                        else writeNoteJson(target, noteId);
                    }
                }, "JSON dışa aktarıldı", false);
            } else if (requestCode == REQ_EXPORT_MD) {
                final String noteId = pendingExportNoteId;
                pendingExportNoteId = null;
                runBackground(new BackgroundTask() {
                    public void run() throws Exception { writeUriText(target, buildMarkdown(noteId)); }
                }, "Markdown dışa aktarıldı", false);
            } else if (requestCode == REQ_EXPORT_HTML) {
                final String noteId = pendingExportNoteId;
                pendingExportNoteId = null;
                runBackground(new BackgroundTask() {
                    public void run() throws Exception { writeUriText(target, buildHtml(noteId)); }
                }, "HTML dışa aktarıldı", false);
            } else if (requestCode == REQ_EXPORT_ZIP) {
                final String noteId = pendingExportNoteId;
                pendingExportNoteId = null;
                runBackground(new BackgroundTask() {
                    public void run() throws Exception { writeZip(target, noteId); }
                }, "ZIP dışa aktarıldı", false);
            } else if (requestCode == REQ_EXPORT_BACKUP_ZIP) {
                pendingExportNoteId = null;
                runBackground(new BackgroundTask() {
                    public void run() throws Exception { writeAllBackupZip(target); }
                }, "ZIP yedeği dışa aktarıldı", false);
            } else if (requestCode == REQ_IMPORT_JSON) {
                runBackground(new BackgroundTask() {
                    public void run() throws Exception { importJsonUri(target); }
                }, null, false);
            } else if (requestCode == REQ_IMPORT_ZIP) {
                runBackground(new BackgroundTask() {
                    public void run() throws Exception { importZipUri(target); }
                }, null, false);
            }
        } catch (Exception e) {
            toast("İşlem başarısız: " + e.getMessage());
        }
    }

    /** Fotoğraf ve video aynı seçiciyle eklenir; blok türü geriye uyumluluk için "image" kalır. */
    private void pickImage() {
        if (viewMode || currentDoc == null) return;
        if (!advancedMode) { toast("Fotoğraf/video ekleme kapsamlı modda kullanılabilir"); return; }
        pendingImageBlock = null;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*", "video/x-matroska", "video/webm", "video/3gpp",
                "video/quicktime", "video/x-msvideo", "video/mpeg", "application/x-matroska", "application/webm"});
        try {
            startActivityForResult(i, REQ_PICK_IMAGE);
        } catch (ActivityNotFoundException | SecurityException e) {
            // Eski cihazlarda OPEN_DOCUMENT veya çoklu MIME filtresi desteklenmeyebilir.
            Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
            fallback.addCategory(Intent.CATEGORY_OPENABLE);
            fallback.setType("*/*");
            try {
                startActivityForResult(fallback, REQ_PICK_IMAGE);
            } catch (ActivityNotFoundException | SecurityException fallbackError) {
                toast("Fotoğraf/video seçici açılamadı");
            }
        }
    }

    private static String extForMime(String mime, String fallback) {
        if (mime == null) return fallback;
        String sub = mime.contains("/") ? mime.substring(mime.indexOf('/') + 1) : mime;
        int semi = sub.indexOf(';');
        if (semi >= 0) sub = sub.substring(0, semi);
        sub = sub.trim().toLowerCase(Locale.ROOT);
        if (sub.startsWith("jpeg")) sub = "jpg";
        else if (sub.startsWith("x-")) sub = sub.substring(2);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < sub.length() && sb.length() < 6; i++) {
            char c = sub.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) sb.append(c); else break;
        }
        if (sb.length() == 0) return fallback;
        String e = sb.toString();
        if (isSupportedMediaExtension(e)) return e;
        return fallback;
    }

    private static boolean isImageExtension(String ext) {
        return "jpg".equals(ext) || "jpeg".equals(ext) || "png".equals(ext) || "webp".equals(ext)
                || "gif".equals(ext) || "bmp".equals(ext) || "heic".equals(ext)
                || "heif".equals(ext) || "avif".equals(ext);
    }

    private static boolean isVideoExtension(String ext) {
        return "mp4".equals(ext) || "m4v".equals(ext) || "webm".equals(ext) || "3gp".equals(ext)
                || "3g2".equals(ext) || "mkv".equals(ext) || "mov".equals(ext) || "mpeg".equals(ext)
                || "mpg".equals(ext) || "avi".equals(ext) || "wmv".equals(ext) || "flv".equals(ext)
                || "m2ts".equals(ext) || "mts".equals(ext) || "ts".equals(ext) || "vob".equals(ext)
                || "ogv".equals(ext);
    }

    private static boolean isSupportedMediaExtension(String ext) {
        return isImageExtension(ext) || isVideoExtension(ext);
    }

    private static String extensionOf(String displayName) {
        if (displayName == null) return "";
        String name = displayName.toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot + 1 >= name.length()) return "";
        return name.substring(dot + 1).replaceAll("[^a-z0-9]", "");
    }

    private static boolean isVideoMedia(String mime, String displayName) {
        String type = mime == null ? "" : mime.toLowerCase(Locale.ROOT);
        if (type.startsWith("video/") || "application/x-matroska".equals(type)
                || "application/webm".equals(type)) return true;
        if (type.startsWith("image/")) return false;
        return isVideoExtension(extensionOf(displayName));
    }

    private static String extForMedia(String mime, String displayName, boolean video) {
        String type = mime == null ? "" : mime.toLowerCase(Locale.ROOT);
        if (!type.startsWith("image/") && !type.startsWith("video/")) {
            String candidate = extensionOf(displayName);
            if (isSupportedMediaExtension(candidate)) return candidate;
        }
        return extForMime(mime, video ? "mp4" : "jpg");
    }

    private void handlePickedImage(Uri uri, int flags) throws Exception {
        if (currentDoc == null || viewMode) {
            toast("Medya eklenecek not bulunamadı");
            return;
        }
        final String noteId = currentDoc.meta.id;
        String type = getContentResolver().getType(uri);
        String displayName = queryDisplayName(uri);
        final boolean video = isVideoMedia(type, displayName);
        final String extension = extForMedia(type, displayName, video);
        takePersistableReadPermission(uri, flags);
        new Thread(new Runnable() {
            public void run() {
                File copied;
                try {
                    copied = copyUriToTemp(uri, extension);
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        public void run() { toast("Medya kopyalanamadı: " + e.getMessage()); }
                    });
                    return;
                }
                final File temp = copied;
                if (video) {
                    handler.post(new Runnable() {
                        public void run() {
                            if (destroyed || isFinishing()) {
                                store.discardAttachment(temp);
                                return;
                            }
                            audioController.validateVideoDetailed(temp, new MediaInspector.ValidationCallback() {
                                @Override public void onValid(MediaInspector.Info info) {
                                    if (destroyed || isFinishing()) {
                                        store.discardAttachment(temp);
                                        return;
                                    }
                                    File committed;
                                    try {
                                        committed = store.commitAttachment(temp);
                                    } catch (Exception e) {
                                        store.discardAttachment(temp);
                                        toast("Video kalıcı yapılamadı: " + e.getMessage());
                                        return;
                                    }
                                    info.file = committed;
                                    Models.NoteDoc doc = currentDoc != null && noteId.equals(currentDoc.meta.id)
                                            ? currentDoc : store.loadNote(noteId);
                                    if (doc == null) {
                                        store.discardAttachment(committed);
                                        toast("Not bulunamadı; video eklenmedi");
                                        return;
                                    }
                                    Models.Block block = BlockRegistry.create(BlockRegistry.IMAGE);
                                    try {
                                        block.data.put("name", committed.getName());
                                        block.data.put("kind", "video");
                                        block.data.put("duration", info.durationMs);
                                        block.data.put("width", info.width);
                                        block.data.put("height", info.height);
                                        block.data.put("media", info.toJson());
                                        block.data.put("container", info.container);
                                        block.data.put("codecSummary", info.codecSummary());
                                    } catch (Exception ignored) {}
                                    doc.blocks.add(block);
                                    onAudioNoteChanged(doc);
                                    if (currentDoc == doc) renderEditor();
                                    toast("Video eklendi: " + info.container);
                                }
                                @Override public void onInvalid(String message) {
                                    store.discardAttachment(temp);
                                    if (!MediaInspector.CANCELLED.equals(message)) toast(message);
                                }
                            });
                        }
                    });
                    return;
                }
                final String imageError = MediaInspector.validateImage(temp);
                if (imageError != null) {
                    store.discardAttachment(temp);
                    handler.post(new Runnable() {
                        public void run() { toast(imageError); }
                    });
                    return;
                }
                handler.post(new Runnable() {
                    public void run() {
                        if (destroyed || isFinishing()) {
                            store.discardAttachment(temp);
                            return;
                        }
                        File committed;
                        try {
                            committed = store.commitAttachment(temp);
                        } catch (Exception e) {
                            store.discardAttachment(temp);
                            toast("Görsel kalıcı yapılamadı: " + e.getMessage());
                            return;
                        }
                        Models.NoteDoc doc = currentDoc != null && noteId.equals(currentDoc.meta.id)
                                ? currentDoc : store.loadNote(noteId);
                        if (doc == null) {
                            store.discardAttachment(committed);
                            toast("Not bulunamadı; görsel eklenmedi");
                            return;
                        }
                        Models.Block block = pendingImageBlock != null ? pendingImageBlock : BlockRegistry.create(BlockRegistry.IMAGE);
                        try {
                            block.data.put("name", committed.getName());
                            block.data.put("kind", "image");
                        } catch (Exception ignored) {}
                        if (pendingImageBlock == null || !doc.blocks.contains(block)) doc.blocks.add(block);
                        pendingImageBlock = null;
                        onAudioNoteChanged(doc);
                        if (currentDoc == doc) renderEditor();
                        toast("Fotoğraf eklendi");
                    }
                });
            }
        }).start();
    }

    private interface BackgroundTask { void run() throws Exception; }

    private void runBackground(final BackgroundTask task, final String successMessage, final boolean refresh) {
        if (destroyed || isFinishing()) return;
        new Thread(new Runnable() {
            public void run() {
                try {
                    task.run();
                    handler.post(new Runnable() {
                        public void run() {
                            if (destroyed || isFinishing()) return;
                            if (successMessage != null) toast(successMessage);
                            if (refresh) showNotebooks();
                        }
                    });
                } catch (final Exception error) {
                    showBackgroundError(error);
                } catch (final OutOfMemoryError error) {
                    showBackgroundError(new IOException("Bellek yetmedi; daha küçük dosya veya ZIP kullanın"));
                }
            }
        }).start();
    }

    private void showBackgroundError(final Throwable error) {
        final String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
        handler.post(new Runnable() {
            public void run() { toast("İşlem başarısız: " + message); }
        });
    }

    private File newExportTemp() throws IOException {
        return File.createTempFile("mine_export_", ".tmp", getCacheDir());
    }

    private void commitExport(File temp, Uri target) throws Exception {
        OutputStream os = getContentResolver().openOutputStream(target, "wt");
        if (os == null) throw new IOException("Hedef dosya açılamadı");
        try {
            FileInputStream in = new FileInputStream(temp);
            try {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) os.write(buffer, 0, read);
            } finally {
                try { in.close(); } catch (Exception ignored) {}
            }
            os.flush();
        } finally {
            try { os.close(); } catch (Exception ignored) {}
        }
    }

    private void writeUriText(Uri uri, String text) throws Exception {
        File temp = newExportTemp();
        try {
            OutputStream os = new FileOutputStream(temp);
            Writer writer = new OutputStreamWriter(os, "UTF-8");
            try {
                writer.write(text);
                writer.flush();
            } finally {
                try { writer.close(); } catch (Exception ignored) {}
            }
            commitExport(temp, uri);
        } finally {
            temp.delete();
        }
    }

    private void writeNoteJson(Uri uri, String noteId) throws Exception {
        Models.NoteDoc doc = store.loadNote(noteId);
        if (doc == null) throw new IOException("Not bulunamadı");
        List<Models.NoteDoc> docs = Collections.singletonList(doc);
        BackupManager.validateJsonAttachments(docs, store);
        File temp = newExportTemp();
        try {
            OutputStream os = new FileOutputStream(temp);
            Writer writer = new OutputStreamWriter(os, "UTF-8");
            try {
                JSONObject object = doc.toJson();
                BackupManager.addJsonAttachments(object, docs, store);
                writer.write(object.toString());
                writer.flush();
            } finally {
                try { writer.close(); } catch (Exception ignored) {}
            }
            commitExport(temp, uri);
        } finally {
            temp.delete();
        }
    }

    private void writeAllJson(Uri uri) throws Exception {
        List<Models.NoteDoc> docs = loadAllDocs();
        BackupManager.validateJsonAttachments(docs, store);
        File temp = newExportTemp();
        try {
            OutputStream os = new FileOutputStream(temp);
            Writer writer = new OutputStreamWriter(os, "UTF-8");
            try {
                writer.write("{\"format\":\"notecraft-backup-v1\",\"notebooks\":[");
                boolean first = true;
                for (Models.Notebook notebook : store.listNotebooks()) {
                    if (!first) writer.write(",");
                    writer.write(notebook.toJson().toString());
                    first = false;
                }
                writer.write("],\"notes\":[");
                first = true;
                for (Models.NoteDoc doc : docs) {
                    if (!first) writer.write(",");
                    writer.write(doc.toJson().toString());
                    first = false;
                }
                writer.write("],\"attachments\":");
                BackupManager.writeJsonAttachments(writer, docs, store);
                writer.write(",\"reminders\":");
                writer.write(store.reminders().toJsonArray().toString());
                writer.write("}");
                writer.flush();
            } finally {
                try { writer.close(); } catch (Exception ignored) {}
            }
            commitExport(temp, uri);
        } finally {
            temp.delete();
        }
    }

    private List<Models.NoteDoc> loadAllDocs() throws Exception {
        List<Models.NoteDoc> docs = new ArrayList<Models.NoteDoc>();
        for (Models.NoteMeta meta : store.listAllNotesIncludingTrash()) {
            Models.NoteDoc doc = store.loadNote(meta.id);
            if (doc == null) throw new IOException("Bozuk veya bulunamayan not: " + meta.id);
            BackupManager.validateExportAttachments(doc, store);
            docs.add(doc);
        }
        return docs;
    }

    /** Depolama sağlayıcısı MIME tipini yanlış verebildiği için ZIP imzasına bak. */
    private boolean isZipUri(Uri uri) {
        InputStream in = null;
        try {
            in = getContentResolver().openInputStream(uri);
            if (in == null) return false;
            byte[] header = new byte[4];
            int offset = 0;
            while (offset < header.length) {
                int read = in.read(header, offset, header.length - offset);
                if (read <= 0) break;
                offset += read;
            }
            return offset == 4 && header[0] == 0x50 && header[1] == 0x4b
                    && ((header[2] == 0x03 && header[3] == 0x04)
                    || (header[2] == 0x05 && header[3] == 0x06)
                    || (header[2] == 0x07 && header[3] == 0x08));
        } catch (Exception ignored) {
            return false;
        } finally {
            if (in != null) try { in.close(); } catch (Exception ignored) {}
        }
    }

    private void importJsonUri(Uri uri) throws Exception {
        // Defter ekranındaki genel içe aktarma hem JSON hem ZIP kabul eder.
        if (isZipUri(uri)) {
            importZipUri(uri);
            return;
        }
        InputStream in = getContentResolver().openInputStream(uri);
        if (in == null) throw new IOException("Dosya açılamadı");
        final BackupManager.Result result;
        try {
            String text = BackupManager.readText(in, BackupManager.MAX_JSON_TEXT_BYTES);
            JSONObject object = new JSONObject(text);
            result = BackupManager.importDocument(store, object, null);
        } finally {
            try { in.close(); } catch (Exception ignored) {}
        }
        handler.post(new Runnable() {
            public void run() { showImportResult(result, "JSON"); }
        });
    }

    private void showImportResult(BackupManager.Result result, String kind) {
        if (destroyed || isFinishing() || result == null) return;
        String message = result.imported + " not " + kind + "'ten içe aktarıldı";
        if (result.skipped > 0) message += " (" + result.skipped + " mevcut atlandı)";
        if (!result.warnings.isEmpty()) message += " — " + result.warnings.get(0);
        toast(message);
        showNotebooks();
    }
    private String buildMarkdown(String noteId) throws Exception {
        Models.NoteDoc d = store.loadNote(noteId); if (d==null) throw new IOException("Not bulunamadı");
        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(d.meta.title).append("\n\n");
        if (!d.meta.tags.isEmpty()) { sb.append("Etiketler: ").append(joinTags(d.meta.tags)).append("\n\n"); }
        for (Models.Block b : d.blocks) sb.append(BlockCodec.toMarkdown(b));
        if (hasAttachments(d)) sb.append("\nMedya ekleri için ZIP dışa aktarmayı kullanın.\n");
        return sb.toString();
    }

    private boolean hasAttachments(Models.NoteDoc doc) {
        for (Models.Block block : doc.blocks) {
            String name = BlockRegistry.attachmentName(block);
            if (name != null && !name.isEmpty()) return true;
        }
        return false;
    }

    private String buildHtml(String noteId) throws Exception {
        Models.NoteDoc d = store.loadNote(noteId); if (d==null) throw new IOException("Not bulunamadı");
        StringBuilder sb = new StringBuilder();
        sb.append("<!doctype html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>");
        sb.append("<title>").append(esc(d.meta.title)).append("</title>");
        sb.append("<style>body{font-family:sans-serif;max-width:900px;margin:24px auto;padding:0 16px;line-height:1.5;color:#1c1b1f}table{border-collapse:collapse;width:100%;margin:8px 0}td,th{border:1px solid #cac4d0;padding:6px}th{background:#eaddff}.block{margin:12px 0}.meta{color:#49454f;font-size:13px}img{max-width:100%;height:auto}</style></head><body>");
        sb.append("<h1>").append(esc(d.meta.title)).append("</h1>");
        if (!d.meta.tags.isEmpty()) sb.append("<div class='meta'>Etiketler: ").append(esc(joinTags(d.meta.tags))).append("</div>");
        if (hasAttachments(d)) sb.append("<p class='meta'>Medya ekleri için ZIP dışa aktarmayı kullanın.</p>");
        for (Models.Block b: d.blocks) {
            sb.append("<div class='block'>").append(BlockCodec.toHtml(b)).append("</div>");
        }
        sb.append("</body></html>");
        return sb.toString();
    }

    private void writeZip(Uri uri, String noteId) throws Exception {
        Models.NoteDoc d = store.loadNote(noteId); if (d==null) throw new IOException("Not bulunamadı");
        BackupManager.validateExportAttachments(d, store);
        File temp = newExportTemp();
        try {
            OutputStream os = new FileOutputStream(temp);
            ZipOutputStream zos = new ZipOutputStream(os);
            try {
                putZipText(zos, "note.json", d.toJson().toString(2));
                putZipText(zos, "note.md", buildMarkdown(noteId));
                putZipText(zos, "note.html", buildHtml(noteId));
                Set<String> writtenAttachments = new HashSet<String>();
                for (Models.Block b : d.blocks) {
                    String name = BlockRegistry.attachmentName(b);
                    if (name != null && !name.isEmpty()) {
                        File f = store.attachmentFile(name);
                        if (!f.exists()) throw new IOException("Ek dosyası bulunamadı: " + name);
                        String entryName = "attachments/" + f.getName();
                        if (!writtenAttachments.add(entryName)) continue;
                        zos.putNextEntry(new ZipEntry(entryName));
                        FileInputStream fis = new FileInputStream(f);
                        try { byte[] buf=new byte[8192]; int r; while((r=fis.read(buf))!=-1) zos.write(buf,0,r); } finally { try{fis.close();}catch(Exception ignored){} }
                        zos.closeEntry();
                    } else if (BlockRegistry.isDrawing(b)) {
                        String svg = b.data.optString("svg",""); if (!svg.isEmpty()) putZipText(zos, "drawings/" + b.id + ".svg", svg);
                    }
                }
                zos.finish();
            } finally {
                try { zos.close(); } catch (Exception ignored) {}
            }
            commitExport(temp, uri);
        } finally {
            temp.delete();
        }
    }

    private void putZipText(ZipOutputStream zos, String name, String text) throws Exception {
        zos.putNextEntry(new ZipEntry(name));
        Writer writer = new OutputStreamWriter(zos, "UTF-8");
        writer.write(text);
        writer.flush();
        zos.closeEntry();
    }

    private void writeAllBackupZip(Uri uri) throws Exception {
        List<Models.NoteDoc> docs = loadAllDocs();
        File temp = newExportTemp();
        try {
            OutputStream os = new FileOutputStream(temp);
            ZipOutputStream zos = new ZipOutputStream(os);
            try {
                putBackupJson(zos, docs);
                Set<String> writtenAttachments = new HashSet<String>();
                for (Models.NoteDoc doc : docs) {
                    for (Models.Block block : doc.blocks) {
                        String name = BlockRegistry.attachmentName(block);
                        if (name == null || name.isEmpty()) continue;
                        File file = store.attachmentFile(name);
                        if (!file.exists()) throw new IOException("Ek dosyası bulunamadı: " + name);
                        String entryName = "attachments/" + file.getName();
                        if (!writtenAttachments.add(entryName)) continue;
                        zos.putNextEntry(new ZipEntry(entryName));
                        FileInputStream fis = new FileInputStream(file);
                        try { byte[] buf=new byte[8192]; int r; while((r=fis.read(buf))!=-1) zos.write(buf,0,r); } finally { try{fis.close();}catch(Exception ignored){} }
                        zos.closeEntry();
                    }
                }
                zos.finish();
            } finally {
                try { zos.close(); } catch (Exception ignored) {}
            }
            commitExport(temp, uri);
        } finally {
            temp.delete();
        }
    }

    private void putBackupJson(ZipOutputStream zos, List<Models.NoteDoc> docs) throws Exception {
        zos.putNextEntry(new ZipEntry("backup.json"));
        Writer writer = new OutputStreamWriter(zos, "UTF-8");
        writer.write("{\"format\":\"notecraft-backup-v1\",\"notebooks\":[");
        boolean first = true;
        for (Models.Notebook notebook : store.listNotebooks()) {
            if (!first) writer.write(",");
            writer.write(notebook.toJson().toString());
            first = false;
        }
        writer.write("],\"notes\":[");
        first = true;
        for (Models.NoteDoc doc : docs) {
            if (!first) writer.write(",");
            writer.write(doc.toJson().toString());
            first = false;
        }
        writer.write("],\"reminders\":");
        writer.write(store.reminders().toJsonArray().toString());
        writer.write("}");
        writer.flush();
        zos.closeEntry();
    }

    private void importZipUri(Uri uri) throws Exception {
        InputStream in = getContentResolver().openInputStream(uri);
        if (in == null) throw new IOException("ZIP açılamadı");
        File tmpDir = new File(getCacheDir(), "import_" + Models.uid());
        if (!tmpDir.mkdirs() && !tmpDir.exists()) throw new IOException("Geçici klasör oluşturulamadı");
        final BackupManager.Result result;
        try {
            BackupManager.extractZip(in, tmpDir);
            File backup = new File(tmpDir, "backup.json");
            if (!backup.exists()) backup = new File(tmpDir, "note.json");
            if (!backup.exists()) {
                File[] files = tmpDir.listFiles();
                if (files != null) for (File file : files) if (file.getName().endsWith(".json")) { backup = file; break; }
            }
            if (!backup.exists()) throw new IOException("ZIP içinde yedek JSON bulunamadı");
            String text = BackupManager.readTextFile(backup, BackupManager.MAX_JSON_TEXT_BYTES);
            JSONObject object = new JSONObject(text);
            result = BackupManager.importDocument(store, object, tmpDir);
        } finally {
            try { in.close(); } catch (Exception ignored) {}
            deleteRecursive(tmpDir);
        }
        handler.post(new Runnable() {
            public void run() { showImportResult(result, "ZIP"); }
        });
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) { File[] kids=f.listFiles(); if(kids!=null) for(File k:kids) deleteRecursive(k); }
        f.delete();
    }

    // --- UI utils ---
    private LinearLayout card() {
        Ui.Palette p = Ui.palette(this, darkMode);
        LinearLayout l = Ui.expressiveCard(this, p.surfaceContainer);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8); l.setLayoutParams(lp);
        Expressive.animateIn(l);
        return l;
    }
    private TextView infoText(String s) { TextView t=new TextView(this); t.setText(s); t.setPadding(dp(8),dp(16),dp(8),dp(16)); t.setTextColor(Ui.palette(this, darkMode).onSurfaceVariant); return t; }
    private TextView sectionTitle(String s) { TextView t=new TextView(this); t.setText(s); t.setTextSize(14); t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD); t.setTextColor(Ui.palette(this, darkMode).primary); t.setPadding(0,dp(12),0,dp(6)); return t; }
    private Button smallBtn(String label, final Runnable action) {
        Ui.Palette pal = Ui.palette(this, darkMode);
        Button b = new Button(this); b.setText(label); b.setAllCaps(false); b.setTextSize(11);
        b.setTextColor(pal.primary);
        b.setBackground(Ui.rippleDrawable(this, Expressive.mixColors(pal.surfaceContainer, pal.surface, 0.55f),
                pal.ripple, 14, android.graphics.Color.TRANSPARENT, 0));
        b.setStateListAnimator(null);
        b.setMinHeight(0); b.setMinimumHeight(0); b.setMinWidth(0); b.setMinimumWidth(0); b.setPadding(dp(10),dp(6),dp(10),dp(6));
        b.setOnClickListener(new View.OnClickListener(){ public void onClick(View v){ Expressive.tapBounce(v); action.run(); }});
        return b;
    }
    private View actionRow(String label, final Runnable action) {
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); row.setPadding(0,dp(6),0,dp(6)); row.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = new TextView(this); t.setText(label); t.setLayoutParams(new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f)); t.setTextColor(Ui.palette(this, darkMode).onSurface);
        Button b = smallBtn(getString(R.string.open), action);
        row.addView(t); row.addView(b); return row;
    }
    private View pad(View v) { FrameLayout f=new FrameLayout(this); f.setPadding(dp(16),dp(8),dp(16),0); f.addView(v); return f; }
    private int dp(int v){ return Math.round(v * getResources().getDisplayMetrics().density); }
    private void toast(String s){
        if (destroyed || isFinishing()) return;
        Toast.makeText(this,s,Toast.LENGTH_SHORT).show();
    }

    private Models.Notebook findNotebook(String id) {
        if (id == null) return null;
        for (Models.Notebook nb : store.listNotebooks()) if (id.equals(nb.id)) return nb;
        return null;
    }
    private String formatDate(long ms) { java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("dd MMM yyyy HH:mm", I18n.localeFor(I18n.getLanguage(this))); return f.format(new java.util.Date(ms)); }
    private String joinTags(List<String> tags) { StringBuilder sb=new StringBuilder(); for(int i=0;i<tags.size();i++){ if(i>0) sb.append(", "); sb.append(tags.get(i)); } return sb.toString(); }
    private List<String> parseTags(String s) { List<String> out=new ArrayList<String>(); if(s==null) return out; for(String p: s.split(",")){ String t=p.trim(); if(!t.isEmpty() && !out.contains(t)) out.add(t);} return out; }
    private TextWatcher simpleWatcher(final Runnable fn) { return new TextWatcher(){ public void beforeTextChanged(CharSequence s,int a,int b,int c){} public void onTextChanged(CharSequence s,int a,int b,int c){} public void afterTextChanged(Editable s){ fn.run(); }}; }
    private String esc(String s){ if(s==null) return ""; return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;"); }
}
