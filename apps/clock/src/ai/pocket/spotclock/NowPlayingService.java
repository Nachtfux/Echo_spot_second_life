package ai.pocket.spotclock;

import android.app.SearchManager;
import android.content.ComponentName;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.service.notification.NotificationListenerService;
import android.util.Log;

import java.util.List;
import java.util.Locale;

/**
 * Notification-listener access is what Android requires to read and control other apps' media
 * sessions. We only use it for that: title, artist, album, cover and position of whatever plays,
 * the media commands of ClockApi and the touch zones of the now-playing face.
 * Notifications themselves are ignored.
 */
public class NowPlayingService extends NotificationListenerService
        implements MediaSessionManager.OnActiveSessionsChangedListener {

    static final String PLAY_SEARCH = "PLAY_SEARCH";
    static final String PLAY_URI = "PLAY_URI";
    static final String PLAY = "PLAY";
    static final String PAUSE = "PAUSE";
    static final String NEXT = "NEXT";
    static final String PREVIOUS = "PREVIOUS";
    /** Face only: pause if playing, else play. */
    static final String PLAY_PAUSE = "PLAY_PAUSE";

    private static volatile NowPlayingService instance;

    private MediaSessionManager sessions;
    private volatile MediaController current;

    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            update();
        }

        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            // Another session may have started playing; re-pick on every state change.
            if (sessions != null) onActiveSessionsChanged(activeSessions());
            else update();
        }

        @Override
        public void onSessionDestroyed() {
            if (sessions != null) onActiveSessionsChanged(activeSessions());
        }
    };

    private ComponentName component() {
        return new ComponentName(this, NowPlayingService.class);
    }

    private List<MediaController> activeSessions() {
        try {
            return sessions.getActiveSessions(component());
        } catch (SecurityException e) {
            Log.w("SpotClock", "no media session access: " + e);
            return null;
        }
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        sessions = (MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
        try {
            sessions.addOnActiveSessionsChangedListener(this, component());
            onActiveSessionsChanged(sessions.getActiveSessions(component()));
            instance = this;
            Log.i("SpotClock", "now-playing listener connected");
        } catch (SecurityException e) {
            Log.w("SpotClock", "no media session access", e);
        }
    }

    @Override
    public void onListenerDisconnected() {
        instance = null;
        if (sessions != null) sessions.removeOnActiveSessionsChangedListener(this);
        attach(null);
        super.onListenerDisconnected();
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override
    public void onActiveSessionsChanged(List<MediaController> controllers) {
        MediaController pick = null;
        MediaController cur = current;
        if (controllers != null) {
            for (MediaController c : controllers) {
                PlaybackState s = c.getPlaybackState();
                if (s != null && s.getState() == PlaybackState.STATE_PLAYING) {
                    pick = c;
                    break;
                }
            }
            if (pick == null && cur != null) {
                for (MediaController c : controllers) {
                    if (c.getSessionToken().equals(cur.getSessionToken())) pick = c;
                }
            }
            if (pick == null && !controllers.isEmpty()) pick = controllers.get(0);
        }
        attach(pick);
    }

    private void attach(MediaController c) {
        MediaController cur = current;
        if (cur != null && (c == null || !cur.getSessionToken().equals(c.getSessionToken()))) {
            cur.unregisterCallback(callback);
            current = null;
        }
        if (c != null && current == null) {
            current = c;
            c.registerCallback(callback);
        }
        update();
    }

    private void update() {
        MediaController c = current;
        MediaMetadata m = c == null ? null : c.getMetadata();
        String title = m == null ? null : m.getString(MediaMetadata.METADATA_KEY_TITLE);
        if (title == null && m != null) title = m.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
        if (c == null || title == null || title.isEmpty()) {
            NowPlaying.clear();
            changed();
            return;
        }
        PlaybackState s = c.getPlaybackState();
        String artist = m.getString(MediaMetadata.METADATA_KEY_ARTIST);
        if (artist == null) artist = m.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
        Bitmap art = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (art == null) art = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (art == null) art = m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);

        NowPlaying.pkg = c.getPackageName();
        NowPlaying.title = title;
        NowPlaying.artist = artist;
        NowPlaying.album = m.getString(MediaMetadata.METADATA_KEY_ALBUM);
        NowPlaying.art = art;
        NowPlaying.duration = Math.max(0, m.getLong(MediaMetadata.METADATA_KEY_DURATION));
        NowPlaying.state = s == null ? 0 : s.getState();
        boolean playing = s != null && s.getState() == PlaybackState.STATE_PLAYING;
        NowPlaying.playing = playing;
        if (playing) NowPlaying.lastPlayingAt = SystemClock.elapsedRealtime();
        if (s != null) {
            NowPlaying.position = Math.max(0, s.getPosition());
            NowPlaying.positionAt = s.getLastPositionUpdateTime() > 0 ? s.getLastPositionUpdateTime() : SystemClock.elapsedRealtime();
            NowPlaying.speed = s.getPlaybackSpeed() > 0 ? s.getPlaybackSpeed() : 1f;
        }
        changed();
    }

    private void changed() {
        NowPlaying.changedAt = System.currentTimeMillis();
        VoiceLink.nowPlayingChanged(this);
    }

    // -------------------------------------------------------------- control --

    /**
     * Media command on the session of {@code pkg}, or on the active one when pkg is empty.
     * False when there is no such session (Spot Voice then falls back to its own way) or the
     * listener has no access. Any thread.
     */
    static boolean media(String op, String query, String focus, String uri, String pkg) {
        NowPlayingService s = instance;
        if (s == null || op == null) return false;
        try {
            return s.control(op.trim().toUpperCase(Locale.ROOT), query, focus, uri, pkg);
        } catch (Exception e) {
            Log.w("SpotClock", "media " + op + " failed: " + e);
            return false;
        }
    }

    private boolean control(String op, String query, String focus, String uri, String pkg) {
        MediaController c = controller(pkg);
        if (c == null) {
            Log.i("SpotClock", "media " + op + ": no session" + (pkg == null || pkg.isEmpty() ? "" : " of " + pkg));
            return false;
        }
        MediaController.TransportControls t = c.getTransportControls();
        if (PLAY_SEARCH.equals(op)) {
            String q = query == null ? "" : query;
            t.playFromSearch(q, searchExtras(q, focus));
        } else if (PLAY_URI.equals(op)) {
            if (uri == null || uri.isEmpty()) return false;
            t.playFromUri(Uri.parse(uri), new Bundle());
        } else if (PLAY.equals(op)) {
            t.play();
        } else if (PAUSE.equals(op)) {
            t.pause();
        } else if (NEXT.equals(op)) {
            t.skipToNext();
        } else if (PREVIOUS.equals(op)) {
            t.skipToPrevious();
        } else if (PLAY_PAUSE.equals(op)) {
            PlaybackState st = c.getPlaybackState();
            if (st != null && st.getState() == PlaybackState.STATE_PLAYING) t.pause();
            else t.play();
        } else {
            return false;
        }
        Log.i("SpotClock", "media " + op + " -> " + c.getPackageName());
        return true;
    }

    private MediaController controller(String pkg) {
        MediaController cur = current;
        if (pkg == null || pkg.isEmpty()) return cur;
        if (cur != null && pkg.equals(cur.getPackageName())) return cur;
        List<MediaController> list = sessions == null ? null : activeSessions();
        if (list == null) return null;
        for (MediaController c : list) {
            if (pkg.equals(c.getPackageName())) return c;
        }
        return null;
    }

    /**
     * playFromSearch extras: the focus ("artist", "album", "song", "playlist", "genre" or a
     * MediaStore content type) as EXTRA_MEDIA_FOCUS plus the matching EXTRA_MEDIA_* field.
     */
    static Bundle searchExtras(String query, String focus) {
        Bundle b = new Bundle();
        b.putString(SearchManager.QUERY, query);
        String f = focus == null ? "" : focus.trim().toLowerCase(Locale.ROOT);
        if (f.startsWith("vnd.android.cursor.item/")) f = f.substring("vnd.android.cursor.item/".length());
        if ("artist".equals(f)) {
            b.putString(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Artists.ENTRY_CONTENT_TYPE);
            b.putString(MediaStore.EXTRA_MEDIA_ARTIST, query);
        } else if ("album".equals(f)) {
            b.putString(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Albums.ENTRY_CONTENT_TYPE);
            b.putString(MediaStore.EXTRA_MEDIA_ALBUM, query);
        } else if ("song".equals(f) || "title".equals(f) || "track".equals(f) || "audio".equals(f)) {
            b.putString(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Media.ENTRY_CONTENT_TYPE);
            b.putString(MediaStore.EXTRA_MEDIA_TITLE, query);
        } else if ("playlist".equals(f)) {
            b.putString(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Playlists.ENTRY_CONTENT_TYPE);
            b.putString(MediaStore.EXTRA_MEDIA_PLAYLIST, query);
        } else if ("genre".equals(f)) {
            b.putString(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Genres.ENTRY_CONTENT_TYPE);
            b.putString(MediaStore.EXTRA_MEDIA_GENRE, query);
        }
        return b;
    }
}
