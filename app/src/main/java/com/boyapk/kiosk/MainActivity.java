package com.boyapk.kiosk;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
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

import org.json.JSONObject;

import java.net.URISyntaxException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends Activity {

    // ====== Settings you may want to change ======
    private static final String YOUTUBE_URL = "https://m.youtube.com/";
    private static final String SITE_URL = "https://fsmart.vip";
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

    private RemoteControl remote;

    /** {username, password} to type into the FsMart login form on the next site page load, or null. */
    private String[] pendingSiteLogin;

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
        setupWebView(youtubeWeb, false); // YouTube page: never leave the app
        setupWebView(siteWeb, true);     // FsMart page: links may open other apps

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

        remote = new RemoteControl(this, new RemoteControl.Listener() {
            @Override
            public String currentScreen() {
                return currentScreenName();
            }

            @Override
            public void onCommand(String command, String siteUsername, String sitePassword) {
                onRemoteCommand(command, siteUsername, sitePassword);
            }
        });
        remote.start();
    }

    @Override
    protected void onDestroy() {
        if (remote != null) remote.stop();
        super.onDestroy();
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

    private void setupWebView(WebView web, final boolean allowApps) {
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
                return handleUrl(request.getUrl().toString(), allowApps);
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrl(url, allowApps);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                maybeInjectSiteLogin(view);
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

    /**
     * Web pages load inside the WebView. Links to other apps (intent://, whatsapp://, tg://, tel:, ...)
     * open that app when allowApps is true, and are blocked otherwise.
     */
    private boolean handleUrl(String url, boolean allowApps) {
        String scheme = Uri.parse(url).getScheme();
        if (scheme == null) return true;
        scheme = scheme.toLowerCase();
        if (scheme.equals("http") || scheme.equals("https") || scheme.equals("about")
                || scheme.equals("data") || scheme.equals("blob") || scheme.equals("javascript")) {
            return false;
        }
        if (allowApps) openExternalApp(url);
        return true;
    }

    private void openExternalApp(String url) {
        Intent intent;
        try {
            if (url.startsWith("intent:")) {
                intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME);
                intent.addCategory(Intent.CATEGORY_BROWSABLE);
                intent.setComponent(null);
                intent.setSelector(null);
            } else {
                intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            }
        } catch (URISyntaxException e) {
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

        List<ResolveInfo> handlers = getPackageManager().queryIntentActivities(intent, 0);
        if (handlers.isEmpty()) {
            // App not installed: use the page's fallback link if it has one, else its Play Store page.
            String fallback = intent.getStringExtra("browser_fallback_url");
            if (fallback != null && (fallback.startsWith("http://") || fallback.startsWith("https://"))) {
                siteWeb.loadUrl(fallback);
                return;
            }
            String pkg = intent.getPackage();
            if (pkg != null) {
                Intent store = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg));
                store.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (!getPackageManager().queryIntentActivities(store, 0).isEmpty()) {
                    intent = store;
                    handlers = getPackageManager().queryIntentActivities(store, 0);
                }
            }
            if (handlers.isEmpty()) {
                Toast.makeText(this, "App not installed", Toast.LENGTH_SHORT).show();
                return;
            }
        }

        Set<String> pkgs = new HashSet<>();
        for (ResolveInfo ri : handlers) pkgs.add(ri.activityInfo.packageName);
        allowAppsInKiosk(pkgs);

        try {
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Cannot open app", Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Lets other apps start while the kiosk is on.
     * Device owner: adds them to the lock-task allowlist (remembered), Home brings you back here.
     * Screen pinning: unpins for now; the app pins itself again when you come back.
     */
    private void allowAppsInKiosk(Set<String> pkgs) {
        if (isDeviceOwner()) {
            SharedPreferences prefs = getSharedPreferences("kiosk", MODE_PRIVATE);
            Set<String> allowed = new HashSet<>(prefs.getStringSet("allowedApps", new HashSet<>()));
            if (allowed.addAll(pkgs)) {
                prefs.edit().putStringSet("allowedApps", allowed).apply();
            }
            applyLockTaskPackages();
        } else {
            try {
                ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
                if (am.getLockTaskModeState() != ActivityManager.LOCK_TASK_MODE_NONE) stopLockTask();
            } catch (Exception ignored) {
            }
        }
    }

    private void applyLockTaskPackages() {
        Set<String> all = new HashSet<>(getSharedPreferences("kiosk", MODE_PRIVATE)
                .getStringSet("allowedApps", new HashSet<>()));
        all.add(getPackageName());
        dpm.setLockTaskPackages(adminComponent, all.toArray(new String[0]));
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
            applyLockTaskPackages();

            IntentFilter home = new IntentFilter(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            home.addCategory(Intent.CATEGORY_DEFAULT);
            dpm.addPersistentPreferredActivity(adminComponent, home,
                    new ComponentName(this, MainActivity.class));

            dpm.setKeyguardDisabled(adminComponent, true);   // no swipe lock screen
            dpm.setStatusBarDisabled(adminComponent, true);  // no pull-down notification bar

            if (Build.VERSION.SDK_INT >= 28) {
                // Home button only: lets you get back here from an app opened by a link.
                dpm.setLockTaskFeatures(adminComponent, DevicePolicyManager.LOCK_TASK_FEATURE_HOME);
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

        new AlertDialog.Builder(this)
                .setTitle("Admin")
                .setView(pass)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("OK", (d, w) -> {
                    if (LOGIN_PASSWORD.equals(pass.getText().toString())) showAdminMenu();
                    else Toast.makeText(this, "Wrong password", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void showAdminMenu() {
        final boolean owner = isDeviceOwner();
        String[] items = owner
                ? new String[]{"Server address", "Exit kiosk", "Remove owner (allow uninstall)"}
                : new String[]{"Server address", "Exit kiosk"};
        String server = remote.getBackendUrl().isEmpty() ? "not set" : remote.getBackendUrl();
        new AlertDialog.Builder(this)
                .setTitle("Server: " + server + "\n" + remote.getStatus())
                .setItems(items, (d, which) -> {
                    if (which == 0) showServerDialog();
                    else if (which == 1) exitKiosk(false);
                    else exitKiosk(true);
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void showServerDialog() {
        final EditText url = new EditText(this);
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        url.setHint("https://control.yourstore.com");
        url.setText(remote.getBackendUrl());
        new AlertDialog.Builder(this)
                .setTitle("Tablet Control server address")
                .setView(url)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    remote.setBackendUrl(url.getText().toString());
                    Toast.makeText(this, "Saved. The tablet will appear on the server in a few seconds.",
                            Toast.LENGTH_LONG).show();
                    hideSystemUI();
                })
                .show();
    }

    // ---------------------------------------------------------------- remote control

    private String currentScreenName() {
        if (siteScreen.getVisibility() == View.VISIBLE) return "site";
        if (loginScreen.getVisibility() == View.VISIBLE) return "login";
        return "youtube";
    }

    /** Connect / Close clicked on the Tablet Control backend. */
    private void onRemoteCommand(String command, String siteUsername, String sitePassword) {
        exitFullscreenVideo();
        if ("connect".equals(command)) {
            if (siteScreen.getVisibility() != View.VISIBLE) {
                // Same as a person typing admin / admin and pressing Login.
                // If a FsMart login was set for this tablet, sign in to the site too.
                if (siteUsername != null && !siteUsername.isEmpty()) {
                    pendingSiteLogin = new String[]{siteUsername, sitePassword == null ? "" : sitePassword};
                }
                showLogin();
                etUser.setText(LOGIN_USERNAME);
                etPass.setText(LOGIN_PASSWORD);
                doLogin();
            }
            bringToFront();
        } else if ("close".equals(command)) {
            if (siteScreen.getVisibility() == View.VISIBLE) closeSite();
            else if (loginScreen.getVisibility() == View.VISIBLE) showYoutube();
            bringToFront(); // also comes back if another app was opened from FsMart
        }
    }

    /**
     * After the FsMart page loads following a remote Connect, type the login into the
     * site's own form and press Sign in. Does nothing if the page has no login form
     * (e.g. the tablet is already signed in), and runs only once per Connect.
     */
    private void maybeInjectSiteLogin(WebView web) {
        if (web != siteWeb || pendingSiteLogin == null) {
            return;
        }
        String user = pendingSiteLogin[0];
        String pass = pendingSiteLogin[1];
        pendingSiteLogin = null;

        String js = "(function(){"
                + "var u=document.getElementById('username'),p=document.getElementById('password');"
                + "if(!u||!p){u=document.querySelector('input[name=username],input[type=text]');"
                + "p=document.querySelector('input[name=password],input[type=password]');}"
                + "if(!u||!p)return;"
                + "u.value=" + JSONObject.quote(user) + ";u.dispatchEvent(new Event('input',{bubbles:true}));"
                + "p.value=" + JSONObject.quote(pass) + ";p.dispatchEvent(new Event('input',{bubbles:true}));"
                + "var b=Array.prototype.slice.call(document.querySelectorAll('button,input[type=submit]'))"
                + ".filter(function(x){return /sign in|log ?in/i.test((x.innerText||x.value||''));})[0];"
                + "if(b){b.click();}else{var f=u.closest('form');if(f)f.submit();}"
                + "})();";
        web.evaluateJavascript(js, null);
    }

    private void bringToFront() {
        try {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            startActivity(i);
        } catch (Exception ignored) {
        }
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
