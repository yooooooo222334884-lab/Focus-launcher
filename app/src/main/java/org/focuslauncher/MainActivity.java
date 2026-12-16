package org.focuslauncher;

import android.app.Activity;
import android.app.WallpaperManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.*;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    private LinearLayout root, body;
    private String page = "home";
    private final int bg = Color.rgb(245, 248, 252);
    private final int ink = Color.rgb(20, 34, 52);
    private final int muted = Color.rgb(104, 119, 137);
    private final int accent = Color.rgb(39, 110, 241);
    private static final Set<String> WALLPAPER_FILES = new HashSet<>(Arrays.asList(
        "wallpaper_01.jpg", "wallpaper_02.jpg", "wallpaper_03.jpg",
        "wallpaper_04.jpg", "wallpaper_05.jpg", "wallpaper_06.jpg",
        "wallpaper_07.jpg", "wallpaper_08.jpg", "wallpaper_09.jpg",
        "wallpaper_10.jpg"
    ));

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        );
        show("home");
    }

    private int dp(int n) {
        return (int) (n * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private TextView text(String value, int size, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(ink);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private Button button(String value) {
        Button b = new Button(this);
        b.setText(value);
        b.setAllCaps(false);
        b.setTextColor(ink);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        return b;
    }

    private void heading(String value) {
        TextView t = text(value, 26, true);
        t.setPadding(0, dp(10), 0, dp(8));
        body.addView(t);
    }

    private void card(String title, String subtitle, Runnable action) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(17), dp(15), dp(17), dp(15));
        c.setBackground(rounded(Color.WHITE, 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);
        body.addView(c, lp);
        TextView a = text(title, 16, true);
        TextView s = text(subtitle, 12, false);
        s.setTextColor(muted);
        s.setPadding(0, dp(4), 0, 0);
        c.addView(a);
        c.addView(s);
        c.setOnClickListener(v -> action.run());
        c.setForeground(rounded(Color.argb(8, 20, 34, 52), 18));
    }

    private void show(String destination) {
        page = destination;
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);
        root.setPadding(dp(18), dp(17), dp(18), dp(7));

        TextView brand = text("FOCUS  /  " + destination.toUpperCase(Locale.ROOT), 11, true);
        brand.setTextColor(accent);
        root.addView(brand);

        ScrollView scroll = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, dp(12), 0, dp(10));
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout nav = new LinearLayout(this);
        nav.setGravity(Gravity.CENTER);
        nav.setBackground(rounded(Color.WHITE, 18));
        String[][] tabs = {
            {"Home", "home"}, {"Apps", "apps"}, {"Notes", "notes"},
            {"HTML", "html"}, {"Wallpapers", "wallpapers"}, {"Settings", "settings"}
        };
        for (String[] tab : tabs) {
            Button b = button(tab[0]);
            b.setTextSize(10);
            b.setMinWidth(0);
            b.setPadding(dp(2), dp(7), dp(2), dp(7));
            nav.addView(b, new LinearLayout.LayoutParams(0, dp(48), 1));
            b.setOnClickListener(v -> show(tab[1]));
        }
        root.addView(nav);
        setContentView(root);

        switch (destination) {
            case "home": home(); break;
            case "apps": apps(); break;
            case "notes": notes(); break;
            case "html": html(); break;
            case "wallpapers": wallpapers(); break;
            case "settings": settings(); break;
            default: home();
        }
    }

    private void home() {
        heading("Choose what matters.");
        TextView date = text(new SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(new Date()), 14, false);
        date.setTextColor(muted);
        body.addView(date);

        TextView tagline = text("A quieter home for your phone.", 14, false);
        tagline.setTextColor(muted);
        tagline.setPadding(0, dp(5), 0, dp(16));
        body.addView(tagline);

        card("Your apps", "Search and open apps installed on this phone", () -> show("apps"));
        card("Quick notes", "Save thoughts locally, without an account", () -> show("notes"));
        card("HTML Studio", "Edit HTML and preview it on your device", () -> show("html"));
        card("Wallpapers", "10 included high-resolution wallpapers; works offline", () -> show("wallpapers"));
        card("Settings", "Choose Focus Launcher as your home screen", () -> show("settings"));

        TextView privacy = text("Offline by design  •  No account  •  No notification access", 11, false);
        privacy.setTextColor(muted);
        privacy.setPadding(0, dp(12), 0, 0);
        body.addView(privacy);
    }

    private void apps() {
        heading("Your apps");
        EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setHint("Search installed apps");
        search.setBackground(rounded(Color.WHITE, 14));
        search.setPadding(dp(12), 0, dp(12), 0);
        body.addView(search, new LinearLayout.LayoutParams(-1, dp(52)));

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(-1, -2);
        listLp.topMargin = dp(10);
        body.addView(list, listLp);

        PackageManager pm = getPackageManager();
        Intent query = new Intent(Intent.ACTION_MAIN);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> installed = pm.queryIntentActivities(query, 0);
        Collections.sort(installed, (a, b) ->
            a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString())
        );

        Runnable render = () -> {
            list.removeAllViews();
            String filter = search.getText().toString().toLowerCase(Locale.ROOT);
            for (ResolveInfo ri : installed) {
                String label = ri.loadLabel(pm).toString();
                if (!label.toLowerCase(Locale.ROOT).contains(filter)) continue;
                LinearLayout row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12), dp(9), dp(12), dp(9));
                row.setBackground(rounded(Color.WHITE, 12));
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, dp(58));
                rowLp.bottomMargin = dp(6);
                list.addView(row, rowLp);

                ImageView icon = new ImageView(this);
                icon.setImageDrawable(ri.loadIcon(pm));
                row.addView(icon, new LinearLayout.LayoutParams(dp(34), dp(34)));
                TextView name = text(label, 15, true);
                name.setPadding(dp(12), 0, 0, 0);
                row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
                row.setOnClickListener(v -> {
                    Intent launch = pm.getLaunchIntentForPackage(ri.activityInfo.packageName);
                    if (launch != null) startActivity(launch);
                });
            }
            if (list.getChildCount() == 0) {
                TextView empty = text("No matching apps", 13, false);
                empty.setTextColor(muted);
                list.addView(empty);
            }
        };

        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { render.run(); }
            public void afterTextChanged(android.text.Editable e) {}
        });
        render.run();
    }

    private void notes() {
        heading("Quick Notes");
        TextView tip = text("Saved only on this phone.", 12, false);
        tip.setTextColor(muted);
        body.addView(tip);
        EditText editor = new EditText(this);
        editor.setGravity(Gravity.TOP | Gravity.LEFT);
        editor.setMinLines(13);
        editor.setTextSize(16);
        editor.setHint("Write something useful...");
        editor.setBackground(rounded(Color.WHITE, 16));
        editor.setPadding(dp(13), dp(12), dp(13), dp(12));
        editor.setText(getPreferences(0).getString("notes", ""));
        LinearLayout.LayoutParams editorLp = new LinearLayout.LayoutParams(-1, dp(310));
        editorLp.topMargin = dp(12);
        body.addView(editor, editorLp);

        Button save = button("Save note");
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(-1, -2);
        saveLp.topMargin = dp(10);
        body.addView(save, saveLp);
        save.setOnClickListener(v -> {
            getPreferences(0).edit().putString("notes", editor.getText().toString()).apply();
            Toast.makeText(this, "Note saved on this device", Toast.LENGTH_SHORT).show();
        });
    }

    private void html() {
        heading("HTML Studio");
        TextView tip = text("Write HTML and preview it locally. This preview blocks network requests.", 12, false);
        tip.setTextColor(muted);
        body.addView(tip);

        EditText code = new EditText(this);
        code.setGravity(Gravity.TOP | Gravity.LEFT);
        code.setTextSize(13);
        code.setTypeface(Typeface.MONOSPACE);
        code.setMinLines(12);
        code.setBackground(rounded(Color.WHITE, 14));
        code.setPadding(dp(10), dp(10), dp(10), dp(10));
        code.setText(getPreferences(0).getString("html",
            "<!doctype html>\n<html>\n<head><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"></head>\n<body>\n  <h1>Hello, world!</h1>\n  <p>Build something useful.</p>\n</body>\n</html>"
        ));
        LinearLayout.LayoutParams codeLp = new LinearLayout.LayoutParams(-1, dp(260));
        codeLp.topMargin = dp(10);
        body.addView(code, codeLp);

        LinearLayout actions = new LinearLayout(this);
        body.addView(actions);
        Button preview = button("Preview");
        Button save = button("Save");
        actions.addView(preview, new LinearLayout.LayoutParams(0, -2, 1));
        actions.addView(save, new LinearLayout.LayoutParams(0, -2, 1));

        WebView web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setBlockNetworkLoads(true);
        web.setBackgroundColor(Color.WHITE);
        LinearLayout.LayoutParams webLp = new LinearLayout.LayoutParams(-1, dp(300));
        webLp.topMargin = dp(8);
        body.addView(web, webLp);

        preview.setOnClickListener(v ->
            web.loadDataWithBaseURL("about:blank", code.getText().toString(), "text/html", "UTF-8", null)
        );
        save.setOnClickListener(v -> {
            getPreferences(0).edit().putString("html", code.getText().toString()).apply();
            Toast.makeText(this, "HTML saved", Toast.LENGTH_SHORT).show();
        });
    }

    private void wallpapers() {
        heading("Wallpapers");
        TextView note = text("10 portrait wallpapers are included in the APK. No internet or extra download is needed.", 12, false);
        note.setTextColor(muted);
        body.addView(note);

        WebView gallery = new WebView(this);
        gallery.getSettings().setJavaScriptEnabled(true);
        gallery.getSettings().setAllowFileAccess(true);
        gallery.getSettings().setAllowContentAccess(false);
        gallery.getSettings().setBlockNetworkLoads(true);
        gallery.addJavascriptInterface(new WallpaperBridge(), "Focus");
        gallery.setBackgroundColor(bg);
        LinearLayout.LayoutParams galleryLp = new LinearLayout.LayoutParams(-1, dp(640));
        galleryLp.topMargin = dp(10);
        body.addView(gallery, galleryLp);
        gallery.loadUrl("file:///android_asset/wallpapers/gallery.html");
    }

    public final class WallpaperBridge {
        @JavascriptInterface
        public void applyWallpaper(String fileName) {
            if (!WALLPAPER_FILES.contains(fileName)) return;
            runOnUiThread(() -> {
                try (InputStream stream = getAssets().open("wallpapers/" + fileName)) {
                    WallpaperManager manager = WallpaperManager.getInstance(MainActivity.this);
                    if (Build.VERSION.SDK_INT >= 24) {
                        manager.setStream(stream, null, true, WallpaperManager.FLAG_SYSTEM);
                    } else {
                        manager.setStream(stream);
                    }
                    Toast.makeText(MainActivity.this, "Home wallpaper applied", Toast.LENGTH_LONG).show();
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Could not apply wallpaper: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    private void settings() {
        heading("Settings");
        card("Set default home app", "Choose Focus Launcher in Android's Home app settings", () -> {
            try {
                startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            }
        });
        card("App information", "View Android's app details and permissions", () ->
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())))
        );
        card("Privacy", "No internet permission, no account, no notification access, and no data collection built into this app.", () ->
            new android.app.AlertDialog.Builder(this)
                .setTitle("Privacy")
                .setMessage("Focus Launcher stores Notes and HTML locally in app storage. The wallpaper pack is bundled in the app. It does not request internet, notification-listener, contacts, microphone, camera, or storage permissions.")
                .setPositiveButton("OK", null)
                .show()
        );
        card("Wallpaper credits", "Creators and Creative Commons licences for all included images", () ->
            new android.app.AlertDialog.Builder(this)
                .setTitle("Wallpaper credits")
                .setMessage("Open the included wallpaper credits from the project repository. Each image's creator, source page and licence are recorded in WALLPAPER_CREDITS.txt.")
                .setPositiveButton("OK", null)
                .show()
        );
        card("About Focus Launcher", "Version 0.3.0 · Offline-first launcher prototype", () ->
            new android.app.AlertDialog.Builder(this)
                .setTitle("Focus Launcher 0.3.0")
                .setMessage("A lightweight home screen with an app list, local Notes, HTML Studio, and 10 bundled high-resolution wallpapers.")
                .setPositiveButton("OK", null)
                .show()
        );
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (!page.equals("home")) show("home");
        else super.onBackPressed();
    }
}