package ai.pocket.spotclock;

import android.service.dreams.DreamService;
import android.view.View;

/**
 * Screensaver: shown whenever the Spot is idle on power. Interactive, so a ringing timer or
 * alarm can be stopped / snoozed and the now-playing touch zones work; any other tap ends it.
 */
public class ClockDream extends DreamService {
    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(true);
        setFullscreen(true);
        setScreenBright(true);
        final ClockView view = new ClockView(this);
        view.setNightListener(new ClockView.NightListener() {
            @Override
            public void onNightChanged(boolean night, float brightness) {
                setScreenBright(true);
                android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.screenBrightness = brightness < 0 ? android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE : brightness;
                getWindow().setAttributes(lp);
            }
        });
        view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!view.handleTap()) finish();
            }
        });
        setContentView(view);
    }
}
