package nrojvm.host;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class NgocConfig {
    public static final int ITEM_GEM_GREEN = 77;
    public static final int ITEM_GEM_RUBY = 861;
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public static final Map<String, String> DEF = new LinkedHashMap<>();
    public static final String[] OPT_KEYS = new String[]{
        "ngoc.mapMode",      // "auto" (theo SM) | "custom" (map người dùng chọn)
        "ngoc.maps",         // danh sách map ID ưu tiên, vd: "2,3,27"
        "ngoc.smStyle",      // "tier" (đúng tầm SM) | "fast" (ưu tiên quái 1-hit)
        "ngoc.zone",         // "-1" tự động, hoặc số khu cố định
        "ngoc.zoneChange",   // "1" tự đổi khu khi hết quái
        "ngoc.target",       // mục tiêu ngọc/ngày: "1" hoặc "2" (mặc định 2)
        "ngoc.pickGreen",    // "1" nhặt & đếm Ngọc Xanh (77)
        "ngoc.pickRuby",     // "0"/"1" nhặt & đếm thêm Hồng Ngọc (861)
        "ngoc.extraPick",    // ID đồ phụ muốn nhặt kèm (vd: 441,442)
        "ngoc.timeoutMin",   // số phút không rớt thêm ngọc -> tự chốt DONE chuyển acc
        "ngoc.finishMode",   // "0" xong tắt acc nhường luồng | "1" xong dừng đánh (giữ online)
        "ngoc.beanHpOn",     // "1" tự ăn đậu khi HP thấp
        "ngoc.beanHp",       // "50" % HP ăn đậu
        "ngoc.beanMpOn",     // "1" tự ăn đậu khi MP thấp
        "ngoc.beanMp",       // "20" % MP ăn đậu
        "ngoc.tdlt",         // "1" tự bật tự đánh / mua TĐLT nếu có
        "ngoc.movemode"      // "0" tele tới quái | "1" bay tới | "2" đi bộ
    };

    static {
        DEF.put("ngoc.mapMode", "auto");
        DEF.put("ngoc.maps", "2,9,16");
        DEF.put("ngoc.smStyle", "fast");
        DEF.put("ngoc.zone", "-1");
        DEF.put("ngoc.zoneChange", "1");
        DEF.put("ngoc.target", "2");
        DEF.put("ngoc.pickGreen", "1");
        DEF.put("ngoc.pickRuby", "0");
        DEF.put("ngoc.extraPick", "");
        DEF.put("ngoc.timeoutMin", "20");
        DEF.put("ngoc.finishMode", "0");
        DEF.put("ngoc.beanHpOn", "1");
        DEF.put("ngoc.beanHp", "50");
        DEF.put("ngoc.beanMpOn", "1");
        DEF.put("ngoc.beanMp", "20");
        DEF.put("ngoc.tdlt", "0");
        DEF.put("ngoc.movemode", "0");
        DEF.put("ngoc.resetHour", "0");
        DEF.put("ngoc.threads", "3");
        DEF.put("ngoc.from", "1");
        DEF.put("ngoc.to", "0");
        DEF.put("ngoc.auto", "0");
        DEF.put("ngoc.opt", "0");
        DEF.put("cap.on", "1");
        DEF.put("cap.key", "");
        DEF.put("cap.url", "");
    }

    private NgocConfig() {}

    public static String todayKey(Map<String, String> global) {
        int resetH = Math.max(0, Math.min(12, ai(global, null, "ngoc.resetHour")));
        ZonedDateTime nowVn = ZonedDateTime.now(VN_ZONE).minusHours(resetH);
        return nowVn.format(DAY_FMT);
    }

    public static String gv(Map<String, String> global, String key) {
        String v = global != null ? global.get(key) : null;
        if (v != null) return v;
        return DEF.getOrDefault(key, "");
    }

    public static String av(Map<String, String> global, AccConf conf, String key) {
        if (conf != null && conf.cfg.containsKey(key)) {
            String v = conf.cfg.get(key);
            if (v != null) return v;
        }
        return gv(global, key);
    }

    public static int ai(Map<String, String> global, AccConf conf, String key) {
        try {
            return Integer.parseInt(av(global, conf, key).trim());
        } catch (Exception e) {
            try {
                return Integer.parseInt(DEF.getOrDefault(key, "0"));
            } catch (Exception ex) {
                return 0;
            }
        }
    }

    public static boolean ab(Map<String, String> global, AccConf conf, String key) {
        return "1".equals(av(global, conf, key).trim());
    }

    public static String cleanIds(String raw) {
        StringBuilder sb = new StringBuilder();
        if (raw == null) return "";
        for (String p : raw.split("[^0-9]+")) {
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(p);
        }
        return sb.toString();
    }

    public static String buildPickOnlyIds(Map<String, String> global, AccConf conf) {
        List<String> ids = new ArrayList<>();
        boolean green = ab(global, conf, "ngoc.pickGreen");
        boolean ruby = ab(global, conf, "ngoc.pickRuby");
        if (!green && !ruby) green = true;
        if (green) ids.add(String.valueOf(ITEM_GEM_GREEN));
        if (ruby) ids.add(String.valueOf(ITEM_GEM_RUBY));
        String extra = cleanIds(av(global, conf, "ngoc.extraPick"));
        if (!extra.isEmpty()) {
            for (String p : extra.split(",")) {
                if (!p.isEmpty() && !ids.contains(p)) ids.add(p);
            }
        }
        return String.join(",", ids);
    }

    /**
     * Xây dựng cấu hình đẩy vào nro.jar (ModTrain + ModAuto + ModPick) cho từng acc.
     * Tuyệt đối khóa revive.mode=2 (về nhà miễn phí) để không bao giờ đốt ngọc hồi sinh.
     */
    public static Map<String, String> buildGameCfg(Map<String, String> global, AccConf conf, int targetMapId, boolean activeFarm) {
        Map<String, String> m = new LinkedHashMap<>();
        // Tắt sạch mọi module phụ bản / gom / gear của bản WinDT để chạy nhẹ & không xung đột
        m.put("dt.on", "0");
        m.put("gear.on", "0");
        m.put("gom.send.on", "0");
        m.put("gom.recv.on", "0");
        m.put("upde.on", "0");
        m.put("boss.on", "0");
        m.put("daily.on", "0");

        m.put("auto.run", activeFarm ? "1" : "0");
        m.put("train.on", activeFarm ? "1" : "0");
        m.put("train.map", targetMapId >= 0 ? String.valueOf(targetMapId) : "-1");

        int zone = ai(global, conf, "ngoc.zone");
        m.put("train.zone.on", zone >= 0 ? "1" : "0");
        m.put("train.zone", String.valueOf(Math.max(0, zone)));
        m.put("train.zonechange", ab(global, conf, "ngoc.zoneChange") ? "1" : "0");
        m.put("train.skipfake", "1");
        int mm = Math.max(0, Math.min(2, ai(global, conf, "ngoc.movemode")));
        m.put("train.movemode", String.valueOf(mm));
        m.put("train.tdlt", ab(global, conf, "ngoc.tdlt") ? "1" : "0");

        // Nhặt ngọc ngay lập tức (pick.mode=0: tele thẳng tới item nhặt)
        m.put("pick.on", activeFarm ? "1" : "0");
        m.put("pick.mode", "0");
        m.put("pick.when", "0");
        m.put("pick.near", "0");
        m.put("pick.mine", "1");
        m.put("pick.only", buildPickOnlyIds(global, conf));
        m.put("pick.skip", "");

        // Sinh tồn: LUÔN về nhà miễn phí (revive.mode=2), CẤM hồi sinh tốn ngọc!
        m.put("revive.mode", "2");
        m.put("revive.wait5", "0");
        m.put("bean.hpon", ab(global, conf, "ngoc.beanHpOn") ? "1" : "0");
        m.put("bean.hp", String.valueOf(Math.max(10, Math.min(90, ai(global, conf, "ngoc.beanHp")))));
        m.put("bean.mpon", ab(global, conf, "ngoc.beanMpOn") ? "1" : "0");
        m.put("bean.mp", String.valueOf(Math.max(10, Math.min(90, ai(global, conf, "ngoc.beanMp")))));
        m.put("xmap.capsule", "1");
        return m;
    }

    public static String genderName(int gender) {
        if (gender == 0) return "Trái Đất";
        if (gender == 1) return "Namếc";
        if (gender == 2) return "Xayda";
        return "Chưa rõ";
    }

    public static int[] batchRange(int from, int to, int total) {
        if (total <= 0) return new int[]{0, -1};
        int lo = Math.max(1, from) - 1;
        int hi = (to <= 0 ? total : Math.min(total, to)) - 1;
        if (lo > hi) return new int[]{0, -1};
        return new int[]{lo, hi};
    }

    public static List<Map<String, Object>> parseItemList(String raw) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return out;
        for (String item : raw.split(";")) {
            if (item.isEmpty()) continue;
            String[] p = item.split("\\|", -1);
            if (p.length < 3) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("slot", p[0]);
            m.put("id", p[1]);
            m.put("name", p[2]);
            m.put("qty", p.length > 3 ? p[3] : "1");
            m.put("opt", p.length > 4 ? p[4] : "");
            out.add(m);
        }
        return out;
    }
}
