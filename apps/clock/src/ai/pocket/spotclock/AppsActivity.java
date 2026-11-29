package ai.pocket.spotclock;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * App screen in the clock's look (board U11-Apps): rows of two, then three apps fitted to the
 * round display, favourites first, scrolling; rows shrink and fade towards the top and bottom
 * edge so they stay inside the circle. Pressed apps shrink a little. The "Zur Uhr" pill goes
 * back. Opened from the day face at the clock's brightness (never brighter). Sizes are in the
 * clock's 480-unit space so they don't depend on the display density.
 */
public class AppsActivity extends Activity {
    /** Window brightness 0..1 of the clock, -1 = system setting. */
    static final String EXTRA_BRIGHTNESS = "brightness";

    private static final List<String> FAVOURITES = Arrays.asList(
            "com.anthropic.claude", "com.spotify.music", "ai.pocket.heyclaude", "com.openai.chatgpt",
            "com.aurora.store", "com.android.settings");

    /** Cell 84 wide, icon 68, gap 26 between cells and 14 between rows (U11-Apps). */
    private static final float CELL_W = 84f;
    private static final float ICON = 68f;
    private static final float GAP = 26f;
    private static final float ROW_GAP = 14f;

    private float unit;   // px per 1/480 of the screen
    private int screenH;
    private LinearLayout list;
    private RoundScroll scroll;

    private static final class App {
        final ResolveInfo info;
        final String label;
        final Drawable icon;

        App(ResolveInfo info, String label, Drawable icon) {
            this.info = info;
            this.label = label;
            this.icon = icon;
        }
    }

    private int s(float v) {
        return Math.round(v * unit);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Real display size: the resources report the app area without the system bar (420 px),
        // but this window is immersive and uses the whole 480 px circle.
        android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(dm);
        unit = Math.min(dm.widthPixels, dm.heightPixels) / 480f;
        screenH = dm.heightPixels;

        float b = getIntent().getFloatExtra(EXTRA_BRIGHTNESS, -1f);
        if (b >= 0f && b <= 1f) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.screenBrightness = b;
            getWindow().setAttributes(lp);
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Theme.SLATE);

