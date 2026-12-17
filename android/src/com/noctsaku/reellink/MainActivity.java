package com.noctsaku.reellink;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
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
    private String pendingIgLink;
    private boolean homeLoaded;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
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
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
                // Keep Instagram main-frame navigations inside the app:
                // the embed player itself (subframe) is unaffected.
                if (host.equals("instagram.com") || host.endsWith(".instagram.com")) {
                    return true;
                }
                // WhatsApp share links and other external schemes go to their apps.
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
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
        if (webView != null && webView.canGoBack()) {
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
