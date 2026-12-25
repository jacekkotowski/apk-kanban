package pl.littlekanban;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.net.Uri;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.widget.Toast;

import java.util.TimeZone;

/**
 * A long note goes on here (PLAN.md section 22), also with the phone locked or another app in front: Android lets an app listen then only from
 * a foreground service, which must show a notification (a clock and Stop). The words go into the card's note once a minute, under a heading
 * for each part, and into one .md file in Documents/Little Kanban; the sound of a part goes into the card as soon as it is full.
 * VoiceActivity is its window. Everything runs on the main thread.
 */
public class VoiceService extends Service {
    interface Ui { void level(float l); void words(String t); void ended(); }

    private static final String CHANNEL = "voice", STOP = "stop";
    private static Voice voice; // the long note that runs, or null
    private static VoiceService self;
    private static long startedAt, startedWall, card;
    private static boolean stopping;
    private static final int FLUSH_MS = 60_000;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static long partWall; // when the part being recorded began
    private static boolean fresh, waiting; // the next words need the part's heading; a flush is due
    private static final StringBuilder pending = new StringBuilder(); // heard, not yet in the note
    private static String all = "", last = ""; // the whole text of this long note; the last words heard
    private static Uri file;
    static Ui ui;
    private PowerManager.WakeLock awake;

    static boolean running() { return voice != null; }
    static boolean stopping() { return stopping; }
    static String last() { return last; }
    static long startedAt() { return startedAt; }

    /** Takes a note that is being recorded over as a long one. to: the card it goes to, 0 for a new card at the top of Later. */
    static void take(Activity a, Voice v, long at, long to) {
        final Context c = a.getApplicationContext();
        voice = v; startedAt = at; startedWall = System.currentTimeMillis() - (android.os.SystemClock.elapsedRealtime() - at); card = to; stopping = false;
        partWall = startedWall; fresh = true; pending.setLength(0); all = last = ""; file = null;
        v.listener(new Voice.Listener() {
            @Override public void level(float l) { if (ui != null) ui.level(l); }
            @Override public void words(String t) { heard(c, t); }
            @Override public void part(byte[] dred, long ms) {
                flush(c); sound(c, dred, ms);
                partWall = System.currentTimeMillis(); fresh = true;
            }
            @Override public void done(String text, String why, byte[] dred, long ms) {
                if (!text.isEmpty()) heard(c, text);
                boolean ok = flush(c) & (dred == null || sound(c, dred, ms));
                end(c, (ok ? (to > 0 ? "Long note added to the card" : "Long note saved in Later") + (file != null ? " and in Documents/Little Kanban" : "") : "Not saved: the board has no Later column") + (why != null ? " (" + why + ")" : ""));
            }
            @Override public void failed(String why) { end(c, why); }
        });
        v.longer();
        try { a.startForegroundService(new Intent(c, VoiceService.class)); }
        catch (Exception e) { android.util.Log.e("kanban", "voice service did not start", e); } // it still records while the window is open
    }

    static void stopNote() {
        if (voice == null) return;
        voice.stop(); stopping = true;
        if (self != null) self.show();
    }

    /** Words as they come; a minute's worth is written at a time. */
    static void heard(Context c, String t) {
        if (fresh) { pending.append(VoiceNote.piece(VoiceNote.clock(partWall, TimeZone.getDefault()), t)); fresh = false; } else pending.append(VoiceNote.piece(null, t));
        last = t;
        if (ui != null) ui.words(t);
        if (!waiting) { waiting = true; main.postDelayed(() -> { waiting = false; flush(c); }, FLUSH_MS); }
    }

    /** What was heard goes into the note and the file. */
    private static boolean flush(Context c) {
        if (pending.length() == 0) return true;
        String p = pending.toString();
        try {
            if (!inCard(c, () -> Db.get(c).growNote(card, p))) return false;
        } catch (Exception e) { android.util.Log.e("kanban", "long note: words not saved", e); return false; } // they stay pending: the next flush tries again
        pending.setLength(0);
        all = VoiceNote.grow(all, p);
        write(c);
        return true;
    }

    private static boolean sound(Context c, byte[] dred, long ms) {
        try { return inCard(c, () -> Db.get(c).addVoiceToCard(card, ms, "", dred, partWall)); }
        catch (Exception e) { android.util.Log.e("kanban", "long note: sound not saved", e); return false; }
    }

    /** Runs it on the card of this note; without one, or when it was archived meanwhile, on a new card at the top of Later. */
    private static boolean inCard(Context c, java.util.function.BooleanSupplier what) {
        if (card > 0 && what.getAsBoolean()) return true;
        card = Db.get(c).addToLater(VoiceNote.longTitle(startedWall, TimeZone.getDefault()), "");
        return card > 0 && what.getAsBoolean();
    }

    /** The whole text as one Markdown file in Documents/Little Kanban; Android lets an app write its own files there without a permission (10 and newer). */
    private static void write(Context c) {
        if (Build.VERSION.SDK_INT < 29) return;
        try {
            if (file == null) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, VoiceNote.fileName(startedWall, TimeZone.getDefault()));
                v.put(MediaStore.MediaColumns.MIME_TYPE, "text/markdown");
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, "Documents/Little Kanban");
                file = c.getContentResolver().insert(MediaStore.Files.getContentUri("external"), v);
            }
            try (java.io.OutputStream o = c.getContentResolver().openOutputStream(file, "wt")) {
                o.write(("# " + VoiceNote.longTitle(startedWall, TimeZone.getDefault()) + "\n\n" + all + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
        } catch (Exception e) { android.util.Log.e("kanban", "long note: file not written", e); file = null; } // the card has the text; the next flush tries a new file
    }

    private static void end(Context c, String say) {
        voice = null; stopping = false;
        Toast.makeText(c, say, Toast.LENGTH_LONG).show();
        if (self != null) self.stopSelf();
        if (ui != null) ui.ended();
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        self = this;
        try { // always first: Android ends an app whose service does not show itself
            if (Build.VERSION.SDK_INT >= 30) startForeground(2, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE); else startForeground(2, note());
        } catch (Exception e) { android.util.Log.e("kanban", "voice service not in the foreground", e); }
        if (i != null && STOP.equals(i.getAction())) stopNote();
        if (voice == null) { stopSelf(); return START_NOT_STICKY; }
        if (awake == null) {
            awake = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "littlekanban:voice");
            awake.acquire(VoiceNote.LONG_MS + 300_000L);
        }
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        if (awake != null && awake.isHeld()) awake.release();
        if (self == this) self = null;
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent i) { return null; }

    private void show() { try { ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(2, note()); } catch (Exception e) { /* only the notification */ } }

    private Notification note() {
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(new NotificationChannel(CHANNEL, "Long note", NotificationManager.IMPORTANCE_LOW)); // no sound
        PendingIntent open = PendingIntent.getActivity(this, 3, new Intent(this, VoiceActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = new Notification.Builder(this, CHANNEL).setSmallIcon(getApplicationInfo().icon).setContentIntent(open).setOngoing(true).setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentTitle(stopping ? "Saving the long note\u2026" : "Recording a long note").setWhen(startedWall).setShowWhen(!stopping).setUsesChronometer(!stopping);
        if (!stopping) b.addAction(new Notification.Action.Builder(null, "Stop and save",
                PendingIntent.getService(this, 4, new Intent(this, VoiceService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }
}
