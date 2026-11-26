# Racing Foundation (Java + jMonkeyEngine)

Fondasi game balap 3D low-poly. Saat ini sudah menyediakan:

- mobil arcade yang dapat dikendalikan;
- transmisi otomatis 6-percepatan dengan kecepatan puncak sekitar 295 km/h;
- menu pilihan 0-5 bot (0 berarti bermain tanpa bot);
- bot yang mengikuti racing line;
- collision arcade antar-mobil agar kendaraan saling mendorong dan tidak tembus;
- checkpoint, penghitung lap, posisi, dan reset mobil;
- minimap real-time yang dibentuk otomatis dari waypoint track;
- kamera third-person dan cockpit/seat view;
- track yang dibaca dari file JSON di luar source code;
- model track opsional berformat `.glb`/`.gltf`.
- model mobil eksternal berformat `.glb`/`.gltf` dengan collision terpisah.

## Menjalankan

Prasyarat: JDK 17 atau lebih baru. Di komputer tempat proyek ini dibuat sudah ada
JDK portable di `.tools`, sehingga cukup jalankan:

```powershell
./run-game.ps1
```

Script tersebut juga dapat memakai JDK 17+ yang sudah terpasang. Alternatifnya,
atur `JAVA_HOME` sendiri lalu jalankan Gradle Wrapper:

```powershell
./gradlew.bat run
```

Kontrol:

- Controller Xbox/generik: stick kiri untuk setir, R2/RT gas, R1/RB rem,
  stick kanan melihat sekitar pada third-person, Y ganti kamera, dan X reset.
- Menu controller: joystick kiri, D-pad, atau LB/RB mengganti pilihan; A lanjut/mulai dan B kembali. Di halaman opsi, Y mengganti siang/malam.
- Jumlah lawan dapat dipilih dari 0 sampai 10 bot. Pace AI memakai look-ahead pengereman dan variasi kecepatan antarlawan.

- menu memakai tiga langkah: pilih track, pilih mobil, lalu pengaturan balapan;
- `Enter` di menu: lanjut ke halaman berikutnya atau mulai dari halaman terakhir;
- `Esc` di menu: kembali ke halaman sebelumnya;
- angka `1` sampai `9`: pilih track atau mobil pada halaman aktif;
- `W/S` atau panah atas/bawah: gas/rem;
- `A/D` atau panah kiri/kanan: belok;
- `R`: kembalikan mobil ke checkpoint terakhir;
- `C`: ganti kamera third-person dan cockpit/seat view;
- tahan klik kanan lalu gerakkan mouse: lihat sekeliling pada kamera third-person;
- `Esc`: kembali ke menu;
- `B` di menu: ubah jumlah bot dari 0 sampai 5;
- `M` di halaman mobil: ganti tipe mobil DTM/GT3 atau Formula;
- `N` di menu: ganti mode siang atau malam;
- `Enter`: mulai balapan.

## Membuat track

Salin folder `tracks/sample`, lalu ubah `track.json`. Titik `waypoints` harus tersusun mengelilingi lintasan. Setiap waypoint juga menjadi checkpoint dan racing line bot.

Koordinat jMonkeyEngine memakai bidang `X/Z`, sedangkan `Y` adalah tinggi:

```json
{
  "name": "Track Saya",
  "laps": 3,
  "roadWidth": 12.0,
  "style": "circuit",
  "spawnHeadingDegrees": 0,
  "visualModel": "",
  "waypoints": [
    { "x": 0, "y": 0, "z": 0, "targetSpeed": 28 },
    { "x": 0, "y": 0, "z": 80, "targetSpeed": 20 }
  ]
}
```

Gunakan `"style": "street"` untuk mengganti area rumput dan pepohonan dengan
permukaan kota, barrier, serta blok bangunan low-poly. Jika properti ini tidak
ditulis, track memakai gaya `circuit` biasa.

Pada gaya `street`, barrier juga menjadi batas collision solid. Mobil akan
terdorong kembali dan memantul ringan ketika menabraknya, sehingga tidak dapat
keluar atau menembus sisi lintasan.

Gaya `street` juga menghasilkan tiang lampu low-poly. Dalam mode malam, sebagian
tiang menggunakan cahaya dinamis beradius terbatas dan sisanya memakai bulb
menyala, sehingga jalan tetap terang tanpa setiap tiang menjadi sumber cahaya
yang mahal. Tunnel memiliki lampu plafon dan sumber cahaya malam tersendiri.

Track juga dapat menyediakan `waterAreas`, yaitu daftar bidang air berbentuk
persegi panjang yang mempunyai `centerX`, `centerZ`, `halfWidth`, `halfLength`,
`height`, dan `rotationDegrees`. Monaco menggunakannya untuk laut dan pelabuhan.

