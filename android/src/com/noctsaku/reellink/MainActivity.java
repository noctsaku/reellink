package com.noctsaku.reellink;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ReelLink — native app.
 *
 * One job: paste an Instagram link, watch the video right here, and
 * share a clean link on WhatsApp. No website UI inside the app.
 * Recents are kept for 24 hours only, then they reset automatically.
 */
public class MainActivity extends Activity {

    private static final String SITE_BASE = "https://noctsaku.github.io/reellink/";
    private static final String PREFS = "reellink";
    private static final String KEY_RECENTS = "recents";
    private static final long RECENT_TTL_MS = 24L * 60 * 60 * 1000;
    private static final int MAX_RECENTS = 20;

    private static final Pattern IG_URL_PATTERN =
            Pattern.compile("https?://(?:www\\.)?instagram\\.com/\\S+", Pattern.CASE_INSENSITIVE);
    private static final Pattern CODE_PATTERN =
            Pattern.compile("/(reels?|p|tv)/([A-Za-z0-9_-]{5,30})", Pattern.CASE_INSENSITIVE);
    private static final Pattern BARE_CODE_PATTERN =
            Pattern.compile("^[A-Za-z0-9_-]{8,20}$");

    private static final int BG = Color.parseColor("#0b0f17");
    private static final int CARD = Color.parseColor("#131b2c");
    private static final int BORDER = Color.parseColor("#22314e");
    private static final int TEXT = Color.parseColor("#e8eef7");
    private static final int MUTED = Color.parseColor("#8fa3bf");
    private static final int ACCENT = Color.parseColor("#7c5cff");
    private static final int GREEN = Color.parseColor("#1faa55");

    private EditText input;
    private TextView errorText;
    private FrameLayout playerHolder;
    private WebView playerView;
    private ProgressBar progressBar;
    private LinearLayout shareRow;
    private TextView linkCreatedText;
    private TextView shareLinkText;
    private Button shareBtn;
    private Button whatsBtn;
    private ScrollView scrollView;
    private LinearLayout recentsBox;
    private FrameLayout rootLayout;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;

    private String currentCode;
    private String currentType;
    private String currentUsername = "";
    private String currentShareLink;

    // ---------- lifecycle ----------

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(buildUi());
        renderRecents();

        String link = extractIgLink(getIntent());
        if (link != null) {
            input.setText(link);
            playFromInput(true);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String link = extractIgLink(intent);
        if (link != null) {
            input.setText(link);
            playFromInput(true);
        }
    }

    // ---------- UI ----------

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scrollView = scroll;
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        col.setPadding(pad, dp(22), pad, pad);
        scroll.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("ReelLink");
        title.setTextColor(TEXT);
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Paste an Instagram link. Watch it here. Send it anywhere.");
        sub.setTextColor(MUTED);
        sub.setTextSize(13.5f);
        sub.setPadding(0, dp(4), 0, dp(18));
        col.addView(sub);

        // Link inbox: one box, Paste + Watch.
        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        input = new EditText(this);
        input.setHint("Paste Instagram link…");
        input.setHintTextColor(MUTED);
        input.setTextColor(TEXT);
        input.setTextSize(14.5f);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        input.setBackground(roundedBg(CARD, BORDER, 12));
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        inputRow.addView(input, inputLp);

        Button pasteBtn = smallButton("Paste", CARD, TEXT);
        LinearLayout.LayoutParams pasteLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
        pasteLp.leftMargin = dp(8);
        inputRow.addView(pasteBtn, pasteLp);
        col.addView(inputRow);

        Button watchBtn = bigButton("▶  Watch video", ACCENT, Color.WHITE);
        LinearLayout.LayoutParams watchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        watchLp.topMargin = dp(10);
        col.addView(watchBtn, watchLp);

        errorText = new TextView(this);
        errorText.setTextColor(Color.parseColor("#ff7a7a"));
        errorText.setTextSize(13f);
        errorText.setVisibility(View.GONE);
        errorText.setPadding(0, dp(8), 0, 0);
        col.addView(errorText);

