package io.github.itspanicap.jamango;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewAnimationUtils;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

public class MainActivity extends Activity {
    private static final String APP_URL = "https://jamango.io/";
    private FrameLayout root;
    private WebView webView;
    private FrameLayout splashOverlay;
    private ThreeDotsView dotsView;
    private boolean splashDismissed = false;
    private boolean isInGameMode = false;
    private long startTimeMs = 0L;

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        startTimeMs = System.currentTimeMillis();

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        // Pure OLED black splash behind WebView
        splashOverlay = buildSplashOverlay();
        root.addView(splashOverlay, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);
        webView.setVisibility(View.INVISIBLE);
        // Start slightly scaled down so it smoothly scales up into full size during circular reveal
        webView.setScaleX(0.90f);
        webView.setScaleY(0.90f);
        webView.setAlpha(0.85f);
        root.addView(webView, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ));

        setContentView(root);
        applySystemBars(false);

        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setCacheMode(WebSettings.LOAD_DEFAULT);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        ws.setSupportZoom(false);
        ws.setBuiltInZoomControls(false);
        ws.setDisplayZoomControls(false);

        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        webView.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void onUrlChange(String url) {
                runOnUiThread(() -> updateOrientationForUrl(url));
            }
        }, "JamangoBridge");

        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                updateOrientationForUrl(url);
            }

            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                super.doUpdateVisitedHistory(view, url, isReload);
                updateOrientationForUrl(url);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                injectUrlObserver();
                updateOrientationForUrl(url);
                revealWebViewCircular();
            }
        });

        root.postDelayed(this::revealWebViewCircular, 8000);
        webView.loadUrl(APP_URL);
    }

    private void injectUrlObserver() {
        if (webView == null) return;
        String js = "(function(){"
            + "if(window.__jmHooked) return; window.__jmHooked=true;"
            + "function notify(){ try{ JamangoBridge.onUrlChange(location.href); }catch(e){} }"
            + "var ps=history.pushState; history.pushState=function(){ ps.apply(this,arguments); notify(); };"
            + "var rs=history.replaceState; history.replaceState=function(){ rs.apply(this,arguments); notify(); };"
            + "window.addEventListener('popstate', notify);"
            + "window.addEventListener('hashchange', notify);"
            + "notify();"
            + "})();";
        try {
            webView.evaluateJavascript(js, null);
        } catch (Throwable ignored) {}
    }

    private void updateOrientationForUrl(String url) {
        if (url == null) return;
        boolean shouldBeLandscape = url.contains("/game/");
        if (shouldBeLandscape == isInGameMode) return;
        isInGameMode = shouldBeLandscape;
        try {
            if (shouldBeLandscape) {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                applySystemBars(true);
            } else {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                applySystemBars(false);
            }
        } catch (Throwable ignored) {}
    }

    private void applySystemBars(boolean immersiveGame) {
        try {
            Window window = getWindow();
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS);
            window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                WindowManager.LayoutParams lp = window.getAttributes();
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                window.setAttributes(lp);
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.setDecorFitsSystemWindows(false);
                root.post(() -> {
                    try {
                        WindowInsetsController ctrl = window.getInsetsController();
                        if (ctrl != null) {
                            ctrl.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
                            ctrl.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
                            if (immersiveGame) {
                                ctrl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                                ctrl.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                            } else {
                                ctrl.show(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                            }
                        }
                    } catch (Throwable ignored) {}
                });
            } else {
                int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
                if (immersiveGame) {
                    flags |= View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
                }
                window.getDecorView().setSystemUiVisibility(flags);
            }
        } catch (Throwable ignored) {}
    }

    private FrameLayout buildSplashOverlay() {
        float d = getResources().getDisplayMetrics().density;
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(Color.BLACK);

        dotsView = new ThreeDotsView(this);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            Math.round(136 * d),
            Math.round(56 * d),
            Gravity.CENTER
        );
        overlay.addView(dotsView, lp);
        return overlay;
    }

    private void revealWebViewCircular() {
        if (splashDismissed || webView == null) return;
        splashDismissed = true;
        long elapsed = System.currentTimeMillis() - startTimeMs;
        long wait = Math.max(0L, 650L - elapsed);

        root.postDelayed(() -> {
            if (webView == null) return;
            if (dotsView != null) {
                dotsView.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(220).start();
            }
            webView.setVisibility(View.VISIBLE);
            webView.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(640)
                .setInterpolator(new DecelerateInterpolator(2.0f))
                .start();

            try {
                int cx = root.getWidth() / 2;
                int cy = root.getHeight() / 2;
                float finalRadius = (float) Math.hypot(cx, cy);
                if (finalRadius > 0f && webView.isAttachedToWindow()) {
                    Animator anim = ViewAnimationUtils.createCircularReveal(webView, cx, cy, 0f, finalRadius);
                    anim.setDuration(620);
                    anim.setInterpolator(new DecelerateInterpolator(1.8f));
                    anim.addListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            if (dotsView != null) dotsView.stop();
                            if (splashOverlay != null) splashOverlay.setVisibility(View.GONE);
                        }
                    });
                    anim.start();
                    return;
                }
            } catch (Throwable ignored) {}
            if (dotsView != null) dotsView.stop();
            if (splashOverlay != null) splashOverlay.setVisibility(View.GONE);
        }, wait);
    }

    @Override
    protected void onDestroy() {
        if (dotsView != null) dotsView.stop();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    /**
     * Pure OLED black splash with three large pure-white dots pulsing purely by size.
     */
    private static class ThreeDotsView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private ValueAnimator animator;
        private float phase = 0f;

        ThreeDotsView(Context ctx) {
            super(ctx);
            paint.setColor(Color.WHITE);
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(1150);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                phase = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }

        void stop() {
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float spacing = w * 0.29f;
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float maxR = Math.min(w, h) * 0.22f;

            for (int i = -1; i <= 1; i++) {
                float offset = (i + 1) * 0.19f;
                double wave = 0.5 + 0.5 * Math.sin((phase - offset) * Math.PI * 2.0);
                float scale = 0.42f + 0.58f * (float) Math.pow(wave, 1.5);
                paint.setAlpha(Math.round((0.35f + 0.65f * scale) * 255));
                canvas.drawCircle(cx + i * spacing, cy, maxR * scale, paint);
            }
        }
    }
}
