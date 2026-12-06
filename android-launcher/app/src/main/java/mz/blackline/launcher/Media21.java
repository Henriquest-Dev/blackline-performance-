package mz.blackline.launcher;

import android.annotation.TargetApi;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;

import java.util.List;

/** Now-playing from any media app (Android 5+). Only loaded on API 21+, so old head units never touch these classes. */
@TargetApi(21)
final class Media21 {
    interface Cb { void onMedia(String title, String artist, Bitmap art, String pkg, boolean playing); }

    private final Context c;
    private final Cb cb;
    private MediaSessionManager msm;
    private MediaController ctl;
    private final Handler h = new Handler(Looper.getMainLooper());

    private final MediaController.Callback ccb = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata m) { push(); }
        @Override public void onPlaybackStateChanged(PlaybackState s) { push(); }
        @Override public void onSessionDestroyed() { pick(null); }
    };

    private final MediaSessionManager.OnActiveSessionsChangedListener sl =
            new MediaSessionManager.OnActiveSessionsChangedListener() {
                @Override public void onActiveSessionsChanged(List<MediaController> list) { pick(list); }
            };

    Media21(Context c, Cb cb) { this.c = c; this.cb = cb; }

    boolean start() {
        try {
            msm = (MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE);
            ComponentName cn = new ComponentName(c, MediaListener.class);
            msm.addOnActiveSessionsChangedListener(sl, cn, h);
            pick(msm.getActiveSessions(cn));
            return true;
        } catch (Throwable e) { // no permission yet
            return false;
        }
    }

    void stop() {
        try { if (msm != null) msm.removeOnActiveSessionsChangedListener(sl); } catch (Throwable ignored) { }
        if (ctl != null) try { ctl.unregisterCallback(ccb); } catch (Throwable ignored) { }
        ctl = null;
    }

    private void pick(List<MediaController> list) {
        if (ctl != null) try { ctl.unregisterCallback(ccb); } catch (Throwable ignored) { }
        ctl = null;
        if (list == null && msm != null) {
            try { list = msm.getActiveSessions(new ComponentName(c, MediaListener.class)); } catch (Throwable ignored) { }
        }
        if (list != null && !list.isEmpty()) {
            MediaController best = list.get(0);
            for (MediaController m : list) {
                PlaybackState s = m.getPlaybackState();
                if (s != null && s.getState() == PlaybackState.STATE_PLAYING) { best = m; break; }
            }
            ctl = best;
            ctl.registerCallback(ccb, h);
        }
        push();
    }

    private void push() {
        if (ctl == null) { cb.onMedia(null, null, null, null, false); return; }
        MediaMetadata m = ctl.getMetadata();
        String title = null, artist = null; Bitmap art = null;
        if (m != null) {
            title = m.getString(MediaMetadata.METADATA_KEY_TITLE);
            artist = m.getString(MediaMetadata.METADATA_KEY_ARTIST);
            if (artist == null) artist = m.getString(MediaMetadata.METADATA_KEY_ALBUM);
            art = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (art == null) art = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
        }
        PlaybackState s = ctl.getPlaybackState();
        boolean playing = s != null && s.getState() == PlaybackState.STATE_PLAYING;
        cb.onMedia(title, artist, art, ctl.getPackageName(), playing);
    }

    /** Returns false if no session, so the caller falls back to media keys. */
    boolean cmd(int which) {
        if (ctl == null) return false;
        MediaController.TransportControls tc = ctl.getTransportControls();
        PlaybackState s = ctl.getPlaybackState();
        boolean playing = s != null && s.getState() == PlaybackState.STATE_PLAYING;
        if (which == 0) { if (playing) tc.pause(); else tc.play(); }
        else if (which == 1) tc.skipToNext();
        else tc.skipToPrevious();
        return true;
    }
}