        // Player (clean cropped embed, video only).
        playerHolder = new FrameLayout(this);
        playerHolder.setBackgroundColor(Color.BLACK);
        playerHolder.setVisibility(View.GONE);
        LinearLayout.LayoutParams playerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(520));
        playerLp.topMargin = dp(16);
        col.addView(playerHolder, playerLp);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setVisibility(View.GONE);
        FrameLayout.LayoutParams pbLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3));
        playerHolder.addView(progressBar, pbLp);

        // Share row: "Link created" status + Share / WhatsApp / Copy.
        shareRow = new LinearLayout(this);
        shareRow.setOrientation(LinearLayout.VERTICAL);
        shareRow.setVisibility(View.GONE);

        linkCreatedText = new TextView(this);
        linkCreatedText.setText("✓ Link created");
        linkCreatedText.setTextColor(GREEN);
        linkCreatedText.setTextSize(16);
        linkCreatedText.setTypeface(Typeface.DEFAULT_BOLD);
        linkCreatedText.setPadding(0, dp(14), 0, dp(2));
        shareRow.addView(linkCreatedText);

        shareLinkText = new TextView(this);
        shareLinkText.setTextColor(MUTED);
        shareLinkText.setTextSize(12.5f);
        shareLinkText.setSingleLine(true);
        shareLinkText.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        shareLinkText.setPadding(0, 0, 0, dp(10));
        shareRow.addView(shareLinkText);

        LinearLayout shareBtns = new LinearLayout(this);
        shareBtns.setOrientation(LinearLayout.HORIZONTAL);
        shareBtn = bigButton("Share", ACCENT, Color.WHITE);
        shareBtns.addView(shareBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        whatsBtn = bigButton("WhatsApp", GREEN, Color.WHITE);
        LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        wLp.leftMargin = dp(8);
        shareBtns.addView(whatsBtn, wLp);
        Button copyBtn = bigButton("Copy", CARD, TEXT);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLp.leftMargin = dp(8);
        shareBtns.addView(copyBtn, cLp);
        shareRow.addView(shareBtns);
        col.addView(shareRow);

        // Recents (24 hours only).
        TextView recentsTitle = new TextView(this);
        recentsTitle.setText("Recent (last 24 hours)");
        recentsTitle.setTextColor(TEXT);
        recentsTitle.setTextSize(15);
        recentsTitle.setTypeface(Typeface.DEFAULT_BOLD);
        recentsTitle.setPadding(0, dp(24), 0, dp(8));
        col.addView(recentsTitle);

        recentsBox = new LinearLayout(this);
        recentsBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(recentsBox);

        rootLayout = new FrameLayout(this);
        rootLayout.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        pasteBtn.setOnClickListener(v -> pasteFromClipboard());
        watchBtn.setOnClickListener(v -> playFromInput(false));
        shareBtn.setOnClickListener(v -> shareSystem());
        whatsBtn.setOnClickListener(v -> shareToWhatsApp());
        copyBtn.setOnClickListener(v -> copyShareLink(true));

        return rootLayout;
    }

    private Button bigButton(String label, int bg, int fg) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(fg);
        b.setTextSize(15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setAllCaps(false);
        b.setBackground(roundedBg(bg, bg, 12));
        b.setPadding(dp(12), dp(12), dp(12), dp(12));
        return b;
    }

    private Button smallButton(String label, int bg, int fg) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(fg);
        b.setTextSize(14);
        b.setAllCaps(false);
        b.setBackground(roundedBg(bg, BORDER, 12));
        b.setPadding(dp(14), dp(10), dp(14), dp(10));
        return b;
    }

    private GradientDrawable roundedBg(int fill, int stroke, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(radiusDp));
        g.setColor(fill);
        g.setStroke(dp(1), stroke);
        return g;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ---------- core flow ----------

    private void pasteFromClipboard() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null && cm.hasPrimaryClip()) {
            CharSequence text = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
            if (text != null && text.length() > 0) {
                input.setText(text.toString().trim());
                playFromInput(false);
                return;
            }
        }
        input.requestFocus();
    }

    private void playFromInput(boolean fromShare) {
        String raw = input.getText() == null ? "" : input.getText().toString().trim();
        String[] parsed = parseIgLink(raw);
        if (parsed == null) {
            showError(raw.isEmpty()
                    ? "Paste an Instagram link first."
                    : "That is not a valid Instagram video link. Open the reel in Instagram, tap Share → Copy link, and paste that.");
            return;
        }
        errorText.setVisibility(View.GONE);
        currentCode = parsed[0];
        currentType = parsed[1];
        currentUsername = parsed.length > 2 ? parsed[2] : "";
        currentShareLink = buildShareLink(currentCode, currentType, currentUsername);
        shareLinkText.setText(currentShareLink);
        shareRow.setVisibility(View.VISIBLE);
        playVideo(currentCode, currentType);
        addRecent(currentCode, currentType);
        if (fromShare) {
            // Shared into the app: the link is auto-created. Show it clearly,
            // copy it, and bring the Share options into view.
            copyShareLink(false);
            shareRow.post(() -> {
                scrollView.smoothScrollTo(0, shareRow.getTop());
                highlightShareButtons();
            });
            Toast.makeText(this, "Link created — tap Share or WhatsApp to send it", Toast.LENGTH_LONG).show();
        }
    }

    /** Brief green glow on the Share/WhatsApp buttons after auto-creating a link. */
    private void highlightShareButtons() {
        int glow = Color.parseColor("#25D366");
        shareBtn.setBackground(roundedBg(ACCENT, glow, 12));
        whatsBtn.setBackground(roundedBg(GREEN, glow, 12));
        shareRow.postDelayed(() -> {
            shareBtn.setBackground(roundedBg(ACCENT, ACCENT, 12));
            whatsBtn.setBackground(roundedBg(GREEN, GREEN, 12));
        }, 4000);
    }

    /** System share sheet with the created link. */
    private void shareSystem() {
        if (currentShareLink == null) return;
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, "Watch this video: " + currentShareLink);
        try {
            startActivity(Intent.createChooser(send, "Send link"));
        } catch (Exception ignored) {
        }
    }

    private void showError(String msg) {
        errorText.setText(msg);
        errorText.setVisibility(View.VISIBLE);
    }

    private static final Pattern USERNAME_PATTERN =
            Pattern.compile("instagram\\.com/([A-Za-z0-9._]{1,30})/(?:reels?|p|tv)/", Pattern.CASE_INSENSITIVE);

    /** Returns {code, type, username} or null. */
    private String[] parseIgLink(String raw) {
        if (raw == null) return null;
        String text = raw.trim();
        if (text.isEmpty()) return null;
        if (BARE_CODE_PATTERN.matcher(text).matches()) return new String[]{text, "reel", ""};
        Matcher m = CODE_PATTERN.matcher(text);
        if (m.find()) {
            String seg = m.group(1).toLowerCase();
            String type = seg.equals("p") ? "p" : seg.equals("tv") ? "tv" : "reel";
            String username = "";
            Matcher um = USERNAME_PATTERN.matcher(text);
            if (um.find()) username = um.group(1);
            return new String[]{m.group(2), type, username};
        }
        return null;
    }

    private String buildShareLink(String code, String type, String username) {
        String link = SITE_BASE + "watch.html?v=" + code;
        if (!"reel".equals(type)) link += "&t=" + type;
        if (username != null && !username.isEmpty()) link += "&u=" + username;
        return link;
    }

    private String embedUrl(String code, String type) {
        String seg = "p".equals(type) ? "p" : "tv".equals(type) ? "tv" : "reel";
        return "https://www.instagram.com/" + seg + "/" + code + "/embed/";
    }

    // ---------- player ----------

    private void playVideo(String code, String type) {
        playerHolder.setVisibility(View.VISIBLE);
        progressBar.setVisibility(View.VISIBLE);
        if (playerView == null) {
            playerView = new WebView(this);
            playerView.setBackgroundColor(Color.BLACK);
            WebSettings s = playerView.getSettings();
            s.setJavaScriptEnabled(true);
            s.setDomStorageEnabled(true);
            s.setMediaPlaybackRequiresUserGesture(false);
            s.setUserAgentString(
                    "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 "
                            + "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");
            CookieManager.getInstance().setAcceptCookie(true);
            CookieManager.getInstance().setAcceptThirdPartyCookies(playerView, true);
            playerView.addJavascriptInterface(new Object() {
                @android.webkit.JavascriptInterface
                public void share() {
                    runOnUiThread(() -> shareSystem());
                }
            }, "ReelLinkApp");
            playerView.setWebChromeClient(new WebChromeClient() {
                @Override
                public void onProgressChanged(WebView view, int p) {
                    progressBar.setVisibility(p >= 100 ? View.GONE : View.VISIBLE);
                }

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
                    getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
                    if (customViewCallback != null) {
                        customViewCallback.onCustomViewHidden();
                        customViewCallback = null;
                    }
                }
            });
            playerView.setWebViewClient(new WebViewClient() {
                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    String host = request.getUrl().getHost();
                    // Keep the user in ReelLink: Instagram tap-throughs are blocked.
                    return host != null && (host.equals("instagram.com") || host.endsWith(".instagram.com"));
                }
            });
            playerHolder.addView(playerView, 0, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        int footerCrop = "p".equals(type) ? 540 : "tv".equals(type) ? 420 : 460;
        String canonical = "https://www.instagram.com/" + ("p".equals(type) ? "p" : "tv".equals(type) ? "tv" : "reel") + "/" + code + "/";
        String html = "<!DOCTYPE html><html><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>html,body{margin:0;padding:0;background:#000;height:100%;overflow:hidden;font-family:sans-serif}"
                + ".crop{position:absolute;inset:0;overflow:hidden}"
                + "iframe{position:absolute;left:0;width:100%;border:0;top:-54px;height:calc(100% + 54px + " + footerCrop + "px)}"
                + ".creator{position:absolute;left:12px;bottom:14px;display:flex;align-items:center;gap:8px;z-index:3;text-shadow:0 1px 6px rgba(0,0,0,.8)}"
                + ".avatar{width:32px;height:32px;border-radius:50%;background:linear-gradient(45deg,#feda75,#fa7e1e,#d62976,#962fbf);color:#fff;font-weight:800;display:flex;align-items:center;justify-content:center;border:2px solid rgba(255,255,255,.85)}"
                + ".cname{color:#fff;font-weight:700;font-size:15px}"
                + ".caption{position:absolute;left:12px;bottom:54px;max-width:calc(100% - 110px);margin:0;color:#fff;font-size:13.5px;line-height:1.35;text-shadow:0 1px 6px rgba(0,0,0,.85);z-index:3;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden}"
                + ".rail{position:absolute;right:8px;bottom:16px;display:flex;flex-direction:column;gap:16px;z-index:3}"
                + ".rb{background:none;border:0;color:#fff;display:flex;flex-direction:column;align-items:center;gap:3px;font-size:11px;font-weight:600;padding:0;text-shadow:0 1px 6px rgba(0,0,0,.85)}"
                + ".rb svg{width:30px;height:30px;fill:#fff;filter:drop-shadow(0 1px 4px rgba(0,0,0,.6))}"
                + ".rb.liked svg{fill:#ff3040}"
                + ".note{position:absolute;left:50%;bottom:64px;transform:translateX(-50%);width:86%;background:rgba(10,14,24,.92);border:1px solid #22314e;border-radius:14px;color:#e8eef7;font-size:13.5px;padding:12px;z-index:4}"
                + "</style></head><body><div class='crop'>"
                + "<iframe src='" + embedUrl(code, type) + "' allowfullscreen scrolling='no' "
                + "allow='autoplay; encrypted-media; picture-in-picture; fullscreen'></iframe>"
                + "</div>"
                + "<div class='creator' id='creator' style='display:none'><span class='avatar' id='avatar'>?</span><span class='cname' id='cname'></span></div>"
                + "<p class='caption' id='caption' style='display:none'></p>"
                + "<div class='rail'>"
                + "<button class='rb' id='like'><svg viewBox='0 0 24 24'><path d='M12 21s-7.5-4.6-10-9.3C.4 8.6 2.3 5 5.7 5c2 0 3.4 1.1 4.3 2.4h4C15 6.1 16.4 5 18.4 5c3.4 0 5.3 3.6 3.7 6.7C19.5 16.4 12 21 12 21z'/></svg><span id='liketxt'>Like</span></button>"
                + "<button class='rb' id='comment'><svg viewBox='0 0 24 24'><path d='M12 3C6.5 3 2 6.6 2 11c0 2.5 1.5 4.7 3.8 6.1-.2 1.1-.8 2.6-1.8 3.9 2.2-.3 4.3-1.3 5.7-2.4.7.1 1.5.2 2.3.2 5.5 0 10-3.6 10-8S17.5 3 12 3z'/></svg><span>Comment</span></button>"
                + "<button class='rb' id='share'><svg viewBox='0 0 24 24'><path d='M21.9 2.1 3.4 10.6c-.9.4-.9 1.7.1 2.1l4.7 1.5 1.8 5.6c.3.9 1.5 1.2 2.2.5l2.7-2.7 4.9 3.6c.8.6 2 .2 2.3-.8l2.3-16.5c.2-1.1-.9-2-2-1.8z'/></svg><span>Share</span></button>"
                + "</div>"
                + "<div class='note' id='note' style='display:none'>Comments live on Instagram for this video.</div>"
                + "<script>"
                + "var CODE='" + code + "',CANON='" + canonical + "',U0='" + currentUsername + "';"
                + "function showCreator(u){if(!u)return;document.getElementById('cname').textContent='@'+u;document.getElementById('avatar').textContent=u.charAt(0).toUpperCase();document.getElementById('creator').style.display='flex';}"
                + "function showCaption(t){if(!t)return;var c=String(t).replace(/\\s+/g,' ').trim();if(!c)return;var el=document.getElementById('caption');el.textContent=c.length>140?c.slice(0,140)+'…':c;el.style.display='-webkit-box';}"
                + "if(U0)showCreator(U0);"
                + "var EH=0,VA=16/9,FOOT=" + ("p".equals(type) ? 300 : 230) + ";"
                + "function cover(){var f=document.querySelector('iframe');var H=document.documentElement.clientHeight,W=document.documentElement.clientWidth;if(!H||!W)return;var BA=FOOT===300?1.0:1.25;var vH=W*BA;var intr=vH+54+FOOT;if(EH&&EH>200&&EH<intr+40)vH=Math.min(vH,EH-54-FOOT);if(vH<50)vH=W*BA;var sc=((H+54)/vH)*1.02;if(sc<1)sc=1;if(sc>2.4)sc=2.4;f.style.height=EH?EH+'px':'calc(100% + '+(54+FOOT+200)+'px)';f.style.transformOrigin='50% 0';f.style.transform='translateY('+(-54*sc)+'px) scale('+sc+')';}"
                + "window.addEventListener('message',function(e){if(!e.origin||e.origin.indexOf('instagram.com')===-1)return;var h=0;try{var d=typeof e.data==='string'?JSON.parse(e.data):e.data;if(d&&typeof d.height==='number')h=d.height;else if(typeof d==='number')h=d;}catch(x){}if(h>100){EH=h;cover();}});"
                + "window.addEventListener('resize',cover);setTimeout(cover,300);setTimeout(cover,1500);setTimeout(cover,3500);cover();"
                + "window.__oe=function(d){try{if(d){if(d.author_name)showCreator(d.author_name);if(d.title)showCaption(d.title);if(d.thumbnail_width&&d.thumbnail_height){VA=d.thumbnail_height/d.thumbnail_width;cover();}}}catch(e){}};"
                + "var s=document.createElement('script');s.src='https://api.instagram.com/oembed/?url='+encodeURIComponent(CANON)+'&callback=__oe';document.body.appendChild(s);"
                + "function likes(){try{return JSON.parse(localStorage.getItem('reellink.likes')||'[]')}catch(e){return[]}}"
                + "function renderLike(){var on=likes().indexOf(CODE)!==-1;document.getElementById('like').className='rb'+(on?' liked':'');document.getElementById('liketxt').textContent=on?'Liked':'Like';}"
                + "document.getElementById('like').onclick=function(){var l=likes();var i=l.indexOf(CODE);if(i===-1)l.push(CODE);else l.splice(i,1);try{localStorage.setItem('reellink.likes',JSON.stringify(l))}catch(e){}renderLike();};renderLike();"
                + "document.getElementById('comment').onclick=function(){var n=document.getElementById('note');n.style.display=n.style.display==='none'?'block':'none';};"
                + "document.getElementById('share').onclick=function(){if(window.ReelLinkApp)ReelLinkApp.share();};"
                + "</script></body></html>";
        playerView.loadDataWithBaseURL("https://noctsaku.github.io/", html, "text/html", "utf-8", null);
    }

    // ---------- sharing ----------

    private void shareToWhatsApp() {
        if (currentShareLink == null) return;
        String text = "Watch this video: " + currentShareLink;
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, text);
        send.setPackage("com.whatsapp");
        try {
            startActivity(send);
        } catch (Exception e) {
            try {
                startActivity(Intent.createChooser(send, "Send link"));
            } catch (Exception ignored) {
            }
        }
    }

    private void copyShareLink(boolean toast) {
        if (currentShareLink == null) return;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("ReelLink", currentShareLink));
        if (toast) Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
    }

    // ---------- recents (24-hour expiry) ----------

    private static class Recent {
        String code;
        String type;
        long at;
    }

    private List<Recent> loadRecents() {
        List<Recent> out = new ArrayList<>();
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        String raw = prefs.getString(KEY_RECENTS, "[]");
        long now = System.currentTimeMillis();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Recent r = new Recent();
                r.code = o.optString("code");
                r.type = o.optString("type", "reel");
                r.at = o.optLong("at", 0);
                if (!r.code.isEmpty() && now - r.at < RECENT_TTL_MS) out.add(r);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private void saveRecents(List<Recent> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Recent r : list) {
                JSONObject o = new JSONObject();
                o.put("code", r.code);
                o.put("type", r.type);
                o.put("at", r.at);
                arr.put(o);
            }
        } catch (Exception ignored) {
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_RECENTS, arr.toString()).apply();
    }

    private void addRecent(String code, String type) {
        List<Recent> list = loadRecents();
        list.removeIf(r -> r.code.equals(code) && r.type.equals(type));
        Recent r = new Recent();
        r.code = code;
        r.type = type;
        r.at = System.currentTimeMillis();
        list.add(0, r);
        while (list.size() > MAX_RECENTS) list.remove(list.size() - 1);
        saveRecents(list);
        renderRecents();
    }

    private void renderRecents() {
        List<Recent> list = loadRecents();
        saveRecents(list); // persist the 24-hour cleanup
        recentsBox.removeAllViews();
        if (list.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Videos you watch will stay here for 24 hours.");
            empty.setTextColor(MUTED);
            empty.setTextSize(13f);
            recentsBox.addView(empty);
            return;
        }
        for (Recent r : list) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(roundedBg(CARD, BORDER, 12));
            row.setPadding(dp(14), dp(10), dp(10), dp(10));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = dp(8);

            LinearLayout meta = new LinearLayout(this);
            meta.setOrientation(LinearLayout.VERTICAL);
            TextView codeTv = new TextView(this);
            codeTv.setText(typeLabel(r.type) + " · " + r.code);
            codeTv.setTextColor(TEXT);
            codeTv.setTextSize(13.5f);
            TextView timeTv = new TextView(this);
            timeTv.setText(timeAgo(r.at));
            timeTv.setTextColor(MUTED);
            timeTv.setTextSize(12f);
            meta.addView(codeTv);
            meta.addView(timeTv);
            row.addView(meta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button playBtn = smallButton("Play", CARD, TEXT);
            playBtn.setOnClickListener(v -> {
                input.setText("https://www.instagram.com/" + ("p".equals(r.type) ? "p" : "tv".equals(r.type) ? "tv" : "reel") + "/" + r.code + "/");
                playFromInput(false);
            });
            row.addView(playBtn);

            Button delBtn = smallButton("✕", CARD, MUTED);
            LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            delLp.leftMargin = dp(6);
            delBtn.setOnClickListener(v -> {
                List<Recent> next = loadRecents();
                next.removeIf(x -> x.code.equals(r.code) && x.type.equals(r.type));
                saveRecents(next);
                renderRecents();
            });
            row.addView(delBtn, delLp);

            recentsBox.addView(row, rowLp);
        }
    }

    private String typeLabel(String type) {
        return "p".equals(type) ? "Post" : "tv".equals(type) ? "Video" : "Reel";
    }

    private String timeAgo(long ts) {
        long s = (System.currentTimeMillis() - ts) / 1000;
        if (s < 60) return "just now";
        long m = s / 60;
        if (m < 60) return m + " min ago";
        long h = m / 60;
        return h + (h == 1 ? " hr ago" : " hrs ago");
    }

    // ---------- intents ----------

    private String extractIgLink(Intent intent) {
        if (intent == null) return null;
        String action = intent.getAction();
        if (Intent.ACTION_VIEW.equals(action) && intent.getData() != null) {
            return intent.getData().toString();
        }
        if (Intent.ACTION_SEND.equals(action)) {
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (text == null && intent.getClipData() != null && intent.getClipData().getItemCount() > 0) {
                CharSequence cs = intent.getClipData().getItemAt(0).coerceToText(this);
                if (cs != null) text = cs.toString();
            }
            if (text != null) {
                Matcher m = IG_URL_PATTERN.matcher(text);
                if (m.find()) return m.group();
                // Some shares carry the bare code or a scheme-less URL.
                if (CODE_PATTERN.matcher(text).find() || BARE_CODE_PATTERN.matcher(text.trim()).matches()) {
                    return text.trim();
                }
            }
        }
        return null;
    }

    @Override
    public void onBackPressed() {
        if (customView != null && playerView != null) {
            playerView.getWebChromeClient().onHideCustomView();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (playerView != null) playerView.destroy();
        super.onDestroy();
    }
}
