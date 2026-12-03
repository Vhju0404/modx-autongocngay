package nrojvm.host;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import nrojvm.bridge.Client;
import nrojvm.bridge.ImageCache;
import nrojvm.bridge.Mem;

public final class NgocActions {
    private NgocActions() {}

    public static synchronized NgocSlot addOne(
            NgocEngine eng, String user, String pass, int server, String proxy, String note) {
        List<AccConf> all = new ArrayList<>();
        int nextOrder = 0;
        for (NgocSlot s : eng.slots) {
            all.add(s.conf);
            nextOrder = Math.max(nextOrder, s.conf.order + 1);
        }
        String id = AccConf.nextId(all, eng.dataDir);
        File dir = new File(eng.dataDir, id);
        AccConf c = new AccConf(id, dir);
        c.user = user != null ? user.trim() : "";
        c.pass = pass != null ? pass : "";
        c.server = Math.max(0, Math.min(AccConf.SERVERS.length - 1, server));
        c.proxy = proxy != null ? proxy.trim() : "";
        c.cfg.put("proxy.on", c.proxy.isEmpty() ? "0" : "1");
        c.note = note != null ? note.trim() : "";
        c.autostart = false;
        c.order = nextOrder;
        c.cfg.put("ngoc.day", eng.today());
        c.save();
        NgocSlot slot = new NgocSlot(c);
        eng.slots.add(slot);
        return slot;
    }

    public static synchronized int importBatch(NgocEngine eng, String rawLines, int defServer, int proxyMode) {
        if (rawLines == null || rawLines.trim().isEmpty()) return 0;
        int added = 0;
        for (String line : rawLines.split("\\r?\\n")) {
            String t = line.trim();
            if (t.isEmpty() || t.startsWith("#")) continue;
            String sep = t.contains("|") ? "\\|" : (t.contains("\t") ? "\t" : (t.contains(";") ? ";" : ":"));
            String[] p = t.split(sep, -1);
            if (p.length < 2) continue;
            String user = p[0].trim();
            String pass = p[1].trim();
            if (user.isEmpty() || pass.isEmpty() || eng.findByUser(user) != null) continue;
            int sv = defServer;
            String px = "";
            String note = "";
            if (p.length >= 3 && !p[2].trim().isEmpty()) {
                int parsedSv = parseServerIndex(p[2].trim(), -1);
                if (parsedSv >= 0) sv = parsedSv;
                else px = p[2].trim();
            }
            if (p.length >= 4 && !p[3].trim().isEmpty()) px = p[3].trim();
            if (p.length >= 5) note = p[4].trim();
            String fmtPx = formatProxy(px, proxyMode);
            addOne(eng, user, pass, sv, fmtPx, note);
            added++;
        }
        return added;
    }

