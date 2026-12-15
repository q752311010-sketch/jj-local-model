package com.jj.localmodel;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.DocumentsContract;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class MainActivity extends Activity {
    private static final int REQ_IMPORT_SAMPLES = 11, REQ_EXPORT_SAMPLES = 12, REQ_IMPORT_MODEL = 13,
            REQ_IMPORT_ADAPTER = 14, REQ_EXPORT_PACK = 15, REQ_CENTRAL_TREE = 16, REQ_RELOCATE = 17,
            REQ_VOICE = 21, REQ_MIC = 31;
    public static final String CENTRAL_DEFAULT = "/storage/emulated/0/JJLocalModels";
    private static final String[] DENY = {"支付", "转账", "红包", "删除", "卸载", "改密码", "发微信", "发消息"};
    private static final String[][] CATALOG = {
            {"Qwen2.5-1.5B-Instruct", "1.5B", "Q4_K_M", "约1.0GB", "手机/车机", "Apache-2.0"},
            {"Qwen3-1.7B", "1.7B", "Q4_K_M", "约1.1GB", "手机/车机", "Apache-2.0"},
            {"Llama-3.2-1B-Instruct", "1B", "Q4_K_M", "约0.8GB", "手机/车机", "Llama Community"},
            {"Llama-3.2-3B-Instruct", "3B", "Q4_K_M", "约2.0GB", "手机优先", "Llama Community"},
            {"Gemma-3-1B-it", "1B", "Q4_K_M", "约0.8GB", "手机/车机", "Gemma Terms"},
            {"MiniCPM5-2B", "2B", "Q4_K_M", "约1.4GB", "手机优先", "Apache-2.0"},
    };
    // {触发词, 显示名, 手机包名, 车机包名}
    private static final String[][] APPS = {
            {"微信", "微信", "com.tencent.mm", ""},
            {"高德", "高德地图", "com.autonavi.minimap", "com.autonavi.amapauto"},
            {"QQ音乐", "QQ音乐", "com.tencent.qqmusic", "com.tencent.qqmusiccar"},
            {"音乐", "音乐", "com.tencent.qqmusic", "com.tencent.qqmusiccar"},
            {"抖音", "抖音", "com.ss.android.ugc.aweme", "com.ss.android.ugc.aweme"},
            {"豆包", "豆包", "com.larus.nova", "com.larus.nova"},
            {"小说", "番茄免费小说", "com.dragon.read", "com.dragon.read"},
            {"浏览器", "Via浏览器", "mark.via", "mark.via"},
            {"亿连", "亿连", "", "net.easyconn"},
            {"CarLife", "百度CarLife", "", "com.baidu.carlifevehiclef"},
            {"设置", "设置", "com.android.settings", "com.android.settings"},
    };

    private SharedPreferences prefs;
    private LinearLayout content;
    private JSONArray samples = new JSONArray();
    private JSONArray imported = new JSONArray();
    private final List<String> chatLines = new ArrayList<>();
    private int tab = 0;
    private int controlTarget = 0; // 0手机 1车机 2电脑
    private EditText chatInput, controlInput;
    private int voiceTarget = 0; // 0对话 1操控
    private boolean compareMode = false;
    private int relocateIndex = -1;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("jjlm", MODE_PRIVATE);
        loadData();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(247, 248, 250));
        TextView title = tv("JJ本地模型  v0.1.0", 20, true);
        title.setPadding(dp(16), dp(14), dp(16), dp(4));
        root.addView(title);
        TextView sub = tv("训练自己的模型 · 日常对话 · 操控手机/车机/电脑", 13, false);
        sub.setTextColor(Color.GRAY); sub.setPadding(dp(16), 0, dp(16), dp(8));
        root.addView(sub);
        ScrollView scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(6), dp(14), dp(16));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(Color.WHITE);
        String[] names = {"对话", "操控", "数据", "模型", "训练"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            Button btn = new Button(this);
            btn.setText(names[i]); btn.setTextSize(15);
            btn.setOnClickListener(v -> { tab = idx; render(); });
            nav.addView(btn, new LinearLayout.LayoutParams(0, dp(54), 1));
        }
        root.addView(nav);
        setContentView(root);
        if (chatLines.isEmpty()) chatLines.add("系统：本地推理引擎尚未接通。现在能用的是本地样本库回答和白名单指令操控；不会假装本地大模型在回答。先到「数据」页喂样本，或直接说「打开高德」试操控。");
        render();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }
    private TextView tv(String s, int size, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setTextColor(Color.rgb(28, 30, 34)); t.setLineSpacing(0, 1.25f);
        return t;
    }
    private Button btn(String s, View.OnClickListener l) {
        Button b = new Button(this); b.setText(s); b.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(48));
        p.topMargin = dp(8); b.setLayoutParams(p); return b;
    }
    private EditText input(String hint, boolean multi) {
        EditText e = new EditText(this); e.setHint(hint); e.setTextSize(16);
        e.setBackgroundColor(Color.WHITE); e.setPadding(dp(12), dp(10), dp(12), dp(10));
        if (multi) { e.setMinLines(2); e.setGravity(Gravity.TOP); }
        else e.setInputType(InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(8); e.setLayoutParams(p); return e;
    }
    private LinearLayout card(String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL); c.setBackgroundColor(Color.WHITE);
        c.setPadding(dp(14), dp(12), dp(14), dp(14));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(10); c.setLayoutParams(p);
        if (title != null) c.addView(tv(title, 17, true));
        content.addView(c); return c;
    }
    private void note(LinearLayout c, String s) {
        TextView t = tv(s, 14, false); t.setTextColor(Color.rgb(90, 95, 105));
        t.setPadding(0, dp(6), 0, 0); c.addView(t);
    }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private void render() {
        content.removeAllViews();
        if (tab == 0) renderChat();
        else if (tab == 1) renderControl();
        else if (tab == 2) renderData();
        else if (tab == 3) renderModels();
        else renderTrain();
    }

    // ---------- 数据存取 ----------
    private File samplesFile() { return new File(getFilesDir(), "samples.jsonl"); }
    private File importedFile() { return new File(getFilesDir(), "imported.json"); }
    private void loadData() {
        try {
            if (samplesFile().exists()) {
                for (String line : readText(new FileInputStream(samplesFile())).split("\n")) {
                    line = line.trim(); if (!line.isEmpty()) samples.put(new JSONObject(line));
                }
            }
            if (importedFile().exists()) imported = new JSONArray(readText(new FileInputStream(importedFile())));
        } catch (Exception ignored) { }
        if (samples.length() == 0 && !prefs.getBoolean("seeded", false)) {
            addSample("你好", "你好，我是 JJ 的本地模型助手。", false);
            addSample("你是谁", "我是训练给 JJ 自己用的本地模型，数据只存在这台手机上。", false);
            addSample("你能干什么", "我能日常对话，也能按白名单指令操控手机、车机和电脑；支付、转账、删除这类操作我不执行。", false);
            prefs.edit().putBoolean("seeded", true).apply();
            saveSamples();
        }
    }
    private String readText(InputStream in) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String l; while ((l = r.readLine()) != null) sb.append(l).append('\n');
        }
        return sb.toString();
    }
    private void saveSamples() {
        try (FileOutputStream o = new FileOutputStream(samplesFile())) {
            for (int i = 0; i < samples.length(); i++)
                o.write((samples.getJSONObject(i).toString() + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) { toast("保存失败：" + e.getMessage()); }
    }
    private void saveImported() {
        try (FileOutputStream o = new FileOutputStream(importedFile())) {
            o.write(imported.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) { }
    }
    private boolean addSample(String q, String a, boolean save) {
        q = q.trim(); a = a.trim();
        if (q.isEmpty() || a.isEmpty()) return false;
        for (int i = 0; i < samples.length(); i++) {
            JSONObject s = samples.optJSONObject(i);
            if (s != null && q.equals(s.optString("q")) && a.equals(s.optString("a"))) return false;
        }
        try {
            JSONObject s = new JSONObject();
            s.put("q", q); s.put("a", a);
            s.put("ts", System.currentTimeMillis());
            samples.put(s);
        } catch (Exception ignored) { }
        if (save) saveSamples();
        return true;
    }
    private void log(String s) {
        try (FileOutputStream o = new FileOutputStream(new File(getFilesDir(), "exec.log"), true)) {
            String line = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA).format(new Date()) + " " + s + "\n";
            o.write(line.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) { }
    }
    private String readLog() {
        try {
            File f = new File(getFilesDir(), "exec.log");
            if (!f.exists()) return "暂无执行记录。";
            String t = readText(new FileInputStream(f));
            String[] lines = t.split("\n");
            StringBuilder sb = new StringBuilder();
            for (int i = Math.max(0, lines.length - 12); i < lines.length; i++) sb.append(lines[i]).append('\n');
            return sb.toString().trim();
        } catch (Exception e) { return "日志读取失败"; }
    }

    // ---------- 对话 ----------
    private void renderChat() {
        LinearLayout c = card("日常对话");
        note(c, "当前回答来源：本地样本库（你喂的数据）。本地大模型推理引擎尚未接通，接通后这里会切换为模型回答并标注来源，不会静默降级到云端。");
        for (String line : chatLines) {
            TextView t = tv(line, 15, false); t.setPadding(0, dp(8), 0, 0); c.addView(t);
        }
        chatInput = input("说点什么，或下指令如：打开高德", false);
        c.addView(chatInput);
        CheckBox cmp = new CheckBox(this);
        cmp.setText("对比模式（原版 vs 你的适配器）"); cmp.setChecked(compareMode);
        cmp.setOnCheckedChangeListener((v, on) -> compareMode = on);
        c.addView(cmp);
        c.addView(btn("发送", v -> sendChat()));
        c.addView(btn("语音输入（系统识别 / 可切豆包输入法语音键）", v -> startVoice(0)));
        note(c, "豆包没有给第三方应用的静默识别接口：想用豆包识别，就把输入法切到豆包输入法，点它键盘上的语音键说话，文字会进输入框。");
    }
    private void sendChat() {
        String text = chatInput.getText().toString().trim();
        if (text.isEmpty()) return;
        chatLines.add("你：" + text);
        Cmd cmd = parse(text, 0);
        if (cmd != null) {
            chatLines.add("助手：" + execute(cmd, 0));
        } else {
            String ans = sampleAnswer(text);
            if (compareMode) {
                chatLines.add("原版模型：推理引擎未接通，暂不能回答。");
                chatLines.add("你的适配器：" + (ans != null ? ans + "（来自本地样本库）" : "推理引擎未接通；样本库也没有这条，可到「数据」页补一条。"));
            } else {
                chatLines.add("助手：" + (ans != null ? ans : "这条我还没学会。本地推理引擎未接通，样本库里也没有——到「数据」页把问答喂给我，下次就能答。"));
            }
        }
        render();
    }
    private String sampleAnswer(String text) {
        String norm = text.replaceAll("[？?。！!，,\\s]", "");
        String best = null; int bestScore = 0;
        for (int i = 0; i < samples.length(); i++) {
            JSONObject s = samples.optJSONObject(i); if (s == null) continue;
            String q = s.optString("q").replaceAll("[？?。！!，,\\s]", "");
            int score = 0;
            if (norm.equals(q)) score = 100;
            else if (norm.contains(q) || q.contains(norm)) score = Math.min(norm.length(), q.length()) * 2;
            else {
                Set<Character> set = new HashSet<>();
                for (char ch : q.toCharArray()) set.add(ch);
                for (char ch : norm.toCharArray()) if (set.contains(ch)) score++;
            }
            if (score > bestScore) { bestScore = score; best = s.optString("a"); }
        }
        return bestScore >= 3 ? best : null;
    }
    private void startVoice(int target) {
        voiceTarget = target;
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "请说话");
        try { startActivityForResult(i, REQ_VOICE); }
        catch (Exception e) { toast("系统语音识别不可用，可切豆包输入法用语音键输入"); }
    }

    // ---------- 操控 ----------
    private static class Cmd {
        String type, say, pkg, key, dest; int repeat = 1;
    }
    private Cmd parse(String text, int target) {
        for (String d : DENY) if (text.contains(d)) {
            Cmd c = new Cmd(); c.type = "deny"; c.say = "这类操作（" + d + "）不执行。"; return c;
        }
        if (text.contains("导航到")) {
            Cmd c = new Cmd(); c.type = "nav";
            c.dest = text.substring(text.indexOf("导航到") + 3).trim();
            c.pkg = target == 1 ? "com.autonavi.amapauto" : "com.autonavi.minimap";
            c.say = "导航到" + c.dest; return c;
        }
        for (String[] a : APPS) {
            if (text.contains(a[0]) && (text.contains("打开") || text.contains("启动") || text.length() <= a[0].length() + 2)) {
                String pkg = target == 1 ? a[3] : a[2];
                if (pkg.isEmpty()) continue;
                Cmd c = new Cmd(); c.type = "launch"; c.pkg = pkg; c.say = "打开" + a[1]; return c;
            }
        }
        String[][] keys = {
                {"声音大一点", "KEYCODE_VOLUME_UP", "音量调大"}, {"音量加", "KEYCODE_VOLUME_UP", "音量调大"}, {"大声点", "KEYCODE_VOLUME_UP", "音量调大"},
                {"声音小一点", "KEYCODE_VOLUME_DOWN", "音量调小"}, {"音量减", "KEYCODE_VOLUME_DOWN", "音量调小"}, {"小声点", "KEYCODE_VOLUME_DOWN", "音量调小"},
                {"静音", "KEYCODE_VOLUME_MUTE", "静音"},
                {"下一首", "KEYCODE_MEDIA_NEXT", "下一首"}, {"切歌", "KEYCODE_MEDIA_NEXT", "下一首"},
                {"上一首", "KEYCODE_MEDIA_PREVIOUS", "上一首"},
                {"播放", "KEYCODE_MEDIA_PLAY_PAUSE", "播放/暂停"}, {"暂停", "KEYCODE_MEDIA_PLAY_PAUSE", "播放/暂停"},
                {"回主页", "KEYCODE_HOME", "回主页"}, {"桌面", "KEYCODE_HOME", "回主页"},
                {"返回", "KEYCODE_BACK", "返回"},
        };
        for (String[] k : keys) if (text.contains(k[0])) {
            Cmd c = new Cmd(); c.type = "key"; c.key = k[1]; c.say = k[2];
            c.repeat = k[1].contains("VOLUME_UP") || k[1].contains("VOLUME_DOWN") ? 3 : 1;
            return c;
        }
        return null;
    }
    private void renderControl() {
        LinearLayout c = card("操控入口（白名单指令）");
        note(c, "只执行白名单：打开应用、音量、媒体、主页/返回、导航（先回读确认）。支付、转账、删除、发消息一律拒绝。");
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        String[] targets = {"手机", "车机", "电脑"};
        for (int i = 0; i < 3; i++) {
            final int idx = i; Button b = new Button(this);
            b.setText((controlTarget == i ? "● " : "") + targets[i]);
            b.setOnClickListener(v -> { controlTarget = idx; render(); });
            row.addView(b, new LinearLayout.LayoutParams(0, dp(48), 1));
        }
        c.addView(row);
        if (controlTarget == 1) note(c, "车机通道：Tailscale 固定地址 " + prefs.getString("car_addr", "100.74.107.82:5555") + "（ADB 调试端口）。本应用先做连通性核实和指令预览，真实执行经 DSH 中继下发（通道接口已预留，未接通前不假装已执行）。");
        if (controlTarget == 2) note(c, "电脑通道：预留 Tailscale/远程执行接口。先填电脑的 Tailscale 地址做连通性核实，执行通道接通前不假装已执行。");
        controlInput = input("指令，如：打开高德 / 声音大一点 / 导航到山西医科大学", false);
        c.addView(controlInput);
        c.addView(btn("执行", v -> {
            String text = controlInput.getText().toString().trim();
            if (text.isEmpty()) return;
            Cmd cmd = parse(text, controlTarget);
            if (cmd == null) { toast("不在白名单内，未执行。可试：打开高德、声音大一点、下一首"); log("未知指令未执行：" + text); render(); return; }
            if ("nav".equals(cmd.type)) {
                new AlertDialog.Builder(this).setTitle("确认导航目的地")
                        .setMessage("导航到：" + cmd.dest + "\n确认无误再开始。")
                        .setPositiveButton("确认", (d, w) -> { toast(execute(cmd, controlTarget)); render(); })
                        .setNegativeButton("取消", null).show();
            } else { toast(execute(cmd, controlTarget)); render(); }
        }));
        c.addView(btn("语音输入", v -> startVoice(1)));
        if (controlTarget == 1) {
            EditText addr = input("车机地址 ip:端口", false);
            addr.setText(prefs.getString("car_addr", "100.74.107.82:5555"));
            c.addView(addr);
            c.addView(btn("保存并测试车机连通性", v -> {
                prefs.edit().putString("car_addr", addr.getText().toString().trim()).apply();
                testSocket(addr.getText().toString().trim(), "车机");
            }));
        }
        if (controlTarget == 2) {
            EditText addr = input("电脑 Tailscale 地址 ip:端口", false);
            addr.setText(prefs.getString("pc_addr", ""));
            c.addView(addr);
            c.addView(btn("保存并测试电脑连通性", v -> {
                prefs.edit().putString("pc_addr", addr.getText().toString().trim()).apply();
                testSocket(addr.getText().toString().trim(), "电脑");
            }));
        }
        LinearLayout logCard = card("执行记录（证据）");
        note(logCard, readLog());
        LinearLayout perm = card("权限状态（真实读取）");
        note(perm, "麦克风：" + (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ? "已授权" : "未授权（语音输入时申请）"));
        note(perm, "悬浮窗：" + (Settings.canDrawOverlays(this) ? "已授权" : "未授权（本版不强制，不替你开启）"));
        note(perm, "无障碍：本版不使用。手机操控走系统接口（启动应用/音量/媒体），系统级优先；返回键等系统路线做不到的会明确标注未接通。");
    }
    private void testSocket(String addr, String name) {
        new Thread(() -> {
            String result;
            try {
                String[] p = addr.split(":");
                try (Socket s = new Socket()) {
                    s.connect(new InetSocketAddress(p[0], Integer.parseInt(p[1])), 4000);
                    result = name + " " + addr + " 端口可达（TCP 连通）。";
                }
            } catch (Exception e) { result = name + " " + addr + " 不可达：" + e.getClass().getSimpleName(); }
            log(result);
            final String r = result;
            runOnUiThread(() -> { toast(r); render(); });
        }).start();
    }
    private String execute(Cmd cmd, int target) {
        if ("deny".equals(cmd.type)) { log("拒绝：" + cmd.say); return cmd.say; }
        if (target != 0) {
            String addr = target == 1 ? prefs.getString("car_addr", "100.74.107.82:5555") : prefs.getString("pc_addr", "未填写");
            String preview = adbPreview(cmd);
            log((target == 1 ? "车机" : "电脑") + "指令预览（未接通执行通道）：" + cmd.say + " → " + preview + " @ " + addr);
            testSocket(addr, target == 1 ? "车机" : "电脑");
            return "已解析：" + cmd.say + "。执行通道（DSH 中继）未接通，已记录指令并测试连通性，未假装执行。";
        }
        try {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            switch (cmd.type) {
                case "launch": case "nav": {
                    Intent i = getPackageManager().getLaunchIntentForPackage(cmd.pkg);
                    if (i == null) { log("手机未安装 " + cmd.pkg); return "手机上没装这个应用（" + cmd.pkg + "），未执行。"; }
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                    log("手机已启动 " + cmd.pkg + (cmd.dest != null ? " 目的地=" + cmd.dest + "（需在高德里确认）" : ""));
                    return cmd.say + "，已启动。" + (cmd.dest != null ? "目的地请在高德里确认后再开始导航。" : "");
                }
                case "key": {
                    if ("KEYCODE_VOLUME_UP".equals(cmd.key) || "KEYCODE_VOLUME_DOWN".equals(cmd.key) || "KEYCODE_VOLUME_MUTE".equals(cmd.key)) {
                        int dir = "KEYCODE_VOLUME_UP".equals(cmd.key) ? AudioManager.ADJUST_RAISE
                                : "KEYCODE_VOLUME_DOWN".equals(cmd.key) ? AudioManager.ADJUST_LOWER : AudioManager.ADJUST_TOGGLE_MUTE;
                        for (int i = 0; i < cmd.repeat; i++) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, 0);
                        int vol = am.getStreamVolume(AudioManager.STREAM_MUSIC);
                        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                        log("手机音量已调，当前 " + vol + "/" + max);
                        return cmd.say + "完成，当前音量 " + vol + "/" + max + "。";
                    }
                    if (cmd.key.startsWith("KEYCODE_MEDIA")) {
                        int code = "KEYCODE_MEDIA_NEXT".equals(cmd.key) ? KeyEvent.KEYCODE_MEDIA_NEXT
                                : "KEYCODE_MEDIA_PREVIOUS".equals(cmd.key) ? KeyEvent.KEYCODE_MEDIA_PREVIOUS : KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
                        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
                        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
                        log("手机媒体键已发送 " + cmd.key);
                        return cmd.say + "指令已发送。";
                    }
                    if ("KEYCODE_HOME".equals(cmd.key)) {
                        Intent home = new Intent(Intent.ACTION_MAIN);
                        home.addCategory(Intent.CATEGORY_HOME);
                        home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(home);
                        log("手机已回主页");
                        return "已回主页。";
                    }
                    log("手机返回键未接通（系统路线需特权服务）");
                    return "返回键在本应用内未接通（需要系统特权服务），未执行。";
                }
            }
        } catch (Exception e) {
            log("执行失败：" + e.getMessage());
            return "执行失败：" + e.getMessage();
        }
        return "未执行。";
    }
    private String adbPreview(Cmd cmd) {
        if ("launch".equals(cmd.type) || "nav".equals(cmd.type))
            return "adb shell monkey -p " + cmd.pkg + " -c android.intent.category.LAUNCHER 1";
        return "adb shell input keyevent " + cmd.key + (cmd.repeat > 1 ? " ×" + cmd.repeat : "");
    }

    // ---------- 数据 ----------
    private void renderData() {
        LinearLayout c = card("喂数据（只存这台手机）");
        note(c, "样本就是问答对：你问什么、希望它怎么答。喂得越多、越像你的习惯，训练后越听懂人话。当前 " + samples.length() + " 条。");
        note(c, "训练数据完整路径：\n" + samplesFile().getAbsolutePath() + "\n包内相对路径：datasets/train.jsonl");
        c.addView(btn("复制训练数据路径", v -> copyText(samplesFile().getAbsolutePath())));
        EditText q = input("问题 / 指令，如：车机声音太小怎么办", true);
        EditText a = input("希望的回答 / 动作，如：把车机音量调大一点", true);
        c.addView(q); c.addView(a);
        c.addView(btn("添加样本（自动去重）", v -> {
            if (addSample(q.getText().toString(), a.getText().toString(), true)) { toast("已添加"); render(); }
            else toast("为空或与已有样本重复，未添加");
        }));
        c.addView(btn("导入 JSONL", v -> pickFile(REQ_IMPORT_SAMPLES)));
        c.addView(btn("导出 JSONL", v -> createFile(REQ_EXPORT_SAMPLES, "jj-samples.jsonl")));
        c.addView(btn("格式检查", v -> {
            int bad = 0; Set<String> seen = new HashSet<>(); int dup = 0;
            for (int i = 0; i < samples.length(); i++) {
                JSONObject s = samples.optJSONObject(i);
                if (s == null || s.optString("q").isEmpty() || s.optString("a").isEmpty()) bad++;
                else if (!seen.add(s.optString("q") + "\n" + s.optString("a"))) dup++;
            }
            toast("共 " + samples.length() + " 条，格式错误 " + bad + "，重复 " + dup);
        }));
        LinearLayout list = card("样本列表");
        if (samples.length() == 0) note(list, "暂无样本。");
        for (int i = 0; i < samples.length(); i++) {
            JSONObject s = samples.optJSONObject(i); if (s == null) continue;
            final int idx = i;
            TextView t = tv((i + 1) + ". 问：" + s.optString("q") + "\n答：" + s.optString("a"), 14, false);
            t.setPadding(0, dp(8), 0, 0); list.addView(t);
            list.addView(btn("删除第 " + (i + 1) + " 条", v ->
                    new AlertDialog.Builder(this).setTitle("删除这条样本？")
                            .setMessage(s.optString("q"))
                            .setPositiveButton("删除", (d, w) -> { samples.remove(idx); saveSamples(); render(); })
                            .setNegativeButton("取消", null).show()));
        }
    }

    // ---------- 模型 ----------
    private void renderModels() {
        LinearLayout central = card("集中模型目录（方便修改/转移）");
        String tree = prefs.getString("central_tree", "");
        note(central, "集中目录完整路径：\n" + centralDisplayPath());
        note(central, "子目录：base/（基座） adapters/（适配器） tokenizers/（分词器） datasets/（训练数据） configs/（配置） exports/（导出包）");
        note(central, tree.isEmpty()
                ? "尚未授权集中目录。点下面按钮，在系统目录选择器里新建或选择 JJLocalModels 文件夹授权；这是安卓合规的 SAF 授权方式，安卓9车机同样可用。未授权前导入文件存在应用私有目录，路径照样完整显示。"
                : "已授权集中目录（SAF），子目录已尝试创建。导入时选「复制到集中目录」会放进对应子目录。");
        central.addView(btn("选择/更改集中目录", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(i, REQ_CENTRAL_TREE);
        }));
        central.addView(btn("复制集中目录路径", v -> copyText(centralDisplayPath())));
        central.addView(btn("一键集中整理（预览后确认）", v -> organizeCentral()));
        LinearLayout files = card("全部文件路径");
        note(files, "训练数据：" + samplesFile().getAbsolutePath() + "\n包内相对路径：datasets/train.jsonl");
        note(files, "模型注册表：" + importedFile().getAbsolutePath() + "\n包内相对路径：configs/imported.json");
        note(files, "执行日志：" + new File(getFilesDir(), "exec.log").getAbsolutePath());
        note(files, "导出包：由你导出时选择位置，包内含 manifest.json（相对路径/大小/SHA-256/格式/量化），转移车机/电脑按相对路径还原。");
        LinearLayout c = card("基座模型目录（1–3B 小模型档）");
        note(c, "B 是参数量（模型大小），Q4_K_M 是量化（压缩格式，体积小、手机能跑）。目录里的还没下载，显示为未下载、不可选，不会偷偷用云端顶替。下载大模型前会先让你确认流量和存储。");
        String selected = prefs.getString("selected_model", "");
        for (String[] m : CATALOG) {
            boolean has = isImported(m[0]);
            TextView t = tv(m[0] + "  ·  " + m[1] + "  ·  " + m[2] + "  ·  " + m[3] + "\n适用：" + m[4] + "  ·  许可：" + m[5] + "  ·  状态：" + (has ? "已导入" : "未下载"), 14, false);
            t.setPadding(0, dp(8), 0, 0);
            if (!has) t.setTextColor(Color.GRAY);
            c.addView(t);
        }
        LinearLayout imp = card("已导入的模型 / 适配器");
        note(imp, "适配器（LoRA）是训练出来的一小层文件，挂在基座模型上让它更像你；换适配器就等于换性格，原版随时能切回。当前选中：" + (selected.isEmpty() ? "无" : selected));
        if (imported.length() == 0) note(imp, "暂无导入。用下面按钮从手机文件导入 .gguf 模型或适配器文件。");
        for (int i = 0; i < imported.length(); i++) {
            JSONObject m = imported.optJSONObject(i); if (m == null) continue;
            final int idx = i; String name = m.optString("name");
            String fullPath = entryFullPath(m);
            boolean exists = entryExists(m);
            String rel = ("LoRA适配器".equals(m.optString("type")) ? "adapters/" : "base/") + name;
            TextView t = tv(name + "  ·  " + m.optString("type") + "  ·  " + m.optString("format", "未知格式")
                    + (m.optString("quant").isEmpty() ? "" : "/" + m.optString("quant"))
                    + "  ·  " + (m.optLong("size") / 1024 / 1024) + "MB"
                    + "\n完整路径：" + fullPath
                    + "\n所在目录：" + parentPath(fullPath)
                    + "\n包内相对路径：" + rel
                    + "\n修改时间：" + (m.optLong("mtime") > 0 ? new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(new Date(m.optLong("mtime"))) : "未知")
                    + "  ·  来源：" + m.optString("source", "导入")
                    + "  ·  集中目录：" + (m.optBoolean("in_central") ? "是" : "否")
                    + "  ·  状态：" + (name.equals(selected) ? "已选中" : "未选中")
                    + (exists ? "" : "\n⚠ 路径失效：文件不存在或无权读取，请重新定位"), 14, false);
            t.setPadding(0, dp(8), 0, 0);
            if (!exists) t.setTextColor(Color.rgb(190, 30, 30));
            imp.addView(t);
            imp.addView(btn("复制完整路径", v -> copyText(fullPath)));
            imp.addView(btn("复制所在目录", v -> copyText(parentPath(fullPath))));
            imp.addView(btn("打开所在文件夹", v -> openFolder(m)));
            imp.addView(btn("重新定位文件", v -> { relocateIndex = idx; pickFile(REQ_RELOCATE); }));
            imp.addView(btn("选中 " + name, v -> { prefs.edit().putString("selected_model", name).apply(); toast("已选中：" + name); render(); }));
            imp.addView(btn("删除 " + name, v ->
                    new AlertDialog.Builder(this).setTitle("删除 " + name + "？")
                            .setMessage("会删掉手机上的这个文件，不可恢复。")
                            .setPositiveButton("删除", (d, w) -> {
                                new File(getFilesDir(), m.optString("path")).delete();
                                imported.remove(idx); saveImported(); render();
                            })
                            .setNegativeButton("取消", null).show()));
        }
        imp.addView(btn("导入基座模型文件", v -> pickFile(REQ_IMPORT_MODEL)));
        imp.addView(btn("导入 LoRA 适配器文件", v -> pickFile(REQ_IMPORT_ADAPTER)));
        note(imp, "手机上已有的模型：只要在共享存储（下载/文档等能选到的位置）且是 GGUF/ONNX 等通用格式，就能用上面按钮直接导入，应用会自动识别格式、大小和量化。导入是复制一份进应用目录，会多占一份同样大小的空间，原文件不动。在其它应用私有目录里的模型选不到，需先在那个应用里导出或复制到共享存储。");
        note(imp, "本地推理引擎（llama.cpp）尚未随包接通：导入和切换已可用，真正离线对话在引擎接通后开启，届时会在「对话」页标注模型来源。");
    }
    private boolean isImported(String name) {
        for (int i = 0; i < imported.length(); i++) {
            JSONObject m = imported.optJSONObject(i);
            if (m != null && name.equals(m.optString("name"))) return true;
        }
        return false;
    }

    // ---------- 训练 ----------
    private void renderTrain() {
        LinearLayout c = card("训练配置（LoRA）");
        note(c, "LoRA 是只训练一小层适配器的方法：快、省资源、能回滚。手机不做全量训练——这里管数据和参数，导出训练包后在电脑/云电脑训练，适配器导回手机用。");
        note(c, "当前样本：" + samples.length() + " 条。建议先攒到 100 条以上再训，效果更稳。");
        note(c, "集中目录：" + centralDisplayPath() + "\n训练数据：" + samplesFile().getAbsolutePath() + "\n导出包相对路径：exports/jj-train-pack.zip（含 manifest.json）");
        EditText base = input("基座模型名", false);
        base.setText(prefs.getString("train_base", "Qwen2.5-1.5B-Instruct"));
        EditText rank = input("LoRA rank（适配器容量，默认16）", false);
        rank.setText(prefs.getString("train_rank", "16"));
        EditText lr = input("学习率（学得快慢，默认0.0002）", false);
        lr.setText(prefs.getString("train_lr", "0.0002"));
        EditText epochs = input("训练轮数 epochs（默认3）", false);
        epochs.setText(prefs.getString("train_epochs", "3"));
        EditText batch = input("批大小 batch（默认4）", false);
        batch.setText(prefs.getString("train_batch", "4"));
        c.addView(base); c.addView(rank); c.addView(lr); c.addView(epochs); c.addView(batch);
        c.addView(btn("保存配置", v -> {
            prefs.edit().putString("train_base", base.getText().toString().trim())
                    .putString("train_rank", rank.getText().toString().trim())
                    .putString("train_lr", lr.getText().toString().trim())
                    .putString("train_epochs", epochs.getText().toString().trim())
                    .putString("train_batch", batch.getText().toString().trim()).apply();
            toast("配置已保存");
        }));
        c.addView(btn("导出训练包（数据+配置+说明）", v -> createFile(REQ_EXPORT_PACK, "jj-train-pack.zip")));
        c.addView(btn("上传云电脑训练", v ->
                new AlertDialog.Builder(this).setTitle("上传训练前确认")
                        .setMessage("训练包包含你的全部样本（" + samples.length() + " 条）。云电脑训练通道尚未接通，现在不会上传任何数据。接通后每次上传都会先经你确认。")
                        .setPositiveButton("知道了", null).show()));
        note(c, "训练完成后把适配器文件传回手机，在「模型」页导入并选中，再到「对话」页开对比模式验收。");
    }
    private JSONObject trainConfig() throws Exception {
        JSONObject cfg = new JSONObject();
        cfg.put("base_model", prefs.getString("train_base", "Qwen2.5-1.5B-Instruct"));
        cfg.put("method", "LoRA");
        cfg.put("rank", prefs.getString("train_rank", "16"));
        cfg.put("learning_rate", prefs.getString("train_lr", "0.0002"));
        cfg.put("epochs", prefs.getString("train_epochs", "3"));
        cfg.put("batch_size", prefs.getString("train_batch", "4"));
        cfg.put("samples", samples.length());
        return cfg;
    }

    // ---------- 文件选择 ----------
    private void pickFile(int req) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
        startActivityForResult(i, req);
    }
    private void createFile(int req, String name) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
        i.putExtra(Intent.EXTRA_TITLE, name);
        startActivityForResult(i, req);
    }
    private String centralDisplayPath() {
        String tree = prefs.getString("central_tree", "");
        if (tree.isEmpty()) return CENTRAL_DEFAULT + "（默认建议，尚未授权）";
        try {
            String docId = DocumentsContract.getTreeDocumentId(Uri.parse(tree));
            if (docId != null && docId.startsWith("primary:"))
                return "/storage/emulated/0/" + docId.substring("primary:".length());
            return tree;
        } catch (Exception e) { return tree; }
    }
    private void createCentralSubdirs(Uri tree) {
        try {
            String rootId = DocumentsContract.getTreeDocumentId(tree);
            Uri rootDoc = DocumentsContract.buildDocumentUriUsingTree(tree, rootId);
            for (String sub : new String[]{"base", "adapters", "tokenizers", "datasets", "configs", "exports"}) {
                try { DocumentsContract.createDocument(getContentResolver(), rootDoc,
                        DocumentsContract.Document.MIME_TYPE_DIR, sub); } catch (Exception ignored) { }
            }
        } catch (Exception ignored) { }
    }
    private String entryFullPath(JSONObject m) {
        String uri = m.optString("uri");
        if (!uri.isEmpty()) return uri;
        String path = m.optString("path");
        if (path.startsWith("/")) return path;
        return new File(getFilesDir(), path).getAbsolutePath();
    }
    private String parentPath(String p) {
        int i = p.lastIndexOf('/');
        return i > 0 ? p.substring(0, i) : p;
    }
    private boolean entryExists(JSONObject m) {
        try {
            String uri = m.optString("uri");
            if (!uri.isEmpty()) {
                try (InputStream in = getContentResolver().openInputStream(Uri.parse(uri))) { return in != null; }
            }
            return new File(entryFullPath(m)).exists();
        } catch (Exception e) { return false; }
    }
    private void copyText(String s) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("path", s));
        toast("已复制：" + s);
    }
    private void openFolder(JSONObject m) {
        try {
            String uri = m.optString("uri");
            Intent i = new Intent(Intent.ACTION_VIEW);
            if (!uri.isEmpty()) {
                i.setDataAndType(Uri.parse(uri), DocumentsContract.Document.MIME_TYPE_DIR);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else {
                i.setDataAndType(Uri.fromFile(new File(parentPath(entryFullPath(m)))), "resource/folder");
            }
            startActivity(i);
        } catch (Exception e) {
            copyText(parentPath(entryFullPath(m)));
            toast("系统不支持直接打开此文件夹，已复制所在目录路径，可粘贴到文件管理器");
        }
    }
    private String displayName(Uri uri) {
        String name = uri.getLastPathSegment();
        if (name == null || name.isEmpty()) name = "model-" + System.currentTimeMillis();
        name = name.substring(name.lastIndexOf('/') + 1);
        try { name = java.net.URLDecoder.decode(name, "UTF-8"); } catch (Exception ignored) { }
        if (name.contains(":")) name = name.substring(name.lastIndexOf(':') + 1);
        return name;
    }
    private void probeUri(Uri uri, String name, long[] sizeOut, String[] fmtOut) {
        long size = 0; byte[] head = new byte[8]; int headLen = 0;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            byte[] buf = new byte[65536]; int n;
            while ((n = in.read(buf)) > 0) {
                if (headLen < 8) { int c = Math.min(8 - headLen, n); System.arraycopy(buf, 0, head, headLen, c); headLen += c; }
                size += n;
            }
        } catch (Exception ignored) { }
        sizeOut[0] = size; fmtOut[0] = detectFormat(name, head, headLen);
    }
    private void doImport(Uri uri, int req, String mode) {
        new Thread(() -> {
            try {
                String name = displayName(uri);
                String type = req == REQ_IMPORT_MODEL ? "基座模型" : "LoRA适配器";
                JSONObject m = new JSONObject();
                m.put("name", name); m.put("type", type);
                m.put("quant", detectQuant(name)); m.put("mtime", System.currentTimeMillis());
                if ("reference".equals(mode)) {
                    long[] size = new long[1]; String[] fmt = new String[1];
                    probeUri(uri, name, size, fmt);
                    try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
                    catch (Exception ignored) { }
                    m.put("uri", uri.toString()); m.put("path", "");
                    m.put("size", size[0]); m.put("format", fmt[0]);
                    m.put("source", "仅引用原路径"); m.put("in_central", false);
                } else {
                    File dir = new File(getFilesDir(), "models"); dir.mkdirs();
                    File dst = new File(dir, name);
                    long size = 0; byte[] head = new byte[8]; int headLen = 0;
                    try (InputStream in = getContentResolver().openInputStream(uri);
                         FileOutputStream o = new FileOutputStream(dst)) {
                        byte[] buf = new byte[65536]; int n;
                        while ((n = in.read(buf)) > 0) {
                            if (headLen < 8) { int c = Math.min(8 - headLen, n); System.arraycopy(buf, 0, head, headLen, c); headLen += c; }
                            o.write(buf, 0, n); size += n;
                        }
                    }
                    boolean inCentral = copyToCentral(dst, name, type);
                    m.put("path", dst.getAbsolutePath()); m.put("uri", "");
                    m.put("size", size); m.put("format", detectFormat(name, head, headLen));
                    m.put("source", "move".equals(mode) ? "移动到集中目录" : "复制到集中目录");
                    m.put("in_central", inCentral);
                    if ("move".equals(mode)) {
                        boolean deleted = false;
                        try { deleted = DocumentsContract.deleteDocument(getContentResolver(), uri); }
                        catch (Exception ignored) { }
                        log("移动导入 " + name + " 原文件删除=" + deleted);
                    }
                }
                imported.put(m); saveImported();
                String msg = "已导入 " + name + "（" + m.optString("format") + "，" + (m.optLong("size") / 1024 / 1024) + "MB）\n完整路径：" + entryFullPath(m);
                log(msg);
                runOnUiThread(() -> { toast(msg); render(); });
            } catch (Exception e) {
                runOnUiThread(() -> toast("导入失败：" + e.getMessage()));
            }
        }).start();
        toast("导入中，大文件请稍候…");
    }
    private boolean copyToCentral(File src, String name, String type) {
        String tree = prefs.getString("central_tree", "");
        if (tree.isEmpty()) return false;
        try {
            Uri treeUri = Uri.parse(tree);
            String rootId = DocumentsContract.getTreeDocumentId(treeUri);
            Uri rootDoc = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId);
            String sub = "LoRA适配器".equals(type) ? "adapters" : "base";
            Uri subDoc = null;
            try (android.database.Cursor cur = getContentResolver().query(
                    DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootId),
                    new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME},
                    null, null, null)) {
                while (cur != null && cur.moveToNext()) {
                    if (sub.equals(cur.getString(1)))
                        subDoc = DocumentsContract.buildDocumentUriUsingTree(treeUri, cur.getString(0));
                }
            }
            if (subDoc == null) subDoc = DocumentsContract.createDocument(getContentResolver(), rootDoc,
                    DocumentsContract.Document.MIME_TYPE_DIR, sub);
            Uri dst = DocumentsContract.createDocument(getContentResolver(), subDoc, "application/octet-stream", name);
            if (dst == null) return false;
            try (InputStream in = new FileInputStream(src);
                 OutputStream o = getContentResolver().openOutputStream(dst)) {
                byte[] buf = new byte[65536]; int n;
                while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            }
            return true;
        } catch (Exception e) { log("复制到集中目录失败：" + e.getMessage()); return false; }
    }
    private void organizeCentral() {
        if (prefs.getString("central_tree", "").isEmpty()) {
            toast("先选择/授权集中目录，再一键集中整理");
            return;
        }
        StringBuilder preview = new StringBuilder();
        long total = 0; int count = 0;
        for (int i = 0; i < imported.length(); i++) {
            JSONObject m = imported.optJSONObject(i);
            if (m == null || m.optBoolean("in_central")) continue;
            preview.append(m.optString("name")).append("  ").append(m.optLong("size") / 1024 / 1024).append("MB\n  ")
                    .append(entryFullPath(m)).append("\n  → ").append(centralDisplayPath())
                    .append("LoRA适配器".equals(m.optString("type")) ? "/adapters/" : "/base/")
                    .append(m.optString("name")).append('\n');
            total += m.optLong("size"); count++;
        }
        if (count == 0) { toast("没有散落在集中目录外的已导入文件"); return; }
        final String text = preview.toString();
        new AlertDialog.Builder(this).setTitle("一键集中整理预览（复制，不删源）")
                .setMessage(text + "\n共 " + count + " 个，合计 " + (total / 1024 / 1024) + "MB。冲突时系统自动重命名，不覆盖。")
                .setPositiveButton("确认复制", (d, w) -> new Thread(() -> {
                    int ok = 0;
                    for (int i = 0; i < imported.length(); i++) {
                        JSONObject m = imported.optJSONObject(i);
                        if (m == null || m.optBoolean("in_central")) continue;
                        File f = new File(entryFullPath(m));
                        if (f.exists() && copyToCentral(f, m.optString("name"), m.optString("type"))) {
                            try { m.put("in_central", true); } catch (Exception ignored) { }
                            ok++; log("集中整理：" + entryFullPath(m) + " → " + centralDisplayPath());
                        }
                    }
                    saveImported();
                    final int done = ok;
                    runOnUiThread(() -> { toast("集中整理完成 " + done + " 个，源文件未删"); render(); });
                }).start())
                .setNegativeButton("取消", null).show();
    }
    private String sha256(File f) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            try (InputStream in = new FileInputStream(f)) {
                byte[] buf = new byte[65536]; int n;
                while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            }
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format(Locale.ROOT, "%02x", b));
            return sb.toString();
        } catch (Exception e) { return ""; }
    }
    private String detectFormat(String name, byte[] head, int len) {
        String h = new String(head, 0, Math.min(len, 4), StandardCharsets.US_ASCII);
        if ("GGUF".equals(h)) return "GGUF";
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".gguf")) return "GGUF";
        if (lower.endsWith(".onnx")) return "ONNX";
        if (lower.endsWith(".safetensors")) return "Safetensors";
        if (lower.endsWith(".tflite")) return "TFLite";
        if (lower.endsWith(".bin")) return "BIN";
        if (lower.endsWith(".pt") || lower.endsWith(".pth")) return "PyTorch";
        return "未知格式";
    }
    private String detectQuant(String name) {
        String up = name.toUpperCase(Locale.ROOT);
        String[] quants = {"Q4_K_M", "Q4_K_S", "Q5_K_M", "Q5_K_S", "Q6_K", "Q8_0", "Q4_0", "Q4_1", "Q5_0", "Q5_1", "Q2_K", "Q3_K_M", "F16", "BF16", "F32", "INT8", "INT4"};
        for (String q : quants) if (up.contains(q)) return q;
        return "";
    }
    @Override protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (result != RESULT_OK || data == null) return;
        try {
            if (req == REQ_VOICE) {
                List<String> r = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (r != null && !r.isEmpty()) {
                    if (voiceTarget == 0 && chatInput != null) chatInput.setText(r.get(0));
                    if (voiceTarget == 1 && controlInput != null) controlInput.setText(r.get(0));
                    toast("识别：" + r.get(0));
                }
                return;
            }
            Uri uri = data.getData(); if (uri == null) return;
            if (req == REQ_IMPORT_SAMPLES) {
                String text = readText(getContentResolver().openInputStream(uri));
                int added = 0, bad = 0;
                for (String line : text.split("\n")) {
                    line = line.trim(); if (line.isEmpty()) continue;
                    try {
                        JSONObject o = new JSONObject(line);
                        String q = o.optString("q", o.optString("instruction", o.optString("question")));
                        String a = o.optString("a", o.optString("output", o.optString("answer")));
                        if (addSample(q, a, false)) added++; else bad++;
                    } catch (Exception e) { bad++; }
                }
                saveSamples();
                toast("导入完成：新增 " + added + " 条，跳过/错误 " + bad + " 条");
                render();
            } else if (req == REQ_EXPORT_SAMPLES) {
                try (OutputStream o = getContentResolver().openOutputStream(uri)) {
                    for (int i = 0; i < samples.length(); i++)
                        o.write((samples.getJSONObject(i).toString() + "\n").getBytes(StandardCharsets.UTF_8));
                }
                toast("已导出 " + samples.length() + " 条样本");
            } else if (req == REQ_EXPORT_PACK) {
                try (ZipOutputStream z = new ZipOutputStream(getContentResolver().openOutputStream(uri))) {
                    z.putNextEntry(new ZipEntry("train.jsonl"));
                    for (int i = 0; i < samples.length(); i++) {
                        JSONObject s = samples.getJSONObject(i);
                        JSONObject line = new JSONObject();
                        line.put("instruction", s.optString("q"));
                        line.put("output", s.optString("a"));
                        z.write((line.toString() + "\n").getBytes(StandardCharsets.UTF_8));
                    }
                    z.closeEntry();
                    z.putNextEntry(new ZipEntry("config.json"));
                    z.write(trainConfig().toString(2).getBytes(StandardCharsets.UTF_8));
                    z.closeEntry();
                    z.putNextEntry(new ZipEntry("manifest.json"));
                    JSONObject manifest = new JSONObject();
                    manifest.put("central_dir", centralDisplayPath());
                    JSONArray files = new JSONArray();
                    JSONObject ds = new JSONObject();
                    ds.put("relative_path", "datasets/train.jsonl");
                    ds.put("absolute_path", samplesFile().getAbsolutePath());
                    ds.put("samples", samples.length());
                    files.put(ds);
                    for (int i = 0; i < imported.length(); i++) {
                        JSONObject m = imported.optJSONObject(i); if (m == null) continue;
                        JSONObject f = new JSONObject();
                        f.put("relative_path", ("LoRA适配器".equals(m.optString("type")) ? "adapters/" : "base/") + m.optString("name"));
                        f.put("absolute_path", entryFullPath(m));
                        f.put("name", m.optString("name"));
                        f.put("size", m.optLong("size"));
                        f.put("format", m.optString("format"));
                        f.put("quant", m.optString("quant"));
                        File local = new File(entryFullPath(m));
                        f.put("sha256", local.exists() ? sha256(local) : "");
                        files.put(f);
                    }
                    manifest.put("files", files);
                    z.write(manifest.toString(2).getBytes(StandardCharsets.UTF_8));
                    z.closeEntry();
                    z.putNextEntry(new ZipEntry("README.txt"));
                    z.write(("JJ 本地模型训练包\n1. 在电脑/云电脑用 LoRA 训练工具读取 train.jsonl 与 config.json。\n2. 训练产出适配器文件后传回手机。\n3. 在应用「模型」页导入适配器并选中，到「对话」页对比验收。\n").getBytes(StandardCharsets.UTF_8));
                    z.closeEntry();
                }
                toast("训练包已导出（" + samples.length() + " 条样本）");
            } else if (req == REQ_CENTRAL_TREE) {
                try {
                    getContentResolver().takePersistableUriPermission(uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                } catch (Exception ignored) { }
                prefs.edit().putString("central_tree", uri.toString()).apply();
                createCentralSubdirs(uri);
                toast("集中目录已授权：" + centralDisplayPath());
                render();
            } else if (req == REQ_RELOCATE) {
                if (relocateIndex >= 0 && relocateIndex < imported.length()) {
                    JSONObject m = imported.getJSONObject(relocateIndex);
                    String name = displayName(uri);
                    long[] size = new long[1]; String[] fmt = new String[1];
                    probeUri(uri, name, size, fmt);
                    m.put("name", name); m.put("uri", uri.toString()); m.put("path", "");
                    m.put("size", size[0]); m.put("format", fmt[0]); m.put("quant", detectQuant(name));
                    m.put("source", "重新定位（仅引用）"); m.put("mtime", System.currentTimeMillis());
                    saveImported();
                    toast("已重新定位：" + name);
                }
                relocateIndex = -1; render();
            } else if (req == REQ_IMPORT_MODEL || req == REQ_IMPORT_ADAPTER) {
                final int importReq = req;
                String name = displayName(uri);
                new AlertDialog.Builder(this).setTitle("导入方式：" + name)
                        .setMessage("原路径：" + uri + "\n\n仅引用：不复制，省空间，原文件删了就失效。\n复制到集中目录：多占一份空间，原文件不动（默认推荐）。\n移动到集中目录：复制后删除原文件，必须你确认。")
                        .setPositiveButton("复制到集中目录", (d, w) -> doImport(uri, importReq, "copy"))
                        .setNeutralButton("仅引用原路径", (d, w) -> doImport(uri, importReq, "reference"))
                        .setNegativeButton("移动（删原文件）", (d, w) ->
                                new AlertDialog.Builder(this).setTitle("确认移动？")
                                        .setMessage("复制完成后将删除原文件：" + name + "\n此操作不可恢复。")
                                        .setPositiveButton("确认移动", (d2, w2) -> doImport(uri, importReq, "move"))
                                        .setNegativeButton("取消", null).show())
                        .show();
            }
        } catch (Exception e) { toast("操作失败：" + e.getMessage()); }
    }
}
