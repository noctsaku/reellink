package com.noctsaku.reellink;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ReelLink Android app.
 *
 * A focused WebView shell around the ReelLink web app. It also:
 *  - receives Instagram links shared from other apps (Share -> ReelLink),
 *  - opens Instagram reel/post/tv links directly when tapped,
 *  - keeps the user inside ReelLink: main-frame navigations to
 *    instagram.com (e.g. an embed tap-through) are blocked so the
 *    video stays in the app instead of opening Instagram.
 */
public class MainActivity extends Activity {

    private static final String HOME_URL = "https://noctsaku.github.io/reellink/";
    private static final Pattern IG_URL_PATTERN =
            Pattern.compile("https?://(?:www\\.)?instagram\\.com/\\S+", Pattern.CASE_INSENSITIVE);

    private WebView webView;
    private ProgressBar progressBar;
    private FrameLayout rootLayout;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private String pendingIgLink;
    private boolean homeLoaded;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        rootLayout = root;
        root.setBackgroundColor(Color.parseColor("#0b0f17"));

        webView = new WebView(this);
        webView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        webView.setBackgroundColor(Color.parseColor("#0b0f17"));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        FrameLayout.LayoutParams pbParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 6);
        progressBar.setLayoutParams(pbParams);
        progressBar.setMax(100);

        root.addView(webView);
        root.addView(progressBar);
        setContentView(root);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setSupportZoom(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        // Present as a normal mobile browser so Instagram embeds behave.
        settings.setUserAgentString(
                "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 "
                        + "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");

        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progressBar.setProgress(newProgress);
                progressBar.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
            }

            /* Full-screen video: show the page's fullscreen view edge-to-edge. */
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                customView = view;
                customViewCallback = callback;
                rootLayout.addView(customView, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                webView.setVisibility(View.GONE);
                getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }

            @Override
            public void onHideCustomView() {
                if (customView == null) return;
                rootLayout.removeView(customView);
                customView = null;
                webView.setVisibility(View.VISIBLE);
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
                if (customViewCallback != null) {
                    customViewCallback.onCustomViewHidden();
                    customViewCallback = null;
                }
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
                // WhatsApp share: hand the text straight to WhatsApp so the
                // user picks people in WhatsApp's own contact picker.
                if (host.equals("wa.me") || host.endsWith(".whatsapp.com")
                        || host.equals("api.whatsapp.com")) {
                    shareToWhatsApp(extractWhatsAppText(uri));
                    return true;
                }
                // Keep Instagram main-frame navigations inside the app:
                // the embed player itself (subframe) is unaffected.
                if (host.equals("instagram.com") || host.endsWith(".instagram.com")) {
                    return true;
                }
                // Other external schemes go to their apps.
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
                if (scheme.equals("whatsapp")) {
                    shareToWhatsApp(extractWhatsAppText(uri));
                    return true;
                }
                if (!scheme.equals("http") && !scheme.equals("https")) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (Exception ignored) {
                        // No app can handle it; stay in ReelLink.
                    }
                    return true;
                }
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (url != null && url.startsWith(HOME_URL)) {
                    homeLoaded = true;
                    injectPendingLink();
                }
            }
        });

        pendingIgLink = extractIgLink(getIntent());
        webView.loadUrl(HOME_URL);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String link = extractIgLink(intent);
        if (link != null) {
            pendingIgLink = link;
            if (homeLoaded) {
                injectPendingLink();
            } else {
                webView.loadUrl(HOME_URL);
            }
        }
    }

    /** Pull an Instagram URL out of a VIEW or SEND intent, if present. */
    private String extractIgLink(Intent intent) {
        if (intent == null) return null;
        String action = intent.getAction();
        if (Intent.ACTION_VIEW.equals(action) && intent.getData() != null) {
            return intent.getData().toString();
        }
        if (Intent.ACTION_SEND.equals(action)) {
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (text != null) {
                Matcher m = IG_URL_PATTERN.matcher(text);
                if (m.find()) return m.group();
            }
        }
        return null;
    }

    /** Fill the ReelLink paste box with the shared link and submit it. */
    private void injectPendingLink() {
        if (pendingIgLink == null) return;
        final String link = pendingIgLink;
        pendingIgLink = null;
        String js = "(function(){"
                + "var i=document.getElementById('ig-url');"
                + "if(!i){return;}"
                + "i.value=" + jsQuote(link) + ";"
                + "var f=document.getElementById('link-form');"
                + "if(f){f.dispatchEvent(new Event('submit',{bubbles:true,cancelable:true}));}"
                + "})();";
        webView.evaluateJavascript(js, null);
        // The link is auto-detected and generated: copy it and point the
        // user at the WhatsApp button so sharing takes one tap.
        new Handler(Looper.getMainLooper()).postDelayed(this::finishShareFlow, 900);
    }

    /** After auto-generating from a shared link: copy it, highlight WhatsApp. */
    private void finishShareFlow() {
        String js = "(function(){"
                + "var s=document.getElementById('share-link');"
                + "var w=document.getElementById('whatsapp-btn');"
                + "if(w){w.scrollIntoView({behavior:'smooth',block:'center'});"
                + "w.style.boxShadow='0 0 0 3px #25D366';"
                + "setTimeout(function(){w.style.boxShadow='';},4000);}"
                + "return s?s.value:'';"
                + "})();";
        webView.evaluateJavascript(js, value -> {
            String shareLink = value == null ? "" : value.replaceAll("^\"|\"$", "");
            if (!shareLink.isEmpty()) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("ReelLink", shareLink));
                }
                Toast.makeText(this,
                        "Link ready & copied — tap WhatsApp to send it",
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    /** Open WhatsApp's contact picker with the share text pre-filled. */
    private void shareToWhatsApp(String text) {
        if (text == null || text.isEmpty()) text = "Watch this video";
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, text);
        send.setPackage("com.whatsapp");
        try {
            startActivity(send);
        } catch (Exception e) {
            // WhatsApp not installed: fall back to the system share sheet.
            try {
                startActivity(Intent.createChooser(send, "Send link"));
            } catch (Exception ignored) {
                // Nothing can handle it; stay in ReelLink.
            }
        }
    }

    /** Pull the ?text= payload out of a wa.me / whatsapp share URL. */
    private String extractWhatsAppText(Uri uri) {
        String text = uri.getQueryParameter("text");
        if (text != null) return text;
        String raw = uri.toString();
        int idx = raw.indexOf("text=");
        if (idx >= 0) {
            try {
                return URLDecoder.decode(raw.substring(idx + 5), "UTF-8");
            } catch (UnsupportedEncodingException ignored) {
                return raw.substring(idx + 5);
            }
        }
        return null;
    }

    private String jsQuote(String s) {
        StringBuilder sb = new StringBuilder("'");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\'' || c == '\\') sb.append('\\').append(c);
            else if (c == '\n') sb.append("\\n");
            else if (c == '\r') sb.append("\\r");
            else sb.append(c);
        }
        return sb.append('\'').toString();
    }

    @Override
    public void onBackPressed() {
        if (customView != null) {
            webView.getWebChromeClient().onHideCustomView();
        } else if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }
}
