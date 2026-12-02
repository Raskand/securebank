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
Primitive tipler bölüm 6'da, diziler bölüm 7'de, `var` bölüm 8'de, operatörler bölüm 9–10'da,
ifadeler/komutlar/bloklar bölüm 11'de, akış kontrolü bölüm 12'de, `switch` bölüm 13'te, switch expression ve `yield` bölüm 14'te.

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

## 7. Diziler (dev.java · Arrays)

> Kaynak: [dev.java · Creating Arrays in Your Programs](https://dev.java/learn/language/constructs/basics/arrays/)
> Not: Sayfanın kod blokları okunamadı; örnekler Oracle Java Tutorials'daki klasik örneklerden uyarlanmıştır.

### Dizi nedir?
- **Tek bir tipte, sabit sayıda** değer tutan bir **nesnedir** (container object).
- **Uzunluk oluşturulurken belirlenir ve sonra değişmez.**
- Her öğeye **element** denir; elementlere **index** ile erişilir. Index **0'dan** başlar: 6. element → `[5]`.
- İlk gördüğün dizi: `main(String[] args)`.

```
index:    0    1    2    3    4    5    6    7    8    9
       ┌────┬────┬────┬────┬────┬────┬────┬────┬────┬────┐
       │100 │200 │300 │400 │500 │600 │700 │800 │900 │1000│   length = 10
       └────┴────┴────┴────┴────┴────┴────┴────┴────┴────┘
```

### JS ile en büyük fark

| JS `Array` | Java dizisi |
|---|---|
| Boyutu dinamik (`push`, `pop`) | **Boyut sabit**; büyütülemez |
| Farklı tipler karışık olabilir | **Tek tip** (`int[]`, `String[]`) |
| Taşan index → `undefined` | Taşan index → **`ArrayIndexOutOfBoundsException`** (çalışma zamanı hatası) |
| `console.log(arr)` içeriği gösterir | `System.out.println(arr)` **adres benzeri bir şey** basar (`[I@1b6d3586`) → `Arrays.toString(arr)` kullan |
| `arr1 === arr2` referans karşılaştırır | `==` de referans karşılaştırır; içerik için `Arrays.equals(a, b)` |

> Dinamik boyutlu liste gerekiyorsa Java'da `ArrayList` / `List` kullanılır (Gün 03, Collections).

### Bildirme (declare)
```java
int[] anArray;          // ✅ önerilen: köşeli parantez TİPLE birlikte
String[] ibans;
BigDecimal[] amounts;
double[] rates;

int anArray2[];         // ⚠️ çalışır ama ÖNERİLMEZ (parantez isimde)
```
- Tip `tip[]` şeklinde yazılır; **boyut tipin parçası değildir**, parantezler boştur.
- **Bildirmek diziyi OLUŞTURMAZ**; sadece "bu değişken bir `int` dizisi tutacak" der.

### Oluşturma, değer atama, okuma
```java
int[] anArray = new int[10];   // new ile 10 elemanlık yer ayrılır (hepsi 0 ile başlar)

anArray[0] = 100;              // değer atama
anArray[1] = 200;

System.out.println("Index 0: " + anArray[0]);   // okuma → 100
System.out.println(anArray.length);             // 10

// anArray[10] = 5;            // ❌ ArrayIndexOutOfBoundsException (son index 9)
```
- `new` ile oluşturulan dizinin elementleri tipin **varsayılan değeriyle** dolar (`int` → 0, `boolean` → false,
  nesneler → `null`). Bkz. bölüm 6.
- Elemanları tek tek yazmak yerine **döngü** kullanılır (Control Flow konusunda).

**Kısayol: bildir + oluştur + doldur tek satırda**
```java
int[] limits = { 1000, 5000, 10000, 50000 };   // length = 4 (süslü parantezdeki eleman sayısı)
String[] currencies = { "TRY", "USD", "EUR" };
```

### Çok boyutlu diziler
```java
String[][] names = {
    { "Mr. ", "Mrs. ", "Ms. " },
    { "Smith", "Jones" }
};
System.out.println(names[0][0] + names[1][0]);   // Mr. Smith
System.out.println(names[0][2] + names[1][1]);   // Ms. Jones
```
- Dizi bir referanstır, bu yüzden **dizilerin dizisi** olabilir: `String[][]`, her boyut için bir index.
- Java'da 2 boyutlu dizi, C'deki gibi **tek bir bitişik bellek bloğu değildir**; **referanslar dizisidir**.
- Bu yüzden satırların **uzunluğu farklı olabilir** (*ragged / jagged array*). Yukarıda 1. satır 3, 2. satır 2 eleman.

```
names ──► [ ref0 , ref1 ]
             │       └──► [ "Smith", "Jones" ]          length = 2
             └──────────► [ "Mr. ", "Mrs. ", "Ms. " ]   length = 3
```

### `length` özelliği
```java
System.out.println(names.length);      // 2  (satır sayısı)
System.out.println(names[0].length);   // 3
System.out.println(names[1].length);   // 2
```
- Her dizinin yerleşik `length` **alanı** var (metot değil: `length()` değil `length`. `String`'de ise `length()`!).
- Çok boyutlu dizide satırların aynı uzunlukta olduğunu **varsayma**, her satırın `length`'ini oku.

### Dizi kopyalama

**1) `System.arraycopy(kaynak, kaynakBaşlangıç, hedef, hedefBaşlangıç, adet)`**
```java
String[] copyFrom = {
    "Affogato", "Americano", "Cappuccino", "Corretto", "Cortado",
    "Doppio", "Espresso", "Frappucino", "Freddo", "Lungo", "Macchiato",
    "Marocchino", "Ristretto" };

String[] copyTo = new String[7];                 // hedef ÖNCEDEN oluşturulmalı
System.arraycopy(copyFrom, 2, copyTo, 0, 7);     // index 2'den başlayarak 7 eleman
System.out.println(Arrays.toString(copyTo));
// [Cappuccino, Corretto, Cortado, Doppio, Espresso, Frappucino, Freddo]
```

| Parametre | Tip | Anlamı |
|---|---|---|
| `src` | `Object` | Kaynak dizi |
| `srcPos` | `int` | Kaynakta başlangıç index'i |
| `dest` | `Object` | Hedef dizi (önceden oluşturulmuş) |
| `destPos` | `int` | Hedefte başlangıç index'i |
| `length` | `int` | Kopyalanacak eleman sayısı |

**2) `Arrays.copyOfRange(kaynak, başlangıç, bitiş)`**: hedefi **kendisi oluşturur**
```java
String[] copyTo = Arrays.copyOfRange(copyFrom, 2, 9);   // 2 DAHİL, 9 HARİÇ → index 2..8
// "Lungo" (index 9) kopyalanmaz
```
- Başlangıç **dahil (inclusive)**, bitiş **hariç (exclusive)**: JS'teki `arr.slice(2, 9)` ile aynı mantık.
- Primitive diziler için overload'ları var (`int[]`, `double[]` …).

### `java.util.Arrays` yardımcıları

| Metot | Ne yapar | JS karşılığı |
|---|---|---|
| `Arrays.toString(a)` | `[a, b, c]` biçiminde yazı | `JSON.stringify(arr)` / `console.log` |
| `Arrays.equals(a, b)` | İki dizinin **içeriği** eşit mi | elle döngü / lodash `isEqual` |
| `Arrays.fill(a, v)` | Tüm elemanlara aynı değeri ata | `arr.fill(v)` |
| `Arrays.sort(a)` | Artan sırada sırala (sıralı/sequential) | `arr.sort()` |
| `Arrays.parallelSort(a)` | Paralel sırala (Java 8+); çok çekirdekli makinede büyük dizilerde daha hızlı | yok |
| `Arrays.binarySearch(a, key)` | Değerin index'ini bul. **Dizi önce sıralı olmalı** | `arr.indexOf(v)` (o lineer arar) |
| `Arrays.stream(a)` | Diziyi Stream'e çevir (Gün 04) | `arr.map/filter/reduce` zinciri |

```java
int[] amounts = { 500, 100, 300 };
Arrays.sort(amounts);                                   // [100, 300, 500]
int idx = Arrays.binarySearch(amounts, 300);            // 1
int total = Arrays.stream(amounts).sum();               // 900
System.out.println(Arrays.toString(amounts));           // [100, 300, 500]
System.out.println(Arrays.equals(amounts, new int[]{100, 300, 500}));  // true
```

### SecureBank notu
SecureBank'te dizi yerine çoğunlukla **`List<Account>`**, **`Map<String, Account>`** kullanacağız (Gün 03),
çünkü hesap ve işlem sayısı sabit değil. Dizi; sabit kümeler (ör. desteklenen para birimleri) ve
`main(String[] args)` için yeterli.

