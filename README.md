# Gravity Fruit — Fabric 1.21.11 (CHƯA được build thử)

## Build bằng GitHub
1. Tạo repository mới, tải TOÀN BỘ nội dung thư mục này lên (gồm cả thư mục ẩn `.github`).
2. Mở tab **Actions** → **build** → đợi chạy xong → tải artifact **gravity-fruit-jar**.
3. Nếu build đỏ: mở bước `gradle build`, chép các dòng `error:` gửi lại để sửa.

## Cài đặt
Minecraft 1.21.11 + Fabric Loader + Fabric API. Bỏ file jar (và jar Fabric API) vào `mods/`.

## Test (cần bật cheat)
`/gravity give` (ăn trái) · `/gravity meter 100` · `/gravity config realBlocks false` · `/gravity clear`
realBlocks = true sẽ PHÁ block thật; lửa thiên thạch là lửa thật. Hãy thử ở thế giới nháp.

## Phím
M1 = chuột trái khi tay trống · G đổi V1/V2/V3 · Z X C V F (bấm hoặc giữ) · R dịch chuyển.
Phím C, F, X trùng phím vanilla: đổi trong Options → Controls.

## Cấu trúc
- `GravityMod` đăng ký, lệnh · `Skills` toàn bộ chiêu · `Net` packet · `PlayerData` dữ liệu
- `client/GravityClient` phím, bay · `client/GravityHud` HUD · `client/VfxRenderer`, `client/Draw` đồ họa

## Khác so với bản yêu cầu
- Không dùng Mixin: rung màn hình và cutscene làm bằng cách chỉnh góc nhìn; trời đêm là vòm trời vẽ đè.
- Cutscene chỉ có 1 góc quay (nhìn thứ ba, ngước lên), chưa có tùy chọn tắt; nhân vật chưa có dáng cưỡi riêng.
- Thiên thạch là hiệu ứng vẽ phía client, khối bay dùng FallingBlockEntity (không có entity riêng).
- Đánh thường vẫn kèm cú đấm vanilla.
