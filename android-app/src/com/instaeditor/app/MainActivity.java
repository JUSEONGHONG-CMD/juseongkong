package com.instaeditor.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/* 편집기(assets/www/index.html)를 https://appassets.androidplatform.net 주소로 띄움.
   https 주소라서 영상 만들기(WebCodecs)와 자동 저장(IndexedDB)이 브라우저와 똑같이 동작한다. */
public class MainActivity extends Activity {
    static final String HOST = "appassets.androidplatform.net";
    static final int REQ_FILE = 1;
    static final String FOLDER = "인스타편집기";

    WebView web;
    FrameLayout root;
    View fullView;
    WebChromeClient.CustomViewCallback fullCb;
    ValueCallback<Uri[]> fileCb;
    final Map<String, OutputStream> outs = new HashMap<>();
    final Map<String, Uri> uris = new HashMap<>();
    final Map<String, String> kinds = new HashMap<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int bg = Color.parseColor("#111111");
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        root = new FrameLayout(this);
        root.setBackgroundColor(bg);
        web = new WebView(this);
        web.setBackgroundColor(bg);
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setTextZoom(100);
        s.setSupportZoom(false);
        if (Build.VERSION.SDK_INT >= 33) s.setAlgorithmicDarkeningAllowed(false);

        web.addJavascriptInterface(new Bridge(), "AndroidSave");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (!HOST.equals(u.getHost())) return null;
                String p = u.getPath();
                if (p == null || p.equals("/") || p.isEmpty()) p = "/index.html";
                try {
                    InputStream in = getAssets().open("www" + p);
                    String mime = p.endsWith(".html") ? "text/html" : p.endsWith(".js") ? "application/javascript" : p.endsWith(".png") ? "image/png" : "application/octet-stream";
                    return new WebResourceResponse(mime, "utf-8", in);
                } catch (IOException e) {
                    return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", new HashMap<String, String>(), new ByteArrayInputStream(new byte[0]));
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (HOST.equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                List<String> mimes = new ArrayList<>();
                for (String a : p.getAcceptTypes()) {
                    if (a == null) continue;
                    for (String x : a.split(",")) { x = x.trim(); if (x.contains("/")) mimes.add(x); }
                }
                if (mimes.isEmpty()) i.setType("*/*");
                else if (mimes.size() == 1) i.setType(mimes.get(0));
                else { i.setType("*/*"); i.putExtra(Intent.EXTRA_MIME_TYPES, mimes.toArray(new String[0])); }
                if (p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try {
                    startActivityForResult(Intent.createChooser(i, null), REQ_FILE);
                } catch (Exception e) {
                    fileCb = null;
                    return false;
                }
                return true;
            }

            /* 편집기의 '전체 화면' 버튼 */
            @Override
            public void onShowCustomView(View view, CustomViewCallback cb) {
                if (fullView != null) { cb.onCustomViewHidden(); return; }
                fullView = view; fullCb = cb;
                root.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                bars(false);
            }

            @Override
            public void onHideCustomView() {
                if (fullView == null) return;
                root.removeView(fullView); fullView = null;
                if (fullCb != null) fullCb.onCustomViewHidden();
                fullCb = null;
                bars(true);
            }
        });
        if (b != null) web.restoreState(b);
        else web.loadUrl("https://" + HOST + "/index.html");
    }

    void bars(boolean show) {
        WindowInsetsController c = getWindow().getInsetsController();
        if (c == null) return;
        if (show) c.show(WindowInsets.Type.systemBars());
        else {
            c.hide(WindowInsets.Type.systemBars());
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req != REQ_FILE) { super.onActivityResult(req, res, data); return; }
        if (fileCb == null) return;
        Uri[] r = null;
        if (res == RESULT_OK && data != null) {
            ClipData c = data.getClipData();
            if (c != null && c.getItemCount() > 0) {
                r = new Uri[c.getItemCount()];
                for (int k = 0; k < r.length; k++) r[k] = c.getItemAt(k).getUri();
            } else if (data.getData() != null) r = new Uri[]{data.getData()};
        }
        fileCb.onReceiveValue(r);
        fileCb = null;
    }

    /* 앱이 뒤로 가거나 꺼질 때 지금 작업을 바로 저장 */
    @Override
    protected void onPause() {
        super.onPause();
        if (web != null) web.evaluateJavascript("try{window.dispatchEvent(new Event('pagehide'))}catch(e){}", null);
    }

    @Override
    public void onBackPressed() {
        if (fullView != null) { web.evaluateJavascript("try{document.exitFullscreen()}catch(e){}", null); return; }
        new AlertDialog.Builder(this)
            .setMessage("편집기를 닫을까요? 작업은 자동으로 저장돼요.")
            .setPositiveButton("닫기", (d, w) -> finish())
            .setNegativeButton("취소", null)
            .show();
    }

    /* 편집기에서 만든 사진·영상·작업 파일을 기기에 저장 (사진·영상은 갤러리, 나머지는 다운로드 폴더) */
    private Toast lastToast;

    class Bridge {
        @JavascriptInterface
        public String begin(String name, String mime) {
            try {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                Uri col; String dir, kind;
                if (mime.startsWith("video/")) {
                    col = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                    dir = Environment.DIRECTORY_MOVIES + "/" + FOLDER; kind = "갤러리(영상)";
                } else if (mime.startsWith("image/")) {
                    col = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                    dir = Environment.DIRECTORY_PICTURES + "/" + FOLDER; kind = "갤러리(사진)";
                } else {
                    col = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                    dir = Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER; kind = "다운로드/" + FOLDER + " 폴더";
                }
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, dir);
                cv.put(MediaStore.MediaColumns.IS_PENDING, 1);
                Uri u = getContentResolver().insert(col, cv);
                if (u == null) return "";
                OutputStream o = getContentResolver().openOutputStream(u);
                if (o == null) return "";
                String id = UUID.randomUUID().toString();
                outs.put(id, o); uris.put(id, u); kinds.put(id, kind);
                return id;
            } catch (Exception e) {
                return "";
            }
        }

        @JavascriptInterface
        public boolean append(String id, String b64) {
            try {
                OutputStream o = outs.get(id);
                if (o == null) return false;
                o.write(Base64.decode(b64, Base64.DEFAULT));
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public boolean end(String id, boolean quiet) {
            try {
                OutputStream o = outs.remove(id);
                Uri u = uris.remove(id);
                String kind = kinds.remove(id);
                if (o == null || u == null) return false;
                o.close();
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(u, cv, null, null);
                /* 여러 장을 저장해도 안내가 줄줄이 밀려 뜨지 않게, 앞의 안내는 지우고 마지막 것만 보여 줌 */
                if (!quiet) runOnUiThread(() -> {
                    if (lastToast != null) lastToast.cancel();
                    lastToast = Toast.makeText(MainActivity.this, kind + "에 저장했어요", Toast.LENGTH_SHORT);
                    lastToast.show();
                });
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public void cancel(String id) {
            try {
                OutputStream o = outs.remove(id);
                Uri u = uris.remove(id);
                kinds.remove(id);
                if (o != null) o.close();
                if (u != null) getContentResolver().delete(u, null, null);
            } catch (Exception e) { }
        }
    }
}
