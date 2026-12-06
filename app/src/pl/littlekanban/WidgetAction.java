package pl.littlekanban;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import java.util.List;

/**
 * The widget's buttons Start, Stop and Resume (PLAN.md section 12). Not exported: only the PendingIntents NextWidget hands to the launcher reach it.
 * Each carries the card (START) or session (STOP, RESUME) the button was drawn for; the database is asked again before anything is written,
 * and when the board has moved on the widget is just painted again. The writes are the bridge's own (Focus), so the rules are in one place.
 */
public class WidgetAction extends BroadcastReceiver {
    static final String START = "pl.littlekanban.widget.START", STOP = "pl.littlekanban.widget.STOP", RESUME = "pl.littlekanban.widget.RESUME", EXTRA = "id";

    /** An explicit, immutable PendingIntent; each action has its own request code. */
    static PendingIntent intent(Context c, String action, long id) {
        String a = WidgetModel.START.equals(action) ? START : WidgetModel.STOP.equals(action) ? STOP : RESUME;
        int code = START.equals(a) ? 201 : STOP.equals(a) ? 202 : 203;
        Intent i = new Intent(c, WidgetAction.class).setAction(a).putExtra(EXTRA, id);
        return PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    @Override public void onReceive(Context ctx, Intent i) {
        Context c = ctx.getApplicationContext();
        try {
            if (i == null || i.getAction() == null) return;
            String a = i.getAction();
            long id = i.getLongExtra(EXTRA, -1);
            Db db = Db.get(c);
            TimerAlarm.handle(c); // settle first: a countdown that ended meanwhile is no longer open
            WidgetModel.Open open = db.widgetOpen();
            if (START.equals(a)) {
                List<WidgetModel.Card> doing = db.doingCards();
                // still #1 in Doing, still an ordinary card (not a parent with an open step), and nothing runs
                if (open == null && !doing.isEmpty() && doing.get(0).id == id && doing.get(0).step == null && Focus.startNext(c, db, id) > 0) return; // Db.changed painted it
            } else if (open != null && open.sessionId == id) {
                if (STOP.equals(a) && Focus.stop(c, db)) return;
                if (RESUME.equals(a) && !open.running && Focus.resume(c, db)) return;
            }
            NextWidget.refresh(c); // nothing was written: the widget was out of date
        } catch (Exception e) {
            android.util.Log.e("kanban", "widget action failed", e);
            NextWidget.refresh(c);
        }
    }
}
