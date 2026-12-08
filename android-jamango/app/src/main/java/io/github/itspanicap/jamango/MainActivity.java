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
        root.setBackgroundColor(Color.parseColor("#0D1428"));

        // Splash behind WebView (WebView starts INVISIBLE, then circular-reveals OVER splash!)
        splashOverlay = buildSplashOverlay();
        root.addView(splashOverlay, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#0D1428"));
        webView.setVisibility(View.INVISIBLE);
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

        // Safety fallback so splash never gets stuck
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
        overlay.setBackgroundColor(Color.parseColor("#0D1428"));

        dotsView = new ThreeDotsView(this);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            Math.round(110 * d),
            Math.round(48 * d),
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
            webView.setVisibility(View.VISIBLE);
            try {
                int cx = root.getWidth() / 2;
                int cy = root.getHeight() / 2;
                float finalRadius = (float) Math.hypot(cx, cy);
                if (finalRadius > 0f && webView.isAttachedToWindow()) {
                    Animator anim = ViewAnimationUtils.createCircularReveal(webView, cx, cy, 0f, finalRadius);
                    anim.setDuration(560);
                    anim.setInterpolator(new DecelerateInterpolator(1.6f));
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
     * Minimalist three bouncing & scaling dots with zero text.
     */
    private static class ThreeDotsView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private ValueAnimator animator;
        private float phase = 0f;

        ThreeDotsView(Context ctx) {
            super(ctx);
            paint.setColor(Color.parseColor("#FFB800"));
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(1050);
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
            float spacing = w * 0.27f;
            float cx = w * 0.5f;
            float cy = h * 0.52f;
            float baseR = Math.min(w, h) * 0.145f;

            for (int i = -1; i <= 1; i++) {
                float offset = (i + 1) * 0.18f;
                double wave = Math.sin((phase - offset) * Math.PI * 2.0);
                float lift = (float) Math.max(0.0, wave);
                float r = baseR * (0.72f + 0.42f * lift);
                float y = cy - lift * (h * 0.18f);
                paint.setAlpha(Math.round((0.45f + 0.55f * lift) * 255));
                canvas.drawCircle(cx + i * spacing, y, r, paint);
            }
        }
    }
}
