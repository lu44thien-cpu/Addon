# Borya Addon Extend 1.0.0

Addon Fabric cho Minecraft Java 1.21.1, dùng cùng mod gốc `mcfriend`/Borya 1.5.1 và Java 21.

## Cài đặt

1. Đặt mod gốc Borya 1.5.1 và `Borya-Addon-Extend-1.0.0.jar` vào thư mục `mods`.
2. Không đặt `libs/Borya-1.5.1.jar` vào `mods`; đây chỉ là thư viện compile-time được giữ trong source.
3. Khởi chạy bằng Fabric Loader cho Minecraft 1.21.1 và Java 21.

## Lệnh

- `/borya sit`: Borya ngồi yên tại chỗ và đọc dữ liệu lời thoại UTF-8 (không gửi tin nhắn vào chat).
- `/borya follow`: xóa trạng thái đứng yên để AI gốc tiếp tục điều khiển Borya đi theo, ; addon không gửi tin nhắn vào chat.
- `/borya cheer`: Borya nhảy một lần nếu đang đứng trên mặt đất ; addon không gửi tin nhắn vào chat.
- `/borya stretch`: kích hoạt hoạt ảnh vươn vai qua Mixin; không gửi tin nhắn vào chat.

Khi người chơi ra xa Borya đang được lệnh ngồi hơn 10 block, addon gọi `clearStay()` để Borya quay lại AI mặc định. Khi Borya đến trong vòng 3 block, addon ghi nhận sự kiện Borya đuổi kịp; chưa hiển thị câu thoại vì chưa tích hợp API bong bóng gốc. Nếu người chơi trực tiếp hạ Ender Dragon và có Borya ở gần trong phạm vi tìm kiếm, Borya sẽ nhảy ăn mừng và phát lời thoại.

## Lời thoại

Các tệp trong `src/main/resources/assets/borya_addon/lines/` được đọc theo UTF-8. Mỗi dòng không rỗng là một lựa chọn lời thoại. Có thể sửa các tệp này rồi build lại.

## Mixin và tương thích

`borya_addon.mixins.json` đăng ký một client mixin vào `BoryaModel#setAngles(WalkerEntity, float, float, float, float, float)`. Tên lớp và chữ ký này được xác nhận trong tệp `BoryaModel.javap.txt` đi kèm source ban đầu. Hook hiện tại là no-op có chủ đích, không thay đổi animation gốc và không giả vờ gọi các phương thức Bubble đang bị obfuscate.

`BoryaEntity#stayHere()` và `BoryaEntity#clearStay()` là hai phương thức public được xác nhận trong `BoryaEntity.javap.txt`; addon chỉ gọi hai API này bằng reflection để tránh liên kết cứng với internals không ổn định. Tên phương thức Bubble trong báo cáo dịch ngược bị che, vì vậy addon không gọi trực tiếp bong bóng chat nội bộ. Các tệp lời thoại được đọc bằng UTF-8 để Java xử lý tiếng Việt ổn định. Addon hiện không gửi lời thoại vào chat và chưa giả lập bong bóng thoại của Borya.

**Giới hạn hiện tại:** `/borya stretch` mới phát lời thoại, chưa có hoạt ảnh vươn vai thực sự. Mixin được đăng ký và xác minh đúng điểm móc, nhưng không sửa pose của model. Hành vi này được giữ an toàn thay vì đoán tên bone/API nội bộ của Borya.

## Build bằng GitHub Actions

Workflow `.github/workflows/build.yml` cài Java 21 và Gradle 8.10.2, sau đó chạy `gradle --no-daemon clean build` và tải JAR lên mục Actions Artifacts. Không cần Gradle Wrapper.


## Mã hóa tiếng Việt

Mã nguồn Java và các tệp lời thoại dùng UTF-8; Gradle được cấu hình `options.encoding = 'UTF-8'` và Java 21. Khi đóng gói, các tệp `.md` được giữ nguyên dưới dạng tài nguyên trong JAR.
