package es.proplayer.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Mantiene la música en segundo plano, con la notificación y los mandos del volante o de los auriculares. */
public class PlayerService extends Service implements Player.Listener {

    private static final String CH = "player";
    private Player p;
    private MediaSession session;
    private final ExecutorService pool = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private String shown = "", artFor = "";
    private Bitmap art;

    @Override
    public void onCreate() {
        super.onCreate();
        p = Player.get(this);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(CH, "Reproducción", NotificationManager.IMPORTANCE_LOW);
            c.setShowBadge(false);
            getSystemService(NotificationManager.class).createNotificationChannel(c);
        }
        session = new MediaSession(this, "ProPlayer");
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { p.resume(); }
            @Override public void onPause() { p.pause(); }
            @Override public void onStop() { p.stop(); }
            @Override public void onSkipToNext() { p.next(); }
            @Override public void onSkipToPrevious() { p.prev(); }
            @Override public void onSeekTo(long ms) { p.seek(ms); }
            @Override public void onFastForward() { p.seek(p.pos + 10000); }
            @Override public void onRewind() { p.seek(p.pos - 10000); }
        }, main);
        session.setSessionActivity(open());
        session.setActive(true);
        p.add(this);
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        String a = i == null ? null : i.getAction();
        front();
        if (a != null) switch (a) {
            case "toggle": p.toggle(); break;
            case "next": p.next(); break;
            case "prev": p.prev(); break;
            case "close": p.stop(); return START_NOT_STICKY;
            default:
        }
        if (p.item() == null) { stopSelf(); return START_NOT_STICKY; }
        onState();
        return START_NOT_STICKY;
    }

    private void front() {
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(1, note());
        } catch (Exception ignored) { }
    }

    private int immutable() { return PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE; }

    private PendingIntent open() {
        return PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class).setAction("player")
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), immutable());
    }

    private PendingIntent act(String a) {
        return PendingIntent.getService(this, a.hashCode(), new Intent(this, PlayerService.class).setAction(a), immutable());
    }

    private Notification.Action btn(int icon, String t, String a) {
        return new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, icon), t, act(a)).build();
    }

    @SuppressWarnings("deprecation")
    private Notification note() {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        Player.Item it = p.item();
        b.setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(it == null ? "Pro Player" : Player.name(it))
                .setContentText(it == null ? "" : it.sub)
                .setContentIntent(open())
                .setDeleteIntent(act("close"))
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setShowWhen(false)
                .setOngoing(p.playing)
                .addAction(btn(android.R.drawable.ic_media_previous, "Anterior", "prev"))
                .addAction(btn(p.playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play, p.playing ? "Pausa" : "Reproducir", "toggle"))
                .addAction(btn(android.R.drawable.ic_media_next, "Siguiente", "next"))
                .addAction(btn(android.R.drawable.ic_menu_close_clear_cancel, "Cerrar", "close"))
                .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0, 1, 2));
        if (art != null) b.setLargeIcon(art);
        return b.build();
    }

    @Override
    public void onState() {
        Player.Item it = p.item();
        if (it == null) return;
        int st = p.buffering ? PlaybackState.STATE_BUFFERING : p.playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED;
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                        | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                        | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP
                        | PlaybackState.ACTION_FAST_FORWARD | PlaybackState.ACTION_REWIND)
                .setState(st, p.pos, p.playing ? p.rate : 0f).build());
        final String uri = it.uri;
        if (!uri.equals(artFor)) {
            artFor = uri;
            art = null;
            final boolean video = it.kind.equals("v");
            pool.execute(() -> {
                Bitmap b = Library.thumb(this, uri, video, 512);
                main.post(() -> { if (uri.equals(artFor)) { art = b; shown = ""; onState(); } });
            });
        }
        String now = uri + "|" + p.playing + "|" + p.len + "|" + Player.name(it);
        if (now.equals(shown)) return;            // la posición cambia cada momento: no se rehace el aviso
        shown = now;
        MediaMetadata.Builder m = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, Player.name(it))
                .putString(MediaMetadata.METADATA_KEY_ARTIST, it.sub)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, p.len);
        if (art != null) m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art);
        session.setMetadata(m.build());
        try { ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).notify(1, note()); } catch (Exception ignored) { }
    }

    @Override public void onQueue() { }
    @Override public void onError(String msg) { }

    /** Al quitar la app de recientes: si está en pausa se cierra; si suena, sigue. */
    @Override
    public void onTaskRemoved(Intent i) { if (!p.playing) p.stop(); }

    @Override
    public void onDestroy() {
        p.remove(this);
        session.setActive(false);
        session.release();
        pool.shutdown();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
