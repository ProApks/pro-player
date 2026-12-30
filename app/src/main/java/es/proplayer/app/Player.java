package es.proplayer.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.Media;
import org.videolan.libvlc.MediaPlayer;
import org.videolan.libvlc.interfaces.IMedia;
import org.videolan.libvlc.interfaces.IMediaList;
import org.videolan.libvlc.util.VLCVideoLayout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * El reproductor (motor de VLC). Hay uno solo para toda la app: la pantalla y el servicio de
 * segundo plano lo comparten. Todo se llama desde el hilo principal; abrir y parar van aparte.
 */
final class Player {

    static final class Item {
        String uri = "", title = "", sub = "", kind = "u";   // v = vídeo, a = audio, u = no se sabe
        long dur;

        static Item from(JSONObject o) {
            Item i = new Item();
            i.uri = o.optString("u");
            i.title = o.optString("t");
            i.sub = o.optString("s");
            i.kind = o.optString("k", "u");
            i.dur = o.optLong("d");
            return i;
        }

        JSONObject json() {
            JSONObject o = new JSONObject();
            try { o.put("u", uri).put("t", title).put("s", sub).put("k", kind).put("d", dur); } catch (JSONException ignored) { }
            return o;
        }
    }

    interface Listener {
        void onState();
        void onQueue();
        void onError(String msg);
    }

    private static Player instance;

    static Player get(Context c) {
        if (instance == null) instance = new Player(c.getApplicationContext());
        return instance;
    }

    final Context app;
    final SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private final List<Listener> listeners = new ArrayList<>();
    private final AudioManager am;

    private LibVLC vlc;
    private MediaPlayer mp;
    private VLCVideoLayout layout;          // donde se ve el vídeo (null = solo suena)

    final List<Item> queue = new ArrayList<>();
    private final List<Integer> order = new ArrayList<>();   // orden aleatorio
    int cur = -1;
    boolean playing, buffering, hasVideo, shuffle;
    int repeat;                              // 0 no, 1 toda la lista, 2 esta
    float rate = 1f;
    long pos, len;
    int vw, vh;
    private String scale = "SURFACE_BEST_FIT";

    private volatile int gen;
    private boolean want;                    // el usuario quiere que suene (aunque aún esté abriendo)
    private boolean started;                 // el archivo actual ya ha empezado
    private int errorsInRow;
    private long savedAt, pushedAt;
    private boolean resumeOnFocus;
    private boolean noisyOn;
    private long sleepAt;                    // hora de apagado (elapsedRealtime) o 0
    private boolean sleepEnd;                // apagar al terminar este archivo

    private Player(Context c) {
        app = c;
        prefs = c.getSharedPreferences("proplayer", Context.MODE_PRIVATE);
        am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        repeat = prefs.getInt("repeat", 0);
        shuffle = prefs.getBoolean("shuffle", false);
    }

    void add(Listener l) { if (!listeners.contains(l)) listeners.add(l); }
    void remove(Listener l) { listeners.remove(l); }
    private void state() { pushedAt = SystemClock.elapsedRealtime(); for (Listener l : new ArrayList<>(listeners)) l.onState(); }
    private void queueChanged() { for (Listener l : new ArrayList<>(listeners)) l.onQueue(); }
    private void error(String m) { for (Listener l : new ArrayList<>(listeners)) l.onError(m); }

    Item item() { return cur >= 0 && cur < queue.size() ? queue.get(cur) : null; }

    // ================= motor =================

    private void ensure() {
        if (mp != null) return;
        ArrayList<String> o = new ArrayList<>();
        o.add("--audio-time-stretch");                    // cambiar la velocidad sin voz de pito
        o.add("--freetype-rel-fontsize=" + prefs.getInt("subSize", 16));   // menos = más grande
        vlc = new LibVLC(app, o);
        vlc.setUserAgent("Pro Player", "ProPlayer/1.0");
        mp = new MediaPlayer(vlc);
        final MediaPlayer mine = mp;
        mp.setEventListener(e -> { if (mine == mp) event(e); });
        if (layout != null) attachNow();
    }

