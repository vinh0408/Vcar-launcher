# Vcar Launcher

Launcher Android cho màn hình / Android box trên ô tô — tự động co giãn tối ưu cho cả màn dọc (như màn zin **Ford Everest SYNC 4**), màn ngang `16:9`, màn siêu rộng và Android AI Box (**Carlinkit Tbox Ultra 2**). Biến xế yêu thành người bạn đồng hành thông minh và tiện lợi hơn :)

![Trang chủ](docs/images/home.png)

> Ảnh minh hoạ giao diện gốc của bản public. Bản public lấy biển báo tốc độ từ OpenStreetMap nên sẽ không đủ bằng dữ liệu thương mại.

## Có gì trong Vcar Launcher
- **Giao diện tự động co giãn theo mọi độ phân giải & thanh menu đáy hợp nhất 5 ứng dụng nhanh**: tự nhận diện màn hình dọc / gần vuông (như màn zin **Ford Everest SYNC 4**, màn dọc Tesla), màn ngang `16:9` (`1280×720`, `1024×600`) và màn siêu rộng (`1920×720`). Trên màn dọc, toàn bộ menu được **gom gọn thành 1 thanh đáy duy nhất chuẩn buồng lái**: `[Trang chủ · Chế độ Lái] | [5 Ứng dụng nhanh] | [Tất cả ứng dụng · Cài đặt (bánh răng) · AI]` (bỏ bớt nút Nhạc & Điện thoại dư thừa, giữ lâu ứng dụng nhanh hoặc nút `⊞` để tuỳ chỉnh 5 app, Camera 70mai & Trò chơi nằm gọn ở thanh lối tắt trên đầu màn Tất cả ứng dụng); mặc định bật **Bố cục 2 cột màn dọc** (cột phải là Bản đồ cao toàn màn, cột trái là Đồng hồ/Âm lịch/Thời tiết + Tốc độ GPS/Biển giới hạn)
- **Kho giao diện & Theme trực quan (1 chạm đổi toàn bộ diện mạo)**: mục **Kho giao diện & Theme** nổi bật ngay đầu **Cài đặt → Cá nhân & giao diện**, nút nhanh **`🎨 Theme`** trong **Trung tâm điều khiển** và lệnh giọng nói (*"Mở kho giao diện"* / *"Đổi theme"*). Gồm **10 bộ Theme thiết kế sẵn** (*Ford SYNC Đêm, Đen tuyền AMOLED, Thể thao Ruby, Luxury Vàng đồng, Cyber Cực quang, Ngọc lục đường dài, CarPlay Sáng tinh khôi, Kem ấm Thanh lịch, Bạc hà Tươi mát, Tự động Ngày/Đêm*) có thẻ xem trước buồng lái mini trực quan, bộ lọc `Tất cả / Tối / Sáng / Tự động`, kèm 19 tông màu ngày/đêm, 6 màu nhấn, 14 giao diện ngày lễ và 26 hình nền tuỳ biến chi tiết
- **Bộ nhận diện Vcar Launcher đồng bộ**: màn chào khởi động (splash screen tự căn giữa cho cả màn dọc và ngang), biểu tượng ứng dụng, ảnh đại diện và khung ảnh mặc định đồng bộ thương hiệu Vcar Launcher
- **Bản đồ Vcar thuần Android Canvas (0 WebView, 0 API key, 0 Root) + HUD cảnh báo ngay trên bản đồ**: ô Bản đồ tích hợp sẵn (`NativeMapView`) vẽ trực tiếp bằng Android Canvas — **không dùng WebView** nên chạy mượt tuyệt đối trên cả bản **`AOSP-PiP` (`uid 1000`, nơi Android chặn WebView)** lẫn bản chuẩn, không bao giờ báo lỗi *"Thiết bị chưa có WebView"*. Dùng gạch **Google Road tiếng Việt** (dự phòng **OpenStreetMap**, hoàn toàn không cần API key, có bộ nhớ đệm RAM + đĩa) kết hợp **bộ lọc ban đêm giữ tông tự nhiên** cho nền tối buồng lái sắc nét, hỗ trợ xoay theo hướng xe chạy (**Heading-up**), kéo/chụm 2 ngón và nút `+ / − / 🧭 / ◎` góc trên phải. Hiển thị trực tiếp **Thanh cảnh báo camera / biển báo đỏ** phía trên bản đồ và **Cụm biển giới hạn + tốc độ xe trực tiếp** góc dưới trái (tự đồng bộ từ **Waze Mod Data API** / Cốc Cốc Maps / VETC / Vietmap / OSM). Ngoài ra hỗ trợ chọn 1 chạm sang **Cốc Cốc Maps**, **Waze Mod**, **Vietmap** (Live / S2) và **Google Maps** trong **Cài đặt → Nhạc & màn hình → Bản đồ màn hình chính**
- **Kết nối trực tiếp Waze Mod Data API (`com.wazemod.api`, chạy ngầm không cần bong bóng nổi) & nguồn VETC / Cốc Cốc / Vietmap → tự rơi về OpenStreetMap**:
  - **Waze Mod VN (V14+ Data API)**: kết nối Binder trực tiếp tới `com.wazemod.api.action.BIND` (hỗ trợ cả `com.waze` và các bản đổi gói `com.chisadin.*`), chỉ cần bấm **Cho phép** 1 lần trên màn hình cấp quyền của Waze Mod (`com.wazemod.api.action.REQUEST_ACCESS`). Hỗ trợ tự khởi chạy ngầm (`BackgroundSession` v2) **không cần bật bong bóng nổi hay Trợ năng**, đẩy trực tiếp tốc độ giới hạn, tên đường, camera tốc độ, camera đèn đỏ, camera AI, công an, biển tốc độ sắp tới, đoạn cấm vượt, khu dân cư, trạm thu phí và đường sắt sang **HUD trên Bản đồ Vcar**, **ô Tốc độ**, **Night Focus Mode** và **Vợ Ngồi Cạnh** (đổi nhãn `● Waze Mod`, tự lọc thông báo chạy nền tĩnh không đè bản đồ, qua biển báo tự xoá ngay không kẹt)
  - **VETC / Cốc Cốc Maps / Vietmap Live & S2**: đọc qua thông báo chạy nền và bong bóng nổi (Trợ năng, lọc riêng gói đã bật); kèm tuỳ chọn **Tự chạy ngầm khi nổ máy** (`Tắt [mặc định] / Vietmap / VETC / Cốc Cốc / Waze Mod`), tự tắt giọng báo trùng và tự rơi về OpenStreetMap liền mạch khi tắt app ngoài
