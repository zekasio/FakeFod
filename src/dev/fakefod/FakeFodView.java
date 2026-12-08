package dev.fakefod;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;
import android.view.animation.LinearInterpolator;

import com.airbnb.lottie.LottieComposition;
import com.airbnb.lottie.LottieCompositionFactory;
import com.airbnb.lottie.LottieDrawable;
import com.airbnb.lottie.LottieResult;

import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class FakeFodView extends View {
    private static final ExecutorService LOADER_EXEC = Executors.newSingleThreadExecutor();
    private static final Map<String, LottieComposition> COMP_CACHE = new ConcurrentHashMap<>();

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scanArcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fpPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF arcRect = new RectF();
    private final RectF scanRect = new RectF();
    private final RectF iconRect = new RectF();

    private final AssetManager assetManager;
    private final Runnable onUnlock;
    private final float density;
    private Bitmap customIcon;
    private FodConfig config = new FodConfig();

    private final LottieDrawable effectDrawable = new LottieDrawable();
    private final LottieDrawable oneUiIconDrawable = new LottieDrawable();
    private FodEffectOverlay externalOverlay;
    private String loadedAnimPath = null;
    private boolean effectActive = false;

    private float scanProgress = 0f;
    private ValueAnimator scanAnimator;
    private ValueAnimator inlineEffectAnimator;
    private boolean isHolding = false;
    private boolean unlocking = false;

    public FakeFodView(Context context, AssetManager assetManager, Bitmap customIcon, FodConfig initialConfig, Runnable onUnlock) {
        super(context);
        this.assetManager = assetManager;
        this.customIcon = customIcon;
        if (initialConfig != null) {
            this.config = initialConfig;
        }
        this.onUnlock = onUnlock;
        this.density = context.getResources().getDisplayMetrics().density;

        bgPaint.setStyle(Paint.Style.FILL);
        bgPaint.setColor(Color.argb(92, 0, 0, 0));

        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(1.35f * density);
        ringPaint.setColor(Color.argb(150, 255, 255, 255));

        scanArcPaint.setStyle(Paint.Style.STROKE);
        scanArcPaint.setStrokeCap(Paint.Cap.ROUND);
        scanArcPaint.setStrokeWidth(2.6f * density);
        scanArcPaint.setColor(Color.argb(220, 175, 230, 255));

        fpPaint.setStyle(Paint.Style.STROKE);
        fpPaint.setStrokeCap(Paint.Cap.ROUND);
        fpPaint.setStrokeWidth(1.85f * density);
        fpPaint.setColor(Color.argb(235, 255, 255, 255));

        effectDrawable.setCallback(this);
        effectDrawable.setImagesAssetsFolder("");
        effectDrawable.setRepeatCount(0);

        oneUiIconDrawable.setCallback(this);
        loadOneUiIconAsync();
        loadSelectedAnimAsync();

        setClickable(false);
        setFocusable(false);
    }

    @Override
    protected boolean verifyDrawable(Drawable who) {
        return who == effectDrawable || who == oneUiIconDrawable || super.verifyDrawable(who);
    }

    @Override
    public void invalidateDrawable(Drawable drawable) {
        invalidate();
    }

    public void setCustomIcon(Bitmap bmp) {
        this.customIcon = bmp;
        invalidate();
    }

    public void setExternalOverlay(FodEffectOverlay overlay) {
        this.externalOverlay = overlay;
        if (overlay != null) {
            overlay.preload(config.getAnimAssetPath());
        }
    }

    public void setConfig(FodConfig newConfig) {
        if (newConfig != null) {
            boolean animChanged = !newConfig.getAnimAssetPath().equals(loadedAnimPath);
            this.config = newConfig;
            if (animChanged) {
                loadSelectedAnimAsync();
                if (externalOverlay != null) {
                    externalOverlay.preload(config.getAnimAssetPath());
                }
            }
            invalidate();
        }
    }

    private void loadOneUiIconAsync() {
        if (assetManager == null) return;
        LOADER_EXEC.execute(() -> {
            LottieComposition comp = loadComposition("anims/ic_fp_oneui.json");
            if (comp != null) {
                post(() -> {
                    oneUiIconDrawable.setComposition(comp);
                    oneUiIconDrawable.setProgress(1f);
                    invalidate();
                });
            }
        });
    }

    private void loadSelectedAnimAsync() {
        if (assetManager == null) return;
        final String path = config.getAnimAssetPath();
        loadedAnimPath = path;
        LottieComposition cached = COMP_CACHE.get(path);
        if (cached != null) {
            effectDrawable.setComposition(cached);
            return;
        }
        LOADER_EXEC.execute(() -> {
            LottieComposition comp = loadComposition(path);
            if (comp != null && path.equals(loadedAnimPath)) {
                post(() -> {
                    effectDrawable.setComposition(comp);
                    invalidate();
                });
            }
        });
    }

    private LottieComposition loadComposition(String assetPath) {
        LottieComposition cached = COMP_CACHE.get(assetPath);
        if (cached != null) return cached;
        try (InputStream is = assetManager.open(assetPath)) {
            LottieResult<LottieComposition> res = LottieCompositionFactory.fromJsonInputStreamSync(is, assetPath);
            LottieComposition comp = res != null ? res.getValue() : null;
            if (comp != null) {
                COMP_CACHE.put(assetPath, comp);
            }
            return comp;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float baseR = (config.sizeDp * 0.5f) * density;

        // 1. Original Samsung One UI / LockStar Lottie animation behind & around the FOD icon
        if (effectActive && effectDrawable.getComposition() != null) {
            int animSize = Math.min(getWidth(), getHeight());
            int left = (int) (cx - animSize / 2f);
            int top = (int) (cy - animSize / 2f);
            effectDrawable.setBounds(left, top, left + animSize, top + animSize);
            effectDrawable.draw(canvas);
        }

        float scale = 1f + 0.06f * scanProgress;
        canvas.save();
        canvas.scale(scale, scale, cx, cy);

        // 2. Icon rendering
        boolean useCustom = (customIcon != null) && (config.iconStyle != FodConfig.ICON_ONEUI_FP);
        if (useCustom) {
            iconRect.set(cx - baseR, cy - baseR, cx + baseR, cy + baseR);
            canvas.drawBitmap(customIcon, null, iconRect, bmpPaint);
            if (config.iconStyle == FodConfig.ICON_CUSTOM_WITH_FP) {
                fpPaint.setColor(Color.argb(215, 255, 255, 255));
                drawFingerprintGlyph(canvas, cx, cy, baseR * 0.56f);
            }
        } else if (oneUiIconDrawable.getComposition() != null) {
            canvas.drawCircle(cx, cy, baseR, bgPaint);
            canvas.drawCircle(cx, cy, baseR, ringPaint);
            int r = (int) (baseR * 0.92f);
            oneUiIconDrawable.setBounds((int) (cx - r), (int) (cy - r), (int) (cx + r), (int) (cy + r));
            oneUiIconDrawable.draw(canvas);
        } else {
            canvas.drawCircle(cx, cy, baseR, bgPaint);
            canvas.drawCircle(cx, cy, baseR, ringPaint);
            fpPaint.setColor(Color.argb(240, 255, 255, 255));
            drawFingerprintGlyph(canvas, cx, cy, baseR * 0.62f);
        }

        // 3. Subtle scanning progress ring while holding
        if (scanProgress > 0.001f && !unlocking) {
            float sr = baseR + 2.8f * density;
            scanRect.set(cx - sr, cy - sr, cx + sr, cy + sr);
            canvas.drawArc(scanRect, -90f, 360f * scanProgress, false, scanArcPaint);
        }

        canvas.restore();
    }

    private void drawFingerprintGlyph(Canvas canvas, float cx, float cy, float u) {
        arcRect.set(cx - u * 0.92f, cy - u * 1.02f, cx + u * 0.92f, cy + u * 0.96f);
        canvas.drawArc(arcRect, 200f, 140f, false, fpPaint);
        canvas.drawArc(arcRect, 355f, 45f, false, fpPaint);
        canvas.drawArc(arcRect, 145f, 40f, false, fpPaint);

        arcRect.set(cx - u * 0.70f, cy - u * 0.78f, cx + u * 0.70f, cy + u * 0.78f);
        canvas.drawArc(arcRect, 185f, 175f, false, fpPaint);
        canvas.drawArc(arcRect, 18f, 62f, false, fpPaint);
        canvas.drawArc(arcRect, 105f, 65f, false, fpPaint);

        arcRect.set(cx - u * 0.47f, cy - u * 0.54f, cx + u * 0.47f, cy + u * 0.60f);
        canvas.drawArc(arcRect, 195f, 165f, false, fpPaint);
        canvas.drawArc(arcRect, 15f, 110f, false, fpPaint);
        canvas.drawArc(arcRect, 140f, 38f, false, fpPaint);

        arcRect.set(cx - u * 0.24f, cy - u * 0.29f, cx + u * 0.24f, cy + u * 0.36f);
        canvas.drawArc(arcRect, 185f, 185f, false, fpPaint);
        canvas.drawArc(arcRect, 20f, 130f, false, fpPaint);

        canvas.drawLine(cx, cy - u * 0.04f, cx, cy + u * 0.22f, fpPaint);
    }

    private void playLottieEffect() {
        if (externalOverlay != null) {
            if (externalOverlay.play(config.getAnimAssetPath(), config.bottomDp)) {
                return;
            }
        }
        LottieComposition comp = effectDrawable.getComposition();
        if (comp != null) {
            if (inlineEffectAnimator != null) inlineEffectAnimator.cancel();
            effectActive = true;
            effectDrawable.setProgress(0f);
            long dur = Math.max(400L, (long) comp.getDuration());
            inlineEffectAnimator = ValueAnimator.ofFloat(0f, 1f);
            inlineEffectAnimator.setDuration(dur);
            inlineEffectAnimator.setInterpolator(new LinearInterpolator());
            inlineEffectAnimator.addUpdateListener(a -> {
                effectDrawable.setProgress((float) a.getAnimatedValue());
                invalidate();
            });
            inlineEffectAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    effectActive = false;
                    invalidate();
                }
            });
            inlineEffectAnimator.start();
            invalidate();
        }
    }

    private void stopLottieEffect() {
        if (externalOverlay != null) {
            externalOverlay.cancelIfEarly();
            return;
        }
        if (inlineEffectAnimator != null) {
            inlineEffectAnimator.cancel();
            inlineEffectAnimator = null;
        }
        if (effectActive) {
            effectActive = false;
            invalidate();
        }
    }

    public void triggerPreviewBurst() {
        cancelScan();
        final String path = config.getAnimAssetPath();
        LottieComposition cached = COMP_CACHE.get(path);
        if (cached != null) {
            effectDrawable.setComposition(cached);
            playLottieEffect();
        } else {
            LOADER_EXEC.execute(() -> {
                LottieComposition comp = loadComposition(path);
                if (comp != null && path.equals(loadedAnimPath)) {
                    post(() -> {
                        effectDrawable.setComposition(comp);
                        playLottieEffect();
                    });
                }
            });
        }
    }

    private void startHoldScan() {
        cancelScan();
        // Start the original One UI / LockStar Lottie animation IMMEDIATELY on finger touch, just like stock One UI!
        playLottieEffect();

        if (config.holdMs <= 20) {
            unlocking = true;
            performHapticFeedback(HapticFeedbackConstants.CONFIRM);
            postDelayed(() -> {
                unlocking = false;
                if (onUnlock != null) onUnlock.run();
            }, 140);
            return;
        }

        isHolding = true;
        scanAnimator = ValueAnimator.ofFloat(0f, 1f);
        scanAnimator.setDuration(config.holdMs);
        scanAnimator.setInterpolator(new LinearInterpolator());
        scanAnimator.addUpdateListener(a -> {
            scanProgress = (float) a.getAnimatedValue();
            invalidate();
        });
        scanAnimator.addListener(new AnimatorListenerAdapter() {
            private boolean canceled = false;

            @Override
            public void onAnimationCancel(Animator animation) {
                canceled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (!canceled && isHolding && !unlocking) {
                    isHolding = false;
                    unlocking = true;
                    scanProgress = 0f;
                    performHapticFeedback(HapticFeedbackConstants.CONFIRM);
                    invalidate();
                    if (onUnlock != null) {
                        onUnlock.run();
                    }
                    // Do NOT cancel the Lottie effect! Let it finish naturally at 1.0x speed over the Home Screen.
                    postDelayed(() -> unlocking = false, 200);
                }
            }
        });
        scanAnimator.start();
    }

    private void cancelScan() {
        isHolding = false;
        if (scanAnimator != null) {
            scanAnimator.cancel();
            scanAnimator = null;
        }
        if (scanProgress > 0f) {
            scanProgress = 0f;
            invalidate();
        }
        if (!unlocking) {
            stopLottieEffect();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        float dx = event.getX() - (getWidth() / 2f);
        float dy = event.getY() - (getHeight() / 2f);
        float hitRadius = ((config.sizeDp * 0.5f) + 12f) * density;
        boolean inside = (dx * dx + dy * dy) <= (hitRadius * hitRadius);

        if (action == MotionEvent.ACTION_DOWN) {
            if (!inside) {
                return false;
            }
            ViewParent parent = getParent();
            if (parent != null) {
                parent.requestDisallowInterceptTouchEvent(true);
            }
            if (!unlocking) {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                startHoldScan();
            }
            return true;
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (isHolding && !inside) {
                cancelScan();
            }
            return isHolding || unlocking;
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (isHolding) {
                cancelScan();
            }
            return true;
        }
        return false;
    }
}
