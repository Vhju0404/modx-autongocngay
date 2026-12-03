package nrojvm.host;

import java.io.File;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import nrojvm.bridge.Client;
import nrojvm.bridge.ImageCache;
import nrojvm.bridge.Mem;
import nrojvm.bridge.Trim;

public final class NgocEngine {
    public final File dataDir;
    public final File sharedDir;
    public final URL[] gameUrls;
    public final String midletClass;
    public final int screenW;
    public final int screenH;
    public final List<NgocSlot> slots = new CopyOnWriteArrayList<>();
    public final Map<String, String> global = Collections.synchronizedMap(new LinkedHashMap<>());
    private final LinkedBlockingQueue<NgocSlot> launchQueue = new LinkedBlockingQueue<>();
    private volatile long lastLaunchAt = 0L;
    public volatile boolean batchOn = false;
    public volatile String currentDay = "";
    public volatile String batchText = "";
    public final Map<String, Long> skipUntil = new ConcurrentHashMap<>();
    public final Map<String, String> skipWhy = new ConcurrentHashMap<>();
    public final Map<String, Long> errSince = new ConcurrentHashMap<>();
    public final Map<String, Long> launchedAt = new ConcurrentHashMap<>();
    public final Set<String> held = ConcurrentHashMap.newKeySet();
    public final NgocCaptcha captcha;

    public NgocEngine(File dataDir, URL[] gameUrls, String midletClass, int screenW, int screenH) {
        this(dataDir, gameUrls, midletClass, screenW, screenH, 20315);
    }

    public NgocEngine(File dataDir, URL[] gameUrls, String midletClass, int screenW, int screenH, int goPort) {
        this.dataDir = dataDir;
        this.sharedDir = new File(dataDir, "shared");
        this.gameUrls = gameUrls;
        this.midletClass = midletClass;
        this.screenW = screenW;
        this.screenH = screenH;
        this.captcha = new NgocCaptcha(goPort);
        this.dataDir.mkdirs();
        this.sharedDir.mkdirs();
        loadGlobal();
        this.currentDay = NgocConfig.todayKey(this.global);
        loadSlots();
        startLoop();
    }

    private File globalFile() { return new File(this.dataDir, "quanly-chung.txt"); }

    public synchronized void loadGlobal() {
        String[][] base = {
            {"gap", "4"}, {"shared", "1"}, {"relaunch", "1"}, {"relaunchSec", "10"},
            {"fps", "0"}, {"fpslevel", "0"}, {"gfx", "0"}
        };
        for (String[] kv : base) this.global.put(kv[0], kv[1]);
        for (Map.Entry<String, String> e : NgocConfig.DEF.entrySet()) {
            this.global.putIfAbsent(e.getKey(), e.getValue());
        }
        File f = globalFile();
        if (f.isFile()) {
            try {
                for (String line : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
                    int idx = line.indexOf('=');
                    if (idx <= 0 || line.startsWith("#")) continue;
                    this.global.put(line.substring(0, idx).trim(), line.substring(idx + 1).trim());
                }
            } catch (Exception ignored) {}
        } else {
            saveGlobal();
        }
        this.batchOn = "1".equals(this.global.getOrDefault("ngoc.auto", "0"));
    }

