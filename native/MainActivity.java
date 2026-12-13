package com.dosyaacici.app;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.webkit.JavascriptInterface;
import com.getcapacitor.BridgeActivity;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import org.json.JSONArray;

public class MainActivity extends BridgeActivity {
  private String pending = null;

  @Override
  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    getBridge().getWebView().addJavascriptInterface(new Object() {
      @JavascriptInterface
      public String take() { String p = pending; pending = null; return p; }
    }, "AndroidOpen");
    handle(getIntent());
  }

  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    handle(intent);
  }

  private void handle(Intent i) {
    if (i == null) return;
    Uri u = i.getData();
    if (u == null && Intent.ACTION_SEND.equals(i.getAction())) u = i.getParcelableExtra(Intent.EXTRA_STREAM);
    if (u == null) return;
    try {
      String name = null;
      if ("content".equals(u.getScheme())) {
        Cursor c = getContentResolver().query(u, null, null, null, null);
        if (c != null) {
          if (c.moveToFirst()) {
            int ix = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
            if (ix >= 0) name = c.getString(ix);
          }
          c.close();
        }
      }
      if (name == null) name = u.getLastPathSegment();
      if (name == null) name = "dosya";
      String safe = name.replaceAll("[^A-Za-z0-9._-]", "_");
      File dir = new File(getCacheDir(), "open");
      dir.mkdirs();
      File out = new File(dir, safe);
      InputStream in = getContentResolver().openInputStream(u);
      FileOutputStream os = new FileOutputStream(out);
      byte[] buf = new byte[65536];
      int n;
      while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
      os.close();
      in.close();
      JSONArray a = new JSONArray();
      a.put("/_capacitor_file_" + out.getAbsolutePath());
      a.put(name);
      pending = a.toString();
      getBridge().getWebView().post(() ->
        getBridge().getWebView().evaluateJavascript("window.checkOpen&&window.checkOpen()", null));
    } catch (Exception e) { }
  }
}
