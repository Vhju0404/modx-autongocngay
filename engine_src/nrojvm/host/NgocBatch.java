package nrojvm.host;

import java.util.ArrayList;
import java.util.List;

public final class NgocBatch {
    private NgocBatch() {}

    public static void tick(NgocEngine eng, long now, String today) {
        if (!eng.batchOn) {
            eng.batchText = "";
            return;
        }
        List<NgocSlot> all = new ArrayList<>(eng.slots);
        if (all.isEmpty()) {
            eng.batchText = "Chưa có tài khoản nào trong danh sách";
            return;
        }
        int[] rg = NgocConfig.batchRange(eng.gi("ngoc.from"), eng.gi("ngoc.to"), all.size());
        if (rg[1] < rg[0]) {
            eng.batchText = "Khoảng chạy không có tài khoản nào";
            return;
        }
        int threads = Math.max(1, eng.gi("ngoc.threads"));
        int total = rg[1] - rg[0] + 1;
        int runCnt = 0, doneCnt = 0, skipCnt = 0;
        List<NgocSlot> ready = new ArrayList<>();

        for (int i = rg[0]; i <= rg[1] && i < all.size(); i++) {
            NgocSlot s = all.get(i);
            s.ensureDay(today);
            String id = s.conf.id;
            String sw = s.stateWord();

            if ("SAI MK".equals(sw) || "BỊ KHOÁ".equals(sw)) {
                skip(eng, s, now, now + 21_600_000L, "SAI MK".equals(sw) ? "Sai mật khẩu" : "Acc bị khóa");
                if (s.running() || s.queued) eng.stop(s, false);
            } else if ("PROXY LỖI".equals(sw) || "IP BỊ CHẶN".equals(sw)) {
                Long since = eng.errSince.get(id);
                if (since == null) eng.errSince.put(id, now);
                else if (now - since > 180_000L) {
                    skip(eng, s, now, now + 900_000L, "PROXY LỖI".equals(sw) ? "Proxy lỗi 3 phút" : "IP bị chặn 3 phút");
                    if (s.running() || s.queued) eng.stop(s, false);
                    eng.errSince.remove(id);
                }
            } else {
                eng.errSince.remove(id);
            }

            if (s.dayDone) {
                if (!s.running() && s.wantRunning && !s.queued) {
                    s.wantRunning = false;
                    s.restartAt = 0L;
                }
                doneCnt++;
                continue;
            }
            if (s.running() || s.queued) {
                runCnt++;
                continue;
            }
            Long sk = eng.skipUntil.get(id);
            Long la = eng.launchedAt.get(id);
            boolean blocked = eng.held.contains(id)
                    || s.conf.user == null || s.conf.user.trim().isEmpty()
                    || (sk != null && now < sk);
            if (blocked) {
                skipCnt++;
                continue;
            }
            if (la != null && now - la < 20_000L) {
                continue;
            }
            ready.add(s);
        }

        for (NgocSlot s : ready) {
            if (runCnt >= threads) break;
            eng.launchedAt.put(s.conf.id, now);
            eng.logSlot(s, "Cuốn chiếu: tới lượt farm ngọc ngày -> mở game");
            eng.queueStart(s);
            runCnt++;
        }

        if (doneCnt >= total) {
            int rh = Math.max(0, Math.min(12, eng.gi("ngoc.resetHour")));
            eng.batchText = "XONG HẾT HÔM NAY (" + doneCnt + "/" + total + " acc DONE) • Tự làm mới lúc "
                    + String.format("%02d:00", rh);
        } else {
            int waitCnt = Math.max(0, total - doneCnt - runCnt - skipCnt);
            eng.batchText = "Đang chạy " + runCnt + "/" + threads + " luồng • DONE " + doneCnt + "/" + total
                    + (waitCnt > 0 ? " • Chờ lượt " + waitCnt : "")
                    + (skipCnt > 0 ? " • Bỏ qua " + skipCnt : "");
        }
    }

    private static void skip(NgocEngine eng, NgocSlot s, long now, long until, String why) {
        String id = s.conf.id;
        Long prev = eng.skipUntil.get(id);
        if (prev != null && prev >= until) return;
        eng.skipUntil.put(id, until);
        eng.skipWhy.put(id, why);
        long mins = Math.max(1L, Math.round((until - now) / 60_000.0));
        String dur = mins >= 60L ? ((mins / 60L) + " tiếng") : (mins + " phút");
        eng.logSlot(s, "Cuốn chiếu: " + why + " -> đóng acc, " + dur + " sau thử lại, chuyển sang acc kế");
    }
}