    /** Cierra el motor (al parar, o para aplicar un ajuste que solo se lee al crearlo). */
    private void release() {
        final MediaPlayer m = mp;
        final LibVLC v = vlc;
        gen++;
        mp = null;
        vlc = null;
        if (m == null) return;
        m.setEventListener(null);
        try { m.detachViews(); } catch (Exception ignored) { }
        exec.execute(() -> {
            try { m.stop(); } catch (Exception ignored) { }
            main.post(() -> {
                try { m.release(); } catch (Exception ignored) { }
                try { if (v != null) v.release(); } catch (Exception ignored) { }
            });
        });
    }

    void attach(VLCVideoLayout l) {
        layout = l;
        if (mp != null) attachNow();
    }

    private void attachNow() {
        try {
            mp.attachViews(layout, null, true, false);
            mp.setVideoScale(MediaPlayer.ScaleType.valueOf(scale));
        } catch (Exception e) { error("No se puede mostrar el vídeo: " + e.getMessage()); }
    }

    void detach() {
        if (layout == null) return;
        layout = null;
        if (mp != null) try { mp.detachViews(); } catch (Exception ignored) { }
    }

    void setScale(String s) {
        scale = s;
        if (mp != null && layout != null) try { mp.setVideoScale(MediaPlayer.ScaleType.valueOf(s)); } catch (Exception ignored) { }
    }

    private void event(MediaPlayer.Event e) {
        switch (e.type) {
            case MediaPlayer.Event.Opening:
                started = true;
                buffering = true;
                state();
                break;
            case MediaPlayer.Event.Buffering: {
                boolean b = e.getBuffering() < 100f;
                if (b != buffering) { buffering = b; state(); }
                break;
            }
            case MediaPlayer.Event.Playing:
                started = true;
                buffering = false;
                if (!want) { mp.pause(); break; }     // se pulsó pausa mientras abría
                playing = true;
                errorsInRow = 0;
                if (rate != 1f) mp.setRate(rate);
                applyVolume();
                tracks();
                state();
                break;
            case MediaPlayer.Event.Paused:
                playing = false;
                savePos();
                state();
                break;
            case MediaPlayer.Event.LengthChanged:
                len = e.getLengthChanged();
                state();
                break;
            case MediaPlayer.Event.TimeChanged:
                pos = e.getTimeChanged();
                if (SystemClock.elapsedRealtime() - pushedAt > 450) state();
                if (SystemClock.elapsedRealtime() - savedAt > 10000) savePos();
                if (sleepAt > 0 && SystemClock.elapsedRealtime() > sleepAt) { sleepAt = 0; pause(); }
                break;
            case MediaPlayer.Event.ESAdded:
            case MediaPlayer.Event.Vout:
                tracks();
                state();
                break;
            case MediaPlayer.Event.EndReached:
                if (started) ended();
                break;
            case MediaPlayer.Event.EncounteredError:
                failed("No se puede reproducir «" + name(item()) + "». El archivo puede estar dañado, protegido o no estar disponible.");
                break;
            default:
        }
    }

    private void tracks() {
        Item it = item();
        if (it == null || mp == null) return;
        if (it.kind.equals("a")) { hasVideo = false; return; }
        IMedia.VideoTrack t = null;
        try { t = mp.getCurrentVideoTrack(); } catch (Exception ignored) { }
        if (t != null && t.width > 0) {
            boolean turned = t.orientation >= 4;      // grabado en vertical con el móvil
            vw = turned ? t.height : t.width;
            vh = turned ? t.width : t.height;
        }
        if (!hasVideo) hasVideo = t != null || mp.getVideoTracksCount() > 0;
    }

    private void ended() {
        started = false;
        Item it = item();
        if (it != null) forget(it.uri);
        // Una lista (.m3u, .pls…) no suena: dentro lleva los archivos de verdad
        if (expand()) return;
        if (sleepEnd) { sleepEnd = false; playing = false; pos = 0; load(cur, 0, false); return; }
        if (repeat == 2) { load(cur, 0, true); return; }
        int n = step(1, true);
        if (n >= 0) load(n, -1, true);
        else { playing = false; pos = 0; load(cur, 0, false); }
    }

