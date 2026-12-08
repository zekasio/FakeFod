package dev.fakefod;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.io.InputStream;
import java.lang.ref.WeakReference;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class FakeFodHook implements IXposedHookLoadPackage {
    private static final String TAG = "FakeFOD: ";
    private static final String SYSTEMUI_PKG = "com.android.systemui";
    private static final String MODULE_PKG = "dev.fakefod";
    private static final int STATE_KEYGUARD = 1;
    private static final int CANVAS_DP = 128; // Compact hardware-friendly FOD hit box (Lottie plays in FodEffectOverlay)

    private volatile Handler mainHandler;
    private volatile WeakReference<Object> mediatorRef = new WeakReference<>(null);
    private volatile WeakReference<Object> statusBarStateRef = new WeakReference<>(null);
    private volatile WeakReference<FakeFodView> fodViewRef = new WeakReference<>(null);
    private volatile boolean receiverRegistered = false;
    private volatile FodConfig config = new FodConfig();
    private volatile long loadedIconVersion = -1L;
    private volatile AssetManager cachedModAssets = null;

    private volatile int currentState = 0;
    private volatile boolean isDozing = false;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!SYSTEMUI_PKG.equals(lpparam.packageName) || !SYSTEMUI_PKG.equals(lpparam.processName)) {
            return;
        }
        try {
            lpparam.classLoader.loadClass("com.android.systemui.shade.NotificationShadeWindowView");
        } catch (Throwable ignored) {
            return;
        }
        XposedBridge.log(TAG + "Initializing v3 (Original One UI Lottie) in com.android.systemui");

        hookKeyguardViewMediator(lpparam.classLoader);
        hookStatusBarStateController(lpparam.classLoader);
        hookLockStar(lpparam.classLoader);
        hookNotificationShadeWindowView(lpparam.classLoader);
    }

    private AssetManager getModuleAssets(Context ctx) {
        try {
            Context modCtx = ctx.createPackageContext(MODULE_PKG, Context.CONTEXT_IGNORE_SECURITY);
            return modCtx.getAssets();
        } catch (Throwable t) {
            XposedBridge.log(TAG + "Could not get module assets: " + t);
            return null;
        }
    }

    private Bitmap loadActiveIcon(Context ctx, AssetManager am) {
        Bitmap custom = FodConfig.loadCustomIconViaProvider(ctx);
        if (custom != null) {
            XposedBridge.log(TAG + "Loaded user-selected custom icon (" + custom.getWidth() + "x" + custom.getHeight() + ")");
            return custom;
        }
        if (am == null) return null;
        try (InputStream is = am.open("fod_icon.png")) {
            return BitmapFactory.decodeStream(is);
        } catch (Throwable t) {
            XposedBridge.log(TAG + "Could not load default fod_icon.png: " + t);
            return null;
        }
    }

    private void hookKeyguardViewMediator(ClassLoader cl) {
        try {
            Class<?> cls = XposedHelpers.findClass("com.android.systemui.keyguard.KeyguardViewMediator", cl);
            XposedBridge.hookAllConstructors(cls, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    mediatorRef = new WeakReference<>(param.thisObject);
                    XposedBridge.log(TAG + "Captured KeyguardViewMediator");
                }
            });

            XposedBridge.hookAllMethods(cls, "setDozing", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.args != null && param.args.length > 0 && param.args[0] instanceof Boolean) {
                        isDozing = (Boolean) param.args[0];
                        scheduleUpdateVisibility(0);
                    }
                }
            });

            XposedBridge.hookAllMethods(cls, "setShowingLocked", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    scheduleUpdateVisibility(0);
                    scheduleUpdateVisibility(180);
                }
            });

            XposedBridge.hookAllMethods(cls, "onStartedGoingToSleep", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    isDozing = true;
                    scheduleUpdateVisibility(0);
                }
            });

            XposedBridge.hookAllMethods(cls, "onStartedWakingUp", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    isDozing = false;
                    scheduleUpdateVisibility(0);
                    scheduleUpdateVisibility(150);
                    scheduleUpdateVisibility(400);
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + "Failed hooking KeyguardViewMediator: " + t);
        }
    }

    private void hookStatusBarStateController(ClassLoader cl) {
        try {
            Class<?> cls = XposedHelpers.findClass("com.android.systemui.statusbar.StatusBarStateControllerImpl", cl);
            XposedBridge.hookAllConstructors(cls, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    statusBarStateRef = new WeakReference<>(param.thisObject);
                    try {
                        Object st = XposedHelpers.callMethod(param.thisObject, "getState");
                        if (st instanceof Integer) currentState = (Integer) st;
                    } catch (Throwable ignored) {}
                    scheduleUpdateVisibility(0);
                }
            });

            XposedBridge.hookAllMethods(cls, "setState", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    statusBarStateRef = new WeakReference<>(param.thisObject);
                    if (param.args != null && param.args.length > 0 && param.args[0] instanceof Integer) {
                        currentState = (Integer) param.args[0];
                        scheduleUpdateVisibility(0);
                        scheduleUpdateVisibility(150);
                    }
                }
            });

            XposedBridge.hookAllMethods(cls, "setDozeAmountInternal", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.args != null && param.args.length > 0 && param.args[0] instanceof Float) {
                        float amt = (Float) param.args[0];
                        isDozing = amt > 0.25f;
                        scheduleUpdateVisibility(0);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + "Failed hooking StatusBarStateControllerImpl: " + t);
        }
    }

    private void hookLockStar(ClassLoader cl) {
        try {
            Class<?> lsContainer = XposedHelpers.findClass("com.android.systemui.lockstar.LockStarViewContainer", cl);
            XposedBridge.hookAllMethods(lsContainer, "setVisibility", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    scheduleUpdateVisibility(0);
                    scheduleUpdateVisibility(120);
                }
            });
            XposedBridge.hookAllMethods(lsContainer, "onLayout", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    FakeFodView v = fodViewRef.get();
                    if (v != null && v.getVisibility() == View.VISIBLE) {
                        v.bringToFront();
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + "LockStarViewContainer hook skipped: " + t);
        }
    }

    private void hookNotificationShadeWindowView(ClassLoader cl) {
        try {
            Class<?> cls = XposedHelpers.findClass("com.android.systemui.shade.NotificationShadeWindowView", cl);
            XposedBridge.hookAllMethods(cls, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        ViewGroup root = (ViewGroup) param.thisObject;
                        Context ctx = root.getContext();

                        config = FodConfig.loadFromProvider(ctx);
                        AssetManager modAssets = getModuleAssets(ctx);
                        cachedModAssets = modAssets;
                        Bitmap iconBmp = loadActiveIcon(ctx, modAssets);
                        loadedIconVersion = config.iconVersion;

                        if (!receiverRegistered) {
                            receiverRegistered = true;
                            IntentFilter filter = new IntentFilter();
                            filter.addAction(Intent.ACTION_SCREEN_ON);
                            filter.addAction(Intent.ACTION_SCREEN_OFF);
                            filter.addAction(Intent.ACTION_USER_PRESENT);
                            filter.addAction(FodConfig.ACTION_UPDATE);
                            ctx.getApplicationContext().registerReceiver(new BroadcastReceiver() {
                                @Override
                                public void onReceive(Context c, Intent intent) {
                                    String act = intent != null ? intent.getAction() : null;
                                    if (FodConfig.ACTION_UPDATE.equals(act)) {
                                        config = FodConfig.fromIntent(intent, config);
                                        applyConfigToView();
                                    } else if (Intent.ACTION_SCREEN_ON.equals(act)) {
                                        isDozing = false;
                                        scheduleUpdateVisibility(0);
                                        scheduleUpdateVisibility(150);
                                        scheduleUpdateVisibility(400);
                                    } else if (Intent.ACTION_SCREEN_OFF.equals(act)) {
                                        isDozing = true;
                                        scheduleUpdateVisibility(0);
                                    } else if (Intent.ACTION_USER_PRESENT.equals(act)) {
                                        scheduleUpdateVisibility(0);
                                    }
                                }
                            }, filter, Context.RECEIVER_EXPORTED);
                        }

                        View existing = root.findViewWithTag("fake_fod_overlay");
                        if (existing instanceof FakeFodView) {
                            fodViewRef = new WeakReference<>((FakeFodView) existing);
                            applyConfigToView();
                            scheduleUpdateVisibility(0);
                            return;
                        }

                        float d = ctx.getResources().getDisplayMetrics().density;
                        int canvasSizePx = (int) (CANVAS_DP * d);

                        FakeFodView fodView = new FakeFodView(ctx, modAssets, iconBmp, config, FakeFodHook.this::triggerUnlock);
                        FodEffectOverlay effectOverlay = new FodEffectOverlay(ctx.getApplicationContext(), modAssets);
                        fodView.setExternalOverlay(effectOverlay);
                        fodView.setTag("fake_fod_overlay");
                        fodView.setElevation(60f * d);
                        fodView.setTranslationZ(60f * d);
                        fodView.setVisibility(View.GONE);

                        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(canvasSizePx, canvasSizePx);
                        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                        lp.bottomMargin = computeBottomMarginPx(d);

                        root.addView(fodView, lp);
                        fodViewRef = new WeakReference<>(fodView);
                        XposedBridge.log(TAG + "Attached FakeFodView v3 (Original One UI Lottie) to NotificationShadeWindowView");
                        scheduleUpdateVisibility(0);
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + "Error attaching FakeFodView: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + "Failed hooking NotificationShadeWindowView: " + t);
        }
    }

    private int computeBottomMarginPx(float d) {
        int marginDp = config.bottomDp - (CANVAS_DP / 2);
        return (int) (marginDp * d);
    }

    private void applyConfigToView() {
        Handler h = mainHandler;
        if (h == null) {
            Looper main = Looper.getMainLooper();
            if (main != null) {
                h = new Handler(main);
                mainHandler = h;
            }
        }
        Runnable r = () -> {
            FakeFodView v = fodViewRef.get();
            if (v == null) return;
            if (config.iconVersion != loadedIconVersion) {
                loadedIconVersion = config.iconVersion;
                Bitmap bmp = loadActiveIcon(v.getContext(), cachedModAssets);
                if (bmp != null) {
                    v.setCustomIcon(bmp);
                }
            }
            v.setConfig(config);
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            if (lp instanceof FrameLayout.LayoutParams) {
                float d = v.getContext().getResources().getDisplayMetrics().density;
                ((FrameLayout.LayoutParams) lp).bottomMargin = computeBottomMarginPx(d);
                v.setLayoutParams(lp);
            }
        };
        if (h != null) h.post(r);
    }

    private void scheduleUpdateVisibility(long delayMs) {
        Handler h = mainHandler;
        if (h == null) {
            Looper main = Looper.getMainLooper();
            if (main == null) return;
            h = new Handler(main);
            mainHandler = h;
        }
        if (delayMs <= 0) {
            h.post(this::updateVisibility);
        } else {
            h.postDelayed(this::updateVisibility, delayMs);
        }
    }

    private void updateVisibility() {
        FakeFodView view = fodViewRef.get();
        if (view == null) return;

        Context ctx = view.getContext();
        boolean interactive = true;
        boolean kgLocked = false;
        try {
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            if (pm != null) interactive = pm.isInteractive();
            KeyguardManager km = (KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE);
            if (km != null) kgLocked = km.isKeyguardLocked();
        } catch (Throwable ignored) {}

        boolean showingAndNotOccluded = kgLocked;
        Object mediator = mediatorRef.get();
        if (mediator != null) {
            try {
                Object res = XposedHelpers.callMethod(mediator, "isShowingAndNotOccluded");
                if (res instanceof Boolean) {
                    showingAndNotOccluded = (Boolean) res;
                }
            } catch (Throwable ignored) {}
        }

        Object sb = statusBarStateRef.get();
        if (sb != null) {
            try {
                Object st = XposedHelpers.callMethod(sb, "getState");
                if (st instanceof Integer) {
                    currentState = (Integer) st;
                }
                Object dz = XposedHelpers.callMethod(sb, "isDozing");
                if (dz instanceof Boolean) {
                    isDozing = (Boolean) dz;
                }
            } catch (Throwable ignored) {}
        }

        boolean shouldShow = interactive && (currentState == STATE_KEYGUARD) && !isDozing && showingAndNotOccluded;
        int targetVis = shouldShow ? View.VISIBLE : View.GONE;
        if (view.getVisibility() != targetVis) {
            view.setVisibility(targetVis);
        }
        if (shouldShow) {
            view.bringToFront();
        }
    }

    private void triggerUnlock() {
        Object mediator = mediatorRef.get();
        if (mediator == null) {
            XposedBridge.log(TAG + "KeyguardViewMediator is null, cannot unlock");
            return;
        }
        try {
            for (java.lang.reflect.Method m : mediator.getClass().getDeclaredMethods()) {
                if ("dismiss".equals(m.getName()) && m.getParameterTypes().length == 2) {
                    m.setAccessible(true);
                    m.invoke(mediator, new Object[]{null, null});
                    XposedBridge.log(TAG + "Invoked KeyguardViewMediator.dismiss(null, null)");
                    return;
                }
            }
            XposedHelpers.callMethod(mediator, "tryKeyguardDone", 0);
        } catch (Throwable t) {
            XposedBridge.log(TAG + "dismiss failed, trying tryKeyguardDone(0): " + t);
            try {
                XposedHelpers.callMethod(mediator, "tryKeyguardDone", 0);
            } catch (Throwable t2) {
                XposedBridge.log(TAG + "tryKeyguardDone failed: " + t2);
            }
        }
    }
}
