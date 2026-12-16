package org.focuslauncher;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.graphics.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private LinearLayout appList;
    private EditText searchBox;
    private final List<ResolveInfo> apps = new ArrayList<>();
    private int ink = Color.rgb(28, 35, 44);
    private int muted = Color.rgb(105, 116, 128);

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(246, 248, 250));
        getWindow().setNavigationBarColor(Color.rgb(246, 248, 250));
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(28), dp(22), dp(12));
        root.setBackgroundColor(Color.rgb(246, 248, 250));

        TextView eyebrow = new TextView(this);
        eyebrow.setText("FOCUS");
        eyebrow.setTextColor(muted);
        eyebrow.setTextSize(12);
        eyebrow.setLetterSpacing(0.18f);
        root.addView(eyebrow);

        TextView title = new TextView(this);
        title.setText("Choose what matters.");
        title.setTextColor(ink);
        title.setTextSize(27);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setPadding(0, dp(7), 0, dp(18));
        root.addView(title);

        searchBox = new EditText(this);
        searchBox.setSingleLine(true);
        searchBox.setTextSize(15);
        searchBox.setHint("Search installed apps");
        searchBox.setPadding(dp(14), dp(10), dp(14), dp(10));
        searchBox.setBackgroundColor(Color.WHITE);
        root.addView(searchBox, new LinearLayout.LayoutParams(-1, dp(50)));

        TextView section = new TextView(this);
        section.setText("YOUR APPS");
        section.setTextColor(muted);
        section.setTextSize(11);
        section.setLetterSpacing(0.12f);
        section.setPadding(0, dp(22), 0, dp(8));
        root.addView(section);

        ScrollView scroll = new ScrollView(this);
        appList = new LinearLayout(this);
        appList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(appList);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView footer = new TextView(this);
        footer.setText("Less noise. More intention.");
        footer.setTextColor(muted);
        footer.setTextSize(12);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(12), 0, dp(8));
        root.addView(footer);

        setContentView(root);
        loadApps();
        renderApps("");
        searchBox.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int before, int count) { renderApps(s.toString()); }
            public void afterTextChanged(Editable e) {}
        });
    }

    private void loadApps() {
        Intent query = new Intent(Intent.ACTION_MAIN, null);
        query.addCategory(Intent.CATEGORY_LAUNCHER);
        PackageManager pm = getPackageManager();
        apps.clear();
        apps.addAll(pm.queryIntentActivities(query, 0));
        Collections.sort(apps, new Comparator<ResolveInfo>() {
            public int compare(ResolveInfo a, ResolveInfo b) {
                return a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString());
            }
        });
    }

    private void renderApps(String filter) {
        appList.removeAllViews();
        String needle = filter.toLowerCase(Locale.ROOT).trim();
        PackageManager pm = getPackageManager();
        int count = 0;
        for (ResolveInfo info : apps) {
            String label = info.loadLabel(pm).toString();
            if (!label.toLowerCase(Locale.ROOT).contains(needle)) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(9), dp(12), dp(9));
            row.setBackgroundColor(Color.WHITE);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, dp(62));
            rowParams.bottomMargin = dp(7);
            appList.addView(row, rowParams);

            TextView icon = new TextView(this);
            icon.setText("●");
            icon.setTextColor(Color.rgb(82, 111, 145));
            icon.setTextSize(19);
            icon.setGravity(Gravity.CENTER);
            row.addView(icon, new LinearLayout.LayoutParams(dp(38), -1));

            TextView name = new TextView(this);
            name.setText(label);
            name.setTextColor(ink);
            name.setTextSize(15);
            name.setPadding(dp(8), 0, 0, 0);
            row.addView(name, new LinearLayout.LayoutParams(0, -1, 1));

            row.setOnClickListener(v -> {
                Intent launch = pm.getLaunchIntentForPackage(info.activityInfo.packageName);
                if (launch != null) startActivity(launch);
            });
            count++;
        }
        if (count == 0) {
            TextView empty = new TextView(this);
            empty.setText("No matching apps.");
            empty.setTextColor(muted);
            empty.setPadding(dp(8), dp(16), dp(8), dp(16));
            appList.addView(empty);
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
