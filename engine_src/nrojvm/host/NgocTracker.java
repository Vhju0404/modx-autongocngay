package nrojvm.host;

import java.util.Map;

/**
 * Não theo dõi trạng thái trong game cho Auto Ngọc Hằng Ngày:
 * - Cộng dồn delta Ngọc Xanh / Hồng Ngọc / Vàng và lưu bền vững.
 * - Tự chọn map theo SM/Map người dùng chọn + tự hạ bậc khi chết 2 lần hoặc Xmap lỗi.
 * - Tự chốt DONE khi đủ mục tiêu hoặc hết timeout không rớt thêm ngọc.
 */
public final class NgocTracker {
    private NgocTracker() {}

    public static void processInGameStatus(NgocEngine eng, NgocSlot s, NgocAccount a, Map<String, String> map, long now, String today) {
        String nm = map.getOrDefault("name", "");
        if (!nm.isEmpty() && !nm.equals(s.conf.charName)) {
            s.conf.charName = nm;
            s.conf.save();
        }
        if (!s.inGame()) return;

        long power = s.n("power"), sdGoc = s.n("sdgoc"), hpMax = s.n("hpmax");
        if (power <= 0L && hpMax <= 0L) return;

        boolean needSave = false;
        int gender = s.currentGender();
        if (gender >= 0 && gender != s.cachedGender) { s.cachedGender = gender; needSave = true; }
        if (power > 0L && power != s.cachedPower) { s.cachedPower = power; needSave = true; }
        if (sdGoc > 0L && sdGoc != s.cachedSdGoc) { s.cachedSdGoc = sdGoc; needSave = true; }

        long gem = s.n("gem"), ruby = s.n("ruby"), gold = s.n("gold");
        if (!s.baselineReady) {
            s.lastGem = gem;
            s.lastRuby = ruby;
            s.lastGold = gold;
            s.cachedGem = gem;
            s.cachedRuby = ruby;
            s.cachedGold = gold;
            s.baselineReady = true;
            s.farmStartedAt = now;
            s.lastGainAt = now;
            needSave = true;
            syncTargetMap(eng, s, a, now, true);
        } else {
            boolean countGreen = eng.ab(s, "ngoc.pickGreen");
            boolean countRuby = eng.ab(s, "ngoc.pickRuby");
            if (!countGreen && !countRuby) countGreen = true;

            if (gem > s.lastGem) {
                long dg = gem - s.lastGem;
                s.gemToday += dg;
                if (countGreen) { s.gained += dg; s.lastGainAt = now; }
                eng.logSlot(s, "Nhặt +" + dg + " Ngọc xanh (hôm nay: +" + s.gemToday + ", tổng: " + gem + ")");
                needSave = true;
            }
            s.lastGem = gem;
            s.cachedGem = gem;

            if (ruby > s.lastRuby) {
                long dr = ruby - s.lastRuby;
                s.rubyToday += dr;
                if (countRuby) { s.gained += dr; s.lastGainAt = now; }
                eng.logSlot(s, "Nhặt +" + dr + " Hồng ngọc (hôm nay: +" + s.rubyToday + ", tổng: " + ruby + ")");
                needSave = true;
            }
            s.lastRuby = ruby;
            s.cachedRuby = ruby;

            if (gold > s.lastGold) {
                s.goldToday += (gold - s.lastGold);
            }
            s.lastGold = gold;
            s.cachedGold = gold;
        }

        if (!s.dayDone) {
            syncTargetMap(eng, s, a, now, false);
            checkMapHealth(eng, s, a, map, now);
            checkDoneOrTimeout(eng, s, a, now, today);
        }

        if (needSave || (now - s.lastStatSaveAt >= 15_000L)) {
            s.lastStatSaveAt = now;
            s.savePersisted();
        }
    }

    private static void syncTargetMap(NgocEngine eng, NgocSlot s, NgocAccount a, long now, boolean forceLog) {
        int desired = s.resolveTargetMap(eng.global);
        if (desired != s.activeMapId || forceLog) {
            s.activeMapId = desired;
            s.lastTargetMap = desired;
            s.mapAssignAt = now;
            eng.pushProps(s, a);
            eng.logSlot(s, "Chọn map farm ngọc: " + NgocMaps.nameOf(desired)
                    + " (SM=" + s.currentPower() + ", " + NgocConfig.genderName(s.currentGender()) + ")");
        }
    }

    private static void checkMapHealth(NgocEngine eng, NgocSlot s, NgocAccount a, Map<String, String> map, long now) {
        String st = s.s("st");
        int curMap = (int) s.n("mapid");
        if ("dead".equals(st)) {
            if (!s.wasDead) {
                s.wasDead = true;
                s.deathStreak++;
                if (s.deathStreak >= 2) {
                    advanceFallback(eng, s, a, now, "Chết 2 lần liên tiếp ở " + NgocMaps.nameOf(s.activeMapId));
                }
            }
            return;
        }
        s.wasDead = false;
        if (curMap == s.activeMapId) {
            s.mapAssignAt = 0L;
            return;
        }
        String note = (map.getOrDefault("msg", "") + " " + map.getOrDefault("data", "")).toLowerCase();
        boolean xmapFail = note.contains("chưa tới được map") || note.contains("lỗi (3/3)");
        boolean moveTimeout = s.mapAssignAt > 0L && (now - s.mapAssignAt > 50_000L);
        if (xmapFail || moveTimeout) {
            advanceFallback(eng, s, a, now, "Không vào được " + NgocMaps.nameOf(s.activeMapId));
        }
    }

    private static void advanceFallback(NgocEngine eng, NgocSlot s, NgocAccount a, long now, String reason) {
        int prev = s.activeMapId;
        s.deathStreak = 0;
        s.mapFallbackIdx++;
        int next = s.resolveTargetMap(eng.global);
        if (next == prev) {
            s.mapAssignAt = now;
            return;
        }
        s.activeMapId = next;
        s.lastTargetMap = next;
        s.mapAssignAt = now;
        eng.pushProps(s, a);
        eng.logSlot(s, reason + " -> Tự chuyển sang " + NgocMaps.nameOf(next));
    }

    private static void checkDoneOrTimeout(NgocEngine eng, NgocSlot s, NgocAccount a, long now, String today) {
        long target = Math.max(1L, eng.ai(s, "ngoc.target"));
        if (s.gained >= target) {
            markDone(eng, s, a, today, "Đủ " + s.gained + "/" + target + " ngọc", now);
            return;
        }
        int timeoutMin = eng.ai(s, "ngoc.timeoutMin");
        if (timeoutMin > 0 && s.farmStartedAt > 0L) {
            long refAt = Math.max(s.farmStartedAt, s.lastGainAt);
            if (now - refAt >= timeoutMin * 60_000L) {
                markDone(eng, s, a, today, "Hết " + timeoutMin + "p không rớt thêm (" + s.gained + "/" + target + ")", now);
            }
        }
    }

    private static void markDone(NgocEngine eng, NgocSlot s, NgocAccount a, String today, String why, long now) {
        s.dayKey = today;
        s.dayDone = true;
        s.doneWhy = why;
        s.doneAt = now;
        s.stopAfterAt = now + 2000L;
        s.phase = "DONE: " + why;
        s.savePersisted();
        eng.pushProps(s, a);
        eng.logSlot(s, "DONE hôm nay: " + why);
    }
}