        scroll = new RoundScroll(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalFadingEdgeEnabled(true);
        scroll.setFadingEdgeLength(s(48));
        scroll.setClipToPadding(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setGravity(Gravity.CENTER_HORIZONTAL);
        list.setPadding(0, s(40), 0, s(24));
        scroll.addView(list, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // The list ends (and fades out) above "Zur Uhr", so no icon ever sits under the pill;
        // a half-faded row at the bottom shows that there is more to scroll.
        FrameLayout.LayoutParams scrollParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        scrollParams.bottomMargin = s(480 - 392);
        root.addView(scroll, scrollParams);
        root.addView(backPill(), backParams());
        setContentView(root);

        final Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<App> apps = loadApps(app);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing() && !isDestroyed()) buildRows(apps);
                    }
                });
            }
        }, "spotclock-apps").start();
    }

    /** "Zur Uhr": Surface pill, 2 px Ivory 40 % outline, 48 high, at board y 400-448. */
    private View backPill() {
        TextView back = new TextView(this);
        back.setText(R.string.back_to_clock);
        back.setSingleLine(true);
        back.setTextColor(Theme.IVORY);
        back.setTypeface(Theme.SANS_MEDIUM);
        back.setTextSize(TypedValue.COMPLEX_UNIT_PX, s(Theme.TEXT));
        back.setGravity(Gravity.CENTER);
        back.setBackground(pill(Theme.SURFACE));
        back.setMinWidth(s(140));
        back.setPadding(s(24), 0, s(24), 0);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                close();
            }
        });
        return back;
    }

    private FrameLayout.LayoutParams backParams() {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, s(Theme.TOUCH),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = s(32);
        return lp;
    }

    private Drawable pill(int color) {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_pressed}, pillShape(Theme.blend(color, Theme.IVORY, Theme.A12)));
        d.addState(new int[0], pillShape(color));
        return d;
    }

    private GradientDrawable pillShape(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setStroke(Math.max(1, s(2)), Theme.alpha(Theme.IVORY, Theme.A40));
        g.setCornerRadius(s(Theme.TOUCH / 2f));
        return g;
    }

    private void close() {
        finish();
        overridePendingTransition(R.anim.clock_fade_in, R.anim.clock_fade_out);
    }

    @Override
    public void onBackPressed() {
        close();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    // ---------------------------------------------------------------- apps --

    /** Off the UI thread: launchable apps (not this one), favourites first, then by name. */
    private static List<App> loadApps(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<App> apps = new ArrayList<>();
        try {
            for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
                if (c.getPackageName().equals(ri.activityInfo.packageName)) continue;
                apps.add(new App(ri, ri.loadLabel(pm).toString(), ri.loadIcon(pm)));
            }
        } catch (Exception e) {
            Log.w("SpotClock", "app list failed", e);
        }
        Collections.sort(apps, new Comparator<App>() {
            @Override
            public int compare(App a, App b) {
                int fa = FAVOURITES.indexOf(a.info.activityInfo.packageName);
                int fb = FAVOURITES.indexOf(b.info.activityInfo.packageName);
                if (fa < 0) fa = Integer.MAX_VALUE;
                if (fb < 0) fb = Integer.MAX_VALUE;
                if (fa != fb) return fa < fb ? -1 : 1;
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return apps;
    }

    private void buildRows(List<App> apps) {
        int[] rows = RoundLayout.rows(apps.size());
        int i = 0;
        for (int r = 0; r < rows.length; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_HORIZONTAL);
            for (int k = 0; k < rows[r]; k++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s(CELL_W), ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.leftMargin = s(GAP / 2f);
                lp.rightMargin = s(GAP / 2f);
                row.addView(cell(apps.get(i++)), lp);
            }
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.bottomMargin = s(ROW_GAP);
            row.setTag(rows[r]);
            list.addView(row, rp);
        }
        scroll.post(new Runnable() {
            @Override
            public void run() {
                scroll.fitRows();
            }
        });
    }

    private View cell(final App a) {
        AppCell cell = new AppCell(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImageDrawable(a.icon);
        cell.addView(icon, new LinearLayout.LayoutParams(s(ICON), s(ICON)));
        TextView label = new TextView(this);
        label.setText(a.label);
        label.setTextColor(Theme.IVORY);
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, s(Theme.SECONDARY));
        label.setTypeface(Theme.SANS);
        label.setGravity(Gravity.CENTER_HORIZONTAL);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = s(6);
        cell.addView(label, llp);
        cell.icon = icon;
        cell.setClickable(true);
        cell.setContentDescription(a.label);
        cell.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                launch(a.info);
            }
        });
        return cell;
    }

    private void launch(ResolveInfo ri) {
        Intent i = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(ri.activityInfo.packageName, ri.activityInfo.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            startActivity(i);
            finish();   // Home / Back from the app lands on the clock again
        } catch (Exception e) {
            Log.w("SpotClock", "cannot start " + ri.activityInfo.packageName, e);
        }
    }

    /** App cell: the icon shrinks and dims while pressed. */
    private static final class AppCell extends LinearLayout {
        ImageView icon;
        private boolean down;

        AppCell(Context c) {
            super(c);
        }

        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            boolean p = isPressed();
            if (p == down || icon == null) return;
            down = p;
            icon.animate().scaleX(p ? 0.9f : 1f).scaleY(p ? 0.9f : 1f).alpha(p ? Theme.A70 : 1f)
                    .setDuration(p ? 90 : 160).start();
        }
    }

    /** Scroll view that fits every row into the circle at its current height. */
    private final class RoundScroll extends ScrollView {
        RoundScroll(Context c) {
            super(c);
        }

        @Override
        protected void onScrollChanged(int l, int t, int oldl, int oldt) {
            super.onScrollChanged(l, t, oldl, oldt);
            fitRows();
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            fitRows();
        }

        void fitRows() {
            if (list == null) return;
            int top = getTop() - getScrollY() + list.getTop();
            for (int i = 0; i < list.getChildCount(); i++) {
                View row = list.getChildAt(i);
                Object tag = row.getTag();
                int n = tag instanceof Integer ? (Integer) tag : 3;
                float centerPx = top + row.getTop() + row.getHeight() / 2f;
                float y = (centerPx - screenH / 2f) / unit;
                float half = (n * CELL_W + (n - 1) * GAP) / 2f;
                float k = RoundLayout.fit(y, half, Theme.RIM, 16f);
                row.setScaleX(k);
                row.setScaleY(k);
                row.setAlpha(k >= 1f ? 1f : Math.max(0f, (k - RoundLayout.MIN_SCALE) / (1f - RoundLayout.MIN_SCALE)));
            }
        }
    }
}