- **Theo dõi VETC / ePass & lịch sử trạm BOT (không cần mật khẩu)**: tự động đọc thông báo giao dịch từ app VETC / ePass qua quyền Truy cập thông báo, hiển thị thẻ số dư ngay màn chính, cảnh báo giọng nói khi số dư thấp, lưu 10 lần qua trạm gần nhất, hỗ trợ chỉnh tay số dư / ngưỡng cảnh báo và mở nhanh app VETC / Cảnh báo tốc độ VETC bằng 1 chạm
- **Đồng hồ lái liên tục 3 trạng thái & Đổi tài xế 1 chạm**: tự phân biệt dừng đèn đỏ/kẹt xe (`< 3 phút`, giữ nguyên phiên), dừng nghỉ ngắn (`3–15 phút`, tạm dừng rồi cộng tiếp khi chạy lại) và nghỉ đủ (`≥ 15 phút`, tự đặt lại phiên); nhắc nghỉ bằng giọng nói ở các mốc 2h / 3h / 3h45 / 4h, hỗ trợ nút **Đổi tài xế** 1 chạm và tìm nhanh **Trạm dừng nghỉ / Cây xăng gần nhất**
- **Sổ 7 địa điểm quen thuộc & gợi ý theo khung giờ**: mở rộng từ Nhà / Công ty sang 7 địa điểm (`Nhà`, `Công ty`, `Trường con`, `Cơ quan vợ`, `Nhà nội`, `Nhà ngoại`, `Đi xa`), tự gợi ý địa điểm phù hợp theo giờ & ngày trong tuần, bấm đi ngay qua bản đồ ưa thích (**Cốc Cốc Maps / Waze Mod / Vietmap / Google Maps**)
- **Chế độ Tập trung ban đêm (Night Focus Mode)**: giao diện đen tuyền AMOLED `#000000` chống chói khi đi cao tốc ban đêm — hiển thị tốc độ cỡ đại (tự đổi đỏ khi vượt giới hạn), biển giới hạn tốc độ, đồng hồ, thời gian lái liên tục, tên đường, chỉ đường mini và nút nhanh Đổi tài xế / Trạm dừng nghỉ (mở từ Trung tâm điều khiển, giữ lâu ô Tốc độ hoặc ra lệnh giọng nói *"Bật chế độ tập trung"*)
- **Chào xe thông minh & Phát nhanh (MP3 / TTS / Playlist)**: chỉnh **Độ trễ chào khi mở máy** (`Tắt / 5s / 10s / 15s`) để tránh đè camera lùi, chọn **Chế độ đi xe** (`Đi 1 mình / Cùng gia đình / Chở khách`), 3 nút nhắc nhanh **Chào lên xe / Dặn dò an toàn / Đến nơi kiểm tra đồ** (đọc TTS hoặc gán file `.mp3` tự thu) và 6 **Playlist 1 chạm** (VOV Giao thông, Nhạc thiếu nhi, Lofi ban đêm, Bolero, V-Pop, Nhạc đường dài)
- **Chế độ Lái chia màn hình đa bố cục (5 bố cục) + kéo khe đổi tỷ lệ**: `3 vùng` (Bản đồ · Tốc độ · Video), `2/3 + 1/3`, `1/3 + 2/3`, `50/50`, `Bản đồ rộng + Tốc độ gọn` (tự xếp dọc kèm khe kéo ngang trên màn dọc, xếp trái–phải trên màn ngang). Kéo trực tiếp thanh ngăn ở giữa để đổi kích thước mà không khởi động lại app đang chạy; giữ lâu nút `⇄` để chọn bất kỳ app nào và bấm `A±` để chỉnh cỡ chữ/DPI trực tiếp từng ô
- **Cụm ứng dụng 1 chạm (App Pairs)**: mở song song 2 app (gồm sẵn **`Cốc Cốc + YouTube`**, **`Maps + VETC`**, **`Waze + VETC`**, **`Vietmap + YouTube`**, `Maps + YouTube`, `Maps + Spotify`, `Maps + YT Music`) thẳng vào Chế độ Lái bằng 1 chạm; tự tạo cụm riêng và giữ lâu nút Chế độ Lái trên thanh menu để mở nhanh
- **Trung tâm điều khiển nhanh**: bật/tắt Wi-Fi, Bluetooth, 4G/5G, Điểm phát sóng, thanh trượt âm lượng Nhạc, Giọng nói/Thông báo, Độ sáng màn hình, thanh nút nhanh **Tập trung ban đêm / 🎨 Theme / Sổ địa điểm / Phát nhanh** và xem/mở/xoá thông báo gần nhất ngay trên màn chính
- **Thẻ chỉ đường mini nổi (Turn-by-Turn Overlay)**: tự hiện hướng rẽ và khoảng cách ở góc trên khi Cốc Cốc Maps / Google Maps / Waze / Vietmap đang dẫn đường mà bạn chuyển sang app khác
- **Hỗ trợ máy chưa Root — Bản AOSP-PiP Hệ thống (nhúng sống Cốc Cốc Maps / Waze Mod / Vietmap / Google Maps không cần Root/ADB)**: phát hành song song biến thể **`VcarLauncher-v*-AOSP-PiP-release.apk`** ký bằng chữ ký công khai AOSP `platform` (`sharedUserId="android.uid.system"`), chạy động cơ nhúng hệ thống trực tiếp trong tiến trình (`SystemTaskEngine`) cho các Android Box dùng AOSP platform key (như **Carlinkit Tbox Ultra 2**, FYT, TS10…) — nhúng sống **Cốc Cốc Maps / Waze Mod / Vietmap Live / Google Maps / YouTube** ngay cột phải màn chính với độ trễ ~0 ms, **giữ nguyên tuyến đường vạch xanh khi bấm Home về màn chính** mà hoàn toàn không cần Root, ADB hay Freeform. Bản chuẩn vẫn dùng Bản đồ Vcar tích hợp sẵn + hỗ trợ ADB nội bộ (`adb tcpip 5555`) / Root, và OTA tự động khớp đúng chữ ký từng biến thể
- **Chế độ hiệu năng thích ứng theo RAM**: tự nhận diện cấu hình thiết bị (`Tự động / Đầy đủ / Nhẹ`) để chạy mượt trên cả đầu màn hình RAM thấp lẫn Android box cấu hình cao
- **Trợ lý giọng nói tiếng Việt tức thì & AI Gemini**: ra lệnh nhanh 0 ms không cần API key (tăng/giảm/tắt tiếng, mở Radio/VOV, mở kênh VTV, mở Kho giao diện/đổi theme, mở Cốc Cốc Maps, mở Cảnh báo tốc độ VETC, kiểm tra VETC/ePass, đổi tài xế, tìm trạm dừng nghỉ/cây xăng, bật chế độ Tập trung, dẫn đường tới 7 địa điểm quen thuộc, phát nhạc thiếu nhi/Lofi/Bolero, bật Chế độ Lái, mở Camera/Trung tâm điều khiển, đổi giao diện Sáng/Tối, mở ứng dụng); nhập thêm key Gemini nếu muốn hỏi đáp AI mở rộng
- **Vợ Ngồi Cạnh**: hơn 150 kịch bản nhắc lái xe bằng giọng nói, chạy xong có chấm điểm, chỉnh được nói ít hay nói nhiều
- **Camera hành trình 70mai**: xem trực tiếp, xem lại video hành trình qua Wi-Fi
- **Lịch âm & Ngày lễ**: ngày âm hiện ngay trang chủ, lịch tháng đầy đủ, tự đổi giao diện kèm lời chúc dịp lễ (Tết, Giỗ Tổ, Quốc khánh, Trung thu, Giáng sinh, 8/3, 20/10, 1/6…) và ngày kỷ niệm riêng trong `assets/family_days.json`
- **Đài radio trực tuyến**: VOV Giao thông và các kênh VOV khác
- **Game cho bé** ngồi sau (tự khoá khi xe chạy) & **Chào theo người lái**
- **Tự cập nhật 1 chạm (GitHub OTA)**: vào **Cài đặt → Hệ thống → Kiểm tra cập nhật** để kiểm tra bản mới từ GitHub Releases, kiểm chứng SHA-256 và cài đặt trực tiếp trong app (tự khớp đúng chữ ký cho cả bản Chuẩn và bản AOSP-PiP để cài đè không cần gỡ bản cũ)

