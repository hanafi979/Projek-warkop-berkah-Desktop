# Walkthrough API Build Audit

Tanggal: 2026-12-13

## Ringkasan

Source API diperiksa pada `D:\NetBeansProjects\SistemInformasiWarkopAPI`. Tidak ada direktori `.git` pada lokasi tersebut, sehingga Git status/commit tidak tersedia. Source tidak diubah. Salinan source tanpa `target` dibangun di staging Desktop:

`D:\NetBeansProjects\SistemInformasiWarkopDesktop\walkthrough-api-build-20261213`

Artefak hasil build:

`D:\NetBeansProjects\SistemInformasiWarkopDesktop\walkthrough-api-build-20261213\target\SistemInformasiWarkopAPI-0.0.1-SNAPSHOT.jar`

SHA-256: `49866EA7FFB9AFEC894DB96F8C8D2D672EC161B780EE4929F55871A51AF5984A`  
Ukuran: 58,921,082 byte  
Waktu build: 2026-12-13 20:53:39 +07:00

JAR staging lama tetap tidak berubah:

`D:\NetBeansProjects\SistemInformasiWarkopLauncher\staging\api\target\SistemInformasiWarkopAPI-0.0.1-SNAPSHOT.jar`

SHA-256 lama: `7693C0CAA1F32531DE4ABD32A662EFCB8A03E653739C7506DBB27F98E3C52733`  
Waktu modifikasi: 2026-12-10 20:01:27; ukuran 59,714,575 byte.

## Audit source dan build

- Java yang dipakai: `C:\Program Files\Java\jdk-21.0.10`; `java -version` melaporkan Java 21.0.10 LTS.
- Maven: Apache Maven 3.9.11 di `C:\Tools\apache-maven-3.9.11\bin\mvn.cmd`.
- POM: Spring Boot 4.2.0, artifact `SistemInformasiWarkopAPI:0.0.1-SNAPSHOT`, `java.version=21`, MariaDB Connector/J 3.5.11.
- API source menyediakan 19 kelas test: 8 unit/non-DB yang dipilih untuk dijalankan dan 11 integration/application-context test yang tidak dijalankan karena konfigurasi test mengarah ke `localhost:3306/sistem_informasi_warkop_test` dan test tersebut melakukan DML/cleanup.
- `src/test/resources/application.properties` menetapkan `ddl-auto=none`; beberapa integration test secara eksplisit memverifikasi database test dan melakukan insert/delete fixture. Karena itu full suite tidak aman dijalankan di bawah larangan perubahan database.
- Build dilakukan dari salinan bersih tanpa folder `target`; target dan JAR staging lama tidak disentuh. Tidak ada konfigurasi datasource walkthrough yang ditambahkan. Source API default tetap membawa properti datasource yang sudah ada di source; file tersebut tidak diubah.

## Test

Test unit terpilih dijalankan dengan Maven/Surefire dan Mockito sebagai Java agent untuk menghindari kegagalan self-attach pada lingkungan. Hasil:

- Tests run: 41
- Failures: 0
- Errors: 0
- Skipped: 0
- Status: `BUILD SUCCESS`

Kelas yang dijalankan: `AuthRateLimiterTest`, `AuthRefreshUnitTest`, `AuthServiceTest`, `DashboardServiceTest`, `JwtTokenServiceTest`, `Pbkdf2PasswordVerifierTest`, `PegawaiServiceRevocationUnitTest`, `PenjualanPaymentValidationTest`.

## Build package dan manifest

- `mvn clean package` gagal pada tahap resolve `maven-clean-plugin:3.5.0` karena `AccessDeniedException` saat Maven mencoba membuat tracking file di `D:\MavenRepoWarkop\org\apache\maven\plugins\maven-clean-plugin\3.5.0`.
- Karena staging baru dan tidak memiliki `target` sebelumnya, `mvn package -DskipTests` berhasil menghasilkan Spring Boot executable JAR tanpa menjalankan integration test.
- Manifest JAR baru:
  - `Main-Class: org.springframework.boot.loader.launch.PropertiesLauncher`
  - `Start-Class: com.warkop.api.SistemInformasiWarkopApiApplication`
  - `Spring-Boot-Version: 4.2.0`
  - `Java-Version: 21`
- JAR staging lama menggunakan `org.springframework.boot.loader.launch.JarLauncher`; manifest ini berbeda dari build baru. JAR baru memiliki `BOOT-INF/classes/application.properties` dan nested `mariadb-java-client-3.5.11.jar`.

## Apakah JAR berasal dari source terbaru?

JAR baru dibangun langsung dari salinan source yang diperiksa pada 2026-12-13; kompilasi Maven membaca 70 file production Java dan 19 file test Java pada staging. Perbedaan manifest (`PropertiesLauncher` baru, `JarLauncher` lama), hash, ukuran, serta waktu artefak membuktikan artefak baru berbeda dan dihasilkan dari konfigurasi/source yang diperiksa. Source API asli tidak diubah.

JAR ini layak sebagai kandidat API walkthrough setelah verifikasi staging. Ia **belum dijalankan** dan belum dibuktikan terkoneksi ke database walkthrough. Default datasource di dalam resource aplikasi tetap konfigurasi source yang ada; saat walkthrough nanti wajib dioverride pada environment proses ke database khusus.

## Keterbatasan dan keputusan

1. Full `mvn clean package` tidak berhasil karena izin repository Maven; package tanpa clean berhasil pada staging kosong.
2. 11 integration/application-context test tidak dijalankan karena akan menyentuh `sistem_informasi_warkop_test`, bertentangan dengan larangan perubahan database.
3. Percobaan awal unit test terpilih gagal menggantung saat Mockito mencoba self-attach (pipe attach access denied). Pengulangan dengan `-javaagent` lulus 41/41.
4. Tidak ada API, MariaDB, Launcher, atau SQL yang dijalankan. Tidak ada database, akun, atau data yang dibuat/diubah.
5. JAR staging lama tidak ditimpa. Hasil baru hanya berada pada staging Desktop di atas.

Kesimpulan: JAR baru terbukti dibangun dari salinan source API yang diperiksa dan cocok untuk kandidat walkthrough secara artefak. Sebelum digunakan, jalankan hanya dengan datasource walkthrough eksplisit; jangan memakai default database source. Kesiapan runtime/API belum terverifikasi.
