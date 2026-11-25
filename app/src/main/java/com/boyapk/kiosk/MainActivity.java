package com.boyapk.kiosk;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    // ====== Settings you may want to change ======
    private static final String YOUTUBE_URL = "https://m.youtube.com/";
    private static final String SITE_URL = "https://dw88c.com";
    private static final String LOGIN_USERNAME = "admin";
    private static final String LOGIN_PASSWORD = "admin";
    // ============================================

    /** Set when the admin uses the hidden exit, so the app stops re-locking itself. */
    private static boolean kioskDisabled = false;

    private View youtubeScreen, loginScreen, siteScreen;
    private WebView youtubeWeb, siteWeb;
    private FrameLayout fullscreenContainer;
    private EditText etUser, etPass;
    private TextView tvError;

    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;

    private int titleTaps = 0;
    private long lastTitleTap = 0;

    private DevicePolicyManager dpm;
    private ComponentName adminComponent;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        // Show over the lock screen, so waking / sliding the tablet open lands on this page.
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        }

        setContentView(R.layout.activity_main);

        dpm = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
        adminComponent = new ComponentName(this, AdminReceiver.class);

        youtubeScreen = findViewById(R.id.youtubeScreen);
        loginScreen = findViewById(R.id.loginScreen);
        siteScreen = findViewById(R.id.siteScreen);
        youtubeWeb = findViewById(R.id.youtubeWeb);
        siteWeb = findViewById(R.id.siteWeb);
        fullscreenContainer = findViewById(R.id.fullscreenContainer);
        etUser = findViewById(R.id.etUser);
        etPass = findViewById(R.id.etPass);
        tvError = findViewById(R.id.tvError);

        CookieManager.getInstance().setAcceptCookie(true);
        setupWebView(youtubeWeb);
        setupWebView(siteWeb);

        if (savedInstanceState != null) {
            youtubeWeb.restoreState(savedInstanceState);
        }
        if (youtubeWeb.getUrl() == null) {
            youtubeWeb.loadUrl(YOUTUBE_URL);
        }

        ((Button) findViewById(R.id.btnLogin)).setOnClickListener(v -> showLogin());
        ((Button) findViewById(R.id.btnCancel)).setOnClickListener(v -> showYoutube());
        ((Button) findViewById(R.id.btnDoLogin)).setOnClickListener(v -> doLogin());
        ((Button) findViewById(R.id.btnClose)).setOnClickListener(v -> closeSite());
        etPass.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                doLogin();
                return true;
            }
            return false;
        });

        // Hidden admin exit: tap the "YouTube" title 7 times quickly.
        findViewById(R.id.youtubeTitle).setOnClickListener(v -> onTitleTapped());

        setupDeviceOwnerPolicies();
    }

    // ---------------------------------------------------------------- screens

    private void showYoutube() {
        hideKeyboard();
        loginScreen.setVisibility(View.GONE);
        siteScreen.setVisibility(View.GONE);
        youtubeScreen.setVisibility(View.VISIBLE);
        youtubeWeb.onResume();
        hideSystemUI();
    }

    private void showLogin() {
        pauseYoutube();
        etUser.setText("");
        etPass.setText("");
        tvError.setVisibility(View.GONE);
        youtubeScreen.setVisibility(View.GONE);
        siteScreen.setVisibility(View.GONE);
        loginScreen.setVisibility(View.VISIBLE);
        etUser.requestFocus();
    }

    private void doLogin() {
        String u = etUser.getText().toString().trim();
        String p = etPass.getText().toString();
        if (LOGIN_USERNAME.equals(u) && LOGIN_PASSWORD.equals(p)) {
            hideKeyboard();
            loginScreen.setVisibility(View.GONE);
            youtubeScreen.setVisibility(View.GONE);
            siteScreen.setVisibility(View.VISIBLE);
            siteWeb.onResume();
            siteWeb.loadUrl(SITE_URL);
            hideSystemUI();
        } else {
            tvError.setVisibility(View.VISIBLE);
            etPass.setText("");
        }
    }

    private void closeSite() {
        siteWeb.stopLoading();
        siteWeb.loadUrl("about:blank");
        siteWeb.clearHistory();
        siteWeb.onPause();
        showYoutube();
    }

    private void pauseYoutube() {
        youtubeWeb.evaluateJavascript(
                "document.querySelectorAll('video').forEach(function(v){v.pause();});", null);
        youtubeWeb.onPause();
    }

    // ---------------------------------------------------------------- webview

    private void setupWebView(WebView web) {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(false);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleUrl(request.getUrl());
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrl(Uri.parse(url));
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                customView = view;
                customViewCallback = callback;
                fullscreenContainer.addView(view, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
                fullscreenContainer.setVisibility(View.VISIBLE);
                hideSystemUI();
            }

            @Override
            public void onHideCustomView() {
                exitFullscreenVideo();
            }
        });
    }

    /** Keep everything inside the app: only http/https pages load, other schemes (open-in-app links) are blocked. */
    private boolean handleUrl(Uri uri) {
        String scheme = uri.getScheme();
        if (scheme == null) return true;
        scheme = scheme.toLowerCase();
        return !(scheme.equals("http") || scheme.equals("https") || scheme.equals("about")
                || scheme.equals("data") || scheme.equals("blob") || scheme.equals("javascript"));
    }

    private void exitFullscreenVideo() {
        if (customView == null) return;
        fullscreenContainer.removeView(customView);
        fullscreenContainer.setVisibility(View.GONE);
        customView = null;
        if (customViewCallback != null) customViewCallback.onCustomViewHidden();
        customViewCallback = null;
        hideSystemUI();
    }

    // ---------------------------------------------------------------- kiosk

    private void setupDeviceOwnerPolicies() {
        if (!isDeviceOwner()) return;
        try {
            dpm.setLockTaskPackages(adminComponent, new String[]{getPackageName()});

            IntentFilter home = new IntentFilter(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            home.addCategory(Intent.CATEGORY_DEFAULT);
            dpm.addPersistentPreferredActivity(adminComponent, home,
                    new ComponentName(this, MainActivity.class));

            dpm.setKeyguardDisabled(adminComponent, true);   // no swipe lock screen
            dpm.setStatusBarDisabled(adminComponent, true);  // no pull-down notification bar

            if (Build.VERSION.SDK_INT >= 28) {
                dpm.setLockTaskFeatures(adminComponent, DevicePolicyManager.LOCK_TASK_FEATURE_NONE);
            }
        } catch (Exception ignored) {
        }
    }

    private boolean isDeviceOwner() {
        return dpm != null && dpm.isDeviceOwnerApp(getPackageName());
    }

    private void startKiosk() {
        if (kioskDisabled) return;
        try {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            if (am.getLockTaskModeState() == ActivityManager.LOCK_TASK_MODE_NONE) {
                startLockTask();
            }
        } catch (Exception ignored) {
        }
    }

    private void onTitleTapped() {
        long now = System.currentTimeMillis();
        titleTaps = (now - lastTitleTap < 1000) ? titleTaps + 1 : 1;
        lastTitleTap = now;
        if (titleTaps >= 7) {
            titleTaps = 0;
            showAdminExitDialog();
        }
    }

    private void showAdminExitDialog() {
        final EditText pass = new EditText(this);
        pass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pass.setHint("Admin password");

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("Exit kiosk mode")
                .setView(pass)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Exit kiosk", (d, w) -> {
                    if (LOGIN_PASSWORD.equals(pass.getText().toString())) exitKiosk(false);
                    else Toast.makeText(this, "Wrong password", Toast.LENGTH_SHORT).show();
                });
        if (isDeviceOwner()) {
            b.setNeutralButton("Remove owner", (d, w) -> {
                if (LOGIN_PASSWORD.equals(pass.getText().toString())) exitKiosk(true);
                else Toast.makeText(this, "Wrong password", Toast.LENGTH_SHORT).show();
            });
        }
        b.show();
    }

    @SuppressWarnings("deprecation")
    private void exitKiosk(boolean removeOwner) {
        kioskDisabled = true;
        try {
            stopLockTask();
        } catch (Exception ignored) {
        }
        if (isDeviceOwner()) {
            try {
                dpm.clearPackagePersistentPreferredActivities(adminComponent, getPackageName());
                dpm.setKeyguardDisabled(adminComponent, false);
                dpm.setStatusBarDisabled(adminComponent, false);
                dpm.setLockTaskPackages(adminComponent, new String[]{});
                if (removeOwner) dpm.clearDeviceOwnerApp(getPackageName());
            } catch (Exception ignored) {
            }
        }
        Toast.makeText(this, removeOwner ? "Kiosk removed. You can uninstall the app now."
                : "Kiosk paused until restart", Toast.LENGTH_LONG).show();
        try {
            Intent i = new Intent(Settings.ACTION_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception ignored) {
        }
    }

    // ---------------------------------------------------------------- system UI

    @SuppressWarnings("deprecation")
    private void hideSystemUI() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        View f = getCurrentFocus();
        if (imm != null && f != null) imm.hideSoftInputFromWindow(f.getWindowToken(), 0);
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemUI();
        startKiosk();
        if (youtubeScreen.getVisibility() == View.VISIBLE) youtubeWeb.onResume();
        if (siteScreen.getVisibility() == View.VISIBLE) siteWeb.onResume();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUI();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Home button pressed while already open: just stay on the current page.
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        youtubeWeb.saveState(outState);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            handleBack();
            return true; // never leave the app with Back
        }
        return super.onKeyDown(keyCode, event);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        handleBack();
    }

    private void handleBack() {
        if (customView != null) {
            exitFullscreenVideo();
        } else if (loginScreen.getVisibility() == View.VISIBLE) {
            showYoutube();
        } else if (siteScreen.getVisibility() == View.VISIBLE) {
            if (siteWeb.canGoBack()) siteWeb.goBack();
        } else if (youtubeWeb.canGoBack()) {
            youtubeWeb.goBack();
        }
    }
}
