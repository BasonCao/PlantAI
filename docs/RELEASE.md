# PlantAI — ký cố định, phát hành và tự cập nhật

## Khóa ký cố định (cài đè không cần gỡ)

PlantAI dùng **một khóa ký cố định duy nhất** cho cả bản debug và release.
Nhờ vậy mọi bản mới cài đặt trực tiếp đè lên bản cũ, giữ nguyên dữ liệu
vườn cây, lịch sử nhận diện và cài đặt — không cần gỡ ứng dụng.

Điều kiện để Android cho cài đè:

1. Cùng `applicationId` (`com.basoncao.plantai`; bản debug **không** dùng
   `applicationIdSuffix`).
2. Cùng khóa ký (cùng chứng chỉ) với bản đang cài.
3. `versionCode` của bản mới **cao hơn** bản đang cài. `versionCode` phải
   tăng đơn điệu theo mỗi bản phát hành, không bao giờ dùng lại hay giảm:
   `1.0.0-alpha03` → 3, `alpha04` → 4, …, `1.0.0` → 100.

Keystore và mật khẩu **không nằm trong repo**. Gradle đọc từ biến môi
trường khi build:

| Biến môi trường | Ý nghĩa |
| --- | --- |
| `RELEASE_STORE_FILE` | Đường dẫn file keystore (PKCS12) |
| `RELEASE_STORE_PASSWORD` | Mật khẩu keystore |
| `RELEASE_KEY_ALIAS` | Alias của khóa |
| `RELEASE_KEY_PASSWORD` | Mật khẩu khóa |

Khi có đủ bốn biến, cả `assembleDebug` và `assembleRelease` ký bằng khóa
này. Khi thiếu (máy dev), debug dùng khóa debug mặc định, release không ký
và Gradle in cảnh báo rõ; APK không ký hoặc ký bằng khóa khác **không được
phát hành như bản cập nhật**.

Trên GitHub Actions, keystore được cấp qua secrets (chưa đặt — xem
`WORKFLOW-CHANGES.md` ở gốc thư mục làm việc local):

- `ANDROID_KEYSTORE_BASE64` — keystore mã hóa base64, CI giải mã ra file tạm
- `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`

Lưu ý chuyển đổi một lần: bản alpha02 trên CI cũ được ký bằng khóa debug
tạm thời của máy CI. Nếu đã cài bản đó, bản ký khóa cố định đầu tiên có thể
phải gỡ một lần; từ đó về sau mọi bản cài đè trực tiếp.

Mất khóa ký cố định đồng nghĩa không thể cập nhật đè cho người dùng hiện
tại nữa — phải sao lưu keystore + mật khẩu ở nơi an toàn ngoài repo.

## Tự cập nhật trong ứng dụng (GitHub Release)

- App kiểm tra `https://api.github.com/repos/BasonCao/PlantAI/releases?per_page=10`
  (không cần API key; không dùng `releases/latest` vì endpoint đó bỏ qua
  pre-release, mà các bản alpha đều là pre-release). App chọn release
  không phải bản nháp, có asset `.apk`, mới nhất (kể cả pre-release). khi mở app (im lặng, chỉ hiện banner ở Home khi có
  bản mới) và khi người dùng bấm **Kiểm tra cập nhật** trong
  Settings → Cập nhật.
- Thẻ (tag) của release được so với `versionName` hiện tại, hỗ trợ dạng
  `v1.0.0-alpha04`. Chỉ khi thẻ mới hơn mới coi là có cập nhật.
- Người dùng bấm **Tải & cài đặt**: app tải asset `.apk` của release vào
  bộ nhớ đệm, kiểm chứng **SHA-256** nếu release có đính kèm file checksum
  (`SHA256SUMS.txt` hoặc `*.sha256`), rồi mở trình cài đặt hệ thống qua
  `FileProvider`.
- Android yêu cầu quyền "Cài ứng dụng không rõ nguồn gốc" cho PlantAI
  (`REQUEST_INSTALL_PACKAGES`). Chưa cấp thì app hướng dẫn mở đúng màn
  cài đặt quyền rồi quay lại bấm Cài đặt.
- Không có release, mất mạng, GitHub giới hạn lượt (403/429) hoặc release
  thiếu file `.apk` đều báo rõ; app không giả lập bản cập nhật.
- Bản mới chỉ cài đè được khi **cùng khóa ký cố định** và **versionCode
  cao hơn** — xem mục trên.

## Quy trình phát hành một bản mới

1. Tăng `versionCode` (+1 trở lên) và `versionName` trong
   `app/build.gradle.kts` cùng lúc.
2. Đẩy code, chờ CI xanh (lint + unit test + `assembleDebug` ký khóa cố định).
3. Tạo tag `v<versionName>` (ví dụ `v1.0.0-alpha04`) và GitHub Release;
   workflow release build `assembleRelease` ký khóa cố định, đính kèm
   `PlantAI-v<versionName>.apk` và `SHA256SUMS.txt`.
4. Máy đã cài bản cũ sẽ thấy banner cập nhật ở Home / mục Cập nhật trong
   Settings và cài đè trực tiếp.

Không xóa GitHub Releases hay tags cũ.
