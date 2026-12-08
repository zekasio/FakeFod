package dev.fakefod;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.AssetManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.UserManager;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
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
    private static final int CANVAS_DP = 128;

    private volatile Handler mainHandler;
    private volatile WeakReference<Object> mediatorRef = new WeakReference<>(null);
    private volatile WeakReference<Object> statusBarStateRef = new WeakReference<>(null);
    private volatile WeakReference<FakeFodView> fodViewRef = new WeakReference<>(null);
    private volatile WeakReference<ViewGroup> panelViewRef = new WeakReference<>(null);
    private volatile WeakReference<View> kgStatusViewRef = new WeakReference<>(null);
    private volatile WeakReference<View> editModeViewRef = new WeakReference<>(null);
    private volatile WeakReference<View> qsBlurViewRef = new WeakReference<>(null);

    private volatile boolean receiverRegistered = false;
    private volatile FodConfig config = new FodConfig();
    private volatile long loadedIconVersion = -1L;
    private volatile AssetManager cachedModAssets = null;

    private volatile int currentState = 0;
    private volatile boolean isDozing = false;
    private volatile boolean userUnlocked = false;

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
        XposedBridge.log(TAG + "Initializing v2.5 in com.android.systemui");

        hookKeyguardViewMediator(lpparam.classLoader);
        hookStatusBarStateController(lpparam.classLoader);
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

    private Bitmap loadDefaultAssetIcon(AssetManager am) {
        if (am == null) return null;
        try (InputStream is = am.open("fod_icon.png")) {
            return BitmapFactory.decodeStream(is);
        } catch (Throwable t) {
            return null;
        }
    }

    private Bitmap loadActiveIcon(Context ctx, AssetManager am) {
        Bitmap custom = FodConfig.loadCustomIconViaProvider(ctx);
        if (custom != null) {
            return custom;
        }
        return loadDefaultAssetIcon(am);
    }

    private View findByName(View root, String idName) {
        try {
            Resources res = root.getResources();
            int id = res.getIdentifier(idName, "id", SYSTEMUI_PKG);
            if (id != 0) {
                return root.findViewById(id);
            }
        } catch (Throwable ignored) {}
        return null;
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

    private void hookNotificationShadeWindowView(ClassLoader cl) {
        try {
            Class<?> cls = XposedHelpers.findClass("com.android.systemui.shade.NotificationShadeWindowView", cl);
            XposedBridge.hookAllMethods(cls, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        ViewGroup root = (ViewGroup) param.thisObject;
                        Context ctx = root.getContext();

                        UserManager um = (UserManager) ctx.getSystemService(Context.USER_SERVICE);
                        userUnlocked = (um == null) || um.isUserUnlocked();

                        config = userUnlocked ? FodConfig.loadFromProvider(ctx) : new FodConfig();
                        AssetManager modAssets = getModuleAssets(ctx);
                        cachedModAssets = modAssets;
                        Bitmap iconBmp = userUnlocked ? loadActiveIcon(ctx, modAssets) : loadDefaultAssetIcon(modAssets);
                        loadedIconVersion = config.iconVersion;

                        if (!receiverRegistered) {
                            receiverRegistered = true;
                            IntentFilter filter = new IntentFilter();
                            filter.addAction(Intent.ACTION_SCREEN_ON);
                            filter.addAction(Intent.ACTION_SCREEN_OFF);
                            filter.addAction(Intent.ACTION_USER_PRESENT);
                            filter.addAction(Intent.ACTION_USER_UNLOCKED);
                            filter.addAction(FodConfig.ACTION_UPDATE);
                            ctx.getApplicationContext().registerReceiver(new BroadcastReceiver() {
                                @Override
                                public void onReceive(Context c, Intent intent) {
                                    String act = intent != null ? intent.getAction() : null;
                                    if (FodConfig.ACTION_UPDATE.equals(act)) {
                                        config = FodConfig.fromIntent(intent, config);
                                        applyConfigToView();
                                    } else if (Intent.ACTION_USER_UNLOCKED.equals(act)) {
                                        userUnlocked = true;
                                        config = FodConfig.loadFromProvider(c);
                                        loadedIconVersion = -1L;
                                        applyConfigToView();
                                        scheduleUpdateVisibility(0);
                                        XposedBridge.log(TAG + "User unlocked (AFU): reloaded config & custom icon");
                                    } else if (Intent.ACTION_SCREEN_ON.equals(act)) {
                                        isDozing = false;
                                        scheduleUpdateVisibility(0);
                                    } else if (Intent.ACTION_SCREEN_OFF.equals(act)) {
                                        isDozing = true;
                                        scheduleUpdateVisibility(0);
                                    } else if (Intent.ACTION_USER_PRESENT.equals(act)) {
                                        if (!userUnlocked) {
                                            UserManager u2 = (UserManager) c.getSystemService(Context.USER_SERVICE);
                                            if (u2 != null && u2.isUserUnlocked()) {
                                                userUnlocked = true;
                                                config = FodConfig.loadFromProvider(c);
                                                loadedIconVersion = -1L;
                                                applyConfigToView();
                                            }
                                        }
                                        scheduleUpdateVisibility(0);
                                    }
                                }
                            }, filter, Context.RECEIVER_EXPORTED);
                        }

                        // Locate NotificationPanelView and One UI lockscreen sibling views for exact Z-order & 0ms sync
                        View panel = findByName(root, "notification_panel");
                        ViewGroup container = (panel instanceof ViewGroup) ? (ViewGroup) panel : root;
                        panelViewRef = new WeakReference<>(container);

                        View kgStatus = findByName(root, "keyguard_status_view");
                        View editMode = findByName(root, "keyguard_edit_mode_container");
                        View qsBlur = findByName(root, "qs_new_blur");
                        View qsBlurContainer = findByName(root, "qs_new_blur_view");
                        View lockstar = findByName(root, "lockstar_view_container");

                        kgStatusViewRef = new WeakReference<>(kgStatus);
                        editModeViewRef = new WeakReference<>(editMode);
                        qsBlurViewRef = new WeakReference<>(qsBlur);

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
                        fodView.setVisibility(View.GONE);

                        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(canvasSizePx, canvasSizePx);
                        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                        lp.bottomMargin = computeBottomMarginPx(d);

                        // Insert right after lockstar_view_container / keyguard_status_view, and BEFORE qs_new_blur_view & qs_frame!
                        int insertIdx = -1;
                        if (lockstar != null && lockstar.getParent() == container) {
                            insertIdx = container.indexOfChild(lockstar) + 1;
                        } else if (kgStatus != null && kgStatus.getParent() == container) {
                            insertIdx = container.indexOfChild(kgStatus) + 1;
                        } else if (qsBlurContainer != null && qsBlurContainer.getParent() == container) {
                            insertIdx = container.indexOfChild(qsBlurContainer);
                        }

                        if (insertIdx >= 0 && insertIdx <= container.getChildCount()) {
                            container.addView(fodView, insertIdx, lp);
                        } else {
                            container.addView(fodView, lp);
                        }

                        fodViewRef = new WeakReference<>(fodView);

                        // Frame-accurate sync with One UI lockscreen fade, Quick Settings drag, and Edit Mode!
                        container.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                            @Override
                            public boolean onPreDraw() {
                                syncWithLockscreenFrame();
                                return true;
                            }
                        });

                        XposedBridge.log(TAG + "Attached FakeFodView v2.5 to " + container.getClass().getSimpleName()
                                + " at idx=" + insertIdx
                                + " (kgStatus=" + (kgStatus != null)
                                + ", editMode=" + (editMode != null)
                                + ", qsBlur=" + (qsBlur != null) + ")");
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

    private void syncWithLockscreenFrame() {
        FakeFodView view = fodViewRef.get();
        if (view == null) return;

        // 0. Never show during BFU (Before First Unlock)
        if (!userUnlocked) {
            if (view.getVisibility() != View.GONE) view.setVisibility(View.GONE);
            return;
        }

        // Re-resolve keyguard_status_view lazily if needed (FaceWidget can attach slightly after)
        View kgStatus = kgStatusViewRef.get();
        if (kgStatus == null) {
            ViewGroup p = panelViewRef.get();
            if (p != null) {
                kgStatus = findByName(p, "keyguard_status_view");
                if (kgStatus != null) kgStatusViewRef = new WeakReference<>(kgStatus);
            }
        }

        // 1. Instant hide if in Lockscreen / LockStar Edit Mode
        View editMode = editModeViewRef.get();
        if (editMode != null && editMode.getVisibility() == View.VISIBLE && editMode.getAlpha() > 0.02f) {
            if (view.getVisibility() != View.GONE) view.setVisibility(View.GONE);
            return;
        }

        // 2. Check keyguard state & dozing
        Object sb = statusBarStateRef.get();
        if (sb != null) {
            try {
                Object st = XposedHelpers.callMethod(sb, "getState");
                if (st instanceof Integer) currentState = (Integer) st;
                Object dz = XposedHelpers.callMethod(sb, "isDozing");
                if (dz instanceof Boolean) isDozing = (Boolean) dz;
            } catch (Throwable ignored) {}
        }

        if (currentState != STATE_KEYGUARD || isDozing) {
            if (view.getVisibility() != View.GONE) view.setVisibility(View.GONE);
            return;
        }

        // 3. Check mediator occlusion (e.g. camera / edit activity over lockscreen)
        Object mediator = mediatorRef.get();
        if (mediator != null) {
            try {
                Object res = XposedHelpers.callMethod(mediator, "isShowingAndNotOccluded");
                if (res instanceof Boolean && !((Boolean) res)) {
                    if (view.getVisibility() != View.GONE) view.setVisibility(View.GONE);
                    return;
                }
            } catch (Throwable ignored) {}
        }

        // 4. Mirror SecKeyguardStatusView visibility & alpha (fades out instantaneously when dragging QS/Shade!)
        float targetAlpha = 1f;
        if (kgStatus != null) {
            if (kgStatus.getVisibility() != View.VISIBLE) {
                if (view.getVisibility() != View.GONE) view.setVisibility(View.GONE);
                return;
            }
            targetAlpha = kgStatus.getAlpha();
            if (targetAlpha <= 0.05f) {
                if (view.getVisibility() != View.GONE) view.setVisibility(View.GONE);
                return;
            }
        }

        // 5. Also hide immediately if QS blur view is visibly fading in on top
        View qsBlur = qsBlurViewRef.get();
        if (qsBlur != null && qsBlur.getVisibility() == View.VISIBLE) {
            float qsAlpha = qsBlur.getAlpha();
            if (qsAlpha > 0.15f) {
                // Smoothly fade out as QS pulls down
                targetAlpha = Math.min(targetAlpha, Math.max(0f, 1f - (qsAlpha * 2.5f)));
                if (targetAlpha <= 0.05f) {
                    if (view.getVisibility() != View.GONE) view.setVisibility(View.GONE);
                    return;
                }
            }
        }

        if (view.getVisibility() != View.VISIBLE) {
            view.setVisibility(View.VISIBLE);
        }
        if (Math.abs(view.getAlpha() - targetAlpha) > 0.01f) {
            view.setAlpha(targetAlpha);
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
            h.post(this::syncWithLockscreenFrame);
        } else {
            h.postDelayed(this::syncWithLockscreenFrame, delayMs);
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
