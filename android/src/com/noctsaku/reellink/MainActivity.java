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
        currentShareLink = buildShareLink(currentCode, currentType);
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

    /** Returns {code, type} or null. */
    private String[] parseIgLink(String raw) {
        if (raw == null) return null;
        String text = raw.trim();
        if (text.isEmpty()) return null;
        if (BARE_CODE_PATTERN.matcher(text).matches()) return new String[]{text, "reel"};
        Matcher m = CODE_PATTERN.matcher(text);
        if (m.find()) {
            String seg = m.group(1).toLowerCase();
            String type = seg.equals("p") ? "p" : seg.equals("tv") ? "tv" : "reel";
            return new String[]{m.group(2), type};
        }
        return null;
    }

    private String buildShareLink(String code, String type) {
        String link = SITE_BASE + "watch.html?v=" + code;
        if (!"reel".equals(type)) link += "&t=" + type;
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
        String html = "<!DOCTYPE html><html><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>html,body{margin:0;padding:0;background:#000;height:100%;overflow:hidden}"
                + ".crop{position:absolute;inset:0;overflow:hidden}"
                + "iframe{position:absolute;left:0;width:100%;border:0;top:-54px;height:calc(100% + 54px + " + footerCrop + "px)}"
                + "</style></head><body><div class='crop'>"
                + "<iframe src='" + embedUrl(code, type) + "' allowfullscreen scrolling='no' "
                + "allow='autoplay; encrypted-media; picture-in-picture; fullscreen'></iframe>"
                + "</div></body></html>";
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