    public synchronized void saveGlobal() {
        StringBuilder sb = new StringBuilder("# Cai dat chung Auto Ngoc Hang Ngay\n");
        for (Map.Entry<String, String> e : this.global.entrySet()) {
            sb.append(e.getKey()).append('=').append(e.getValue()).append('\n');
        }
        try {
            Files.write(globalFile().toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }

    public synchronized void loadSlots() {
        this.slots.clear();
        String today = NgocConfig.todayKey(this.global);
        for (AccConf c : AccConf.loadAll(this.dataDir)) {
            NgocSlot s = new NgocSlot(c);
            s.ensureDay(today);
            this.slots.add(s);
            if (!this.batchOn && c.autostart && !s.dayDone) startSlot(s, false);
        }
    }

    public int gi(String key) { return NgocConfig.ai(this.global, null, key); }
    public int ai(NgocSlot s, String key) { return NgocConfig.ai(this.global, s != null ? s.conf : null, key); }
    public boolean ab(NgocSlot s, String key) { return NgocConfig.ab(this.global, s != null ? s.conf : null, key); }
    public String today() { return NgocConfig.todayKey(this.global); }

    public NgocSlot findSlot(String id) {
        if (id == null || id.isEmpty()) return null;
        for (NgocSlot s : this.slots) if (id.equals(s.conf.id)) return s;
        return null;
    }

    public NgocSlot findByUser(String user) {
        if (user == null || user.trim().isEmpty()) return null;
        String u = user.trim();
        for (NgocSlot s : this.slots) if (u.equalsIgnoreCase(s.conf.user)) return s;
        return null;
    }

    public synchronized void setCfg(NgocSlot s, String key, String val) {
        if (s == null) return;
        if (val == null) val = "";
        if (!val.equals(s.conf.cfg.get(key))) {
            s.conf.cfg.put(key, val);
            s.conf.save();
        }
        NgocAccount a = s.acc;
        if (a != null) a.props.put("nro." + key, val);
    }

    public void cmd(NgocSlot s, String... args) {
        NgocAccount a = s != null ? s.acc : null;
        Client c = a != null ? a.client : null;
        if (c != null) try { c.call("cmd", args); } catch (Throwable ignored) {}
    }

    public void logSlot(NgocSlot s, String msg) {
        if (s == null) return;
        NgocAccount a = s.acc;
        if (a != null) a.log(msg);
        else {
            String ts = new SimpleDateFormat("HH:mm:ss.SSS").format(new Date());
            AccLog.of(s.conf.dir).add(ts + " [" + s.conf.id + "] " + msg);
        }
    }

    public void clearSkip(NgocSlot s) {
        if (s == null) return;
        String id = s.conf.id;
        this.held.remove(id);
        this.skipUntil.remove(id);
        this.skipWhy.remove(id);
        this.errSince.remove(id);
    }

    public void startSlot(NgocSlot s, boolean nowMode) {
        if (s == null) return;
        s.ensureDay(today());
        clearSkip(s);
        if (nowMode) startNow(s);
        else queueStart(s);
    }

    public void queueStart(NgocSlot s) {
        if (s == null || s.running() || s.queued) return;
        s.wantRunning = true;
        s.queued = true;
        s.phase = "Chờ mở...";
        if (!s.conf.autostart) { s.conf.autostart = true; s.conf.save(); }
        this.launchQueue.offer(s);
    }

    public void startNow(NgocSlot s) {
        if (s == null || s.running()) return;
        s.queued = false;
        s.wantRunning = true;
        s.resetSession();
        AccConf c = s.conf;
        c.autostart = true;
        c.save();
        NgocAccount a = new NgocAccount(c.id, c.dir, this.sharedDir, this.screenW, this.screenH);
        a.props.put("MIDlet-Name", "game");
        a.props.put("MIDlet-Version", "1.0");
        a.props.put("Nro-Title", "ModX-HTeam AutoNgocNgay");
        if ("1".equals(this.global.getOrDefault("shared", "1"))) {
            a.props.put("nrojvm.sharedStores", "vjNR*,vjx*,vjRes*,vj1*,vjImage*");
        }
        a.proxy = "0".equals(c.cfg.get("proxy.on")) ? "" : (c.proxy != null ? c.proxy.trim() : "");
        s.activeMapId = s.resolveTargetMap(this.global);
        s.lastTargetMap = s.activeMapId;
        pushProps(s, a);
        applyFpsAndGfx(a);
        a.sleeping = true;
        a.visible = false;
        s.st = Collections.emptyMap();
        s.acc = a;
        s.phase = "Đang mở...";
        try {
            a.start(this.gameUrls, this.midletClass);
            s.phase = "Đang vào game";
        } catch (Exception e) {
            s.phase = "Lỗi mở: " + e.getMessage();
            a.exited(e.getMessage());
        }
    }

    public void pushProps(NgocSlot s, NgocAccount a) {
        if (a == null || s == null) return;
        AccConf c = s.conf;
        a.props.put("nro.login.user", c.user != null ? c.user : "");
        a.props.put("nro.login.pass", c.pass != null ? c.pass : "");
        a.props.put("nro.login.server", String.valueOf(c.server));
        a.props.put("nro.notice.close", "1");
        a.props.put("nro.cap.on", "0".equals(this.global.getOrDefault("cap.on", "1").trim()) ? "0" : "1");
        int tMap = s.activeMapId >= 0 ? s.activeMapId : s.resolveTargetMap(this.global);
        boolean activeFarm = !s.dayDone;
        Map<String, String> gcfg = NgocConfig.buildGameCfg(this.global, c, tMap, activeFarm);
        for (Map.Entry<String, String> e : gcfg.entrySet()) {
            a.props.put("nro." + e.getKey(), e.getValue());
        }
    }

    public void applyFpsAndGfx(NgocAccount a) {
        if (a == null) return;
        boolean opt = "1".equals(this.global.getOrDefault("ngoc.opt", "0"));
        boolean fpsOn = "1".equals(this.global.getOrDefault("fps", "0"));
        int lvl = Math.max(0, Math.min(3, gi("fpslevel")));
        int paintEvery = fpsOn ? new int[]{2, 3, 4, 6}[lvl] : 1;
        if (opt && paintEvery < 4) paintEvery = 4;
        String tickMs = (fpsOn && lvl >= 2) ? (lvl == 2 ? "40" : "50") : "33";
        int gfx = Math.max(0, Math.min(2, gi("gfx")));
        a.props.put("Nro-PaintEvery", String.valueOf(paintEvery));
        a.props.put("Nro-TickMs", tickMs);
        a.props.put("nro.gfx", String.valueOf(gfx));
    }

    public void stop(NgocSlot s, boolean clearAutostart) {
        if (s == null) return;
        s.wantRunning = false;
        s.queued = false;
        s.stopAfterAt = 0L;
        this.launchQueue.remove(s);
        if (clearAutostart) {
            s.restartAt = 0L;
            if (s.conf.autostart) { s.conf.autostart = false; s.conf.save(); }
        }
        NgocAccount a = s.acc;
        s.acc = null;
        s.st = Collections.emptyMap();
        if (a == null) { s.phase = s.dayDone ? "DONE hôm nay" : "Chưa chạy"; return; }
        s.phase = s.dayDone ? "DONE hôm nay" : "Đã tắt";
        a.stop();
    }

    public void shutdown() {
        this.batchOn = false;
        this.captcha.shutdown();
        for (NgocSlot s : this.slots) {
            try { stop(s, false); } catch (Throwable ignored) {}
        }
    }

    private void startLoop() {
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    tickOnce(System.currentTimeMillis());
                    Thread.sleep(300L);
                } catch (Throwable ignored) {}
            }
        }, "ngoc-engine-loop");
        t.setDaemon(true);
        t.start();
    }

    private void tickOnce(long now) {
        String today = today();
        if (!today.equals(this.currentDay)) {
            this.currentDay = today;
            this.skipUntil.clear();
            this.skipWhy.clear();
            this.errSince.clear();
            this.held.clear();
            for (NgocSlot s : this.slots) {
                s.ensureDay(today);
                if (s.acc != null) pushProps(s, s.acc);
            }
        }
        long gapMs = Math.max(1, gi("gap")) * 1000L;
        if (!this.launchQueue.isEmpty() && now - this.lastLaunchAt >= gapMs) {
            while (!this.launchQueue.isEmpty()) {
                NgocSlot next = this.launchQueue.poll();
                if (next != null && next.queued && !next.running()) {
                    this.lastLaunchAt = now;
                    startNow(next);
                    break;
                }
            }
        }
        int visibleCnt = 0;
        for (NgocSlot s : this.slots) {
            pollSlot(s, now, today);
            if (s.acc != null && s.acc.visible()) visibleCnt++;
        }
        Mem.allIdle = (visibleCnt == 0);
        NgocBatch.tick(this, now, today);
        this.captcha.tick(this, now);
    }

    private void pollSlot(NgocSlot s, long now, String today) {
        NgocAccount a = s.acc;
        if (a == null) {
            if (s.wantRunning && !s.queued && s.restartAt > 0L && now >= s.restartAt) {
                s.restartAt = 0L;
                queueStart(s);
            }
            return;
        }
        a.dropFrame();
        if (a.exitReason != null) {
            s.acc = null;
            s.st = Collections.emptyMap();
            s.phase = "Đã thoát: " + a.exitReason;
            if (s.wantRunning && !s.dayDone && "1".equals(this.global.getOrDefault("relaunch", "1"))) {
                s.restartAt = now + Math.max(3, gi("relaunchSec")) * 1000L;
            }
            return;
        }
        if (s.dayDone && s.stopAfterAt > 0L && now >= s.stopAfterAt) {
            if (this.batchOn || ai(s, "ngoc.finishMode") == 0) {
                logSlot(s, "Đã DONE hôm nay (" + s.doneWhy + ") -> tắt acc gọn nhường luồng");
                stop(s, false);
                return;
            }
            s.stopAfterAt = 0L;
        }
        Client c = a.client;
        if (c == null) return;
        try {
            String raw = c.call("status", null);
            if (raw == null || raw.isEmpty()) return;
            Map<String, String> map = new LinkedHashMap<>();
            for (String line : raw.split("\n")) {
                int idx = line.indexOf('=');
                if (idx > 0) map.put(line.substring(0, idx).trim(), line.substring(idx + 1).trim());
            }
            s.st = map;
            NgocTracker.processInGameStatus(this, s, a, map, now, today);
        } catch (Throwable ignored) {}
    }

    public void trimRam() {
        ImageCache.purge();
        Mem.gcNow();
        if (Trim.now()) Mem.trims++;
    }
}
