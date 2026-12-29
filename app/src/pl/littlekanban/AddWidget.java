package pl.littlekanban;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** One orange + on the home screen: a tap opens the app ready to type a new card in Later, as the icon's "Add to Later" (0.8.0-beta6). */
public class AddWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        PendingIntent p = PendingIntent.getActivity(c, 112, new Intent(c, MainActivity.class).setAction(MainActivity.ACTION_ADD)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String pk = c.getPackageName();
        RemoteViews v = new RemoteViews(pk, c.getResources().getIdentifier("widget_add", "layout", pk));
        v.setOnClickPendingIntent(c.getResources().getIdentifier("wa_add", "id", pk), p);
        for (int id : ids) m.updateAppWidget(id, v);
    }
}
