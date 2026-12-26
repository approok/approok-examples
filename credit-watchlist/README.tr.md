# Aynı kredi kuralını tek JVM’de ve iki JVM’de sınamak

[English](README.md) · [Ölçülen sonuçlar ve dosyalar](observations/README.md)

Bir milyon lira limitinin tam 900 bin lirasını kullanan müşteri hem ekrana hem rapora girmeli. İki ayrı AppRook kurulumu aynı sonucu verecek mi?

## Çalıştırma

JDK 21 ve Maven 3.9 ile [pom.xml](pom.xml) dosyasının bulunduğu dizinde çalıştırın.

```sh
mvn test
```

İlk çalıştırmada bağımlılıklar Maven Central ve AppRook’un Maven deposundan indirilir. AppRook Web 0.2.0 ve onunla gelen Core kullanılır. Java’nın ikinci bir süreç başlatabilmesi ve 127.0.0.1 üzerinde geçici bağlantı noktaları açabilmesi gerekir. Veritabanı, broker ya da Docker kurulumu gerekmez.

İki test de geçtiğinde Maven özetinde `Tests run: 2, Failures: 0, Errors: 0, Skipped: 0` görünür.

| Kayıt | Limit | Kullanım | Beklenen sonuç |
|---|---:|---:|---|
| C101 | 1.000.000 TL | 899.999 TL | İki çıktıda da yok |
| **C102** | **1.000.000 TL** | **900.000 TL** | **İki çıktıda da var** |
| C103 | 1.000.000 TL | 900.001 TL | İki çıktıda da var |

## Hangi kod yer değiştiriyor?

[BankApp.java](src/main/java/com/approok/examples/watchlist/BankApp.java) ekranın çağırdığı HTTP servisini ve raporu yazan kodu içerir. İkisi de [Watchlist.java](src/main/java/com/approok/examples/watchlist/Watchlist.java) içindeki `credit.watchlist` adresine ayrı ayrı istek gönderir.

- **Tek JVM** — HTTP servisi, CSV yazıcısı ve isteği karşılayan kod aynı süreçte çalışır.
- **İki JVM** — İlk süreç web düğümünü ve ayrı bir Discovery çalışma ortamını barındırır. İkinci süreç listedeki müşterileri seçer. Üç AppRook çalışma ortamı iki uygulama JVM’sine dağılır. Maven bu sayıya dahil değildir.

[Nodes.java](src/test/java/com/approok/examples/watchlist/Nodes.java) gerekli süreçleri başlatır ve kapatır. [WatchlistTest.java](src/test/java/com/approok/examples/watchlist/WatchlistTest.java) gerçek HTTP yanıtını ve diske yazılan CSV’yi önceden belirlenmiş sonuçlarla karşılaştırır. Her yanıttaki süreç numarasını da Java’nın bildirdiği gerçek süreç numarasıyla kontrol eder.

`target/evidence/local/` ve `target/evidence/split/` altında `screen.json`, `report.csv` ve `processes.txt` dosyalarını açın. İlkinde üç süreç numarası aynı olmalı. İkincisinde her iki yanıtı da çağırandan farklı olan ikinci süreç vermeli. Çocuk sürecin kaydı `target/evidence/split/worker.log` dosyasındadır.

## Hatayı bilerek yapın

Projenin bir kopyasında `Watchlist.java` içindeki `10L * drawn >= 9L * limit` satırında `>=` yerine `>` yazın. `mvn test` komutunu tekrar çalıştırın. Her iki kurulumda da C102’nin hem JSON’dan hem CSV’den kaybolduğunu ve iki testin de başarısız olduğunu göreceksiniz. Ardından `>=` karşılaştırmasını geri getirip tekrar çalıştırın.

**Deneyin sınırı** — Veriler sabit ve temsilidir. Ekranın kullandığı HTTP yanıtı sınanır, tarayıcı arayüzü yoktur. CSV yazıcısını test çağırır. Banka entegrasyonları, yetkilendirme, performans ve hata kurtarma kapsam dışındadır.

Örnek yalnızca yerel deneme içindir. HTTP ve TCP bağlantılarında TLS yoktur. Süreç numarası test amacıyla yanıta eklenmiştir. Çalıştırmalarımızda eski istemcilerle uyumluluk uyarısı ve kapanışta `Communication socket connection was closed` içerikli ERROR kayıtları gördük. Sonucu JUnit özeti ve süreç çıkış koduyla birlikte inceleyin. Başlatma hatası olursa önceki çalıştırmadan kalan dosyaları yeni sonucun kanıtı saymayın.