Bagian khusus track dapat ditulis melalui `tunnelSections` menggunakan indeks
waypoint awal/akhir, tinggi, dan lebar tambahan. `barrierGaps` dapat membuka
barrier pada rentang waypoint dan sisi tertentu (`-1` kiri, `1` kanan), termasuk
collision-nya, untuk runoff atau bagian chicane yang memang terbuka.

Untuk memakai model buatan Blender, ekspor sebagai `.glb`, letakkan di folder track, lalu isi `visualModel`, misalnya `"track.glb"`. JSON tetap diperlukan untuk spawn, checkpoint, racing line bot, dan batas jalan. Jalankan track lain dengan:

```powershell
./run-game.ps1 --args="--track=tracks/nama-track/track.json"
```

Gunakan model dan data referensi yang memang boleh digunakan atau didistribusikan.

## Mengimpor model mobil

Salin folder `cars/sample`, letakkan model `.glb` di dalam folder baru, kemudian
ubah `car.json`:

```json
{
  "name": "Mobil Saya",
  "visualModel": "mobil.glb",
  "scale": 1.0,
  "rotationYDegrees": 180.0,
  "verticalOffset": 0.0,
  "collisionWidth": 1.9,
  "collisionLength": 3.7,
  "collisionBounciness": 0.62
}
```

- `scale` menyesuaikan ukuran model.
- `rotationYDegrees` membetulkan arah depan model.
- `verticalOffset` menaikkan atau menurunkan model terhadap jalan.
- `collisionWidth` dan `collisionLength` menentukan hitbox kotak yang ikut
  berputar sesuai arah mobil.
- `collisionBounciness` mengatur daya pantul dari `0.0` sampai `1.0`.
- Hitbox tidak dipengaruhi kerumitan mesh visual, sehingga tetap ringan.

Jalankan mobil tersebut dengan:

```powershell
./run-game.ps1 --args="--car=cars/mobil-saya/car.json"
```

Untuk saat ini satu konfigurasi mobil digunakan pemain dan semua bot. Fondasinya
sudah dipisahkan sehingga pilihan mobil per peserta dapat ditambahkan kemudian.

### DTM/GT3 vs Formula

Menu menyediakan dua konfigurasi mobil. Angka performa diterjemahkan ke physics
arcade agar perbedaannya terasa konsisten, bukan simulasi aerodinamika penuh.

| Parameter | DTM / GT3 | Formula 2026 |
| --- | ---: | ---: |
| Massa referensi | 1.300 kg | ±760 kg |
| Tenaga referensi | 585 hp | ±1.000 hp gabungan |
| Transmisi | 6 gigi | 8 gigi |
| Top speed game | 295 km/h | 335 km/h |
| Batas RPM | 7.500 | 15.000 |
| Akselerasi game | 9,5 | 14,8 |
| Pengereman game | 28 | 39 |

Formula memiliki bodi open-wheel low-poly tanpa halo, front/rear wing, sidepod,
dan cockpit terbuka. Formula memakai kamera third-person yang lebih dekat dan
rendah daripada DTM. Spesifikasi mobil berada di
`cars/sample/car.json` dan `cars/formula/car.json`; properti performanya dapat
diubah tanpa menyentuh source Java.

## Track Spa-Francorchamps low-poly

Proyek menyertakan versi low-poly Spa sepanjang kurang lebih 7,004 km dengan
profil elevasi sekitar 99 meter. Geometri centerline berasal dari data
OpenStreetMap dan profil elevasi diaproksimasi dari peta sirkuit FIA.

```powershell
./run-game.ps1 --args="--track=tracks/spa/track.json"
```

Track menggunakan sekitar 200 waypoint dengan interval 35 meter. Road mesh,
permukaan rumput, bot, mobil, kamera, dan hitbox semuanya mengikuti elevasi 3D.

Attribution: Track geometry © OpenStreetMap contributors, tersedia di bawah
Open Database License (ODbL). Data elevasi merupakan aproksimasi dari peta
sirkuit FIA yang dipublikasikan.

## Monaco street circuit low-poly

Pilihan ketiga di menu adalah rekonstruksi low-poly Circuit de Monaco sepanjang
sekitar 3,337 km. Track memakai jalan yang lebih sempit, barrier, blok bangunan,
dan profil elevasi aproksimasi dari Sainte-Dévote menuju Casino hingga pelabuhan.

```powershell
./run-game.ps1 --args="--track=tracks/monaco/track.json"
```

Untuk langsung membuka menu dengan Monaco dalam mode malam:

```powershell
./run-game.ps1 --args="--track=tracks/monaco/track.json --night"
```

Attribution: geometri jalan © OpenStreetMap contributors, tersedia di bawah
Open Database License (ODbL). Layout dan panjang diverifikasi menggunakan peta
sirkuit FIA; profil elevasi merupakan aproksimasi untuk kebutuhan game low-poly.
