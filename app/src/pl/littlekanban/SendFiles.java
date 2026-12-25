package pl.littlekanban;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Hands the one file that was shared (Send) to the app he chose. Not exported: another app reads a file only with the permission that goes
 * with the share, only for that file, and only to read. Nothing but the cache folder "share" can be named.
 */
public class SendFiles extends ContentProvider {
    static final String AUTHORITY = "pl.littlekanban.send";

    private File file(Uri u) throws FileNotFoundException {
        String n = u.getLastPathSegment();
        File f = n == null || u.getPathSegments().size() != 1 || n.contains("/") || n.startsWith(".") ? null : new File(Send.dir(getContext()), n);
        if (f == null || !f.isFile()) throw new FileNotFoundException("no such shared file");
        return f;
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri u) { return Send.TYPE; }
    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException("read only");
        return ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    /** Its name and size, which the other app shows. */
    @Override public Cursor query(Uri u, String[] cols, String sel, String[] args, String sort) {
        String[] want = cols == null ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : cols;
        MatrixCursor c = new MatrixCursor(want);
        try {
            File f = file(u);
            Object[] row = new Object[want.length];
            for (int i = 0; i < want.length; i++) row[i] = OpenableColumns.DISPLAY_NAME.equals(want[i]) ? f.getName() : OpenableColumns.SIZE.equals(want[i]) ? f.length() : null;
            c.addRow(row);
        } catch (FileNotFoundException e) { /* an empty answer */ }
        return c;
    }
    @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u, String sel, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u, ContentValues v, String sel, String[] args) { throw new UnsupportedOperationException(); }
}
