package io.github.itspanicap.chtivo;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.HashMap;
import java.util.Map;

public class MainActivity extends Activity {
    private static final String APP_URL = "https://itspanicap.github.io/chitalka/";
    private WebView webView;
    private FrameLayout splashOverlay;
    private CardFlipLogoView logoView;
    private int insetTopDp = 0;
    private int insetBottomDp = 0;
    private boolean pageLoaded = false;
    private boolean splashDismissed = false;
    private long startTimeMs = 0L;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        startTimeMs = System.currentTimeMillis();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);
        webView.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        root.addView(webView, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ));

        splashOverlay = buildSplashOverlay();
        root.addView(splashOverlay, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ));

        setContentView(root);
        setupEdgeToEdge(root);

        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setCacheMode(WebSettings.LOAD_NO_CACHE);
        webView.clearCache(true);
        ws.setSupportZoom(false);
        ws.setBuiltInZoomControls(false);
        ws.setDisplayZoomControls(false);
        ws.setMediaPlaybackRequiresUserGesture(false);

        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                pageLoaded = true;
                injectSafeInsets();
                dismissSplashSmoothly();
            }
        });

        // Safety fallback: never keep splash stuck longer than 6 seconds
        root.postDelayed(this::dismissSplashSmoothly, 6000);

        Map<String, String> noCacheHeaders = new HashMap<>();
        noCacheHeaders.put("Cache-Control", "no-cache");
        noCacheHeaders.put("Pragma", "no-cache");
        webView.loadUrl(APP_URL, noCacheHeaders);
    }

    private FrameLayout buildSplashOverlay() {
        float d = getResources().getDisplayMetrics().density;
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(Color.BLACK);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);

        logoView = new CardFlipLogoView(this);
        int logoSize = Math.round(132 * d);
        col.addView(logoView, new LinearLayout.LayoutParams(logoSize, logoSize));

        TextView title = new TextView(this);
        title.setText("Чтиво");
        title.setTextColor(Color.parseColor("#F5F5FA"));
        title.setTextSize(22f);
        title.setLetterSpacing(-0.02f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        tp.topMargin = Math.round(14 * d);
        col.addView(title, tp);

        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        );
        overlay.addView(col, cp);
        return overlay;
    }

    private void dismissSplashSmoothly() {
        if (splashDismissed || splashOverlay == null) return;
        long elapsed = System.currentTimeMillis() - startTimeMs;
        long wait = Math.max(0L, 750L - elapsed);
        splashDismissed = true;
        splashOverlay.postDelayed(() -> {
            if (splashOverlay == null) return;
            splashOverlay.animate()
                .alpha(0f)
                .scaleX(1.06f)
                .scaleY(1.06f)
                .setDuration(380)
                .setInterpolator(new DecelerateInterpolator())
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        if (logoView != null) logoView.stop();
                        splashOverlay.setVisibility(View.GONE);
                    }
                })
                .start();
        }, wait);
    }

    private void setupEdgeToEdge(View root) {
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
                        }
                    } catch (Throwable ignored) {}
                });
            } else {
                window.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                );
            }

            root.setOnApplyWindowInsetsListener((v, insets) -> {
                try {
                    float density = getResources().getDisplayMetrics().density;
                    int topPx;
                    int bottomPx;
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        topPx = insets.getInsets(WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout()).top;
                        bottomPx = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
                    } else {
                        topPx = insets.getSystemWindowInsetTop();
                        bottomPx = insets.getSystemWindowInsetBottom();
                    }
                    insetTopDp = Math.round(topPx / density);
                    insetBottomDp = Math.round(bottomPx / density);
                    injectSafeInsets();
                } catch (Throwable ignored) {}
                return insets;
            });
            root.requestApplyInsets();
        } catch (Throwable ignored) {}
    }

    private void injectSafeInsets() {
        if (webView == null || !pageLoaded) return;
        try {
            String js = "document.documentElement.style.setProperty('--safe-top','" + insetTopDp + "px');"
                      + "document.documentElement.style.setProperty('--safe-bottom','" + insetBottomDp + "px');";
            webView.evaluateJavascript(js, null);
        } catch (Throwable ignored) {}
    }

    @Override
    protected void onDestroy() {
        if (logoView != null) logoView.stop();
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
     * Custom pure-OLED animated card-shuffling logo matching the Chtivo icon.
     */
    private static class CardFlipLogoView extends View {
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF cardRect = new RectF();
        private ValueAnimator animator;
        private float phase = 0f;

        CardFlipLogoView(Context ctx) {
            super(ctx);
            dotPaint.setColor(Color.parseColor("#070709"));
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(1550);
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

        private float easeInOutCubic(float t) {
            return t < 0.5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float cx = w * 0.5f;
            float cy = h * 0.5f;

            // Soft acid-green ambient OLED glow
            float glowPulse = 0.85f + 0.15f * (float) Math.sin(phase * Math.PI * 2.0);
            glowPaint.setShader(new RadialGradient(
                cx, cy, w * 0.48f * glowPulse,
                Color.argb(66, 198, 255, 0),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            ));
            canvas.drawCircle(cx, cy, w * 0.48f, glowPaint);

            float cardW = w * 0.38f;
            float cardH = h * 0.50f;
            float corner = w * 0.085f;
            float shiftX = w * 0.105f;
            float shiftY = h * 0.045f;

            // Smooth card-shuffling cycle:
            // 0.0..0.5: Front acid-green card arcs left & behind while back card rises to front!
            // 0.5..1.0: Second half completes seamless loop
            float sub = (phase < 0.5f) ? (phase * 2f) : ((phase - 0.5f) * 2f);
            float e = easeInOutCubic(sub);
            float arc = (float) Math.sin(e * Math.PI);

            // Card A (starts front-right acid green, swings out right-and-back to back-left)
            float ax = cx + shiftX - 2f * shiftX * e + arc * (w * 0.16f);
            float ay = cy - shiftY + 2f * shiftY * e - arc * (h * 0.05f);
            float aRot = 4f - 10f * e + arc * 14f;
            float aScale = 1f - 0.07f * e;

            // Card B (starts back-left translucent, slides up to front-right acid green)
            float bx = cx - shiftX + 2f * shiftX * e - arc * (w * 0.07f);
            float by = cy + shiftY - 2f * shiftY * e;
            float bRot = -6f + 10f * e - arc * 5f;
            float bScale = 0.93f + 0.07f * e;

            // Color interpolation between translucent dark-white (#2A2A32) and Acid Green (#C6FF00)
            int backColor = Color.argb(235, 38, 38, 46);
            int frontColor = Color.rgb(198, 255, 0);
            int colorA = lerpColor(frontColor, backColor, e);
            int colorB = lerpColor(backColor, frontColor, e);

            // Swap z-order cleanly at midpoint of the arc
            if (e < 0.5f) {
                drawCard(canvas, bx, by, cardW, cardH, corner, bRot, bScale, colorB, e);
                drawCard(canvas, ax, ay, cardW, cardH, corner, aRot, aScale, colorA, 1f - e);
            } else {
                drawCard(canvas, ax, ay, cardW, cardH, corner, aRot, aScale, colorA, 1f - e);
                drawCard(canvas, bx, by, cardW, cardH, corner, bRot, bScale, colorB, e);
            }
        }

        private void drawCard(Canvas canvas, float cx, float cy, float cw, float ch, float r, float rot, float scale, int color, float frontFactor) {
            canvas.save();
            canvas.translate(cx, cy);
            canvas.rotate(rot);
            canvas.scale(scale, scale);
            cardPaint.setColor(color);
            cardRect.set(-cw * 0.5f, -ch * 0.5f, cw * 0.5f, ch * 0.5f);
            canvas.drawRoundRect(cardRect, r, r, cardPaint);
            if (frontFactor > 0.35f) {
                dotPaint.setAlpha(Math.round(Math.min(1f, (frontFactor - 0.35f) / 0.4f) * 255));
                canvas.drawCircle(0f, 0f, cw * 0.145f, dotPaint);
            }
            canvas.restore();
        }

        private int lerpColor(int c1, int c2, float t) {
            int a = Math.round(Color.alpha(c1) + (Color.alpha(c2) - Color.alpha(c1)) * t);
            int r = Math.round(Color.red(c1) + (Color.red(c2) - Color.red(c1)) * t);
            int g = Math.round(Color.green(c1) + (Color.green(c2) - Color.green(c1)) * t);
            int b = Math.round(Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * t);
            return Color.argb(a, r, g, b);
        }
    }
}