## Tự động thích ứng theo màn hình

| Loại màn hình | Tỉ lệ khung hình | Vị trí thanh menu | Bố cục & cỡ chữ / icon |
|---|---|---|---|
| **Màn dọc / gần vuông** (Ford Everest SYNC 4, màn Tesla) | `< 1.25` | **1 thanh đáy hợp nhất**: `[Trang chủ · Lái] \| [5 Ứng dụng nhanh] \| [Tất cả · Cài đặt (bánh răng) · AI]` | Mặc định **2 cột buồng lái** (trái: Đồng hồ/Âm lịch + Tốc độ GPS/Biển giới hạn, phải: **Bản đồ Vcar / App nhúng cao toàn màn**), tự tăng scale & cỡ chữ (`+16%`) cho dễ nhìn khi lái |
| **Màn ngang 16:9** (`1280×720`, `1024×600`) | `1.25 – < 2.0` | Cạnh trái | Cân đối tỉ lệ `1560×760`, tăng cỡ chữ (`+8%`), Cài đặt 2 cột |
| **Màn siêu rộng (Ultrawide)** (`1920×720`, `1920×600`) | `>= 2.0` | Cạnh trái | Chuẩn màn rộng `1920×720`, Chế độ Lái 3 vùng ngang, Cài đặt 3 cột |