### Kendine sor
1. Dizinin uzunluğu oluşturulduktan sonra değiştirilebilir mi? Değişken boyut gerekiyorsa ne kullanırsın?
2. `int[] a;` satırı bellekte bir dizi oluşturur mu?
3. `a[a.length]` neye yol açar?
4. `System.out.println(arr)` neden içeriği basmıyor? Doğrusu ne?
5. `System.arraycopy` ile `Arrays.copyOfRange` farkı ne? `copyOfRange`'in bitiş index'i dahil mi?
6. Java'da 2 boyutlu dizinin satırları farklı uzunlukta olabilir mi? Neden?
7. `binarySearch` kullanmadan önce ne yapılmalı?

---

## 8. `var`: yerel değişken tip çıkarımı (dev.java · Using var)

> Kaynak: [dev.java · Using the Var Type Identifier](https://dev.java/learn/language/constructs/basics/using-var/)
> Not: Sayfanın kod blokları okunamadı; örnekler sayfadaki anlatıma göre yazılmıştır. "Sayfada yok"
> işaretli maddeler Java dil spesifikasyonundan (JEP 286 / JEP 323) eklenmiştir.

### `var` nedir?
- **Java 10** ile geldi (*Local Variable Type Inference*).
- Yerel değişkeni **tip yazmadan** bildirirsin; tipi **derleyici, sağdaki değerden çıkarır.**
- **Tip sabittir:** Bir kez çıkarıldıktan sonra değişmez. `var` dinamik tip DEĞİLDİR; Java hâlâ statik tipli.
- Amaç: Tip zaten açıkça belliyken onu tekrar yazmanın getirdiği gereksiz kalabalığı azaltmak.

```java
// Önce
List<String> strings = List.of("TRY", "USD", "EUR");
Map<String, List<Transaction>> byIban = new HashMap<>();

// Sonra
var strings = List.of("TRY", "USD", "EUR");          // tip: List<String>
var byIban = new HashMap<String, List<Transaction>>(); // tip: HashMap<String, List<Transaction>>
```

### JS/TS ile farkı (en çok karıştırılan nokta)

| JS `let x = 5` | TS `let x = 5` | Java `var x = 5;` |
|---|---|---|
| Tip yok; sonra `x = "a"` olur | Tip `number` olarak çıkarılır; `x = "a"` hata | Tip `int` olarak çıkarılır; `x = "a"` **derleme hatası** |

> Java'daki `var`, **TypeScript'in tip çıkarımına** benzer; JS'teki `var`/`let` ile ilgisi yok.

```java
var count = 5;        // int
count = 10;           // ✅ hâlâ int
// count = "on";      // ❌ derleme hatası: incompatible types: String cannot be converted to int
```

### Nerede kullanılabilir?

| Yer | Örnek | Çıkarılan tip |
|---|---|---|
| Metot içindeki local değişken | `var balance = new BigDecimal("100.00");` | `BigDecimal` |
| Constructor içindeki local değişken | `var now = Instant.now();` | `Instant` |
| Initializer blok içindeki local değişken | `{ var x = 1; }` | `int` |
| `for` döngüsü | `for (var i = 0; i < 10; i++)` | `int` |
| Gelişmiş `for` (for-each) | `for (var element : strings)` | `String` |
| try-with-resources | `try (var stream = Files.newInputStream(path))` | `InputStream` |
| Lambda parametreleri (Java 11+, *sayfada yok*) | `(var a, var b) -> a + b` | çıkarım |

```java
var strings = List.of("one", "two", "three");
for (var element : strings) {              // element: String
    System.out.println(element);
}

var path = Path.of("ekstre.txt");           // path: Path
try (var stream = Files.newInputStream(path)) {   // stream: InputStream
    // ...
}
```

**Şart:** Değişkenin bir **ilk değeri (initializer)** olmalı; yoksa derleyici tipi seçemez.

### Nerede KULLANILAMAZ?

| Yer | Geçersiz örnek | Neden |
|---|---|---|
| **Field** (sınıf alanı) | `class Account { var balance = BigDecimal.ZERO; }` | `var` sadece **local** değişkenler için |
| **Metot parametresi** | `void deposit(var amount) { }` | Parametre tipi açık yazılmalı |
| **Constructor parametresi** | `Account(var iban) { }` | Aynı sebep |
| **İlk değersiz bildirim** | `var greetings;` | Çıkaracak değer yok |
| **`null` ile başlatma** | `var greetings = null;` | `null`'ın tipi yok |
| Metot dönüş tipi (*sayfada yok*) | `var getBalance() { }` | Sadece local değişken |
| Dizi kısayol başlatıcısı (*sayfada yok*) | `var arr = { 1, 2, 3 };` | `{ }` tek başına tip taşımaz → `var arr = new int[]{ 1, 2, 3 };` ✅ |

```java
class Account {
    // var balance = BigDecimal.ZERO;   // ❌ field olamaz
    // void deposit(var amount) { }     // ❌ parametre olamaz

    void demo() {
        // var greetings;               // ❌ initializer yok
        // var nothing = null;          // ❌ null'ın tipi yok
        var greetings = "Merhaba";      // ✅ String
    }
}
```

### Bilinmesi iyi olanlar (*sayfada yok*)
- `var` bir **anahtar kelime değil**, **ayrılmış tip adı** (reserved type name): değişken adı olarak
  `var var = 1;` hâlâ derlenir (ama yapma). Sınıf adı olarak kullanılamaz.
- **Diamond tuzağı:** `var list = new ArrayList<>();` → tip `ArrayList<Object>` olur. Generic tipi sağda yaz:
  `var list = new ArrayList<Account>();`
- **Okunabilirlik kuralı:** Tip sağ taraftan **açıkça belli** ise `var` kullan (`new`, `List.of(...)`);
  bir metot dönüşüyse ve tip belli değilse (`var result = service.process();`) açık tip yaz.

### SecureBank notu
Proje Java 17 hedefliyor; `var` serbestçe kullanılabilir. Ama mülakatta ve kod incelemesinde okunabilirlik
önemli: tipin belli olmadığı yerde açık tip yaz. Para alanlarında (`BigDecimal`) tipi görmek faydalı.

### Kendine sor
1. `var` Java'yı dinamik tipli bir dil yapar mı? `var x = 5; x = "a";` ne olur?
2. `var` hangi Java sürümüyle geldi? Nerelerde kullanılamaz (en az 4 yer)?
3. `var x = null;` neden derlenmez?
4. `var list = new ArrayList<>();` ifadesinde `list`'in tipi nedir?
5. `var` bir keyword müdür?

---

## 9. Operatörler (dev.java · Using Operators)

> Kaynak: [dev.java · Using Operators in Your Programs](https://dev.java/learn/language/constructs/basics/using-operators/)
> Not: Sayfanın demo programları (ArithmeticDemo, PrePostDemo, InstanceofDemo, BitDemo …) okunamadı;
> örnekler Oracle Java Tutorials'daki klasik demolardan uyarlanmıştır. "Java'ya özgü tuzaklar" bölümü ektir.

### Öncelik tablosu (yüksekten düşüğe)
Aynı seviyedeki ikili operatörler **soldan sağa**, atama operatörleri **sağdan sola** değerlendirilir.

| # | Kategori | Operatörler |
|---|---|---|
| 1 | Postfix | `expr++` `expr--` |
| 2 | Unary | `++expr` `--expr` `+expr` `-expr` `~` `!` |
| 3 | Çarpımsal | `*` `/` `%` |
| 4 | Toplamsal | `+` `-` |
| 5 | Kaydırma (shift) | `<<` `>>` `>>>` |
| 6 | İlişkisel | `<` `>` `<=` `>=` `instanceof` |
| 7 | Eşitlik | `==` `!=` |
| 8 | Bitwise AND | `&` |
| 9 | Bitwise XOR | `^` |
| 10 | Bitwise OR | `\|` |
| 11 | Mantıksal AND | `&&` |
| 12 | Mantıksal OR | `\|\|` |
| 13 | Ternary | `? :` |
| 14 | Atama | `=` `+=` `-=` `*=` `/=` `%=` `&=` `^=` `\|=` `<<=` `>>=` `>>>=` |

> Emin değilsen **parantez kullan**; okunabilirlik öncelik ezberinden önemli.

### Atama: `=`
Sağdaki değeri soldaki değişkene atar. Nesne **referansları** da atanabilir:
```java
int cadence = 0;
Account a = new Account("TR12...");
Account b = a;          // b ve a AYNI nesneyi gösterir (kopya değil)
```

### Aritmetik operatörler

| Operatör | Anlamı |
|---|---|
| `+` | Toplama; **String birleştirme** |
| `-` | Çıkarma |
| `*` | Çarpma |
| `/` | Bölme |
| `%` | Kalan (mod) |

```java
int result = 1 + 2;     // 3
result = result - 1;    // 2
result = result * 2;    // 4
result = result / 2;    // 2
result = result + 8;    // 10
result = result % 7;    // 3

String firstString = "This is";
String secondString = " a concatenated string.";
String thirdString = firstString + secondString;   // "This is a concatenated string."
```

### Unary (tekli) operatörler

| Operatör | Anlamı |
|---|---|
| `+` | Pozitif değer (yazmasan da sayı pozitiftir) |
| `-` | İşaretini ters çevirir |
| `++` | 1 artırır |
| `--` | 1 azaltır |
| `!` | boolean'ı tersine çevirir |

**Prefix ve postfix farkı (`++x` ve `x++`)**
- İkisi de değişkeni 1 artırır.
- `++x` (prefix) ifade olarak **YENİ** değeri verir; `x++` (postfix) **ESKİ** değeri verir.
- Tek başına (`i++;`) kullanıldığında fark yok; büyük bir ifadenin içinde fark eder.

```java
int i = 3;
i++;
System.out.println(i);      // 4
++i;
System.out.println(i);      // 5
System.out.println(++i);    // 6  → önce artır, sonra kullan
System.out.println(i++);    // 6  → önce kullan, sonra artır
System.out.println(i);      // 7
```

### Eşitlik ve karşılaştırma

| Operatör | Anlamı |
|---|---|
| `==` | Eşit |
| `!=` | Eşit değil |
| `>` `>=` | Büyük, büyük eşit |
| `<` `<=` | Küçük, küçük eşit |

- İki **primitive**'i karşılaştırırken `=` değil `==` kullan.
- JS'teki `===` / `!==` Java'da **yok**; Java'da otomatik tip dönüşümlü "gevşek eşitlik" de yok.

### Koşul (mantıksal) operatörler
- `&&` (VE) ve `||` (VEYA) iki boolean üzerinde çalışır.
- **Short-circuit:** İkinci ifade sadece gerekirse değerlendirilir.

```java
if (account != null && account.isActive()) { ... }   // account null ise isActive() ÇAĞRILMAZ → NPE yok
```

**Ternary `? :`**: `if-else`'in kısa hali. Kısa ve yan etkisiz ifadelerde okunabilirliği artırıyorsa kullan.
```java
String label = balance.signum() >= 0 ? "Alacak" : "Borç";
```

### Tip karşılaştırma: `instanceof`
Bir nesnenin bir sınıfın, alt sınıfın veya bir interface'i uygulayan bir sınıfın örneği olup olmadığını test eder.
```java
class Parent {}
class Child extends Parent implements MyInterface {}
interface MyInterface {}

Parent obj1 = new Parent();
Parent obj2 = new Child();

obj1 instanceof Parent        // true
obj1 instanceof Child         // false
obj1 instanceof MyInterface   // false
obj2 instanceof Parent        // true
obj2 instanceof Child         // true
obj2 instanceof MyInterface   // true
null instanceof Parent        // false  ← null HİÇBİR ŞEYİN örneği değildir
```
> Java 16+ **pattern matching**: `if (obj instanceof Child c) { c.... }`: Gün 02'de.

### Bit ve kaydırma operatörleri (az kullanılır)

| Operatör | Anlamı |
|---|---|
| `~` | Tüm bitleri ters çevirir (`00000000` → `11111111`) |
| `<<` | Sola kaydır |
| `>>` | Sağa kaydır (işaret biti korunur) |
| `>>>` | İşaretsiz sağa kaydır (soldan 0 gelir) |
| `&` | Bitwise AND |
| `^` | Bitwise XOR |
| `\|` | Bitwise OR |

```java
int bitmask = 0x000F;
int val = 0x2222;
System.out.println(val & bitmask);   // 2
System.out.println(1 << 3);          // 8  (1 × 2³)
```

### Birleşik atama operatörleri
`x += 1;` ile `x = x + 1;` aynı sonucu verir. Tam liste: `+=` `-=` `*=` `/=` `%=` `&=` `^=` `|=` `<<=` `>>=` `>>>=`

### Java'ya özgü tuzaklar (JS'ten gelen biri için)

| Durum | Sonuç | Not |
|---|---|---|
| `7 / 2` | `3` | İki `int` → **tam sayı bölmesi**, ondalık atılır. `7 / 2.0` → `3.5` |
| `-7 % 3` | `-1` | Kalanın işareti **soldaki** sayıyla aynı |
| `"1" + 2 + 3` | `"123"` | Soldan sağa: önce String olunca gerisi birleştirme |
| `1 + 2 + "3"` | `"33"` | Önce `1+2=3`, sonra `"3"` ile birleştirme |
| `'a' + 1` | `98` | `char` sayısal tiptir (`int`'e yükselir) |
| `s1 == s2` (String) | **referans** karşılaştırır | İçerik için `s1.equals(s2)` |
| `new BigDecimal("2.0").equals(new BigDecimal("2.00"))` | `false` | `equals` ölçeği (scale) de karşılaştırır → para için `compareTo(...) == 0` |
| `a & b` (boolean) | iki tarafı da değerlendirir | `&&` short-circuit yapar; `&` yapmaz |
| `byte b = 10; b = b + 1;` | ❌ derleme hatası | `b + 1` `int` olur; `b += 1;` ✅ (birleşik atama gizli cast yapar) |

```java
// SecureBank: bakiye karşılaştırma
BigDecimal balance = new BigDecimal("100.00");
BigDecimal amount  = new BigDecimal("100");
balance.equals(amount);               // false  ❌ (scale farklı: 2 vs 0)
balance.compareTo(amount) == 0;       // true   ✅
balance.compareTo(amount) >= 0;       // "bakiye yeterli mi?" kontrolü
```

### Kendine sor
1. `i++` ile `++i` arasındaki fark nedir? `int i = 5; int j = i++ + ++i;` → `j` kaç?
2. `&&` ile `&` arasındaki fark nedir? Short-circuit neden NPE'yi önler?
3. `null instanceof Object` sonucu nedir?
4. `7 / 2` neden `3`'tür? `3.5` almak için ne yaparsın?
5. İki `String`'i neden `==` ile karşılaştırmamalısın?
6. İki `BigDecimal` tutarı neden `equals` yerine `compareTo` ile karşılaştırırız?
7. `byte b = 1; b = b + 1;` neden derlenmez ama `b += 1;` derlenir?

---

## 10. Tüm operatörler: tek bakışta özet (dev.java · Summary of Operators)

> Kaynak: [dev.java · Summary of Operators](https://dev.java/learn/language/constructs/basics/all-operators/)
> Bölüm 9'un hızlı başvuru tablosu. Ayrıntı ve örnekler için bölüm 9.

| Grup | Operatör | Açıklama |
|---|---|---|
| **Atama** | `=` | Değişkene değer atar |
| **Aritmetik** | `+` | Toplama; **String birleştirme** |
| | `-` | Çıkarma |
| | `*` | Çarpma |
| | `/` | Bölme |
| | `%` | Bölümden kalan |
| **Unary** | `+` | Pozitif değer (opsiyonel; sayılar zaten pozitif) |
| | `-` | İşaretini ters çevirir |
| | `++` | 1 artırır |
| | `--` | 1 azaltır |
| | `!` | boolean'ı tersine çevirir |
| **Eşitlik / ilişkisel** | `==` | Eşit mi |
| | `!=` | Eşit değil mi |
| | `>` `>=` | Büyük / büyük eşit mi |
| | `<` `<=` | Küçük / küçük eşit mi |
| **Koşul** | `&&` | Mantıksal VE (short-circuit) |
| | `\|\|` | Mantıksal VEYA (short-circuit) |
| | `?:` | Ternary: `if-then-else` kısaltması |
| **Tip karşılaştırma** | `instanceof` | Nesne belirtilen tipte mi |
| **Bit / kaydırma** | `~` | Tüm bitleri ters çevirir |
| | `<<` | Sola kaydırma |
| | `>>` | Sağa kaydırma (işaret korunur) |
| | `>>>` | İşaretsiz sağa kaydırma (soldan 0) |
| | `&` | Bitwise AND |
| | `^` | Bitwise XOR |
| | `\|` | Bitwise OR |

**Unutma:** `+` iki iş yapar (toplama + String birleştirme); `?:` bir `if-else` kısaltmasıdır.

---

## 11. İfadeler, komutlar ve bloklar (dev.java · Expressions, Statements and Blocks)

> Kaynak: [dev.java · Expressions, Statements and Blocks](https://dev.java/learn/language/constructs/basics/expressions-statements-blocks/)
> Not: Sayfanın kod blokları okunamadı; örnekler Oracle Java Tutorials'daki klasik örneklerden uyarlanmıştır.

**Hiyerarşi:** operatörler **ifadeleri**, ifadeler **komutları**, komutlar **blokları** oluşturur.

```
Blok      {  ...  }                         ← sıfır veya daha fazla komut
 └─ Komut   balance = balance.add(amount);   ← tam bir çalışma birimi (; ile biter)
     └─ İfade  balance.add(amount)            ← tek bir DEĞER üretir
         └─ Operatör / değişken / metot çağrısı
```

### İfade (expression)
**Tanım:** Değişkenler, operatörler ve metot çağrılarından oluşan ve **tek bir değer üreten** yapı.

```java
int cadence = 0;                                   // "cadence = 0" bir ifadedir → değeri int
anArray[0] = 100;                                  // "anArray[0] = 100" → int
System.out.println("Element 1 at index 0: " + anArray[0]);  // "..." + anArray[0] → String

int result = 1 + 2;                                // "1 + 2" → int (3)
if (value1 == value2) {                            // "value1 == value2" → boolean
    System.out.println("value1 == value2");
}
```
- İfadenin **değer tipi**, içindeki öğelere bağlıdır. Atama ifadesi, **sol taraftaki değişkenin tipini** döndürür
  (`cadence = 0` → `int`). Diğer ifadeler `boolean`, `String` vb. döndürebilir.
- **Bileşik ifadeler:** Tipler uyuştuğu sürece küçük ifadeler birleştirilebilir: `1 * 2 * 3`

### Değerlendirme sırası ve parantez
- Çarpmada sıra önemli değil: `x * y * z` her sırada aynı sonuç.
- Karışık işlemlerde sıra **sonucu değiştirir**:

```java
x + y / 100      // belirsiz görünüyor → bölme önce: x + (y / 100)
(x + y) / 100    // ✅ niyet açık: önce toplama
x + (y / 100)    // ✅ niyet açık: önce bölme (ilk satırla aynı)
```
- Parantez yoksa **yüksek öncelikli** operatör önce çalışır (`/`, `+`'dan önce; bkz. bölüm 9 tablo).
- **İyi pratik:** Bileşik ifadelerde **parantezle niyetini göster**: okuması ve bakımı kolaylaşır.

### Kayan nokta (floating point) aritmetiği: "özel bir dünya"
```java
double d = 0.1 + 0.2;
System.out.println(d == 0.3);     // true beklenir ama → false
System.out.println(d);            // 0.30000000000000004
```
- Kayan noktalı toplama ve **yuvarlama** nedeniyle sonuçlar şaşırtıcı olabilir.
- Sonuç: `double`'ları `==` ile karşılaştırma; para için **`BigDecimal`** (bölüm 6 ve 9).

### Komut (statement)
Doğal dildeki **cümle** gibi: tam bir çalışma birimi. Üç türü var:

**1) İfade komutları:** Şu ifadeler sonuna `;` eklenince komut olur:

| Tür | Örnek |
|---|---|
| Atama | `aValue = 8933.234;` |
| Artırma / azaltma | `aValue++;` |
| Metot çağrısı | `System.out.println("Hello World!");` |
| Nesne oluşturma | `Bicycle myBike = new Bicycle();` |

> Her ifade komut olamaz: `1 + 2;` → ❌ derleme hatası *"not a statement"* (JS'te sorun yok, Java'da hata).

**2) Bildirim komutları:** Değişken bildirir: `double aValue = 8933.234;`

**3) Akış kontrol komutları:** `if`, `switch`, `for`, `while`, `break`, `return`…
Komutların çalışma sırasını düzenler; bir sonraki derste (Control Flow).

### Blok (block)
- Dengeli süslü parantezler `{ }` arasındaki **sıfır veya daha fazla** komut.
- Tek bir komutun yazılabildiği **her yere** blok yazılabilir.

```java
class BlockDemo {
    public static void main(String[] args) {
        boolean condition = true;
        if (condition) { // 1. blok başlangıcı
            System.out.println("Condition is true.");
        } // 1. blok sonu
        else { // 2. blok başlangıcı
            System.out.println("Condition is false.");
        } // 2. blok sonu
    }
}
```

**Blok kapsamı (ek):** Blok içinde bildirilen değişken **blok dışında görünmez** (JS'teki `let`/`const` gibi).
```java
if (condition) {
    int fee = 5;
}
// System.out.println(fee);   // ❌ cannot find symbol
```

### Kendine sor
1. İfade, komut ve blok arasındaki fark nedir? Birer örnek ver.
2. `cadence = 0` ifadesinin değeri ve tipi nedir?
3. `x + y / 100` nasıl değerlendirilir? Niyetini nasıl netleştirirsin?
4. `0.1 + 0.2 == 0.3` neden `false`?
5. Hangi ifadeler `;` ile komut olabilir? `1 + 2;` neden derlenmez?
6. Bir blok içinde tanımlanan değişkene blok dışından erişilebilir mi?

---

## 12. Akış kontrolü (dev.java · Control Flow Statements)

> Kaynak: [dev.java · Control Flow Statements](https://dev.java/learn/language/constructs/basics/controlling-flow/)
>
> Not: Sayfanın kod blokları okunamadı. Aşağıdaki örnekler, sayfanın adını verdiği klasik demo'lardan
> (Oracle Java Tutorials: `IfElseDemo`, `WhileDemo`, `BreakDemo` ...) uyarlanmıştır.

Normalde kod yukarıdan aşağı çalışır. Akış kontrol komutları bu sırayı **karar verme**, **döngü** ve **dallanma** ile değiştirir.

| Grup | Komutlar | Ne yapar |
|---|---|---|
| Karar verme | `if-then`, `if-then-else`, `switch` | Koşula göre bir yolu seçer |
| Döngü | `while`, `do-while`, `for`, enhanced `for` | Bloğu tekrar tekrar çalıştırır |
| Dallanma | `break`, `continue`, `return`, `yield` | Akışı başka bir yere atlatır |

### 12.1 `if-then`
Test `true` ise blok çalışır, `false` ise kontrol komutun sonuna atlar.

```java
void applyBrakes() {
    if (isMoving) {          // test
        currentSpeed--;      // "then" kısmı
    }
}
```

Tek komut varsa süslü parantez opsiyoneldir, ama **önerilmez**:
```java
if (isMoving)
    currentSpeed--;
    log("fren");             // ⚠️ girinti yanıltıcı: bu satır HER ZAMAN çalışır
```
Sonradan ikinci satırı eklerken parantezi unutmak yaygın bir hatadır ve **derleyici yakalamaz**. Kural: **her zaman `{}` kullan.**

### 12.2 `if-then-else`
```java
void applyBrakes() {
    if (isMoving) {
        currentSpeed--;
    } else {
        System.err.println("Bisiklet zaten durmuş!");
    }
}
```

**IfElseDemo: not hesaplama**
```java
class IfElseDemo {
    public static void main(String[] args) {
        int testscore = 76;
        char grade;

        if (testscore >= 90) {
            grade = 'A';
        } else if (testscore >= 80) {
            grade = 'B';
        } else if (testscore >= 70) {
            grade = 'C';
        } else if (testscore >= 60) {
            grade = 'D';
        } else {
            grade = 'F';
        }
        System.out.println("Grade = " + grade);   // Grade = C
    }
}
```
76 hem `>= 70` hem `>= 60` koşulunu sağlar. Ama ilk eşleşen koşulun bloğu çalışır, **geri kalan koşullar değerlendirilmez.** Yani **sıra önemlidir**: `>= 60`'ı başa koysaydın herkes D alırdı.

### 12.3 `while` ve `do-while`

| | `while` | `do-while` |
|---|---|---|
| Koşul ne zaman kontrol edilir | Her turdan **önce** | Her turdan **sonra** |
| En az kaç kez çalışır | 0 | **1** |
| Koşul tipi | `boolean` olmalı | `boolean` olmalı |
| Sonunda `;` | Yok | **Var**: `} while (koşul);` |

```java
class WhileDemo {
    public static void main(String[] args) {
        int count = 1;
        while (count < 11) {
            System.out.println("Count is: " + count);
            count++;
        }
    }
}
// Count is: 1 ... Count is: 10
```

```java
class DoWhileDemo {
    public static void main(String[] args) {
        int count = 1;
        do {
            System.out.println("Count is: " + count);
            count++;
        } while (count < 11);
    }
}
```

Fark nerede belli olur? `count = 100` ile başlat: `while` hiçbir şey yazmaz, `do-while` bir kez `Count is: 100` yazar.

Sonsuz döngü:
```java
while (true) {
    // genelde içeride bir break ile çıkılır
}
```

### 12.4 `for`
```java
for (başlatma; bitiş koşulu; artırma) {
    komut(lar)
}
```

| Parça | Ne zaman çalışır | Not |
|---|---|---|
| başlatma | Bir kez, döngü başında | Burada tanımlanan değişken **sadece döngü içinde** görünür |
| bitiş koşulu | Her turdan önce | `false` olunca döngü biter |
| artırma | Her turdan sonra | Artırabilir de, azaltabilir de (`i--`, `i += 2`) |

```java
class ForDemo {
    public static void main(String[] args) {
        for (int i = 1; i < 11; i++) {
            System.out.println("Count is: " + i);
        }
        // System.out.println(i);   // ❌ i burada yok: kapsamı döngüyle sınırlı
    }
}
```
İpucu: `i`, `j`, `k` gibi sayaçları başlatma kısmında tanımla. Ömürleri kısalır, hata ihtimali azalır.

Üç parça da opsiyonel, yani sonsuz döngü şöyle de yazılır:
```java
for ( ; ; ) {
    // ...
}
```

**Enhanced `for` (for-each):** diziler ve Collection'lar üzerinde dolaşır.
```java
class EnhancedForDemo {
    public static void main(String[] args) {
        int[] numbers = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10};
        for (int item : numbers) {
            System.out.println("Count is: " + item);
        }
    }
}
```
Çıktı genel `for` ile aynıdır. Dev.java önerisi: **mümkün olan her yerde enhanced `for` kullan**, daha kısa ve okunaklı. İndekse ihtiyacın varsa (ör. `i`'yi yazdırmak, iki diziyi aynı anda gezmek) klasik `for` kullan.

**JS/TS karşılaştırması**

| Java | JS/TS | Dikkat |
|---|---|---|
| `for (int x : arr)` | `for (const x of arr)` | Java'da `:` kullanılır, `of` değil |
| (yok) | `for (const k in obj)` | Java'da `for-in` yok; Map için `map.entrySet()` üzerinde for-each |
| `list.forEach(x -> ...)` | `arr.forEach(x => ...)` | Lambda'dan `break`/`continue` ile çıkılmaz (JS'te de öyle) |
| `if (x)` sadece `boolean` | `if (x)` truthy/falsy | Java'da `if (count)` **derlenmez**, `if (count != 0)` yaz |

### 12.5 `break`

| Türü | Ne yapar |
|---|---|
| Etiketsiz `break` | En içteki `switch`, `for`, `while` veya `do-while`'ı bitirir |
| Etiketli `break label;` | Etiketi taşıyan **dış** komutu bitirir |

**BreakDemo: dizide 12'yi ara**
```java
class BreakDemo {
    public static void main(String[] args) {
        int[] arrayOfInts = {32, 87, 3, 589, 12, 1076, 2000, 8, 622, 127};
        int searchfor = 12;
        int i;
        boolean foundIt = false;

        for (i = 0; i < arrayOfInts.length; i++) {
            if (arrayOfInts[i] == searchfor) {
                foundIt = true;
                break;                       // bulunca döngüden çık
            }
        }

        if (foundIt) {
            System.out.println("Found " + searchfor + " at index " + i);   // Found 12 at index 4
        } else {
            System.out.println(searchfor + " not in the array");
        }
    }
}
```

**BreakWithLabelDemo: iki boyutlu dizide arama**
```java
class BreakWithLabelDemo {
    public static void main(String[] args) {
        int[][] arrayOfInts = {
            { 32, 87, 3, 589 },
            { 12, 1076, 2000, 8 },
            { 622, 127, 77, 955 }
        };
        int searchfor = 12;
        int i, j = 0;
        boolean foundIt = false;

    search:
        for (i = 0; i < arrayOfInts.length; i++) {
            for (j = 0; j < arrayOfInts[i].length; j++) {
                if (arrayOfInts[i][j] == searchfor) {
                    foundIt = true;
                    break search;            // DIŞ döngüyü bitir
                }
            }
        }

        if (foundIt) {
            System.out.println("Found " + searchfor + " at " + i + ", " + j);   // Found 12 at 1, 0
        } else {
            System.out.println(searchfor + " not in the array");
        }
    }
}
```
⚠️ Etiketli `break` etikete **atlamaz** (`goto` değildir). Etiketli komutu bitirir ve kontrol, o komuttan **hemen sonraki** satıra geçer. JS'te de aynı söz dizimi vardır (`outer: for (...) { break outer; }`).

### 12.6 `continue`
Döngünün **o anki turunun geri kalanını atlar**, sonra koşulu yeniden değerlendirir.

**ContinueDemo: `p` harflerini say**
```java
class ContinueDemo {
    public static void main(String[] args) {
        String searchMe = "peter piper picked a peck of pickled peppers";
        int max = searchMe.length();
        int numPs = 0;

        for (int i = 0; i < max; i++) {
            if (searchMe.charAt(i) != 'p') {
                continue;                    // p değilse bu turu atla
            }
            numPs++;                         // sadece p'lerde çalışır
        }
        System.out.println("Found " + numPs + " p's in the string.");   // Found 9 p's
    }
}
```
`continue`'yu silersen `numPs++` her karakterde çalışır ve sayı yanlış çıkar: dev.java'ya göre 9 yerine 35.

**ContinueWithLabelDemo: alt metin arama**
```java
class ContinueWithLabelDemo {
    public static void main(String[] args) {
        String searchMe = "Look for a substring in me";
        String substring = "sub";
        boolean foundIt = false;
        int max = searchMe.length() - substring.length();

    test:
        for (int i = 0; i <= max; i++) {
            int n = substring.length();
            int j = i;
            int k = 0;
            while (n-- != 0) {
                if (searchMe.charAt(j++) != substring.charAt(k++)) {
                    continue test;           // DIŞ döngünün sonraki turuna geç
                }
            }
            foundIt = true;
            break test;
        }
        System.out.println(foundIt ? "Found it" : "Didn't find it");   // Found it
    }
}
```
(Gerçek hayatta `searchMe.contains("sub")` yazarsın; örnek etiketli `continue`'yu göstermek için.)

### 12.7 `return`
Mevcut metottan çıkar ve kontrolü çağırana döndürür. İki biçimi var:

| Biçim | Nerede | Örnek |
|---|---|---|
| Değer döndüren | Dönüş tipi olan metot | `return ++count;` |
| Değersiz | `void` metot | `return;` |

```java
int nextId() {
    return ++count;        // dönüş tipi int, ifade de int olmalı
}

void withdraw(BigDecimal amount) {
    if (amount.signum() <= 0) {
        return;            // erken çıkış (guard clause)
    }
    // ...
}
```
⚠️ Döndürülen değerin tipi, metodun bildirilen dönüş tipiyle uyuşmalı. Aksi halde derleme hatası.

### 12.8 `yield`
Bir **switch expression**'dan çıkar ve o ifadenin değerini üretir. `yield`'den sonra değer üreten bir ifade gelmelidir, `void` olamaz. (Switch expression'lar bir sonraki derste; burada sadece tadımlık.)

```java
int quarter = switch (month) {
    case 1, 2, 3 -> 1;
    case 4, 5, 6 -> 2;
    default -> {
        System.out.println("Q3/Q4");
        yield month <= 9 ? 3 : 4;     // blok içinden değer döndürmek için yield
    }
};
```

### SecureBank bağlantısı
```java
// Transfer limiti kontrolü: guard clause + return
if (amount.compareTo(dailyLimit) > 0) {
    throw new LimitExceededException();   // ya da return; erken çıkış
}

// Hesap listesinde IBAN arama: enhanced for + break
Account found = null;
for (Account acc : accounts) {
    if (acc.getIban().equals(iban)) {
        found = acc;
        break;
    }
}
```
İleride bu aramayı `accounts.stream().filter(...).findFirst()` ile yazacağız. Mülakatta iki yolu da bilmen beklenir.

### Kendine sor
1. `while` ile `do-while` arasındaki fark ne? `do-while`'ın en az bir kez çalışmasını gerektiren bir senaryo düşün.
2. `for (int i = 0; ...)` içinde tanımlanan `i`'ye döngü dışından erişebilir misin? Neden iyi bir şey bu?
3. Etiketli `break` etikete mi atlar? Kontrol nereye geçer?
4. `ContinueDemo`'da `continue` olmasaydı ne olurdu?
5. `IfElseDemo`'da koşulların sırasını tersine çevirirsen 76 için sonuç ne olur?
6. Java'da `if (list.size())` derlenir mi? JS'teki karşılığı neden çalışır?

---

## 13. `switch` komutu (dev.java · Switch Statement)

> Kaynak: [dev.java · Branching with Switch Statements](https://dev.java/learn/language/constructs/basics/switch-statement/)
>
> Not: Sayfanın kod blokları okunamadı. Örnekler Oracle Java Tutorials'daki `SwitchDemo`,
> `SwitchDemoFallThrough`, `SwitchDemo2` ve `StringSwitchDemo`'dan uyarlanmıştır.

`switch`, Java'daki beş akış kontrol komutundan biridir. Bir **selector** değişkeninin değerine göre birçok yoldan birini seçer.

### 13.1 Yapı
- Gövdeye **switch block** denir.
- İçindeki komutlar bir veya daha fazla `case` etiketi ya da `default` etiketiyle işaretlenir.
- Java selector'ı değerlendirir ve **eşleşen `case`'ten itibaren** tüm komutları çalıştırır.

```java
public class SwitchDemo {
    public static void main(String[] args) {
        int month = 8;
        String monthString;
        switch (month) {
            case 1:  monthString = "January";   break;
            case 2:  monthString = "February";  break;
            case 3:  monthString = "March";     break;
            case 4:  monthString = "April";     break;
            case 5:  monthString = "May";       break;
            case 6:  monthString = "June";      break;
            case 7:  monthString = "July";      break;
            case 8:  monthString = "August";    break;
            case 9:  monthString = "September"; break;
            case 10: monthString = "October";   break;
            case 11: monthString = "November";  break;
            case 12: monthString = "December";  break;
            default: monthString = "Invalid month"; break;
        }
        System.out.println(monthString);   // August
    }
}
```

### 13.2 Hangi tipler selector olabilir?

| ✅ İzin verilen | ❌ İzin verilmeyen |
|---|---|
| `byte`, `short`, `char`, `int` | `boolean` |
| `Byte`, `Short`, `Character`, `Integer` (wrapper) | `long` |
| `enum` tipleri | `float`, `double` |
| `String` (Java 7+) | |

`long` neden yok? `case` etiketleri derleme zamanında sabit olmalı ve klasik `switch` int tabanlı bir atlama tablosuyla derlenir. Para tutarı (`BigDecimal`) zaten hiçbir zaman selector olamaz; aralık kontrolü için `if` kullan.

### 13.3 Fall-through ve `break`
`break`, switch'i bitirir ve kontrol switch bloğundan sonraki satıra geçer. `break` yoksa, eşleşen etiketten sonraki **tüm komutlar sırayla çalışır**, aradaki `case` etiketleri yok sayılır. Buna **fall-through** denir.

Bilinçli fall-through örneği: bir aydan sonraki tüm ayları listeye ekle.
```java
import java.util.ArrayList;
import java.util.List;

public class SwitchDemoFallThrough {
    public static void main(String[] args) {
        List<String> futureMonths = new ArrayList<>();
        int month = 8;

        switch (month) {
            case 1:  futureMonths.add("January");
            case 2:  futureMonths.add("February");
            case 3:  futureMonths.add("March");
            case 4:  futureMonths.add("April");
            case 5:  futureMonths.add("May");
            case 6:  futureMonths.add("June");
            case 7:  futureMonths.add("July");
            case 8:  futureMonths.add("August");
            case 9:  futureMonths.add("September");
            case 10: futureMonths.add("October");
            case 11: futureMonths.add("November");
            case 12: futureMonths.add("December");
                     break;
            default: break;
        }
        System.out.println(futureMonths);   // [August, September, October, November, December]
    }
}
```
Son `break` teknik olarak gereksiz (akış zaten switch'ten çıkar), ama dev.java **koymayı önerir**: sonradan yeni `case` eklendiğinde hatayı önler.

### 13.4 `default` ve çoklu `case` etiketi
- `default`: hiçbir `case` ile eşleşmeyen değerleri yakalar.
- Bir komut birden fazla `case` etiketine hizmet edebilir.

**SwitchDemo2: ayın gün sayısı**
```java
class SwitchDemo2 {
    public static void main(String[] args) {
        int month = 2;
        int year = 2024;
        int numDays = 0;

        switch (month) {
            case 1: case 3: case 5:
            case 7: case 8: case 10:
            case 12:
                numDays = 31;
                break;
            case 4: case 6:
            case 9: case 11:
                numDays = 30;
                break;
            case 2:
                if (((year % 4 == 0) && !(year % 100 == 0)) || (year % 400 == 0)) {
                    numDays = 29;     // artık yıl
                } else {
                    numDays = 28;
                }
                break;
            default:
                System.out.println("Invalid month.");
                break;
        }
        System.out.println("Number of Days = " + numDays);   // Number of Days = 29
    }
}
```

### 13.5 `switch` mi, `if-then-else` mi?

| Durum | Seçim | Neden |
|---|---|---|
| Tek bir değeri sabit değerlerle karşılaştırma (ay, enum, komut adı) | `switch` | Daha okunaklı |
| Aralık testi (`score >= 90`) | `if-else` | `switch` aralık test edemez |
| Genel koşul (`a > b && isActive`) | `if-else` | `switch` sadece tek bir değere bakar |
| `boolean` koşul | `if-else` | `boolean` selector olamaz |
| `long`, `double`, `BigDecimal` | `if-else` | Selector tipi olarak desteklenmez |

`IfElseDemo`'daki not hesaplaması klasik `switch` ile yazılamaz, çünkü aralık testi gerekir.

### 13.6 `String` ile switch (Java 7+)
Eşleştirme, selector ile her etiket arasında **`String.equals()` çağrılmış gibi** çalışır. Büyük/küçük harf duyarlıdır.

```java
import java.util.Locale;

public class StringSwitchDemo {
    public static int getMonthNumber(String month) {
        if (month == null) {
            return 0;                       // null guard: aşağıya bak
        }
        int monthNumber = 0;
        switch (month.toLowerCase(Locale.ROOT)) {   // ⚠️ tr_TR makinede Locale.ROOT şart
            case "january":  monthNumber = 1;  break;
            case "february": monthNumber = 2;  break;
            case "march":    monthNumber = 3;  break;
            // ...
            case "december": monthNumber = 12; break;
            default:         monthNumber = 0;  break;
        }
        return monthNumber;
    }

    public static void main(String[] args) {
        System.out.println(getMonthNumber("August"));   // 8
        System.out.println(getMonthNumber("FEBRUARY")); // 2
    }
}
```
dev.java örneği `toLowerCase()` kullanır. Bizim makinede locale `tr_TR` olduğu için `"MAIL".toLowerCase()` → `"maıl"` (noktasız ı) olur ve `case "mail"` eşleşmez. Bu yüzden **`toLowerCase(Locale.ROOT)`** kullan.

### 13.7 `null` selector
Selector bir nesne olabilir (`String`, `Integer`, enum), yani `null` da olabilir. Klasik `switch`'e `null` gelirse **`NullPointerException`** fırlatır. Selector'ı switch'ten önce `null` için kontrol et.

```java
Integer code = null;
switch (code) {          // 💥 NullPointerException (unboxing)
    case 1: ...
}
```

### 13.8 Bu sayfada olmayan
Arrow syntax (`case X ->`) ve **switch expression** bir sonraki derste ("Branching with Switch Expressions"), bkz. **bölüm 14**.

### JS/TS karşılaştırması

| Konu | Java | JS/TS |
|---|---|---|
| Fall-through | Var, `break` gerekir | Aynı |
| String eşleşme | `equals()` gibi | `===` gibi |
| Selector tipleri | Sınırlı (yukarıdaki tablo) | Her şey |
| `case` etiketi | Derleme zamanı sabiti olmalı | Herhangi bir ifade olabilir |
| `null` selector | `NullPointerException` | Sorun yok, `default`'a düşer |
| Enum `case`'i | `case ACTIVE:` (tip adı yazılmaz) | `case Status.Active:` |
| Kapsam kontrolü | Switch expression'da enum için derleyici eksik `case`'i yakalar | TS'te `never` ile exhaustive check |

### SecureBank bağlantısı
```java
enum AccountStatus { ACTIVE, FROZEN, CLOSED }

String statusMessage(AccountStatus status) {
    switch (status) {                         // status null ise NPE!
        case ACTIVE: return "Hesap aktif";
        case FROZEN: return "Hesap donduruldu";
        case CLOSED: return "Hesap kapatıldı";
        default:     throw new IllegalStateException("Bilinmeyen durum: " + status);
    }
}
```
`case` içinde `return` kullanıldığında `break` gerekmez. Enum'a yeni bir değer eklenirse `default` patlar ve sorunu erken görürsün. Switch expression'da derleyici bunu daha da erken yakalar (sonraki ders).

### Kendine sor
1. `switch` selector'ı hangi tipler olabilir? `long` ve `boolean` neden olamaz?
2. Fall-through nedir? Ne zaman bilinçli kullanılır, ne zaman bug'dır?
3. Son `case`'teki `break` gereksiz olduğu halde neden yazılır?
4. `switch`'e `null` bir `String` gelirse ne olur? Nasıl korunursun?
5. `String` switch'te eşleştirme `==` ile mi `equals` ile mi yapılır?
6. Bakiye eşiğine göre müşteri segmenti (`< 10.000`, `< 100.000`, üstü) belirlemek için `switch` mi `if-else` mi kullanırsın? Neden?

---

## 14. Switch expression ve `yield` (dev.java · Branching with Switch Expressions)

> Kaynak: [dev.java · Branching with Switch Expressions](https://dev.java/learn/language/constructs/basics/switch-expression/)
>
> Not: Sayfanın kod blokları yine okunamadı. Örnekler sayfanın anlattığı senaryolara göre yazıldı
> (JEP 361 ve Oracle dokümantasyonundaki örneklerle aynı yapıda). "Derleyici ne der?" notları
> Java 17 davranışına göredir.

Switch expression **Java 14** ile geldi (JEP 361). Klasik switch komutu kaldırılmadı ve davranışı değişmedi. İkisi yan yana yaşar.

### 14.1 Neden yeni bir switch?
dev.java klasik switch'in üç sorununu sayıyor:

| # | Klasik switch'in sorunu | Switch expression'ın çözümü |
|---|---|---|
| 1 | Fall-through varsayılan davranış: `break` unutulursa bug | `case X ->` sadece kendi sağ tarafını çalıştırır, fall-through yok |
| 2 | Tüm switch bloğu **tek bir kapsam**: bir `case`'te tanımlanan değişken diğerlerinde de "görünür" | Her `->` sağ tarafı kendi bloğu, değişkenler o bloğa yereldir |
| 3 | Switch bir **değer üretemez**, her `case`'te aynı değişkene atama yapılır | Switch bir **ifade (expression)** olur, doğrudan değer döndürür |

Sorun 2'nin örneği:
```java
switch (day) {
    case 1:
        String label = "Pzt";   // kapsam: TÜM switch bloğu
        break;
    case 2:
        String label = "Sal";   // ❌ variable label is already defined
        break;
}
```

### 14.2 Arrow (`->`) söz dizimi
```java
case SABİT1, SABİT2 -> tek ifade;
case SABİT3         -> { blok }
case SABİT4         -> throw new SomeException();
```

| Kural | Açıklama |
|---|---|
| Sağ taraf | Tek bir **ifade**, bir **blok** `{ }` ya da bir **`throw`** olabilir |
| Fall-through | **Yok**: sadece eşleşen etiketin sağ tarafı çalışır, `break` gerekmez |
| Çoklu etiket | `case 1, 7 ->` (virgülle ayrılır), klasikteki `case 1: case 7:` yerine |
| Kapsam | Bloğun içinde tanımlanan değişken o bloğa yereldir |

Arrow söz dizimi **switch komutunda da** kullanılabilir, yani değer üretmesi şart değildir:
```java
switch (day) {
    case SATURDAY, SUNDAY -> System.out.println("Hafta sonu");
    default               -> System.out.println("Hafta içi");
}
```

### 14.3 Değer üretmek: switch'i ifade olarak kullanmak
Klasik yöntem (komut + atama):
```java
int numLetters;
switch (day) {
    case MONDAY: case FRIDAY: case SUNDAY:
        numLetters = 6;
        break;
    case TUESDAY:
        numLetters = 7;
        break;
    case THURSDAY: case SATURDAY:
        numLetters = 8;
        break;
    case WEDNESDAY:
        numLetters = 9;
        break;
    default:
        throw new IllegalStateException("Bilinmeyen gün: " + day);
}
```

Switch expression ile:
```java
int numLetters = switch (day) {
    case MONDAY, FRIDAY, SUNDAY -> 6;
    case TUESDAY                -> 7;
    case THURSDAY, SATURDAY     -> 8;
    case WEDNESDAY              -> 9;
};                                  // ⚠️ ifade olduğu için sonda ; var
```
`numLetters` artık `final` bile yapılabilir: tek atama, her yol bir değer üretiyor. Switch expression bir değerin beklendiği **her yerde** kullanılabilir: atama, `return`, metot argümanı, string birleştirme.

```java
return switch (status) { ... };
System.out.println("Harf: " + switch (day) { case MONDAY -> 6; default -> 0; });
```

### 14.4 `yield`: detaylı

#### Sorun: bloktan nasıl değer döndürülür?
`case X -> ifade;` tek satırlıksa ifadenin değeri switch'in değeri olur. Peki sağ taraf bir **blok** ise (önce log at, sonra hesapla) değer nasıl verilir?

İlk akla gelen `return`:
```java
int code = switch (status) {
    case ACTIVE -> 1;
    default -> {
        log.warn("Beklenmeyen durum");
        return 0;          // ❌ derlenmez
    }
};
```
dev.java'nın vurguladığı nokta: `return` burada **belirsizdir**. Metottan mı çıkılsın, yoksa switch'e değer mi verilsin? Java bu belirsizliği kabul etmez. Switch expression'ın içinden `return` ile metottan çıkmak **yasaktır**. Derleyici: `attempting to return out of a switch expression`.

#### Çözüm: `yield`
```java
int code = switch (status) {
    case ACTIVE -> 1;
    default -> {
        log.warn("Beklenmeyen durum: {}", status);
        yield 0;           // ✅ switch ifadesinin değeri 0 olur, metot devam eder
    }
};
```
`yield değer;` şu anlama gelir: **"Bu switch ifadesinden çık ve değeri bu olsun."** Metottan çıkmaz. Kontrol, switch ifadesinin bittiği yere döner (burada `code`'a atamaya).

#### `yield`, `return` ve `break` karşılaştırması

| | `return` | `break` | `yield` |
|---|---|---|---|
| Neyden çıkar? | **Metottan** | En içteki `switch`/döngüden | **Switch expression**'dan |
| Değer taşır mı? | Dönüş tipi `void` değilse evet | Hayır | **Her zaman** (değersiz `yield;` yok) |
| Switch expression içinde kullanılabilir mi? | ❌ (metottan çıkamazsın) | ❌ (switch expression'dan `break` ile çıkılamaz) | ✅ |
| Switch komutu içinde kullanılabilir mi? | ✅ | ✅ | ❌ `yield outside of switch expression` |
| Java sürümü | 1.0 | 1.0 | 14 |

Kısaca: **switch expression'dan çıkmanın tek yolu bir değer üretmek (`->` ifadesi veya `yield`) ya da exception fırlatmaktır.**

#### `yield`'in kuralları
1. **Sadece switch expression içinde** kullanılır. Değer üretmeyen bir switch komutunda kullanırsan derleme hatası.
2. **Mutlaka bir değer** alır ve bu değer `void` olamaz. `yield;` veya `yield log(...)` (void metot) derlenmez. (dev.java Control Flow sayfası da bunu söyler, bkz. 12.8.)
3. Değerin tipi, switch ifadesinin hedef tipiyle **uyumlu** olmalı. `int x = switch(...) { ... yield "a"; }` derlenmez.
4. Bloğun **her çıkış yolu** ya `yield` ya da `throw` ile bitmeli. Bir yol değersiz biterse: `switch rule completes without providing a value`.
   ```java
   default -> {
       if (amount.signum() > 0) {
           yield "pozitif";
       }
       // ❌ buradan çıkış yok: else durumunda değer üretilmiyor
   }
   ```
   Doğrusu:
   ```java
   default -> {
       if (amount.signum() > 0) {
           yield "pozitif";
       }
       yield "sıfır veya negatif";   // ✅ her yol değer üretiyor
   }
   ```
5. **İç içe switch** varsa `yield` **en içteki** switch expression'a değer verir (iç içe döngüde `break`'in en içtekini bitirmesi gibi).
   ```java
   String s = switch (a) {
       case 1 -> {
           int inner = switch (b) {
               case 1 -> 10;
               default -> { yield 20; }   // iç switch'in değeri
           };
           yield "iç sonuç: " + inner;     // dış switch'in değeri
       }
       default -> "diğer";
   };
   ```
6. `yield` bir **contextual keyword**'dür (bağlama göre anahtar kelime), tam anahtar kelime değildir. Eski kodda `int yield = 5;` gibi bir değişken adı hâlâ derlenir (önerilmez). Ama adı `yield` olan bir metodu **niteliksiz** çağıramazsın: `yield(1);` hata verir, `Thread.yield();` veya `this.yield(1);` yazmalısın.

#### `yield` ne zaman gerekir, ne zaman gerekmez?

| Durum | `yield` gerekir mi? | Örnek |
|---|---|---|
| `case X -> ifade;` (tek ifade) | Hayır, ifadenin değeri otomatik switch'in değeri | `case ACTIVE -> 1;` |
| `case X -> { blok }` | **Evet**, blok değeri `yield` ile verir | `default -> { log(); yield 0; }` |
| `case X -> throw ...;` | Hayır, exception fırlatılır, değer gerekmez | `case CLOSED -> throw new ...;` |
| Klasik `case X:` (iki nokta) + switch **expression** | **Evet**, her değer `yield` ile | aşağıya bak |
| Switch **komutu** (değer üretmiyor) | Hayır, **kullanılamaz** bile | |

#### Klasik `:` söz dizimiyle switch expression
Switch expression, `case L:` biçimiyle de yazılabilir. O zaman **fall-through geri gelir** ve değerler **`yield`** ile döndürülür:
```java
int numLetters = switch (day) {
    case MONDAY:
    case FRIDAY:
    case SUNDAY:
        System.out.println("6 harfli");
        yield 6;                     // break değil yield
    case TUESDAY:
        yield 7;
    default:
        yield day.toString().length();
};
```
Burada `yield`, klasik switch'teki **`break` + atama** ikilisinin yerini alır. Bu biçimde `yield` unutulursa bir sonraki `case`'e **düşülür** (fall-through). O yüzden pratikte **arrow biçimi tercih edilir**.

⚠️ Aynı switch içinde `case A ->` ile `case B:` **karıştırılamaz**. Derleyici: `different case kinds used in the switch`.

#### `yield` neden `return`'den farklı bir kelime?
Java tasarımcıları (JEP 354/361) önce `break değer;` söz dizimini denedi (Java 12–13 preview), sonra `yield` olarak değiştirdi. Sebep: `break`'in döngülerdeki etiketli kullanımıyla (`break search;`) karışıyordu. `break x;` değer mi döndürüyor, `x` etiketine mi çıkıyor? `yield` tek bir anlam taşır: **değer ver.** Mülakatta "Java 12'de bu neydi?" diye sorulursa cevap: `break value` (preview).

#### JS/TS karşılaştırması
JS'te switch bir ifade değildir. Aynı şeyi yapmak için ya IIFE ya da nesne tablosu kullanırsın:
```ts
// TS: switch'ten değer almak için IIFE
const code = (() => {
  switch (status) {
    case "ACTIVE": return 1;
    default:
      console.warn("Beklenmeyen");
      return 0;           // burada return IIFE'den çıkar (Java'daki yield'in işi)
  }
})();
```
Java'daki `yield`, bu IIFE içindeki `return`'ün yaptığı işi yapar ama metottan çıkmaz. Kotlin'deki `when` ifadesine ya da Rust'taki `match`'e daha çok benzer.

### 14.5 Exhaustiveness (kapsayıcılık)

| | Switch **komutu** (klasik) | Switch **expression** |
|---|---|---|
| Her değer bir `case`'e eşleşmek zorunda mı? | Hayır | **Evet**, derleyici kontrol eder |
| Eşleşme yoksa ne olur? | **Sessizce hiçbir şey yapmaz** (bug gizler) | Bu duruma derleme izin vermez |
| `default` | Opsiyonel | Genelde gerekli, ama **enum'un tüm sabitleri** varsa gerekmez |

Neden zorunlu? Bir ifade **her zaman** bir değer üretmek zorundadır. `int x = switch(...)` eşleşme olmazsa `x` ne olurdu?

**Enum ve `default`:**
```java
enum AccountStatus { ACTIVE, FROZEN, CLOSED }

String label = switch (status) {
    case ACTIVE -> "Aktif";
    case FROZEN -> "Dondurulmuş";
    case CLOSED -> "Kapalı";
    // default yok: tüm sabitler kapsandı, derleyici memnun
};
```
`default` yazmamanın faydası: enum'a `PENDING` eklersen bu switch **derleme hatası** verir (`the switch expression does not cover all possible input values`) ve tüm kullanım yerlerini derleyici sana bulur. `default` koysaydın yeni değer sessizce `default`'a düşerdi.

Peki enum başka bir jar'da güncellenip bu kod **yeniden derlenmeden** çalışırsa? Derleyici, enum switch expression'ına görünmez bir `default` ekler. Bu `default` normalde hiç çalışmaz. Yeni sabit gelirse runtime'da exception fırlatır: Java 17'de **`IncompatibleClassChangeError`**, Java 21+'da `MatchException`.

TS karşılığı: discriminated union + `never` ile exhaustive check. Java'da bunu derleyici bedavaya yapar.

### 14.6 `null` selector
Java 17'de switch expression da klasik switch gibi **`null` selector'da `NullPointerException`** fırlatır. dev.java sayfası `null` kabul eden switch'in Java 17'de **preview** olduğunu söyler. Bu özellik (pattern matching for switch ve `case null`) **Java 21'de kalıcı** oldu. Biz Java 17 hedeflediğimiz için **kullanamayız**, null kontrolünü switch'ten önce yap:
```java
if (status == null) {
    throw new IllegalArgumentException("status boş olamaz");
}
String label = switch (status) { ... };
```

### 14.7 Hepsi bir arada: klasik vs yeni

| Özellik | Klasik `case X:` komutu | `case X ->` komutu | `case X ->` expression | `case X:` expression |
|---|---|---|---|---|
| Değer üretir | ❌ | ❌ | ✅ | ✅ |
| Fall-through | ✅ (varsayılan) | ❌ | ❌ | ✅ |
| `break` | ✅ | ✅ (gereksiz) | ❌ | ❌ |
| `yield` | ❌ | ❌ | Sadece blokta | ✅ (zorunlu) |
| Exhaustive olmak zorunda | ❌ | ❌ | ✅ | ✅ |
| Sonda `;` | ❌ | ❌ | ✅ | ✅ |

### SecureBank bağlantısı
```java
// Transfer ücreti: kanal enum'una göre, BigDecimal ile
BigDecimal fee = switch (channel) {
    case INTERNAL -> BigDecimal.ZERO;
    case EFT      -> new BigDecimal("5.00");
    case SWIFT    -> {
        BigDecimal pct = amount.multiply(new BigDecimal("0.001"));
        yield pct.max(new BigDecimal("25.00"));    // en az 25
    }
};
```

```java
// Exception -> HTTP status eşlemesi (ileride @ControllerAdvice'ta)
HttpStatus status = switch (errorCode) {
    case INSUFFICIENT_BALANCE -> HttpStatus.UNPROCESSABLE_ENTITY;
    case ACCOUNT_LOCKED       -> HttpStatus.LOCKED;           // 423
    case DUPLICATE_REQUEST    -> HttpStatus.CONFLICT;         // 409
    case RATE_LIMITED         -> HttpStatus.TOO_MANY_REQUESTS; // 429
};
```
`default` yazmıyoruz: yeni bir hata kodu eklendiğinde derleyici bu eşlemeyi güncellemeyi unutmamızı engeller.

### Kendine sor
1. Switch expression içindeki bir bloktan neden `return` ile değer döndüremezsin? `yield` bu sorunu nasıl çözer?
2. `yield`, `return` ve `break` arasındaki farkı tek cümleyle anlat. Hangisi metottan çıkar?
3. `case X -> 5;` satırında `yield` neden gerekmiyor da `case X -> { ... }` içinde gerekiyor?
4. `yield`'i değer üretmeyen bir switch komutunda kullanırsan ne olur?
5. Enum switch expression'da `default` yazmamak neden bazen **daha güvenli**dir?
6. `case A ->` ile `case B:` aynı switch'te kullanılabilir mi?
7. Java 12–13'te `yield`'in yerinde ne vardı, neden değiştirildi?
8. Java 17'de switch expression'a `null` gelirse ne olur? `case null` kullanabilir miyiz?

---

## 15. SecureBank için notlar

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
