<p align="center">
  <img src="build/promo_banner.png" alt="MOD X · H TEAM — Auto Ngọc Hằng Ngày 1-JVM • NRO Chính" width="100%" />
</p>

# MOD X · H TEAM — Auto Ngọc Hằng Ngày (`Siêu Nhẹ 1-JVM` • NRO Chính)

Hệ thống cày **Ngọc Xanh (ID 77) & Hồng Ngọc (ID 861) hằng ngày** cuốn chiếu 24/7 cho **Ngọc Rồng Online (Teamobi)** với kiến trúc **Single-JVM Multi-Account Headless Engine (`1-JVM`)**, phát triển miễn phí & công khai **100% mã nguồn (Golang + Java)** bởi **H TEAM**. Toàn bộ dàn tài khoản chạy chung trong **1 tiến trình JVM duy nhất** với **0% CPU vẽ hình khi ẩn**, tích hợp sẵn **Tự Động Giải Captcha NRO** và xem Live **25 FPS** trực tiếp trên giao diện Web QLTK (`127.0.0.1:20315`).

> 🔓 **100% FULL MÃ NGUỒN MỞ — NÓI KHÔNG VỚI KEYLOG & BACKDOOR:**
> Toàn bộ mã nguồn Golang (`main.go`, `app.go`, `app_captcha.go`, `internal/`) và Java Headless Engine (`engine_src/nrojvm/host/`) đều công khai minh bạch tại repo này, không mã hóa rối (obfuscate), tự biên dịch lại được chỉ bằng 1 click (`build.bat`). **Không rành đọc code? Cứ quăng thẳng link GitHub này cho AI (ChatGPT / Gemini / Claude) soi sạch từng dòng!**

> 📖 **Xem hướng dẫn sử dụng chi tiết:** **[HDSD.md](HDSD.md)** *(hoặc mở file `HDSD.txt` bằng Notepad trong bản ZIP tải về)*

---

## 🔥 4 Cơ Chế Thực Chiến Nổi Bật

1. **⚡ Kiến Trúc `1-JVM Headless` Siêu Nhẹ + Xem Live `25 FPS`:**
   - Toàn bộ dàn tài khoản J2ME chạy chung trong **1 tiến trình JVM duy nhất** (`-XX:+UseSerialGC -XX:+UseCompactObjectHeaders`), dùng chung bộ đệm ảnh `ImageCache`, tắt hoàn toàn render đồ họa (**0% CPU render**) khi chạy ngầm.
   - Bấm **`👁 Live`** bất kỳ lúc nào để xem & điều khiển trực tiếp màn hình game `320×360` mượt **25 FPS** ngay trên trình duyệt.
2. **🗺️ Auto Chọn Map Theo Sức Mạnh / Danh Sách Map Ưu Tiên:**
   - Tự đọc **Sức Mạnh + Sức Đánh Gốc + Hành tinh** chọn bãi quái 1-hit tối ưu (hoặc chạy danh sách Map tự chọn theo thứ tự ưu tiên).
   - Tự động hạ 1 bậc map an toàn hơn nếu chưa mở map hoặc chết liên tiếp 2 lần; tự đổi khu khi hết quái và tự tele thẳng tới viên ngọc vừa rớt.
3. **🛡️ An Toàn Ngọc 100% & Tự Reset Ngày Mới:**
   - Khóa cứng **`revive.mode=2` (Về nhà miễn phí)** khi chết rồi tự Xmap chạy ra lại — tuyệt đối không bao giờ tốn ngọc hồi sinh tại chỗ.
   - Tự theo dõi mục tiêu Ngọc Xanh / Hồng Ngọc mỗi ngày, đủ mốc hoặc quá timeout tự chốt **DONE** và tắt acc nhường luồng cuốn chiếu cho acc kế tiếp; tự reset bộ đếm sang ngày mới lúc **00:00 hoặc 04:00 giờ VN** và xuất thống kê **Excel / CSV**.
4. **🔑 Tích Hợp Sẵn Tự Động Giải Captcha NRO:**
   - Tự bắt ảnh Captcha từ game, gửi qua Go QLTK giải và tự gõ ký tự chính xác từng phím.
   - Mặc định sẵn **`https://antibug.online/api/solve-text`** khi để trống ô Link API (chỉ cần dán API Key `ab_...`), hỗ trợ nhập **Link API tùy chỉnh** và nút **🔍 Kiểm Tra Key** miễn phí ngay trong Tab Cấu Hình.

---

## 🚀 Cách Mở Nhanh
Giải nén file ZIP ra thư mục riêng → chạy **`ModX_HTeam_AutoNgocNgay.exe`** → giao diện Web QLTK tự mở tại `http://127.0.0.1:20315`.