    private boolean expand() {
        if (mp == null) return false;
        IMedia m = mp.getMedia();
        if (m == null) return false;
        List<Item> found = new ArrayList<>();
        try {
            IMediaList l = m.subItems();
            if (l != null) {
                int n = Math.min(l.getCount(), 1000);
                for (int i = 0; i < n; i++) {
                    IMedia s = l.getMediaAt(i);
                    if (s == null) continue;
                    Item x = new Item();
                    x.uri = String.valueOf(s.getUri());
                    String t = s.getMeta(IMedia.Meta.Title);
                    x.title = t == null || t.isEmpty() ? Library.nameOf(x.uri) : t;
                    x.kind = Library.kindOf(x.uri);
                    found.add(x);
                    s.release();
                }
                l.release();
            }
        } catch (Exception ignored) { } finally { m.release(); }
        if (found.isEmpty()) return false;
        int at = cur;
        queue.remove(at);
        queue.addAll(at, found);
        reorder();
        queueChanged();
        load(at, 0, true);
        return true;
    }

    private void failed(String msg) {
        playing = false;
        buffering = false;
        started = false;
        error(msg);
        errorsInRow++;
        int n = errorsInRow < Math.min(5, queue.size()) ? step(1, true) : -1;
        if (n >= 0 && n != cur) load(n, -1, true);
        else { errorsInRow = 0; state(); }
    }

    static String name(Item i) { return i == null ? "" : i.title.isEmpty() ? Library.nameOf(i.uri) : i.title; }

    // ================= cola =================

    void play(List<Item> items, int index, long from) {
        if (items.isEmpty()) return;
        savePos();
        queue.clear();
        queue.addAll(items);
        cur = Math.max(0, Math.min(index, queue.size() - 1));
        errorsInRow = 0;
        reorder();
        queueChanged();
        load(cur, from, true);
    }

    void enqueue(List<Item> items, boolean next) {
        if (queue.isEmpty()) { play(items, 0, -1); return; }
        queue.addAll(next ? cur + 1 : queue.size(), items);
        reorder();
        queueChanged();
        saveQueue();
    }

    void removeAt(int i) {
        if (i < 0 || i >= queue.size() || i == cur) return;
        queue.remove(i);
        if (i < cur) cur--;
        reorder();
        queueChanged();
        saveQueue();
        state();
    }

    private void reorder() {
        order.clear();
        for (int i = 0; i < queue.size(); i++) order.add(i);
        if (shuffle) {
            Collections.shuffle(order);
            order.remove(Integer.valueOf(cur));
            if (cur >= 0) order.add(0, cur);
        }
    }

    /** Posición en la cola del siguiente (1) o del anterior (-1); -1 si no hay. */
    private int step(int d, boolean auto) {
        if (queue.isEmpty()) return -1;
        int p = order.indexOf(cur) + d;
        if (p < 0 || p >= order.size()) {
            if (auto && repeat != 1) return -1;
            p = (p + order.size()) % order.size();
        }
        return order.get(p);
    }

    void next() { int n = step(1, false); if (n >= 0) { savePos(); load(n, -1, true); } }

    void prev() {
        if (pos > 5000) { seek(0); return; }
        int n = step(-1, false);
        if (n >= 0) { savePos(); load(n, -1, true); }
    }

    void jump(int i) { if (i >= 0 && i < queue.size()) { savePos(); load(i, -1, true); } }

    void setShuffle(boolean b) { shuffle = b; prefs.edit().putBoolean("shuffle", b).apply(); reorder(); state(); }
    void setRepeat(int r) { repeat = r; prefs.edit().putInt("repeat", r).apply(); state(); }

    // ================= abrir =================

