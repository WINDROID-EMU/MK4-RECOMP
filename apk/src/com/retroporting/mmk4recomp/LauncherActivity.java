package com.retroporting.mmk4recomp;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.graphics.Color;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class LauncherActivity extends Activity {
    private static final int REQ_MANAGE_STORAGE = 1001;
    private static final int REQ_LEGACY_STORAGE = 1002;
    private static final int REQ_PICK_DIR = 1003;
    private static final int REQ_PICK_TEXTURAS = 1004;

    private static final String PREFS_NAME = "mmk4recomp_prefs";
    private static final String KEY_LAST_DISC = "last_disc_path";
    private static final String KEY_LAST_DIR = "last_dir_path";
    private static final String KEY_TEXTURAS_DIR = "texturas_dir_path";
    private static final String KEY_LOAD_TEXTURES = "load_textures_enabled";

    private FrameLayout rootContainer;
    private LinearLayout setupLayout;
    private WebView titleWebView;
    private TextView statusText;
    private Button actionButton;
    private ListView fileListView;

    private boolean askedStorageOnce = false;
    private boolean autoOpenedPicker = false;
    private boolean titleLoaded = false;
    private final List<File> foundDiscs = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        buildUi();
        enableImmersiveFullscreen();
    }

    @Override
    protected void onResume() {
        super.onResume();
        enableImmersiveFullscreen();
        refreshState();
        if (titleLoaded && titleWebView != null && titleWebView.getVisibility() == View.VISIBLE) {
            titleWebView.evaluateJavascript("if (window.resumeTitleBgm) window.resumeTitleBgm();", null);
        }
    }

    @Override
    protected void onPause() {
        if (titleLoaded && titleWebView != null) {
            titleWebView.evaluateJavascript("if (window.pauseTitleBgm) window.pauseTitleBgm();", null);
        }
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            enableImmersiveFullscreen();
        }
    }

    @SuppressWarnings("deprecation")
    private void enableImmersiveFullscreen() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_FULLSCREEN);
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void buildUi() {
        rootContainer = new FrameLayout(this);
        rootContainer.setBackgroundColor(Color.parseColor("#070605"));

        setupLayout = new LinearLayout(this);
        setupLayout.setOrientation(LinearLayout.VERTICAL);
        setupLayout.setBackgroundColor(Color.parseColor("#111318"));
        int pad = dp(24);
        setupLayout.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Mortal Kombat 4 Recomp");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        setupLayout.addView(title);

        statusText = new TextView(this);
        statusText.setTextColor(Color.parseColor("#D0D5DD"));
        statusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        statusText.setPadding(0, dp(16), 0, dp(16));
        statusText.setGravity(Gravity.CENTER_HORIZONTAL);
        setupLayout.addView(statusText);

        actionButton = new Button(this);
        actionButton.setAllCaps(false);
        setupLayout.addView(actionButton);

        fileListView = new ListView(this);
        fileListView.setVisibility(View.GONE);
        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f);
        listLp.topMargin = dp(16);
        setupLayout.addView(fileListView, listLp);

        fileListView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < foundDiscs.size()) {
                    saveSelectedDisc(foundDiscs.get(position).getAbsolutePath());
                    showTitleScreen();
                }
            }
        });

        titleWebView = new WebView(this);
        titleWebView.setBackgroundColor(Color.parseColor("#070605"));
        titleWebView.setVisibility(View.GONE);
        WebSettings ws = titleWebView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        titleWebView.setWebViewClient(new WebViewClient());
        titleWebView.addJavascriptInterface(new PSXRecompBridge(), "PSXRecompBridge");

        rootContainer.addView(setupLayout, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        rootContainer.addView(titleWebView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        setContentView(rootContainer);
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }

    private boolean hasStoragePermission() {
        if (Build.VERSION.SDK_INT >= 30) {
            return Environment.isExternalStorageManager();
        }
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivityForResult(intent, REQ_MANAGE_STORAGE);
            } catch (Exception e) {
                Intent intent = new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
                startActivityForResult(intent, REQ_MANAGE_STORAGE);
            }
        } else {
            requestPermissions(new String[] {
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
            }, REQ_LEGACY_STORAGE);
        }
    }

    private void openDirectoryPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        startActivityForResult(intent, REQ_PICK_DIR);
    }

    private void refreshState() {
        if (!hasStoragePermission()) {
            titleWebView.setVisibility(View.GONE);
            setupLayout.setVisibility(View.VISIBLE);
            statusText.setText("Conceda a permissão de gerenciamento de armazenamento para acessar os arquivos .bin / .iso / .cue do jogo.");
            actionButton.setText("Conceder Acesso ao Armazenamento");
            actionButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    requestStoragePermission();
                }
            });
            fileListView.setVisibility(View.GONE);

            if (!askedStorageOnce) {
                askedStorageOnce = true;
                requestStoragePermission();
            }
            return;
        }

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String lastDisc = prefs.getString(KEY_LAST_DISC, "");

        if (lastDisc != null && !lastDisc.isEmpty() && new File(lastDisc).exists()) {
            showTitleScreen();
            return;
        }

        titleWebView.setVisibility(View.GONE);
        setupLayout.setVisibility(View.VISIBLE);
        statusText.setText("Acesso ao armazenamento concedido.\nEscolha a pasta onde está o arquivo .bin, .iso ou .cue do Mortal Kombat 4.");
        actionButton.setText("Escolher Pasta do Jogo (ISO / BIN / CUE)");
        actionButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openDirectoryPicker();
            }
        });

        if (!autoOpenedPicker) {
            autoOpenedPicker = true;
            openDirectoryPicker();
        }
    }

    private void showTitleScreen() {
        setupLayout.setVisibility(View.GONE);
        titleWebView.setVisibility(View.VISIBLE);
        if (!titleLoaded) {
            titleLoaded = true;
            titleWebView.loadUrl("file:///android_asset/title/mk4_psxrecomp_title.html");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_MANAGE_STORAGE) {
            if (hasStoragePermission()) {
                refreshState();
            }
        } else if (requestCode == REQ_PICK_DIR && resultCode == RESULT_OK && data != null) {
            Uri treeUri = data.getData();
            if (treeUri != null) {
                String dirPath = resolveTreeUriToPath(treeUri);
                if (dirPath != null) {
                    handleSelectedDirectory(new File(dirPath));
                } else {
                    Toast.makeText(this, "Não foi possível resolver o caminho da pasta selecionada.", Toast.LENGTH_LONG).show();
                }
            }
        } else if (requestCode == REQ_PICK_TEXTURAS && resultCode == RESULT_OK && data != null) {
            Uri treeUri = data.getData();
            if (treeUri != null) {
                String dirPath = resolveTreeUriToPath(treeUri);
                if (dirPath != null) {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                            .edit()
                            .putString(KEY_TEXTURAS_DIR, dirPath)
                            .apply();
                    sendJsCall("window.onTexturePackStatus", buildTexturePackStatusJson());
                }
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LEGACY_STORAGE && hasStoragePermission()) {
            refreshState();
        }
    }

    private String resolveTreeUriToPath(Uri treeUri) {
        String docId = DocumentsContract.getTreeDocumentId(treeUri);
        if (docId == null) return null;
        String[] parts = docId.split(":", 2);
        String type = parts[0];
        String rel = parts.length > 1 ? parts[1] : "";
        if ("primary".equalsIgnoreCase(type)) {
            String base = Environment.getExternalStorageDirectory().getAbsolutePath();
            return rel.isEmpty() ? base : base + "/" + rel;
        }
        File storageRoot = new File("/storage/" + type);
        if (storageRoot.exists()) {
            return rel.isEmpty() ? storageRoot.getAbsolutePath() : storageRoot.getAbsolutePath() + "/" + rel;
        }
        return null;
    }

    private void handleSelectedDirectory(File dir) {
        if (!dir.exists() || !dir.isDirectory()) {
            statusText.setText("Pasta inválida: " + dir.getAbsolutePath());
            return;
        }

        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_DIR, dir.getAbsolutePath())
                .apply();

        foundDiscs.clear();
        List<File> cueOrIso = new ArrayList<>();
        List<File> bins = new ArrayList<>();

        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (!f.isFile()) continue;
                String name = f.getName().toLowerCase();
                if (name.endsWith(".cue") || name.endsWith(".chd") || name.endsWith(".iso")) {
                    cueOrIso.add(f);
                } else if (name.endsWith(".bin")) {
                    bins.add(f);
                }
            }
        }

        if (!cueOrIso.isEmpty()) {
            foundDiscs.addAll(cueOrIso);
        } else {
            foundDiscs.addAll(bins);
        }

        Collections.sort(foundDiscs, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });

        if (foundDiscs.isEmpty()) {
            fileListView.setVisibility(View.GONE);
            statusText.setText("Nenhum arquivo .cue, .iso, .chd ou .bin encontrado em:\n" + dir.getAbsolutePath());
            return;
        }

        if (foundDiscs.size() == 1) {
            saveSelectedDisc(foundDiscs.get(0).getAbsolutePath());
            showTitleScreen();
            return;
        }

        List<String> labels = new ArrayList<>();
        for (File f : foundDiscs) {
            labels.add(f.getName());
        }
        fileListView.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, labels));
        fileListView.setVisibility(View.VISIBLE);
        statusText.setText("Selecione o arquivo do jogo em:\n" + dir.getAbsolutePath());
    }

    private void saveSelectedDisc(String discPath) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_DISC, discPath)
                .apply();
    }

    private void writeRecompilerSettings(String settingsJson) {
        try {
            extractRuntimeAssets();
            JSONObject obj = (settingsJson != null && !settingsJson.isEmpty())
                    ? new JSONObject(settingsJson)
                    : new JSONObject();
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            boolean loadTex = prefs.getBoolean(KEY_LOAD_TEXTURES, false);
            String texDir = resolveTexturasDir(prefs);
            boolean useHdTextures = loadTex && texDir != null && !texDir.isEmpty();

            String renderer = obj.optString("renderer_backend", "opengl").toLowerCase();
            if (!renderer.equals("software") && !renderer.equals("opengl") && !renderer.equals("vulkan")) {
                renderer = "opengl";
            }
            if (useHdTextures && !renderer.equals("opengl")) {
                renderer = "opengl";
            }
            String scaleRaw = obj.optString("internal_scale", "4").trim();
            if (scaleRaw.isEmpty()) scaleRaw = "4";
            String internalRes = scaleRaw.endsWith("x") ? scaleRaw : (scaleRaw + "x");
            String aspect = obj.optString("aspect_ratio", "20:9");
            boolean pgxp = obj.optBoolean("pgxp_cpu_mode", true);
            boolean bilinear = obj.optBoolean("bilinear_filtering", false);
            boolean vsync = obj.optBoolean("vsync", true);
            boolean hostMute = obj.optBoolean("host_mute", false);
            int volume = hostMute ? 0 : obj.optInt("master_volume", 100);
            volume = Math.max(0, Math.min(100, volume));

            StringBuilder sb = new StringBuilder();
            sb.append("settings_format = 2\n\n");
            sb.append("[video]\n");
            sb.append("fullscreen = 1\n");
            sb.append("renderer = \"").append(renderer).append("\"\n");
            sb.append("internal_resolution = \"").append(internalRes).append("\"\n");
            sb.append("vsync = \"").append(vsync ? "on" : "off").append("\"\n");
            sb.append("aspect_ratio = \"").append(aspect).append("\"\n");
            sb.append("texture_filtering = \"").append(bilinear ? "bilinear" : "nearest").append("\"\n");
            sb.append("geometry_correction = ").append(pgxp ? "true" : "false").append("\n");
            sb.append("perspective_texturing = ").append(pgxp ? "true" : "false").append("\n");
            sb.append("pgxp_cpu_mode = ").append(pgxp ? "true" : "false").append("\n\n");
            sb.append("[audio]\n");
            sb.append("volume = ").append(volume).append("\n");

            File settingsFile = new File(getFilesDir(), "settings.toml");
            try (FileOutputStream fos = new FileOutputStream(settingsFile)) {
                fos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            }

            StringBuilder hdCfg = new StringBuilder();
            if (useHdTextures) {
                hdCfg.append("root=").append(texDir).append("\n");
                hdCfg.append("load=1\n");
                hdCfg.append("dump=0\n");
            }
            File hdFile = new File(getFilesDir(), "hd_textures.cfg");
            try (FileOutputStream fos = new FileOutputStream(hdFile)) {
                fos.write(hdCfg.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private String preferCueIfAvailable(String path) {
        if (path == null || path.isEmpty()) return path;
        if (path.toLowerCase().endsWith(".bin")) {
            String stem = path.substring(0, path.length() - 4);
            File cueUpper = new File(stem + ".CUE");
            File cueLower = new File(stem + ".cue");
            if (cueLower.exists()) return cueLower.getAbsolutePath();
            if (cueUpper.exists()) return cueUpper.getAbsolutePath();
        }
        return path;
    }

    private void launchGame(String settingsJson) {
        String discPath = preferCueIfAvailable(getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(KEY_LAST_DISC, ""));
        if (discPath == null || discPath.isEmpty() || !new File(discPath).exists()) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    openDirectoryPicker();
                }
            });
            return;
        }
        writeRecompilerSettings(settingsJson);
        Intent intent = new Intent(this, MK4Activity.class);
        intent.putExtra(MK4Activity.EXTRA_DISC_PATH, discPath);
        startActivity(intent);
    }

    private void launchNetplayGame(String settingsJson, int slot, String bindHostPort,
                                   String peerHostPort, int delay, long sessionId) {
        String discPath = preferCueIfAvailable(getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(KEY_LAST_DISC, ""));
        if (discPath == null || discPath.isEmpty() || !new File(discPath).exists()) {
            sendLanStatus("error", "Selecione a ROM do jogo antes de iniciar o Multiplayer!");
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    openDirectoryPicker();
                }
            });
            return;
        }
        writeRecompilerSettings(settingsJson);
        Intent intent = new Intent(this, MK4Activity.class);
        intent.putExtra(MK4Activity.EXTRA_DISC_PATH, discPath);
        intent.putExtra(MK4Activity.EXTRA_NETPLAY, true);
        intent.putExtra(MK4Activity.EXTRA_NET_SLOT, slot);
        intent.putExtra(MK4Activity.EXTRA_NET_BIND, bindHostPort);
        intent.putExtra(MK4Activity.EXTRA_NET_PEER, peerHostPort);
        intent.putExtra(MK4Activity.EXTRA_NET_DELAY, delay);
        intent.putExtra(MK4Activity.EXTRA_NET_SESSION_ID, sessionId);
        startActivity(intent);
    }

    private static final int LAN_LOBBY_PORT = 17777;
    private volatile boolean lanRunning = false;
    private volatile DatagramSocket lanSocket = null;
    private WifiManager.MulticastLock lanMulticastLock = null;

    private void sendLanStatus(String state, String message) {
        try {
            JSONObject obj = new JSONObject();
            obj.put("state", state);
            obj.put("message", message);
            sendJsCall("window.onLanStatus", obj.toString());
        } catch (Exception ignored) {}
    }

    private void closeLanSocket() {
        lanRunning = false;
        DatagramSocket s = lanSocket;
        lanSocket = null;
        if (s != null) {
            try { s.close(); } catch (Exception ignored) {}
        }
        if (lanMulticastLock != null) {
            try {
                if (lanMulticastLock.isHeld()) lanMulticastLock.release();
            } catch (Exception ignored) {}
            lanMulticastLock = null;
        }
    }

    private String resolveLocalIpv4() {
        try {
            String fallback = "";
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface iface = ifaces.nextElement();
                if (!iface.isUp() || iface.isLoopback()) continue;
                String name = iface.getName().toLowerCase();
                Enumeration<InetAddress> addrs = iface.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        String ip = addr.getHostAddress();
                        if (name.contains("wlan") || name.contains("ap") || name.contains("swlan")) {
                            return ip;
                        }
                        if (fallback.isEmpty()) fallback = ip;
                    }
                }
            }
            return fallback;
        } catch (Exception e) {
            return "";
        }
    }

    public class PSXRecompBridge {
        @JavascriptInterface
        public String getLocalIpAddress() {
            return resolveLocalIpv4();
        }

        @JavascriptInterface
        public void stopLanLobby() {
            closeLanSocket();
        }

        @JavascriptInterface
        public void startLanHost(final String hostName, final int delay, final String settingsJson) {
            closeLanSocket();
            final String discPath = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(KEY_LAST_DISC, "");
            if (discPath == null || discPath.isEmpty() || !new File(discPath).exists()) {
                sendLanStatus("error", "Selecione a ROM do jogo antes de criar a sala!");
                return;
            }
            lanRunning = true;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                        if (wm != null) {
                            lanMulticastLock = wm.createMulticastLock("mk4_lan");
                            lanMulticastLock.setReferenceCounted(false);
                            lanMulticastLock.acquire();
                        }
                        final String myIp = resolveLocalIpv4();
                        final long sessionId = 100000L + (System.currentTimeMillis() % 899999L);
                        final String safeName = (hostName != null && !hostName.trim().isEmpty())
                                ? hostName.replace("|", "").trim() : "Host MK4";
                        DatagramSocket sock = new DatagramSocket(LAN_LOBBY_PORT);
                        sock.setBroadcast(true);
                        sock.setSoTimeout(1000);
                        lanSocket = sock;
                        sendLanStatus("hosting", "Sala criada (" + (myIp.isEmpty() ? "Wi-Fi" : myIp) + ":7777). Aguardando P2...");
                        byte[] buf = new byte[1024];
                        long lastBeacon = 0;
                        while (lanRunning && !sock.isClosed()) {
                            long now = System.currentTimeMillis();
                            if (now - lastBeacon >= 1000) {
                                lastBeacon = now;
                                String beacon = "MK4_HOST|" + safeName + "|" + myIp + "|7777|" + sessionId;
                                byte[] bData = beacon.getBytes(StandardCharsets.UTF_8);
                                try {
                                    sock.send(new DatagramPacket(bData, bData.length,
                                            InetAddress.getByName("255.255.255.255"), LAN_LOBBY_PORT));
                                } catch (Exception ignored) {}
                            }
                            try {
                                DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                                sock.receive(pkt);
                                String msg = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8).trim();
                                if (msg.equals("MK4_DISCOVER")) {
                                    String beacon = "MK4_HOST|" + safeName + "|" + myIp + "|7777|" + sessionId;
                                    byte[] bData = beacon.getBytes(StandardCharsets.UTF_8);
                                    sock.send(new DatagramPacket(bData, bData.length, pkt.getAddress(), pkt.getPort()));
                                } else if (msg.startsWith("MK4_JOIN|")) {
                                    String[] parts = msg.split("\\|");
                                    String clientName = parts.length > 1 ? parts[1] : "P2";
                                    int clientPort = parts.length > 2 ? Integer.parseInt(parts[2]) : 7778;
                                    final String clientIp = pkt.getAddress().getHostAddress();
                                    String ack = "MK4_START|" + sessionId + "|7777";
                                    byte[] ackBytes = ack.getBytes(StandardCharsets.UTF_8);
                                    for (int k = 0; k < 3; k++) {
                                        sock.send(new DatagramPacket(ackBytes, ackBytes.length, pkt.getAddress(), pkt.getPort()));
                                    }
                                    closeLanSocket();
                                    sendLanStatus("connected", "Jogador 2 (" + clientName + " - " + clientIp + ") conectado! Iniciando...");
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            launchNetplayGame(settingsJson, 0, "0.0.0.0:7777",
                                                    clientIp + ":" + clientPort, Math.max(1, delay), sessionId);
                                        }
                                    });
                                    return;
                                }
                            } catch (java.net.SocketTimeoutException ignored) {}
                        }
                    } catch (Exception e) {
                        if (lanRunning) {
                            sendLanStatus("error", "Erro ao criar sala: " + e.getMessage());
                        }
                        closeLanSocket();
                    }
                }
            }).start();
        }

        @JavascriptInterface
        public void startLanScan() {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    DatagramSocket sock = null;
                    try {
                        sock = new DatagramSocket();
                        sock.setBroadcast(true);
                        sock.setSoTimeout(350);
                        byte[] probe = "MK4_DISCOVER".getBytes(StandardCharsets.UTF_8);
                        sock.send(new DatagramPacket(probe, probe.length,
                                InetAddress.getByName("255.255.255.255"), LAN_LOBBY_PORT));
                        Map<String, JSONObject> rooms = new HashMap<String, JSONObject>();
                        byte[] buf = new byte[1024];
                        long deadline = System.currentTimeMillis() + 2500;
                        while (System.currentTimeMillis() < deadline) {
                            try {
                                DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                                sock.receive(pkt);
                                String msg = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8).trim();
                                if (msg.startsWith("MK4_HOST|")) {
                                    String[] parts = msg.split("\\|");
                                    String name = parts.length > 1 ? parts[1] : "Host MK4";
                                    String ip = pkt.getAddress().getHostAddress();
                                    int port = parts.length > 3 ? Integer.parseInt(parts[3]) : 7777;
                                    long sid = parts.length > 4 ? Long.parseLong(parts[4]) : 1L;
                                    JSONObject r = new JSONObject();
                                    r.put("name", name);
                                    r.put("ip", ip);
                                    r.put("port", port);
                                    r.put("sessionId", sid);
                                    rooms.put(ip, r);
                                }
                            } catch (java.net.SocketTimeoutException ignored) {}
                        }
                        JSONArray arr = new JSONArray();
                        for (JSONObject r : rooms.values()) arr.put(r);
                        sendJsCall("window.onLanRooms", arr.toString());
                    } catch (Exception e) {
                        sendJsCall("window.onLanRooms", "[]");
                    } finally {
                        if (sock != null) try { sock.close(); } catch (Exception ignored) {}
                    }
                }
            }).start();
        }

        @JavascriptInterface
        public void joinLanHost(final String hostIp, final String clientName, final int delay, final String settingsJson) {
            closeLanSocket();
            final String discPath = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(KEY_LAST_DISC, "");
            if (discPath == null || discPath.isEmpty() || !new File(discPath).exists()) {
                sendLanStatus("error", "Selecione a ROM do jogo antes de entrar na sala!");
                return;
            }
            if (hostIp == null || hostIp.trim().isEmpty()) {
                sendLanStatus("error", "Informe o IP do Host.");
                return;
            }
            lanRunning = true;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        final String cleanIp = hostIp.trim();
                        final String safeName = (clientName != null && !clientName.trim().isEmpty())
                                ? clientName.replace("|", "").trim() : "Cliente MK4";
                        DatagramSocket sock = new DatagramSocket();
                        sock.setSoTimeout(800);
                        lanSocket = sock;
                        sendLanStatus("joining", "Conectando a " + cleanIp + "...");
                        InetAddress target = InetAddress.getByName(cleanIp);
                        byte[] joinBytes = ("MK4_JOIN|" + safeName + "|7778").getBytes(StandardCharsets.UTF_8);
                        byte[] buf = new byte[1024];
                        for (int attempt = 0; attempt < 6 && lanRunning && !sock.isClosed(); attempt++) {
                            sock.send(new DatagramPacket(joinBytes, joinBytes.length, target, LAN_LOBBY_PORT));
                            try {
                                DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                                sock.receive(pkt);
                                String msg = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8).trim();
                                if (msg.startsWith("MK4_START|")) {
                                    String[] parts = msg.split("\\|");
                                    final long sessionId = parts.length > 1 ? Long.parseLong(parts[1]) : 1L;
                                    final int hostGamePort = parts.length > 2 ? Integer.parseInt(parts[2]) : 7777;
                                    closeLanSocket();
                                    sendLanStatus("connected", "Conectado ao Host " + cleanIp + "! Iniciando partida...");
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            launchNetplayGame(settingsJson, 1, "0.0.0.0:7778",
                                                    cleanIp + ":" + hostGamePort, Math.max(1, delay), sessionId);
                                        }
                                    });
                                    return;
                                }
                            } catch (java.net.SocketTimeoutException ignored) {}
                        }
                        if (lanRunning) {
                            sendLanStatus("error", "Sem resposta do Host (" + cleanIp + "). Verifique o Wi-Fi/Hotspot.");
                        }
                        closeLanSocket();
                    } catch (Exception e) {
                        if (lanRunning) {
                            sendLanStatus("error", "Erro ao conectar: " + e.getMessage());
                        }
                        closeLanSocket();
                    }
                }
            }).start();
        }

        @JavascriptInterface
        public void startGame(final String settingsJson) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    launchGame(settingsJson);
                }
            });
        }

        @JavascriptInterface
        public void saveSettings(final String tomlString, final String settingsJson) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    writeRecompilerSettings(settingsJson);
                }
            });
        }

        @JavascriptInterface
        public void setShowFps(boolean show) {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putBoolean("show_fps", show)
                    .apply();
        }

        @JavascriptInterface
        public boolean getShowFps() {
            return getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .getBoolean("show_fps", false);
        }

        @JavascriptInterface
        public void checkAppUpdate() {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        long currentCode = getPackageManager()
                                .getPackageInfo(getPackageName(), 0)
                                .getLongVersionCode();
                        JSONObject rel = new JSONObject(httpGet(
                                "https://api.github.com/repos/WINDROID-EMU/MK4-RECOMP/releases/latest"));
                        String tag = rel.optString("tag_name", "");
                        long latestCode = parseBuildNumberFromTag(tag);
                        String apkUrl = "";
                        JSONArray assets = rel.optJSONArray("assets");
                        if (assets != null) {
                            for (int i = 0; i < assets.length(); i++) {
                                JSONObject a = assets.optJSONObject(i);
                                if (a != null && a.optString("name", "").endsWith(".apk")) {
                                    apkUrl = a.optString("browser_download_url", "");
                                    break;
                                }
                            }
                        }
                        JSONObject res = new JSONObject();
                        res.put("ok", true);
                        res.put("currentCode", currentCode);
                        res.put("latestTag", tag);
                        res.put("latestCode", latestCode);
                        res.put("hasUpdate", latestCode > currentCode && !apkUrl.isEmpty());
                        res.put("apkUrl", apkUrl);
                        sendJsCall("window.onAppUpdateChecked", res.toString());
                    } catch (Exception e) {
                        try {
                            JSONObject err = new JSONObject();
                            err.put("ok", false);
                            err.put("error", "Erro ao verificar update: " + e.getMessage());
                            sendJsCall("window.onAppUpdateChecked", err.toString());
                        } catch (Exception ignored) {}
                    }
                }
            }).start();
        }

        @JavascriptInterface
        public void downloadAndInstallUpdate(final String apkUrl) {
            if (apkUrl == null || apkUrl.isEmpty()) return;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        sendJsString("window.onAppUpdateProgress", "Baixando atualização...");
                        HttpURLConnection conn = (HttpURLConnection) new URL(apkUrl).openConnection();
                        conn.setInstanceFollowRedirects(true);
                        conn.setRequestProperty("User-Agent", "MMK4RECOMP-Android/0.1.0");
                        conn.setConnectTimeout(15000);
                        conn.setReadTimeout(60000);
                        File outFile = new File(getFilesDir(), "update.apk");
                        try (InputStream in = conn.getInputStream();
                             FileOutputStream out = new FileOutputStream(outFile)) {
                            byte[] buf = new byte[32768];
                            int n;
                            while ((n = in.read(buf)) > 0) {
                                out.write(buf, 0, n);
                            }
                        }
                        sendJsString("window.onAppUpdateProgress", "Abrindo instalador...");
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                Uri apkUri = Uri.parse("content://com.retroporting.mmk4recomp.provider/update.apk");
                                Intent installIntent = new Intent(Intent.ACTION_VIEW);
                                installIntent.setDataAndType(apkUri, "application/vnd.android.package-archive");
                                installIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                                startActivity(installIntent);
                            }
                        });
                    } catch (Exception e) {
                        sendJsString("window.onAppUpdateProgress", "Falha no download: " + e.getMessage());
                    }
                }
            }).start();
        }

        @JavascriptInterface
        public void pickTexturePackDir() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                    startActivityForResult(intent, REQ_PICK_TEXTURAS);
                }
            });
        }

        @JavascriptInterface
        public String getTexturePackStatus() {
            return buildTexturePackStatusJson();
        }

        @JavascriptInterface
        public boolean setLoadTexturesEnabled(boolean enabled) {
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            String texDir = resolveTexturasDir(prefs);
            int loadCount = countLoadImages(texDir);
            int dumpCount = countDumpImages(texDir);
            if (enabled && (texDir == null || texDir.isEmpty() || (loadCount == 0 && dumpCount == 0))) {
                prefs.edit().putBoolean(KEY_LOAD_TEXTURES, false).apply();
                return false;
            }
            prefs.edit().putBoolean(KEY_LOAD_TEXTURES, enabled).apply();
            return true;
        }

        @JavascriptInterface
        public void exitGame() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    finishAffinity();
                }
            });
        }

        @JavascriptInterface
        public String raGetSession() {
            try {
                SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                String user = prefs.getString("ra_user", "");
                String token = prefs.getString("ra_token", "");
                int score = prefs.getInt("ra_score", 0);
                JSONObject res = new JSONObject();
                res.put("loggedIn", !user.isEmpty() && !token.isEmpty());
                res.put("user", user);
                res.put("score", score);
                return res.toString();
            } catch (Exception e) {
                return "{\"loggedIn\":false}";
            }
        }

        @JavascriptInterface
        public void raLogout() {
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                    .remove("ra_user")
                    .remove("ra_token")
                    .remove("ra_score")
                    .apply();
        }

        @JavascriptInterface
        public void raLogin(final String username, final String password) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        String body = "r=login2&u=" + URLEncoder.encode(username, "UTF-8")
                                + "&p=" + URLEncoder.encode(password, "UTF-8");
                        JSONObject loginRes = new JSONObject(httpPost("https://retroachievements.org/dorequest.php", body));
                        if (!loginRes.optBoolean("Success", false)) {
                            String err = loginRes.optString("Error", "Falha no login do RetroAchievements.");
                            sendRaResult(false, err, null);
                            return;
                        }
                        String user = loginRes.optString("User", username);
                        String token = loginRes.optString("Token", "");
                        int score = loginRes.optInt("Score", 0);
                        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                                .putString("ra_user", user)
                                .putString("ra_token", token)
                                .putInt("ra_score", score)
                                .apply();
                        fetchAndSendRaAchievements(user, token, score);
                    } catch (Exception e) {
                        sendRaResult(false, "Erro de rede: " + e.getMessage(), null);
                    }
                }
            }).start();
        }

        @JavascriptInterface
        public void raLoadAchievements() {
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            final String user = prefs.getString("ra_user", "");
            final String token = prefs.getString("ra_token", "");
            final int score = prefs.getInt("ra_score", 0);
            if (user.isEmpty() || token.isEmpty()) {
                return;
            }
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        fetchAndSendRaAchievements(user, token, score);
                    } catch (Exception e) {
                        sendRaResult(false, "Erro ao sincronizar: " + e.getMessage(), null);
                    }
                }
            }).start();
        }
    }

    private String resolveTexturasDir(SharedPreferences prefs) {
        String saved = prefs.getString(KEY_TEXTURAS_DIR, "");
        if (saved != null && !saved.isEmpty() && new File(saved).isDirectory()) {
            return saved;
        }
        String lastDir = prefs.getString(KEY_LAST_DIR, "");
        if (lastDir != null && !lastDir.isEmpty()) {
            File cand = new File(lastDir, "TEXTURAS");
            if (cand.isDirectory()) return cand.getAbsolutePath();
        }
        File ext = new File(Environment.getExternalStorageDirectory(), "TEXTURAS");
        if (ext.isDirectory()) return ext.getAbsolutePath();
        return "";
    }

    private File findSubDir(String root, String primary, String fallback) {
        if (root == null || root.isEmpty()) return null;
        File p = new File(root, primary);
        if (p.isDirectory()) return p;
        File f = new File(root, fallback);
        if (f.isDirectory()) return f;
        return null;
    }

    private int countImageFiles(File dir) {
        if (dir == null || !dir.isDirectory()) return 0;
        File[] files = dir.listFiles();
        if (files == null) return 0;
        int count = 0;
        for (File f : files) {
            if (f.isFile()) {
                String n = f.getName().toLowerCase();
                if (n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".webp")) {
                    count++;
                }
            } else if (f.isDirectory()) {
                count += countImageFiles(f);
            }
        }
        return count;
    }

    private int countLoadImages(String root) {
        if (root == null || root.isEmpty()) return 0;
        File sub = findSubDir(root, "LOAD", "replacements");
        if (sub != null) return countImageFiles(sub);
        return countImageFiles(new File(root));
    }

    private int countDumpImages(String root) {
        if (root == null || root.isEmpty()) return 0;
        File sub = findSubDir(root, "DUMP", "dumps");
        if (sub != null) return countImageFiles(sub);
        File parent = new File(root).getParentFile();
        if (parent != null) {
            File pSub = findSubDir(parent.getAbsolutePath(), "DUMP", "dumps");
            if (pSub != null) return countImageFiles(pSub);
        }
        return 0;
    }

    private String buildTexturePackStatusJson() {
        try {
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            String root = resolveTexturasDir(prefs);
            int dumpCount = countDumpImages(root);
            int loadCount = countLoadImages(root);
            boolean validated = (root != null && !root.isEmpty() && (loadCount > 0 || dumpCount > 0));
            boolean enabled = prefs.getBoolean(KEY_LOAD_TEXTURES, false) && validated;
            JSONObject obj = new JSONObject();
            obj.put("root", root);
            obj.put("dumpCount", dumpCount);
            obj.put("loadCount", loadCount);
            obj.put("validated", validated);
            obj.put("enabled", enabled);
            return obj.toString();
        } catch (Exception e) {
            return "{\"root\":\"\",\"dumpCount\":0,\"loadCount\":0,\"validated\":false,\"enabled\":false}";
        }
    }

    private long parseBuildNumberFromTag(String tag) {
        if (tag == null) return 0;
        int idx = tag.lastIndexOf('.');
        if (idx >= 0 && idx + 1 < tag.length()) {
            try { return Long.parseLong(tag.substring(idx + 1).replaceAll("[^0-9]", "")); }
            catch (Exception ignored) {}
        }
        return 0;
    }

    private void sendJsCall(final String fn, final String jsonArg) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (titleWebView != null) {
                    titleWebView.evaluateJavascript("if (" + fn + ") " + fn + "(" + jsonArg + ");", null);
                }
            }
        });
    }

    private void sendJsString(final String fn, final String text) {
        sendJsCall(fn, JSONObject.quote(text != null ? text : ""));
    }

    private void fetchAndSendRaAchievements(String user, String token, int score) throws Exception {
        String uEnc = URLEncoder.encode(user, "UTF-8");
        String tEnc = URLEncoder.encode(token, "UTF-8");

        // Try disc MD5 first, then fallback to Mortal Kombat 4 (USA) PS1 RA GameID (11342)
        int gameId = 0;
        try {
            JSONObject gidRes = new JSONObject(httpGet(
                    "https://retroachievements.org/dorequest.php?r=gameid&m=3c3ddcb5d2fe38070fc53f556769dd4a"));
            gameId = gidRes.optInt("GameID", 0);
        } catch (Exception ignored) {}
        if (gameId <= 0) {
            gameId = 11342;
        }

        JSONObject patchRes = new JSONObject(httpGet(
                "https://retroachievements.org/dorequest.php?r=patch&u=" + uEnc + "&t=" + tEnc + "&g=" + gameId));
        if (!patchRes.optBoolean("Success", false)) {
            sendRaResult(false, patchRes.optString("Error", "Erro ao carregar conquistas do jogo."), null);
            return;
        }

        JSONObject unlocksRes = new JSONObject(httpGet(
                "https://retroachievements.org/dorequest.php?r=unlocks&u=" + uEnc + "&t=" + tEnc + "&g=" + gameId + "&h=0"));

        JSONObject payload = new JSONObject();
        payload.put("ok", true);
        payload.put("user", user);
        payload.put("score", score);
        payload.put("gameId", gameId);
        payload.put("patchData", patchRes.optJSONObject("PatchData"));
        payload.put("unlocks", unlocksRes.optJSONArray("UserUnlocks"));
        sendRaResult(true, "", payload);
    }

    private void sendRaResult(final boolean ok, final String error, final JSONObject payload) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (titleWebView == null) return;
                try {
                    JSONObject msg = payload != null ? payload : new JSONObject();
                    msg.put("ok", ok);
                    msg.put("error", error != null ? error : "");
                    String js = "if (window.onRetroAchievementsData) window.onRetroAchievementsData(" + msg.toString() + ");";
                    titleWebView.evaluateJavascript(js, null);
                } catch (Exception ignored) {}
            }
        });
    }

    private String httpGet(String urlStr) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent", "MMK4RECOMP-Android/0.1.0");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        return readHttpResponse(conn);
    }

    private String httpPost(String urlStr, String formBody) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setRequestProperty("User-Agent", "MMK4RECOMP-Android/0.1.0");
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(formBody.getBytes(StandardCharsets.UTF_8));
        }
        return readHttpResponse(conn);
    }

    private String readHttpResponse(HttpURLConnection conn) throws IOException {
        int code = conn.getResponseCode();
        InputStream is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
        if (is == null) throw new IOException("HTTP " + code);
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }

    private void extractRuntimeAssets() throws IOException {
        File destRoot = getFilesDir();
        copyAssetTree("runtime", destRoot);
    }

    private void copyAssetTree(String assetPath, File destDir) throws IOException {
        AssetManager am = getAssets();
        String[] entries = am.list(assetPath);
        if (entries == null || entries.length == 0) {
            copyAssetFile(assetPath, destDir);
            return;
        }
        if (!destDir.exists()) {
            destDir.mkdirs();
        }
        for (String entry : entries) {
            String childAsset = assetPath + "/" + entry;
            String[] sub = am.list(childAsset);
            File childDest = new File(destDir, entry);
            if (sub != null && sub.length > 0) {
                copyAssetTree(childAsset, childDest);
            } else {
                copyAssetFile(childAsset, childDest);
            }
        }
    }

    private void copyAssetFile(String assetPath, File destFile) throws IOException {
        boolean forceOverwrite = assetPath.endsWith("game.toml") || assetPath.endsWith("game_options.toml");
        if (!forceOverwrite && destFile.exists() && destFile.length() > 0) {
            return;
        }
        File parent = destFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try (InputStream in = getAssets().open(assetPath);
             OutputStream out = new FileOutputStream(destFile)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        }
    }
}
