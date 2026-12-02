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

## 5. Java'da değişkenler (dev.java · Variables)

> Kaynak: [dev.java · Variables](https://dev.java/learn/language/constructs/basics/variables/)

### Değişken türleri

| Tür | Nerede tanımlanır | Kaç kopya / kapsam | Örnek |
|---|---|---|---|
| **Instance variable** (non-static field) | Sınıf gövdesinde, `static` **olmadan** | Her nesnenin **kendi** kopyası; nesnenin durumu (state) | `private BigDecimal balance;` |
| **Class variable** (static field) | Sınıf gövdesinde, `static` **ile** | Sınıfın **tek** kopyası, tüm nesneler paylaşır | `static int accountCount = 0;` |
| **Local variable** | Metot gövdesinin `{ }` içinde | Sadece o metot/blok içinde görünür; özel bir anahtar kelimesi yok, **yeri** onu local yapar | `int count = 0;` |
| **Parameter** | Metot / constructor / `catch` imzasında | Çağrıda dışarıdan gelen değer; **field değil, variable** sayılır | `main(String[] args)`, `deposit(BigDecimal amount)` |

- `static final` = değişmeyen sabit: `static final int MAX_DAILY_TRANSFERS = 10;`
- **Member:** Bir sınıfın field'ları, metotları ve iç tipleri birlikte "member" olarak anılır.
- **Terim notu:** "Field" ile "variable" sık karıştırılır. Pratikte **field** = sınıf seviyesindeki değişken
  (instance veya static); **variable** = hepsini kapsayan genel terim.

### JS/TS ile farkı

| JS / TS | Java |
|---|---|
| `class` alanı her nesneye ait (`this.balance`) | Instance field: aynı mantık |
| `static count = 0` | `static int count = 0;`: aynı mantık, tek kopya |
| `const MAX = 10` (modül sabiti) | `static final int MAX = 10;` (sınıf sabiti) |
| `let x = 0` (blok kapsamlı) | `int x = 0;` (local, blok kapsamlı); tip **zorunlu** (veya `var`) |
| Tip opsiyonel (TS) | Tip **her zaman** var: derleyici kontrol eder |

### İsimlendirme kuralları (zorunlu)
- **Büyük/küçük harf duyarlı:** `balance` ≠ `Balance`.
- Harf, rakam, `$` ve `_` içerebilir; **boşluk olamaz**; **rakamla başlayamaz**.
- Java anahtar kelimeleri (`class`, `int`, `static`, `new` …) isim olamaz.

### İsimlendirme konvansiyonları (zorunlu değil ama herkes uyar)
- **Harfle başla.** `_` ile başlamak önerilmez; `$` hiç kullanılmaz (araçların ürettiği kodda görürsün).
- **Açık ve tam kelimeler:** `s` değil `speed`; `amt` değil `amount`.
- **camelCase:** tek kelime küçük harf (`balance`), çok kelimede sonrakiler büyük harfle başlar (`currentBalance`, `dailyLimit`).
- **Sabitler:** BÜYÜK_HARF_ALT_ÇİZGİ (`MAX_DAILY_LIMIT`).
- (Hatırlatma) Sınıflar **PascalCase** (`Account`), paketler küçük harf (`com.securebank`).

### SecureBank'ten örnek

```java
import java.math.BigDecimal;

public class Account {
    private static final BigDecimal MIN_BALANCE = BigDecimal.ZERO; // class variable + sabit
    private static int accountCount = 0;                            // class variable (tek kopya)

    private final String iban;       // instance variable
    private BigDecimal balance;      // instance variable (nesnenin durumu)

    public Account(String iban) {    // iban → parameter
        this.iban = iban;
        this.balance = BigDecimal.ZERO;
        accountCount++;
    }

    public void withdraw(BigDecimal amount) {              // amount → parameter
        BigDecimal newBalance = balance.subtract(amount);  // newBalance → local variable
        if (newBalance.compareTo(MIN_BALANCE) < 0) {
            throw new IllegalArgumentException("Yetersiz bakiye");
        }
        balance = newBalance;
    }
}
```

### Bu sayfada olmayan, sıradaki konular
Primitive tipler bir sonraki bölümde (6). Diziler (array) ve `var` ayrı derslerde anlatılıyor:
dev.java'da Language Basics altında "Arrays" ve "Local Variable Type Inference". Okuyunca bu dosyaya ekleriz.

### Kendine sor
1. Instance variable ile static variable farkı ne? `accountCount` neden static?
2. Parametre bir field mıdır?
3. Bir local variable'a metot dışından erişilebilir mi? Neden?
4. `MAX_DAILY_LIMIT` ile `maxDailyLimit` isimlendirmesi ne anlatır?

---

## 6. Primitive tipler (dev.java · Primitive Types)

> Kaynak: [dev.java · Creating Primitive Type Variables](https://dev.java/learn/language/constructs/basics/primitive-types/)
> Not: Sayfanın kod blokları okunamadı; aşağıdaki kod örnekleri Oracle Java Tutorials'daki klasik örneklerdir
> ve SecureBank'e uyarlanmıştır.

Primitive tipler dilin içinde tanımlıdır ve **ayrılmış anahtar kelimelerle** adlandırılır (`int`, `double` …).
Bir primitive değer başka bir primitive değerle **durum paylaşmaz** (referans değil, değerin kendisi).

```java
int gear = 1;            // primitive: new yok, değer doğrudan atanır
boolean active = true;
char currency = '₺';
```

### 8 primitive tip

| Tip | Boyut | Aralık | Ne zaman |
|---|---|---|---|
| `byte` | 8 bit, işaretli | -128 … 127 | Büyük dizilerde bellek tasarrufu; dar aralık niyeti de belgeler |
| `short` | 16 bit, işaretli | -32.768 … 32.767 | `byte` ile aynı gerekçe |
| `int` | 32 bit, işaretli | -2³¹ … 2³¹-1 (≈ ±2,1 milyar) | **Varsayılan tam sayı tipi** |
| `long` | 64 bit, işaretli | -2⁶³ … 2⁶³-1 | `int` yetmediğinde; literal'i `L` ile biter |
| `float` | 32 bit IEEE 754 | (JLS §4.2.3) | Büyük ondalık dizilerinde bellek için. **Para için ASLA** |
| `double` | 64 bit IEEE 754 | (JLS §4.2.3) | **Varsayılan ondalık tipi**. **Para için ASLA** |
| `boolean` | tanımsız (1 bitlik bilgi) | `true` / `false` | Bayraklar (flag) |
| `char` | 16 bit Unicode | `'\u0000'` (0) … `'￿'` (65.535) | Tek bir UTF-16 karakteri |

- **İşaretsiz (unsigned) kullanım (Java 8+):** `int` 0…2³²-1, `long` 0…2⁶⁴-1 aralığını temsil edebilir;
  `Integer.compareUnsigned()`, `Long.compareUnsigned()`, `Long.divideUnsigned()` gibi yardımcılarla.
- **JS farkı:** JS'te tek bir `number` (64 bit double) var; Java'da 8 ayrı tip var ve tip **sabit**.
  `int` taşar (overflow) ve **hata vermez**: `Integer.MAX_VALUE + 1` → `-2147483648`.

### Neden para için `double` kullanılmaz?

```java
System.out.println(0.1 + 0.2);                        // 0.30000000000000004  ❌
System.out.println(new BigDecimal("0.1")
        .add(new BigDecimal("0.2")));                 // 0.3                  ✅
```
`float`/`double` ikili (binary) kayan noktalıdır; 0.1 gibi değerleri tam temsil edemez.
SecureBank'te tutarlar **`BigDecimal`** (String constructor'ıyla) tutulur.

### `String` primitive değildir
- Çift tırnak içindeki metin otomatik olarak bir **`String` nesnesi** oluşturur: `String iban = "TR12...";`
- `String` **immutable**'dır: oluşturulduktan sonra değeri değişmez (her "değişiklik" yeni nesne üretir).
- Dil `String`'e özel destek verdiği için primitive gibi görünür, ama aslında bir **sınıftır**.

### Varsayılan değerler

| Tip | Varsayılan (sadece **field**'lar için) |
|---|---|
| `byte`, `short`, `int` | `0` |
| `long` | `0L` |
| `float` | `0.0f` |
| `double` | `0.0d` |
| `char` | `'\u0000'` |
| `boolean` | `false` |
| `String` ve tüm nesneler | `null` |

- Bu varsayılanlara **güvenmek kötü stil** sayılır; field'ları açıkça başlat.
- **Local değişkenlerin varsayılanı YOKTUR:** atanmamış bir local'i okumak **derleme hatası**dır.

```java
class Account {
    int transferCount;          // field → varsayılan 0
    String ownerName;           // field → varsayılan null

    void demo() {
        int x;
        // System.out.println(x);   // ❌ derleme hatası: variable x might not have been initialized
        x = 5;
        System.out.println(x);      // ✅
    }
}
```

### Literal'ler
Literal = kaynak kodda doğrudan yazılan sabit değer. Primitive'ler `new` ile oluşturulmaz, literal doğrudan atanır.

**Tam sayı literal'leri**
- `L` (veya `l`) ile bitiyorsa `long`, değilse `int`. **Büyük `L` kullan**: küçük `l`, `1`'e benziyor.
- `byte`, `short`, `int`, `long` değerleri `int` literal'den oluşturulabilir; `int` aralığını aşan değerler için `long` literal gerekir.

| Sayı sistemi | Taban | Ön ek | Örnek (26) |
|---|---|---|---|
| Decimal | 10 | yok | `26` |
| Hexadecimal | 16 | `0x` | `0x1a` |
| Binary | 2 | `0b` (Java 7+) | `0b11010` |

```java
int decVal = 26;
int hexVal = 0x1a;          // 26
int binVal = 0b11010;       // 26
long big   = 3_000_000_000L; // int aralığını aşıyor → L zorunlu
// long bad = 3000000000;    // ❌ derleme hatası: integer number too large
```

**Ondalık (floating-point) literal'ler**

| Son ek | Anlamı |
|---|---|
| `F` / `f` | 32 bit `float` |
| `D` / `d` | 64 bit `double` (varsayılan, genelde yazılmaz) |
| `E` / `e` | Bilimsel gösterim (×10ⁿ) |

```java
double d1 = 123.4;
double d2 = 1.234e2;        // 123.4, bilimsel gösterim
float  f1 = 123.4f;         // f olmadan ❌ derleme hatası (double → float daraltma)
```

**`char` ve `String` literal'leri**
- `char` → **tek tırnak** `'A'`; `String` → **çift tırnak** `"A"`. (JS'teki gibi ikisi aynı değil!)
- Her Unicode (UTF-16) karakter yazılabilir; alternatif olarak `\uXXXX` kaçışı:
  `'Ĉ'` → Ĉ, `"Sí Señor"` → "Sí Señor".

| Kaçış dizisi | Anlamı |
|---|---|
| `\b` | Backspace |
| `\t` | Tab |
| `\n` | Satır sonu (line feed) |
| `\f` | Form feed |
| `\r` | Satır başı (carriage return) |
| `\"` | Çift tırnak |
| `\'` | Tek tırnak |
| `\\` | Ters bölü |

**`null` literal'i**
- Her **referans tipine** atanabilir, **primitive'lere atanamaz**: `String s = null;` ✅, `int i = null;` ❌
- "Nesne yok" anlamında kullanılır; null olup olmadığını kontrol etmek dışında yapılabilecek pek bir şey yok.
  (JS'teki `null`/`undefined` ikiliği Java'da yok; sadece `null` var.)

**Class literal'i**
- Tip adının sonuna `.class` eklenir: `String.class`, `Account.class`
- Değeri, o tipi temsil eden bir `Class` nesnesidir (reflection, Spring, Mockito'da sık görülür: `mock(AccountRepository.class)`).

### Sayısal literal'lerde alt çizgi `_` (Java 7+)
Rakamların **arasına** istediğin kadar `_` koyabilirsin; binlik ayırıcı gibi okunabilirliği artırır.

```java
long creditCardNumber = 1234_5678_9012_3456L;
long dailyLimitKurus  = 5_000_000L;          // 50.000,00 TL (kuruş cinsinden)
float pi              = 3.14_15F;
long hexBytes         = 0xFF_EC_DE_5E;
long maxLong          = 0x7fff_ffff_ffff_ffffL;
byte nybbles          = 0b0010_0101;
```

**Kurallar:** Alt çizgi sadece **iki rakamın arasına** konabilir. Şuralara **konamaz**:

| Yasak yer | Geçersiz örnek | Geçerli hali |
|---|---|---|
| Sayının başı | `_52` (bu bir değişken adı olur) | `52` |
| Sayının sonu | `52_` | `52` |
| Ondalık noktanın yanı | `3_.1415F`, `3._1415F` | `3.14_15F` |
| `L` / `F` son ekinden önce | `999_99_9999_L` | `999_99_9999L` |
| `0x` / `0b` ön ekinin içi veya hemen sonrası | `0_x52`, `0x_52` | `0x5_2` |

### Kendine sor
1. Java'da kaç primitive tip var? `String` neden bunlardan biri değil?
2. Para için neden `double` kullanmıyoruz? Alternatifi ne?
3. `int` taşarsa ne olur? `Integer.MAX_VALUE + 1` kaçtır?
4. Atanmamış bir field ile atanmamış bir local değişken arasındaki fark nedir?
5. `float f = 1.5;` neden derlenmez?
6. `'A'` ile `"A"` arasındaki fark nedir?

---

## 7. SecureBank için notlar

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
