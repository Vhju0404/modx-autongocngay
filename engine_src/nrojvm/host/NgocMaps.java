package nrojvm.host;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class NgocMaps {
    public static final class MapInfo {
        public final int id;
        public final String region;
        public final String name;
        public final int tier;
        public final String mobHint;

        public MapInfo(int id, String region, String name, int tier, String mobHint) {
            this.id = id;
            this.region = region;
            this.name = name;
            this.tier = tier;
            this.mobHint = mobHint;
        }
    }

    public static final List<MapInfo> ALL;
    private static final Map<Integer, MapInfo> BY_ID = new LinkedHashMap<>();

    // Bậc map an toàn từ yếu -> mạnh theo từng hành tinh (0=Trái Đất, 1=Namếc, 2=Xayda)
    private static final int[][] PLANET_TIERS = new int[][]{
        {1, 2, 3, 4, 27, 28, 29, 30, 68, 70, 79, 92, 105},
        {8, 9, 11, 12, 31, 32, 33, 34, 68, 70, 79, 92, 105},
        {15, 16, 17, 18, 35, 36, 37, 38, 68, 70, 79, 92, 105}
    };

    // Map 1-hit cực nhanh, acc nào cũng vào được (không kẹt NV Nappa/TL)
    private static final int[][] FAST_1HIT = new int[][]{
        {2, 1, 3, 4},
        {9, 8, 11, 12},
        {16, 15, 17, 18}
    };

    static {
        List<MapInfo> list = new ArrayList<>();
        // Trái Đất
        add(list, 1, "Trái Đất", "Đồi hoa cúc", 1, "Quái ~500 HP (Sơ sinh)");
        add(list, 2, "Trái Đất", "Thung lũng tre", 1, "Quái ~1K HP");
        add(list, 3, "Trái Đất", "Rừng nấm", 2, "Quái ~2K-3K HP");
        add(list, 4, "Trái Đất", "Rừng xương", 2, "Quái ~4K-5K HP");
        add(list, 6, "Trái Đất", "Đông Karin", 3, "Quái ~10K HP");
        add(list, 27, "Trái Đất", "Rừng Bamboo", 3, "Quái ~6K-8K HP");
        add(list, 28, "Trái Đất", "Rừng dương xỉ", 3, "Quái ~10K-12K HP");
        add(list, 29, "Trái Đất", "Nam Kamê", 3, "Quái ~15K-20K HP");
        add(list, 30, "Trái Đất", "Đảo Bulông", 3, "Quái ~25K-30K HP");
        // Namếc
        add(list, 8, "Namếc", "Đồi nấm tím", 1, "Quái ~500 HP (Sơ sinh)");
        add(list, 9, "Namếc", "Thị trấn Moori", 1, "Quái ~1K HP");
        add(list, 10, "Namếc", "Thung lũng Namếc", 2, "Quái ~2K HP");
        add(list, 11, "Namếc", "Thung lũng Maima", 2, "Quái ~3K-4K HP");
        add(list, 12, "Namếc", "Vực maima", 2, "Quái ~5K HP");
        add(list, 13, "Namếc", "Đảo Guru", 2, "Quái ~6K HP");
        add(list, 31, "Namếc", "Núi hoa vàng", 3, "Quái ~8K-10K HP");
        add(list, 32, "Namếc", "Núi hoa tím", 3, "Quái ~12K-15K HP");
        add(list, 33, "Namếc", "Nam Guru", 3, "Quái ~18K-22K HP");
        add(list, 34, "Namếc", "Đông Nam Guru", 3, "Quái ~25K-30K HP");
        // Xayda
        add(list, 15, "Xayda", "Đồi hoang", 1, "Quái ~500 HP (Sơ sinh)");
        add(list, 16, "Xayda", "Làng Plant", 1, "Quái ~1K HP");
        add(list, 17, "Xayda", "Rừng nguyên sinh", 2, "Quái ~2K-3K HP");
        add(list, 18, "Xayda", "Rừng thông Xayda", 2, "Quái ~4K-5K HP");
        add(list, 19, "Xayda", "Thành phố Vegeta", 2, "Quái ~6K HP");
        add(list, 20, "Xayda", "Vách núi đen", 2, "Quái ~8K HP");
        add(list, 35, "Xayda", "Rừng cọ", 3, "Quái ~10K-12K HP");
        add(list, 36, "Xayda", "Rừng đá", 3, "Quái ~15K-18K HP");
        add(list, 37, "Xayda", "Thung lũng đen", 3, "Quái ~20K-25K HP");
        add(list, 38, "Xayda", "Bờ vực đen", 3, "Quái ~28K-32K HP");
        // Fide / Nappa
        add(list, 68, "Nappa / Fide", "Thung lũng Nappa", 4, "SM >= 1.5M (Quái ~12K-30K)");
        add(list, 69, "Nappa / Fide", "Vực cấm", 4, "SM >= 3M");
        add(list, 70, "Nappa / Fide", "Núi Appule", 4, "SM >= 5M");
        add(list, 71, "Nappa / Fide", "Căn cứ Raspberry", 4, "SM >= 8M");
        add(list, 72, "Nappa / Fide", "Thung lũng Raspberry", 4, "SM >= 10M");
        add(list, 64, "Nappa / Fide", "Núi dây leo", 4, "SM >= 15M");
        add(list, 65, "Nappa / Fide", "Núi cây quỷ", 4, "SM >= 20M");
        add(list, 63, "Nappa / Fide", "Trại lính Fide", 4, "SM >= 25M");
        add(list, 79, "Nappa / Fide", "Núi khỉ đỏ", 5, "SM >= 50M");
        add(list, 80, "Nappa / Fide", "Núi khỉ vàng", 5, "SM >= 80M");
        add(list, 82, "Nappa / Fide", "Núi khỉ đen", 5, "SM >= 120M");
        add(list, 83, "Nappa / Fide", "Hang khỉ đen", 5, "SM >= 150M");
        // Tương Lai
        add(list, 92, "Tương Lai", "Thành phố phía đông", 6, "SM >= 200M");
        add(list, 93, "Tương Lai", "Thành phố phía nam", 6, "SM >= 250M");
        add(list, 94, "Tương Lai", "Đảo Balê", 6, "SM >= 300M");
        add(list, 96, "Tương Lai", "Cao nguyên", 6, "SM >= 400M");
        add(list, 97, "Tương Lai", "Thành phố phía bắc", 6, "SM >= 500M");
        add(list, 98, "Tương Lai", "Ngọn núi phía bắc", 6, "SM >= 600M");
        add(list, 100, "Tương Lai", "Thị trấn Ginder", 6, "SM >= 800M");
        // Cold
        add(list, 105, "Cold", "Cánh đồng tuyết", 7, "SM >= 1.5B");
        add(list, 106, "Cold", "Rừng tuyết", 7, "SM >= 2B");
        add(list, 107, "Cold", "Núi tuyết", 7, "SM >= 3B");
        add(list, 108, "Cold", "Dòng sông băng", 7, "SM >= 4B");
        add(list, 109, "Cold", "Rừng băng", 7, "SM >= 5B");
        add(list, 110, "Cold", "Hang băng", 7, "SM >= 8B");
        ALL = Collections.unmodifiableList(list);
    }

    private static void add(List<MapInfo> list, int id, String region, String name, int tier, String hint) {
        MapInfo info = new MapInfo(id, region, name, tier, hint);
        list.add(info);
        BY_ID.put(id, info);
    }

    private NgocMaps() {}

    public static String nameOf(int mapId) {
        if (mapId < 0) return "Chưa chọn";
        MapInfo m = BY_ID.get(mapId);
        if (m != null) return m.name + " [" + mapId + "]";
        String lbl = MapList.label(mapId);
        return (lbl != null && !lbl.isEmpty()) ? lbl : ("Map " + mapId);
    }

    public static List<Map<String, Object>> toJsonList() {
        List<Map<String, Object>> out = new ArrayList<>(ALL.size());
        for (MapInfo m : ALL) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", m.id);
            row.put("region", m.region);
            row.put("name", m.name);
            row.put("tier", m.tier);
            row.put("hint", m.mobHint);
            out.add(row);
        }
        return out;
    }

    /**
     * Trả về danh sách map ứng viên ưu tiên giảm dần cho acc theo chế độ & sức mạnh.
     * Nếu map đầu tiên không vào được hoặc chết liên tiếp, slot sẽ tự trượt sang index tiếp theo.
     */
    public static List<Integer> candidateMaps(String mapMode, String customMapsCsv, String smStyle, int gender, long power, long sdGoc) {
        int g = (gender >= 0 && gender <= 2) ? gender : 0;
        List<Integer> out = new ArrayList<>();
        if ("custom".equals(mapMode)) {
            for (int id : parseMapIds(customMapsCsv)) {
                if (!out.contains(id)) out.add(id);
            }
            // Fallback an toàn về hành tinh gốc nếu danh sách map chọn đều không đi được
            for (int id : FAST_1HIT[g]) {
                if (!out.contains(id)) out.add(id);
            }
            return out;
        }
        if ("fast".equals(smStyle)) {
            int startIdx = (power >= 150_000L || sdGoc >= 80L) ? 0 : 1;
            int[] fast = FAST_1HIT[g];
            for (int i = startIdx; i < fast.length; i++) addUnique(out, fast[i]);
            for (int i = 0; i < startIdx; i++) addUnique(out, fast[i]);
            return out;
        }
        int[] tiers = PLANET_TIERS[g];
        int idealIdx = tierIndexForPower(power, sdGoc, tiers.length);
        // Ưu tiên đúng bậc SM trước, sau đó hạ dần từng bậc về map an toàn 1-hit ở hành tinh gốc
        for (int i = idealIdx; i >= 0; i--) {
            addUnique(out, tiers[i]);
        }
        for (int id : FAST_1HIT[g]) {
            addUnique(out, id);
        }
        return out;
    }

    private static int tierIndexForPower(long power, long sdGoc, int len) {
        int idx;
        if (power < 30_000L && sdGoc < 40L) idx = 0;
        else if (power < 150_000L) idx = 1;
        else if (power < 500_000L) idx = 2;
        else if (power < 1_500_000L) idx = 3;
        else if (power < 5_000_000L) idx = 4;
        else if (power < 15_000_000L) idx = 5;
        else if (power < 40_000_000L) idx = 6;
        else if (power < 100_000_000L) idx = 7;
        else if (power < 250_000_000L) idx = 8;
        else if (power < 600_000_000L) idx = 9;
        else if (power < 1_500_000_000L) idx = 10;
        else if (power < 5_000_000_000L) idx = 11;
        else idx = 12;
        return Math.max(0, Math.min(len - 1, idx));
    }

    public static List<Integer> parseMapIds(String csv) {
        List<Integer> ids = new ArrayList<>();
        if (csv == null || csv.trim().isEmpty()) return ids;
        for (String p : csv.split("[^0-9]+")) {
            if (p.isEmpty()) continue;
            try {
                int id = Integer.parseInt(p);
                if (id >= 0 && id <= 300 && !ids.contains(id)) ids.add(id);
            } catch (Exception ignored) {}
        }
        return ids;
    }

    private static void addUnique(List<Integer> list, int val) {
        if (!list.contains(val)) list.add(val);
    }
}