    private static int parseServerIndex(String raw, int def) {
        String digits = raw.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) return def;
        try {
            int n = Integer.parseInt(digits);
            if (n >= 1 && n <= AccConf.SERVERS.length) return n - 1;
            if (n == 0) return 0;
        } catch (Exception ignored) {}
        return def;
    }

    public static String formatProxy(String raw, int pm) {
        if (raw == null || raw.trim().isEmpty()) return "";
        String t = raw.trim();
        boolean isSocks = (pm == 2) || (pm != 1 && WinDtLogic.proxySocks(t));
        return WinDtLogic.proxyRetype(t, isSocks);
    }

    public static synchronized boolean deleteSlot(NgocEngine eng, String id) {
        NgocSlot s = eng.findSlot(id);
        if (s == null) return false;
        eng.stop(s, true);
        eng.clearSkip(s);
        eng.launchedAt.remove(id);
        eng.slots.remove(s);
        closeAccLog(s.conf.dir);
        deleteDir(s.conf.dir);
        if (s.conf.dir != null && s.conf.dir.exists()) {
            new File(s.conf.dir, "quanly.txt").delete();
            File dst = new File(s.conf.dir.getParentFile(), s.conf.dir.getName() + "-da-xoa-" + (System.currentTimeMillis() / 1000L));
            s.conf.dir.renameTo(dst);
        }
        return true;
    }

    public static synchronized int resetDaily(NgocEngine eng, List<String> targetIds) {
        String today = eng.today();
        boolean all = (targetIds == null || targetIds.isEmpty());
        int count = 0;
        for (NgocSlot s : eng.slots) {
            if (!all && !targetIds.contains(s.conf.id)) continue;
            s.resetDaily(today);
            eng.clearSkip(s);
            eng.launchedAt.remove(s.conf.id);
            if (s.running() && s.acc != null) {
                s.farmStartedAt = System.currentTimeMillis();
                s.lastGainAt = s.farmStartedAt;
                s.activeMapId = s.resolveTargetMap(eng.global);
                s.lastTargetMap = s.activeMapId;
                eng.pushProps(s, s.acc);
                eng.logSlot(s, "Làm mới trạng thái ngày -> tiếp tục farm ngọc");
            } else {
                s.phase = "Sẵn sàng (đã làm mới)";
            }
            count++;
        }
        return count;
    }

    public static synchronized void updateFeatures(NgocEngine eng, Map<String, String> body, List<String> targetIds) {
        boolean applyGlobal = (targetIds == null || targetIds.isEmpty());
        for (String k : NgocConfig.OPT_KEYS) {
            if (!body.containsKey(k)) continue;
            String val = body.get(k);
            if (applyGlobal) {
                eng.global.put(k, val);
            } else {
                for (String id : targetIds) {
                    NgocSlot s = eng.findSlot(id);
                    if (s != null) {
                        s.conf.cfg.put(k, val);
                        s.conf.save();
                    }
                }
            }
        }
        boolean capChanged = false;
        for (String gk : new String[]{"ngoc.resetHour", "ngoc.threads", "ngoc.from", "ngoc.to", "ngoc.opt", "gap", "relaunch", "relaunchSec", "fps", "fpslevel", "gfx", "cap.on", "cap.key", "cap.url"}) {
            if (body.containsKey(gk)) {
                eng.global.put(gk, body.get(gk));
                if (gk.startsWith("cap.")) capChanged = true;
            }
        }
        eng.saveGlobal();
        if (capChanged) {
            eng.captcha.clearHold();
            String capOnVal = "0".equals(eng.global.getOrDefault("cap.on", "1").trim()) ? "0" : "1";
            for (NgocSlot s : eng.slots) {
                if (s.acc != null) s.acc.props.put("nro.cap.on", capOnVal);
            }
        }
        for (NgocSlot s : eng.slots) {
            if (!applyGlobal && !targetIds.contains(s.conf.id)) continue;
            if (applyGlobal && "1".equals(body.getOrDefault("force_all", "0"))) {
                for (String k : NgocConfig.OPT_KEYS) s.conf.cfg.remove(k);
                s.conf.save();
            }
            s.mapFallbackIdx = 0;
            s.deathStreak = 0;
            s.activeMapId = s.resolveTargetMap(eng.global);
            s.lastTargetMap = s.activeMapId;
            if (s.acc != null) {
                eng.pushProps(s, s.acc);
                eng.applyFpsAndGfx(s.acc);
            }
        }
    }

    public static Map<String, Object> buildSnapshot(NgocEngine eng) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("today", eng.today());
        root.put("batchOn", eng.batchOn);
        root.put("batchText", eng.batchText);
        root.put("jvmHeapMb", Mem.liveHeapMb());
        root.put("jvmProcessMb", Mem.processMb());
        root.put("jvmCpu", Math.round(Mem.processCpu() * 10.0) / 10.0);
        root.put("imgCacheSize", ImageCache.size());
        root.put("trims", Mem.trims);
        root.put("servers", Arrays.asList(AccConf.SERVERS));
        root.put("maps", NgocMaps.toJsonList());
        root.put("global", new LinkedHashMap<>(eng.global));
        root.put("captcha", eng.captcha.snapshot());

        List<Map<String, Object>> accList = new ArrayList<>();
        long totGem = 0L, totRuby = 0L, totGold = 0L;
        long totGemToday = 0L, totRubyToday = 0L, totGoldToday = 0L;
        int runningCount = 0, doneCount = 0;
        long now = System.currentTimeMillis();

        for (NgocSlot s : eng.slots) {
            if (s.running()) runningCount++;
            if (s.dayDone) doneCount++;
            long gem = s.displayGem(), ruby = s.displayRuby(), gold = s.displayGold();
            totGem += gem; totRuby += ruby; totGold += gold;
            totGemToday += s.gemToday; totRubyToday += s.rubyToday; totGoldToday += s.goldToday;

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", s.conf.id);
            m.put("user", s.conf.user);
            m.put("charName", s.charName());
            m.put("server", s.conf.server);
            m.put("serverName", s.conf.serverName());
            String px = s.conf.proxy != null ? s.conf.proxy.trim() : "";
            m.put("proxy", px);
            m.put("proxyPlain", px.isEmpty() ? "" : WinDtLogic.proxyPlain(px));
            m.put("proxySocks", !px.isEmpty() && WinDtLogic.proxySocks(px));
            m.put("note", s.conf.note != null ? s.conf.note : "");
            m.put("running", s.running());
            m.put("queued", s.queued);
            m.put("inGame", s.inGame());
            m.put("gender", s.currentGender());
            m.put("genderName", NgocConfig.genderName(s.currentGender()));
            m.put("power", s.currentPower());
            m.put("sdgoc", s.currentSdGoc());
            m.put("hp", s.n("hp"));
            m.put("hpmax", s.n("hpmax"));
            m.put("map", s.s("map"));
            m.put("mapid", s.n("mapid"));
            m.put("zone", s.s("zone"));
            int tMap = s.activeMapId >= 0 ? s.activeMapId : (s.lastTargetMap >= 0 ? s.lastTargetMap : s.resolveTargetMap(eng.global));
            m.put("targetMapId", tMap);
            m.put("targetMapName", NgocMaps.nameOf(tMap));
            m.put("mapMode", NgocConfig.av(eng.global, s.conf, "ngoc.mapMode"));
            m.put("gained", s.gained);
            m.put("target", Math.max(1, eng.ai(s, "ngoc.target")));
            m.put("dayDone", s.dayDone);
            m.put("doneWhy", s.doneWhy);
            m.put("gem", gem);
            m.put("gemToday", s.gemToday);
            m.put("ruby", ruby);
            m.put("rubyToday", s.rubyToday);
            m.put("gold", gold);
            m.put("goldToday", s.goldToday);
            long farmSec = (s.running() && s.farmStartedAt > 0L && !s.dayDone) ? Math.max(0L, (now - s.farmStartedAt) / 1000L) : 0L;
            m.put("farmSec", farmSec);
            m.put("status", statusOf(eng, s));
            m.put("warn", warnOf(eng, s, now));
            Map<String, String> accOpts = new LinkedHashMap<>();
            for (String k : NgocConfig.OPT_KEYS) accOpts.put(k, NgocConfig.av(eng.global, s.conf, k));
            m.put("opts", accOpts);
            accList.add(m);
        }
        root.put("accounts", accList);
        root.put("runningCount", runningCount);

        Map<String, Object> totals = new LinkedHashMap<>();
        totals.put("gem", totGem);
        totals.put("ruby", totRuby);
        totals.put("gold", totGold);
        totals.put("gemToday", totGemToday);
        totals.put("rubyToday", totRubyToday);
        totals.put("goldToday", totGoldToday);
        totals.put("doneCount", doneCount);
        totals.put("totalCount", eng.slots.size());
        root.put("totals", totals);
        return root;
    }

    private static String statusOf(NgocEngine eng, NgocSlot s) {
        if (s.running()) {
            String sw = s.stateWord();
            String msg = s.s("msg"), data = s.s("data");
            if (!"ONLINE".equals(sw)) {
                String d = !msg.isEmpty() ? msg : data;
                return d.isEmpty() ? sw : (sw + ": " + d);
            }
            String capNote = NgocCaptcha.activeNote(s.s("cap"));
            if (!capNote.isEmpty()) return "🔑 " + capNote;
            if (s.dayDone) return "DONE: " + s.doneWhy;
            if (!data.isEmpty()) return data;
            if (!msg.isEmpty()) return msg;
            return "Đang farm ngọc";
        }
        if (s.queued) return "Chờ mở...";
        if (eng.held.contains(s.conf.id)) return "OFFLINE • Đã dừng tay";
        if (s.dayDone) return "DONE hôm nay" + (s.doneWhy.isEmpty() ? "" : (" (" + s.doneWhy + ")"));
        return s.phase;
    }

    private static String warnOf(NgocEngine eng, NgocSlot s, long now) {
        String skWhy = eng.skipWhy.get(s.conf.id);
        Long skUntil = eng.skipUntil.get(s.conf.id);
        if (skWhy != null && skUntil != null && now < skUntil) return "Tạm bỏ qua: " + skWhy;
        return "";
    }

    public static void handleInput(NgocSlot s, Map<String, String> body) {
        if (s == null || s.acc == null || s.acc.client == null) return;
        s.acc.viewedUntil = System.currentTimeMillis() + 3000L;
        Client c = s.acc.client;
        String type = body.getOrDefault("type", "");
        int x = parseInt(body.get("x"), 0), y = parseInt(body.get("y"), 0), key = parseInt(body.get("key"), 0);
        try {
            switch (type) {
                case "click": c.pointerPressed(x, y); Thread.sleep(35L); c.pointerReleased(x, y); break;
                case "down": c.pointerPressed(x, y); break;
                case "move": c.pointerDragged(x, y); break;
                case "up": c.pointerReleased(x, y); break;
                case "key": c.keyPressed(key); Thread.sleep(35L); c.keyReleased(key); break;
                case "keydown": c.keyPressed(key); break;
                case "keyup": c.keyReleased(key); break;
                case "text":
                    String txt = body.getOrDefault("text", "");
                    for (int i = 0; i < txt.length(); i++) {
                        int ch = txt.charAt(i);
                        c.keyPressed(ch); Thread.sleep(20L); c.keyReleased(ch);
                    }
                    break;
            }
        } catch (Throwable ignored) {}
    }

    private static void closeAccLog(File dir) {
        if (dir == null) return;
        try {
            AccLog alog = AccLog.of(dir);
            java.lang.reflect.Field fOut = AccLog.class.getDeclaredField("out");
            fOut.setAccessible(true);
            java.io.PrintWriter pw = (java.io.PrintWriter) fOut.get(alog);
            if (pw != null) pw.close();
            fOut.set(alog, null);
            java.lang.reflect.Field fAll = AccLog.class.getDeclaredField("ALL");
            fAll.setAccessible(true);
            Map<?, ?> allMap = (Map<?, ?>) fAll.get(null);
            if (allMap != null) allMap.remove(dir.getAbsolutePath());
        } catch (Throwable ignored) {}
    }

    private static void deleteDir(File dir) {
        if (dir == null || !dir.exists()) return;
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) { if (f.isDirectory()) deleteDir(f); else f.delete(); }
        dir.delete();
    }

    private static int parseInt(String s, int def) {
        if (s == null) return def;
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }
}
