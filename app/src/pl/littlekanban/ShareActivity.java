package pl.littlekanban;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/** "Share to Little Kanban": plain text from another app becomes a card at the top of Later. No screen; the person stays where they were. */
public class ShareActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent i = getIntent();
        String msg = "Nothing to add";
        if (i != null && Intent.ACTION_SEND.equals(i.getAction())) {
            try {
                Capture c = Capture.from(str(i, Intent.EXTRA_SUBJECT), str(i, Intent.EXTRA_TEXT));
                if (c != null && Db.get(this).addToLater(c.title, c.note) > 0) msg = "Added to Later";
            } catch (Exception e) { android.util.Log.e("kanban", "share failed", e); }
        }
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        finish();
    }

    private static String str(Intent i, String key) {
        try { CharSequence c = i.getCharSequenceExtra(key); return c == null ? null : c.toString(); } catch (Exception e) { return null; }
    }
}