    /** from: milisegundos por donde empezar; -1 = por donde se quedó. */
    private void load(int index, long from, boolean go) {
        cur = index;
        final Item it = item();
        if (it == null) return;
        final long at = from >= 0 ? from : savedPos(it.uri);
        pos = at;
        len = it.dur;
        vw = vh = 0;
        hasVideo = it.kind.equals("v");
        started = false;
        saveQueue();
        if (!go) {                                  // terminado: se queda listo para volver a empezar
            playing = false;
            buffering = false;
            final int g0 = ++gen;
            final MediaPlayer m0 = mp;
            exec.execute(() -> { if (g0 == gen && m0 != null) try { m0.stop(); } catch (Exception ignored) { } });
            state();
            return;
        }
        ensure();
        focus();
        want = true;
        playing = true;
        buffering = true;
        final int g = ++gen;
        final MediaPlayer m = mp;
        final LibVLC v = vlc;
        final boolean hw = prefs.getBoolean("hw", true);
        exec.execute(() -> {
            if (g != gen) return;
            ParcelFileDescriptor fd = null;
            try {
                Media media;
                Uri u = Uri.parse(it.uri);
                String sch = u.getScheme();
                if ("content".equals(sch)) {
                    fd = app.getContentResolver().openFileDescriptor(u, "r");
                    if (fd == null) throw new java.io.IOException("sin acceso");
                    media = new Media(v, fd.getFileDescriptor());
                } else if (sch == null || it.uri.startsWith("/")) {
                    media = new Media(v, it.uri);
                } else {
                    media = new Media(v, u);
                }
                if (!hw) media.setHWDecoderEnabled(false, false);
                if (it.kind.equals("a")) media.addOption(":no-video");   // que la carátula no abra la pantalla de vídeo
                if (at > 0) media.addOption(":start-time=" + String.format(Locale.US, "%.1f", at / 1000f));
                m.setMedia(media);
                media.release();
                closeFd();
                openFd = fd;
                m.setEqualizer(equalizer());
                m.play();
            } catch (Exception e) {
                if (fd != null) try { fd.close(); } catch (Exception ignored) { }
                main.post(() -> { if (g == gen) failed("No se puede abrir «" + name(it) + "». Puede que se haya borrado, movido o que falte el USB."); });
            }
        });
        startService();
        state();
    }

    private ParcelFileDescriptor openFd;         // solo lo toca el hilo «exec»
    private void closeFd() { if (openFd != null) try { openFd.close(); } catch (Exception ignored) { } openFd = null; }

    private void startService() {
        Intent i = new Intent(app, PlayerService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(i); else app.startService(i);
        } catch (Exception ignored) { }
    }

    // ================= botones =================

    void toggle() { if (playing) pause(); else resume(); }

    void pause() {
        resumeOnFocus = false;
        doPause();
    }

    private void doPause() {
        want = false;
        if (mp == null || !playing) return;
        playing = false;
        if (mp.isPlaying()) mp.pause();
        savePos();
        state();
    }

    void resume() {
        if (item() == null) { restore(); if (item() == null) return; load(cur, -1, true); return; }
        if (mp == null || !started) { load(cur, pos > 0 ? pos : -1, true); return; }
        focus();
        want = true;
        playing = true;
        mp.play();
        startService();
        state();
    }

    void stop() {
        savePos();
        release();
        playing = false;
        buffering = false;
        started = false;
        sleepAt = 0;
        sleepEnd = false;
        cur = -1;
        queue.clear();
        order.clear();
        hasVideo = false;
        am.abandonAudioFocus(focusL);
        noisy(false);
        app.stopService(new Intent(app, PlayerService.class));
        queueChanged();
        state();
    }

    void seek(long ms) {
        if (item() == null) return;
        ms = Math.max(0, len > 0 ? Math.min(ms, len - 500) : ms);
        pos = ms;
        if (mp != null && started) { if (mp.isSeekable()) mp.setTime(ms); }
        state();
    }

    void setRate(float r) { rate = r; if (mp != null) mp.setRate(r); state(); }

    void sleep(int minutes) {                    // 0 = quitar, -1 = al terminar este
        sleepEnd = minutes < 0;
        sleepAt = minutes > 0 ? SystemClock.elapsedRealtime() + minutes * 60000L : 0;
        state();
    }

    // ================= pistas, subtítulos y sonido =================

