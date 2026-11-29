package ai.pocket.spotclock;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;

/**
 * The clock as an app (tap to close) or home screen (tap on the day face for the apps screen);
 * shown over the lock screen while a timer or alarm rings. Also the place to set the weather
 * location, e.g.:
 *   adb shell am start -n ai.pocket.spotclock/.ClockActivity --es lat 52.52 --es lon 13.40 --es place Berlin
 */
public class ClockActivity extends Activity {
    private ClockView view;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handleConfig(getIntent());
        showIfRinging();
        if (isHome()) ensureWallpaper();
        final ClockView view = new ClockView(this);
        this.view = view;
        view.setNightListener(new ClockView.NightListener() {
            @Override
            public void onNightChanged(boolean night, float brightness) {
                WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.screenBrightness = brightness < 0 ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE : brightness;
                getWindow().setAttributes(lp);
            }
        });
        view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // Ringing: Stop / Snooze; now playing: controls; night: big time; day: apps screen or close.
                if (view.handleTap()) return;
                if (isHome()) openApps();
                else finish();
            }
        });
        setContentView(view);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleConfig(intent);
        showIfRinging();
    }

    /** RingService starts us when it rings: then show over the lock screen and switch the screen on. */
    private void showIfRinging() {
        boolean ringing = RingService.ringing != null;
        setShowWhenLocked(ringing);
        setTurnScreenOn(ringing);
        if (view != null) hideSystemBars();   // the flag change can bring the bars back
    }

    @Override
    public void onBackPressed() {
        if (!isHome()) super.onBackPressed();   // as home screen there is nothing to go back to
    }

    /** True when the system started us as the home screen (not from the app list). */
    private boolean isHome() {
        Intent i = getIntent();
        return i != null && i.hasCategory(Intent.CATEGORY_HOME);
    }

    /**
     * Opens our own app screen (AppsActivity) at the clock's current brightness, so it is never
     * brighter than the clock; its "Back to clock" button or Home brings the clock back.
     */
    private void openApps() {
        Intent i = new Intent(this, AppsActivity.class);
        if (view != null) i.putExtra(AppsActivity.EXTRA_BRIGHTNESS, view.brightness());
        startActivity(i);
        overridePendingTransition(R.anim.clock_fade_in, R.anim.clock_fade_out);
    }

    /** One-time: plain dark wallpaper (seen behind the lock screen and in recents) to match the clock. */
    private void ensureWallpaper() {
        android.content.SharedPreferences p = Weather.prefs(this);
        if (p.getBoolean("wallpaper_v1", false)) return;
        try {
            android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(480, 480, android.graphics.Bitmap.Config.ARGB_8888);
            bmp.eraseColor(Theme.SLATE);
            android.app.WallpaperManager wm = android.app.WallpaperManager.getInstance(this);
            wm.setBitmap(bmp, null, true, android.app.WallpaperManager.FLAG_SYSTEM | android.app.WallpaperManager.FLAG_LOCK);
            p.edit().putBoolean("wallpaper_v1", true).apply();
            Log.i("SpotClock", "dark wallpaper set");
        } catch (Exception e) {
            Log.w("SpotClock", "wallpaper failed", e);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemBars();
        RingService.setFaceInFront(true);
    }

    @Override
    protected void onPause() {
        RingService.setFaceInFront(false);
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
    }

    private static final int IMMERSIVE = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE;

    private final Runnable rehide = new Runnable() {
        @Override
        public void run() {
            hideSystemBars();
        }
    };

    /**
     * Full screen without status and navigation bar. Also after onNewIntent (ringing starts while
     * the clock is in front) and when the bars come back without a swipe (window flags changed).
     */
    private void hideSystemBars() {
        View d = getWindow().getDecorView();
        d.setSystemUiVisibility(IMMERSIVE);
        d.setOnSystemUiVisibilityChangeListener(new View.OnSystemUiVisibilityChangeListener() {
            @Override
            public void onSystemUiVisibilityChange(int visibility) {
                if ((visibility & View.SYSTEM_UI_FLAG_HIDE_NAVIGATION) == 0) {
                    d.removeCallbacks(rehide);
                    d.postDelayed(rehide, 2000);
                }
            }
        });
    }

    private void handleConfig(Intent intent) {
        if (intent == null) return;
        String lat = intent.getStringExtra("lat");
        String lon = intent.getStringExtra("lon");
        if (lat == null || lon == null) return;
        boolean ok = Weather.setLocation(this, lat, lon, intent.getStringExtra("place"));
        Log.i("SpotClock", ok ? "location set: " + lat + "," + lon : "invalid location: " + lat + "," + lon);
        if (ok && view != null) view.locationChanged();
    }
}
