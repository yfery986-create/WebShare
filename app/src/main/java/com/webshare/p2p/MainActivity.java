package com.webshare.p2p;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.List;

public class MainActivity extends Activity {
    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private FileOutputStream currentOutStream;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 101);
        }

        webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setMediaPlaybackRequiresUserGesture(false);

        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                request.grant(request.getResources());
            }

            @Override
            public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> callback, FileChooserParams params) {
                filePathCallback = callback;
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                startActivityForResult(Intent.createChooser(intent, "Выберите файл"), 100);
                return true;
            }
        });

        webView.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == 100 && filePathCallback != null) {
            Uri[] results = (resultCode == RESULT_OK && data != null && data.getData() != null)
                    ? new Uri[]{data.getData()} : null;
            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
        }
    }

    public class AndroidBridge {
        @JavascriptInterface
        public String getInstalledApps() {
            JSONArray array = new JSONArray();
            PackageManager pm = getPackageManager();
            List<ApplicationInfo> apps = pm.getInstalledApplications(PackageManager.GET_META_DATA);

            for (ApplicationInfo app : apps) {
                if ((app.flags & ApplicationInfo.FLAG_SYSTEM) == 0) {
                    try {
                        JSONObject obj = new JSONObject();
                        obj.put("name", pm.getApplicationLabel(app).toString());
                        obj.put("pkg", app.packageName);
                        obj.put("path", app.sourceDir);
                        File f = new File(app.sourceDir);
                        obj.put("size", f.length());

                        Drawable icon = pm.getApplicationIcon(app);
                        Bitmap bmp = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888);
                        Canvas canvas = new Canvas(bmp);
                        icon.setBounds(0, 0, 72, 72);
                        icon.draw(canvas);
                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        bmp.compress(Bitmap.CompressFormat.PNG, 80, baos);
                        obj.put("icon", "data:image/png;base64," + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP));

                        array.put(obj);
                    } catch (Exception ignored) {}
                }
            }
            return array.toString();
        }

        @JavascriptInterface
        public String readApkChunk(String path, long offset, int length) {
            try (FileInputStream fis = new FileInputStream(new File(path))) {
                fis.skip(offset);
                byte[] buffer = new byte[length];
                int read = fis.read(buffer);
                if (read > 0) {
                    return Base64.encodeToString(buffer, 0, read, Base64.NO_WRAP);
                }
            } catch (Exception ignored) {}
            return "";
        }

        @JavascriptInterface
        public void startSaveFile(String fileName) {
            try {
                File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                if (!dir.exists()) dir.mkdirs();
                File outFile = new File(dir, fileName);
                currentOutStream = new FileOutputStream(outFile);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        @JavascriptInterface
        public void appendFileChunk(String base64Data) {
            try {
                if (currentOutStream != null) {
                    byte[] data = Base64.decode(base64Data, Base64.DEFAULT);
                    currentOutStream.write(data);
                }
            } catch (Exception ignored) {}
        }

        @JavascriptInterface
        public void finishSaveFile(final String fileName) {
            try {
                if (currentOutStream != null) {
                    currentOutStream.flush();
                    currentOutStream.close();
                    currentOutStream = null;
                }
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "Сохранено в Загрузки: " + fileName, Toast.LENGTH_LONG).show());
            } catch (Exception ignored) {}
        }
    }
}