    JSONObject info() {
        JSONObject o = new JSONObject();
        try {
            o.put("audio", new JSONArray()).put("subs", new JSONArray());
            if (mp == null) return o;
            o.put("audio", list(mp.getAudioTracks())).put("audioCur", mp.getAudioTrack());
            o.put("subs", list(mp.getSpuTracks())).put("subCur", mp.getSpuTrack());
            o.put("audioDelay", mp.getAudioDelay() / 1000).put("subDelay", mp.getSpuDelay() / 1000);
            JSONArray d = new JSONArray();
            IMedia m = mp.getMedia();
            if (m != null) {
                for (int i = 0; i < m.getTrackCount(); i++) {
                    IMedia.Track t = m.getTrack(i);
                    if (t == null) continue;
                    String s = t.codec == null ? "?" : t.codec;
                    if (t instanceof IMedia.VideoTrack) {
                        IMedia.VideoTrack x = (IMedia.VideoTrack) t;
                        s = "Vídeo: " + s + " · " + x.width + "×" + x.height;
                        if (x.frameRateDen > 0) s += " · " + Math.round(x.frameRateNum / (float) x.frameRateDen) + " fps";
                    } else if (t instanceof IMedia.AudioTrack) {
                        IMedia.AudioTrack x = (IMedia.AudioTrack) t;
                        s = "Audio: " + s + " · " + x.channels + " canales · " + x.rate / 1000f + " kHz";
                    } else if (t instanceof IMedia.SubtitleTrack) s = "Subtítulos: " + s;
                    if (t.bitrate > 0) s += " · " + t.bitrate / 1000 + " kbps";
                    if (t.language != null) s += " · " + t.language;
                    d.put(s);
                }
                m.release();
            }
            o.put("detail", d);
        } catch (Exception ignored) { }
        return o;
    }

    private static JSONArray list(MediaPlayer.TrackDescription[] t) throws JSONException {
        JSONArray a = new JSONArray();
        if (t != null) for (MediaPlayer.TrackDescription x : t) if (x.id != -1) a.put(new JSONObject().put("id", x.id).put("n", x.name));
        return a;
    }

    void audioTrack(int id) { if (mp != null) mp.setAudioTrack(id); }
    void subTrack(int id) { if (mp != null) mp.setSpuTrack(id); }
    void audioDelay(long ms) { if (mp != null) mp.setAudioDelay(ms * 1000); }
    void subDelay(long ms) { if (mp != null) mp.setSpuDelay(ms * 1000); }
    boolean addSub(Uri u) { return mp != null && mp.addSlave(IMedia.Slave.Type.Subtitle, u, true); }

    /** Tamaño de los subtítulos o tipo de decodificación: hay que volver a crear el motor. */
    void rebuild() {
        if (mp == null) return;
        boolean was = playing;
        long at = pos;
        release();
        started = false;
        playing = false;
        if (was) load(cur, at, true); else state();
    }

    private MediaPlayer.Equalizer equalizer() {
        try {
            JSONObject o = new JSONObject(prefs.getString("eq", "{}"));
            if (!o.optBoolean("on")) return null;
            MediaPlayer.Equalizer q = MediaPlayer.Equalizer.create();
            q.setPreAmp((float) o.optDouble("pre", 6));
            JSONArray b = o.getJSONArray("bands");
            for (int i = 0; i < b.length() && i < MediaPlayer.Equalizer.getBandCount(); i++) q.setAmp(i, (float) b.getDouble(i));
            return q;
        } catch (Exception e) { return null; }
    }

    void setEq(String json) {
        prefs.edit().putString("eq", json).apply();
        if (mp != null) mp.setEqualizer(equalizer());
    }

    /** Ajustes ya preparados del motor, para enseñarlos en la pantalla. */
    JSONArray eqPresets() {
        JSONArray a = new JSONArray();
        try {
            ensure();
            for (int i = 0; i < MediaPlayer.Equalizer.getPresetCount(); i++) {
                MediaPlayer.Equalizer q = MediaPlayer.Equalizer.createFromPreset(i);
                JSONArray b = new JSONArray();
                for (int k = 0; k < MediaPlayer.Equalizer.getBandCount(); k++) b.put((double) q.getAmp(k));
                a.put(new JSONObject().put("n", MediaPlayer.Equalizer.getPresetName(i)).put("pre", (double) q.getPreAmp()).put("bands", b));
            }
        } catch (Exception ignored) { }
        return a;
    }

    void setBoost(int percent) { prefs.edit().putInt("boost", percent).apply(); applyVolume(); }
    private boolean ducked;
    private void applyVolume() { if (mp != null) { int v = prefs.getInt("boost", 100); mp.setVolume(ducked ? v / 3 : v); } }

    // ================= convivir con otras apps =================

