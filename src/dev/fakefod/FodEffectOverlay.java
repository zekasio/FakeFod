package dev.fakefod;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;

import com.airbnb.lottie.LottieComposition;
import com.airbnb.lottie.LottieCompositionFactory;
import com.airbnb.lottie.LottieDrawable;
import com.airbnb.lottie.LottieResult;
import com.airbnb.lottie.RenderMode;

import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.robv.android.xposed.XposedBridge;

/**
 * Hardware-accelerated, pre-attached non-touchable WindowManager overlay.
 * Avoids wm.addView / setComposition stalls during the lockscreen unlock transition.
 */
public class FodEffectOverlay extends View {
    private static final String TAG = "FakeFOD Overlay: ";
    private static final int[] CANDIDATE_TYPES = new int[]{
            2024, // TYPE_NAVIGATION_BAR_PANEL
            2021, // TYPE_SECURE_SYSTEM_OVERLAY
            2017, // TYPE_STATUS_BAR_SUB_PANEL
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY // 2038
    };

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final Map<String, LottieComposition> CACHE = new ConcurrentHashMap<>();

    private final WindowManager wm;
    private final AssetManager assetManager;
    private final float density;
    private final LottieDrawable lottieDrawable = new LottieDrawable();

    private boolean attached = false;
    private int activeType = -1;
    private String currentPath = null;
    private LottieComposition boundComp = null;
    private int currentBottomDp = 146;
    private int currentAnimSizeDp = 380;
    private int currentSpeedPct = 100;
    private int lastLayoutBottomDp = -1;
    private int lastLayoutAnimSizeDp = -1;
    private ValueAnimator animator;
    private int playSeq = 0;

    public FodEffectOverlay(Context context, AssetManager assetManager) {
        super(context);
        this.wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        this.assetManager = assetManager;
        this.density = context.getResources().getDisplayMetrics().density;

        setLayerType(View.LAYER_TYPE_HARDWARE, null);
        setVisibility(View.GONE);

        lottieDrawable.setCallback(this);
        lottieDrawable.setImagesAssetsFolder("");
        lottieDrawable.setRenderMode(RenderMode.HARDWARE);
        lottieDrawable.setApplyingOpacityToLayersEnabled(false);
        lottieDrawable.setRepeatCount(0);
    }

    public void preload(final String assetPath) {
        if (assetManager == null || assetPath == null) return;
        EXEC.execute(() -> {
            LottieComposition comp = loadComposition(assetPath);
            if (comp != null) {
                post(() -> {
                    ensureAttached();
                    if (boundComp == null) {
                        boundComp = comp;
                        lottieDrawable.setComposition(comp);
                    }
                });
            }
        });
    }

    private LottieComposition loadComposition(String assetPath) {
        LottieComposition c = CACHE.get(assetPath);
        if (c != null) return c;
        try (InputStream is = assetManager.open(assetPath)) {
            LottieResult<LottieComposition> res = LottieCompositionFactory.fromJsonInputStreamSync(is, assetPath);
            c = res != null ? res.getValue() : null;
            if (c != null) CACHE.put(assetPath, c);
            return c;
        } catch (Throwable t) {
            XposedBridge.log(TAG + "loadComposition failed for " + assetPath + ": " + t);
            return null;
        }
    }

    public boolean play(final String assetPath, int bottomDp, int animSizeDp, int speedPct) {
        currentPath = assetPath;
        currentBottomDp = bottomDp;
        currentAnimSizeDp = Math.max(160, Math.min(600, animSizeDp));
        currentSpeedPct = Math.max(25, Math.min(300, speedPct));
        LottieComposition cached = CACHE.get(assetPath);
        if (cached != null) {
            return startPlayback(cached);
        }
        EXEC.execute(() -> {
            LottieComposition comp = loadComposition(assetPath);
            if (comp != null && assetPath.equals(currentPath)) {
                post(() -> startPlayback(comp));
            }
        });
        return true;
    }

    private boolean startPlayback(LottieComposition comp) {
        final int mySeq = ++playSeq;
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        if (!ensureAttached()) {
            return false;
        }
        if (lastLayoutBottomDp != currentBottomDp || lastLayoutAnimSizeDp != currentAnimSizeDp) {
            updatePositionOnly();
        }
        if (boundComp != comp) {
            boundComp = comp;
            lottieDrawable.setComposition(comp);
        }

        lottieDrawable.setProgress(0f);
        if (getVisibility() != View.VISIBLE) {
            setVisibility(View.VISIBLE);
        }

        long durationMs = Math.max(120L, (long) (comp.getDuration() * 100.0 / currentSpeedPct));
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(durationMs);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            if (mySeq != playSeq) return;
            lottieDrawable.setProgress((float) a.getAnimatedValue());
            invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (mySeq == playSeq) {
                    setVisibility(View.GONE);
                }
            }
        });
        animator.start();
        invalidate();
        return true;
    }

    public void cancelIfEarly() {
        playSeq++;
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        setVisibility(View.GONE);
    }

    private WindowManager.LayoutParams buildParams(int type) {
        int sizePx = (int) (currentAnimSizeDp * density);
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int centerYFromTop = screenH - (int) (currentBottomDp * density);
        int topY = centerYFromTop - (sizePx / 2);

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                sizePx,
                sizePx,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT
        );
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.y = topY;
        lp.setTitle("FakeFodEffect");
        return lp;
    }

    private boolean ensureAttached() {
        if (wm == null) return false;
        if (attached && activeType != -1) {
            return true;
        }
        for (int type : CANDIDATE_TYPES) {
            try {
                wm.addView(this, buildParams(type));
                attached = true;
                activeType = type;
                lastLayoutBottomDp = currentBottomDp;
                lastLayoutAnimSizeDp = currentAnimSizeDp;
                return true;
            } catch (Throwable t) {
                XposedBridge.log(TAG + "addView failed for type=" + type + ": " + t);
            }
        }
        return false;
    }

    private void updatePositionOnly() {
        if (!attached || wm == null || activeType == -1) return;
        try {
            wm.updateViewLayout(this, buildParams(activeType));
            lastLayoutBottomDp = currentBottomDp;
            lastLayoutAnimSizeDp = currentAnimSizeDp;
        } catch (Throwable ignored) {}
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (getVisibility() != View.VISIBLE || lottieDrawable.getComposition() == null) return;
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        int s = Math.min(w, h);
        int left = (w - s) / 2;
        int top = (h - s) / 2;
        lottieDrawable.setBounds(left, top, left + s, top + s);
        lottieDrawable.draw(canvas);
    }
}
