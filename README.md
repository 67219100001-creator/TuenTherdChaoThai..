# ตื่นเถิดชาวไทย (TuenTherdChaoThai)

แอปนาฬิกาปลุกภาษาไทยที่นำหน้าแอป HTML/CSS/JavaScript ต้นฉบับมาทำงานใน Android WebView และใช้ Kotlin เชื่อมกับระบบนาฬิกาปลุก การแจ้งเตือน และการสำรองข้อมูลในเครื่อง

## โครงสร้างโปรเจกต์

- `app/src/main/assets/www/index.html` — หน้าแอปต้นฉบับที่ได้รับมา
- `app/src/main/java/com/opensource/tuentherd/MainActivity.kt` — เปิดหน้า HTML และเชื่อม JavaScript กับ Android
- `AlarmScheduler.kt` — ตั้งเวลาปลุกใน Android
- `AlarmReceiver.kt` — รับเหตุการณ์เมื่อถึงเวลาปลุกและแสดงการแจ้งเตือน
- `BootReceiver.kt` — ตั้งเวลาปลุกกลับหลังรีสตาร์ตเครื่องหรือเปลี่ยนเวลา
- `.github/workflows/build-apk.yml` — สั่ง GitHub Actions ให้สร้างไฟล์ APK อัตโนมัติ

## วิธีสร้าง APK ผ่าน GitHub (ไม่ต้องติดตั้ง Android Studio)

1. สร้าง Repository ใหม่บน GitHub และเลือก `Public` หากต้องการเผยแพร่ Open Source
2. แตกไฟล์ ZIP นี้ในคอมพิวเตอร์
3. อัปโหลด **ไฟล์และโฟลเดอร์ทุกอย่างข้างใน** ไปไว้ที่ root ของ Repository ไม่ใช่อัปโหลด ZIP เป็นไฟล์เดี่ยว
4. ตรวจสอบว่ามี `.github/workflows/build-apk.yml` อยู่จริง หาก Windows ซ่อนโฟลเดอร์ `.github` ให้เปิด File Explorer → View → Show → Hidden items
5. กด Commit changes ให้ไฟล์อยู่บน branch `main`
6. เปิดแท็บ **Actions** แล้วเลือก **Build Android APK**
7. เมื่อ Workflow ทำงานสำเร็จ เปิดผลการทำงาน (run) แล้วดาวน์โหลด Artifact ชื่อ `TuenTherdChaoThai-debug-apk`
8. แตก Artifact ZIP จะพบไฟล์ `app-debug.apk` สำหรับติดตั้งบน Android

เมื่อมีการ Commit หรือ Push การเปลี่ยนแปลงเข้า `main` ระบบจะเริ่ม Build ให้อัตโนมัติ หรือสั่งเองได้ที่ Actions → Build Android APK → Run workflow

## หมายเหตุสำคัญ

- ไฟล์ HTML ต้นฉบับถูกคัดลอกโดยไม่แก้ไข และวางไว้ในตำแหน่งที่ Android WebView เปิดใช้งานจริง
- HTML ต้นฉบับเรียก Tailwind CSS จาก `https://cdn.tailwindcss.com` และฟอนต์ Kanit/Plus Jakarta Sans จาก Google Fonts ดังนั้นการเปิดครั้งแรกต้องใช้อินเทอร์เน็ตเพื่อโหลดสไตล์และฟอนต์ หน้าแอปเก็บข้อมูลการปลุกและข้อมูลผู้ใช้ไว้ในไฟล์ส่วนตัวของแอป ไม่ได้ส่งไปยังเซิร์ฟเวอร์ของโปรเจกต์นี้
- Android อาจขอสิทธิ์การแจ้งเตือน และการแสดงหน้าปลุกเต็มจอขึ้นอยู่กับสิทธิ์การแจ้งเตือน/Full-screen notifications และข้อจำกัดแบตเตอรี่ของแต่ละยี่ห้อ ควรอนุญาตสิทธิ์และทดสอบกับเครื่องจริงก่อนใช้งานสำคัญ
- ระบบตั้งปลุกใช้ Android AlarmManager และมีตัวรับเหตุการณ์เพื่อจัดตารางใหม่หลังรีสตาร์ต/เปลี่ยนเวลา แต่พฤติกรรมการประหยัดพลังงานต่างกันในแต่ละเครื่อง ควรทดสอบบนโทรศัพท์เป้าหมาย
- Workflow สร้าง **Debug APK** สำหรับทดสอบ ไม่ใช่ APK สำหรับเผยแพร่บน Play Store ที่ลงนาม Release แล้ว หากต้องการ Release APK ต้องตั้งค่ากุญแจลงนามไว้ใน GitHub Secrets ห้ามใส่กุญแจหรือรหัสผ่านไว้ใน Repository สาธารณะ
- Repository นี้ใช้ MIT License ตามไฟล์ `LICENSE` แต่ไฟล์/บริการภายนอก เช่น Tailwind CDN และ Google Fonts อาจมีเงื่อนไขการใช้งานของตนเอง

## ค่าทางเทคนิค

- Android Gradle Plugin 8.5.2
- Gradle 8.7
- Kotlin 1.9.24
- Java 17
- Compile SDK 34
- Minimum Android 8.0 (API 26)
