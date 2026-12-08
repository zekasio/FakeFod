package dev.fakefod;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.InputStream;

public class FodConfig {
    public static final String PREFS_NAME = "fake_fod_prefs";
    public static final String ACTION_UPDATE = "dev.fakefod.ACTION_UPDATE_CONFIG";
    public static final Uri CONFIG_URI = Uri.parse("content://dev.fakefod.config/settings");
    public static final Uri ICON_URI = Uri.parse("content://dev.fakefod.config/icon");
    public static final String CUSTOM_ICON_FILE = "custom_icon.png";

    // Original Samsung One UI & LockStar Lottie animations
    public static final int ANIM_RIPPLE = 0;
    public static final int ANIM_FLUID = 1;
    public static final int ANIM_PARTICLE = 2;
    public static final int ANIM_EMOJI = 3;
    public static final int ANIM_WHITE_CIRCLE = 4;
    public static final int ANIM_GREEN_CIRCLE = 5;

    // Icon styles
    public static final int ICON_CUSTOM_PURE = 0;
    public static final int ICON_CUSTOM_WITH_FP = 1;
    public static final int ICON_ONEUI_FP = 2;

    public static final String[] ANIM_NAMES = new String[]{
            "One UI — Ripple",
            "LockStar — Fluid",
            "LockStar — Particle",
            "LockStar — Emoji",
            "One UI — White Circle",
            "One UI — Green Circle"
    };

    public static final String[] ANIM_FILES = new String[]{
            "anims/ripple.json",
            "anims/fluid.json",
            "anims/particle.json",
            "anims/emoji.json",
            "anims/white_circle.json",
            "anims/green_circle.json"
    };

    public static final String[] ICON_NAMES = new String[]{
            "Custom Icon (Clean)",
            "Custom Icon + Fingerprint Glyph",
            "One UI Fingerprint Icon"
    };

    public int animStyle = ANIM_RIPPLE;
    public int iconStyle = ICON_CUSTOM_PURE;
    public int holdMs = 500;
    public int sizeDp = 64;
    public int animSizeDp = 380;
    public int animSpeedPct = 100;
    public int bottomDp = 146;
    public long iconVersion = 0L;

    public String getAnimAssetPath() {
        int idx = Math.max(0, Math.min(ANIM_FILES.length - 1, animStyle));
        return ANIM_FILES[idx];
    }

    public static File getCustomIconFile(Context ctx) {
        return new File(ctx.getFilesDir(), CUSTOM_ICON_FILE);
    }

    public static Bitmap loadCustomIconLocal(Context ctx) {
        File f = getCustomIconFile(ctx);
        if (f.exists() && f.length() > 0) {
            Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (bmp != null) return bmp;
        }
        try (InputStream is = ctx.getAssets().open("fod_icon.png")) {
            return BitmapFactory.decodeStream(is);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static Bitmap loadCustomIconViaProvider(Context ctx) {
        try (InputStream is = ctx.getContentResolver().openInputStream(ICON_URI)) {
            if (is != null) {
                Bitmap bmp = BitmapFactory.decodeStream(is);
                if (bmp != null) return bmp;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public static FodConfig loadFromPrefs(Context ctx) {
        FodConfig c = new FodConfig();
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        c.animStyle = sp.getInt("animStyle", ANIM_RIPPLE);
        c.iconStyle = sp.getInt("iconStyle", ICON_CUSTOM_PURE);
        c.holdMs = sp.getInt("holdMs", 500);
        c.sizeDp = sp.getInt("sizeDp", 64);
        c.animSizeDp = sp.getInt("animSizeDp", 380);
        c.animSpeedPct = sp.getInt("animSpeedPct", 100);
        c.bottomDp = sp.getInt("bottomDp", 146);
        c.iconVersion = sp.getLong("iconVersion", 0L);
        return c;
    }

    public void saveToPrefs(Context ctx) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putInt("animStyle", animStyle)
                .putInt("iconStyle", iconStyle)
                .putInt("holdMs", holdMs)
                .putInt("sizeDp", sizeDp)
                .putInt("animSizeDp", animSizeDp)
                .putInt("animSpeedPct", animSpeedPct)
                .putInt("bottomDp", bottomDp)
                .putLong("iconVersion", iconVersion)
                .apply();
    }

    public Intent toBroadcastIntent() {
        Intent i = new Intent(ACTION_UPDATE);
        i.putExtra("animStyle", animStyle);
        i.putExtra("iconStyle", iconStyle);
        i.putExtra("holdMs", holdMs);
        i.putExtra("sizeDp", sizeDp);
        i.putExtra("animSizeDp", animSizeDp);
        i.putExtra("animSpeedPct", animSpeedPct);
        i.putExtra("bottomDp", bottomDp);
        i.putExtra("iconVersion", iconVersion);
        return i;
    }

    public static FodConfig fromIntent(Intent i, FodConfig fallback) {
        FodConfig c = new FodConfig();
        c.animStyle = i.getIntExtra("animStyle", fallback.animStyle);
        c.iconStyle = i.getIntExtra("iconStyle", fallback.iconStyle);
        c.holdMs = i.getIntExtra("holdMs", fallback.holdMs);
        c.sizeDp = i.getIntExtra("sizeDp", fallback.sizeDp);
        c.animSizeDp = i.getIntExtra("animSizeDp", fallback.animSizeDp);
        c.animSpeedPct = i.getIntExtra("animSpeedPct", fallback.animSpeedPct);
        c.bottomDp = i.getIntExtra("bottomDp", fallback.bottomDp);
        c.iconVersion = i.getLongExtra("iconVersion", fallback.iconVersion);
        return c;
    }

    public static FodConfig loadFromProvider(Context ctx) {
        FodConfig c = new FodConfig();
        Cursor cur = null;
        try {
            cur = ctx.getContentResolver().query(CONFIG_URI, null, null, null, null);
            if (cur != null && cur.moveToFirst()) {
                c.animStyle = cur.getInt(0);
                c.iconStyle = cur.getInt(1);
                c.holdMs = cur.getInt(2);
                c.sizeDp = cur.getInt(3);
                c.bottomDp = cur.getInt(4);
                if (cur.getColumnCount() > 5) {
                    c.iconVersion = cur.getLong(5);
                }
                if (cur.getColumnCount() > 6) {
                    c.animSizeDp = cur.getInt(6);
                }
                if (cur.getColumnCount() > 7) {
                    c.animSpeedPct = cur.getInt(7);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return c;
    }
}
