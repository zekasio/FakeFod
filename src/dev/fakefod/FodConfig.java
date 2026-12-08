package dev.fakefod;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;

public class FodConfig {
    public static final String PREFS_NAME = "fake_fod_prefs";
    public static final String ACTION_UPDATE = "dev.fakefod.ACTION_UPDATE_CONFIG";
    public static final Uri CONFIG_URI = Uri.parse("content://dev.fakefod.config/settings");

    // Original Samsung One UI & LockStar Lottie animations
    public static final int ANIM_RIPPLE = 0;
    public static final int ANIM_FLUID = 1;
    public static final int ANIM_PARTICLE = 2;
    public static final int ANIM_EMOJI = 3;
    public static final int ANIM_WHITE_CIRCLE = 4;
    public static final int ANIM_GREEN_CIRCLE = 5;

    // Icon styles
    public static final int ICON_NOBG_PURE = 0;
    public static final int ICON_NOBG_WITH_FP = 1;
    public static final int ICON_ONEUI_FP = 2;

    public static final String[] ANIM_NAMES = new String[]{
            "One UI — Ripple (Orijinal Dalga)",
            "LockStar — Fluid (Orijinal Sıvı)",
            "LockStar — Particle (Orijinal Parçacık)",
            "LockStar — Emoji (Orijinal)",
            "One UI — White Circle (Orijinal Beyaz)",
            "One UI — Green Circle (Orijinal Yeşil)"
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
            "İndirdiğin nobg Küre (Saf)",
            "nobg Küre + Parmak İzi Çizgisi",
            "Orijinal One UI Parmak İzi"
    };

    public int animStyle = ANIM_RIPPLE;
    public int iconStyle = ICON_NOBG_PURE;
    public int holdMs = 500;
    public int sizeDp = 64;
    public int bottomDp = 146;

    public String getAnimAssetPath() {
        int idx = Math.max(0, Math.min(ANIM_FILES.length - 1, animStyle));
        return ANIM_FILES[idx];
    }

    public static FodConfig loadFromPrefs(Context ctx) {
        FodConfig c = new FodConfig();
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        c.animStyle = sp.getInt("animStyle", ANIM_RIPPLE);
        c.iconStyle = sp.getInt("iconStyle", ICON_NOBG_PURE);
        c.holdMs = sp.getInt("holdMs", 500);
        c.sizeDp = sp.getInt("sizeDp", 64);
        c.bottomDp = sp.getInt("bottomDp", 146);
        return c;
    }

    public void saveToPrefs(Context ctx) {
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putInt("animStyle", animStyle)
                .putInt("iconStyle", iconStyle)
                .putInt("holdMs", holdMs)
                .putInt("sizeDp", sizeDp)
                .putInt("bottomDp", bottomDp)
                .apply();
    }

    public Intent toBroadcastIntent() {
        Intent i = new Intent(ACTION_UPDATE);
        i.putExtra("animStyle", animStyle);
        i.putExtra("iconStyle", iconStyle);
        i.putExtra("holdMs", holdMs);
        i.putExtra("sizeDp", sizeDp);
        i.putExtra("bottomDp", bottomDp);
        return i;
    }

    public static FodConfig fromIntent(Intent i, FodConfig fallback) {
        FodConfig c = new FodConfig();
        c.animStyle = i.getIntExtra("animStyle", fallback.animStyle);
        c.iconStyle = i.getIntExtra("iconStyle", fallback.iconStyle);
        c.holdMs = i.getIntExtra("holdMs", fallback.holdMs);
        c.sizeDp = i.getIntExtra("sizeDp", fallback.sizeDp);
        c.bottomDp = i.getIntExtra("bottomDp", fallback.bottomDp);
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
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return c;
    }
}