![Chế độ lái](docs/images/drive.png)

## Vợ Ngồi Cạnh nói gì?

| Lúc | Vợ nói |
|---|---|
| Rẽ quên xi nhan | "Vừa rồi quên xi nhan khi rẽ đó bác tài, lần sau bật sớm giúp người sau nha." |
| Định vượt chỗ cấm | "Xin vượt xíu cũng đừng nha, đoạn này cấm vượt rồi bác tài." |
| Qua khu dân cư lúc khuya | "Khuya rồi, khu dân cư người ta đang ngủ, mình đi nhẹ nhàng thôi nha bác tài." |
| Chở bé, vừa phanh gấp | "Phanh nhẹ chút cho bé khỏi giật mình nha bác tài." |
| Kẹt xe | "Kẹt lâu quá rồi bác tài, mình hít thở sâu, từ từ rồi cũng tới nha." |
| Lái 2 tiếng | "Hai tiếng rồi bác tài, tìm chỗ dừng nghỉ chút nha." |
| Tới trường, quên cặp | "Khoan đã bác tài, cặp của bé vẫn còn ở ghế sau kìa!" |
| Về tới nhà | "Về tới nhà rồi bác tài. Gác lại mọi ưu tư ngoài kia, vào nghỉ ngơi với cả nhà thôi." |

