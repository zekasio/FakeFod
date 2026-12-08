package dev.fakefod;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

public class ConfigProvider extends ContentProvider {
    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        FodConfig c = FodConfig.loadFromPrefs(getContext());
        MatrixCursor mc = new MatrixCursor(new String[]{"animStyle", "iconStyle", "holdMs", "sizeDp", "bottomDp", "iconVersion", "animSizeDp", "animSpeedPct"});
        mc.addRow(new Object[]{c.animStyle, c.iconStyle, c.holdMs, c.sizeDp, c.bottomDp, c.iconVersion, c.animSizeDp, c.animSpeedPct});
        return mc;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (uri != null && uri.getPath() != null && uri.getPath().endsWith("/icon")) {
            File f = FodConfig.getCustomIconFile(getContext());
            if (f.exists() && f.length() > 0) {
                return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
            }
        }
        throw new FileNotFoundException("No custom icon set");
    }

    @Override public String getType(Uri uri) {
        if (uri != null && uri.getPath() != null && uri.getPath().endsWith("/icon")) {
            return "image/png";
        }
        return "vnd.android.cursor.item/dev.fakefod.config";
    }

    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
