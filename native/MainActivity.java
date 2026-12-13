package com.dosyaacici.app;

import android.content.ContentResolver;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.MimeTypeMap;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import com.getcapacitor.BridgeActivity;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends BridgeActivity {
  private String pending = null;
  private OutputStream cur = null;
  private ActivityResultLauncher<Uri> folderLauncher;

  public class JsApi {
    @JavascriptInterface
    public String take() { String p = pending; pending = null; return p; }

    @JavascriptInterface
    public void pickFolder(final String hint) {
      final Uri init = (hint == null || hint.isEmpty()) ? null : Uri.parse(hint);
      runOnUiThread(() -> folderLauncher.launch(init));
    }

    @JavascriptInterface
    public boolean openOut(String tree, String rel) {
      try {
        closeOut();
        ContentResolver cr = getContentResolver();
        Uri t = Uri.parse(tree);
        Uri dir = DocumentsContract.buildDocumentUriUsingTree(t, DocumentsContract.getTreeDocumentId(t));
        String[] parts = rel.split("/");
        for (int i = 0; i < parts.length - 1; i++) {
          if (parts[i].isEmpty()) continue;
          Uri ch = find(t, dir, parts[i]);
          if (ch == null) ch = DocumentsContract.createDocument(cr, dir, DocumentsContract.Document.MIME_TYPE_DIR, parts[i]);
          if (ch == null) return false;
          dir = ch;
        }
        String fn = parts[parts.length - 1];
        Uri f = find(t, dir, fn);
        if (f == null) {
          String ext = fn.contains(".") ? fn.substring(fn.lastIndexOf('.') + 1).toLowerCase() : "";
          String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
          if (mime == null) mime = "application/octet-stream";
          f = DocumentsContract.createDocument(cr, dir, mime, fn);
        }
        if (f == null) return false;
        cur = cr.openOutputStream(f, "wt");
        return cur != null;
      } catch (Exception e) { return false; }
    }

    @JavascriptInterface
    public boolean writeChunk(String b64) {
      try { cur.write(Base64.decode(b64, Base64.DEFAULT)); return true; } catch (Exception e) { return false; }
    }

    @JavascriptInterface
    public void closeOut() {
      try { if (cur != null) cur.close(); } catch (Exception e) { }
      cur = null;
    }
  }

  private Uri find(Uri tree, Uri dir, String name) {
    Uri ch = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(dir));
    Cursor c = getContentResolver().query(ch, new String[]{
      DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null);
    if (c == null) return null;
    try {
      while (c.moveToNext()) {
        if (name.equals(c.getString(1))) return DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0));
      }
    } finally { c.close(); }
    return null;
  }

  private void onFolderPicked(Uri t) {
    String uri = "", name = "";
    if (t != null) {
      uri = t.toString();
      try {
        Uri d = DocumentsContract.buildDocumentUriUsingTree(t, DocumentsContract.getTreeDocumentId(t));
        Cursor c = getContentResolver().query(d, new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null);
        if (c != null) { if (c.moveToFirst()) name = c.getString(0); c.close(); }
      } catch (Exception e) { }
    }
    final String js = "window.onFolder&&window.onFolder(" + JSONObject.quote(uri) + "," + JSONObject.quote(name) + ")";
    getBridge().getWebView().post(() -> getBridge().getWebView().evaluateJavascript(js, null));
  }

  @Override
  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    folderLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), this::onFolderPicked);
    getBridge().getWebView().addJavascriptInterface(new JsApi(), "AndroidOpen");
    handle(getIntent());
  }

  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    handle(intent);
  }

  private String hintFor(Uri u) {
    try {
      String pid = null;
      String p = u.getPath();
      if ("file".equals(u.getScheme())) {
        if (p != null && p.startsWith("/storage/emulated/0/")) pid = "primary:" + p.substring(20);
      } else if (DocumentsContract.isDocumentUri(this, u) && "com.android.externalstorage.documents".equals(u.getAuthority())) {
        pid = DocumentsContract.getDocumentId(u);
      } else if (p != null) {
        int ix = p.indexOf("/external_files/");
        if (ix >= 0) pid = "primary:" + p.substring(ix + 16);
        else if (p.startsWith("/storage/emulated/0/")) pid = "primary:" + p.substring(20);
      }
      if (pid == null) return "";
      int s = pid.lastIndexOf('/');
      pid = s >= 0 ? pid.substring(0, s) : pid.substring(0, pid.indexOf(':') + 1);
      return DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", pid).toString();
    } catch (Exception e) { return ""; }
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
      a.put(hintFor(u));
      pending = a.toString();
      getBridge().getWebView().post(() ->
        getBridge().getWebView().evaluateJavascript("window.checkOpen&&window.checkOpen()", null));
    } catch (Exception e) { }
  }
}