"Bác tài" đổi thành tên bạn được. Muốn vợ nói kiểu khác thì sửa trong `assets/copilot.json` :)

![Cài đặt Vợ Ngồi Cạnh](docs/images/copilot.png)

## Cần chuẩn bị
- Android box (tối ưu cho **Carlinkit Tbox Ultra 2**, Tbox Ambient hoặc đầu màn hình Android 8.0+). Dùng bản **`AOSP-PiP`** để nhúng trực tiếp Cốc Cốc Maps / Waze Mod / Vietmap / Google Maps không cần Root/ADB, hoặc dùng chia màn hình qua **Root** / **ADB nội bộ (`adb tcpip 5555`)**
- Camera hành trình 70mai (tuỳ chọn để xem trực tiếp / xem lại video qua Wi-Fi)

## Tải APK hoặc tự Build

### Tải bản phát hành sẵn
Tải APK mới nhất tại trang [GitHub Releases](https://github.com/vinh0408/Vcar-launcher/releases/latest) (mỗi bản phát hành gồm 2 file):
- **`VcarLauncher-v*-AOSP-PiP-release.apk`**: bản hệ thống ký AOSP `platform` chuyên cho **Android Box (Carlinkit Tbox Ultra 2, FYT, TS10…)** — nhúng sống Cốc Cốc Maps / Waze Mod / Vietmap / Google Maps ngay cột phải không cần Root/ADB *(gỡ bản thường trước khi cài lần đầu)*.
- **`VcarLauncher-v*-release.apk`**: bản chuẩn cho mọi máy Android, chạy Bản đồ 3D nội bộ.

### Tự build từ mã nguồn
Cần JDK (Java 8+) và Android SDK, không cần Gradle:

```bash
export ANDROID_HOME=/duong-dan/android-sdk
./build.sh                       # bản mặc định -> VcarLauncher.apk
./build.sh --release             # bản tối ưu d8 --release -> VcarLauncher-release.apk
./build.sh --release --aosp-pip  # bản hệ thống AOSP-PiP -> VcarLauncher-AOSP-PiP-release.apk
adb install -r VcarLauncher-AOSP-PiP-release.apk
```

Repo có sẵn GitHub Actions workflow `.github/workflows/release-apk.yml` để tự động chạy unit test, kiểm tra rò rỉ dữ liệu và phát hành APK khi đẩy tag `v*` hoặc chạy thủ công trong tab **Actions**.

### Thiết lập nhanh sau khi cài
1. Bấm Home và chọn **Vcar Launcher** làm màn hình chính (Luôn luôn).
2. Cấp quyền **Truy cập thông báo** (đọc nhạc, thông báo trong Trung tâm điều khiển & chỉ đường), **Trợ năng** (phím vô lăng) và **Hiển thị trên ứng dụng khác** (Thẻ chỉ đường mini nổi).
3. Nếu dùng Android box chưa root (như Carlinkit Tbox Ultra 2) muốn nhúng app thật trong Chế độ Lái: ưu tiên cài bản **`AOSP-PiP`** (không cần Root/ADB), hoặc bật Gỡ lỗi USB/ADB, chạy `adb tcpip 5555`, rồi vào **Cài đặt → Thiết bị & đặc quyền (Root / ADB) → Khởi chạy TaskServer (ADB)**.

## Key AI
Các lệnh nhanh tiếng Việt (âm lượng, dẫn đường, mở nhạc, Radio/VOV, kênh VTV, mở Kho giao diện/Theme, Chế độ Lái, Camera, Trung tâm điều khiển, Sáng/Tối) hoạt động ngay không cần API key. Nếu muốn hỏi đáp AI mở rộng, tạo key ở Google AI Studio rồi dán vào **Cài đặt → Trợ lý AI → Gemini API key**, và chạm **Model Gemini** ngay bên dưới để chọn nhanh model 1 chạm (hoặc bấm **Tải từ API key** để lấy danh sách model khả dụng trực tiếp từ Google).

## Muốn vọc thêm
Xem [docs/EXTENDING.md](docs/EXTENDING.md): thêm nguồn biển báo, kịch bản nhắc, ngày lễ.

## Lưu ý
- Dữ liệu tốc độ có thể thiếu hoặc cũ, luôn theo biển báo thực tế
- Đừng bấm chỉnh khi xe đang chạy

## Giấy phép
[Apache-2.0](LICENSE). Ghi công bên thứ ba ở [NOTICE](NOTICE).
