# Mwongozo Kamili: Kutoka AI Studio Hadi Android Studio (Kuondoa Hitilafu Zote)
## Wanyambi Class — Afya na Uzalishaji wa Wanyama (SUZA)

Mwongozo huu unaeleza **hatua kwa hatua** jinsi ya kuhamisha mradi huu kutoka Google AI Studio hadi **Android Studio**, kuepuka kabisa hitilafu ya `"Run gradle init to create a new Gradle build in this directory"`, kusawazisha Gradle, na kutoa APK.

---

## 1. Kwa Nini Hitilafu Hiyo Ilitokea (Na Jinsi Tulivyoitatua)

Kulingana na picha ya skrini yako ya Android Studio:
- Ulipofungua `C:\Users\user\Downloads\classic-group-plus`, Android Studio ilionyesha ujumbe:  
  `Run gradle init to create a new Gradle build in this directory` (kwa kutumia Gradle 9.6.0) na kufungua `.gradle > config.properties` pekee.
- **Sababu kuu 3 zilikuwa:**
  1. **Folda ya Juu (Nested Folder):** Windows unapobofya *Extract All* kwenye faili la ZIP, mara nyingi hutengeneza folda ndani ya folda (mfano: `Downloads\classic-group-plus\classic-group-plus\`). Ulipofungua folda ya nje, haikuwa na `settings.gradle.kts`, `build.gradle.kts`, wala `app/`.
  2. **Kukosekana kwa Gradle Wrapper (`gradlew.bat` / `gradle-wrapper.jar`):** Bila faili hizi, Android Studio ilishindwa kujua itumie **Gradle 9.3.1** na ikakimbilia Gradle 9.6.0. **TAYARI TUMEZITENGENEZA** faili za `gradlew`, `gradlew.bat`, na `gradle/wrapper/gradle-wrapper.jar` ndani ya mradi huu!
  3. **Faili la `debug.keystore`:** Kwenye kompyuta yako baada ya kupakua ZIP, faili la `debug.keystore` linahitaji kuzalishwa kutoka `debug.keystore.base64` ili debug build isikwame. **TAYARI TUMEONGEZA** `prepare-for-android-studio.bat` kufanya kazi hii kwa kubofya mara moja tu!

---

## 2. Mahitaji ya Android Studio (Prerequisites)

Hakikisha kompyuta yako ina:
1. **Android Studio**: Toleo la kisasa (Ladybug / Meerkat / Narwhal au jipya zaidi — linakuja na **JDK 21 `jbr`** tayari).
2. **Java Development Kit (JDK)**: **JDK 21** (au tumia `jbr` / Embedded JDK iliyopo ndani ya `C:\Program Files\Android\Android Studio\jbr`). *Usitumie JDK 8 au JDK 11.*
3. **Android SDK (kupitia SDK Manager):**
   - **Android SDK Platform 36** (`compileSdk = 36`, `targetSdk = 36`)
   - **Android SDK Build-Tools 36.x**
   - `minSdk = 24` (inafanya kazi kwenye simu kuanzia Android 7.0 na kuendelea).
4. **Muunganisho wa Intaneti** wakati wa Gradle Sync ya mara ya kwanza.

---

## 3. Hatua Kamili za Kuhamisha Kutoka AI Studio Kwenda Android Studio

### Hatua ya 1: Pakua Mradi Mpya Kutoka AI Studio
1. Kwenye AI Studio Build, bofya **Settings / Export** (juu kulia/kushoto) kisha chagua **Download as ZIP**.
2. Nenda kwenye folda ya **Downloads** kwenye kompyuta yako (mfano `C:\Users\user\Downloads`).
3. **MUHIMU:** Futa au usichanganye na folda ya zamani ya `classic-group-plus` iliyokuwa na hitilafu. Tengeneza folda mpya safi mfano `C:\AndroidProjects\WanyambiClass`.
4. Fungua faili ulilopakua la `.zip` (Extract All) ndani ya `C:\AndroidProjects\WanyambiClass`.

### Hatua ya 2: Tambua Folda Sahihi Yenye `settings.gradle.kts`
Kabla ya kufungua Android Studio, fungua File Explorer ya Windows na uhakikishe kuwa ndani ya folda utakayoifungua unaona mafaili haya moja kwa moja:
- `settings.gradle.kts`
- `build.gradle.kts`
- `gradlew.bat`
- `gradle.properties`
- `debug.keystore.base64`
- `prepare-for-android-studio.bat`
- Folda ya `app`
- Folda ya `gradle`

*(Kama unaona folda nyingine moja tu ndani yake, fungua hiyo ya ndani hadi uyaone mafaili hayo yote hapo juu!)*

### Hatua ya 3: Endesha `prepare-for-android-studio.bat` (Kwa Windows)
1. Ndani ya folda hiyo yenye `settings.gradle.kts`, **bofya mara mbili (Double-Click)** faili la **`prepare-for-android-studio.bat`**.
2. Skripti hii itakagua moja kwa moja:
   - Kama folda ina `settings.gradle.kts` (kama iko ndani ya folda nyingine, itakwambia njia kamili!).
   - Itatengeneza **`debug.keystore`** kiotomatiki kutoka `debug.keystore.base64` ili *Debug Build* isikatae.
   - Itajaribu `gradlew.bat --version` kuthibitisha **Gradle 9.3.1** iko tayari.

### Hatua ya 4: Fungua Kwenye Android Studio kwa Usahihi
1. Fungua **Android Studio**.
2. Kwenye mradi uliokuwa na hitilafu awali, bofya **File > Close Project** ili urudi kwenye skrini ya mwanzo (*Welcome to Android Studio*).
3. Bofya **Open**.
4. Chagua **ile folda hasa yenye `settings.gradle.kts` na `gradlew.bat`** (mfano `C:\AndroidProjects\WanyambiClass\...`) kisha bofya **OK**.
5. Kama ikiuliza *"Trust and Open Project?"*, bofya **Trust Project**.

### Hatua ya 5: Kagua Mipangilio ya Gradle & JDK Ndani ya Android Studio
Nenda **File > Settings** (au `Ctrl + Alt + S`) > **Build, Execution, Deployment > Build Tools > Gradle**:
1. **Use Gradle from:** Chagua **`'gradle-wrapper.properties' file`** (hii itatumia **Gradle 9.3.1** badala ya 9.6.0!).
2. **Gradle JDK:** Chagua **`jbr-21`** (*JetBrains Runtime 21*, au `JDK 21`). Usichague JDK 17 ikiwa inaonyesha hitilafu, au tumia `jbr-21` iliyopo kwenye `C:\Program Files\Android\Android Studio\jbr`.
3. Bofya **Apply** kisha **OK**.
4. Bofya **File > Sync Project with Gradle Files** (ikoni ya tembo).

---

## 4. Kujenga na Kutoa APK (Run au Build APK)

Baada ya **Gradle Sync** kukamilika bila alama nyekundu:
- **Kujaribu kwenye Simu au Emulator:**
  1. Unganisha simu yako kwa kebo ya USB (washa *USB Debugging*) au chagua Emulator juu.
  2. Bofya kitufe cha kijani cha **Run 'app'** (`Shift + F10`).
- **Kutoa Faili la APK la Kusambaza kwa Wanafunzi:**
  - **Debug APK (Haraka kwa majaribio):** Nenda **Build > Build App Bundle(s) / APK(s) > Build APK(s)**. Faili litapatikana kwenye `app\build\outputs\apk\debug\app-debug.apk`.
  - **Signed Release APK (Kwa usambazaji rasmi / Play Store):** Nenda **Build > Generate Signed App Bundle / APK...**, chagua **APK**, tengeneza au chagua Keystore yako ya *release*, kisha chagua **release**.

---

## 5. Maelezo ya Firebase na Programu
- **App Name:** `Wanyambi Class`
- **Namespace:** `com.example`
- **Application ID (Package Name kwenye Firebase):** `com.aistudio.classroomhub.vpxk`
- **Faili la Firebase:** `app/google-services.json` tayari lipo ndani ya mradi. Ukibadilisha Firebase project, pakua `google-services.json` ukiweka package name `com.aistudio.classroomhub.vpxk`.

---

## 6. Utatuzi wa Hitilafu za Kawaida (Troubleshooting)

1. **`Directory '...' does not contain a Gradle build` / `Run gradle init`:**
   - Umefungua folda ya nje isiyo na `settings.gradle.kts`. Funga mradi (**File > Close Project**) kisha fungua folda ya ndani ambayo ina `settings.gradle.kts`, `gradlew.bat`, na `app\`.
2. **`Keystore file '...\debug.keystore' not found for signing config 'debugConfig'`:**
   - Hujaendesha `prepare-for-android-studio.bat`. Double-click faili hilo ndani ya folda ya mradi ili litengeneze `debug.keystore` kutoka `debug.keystore.base64`.
3. **`Installed Build Tools revision ... is corrupted` au `SDK Platform 36 not found`:**
   - Fungua **Tools > SDK Manager** ndani ya Android Studio, weka tiki kwenye **Android API 36** (au API ya juu zaidi inayoonekana), bofya **Apply** kupakua, kisha fanya **Sync Project with Gradle Files** tena.
4. **Hitilafu ya Cache ya Zamani:**
   - Bofya **File > Invalidate Caches... > Invalidate and Restart**.