    @SuppressWarnings("deprecation")
    private void focus() {
        am.requestAudioFocus(focusL, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        noisy(true);
    }

    private final AudioManager.OnAudioFocusChangeListener focusL = f -> {
        if (f == AudioManager.AUDIOFOCUS_GAIN) {
            ducked = false;
            applyVolume();
            if (resumeOnFocus) { resumeOnFocus = false; resume(); }
        } else if (f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {   // el navegador habla: baja un poco
            ducked = true;
            applyVolume();
        } else if (f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {            // una llamada: pausa y luego sigue
            boolean was = playing;
            doPause();
            resumeOnFocus = was || resumeOnFocus;
        } else if (f == AudioManager.AUDIOFOCUS_LOSS) {
            pause();
        }
    };

    private final BroadcastReceiver noisyR = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { pause(); }   // se quitan los auriculares
    };

    private void noisy(boolean on) {
        if (on == noisyOn) return;
        noisyOn = on;
        try {
            if (on) app.registerReceiver(noisyR, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
            else app.unregisterReceiver(noisyR);
        } catch (Exception ignored) { }
    }

    // ================= seguir por donde ibas =================

    private JSONObject posMap() {
        try { return new JSONObject(prefs.getString("pos", "{}")); } catch (JSONException e) { return new JSONObject(); }
    }

    long savedPos(String uri) {
        JSONObject o = posMap().optJSONObject(uri);
        return o == null ? 0 : o.optLong("p");
    }

    private void savePos() {
        savedAt = SystemClock.elapsedRealtime();
        Item it = item();
        if (it == null || len < 300000) return;             // solo archivos de más de 5 minutos
        if (pos < 15000) return;
        if (pos > len * 0.96) { forget(it.uri); return; }
        try {
            JSONObject m = posMap();
            m.put(it.uri, it.json().put("p", pos).put("d", len).put("k", hasVideo ? "v" : it.kind).put("w", System.currentTimeMillis()));
            while (m.length() > 150) {                       // se olvida el más antiguo
                String old = null;
                long w = Long.MAX_VALUE;
                for (Iterator<String> k = m.keys(); k.hasNext(); ) {
                    String s = k.next();
                    long x = m.getJSONObject(s).optLong("w");
                    if (x < w) { w = x; old = s; }
                }
                if (old == null) break;
                m.remove(old);
            }
            prefs.edit().putString("pos", m.toString()).apply();
        } catch (JSONException ignored) { }
    }

    void forget(String uri) {
        JSONObject m = posMap();
        if (m.remove(uri) != null) prefs.edit().putString("pos", m.toString()).apply();
    }

    private void saveQueue() {
        JSONArray a = new JSONArray();
        int from = Math.max(0, cur - 100), to = Math.min(queue.size(), from + 400);
        for (int i = from; i < to; i++) a.put(queue.get(i).json());
        prefs.edit().putString("queue", a.toString()).putInt("queueCur", cur - from).apply();
    }

    private void restore() {
        try {
            JSONArray a = new JSONArray(prefs.getString("queue", "[]"));
            for (int i = 0; i < a.length(); i++) queue.add(Item.from(a.getJSONObject(i)));
            cur = queue.isEmpty() ? -1 : Math.max(0, Math.min(prefs.getInt("queueCur", 0), queue.size() - 1));
            reorder();
            queueChanged();
        } catch (JSONException ignored) { }
    }

    // ================= para la pantalla =================

    JSONObject json() {
        JSONObject o = new JSONObject();
        try {
            Item it = item();
            o.put("i", cur).put("n", queue.size());
            if (it != null) o.put("u", it.uri).put("t", name(it)).put("s", it.sub).put("k", it.kind);
            o.put("v", hasVideo).put("vw", vw).put("vh", vh).put("playing", playing).put("buf", buffering);
            o.put("pos", pos).put("len", len).put("rate", (double) rate).put("repeat", repeat).put("shuffle", shuffle);
            o.put("sleep", sleepEnd ? -1 : sleepAt > 0 ? Math.max(1, (sleepAt - SystemClock.elapsedRealtime()) / 60000 + 1) : 0);
        } catch (JSONException ignored) { }
        return o;
    }

    JSONArray queueJson() {
        JSONArray a = new JSONArray();
        for (Item i : queue) a.put(i.json());
        return a;
    }
}
