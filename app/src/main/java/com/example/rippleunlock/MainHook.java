package com.example.rippleunlock;

import android.animation.ValueAnimator;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.view.View;
import android.view.animation.LinearInterpolator;

import java.lang.ref.WeakReference;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class MainHook implements IXposedHookLoadPackage {

    // ===== Tweak these =====
    // Ripple origin as a fraction of the screen (your fingerprint sensor position)
    private static final float ORIGIN_X = 0.50f;
    private static final float ORIGIN_Y = 0.88f;
    private static final float BEND_STRENGTH = 40f;   // px of distortion
    private static final float SPEED = 1800f;         // px per second
    private static final long  DURATION_MS = 1300;
    // =======================

    private static final String AGSL =
        "uniform shader contents;\n" +
        "uniform float2 center;\n" +
        "uniform float time;\n" +
        "uniform float amp;\n" +
        "uniform float speed;\n" +
        "half4 main(float2 fragCoord) {\n" +
        "  float2 d = fragCoord - center;\n" +
        "  float dist = length(d);\n" +
        "  float delta = dist - time * speed;\n" +
        "  float env = exp(-pow(delta / 160.0, 2.0));\n" +
        "  float wave = sin(delta * 0.055) * env;\n" +
        "  float fade = 1.0 - smoothstep(0.2, 1.3, time);\n" +
        "  float2 dir = d / max(dist, 0.001);\n" +
        "  half4 c = contents.eval(fragCoord + dir * wave * amp * fade);\n" +
        "  c.rgb += half(wave * 0.07 * fade);\n" +
        "  return c;\n" +
        "}\n";

    private static WeakReference<View> rootRef = new WeakReference<>(null);
    private static ValueAnimator running;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!"com.android.systemui".equals(lpparam.packageName)) return;
        ClassLoader cl = lpparam.classLoader;

        // 1) Grab the lock screen window root view
        for (String name : new String[]{
                "com.android.systemui.shade.NotificationShadeWindowView",
                "com.android.systemui.statusbar.phone.NotificationShadeWindowView"}) {
            Class<?> c = XposedHelpers.findClassIfExists(name, cl);
            if (c == null) continue;
            XposedBridge.hookAllConstructors(c, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    rootRef = new WeakReference<>((View) p.thisObject);
                }
            });
            break;
        }

        // 2) Fire on successful fingerprint auth
        Class<?> bio = XposedHelpers.findClassIfExists(
                "com.android.systemui.statusbar.phone.BiometricUnlockController", cl);
        if (bio == null) {
            XposedBridge.log("RippleUnlock: BiometricUnlockController not found");
            return;
        }
        XposedBridge.hookAllMethods(bio, "onBiometricAuthenticated", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                for (Object a : p.args) {
                    if (a != null && "FINGERPRINT".equals(String.valueOf(a))) {
                        playRipple();
                        return;
                    }
                }
            }
        });
    }

    private static void playRipple() {
        final View v = rootRef.get();
        if (v == null || v.getWidth() == 0) return;
        v.post(() -> {
            if (running != null) running.cancel();

            final RuntimeShader shader = new RuntimeShader(AGSL);
            shader.setFloatUniform("center", v.getWidth() * ORIGIN_X, v.getHeight() * ORIGIN_Y);
            shader.setFloatUniform("amp", BEND_STRENGTH);
            shader.setFloatUniform("speed", SPEED);

            final ValueAnimator anim = ValueAnimator.ofFloat(0f, DURATION_MS / 1000f);
            anim.setDuration(DURATION_MS);
            anim.setInterpolator(new LinearInterpolator());
            anim.addUpdateListener(a -> {
                shader.setFloatUniform("time", (float) a.getAnimatedValue());
                v.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "contents"));
            });
            anim.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator a) { v.setRenderEffect(null); }
                @Override public void onAnimationCancel(android.animation.Animator a) { v.setRenderEffect(null); }
            });
            running = anim;
            anim.start();
        });
    }
}
