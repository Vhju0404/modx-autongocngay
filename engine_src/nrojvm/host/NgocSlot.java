package nrojvm.host;

import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class NgocSlot {
    public final AccConf conf;
    public volatile NgocAccount acc;
    public volatile Map<String, String> st = Collections.emptyMap();
    public volatile String phase = "Chưa chạy";
    public volatile boolean queued = false;
    public volatile boolean wantRunning = false;
    public volatile long restartAt = 0L;

    // Dữ liệu bền vững theo ngày (lưu vào quanly.txt)
    public volatile String dayKey = "";
    public volatile long gained = 0L;
    public volatile long gemToday = 0L;
    public volatile long rubyToday = 0L;
    public volatile long goldToday = 0L;
    public volatile boolean dayDone = false;
    public volatile String doneWhy = "";
    public volatile long doneAt = 0L;

    // Số dư & thông số cached (giữ nguyên khi acc OFFLINE để bảng Thống Kê luôn đầy đủ!)
    public volatile long cachedGem = 0L;
    public volatile long cachedRuby = 0L;
    public volatile long cachedGold = 0L;
    public volatile long cachedPower = 0L;
    public volatile long cachedSdGoc = 0L;
    public volatile int cachedGender = -1;
    public volatile int lastTargetMap = -1;

    // Biến theo dõi phiên farm (session runtime)
    public volatile boolean baselineReady = false;
    public volatile long lastGem = 0L;
    public volatile long lastRuby = 0L;
    public volatile long lastGold = 0L;
    public volatile long farmStartedAt = 0L;
    public volatile long lastGainAt = 0L;
    public volatile long mapAssignAt = 0L;
    public volatile int mapFallbackIdx = 0;
    public volatile int activeMapId = -1;
    public volatile int deathStreak = 0;
    public volatile boolean wasDead = false;
    public volatile long stopAfterAt = 0L;
    public volatile long lastStatSaveAt = 0L;

    public NgocSlot(AccConf conf) {
        this.conf = conf;
        loadPersisted();
    }

    public void loadPersisted() {
        this.dayKey = conf.cfg("ngoc.day", "");
        this.gained = parseLong(conf.cfg("ngoc.gained", "0"));
        this.gemToday = parseLong(conf.cfg("ngoc.gemToday", "0"));
        this.rubyToday = parseLong(conf.cfg("ngoc.rubyToday", "0"));
        this.goldToday = parseLong(conf.cfg("ngoc.goldToday", "0"));
        this.dayDone = "1".equals(conf.cfg("ngoc.done", "0"));
        this.doneWhy = conf.cfg("ngoc.doneWhy", "");
        this.doneAt = parseLong(conf.cfg("ngoc.doneAt", "0"));
        this.cachedGem = parseLong(conf.cfg("ngoc.stat.gem", "0"));
        this.cachedRuby = parseLong(conf.cfg("ngoc.stat.ruby", "0"));
        this.cachedGold = parseLong(conf.cfg("ngoc.stat.gold", "0"));
        this.cachedPower = parseLong(conf.cfg("ngoc.stat.power", "0"));
        this.cachedSdGoc = parseLong(conf.cfg("ngoc.stat.sdgoc", "0"));
        this.cachedGender = (int) parseLongDef(conf.cfg("ngoc.stat.gender", "-1"), -1L);
        this.lastTargetMap = (int) parseLongDef(conf.cfg("ngoc.stat.map", "-1"), -1L);
    }

    public synchronized void savePersisted() {
        conf.cfg.put("ngoc.day", this.dayKey != null ? this.dayKey : "");
        conf.cfg.put("ngoc.gained", String.valueOf(this.gained));
        conf.cfg.put("ngoc.gemToday", String.valueOf(this.gemToday));
        conf.cfg.put("ngoc.rubyToday", String.valueOf(this.rubyToday));
        conf.cfg.put("ngoc.goldToday", String.valueOf(this.goldToday));
        conf.cfg.put("ngoc.done", this.dayDone ? "1" : "0");
        conf.cfg.put("ngoc.doneWhy", this.doneWhy != null ? this.doneWhy : "");
        conf.cfg.put("ngoc.doneAt", String.valueOf(this.doneAt));
        conf.cfg.put("ngoc.stat.gem", String.valueOf(this.cachedGem));
        conf.cfg.put("ngoc.stat.ruby", String.valueOf(this.cachedRuby));
        conf.cfg.put("ngoc.stat.gold", String.valueOf(this.cachedGold));
        conf.cfg.put("ngoc.stat.power", String.valueOf(this.cachedPower));
        conf.cfg.put("ngoc.stat.sdgoc", String.valueOf(this.cachedSdGoc));
        conf.cfg.put("ngoc.stat.gender", String.valueOf(this.cachedGender));
        conf.cfg.put("ngoc.stat.map", String.valueOf(this.lastTargetMap));
        conf.save();
    }

    public synchronized void resetDaily(String today) {
        this.dayKey = today;
        this.gained = 0L;
        this.gemToday = 0L;
        this.rubyToday = 0L;
        this.goldToday = 0L;
        this.dayDone = false;
        this.doneWhy = "";
        this.doneAt = 0L;
        this.stopAfterAt = 0L;
        this.deathStreak = 0;
        this.mapFallbackIdx = 0;
        this.farmStartedAt = 0L;
        this.lastGainAt = 0L;
        savePersisted();
    }

    public synchronized void ensureDay(String today) {
        if (!today.equals(this.dayKey)) {
            resetDaily(today);
        }
    }

    public void resetSession() {
        this.baselineReady = false;
        this.farmStartedAt = 0L;
        this.lastGainAt = 0L;
        this.mapAssignAt = 0L;
        this.mapFallbackIdx = 0;
        this.activeMapId = -1;
        this.deathStreak = 0;
        this.wasDead = false;
        this.stopAfterAt = 0L;
    }

    public boolean running() {
        NgocAccount a = this.acc;
        return a != null && a.exitReason == null;
    }

    public String s(String key) {
        String v = this.st.get(key);
        return v != null ? v : "";
    }

    public long n(String key) {
        return parseLong(s(key));
    }

    public boolean inGame() {
        String code = s("st");
        return running() && ("in".equals(code) || "dead".equals(code) || "fly".equals(code));
    }

    public String charName() {
        String n = s("name");
        if (!n.isEmpty()) return n;
        return (conf.charName != null && !conf.charName.isEmpty()) ? conf.charName : "-";
    }

    public int currentGender() {
        String gs = s("gender");
        if (!gs.isEmpty()) {
            try { return Integer.parseInt(gs.trim()); } catch (Exception ignored) {}
        }
        return this.cachedGender;
    }

    public long currentPower() {
        long p = n("power");
        return p > 0L ? p : this.cachedPower;
    }

    public long currentSdGoc() {
        long sd = n("sdgoc");
        return sd > 0L ? sd : this.cachedSdGoc;
    }

    public long displayGem() { return inGame() && this.baselineReady ? this.lastGem : this.cachedGem; }
    public long displayRuby() { return inGame() && this.baselineReady ? this.lastRuby : this.cachedRuby; }
    public long displayGold() { return inGame() && this.baselineReady ? this.lastGold : this.cachedGold; }

    public int resolveTargetMap(Map<String, String> global) {
        String mode = NgocConfig.av(global, conf, "ngoc.mapMode");
        String custom = NgocConfig.av(global, conf, "ngoc.maps");
        String style = NgocConfig.av(global, conf, "ngoc.smStyle");
        List<Integer> cands = NgocMaps.candidateMaps(mode, custom, style, currentGender(), currentPower(), currentSdGoc());
        if (cands.isEmpty()) return 2;
        int idx = Math.max(0, Math.min(cands.size() - 1, this.mapFallbackIdx));
        return cands.get(idx);
    }

    public String stateWord() {
        if (!running()) {
            if (this.queued || (this.wantRunning && this.restartAt > 0L)) return "CHỜ MỞ";
            return "OFFLINE";
        }
        String code = s("st");
        if ("in".equals(code) || "dead".equals(code) || "fly".equals(code)) return "ONLINE";
        if ("badpass".equals(code)) return "SAI MK";
        if ("locked".equals(code)) return "BỊ KHOÁ";
        if ("blocked".equals(code)) {
            NgocAccount a = this.acc;
            return (a != null && a.proxy != null && !a.proxy.isEmpty()) ? "PROXY LỖI" : "IP BỊ CHẶN";
        }
        if ("wait".equals(code) || "login".equals(code) || "sv".equals(code)) return "ĐANG VÀO";
        if ("off".equals(code)) return "NGOẠI TUYẾN";
        return code.isEmpty() ? "ĐANG MỞ" : code.toUpperCase();
    }

    private static long parseLong(String s) {
        return parseLongDef(s, 0L);
    }

    private static long parseLongDef(String s, long def) {
        if (s == null || s.trim().isEmpty()) return def;
        try { return Long.parseLong(s.trim()); } catch (Exception e) { return def; }
    }
}
