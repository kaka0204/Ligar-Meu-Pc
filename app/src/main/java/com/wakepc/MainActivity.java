package com.wakepc;
import android.app.Activity;
import android.content.*;
import android.location.*;
import android.os.*;
import android.webkit.*;
import java.io.*;
import java.net.*;
import org.json.JSONObject;

public class MainActivity extends Activity {
  WebView w;
  public void onCreate(Bundle b) {
    super.onCreate(b);
    w = new WebView(this);
    w.getSettings().setJavaScriptEnabled(true);
    w.getSettings().setDomStorageEnabled(true);
    w.addJavascriptInterface(this, "A");
    w.setWebChromeClient(new WebChromeClient());
    setContentView(w);
    w.loadUrl("file:///android_asset/index.html");
  }
  void js(String s) { runOnUiThread(() -> w.evaluateJavascript(s, null)); }
  public void onBackPressed() { w.evaluateJavascript("back()", v -> { if (!"true".equals(v)) finish(); }); }

  @JavascriptInterface public void wake(String mac, String host, int port) {
    new Thread(() -> {
      String msg = "ok";
      try (DatagramSocket s = new DatagramSocket()) {
        String h = mac.replaceAll("[:\\- ]", "");
        if (!h.matches("[0-9a-fA-F]{12}")) throw new Exception("MAC inválido");
        if (host.isEmpty()) throw new Exception("Preencha o endereço");
        byte[] p = new byte[102];
        for (int i = 0; i < 102; i++)
          p[i] = i < 6 ? (byte) 0xff : (byte) Integer.parseInt(h.substring((i % 6) * 2, (i % 6) * 2 + 2), 16);
        s.setBroadcast(true);
        DatagramPacket d = new DatagramPacket(p, p.length, InetAddress.getByName(host), port);
        for (int i = 0; i < 3; i++) { s.send(d); Thread.sleep(100); }
      } catch (Exception e) { msg = e.getMessage(); }
      js("woke(" + JSONObject.quote(String.valueOf(msg)) + ")");
    }).start();
  }
  @JavascriptInterface public void sensors(String host) {
    new Thread(() -> {
      try {
        HttpURLConnection c = (HttpURLConnection) new URL("http://" + host + ":8085/data.json").openConnection();
        c.setConnectTimeout(3000); c.setReadTimeout(3000);
        BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
        StringBuilder t = new StringBuilder();
        for (String l; (l = r.readLine()) != null;) t.append(l);
        r.close();
        js("data(" + JSONObject.quote(t.toString()) + ")");
      } catch (Exception e) { js("data(null)"); }
    }).start();
  }
  @JavascriptInterface public void copy(String t) {
    ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Wake PC", t));
  }
  @JavascriptInterface public void locate() {
    runOnUiThread(() -> {
      if (checkSelfPermission("android.permission.ACCESS_FINE_LOCATION") != 0) {
        requestPermissions(new String[]{"android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION"}, 1);
        return;
      }
      LocationManager m = (LocationManager) getSystemService(LOCATION_SERVICE);
      boolean any = false;
      for (String p : new String[]{"network", "gps"}) {
        if (!m.isProviderEnabled(p)) continue;
        any = true;
        m.requestSingleUpdate(p, new LocationListener() {
          public void onLocationChanged(Location l) { js("here(" + l.getLatitude() + "," + l.getLongitude() + ")"); }
          public void onStatusChanged(String a, int s, Bundle x) {}
          public void onProviderEnabled(String a) {}
          public void onProviderDisabled(String a) {}
        }, Looper.getMainLooper());
      }
      if (!any) js("toast('Ative a localização do celular')");
    });
  }
  public void onRequestPermissionsResult(int c, String[] p, int[] r) {
    for (int x : r) if (x == 0) { locate(); return; }
    js("toast('Permissão de localização negada')");
  }
}
