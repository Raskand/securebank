# Gün 1 Notları: Maven

> Kaynak: [Maven in 5 Minutes](https://maven.apache.org/guides/getting-started/maven-in-five-minutes.html) · 2 Aralık 2026

---

## 1. Soru – Cevap

### Maven nedir?
Java için bir **build aracı** ve **bağımlılık yöneticisi**. Projenin nasıl derleneceğini, test edileceğini,
paketleneceğini ve hangi kütüphanelere ihtiyaç duyduğunu tek bir dosyada (`pom.xml`) tanımlarsın;
gerisini Maven yapar. JS dünyasındaki karşılığı kabaca **npm + package.json + npm scripts**.

### Neden kullanıyoruz?
- **Bağımlılık yönetimi:** Spring, JUnit, Mockito gibi kütüphaneleri `pom.xml`'e yazarsın; Maven
  Maven Central'dan indirir ve classpath'e koyar. Elle `.jar` indirmek yok.
- **Standart proje yapısı:** Her Maven projesi aynı klasör düzenini kullanır; her Java geliştiricisi tanır.
- **Tekrarlanabilir build:** `mvn verify` lokalde ve CI'da (GitHub Actions) aynı adımları çalıştırır.
- **Konvansiyon > konfigürasyon:** Varsayılanlara uyarsan neredeyse hiç ayar yazmazsın.
- Kurumsal / bankacılık projelerinde en yaygın build aracı (alternatifi Gradle).

### Maven lifecycle nedir?
Build'in **sıralı aşamalarının (phase)** tanımı. Bir aşamayı çalıştırınca **ondan önceki tüm aşamalar da
sırayla çalışır.** Örn. `mvn package` → önce validate, compile, test, sonra package.

Maven'da 3 hazır lifecycle var:

| Lifecycle | Ne yapar | Önemli phase'ler |
|---|---|---|
| **default** | Projeyi derler, test eder, paketler, dağıtır | aşağıdaki tablo |
| **clean** | Önceki build çıktısını siler | `clean` (→ `target/` silinir) |
| **site** | Proje dokümantasyon sitesi üretir | `site` |

**default lifecycle'ın ana phase'leri (sırayla):**

| # | Phase | Ne yapar |
|---|---|---|
| 1 | `validate` | Proje yapısı ve gerekli bilgiler doğru mu? |
| 2 | `compile` | `src/main/java` derlenir → `target/classes` |
| 3 | `test` | `src/test/java` derlenir ve unit testler çalışır (paketleme gerektirmez) |
| 4 | `package` | Derlenmiş kod paketlenir → `target/*.jar` |
| 5 | `integration-test` | Entegrasyon testleri çalışır |
| 6 | `verify` | Paketin geçerli ve kalite kriterlerini sağladığı kontrol edilir |
| 7 | `install` | Paket lokal depoya (`~/.m2/repository`) kopyalanır; diğer lokal projeler kullanabilir |
| 8 | `deploy` | Paket uzak depoya (Nexus, Artifactory) gönderilir |

> Komut zinciri örneği: `mvn clean package` → önce **clean** lifecycle'ı, sonra **default**'un package'a kadarki tüm phase'leri.

### Phase, plugin ve goal farkı nedir?
- **Plugin:** İşi yapan araç (ör. `maven-compiler-plugin`, `maven-surefire-plugin`).
- **Goal:** Bir plugin'in tek bir görevi (ör. `compiler:compile`, `surefire:test`, `archetype:generate`).
- **Phase:** Lifecycle'daki bir adım; arkasında ona **bağlı goal'ler** çalışır.
  `compile` phase'i → `compiler:compile` goal'ünü çalıştırır; `test` phase'i → `surefire:test`'i.
- Goal'ü doğrudan da çalıştırabilirsin: `mvn archetype:generate` bir phase değil, plugin:goal çağrısıdır.

### npm ile karşılaştırma

| npm / Node | Maven |
|---|---|
| `package.json` | `pom.xml` |
| npm registry | Maven Central |
| `node_modules/` (proje içinde) | `~/.m2/repository/` (tüm projeler için ortak cache) |
| `npm install` | bağımlılıklar build sırasında otomatik iner; `mvn install` ise **kendi** paketini lokal depoya koyar |
| `npm run build` | `mvn package` |
| `npm test` | `mvn test` |
| `"scripts"` | lifecycle phase'leri + plugin'ler |
| `npx create-…` | `mvn archetype:generate` |
| `dist/` | `target/` |

---

## 2. Maven in 5 Minutes: akış

### Adım 1: Kurulum kontrolü
```bash
mvn --version
```
Maven sürümü, Maven home ve **Java version** görünmeli. (Bizde: Maven 3.10.2, Java 21.)

### Adım 2: Proje oluştur (archetype = proje şablonu)
```bash
mvn archetype:generate \
  -DgroupId=com.mycompany.app \
  -DartifactId=my-app \
  -DarchetypeArtifactId=maven-archetype-quickstart \
  -DarchetypeVersion=1.5 \
  -DinteractiveMode=false
```
| Parametre | Anlamı |
|---|---|
| `groupId` | Organizasyon / paket kökü (ters domain: `com.securebank`) |
| `artifactId` | Projenin adı; oluşan klasörün adı da bu |
| `archetypeArtifactId` | Kullanılacak şablon; `quickstart` = basit Java uygulaması + 1 test |
| `interactiveMode=false` | Soru sormadan oluştur |

İlk çalıştırmada uzun sürer: Maven plugin'leri ve bağımlılıkları indirip `~/.m2`'ye koyar.

### Adım 3: Oluşan yapıya bak
```bash
cd my-app
tree     # veya: find . -type f
```
(Yapı aşağıda, bölüm 3'te.)

### Adım 4: Derle ve paketle
```bash
mvn package
```
Çıktının sonunda `BUILD SUCCESS` ve `target/my-app-1.0-SNAPSHOT.jar` oluşur.
`package` phase'i olduğu için öncesindeki validate → compile → test de çalıştı; testler geçmeseydi jar oluşmazdı.

### Adım 5: Çalıştır
```bash
java -cp target/my-app-1.0-SNAPSHOT.jar com.mycompany.app.App
```
Çıktı: `Hello World!`
`-cp` = classpath; sonrasında `main` metodu olan sınıfın **tam adı** (paket + sınıf).

### Adım 6: Diğer faydalı komutlar
```bash
mvn clean                 # target/ klasörünü sil
mvn clean install         # temizle, test et, paketle, ~/.m2'ye kur
mvn test                  # sadece testler
mvn -DskipTests package   # testleri atlayarak paketle (alışkanlık yapma)
mvn site                  # proje dokümantasyon sitesi (target/site)
mvn dependency:tree       # bağımlılık ağacı (npm ls karşılığı)
```

---

## 3. Standart proje yapısı (Standard Directory Layout)

```
my-app/
├── pom.xml                      ← proje tanımı (package.json)
├── src/
│   ├── main/
│   │   ├── java/                ← uygulama kodu
│   │   │   └── com/mycompany/app/
│   │   │       └── App.java
│   │   └── resources/           ← config dosyaları (application.yml, .properties, SQL); classpath'e kopyalanır
│   └── test/
│       ├── java/                ← test kodu (aynı paket yapısı)
│       │   └── com/mycompany/app/
│       │       └── AppTest.java
│       └── resources/           ← test'e özel config / veri
└── target/                      ← BUILD ÇIKTISI (git'e girmez)
    ├── classes/                 ← derlenmiş .class dosyaları
    ├── test-classes/
    ├── surefire-reports/        ← test raporları
    └── my-app-1.0-SNAPSHOT.jar
```

**Kurallar:**
- Klasör yolu = paket adı: `package com.mycompany.app;` → `src/main/java/com/mycompany/app/`
- Test sınıfı, test ettiği sınıfla **aynı pakette** durur (package-private üyelere erişebilir).
- `target/` her zaman `.gitignore`'da.

---

## 4. pom.xml anatomisi

```xml
<project>
  <modelVersion>4.0.0</modelVersion>

  <!-- GAV koordinatları: projenin dünyadaki benzersiz kimliği -->
  <groupId>com.mycompany.app</groupId>
  <artifactId>my-app</artifactId>
  <version>1.0-SNAPSHOT</version>
  <packaging>jar</packaging>          <!-- jar (varsayılan), war, pom -->

  <properties>
    <maven.compiler.release>17</maven.compiler.release>   <!-- hedef Java sürümü -->
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
  </properties>

  <dependencies>
    <dependency>
      <groupId>org.junit.jupiter</groupId>
      <artifactId>junit-jupiter</artifactId>
      <version>5.x.x</version>
      <scope>test</scope>              <!-- sadece testte kullanılır, jar'a girmez -->
    </dependency>
  </dependencies>

  <build>
    <plugins> <!-- plugin sürümleri ve ayarları --> </plugins>
  </build>
</project>
```

- **GAV** = **G**roupId + **A**rtifactId + **V**ersion. Her kütüphane Maven Central'da bu üçlüyle bulunur.
- **SNAPSHOT:** "geliştirme sürümü, değişebilir" demek. Yayın sürümünde kaldırılır (`1.0.0`).

### Dependency scope'ları

| Scope | Derleme | Test | Çalışma zamanı / pakete girer | Örnek |
|---|---|---|---|---|
| `compile` (varsayılan) | ✅ | ✅ | ✅ | Spring, Jackson |
| `provided` | ✅ | ✅ | ❌ (ortam sağlar) | Lombok, Servlet API |
| `runtime` | ❌ | ✅ | ✅ | JDBC driver (PostgreSQL) |
| `test` | ❌ | ✅ | ❌ | JUnit, Mockito |

---

## 5. SecureBank için notlar

- Modül adı: **`bank-core`**, groupId: **`com.securebank`**.
- `pom.xml`'de **`<maven.compiler.release>17</maven.compiler.release>`**: JDK 21 ile çalışıyoruz, ama
  ilan Java 17 istediği için bytecode 17'yi hedefliyor.
- `~/.m2/repository`: tüm projelerin indirdiği bağımlılıklar burada; silinirse bir sonraki build'de yeniden iner.
- 8. günde Spring Boot ile **Maven Wrapper** gelecek: `./mvnw` → projeye özel Maven sürümü, makinede kurulu
  olmasa bile çalışır (npm'deki sabit `packageManager` sürümüne benzer).
- Locale notu: makine `tr_TR`; teknik metinlerde `toUpperCase(Locale.ROOT)` kullan (Turkish-i sorunu).

### Mülakatta sorulabilecekler (kendine sor)
1. Maven lifecycle nedir? `mvn package` dediğimde hangi phase'ler çalışır?
2. Phase, plugin ve goal arasındaki fark nedir?
3. `mvn install` ile `mvn package` farkı nedir?
4. Dependency scope'ları nelerdir? JUnit neden `test` scope'unda, PostgreSQL driver neden `runtime`?
5. SNAPSHOT sürüm ne demek?
6. İki kütüphane aynı bağımlılığın farklı sürümlerini isterse ne olur? (ipucu: *dependency mediation*, "nearest wins", `dependency:tree`, `<dependencyManagement>`)
