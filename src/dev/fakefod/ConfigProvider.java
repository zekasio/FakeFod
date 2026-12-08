package dev.fakefod;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

public class ConfigProvider extends ContentProvider {
    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        FodConfig c = FodConfig.loadFromPrefs(getContext());
        MatrixCursor mc = new MatrixCursor(new String[]{"animStyle", "iconStyle", "holdMs", "sizeDp", "bottomDp"});
        mc.addRow(new Object[]{c.animStyle, c.iconStyle, c.holdMs, c.sizeDp, c.bottomDp});
        return mc;
    }

    @Override public String getType(Uri uri) { return "vnd.android.cursor.item/dev.fakefod.config"; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
