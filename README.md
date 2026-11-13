# Wanyambi Class — Mfumo wa Kidijitali wa Afya na Uzalishaji wa Wanyama (SUZA)

Mfumo rasmi, thabiti na wenye ulinzi wa hali ya juu wa usimamizi wa darasa, nyenzo za masomo, ratiba, mikutano ya mtandaoni, na majadiliano ya kitaaluma kwa wanafunzi wa stashahada na shahada ya **Afya na Uzalishaji wa Wanyama (Animal Health and Production)** katika **State University of Zanzibar (SUZA)**.

---

## 🛡️ Sifa Kuu za Usalama na Usanifu (Zero-Trust Security Architecture)

1. **Uthibitishaji Salama Bila Manenosiri Magumu (Zero Hardcoded Credentials):**
   - Hakuna nenosiri, PIN, au passcode iliyowekwa ndani ya kodi ya mfumo wala ndani ya hifadhidata ya kifaa.
   - Uthibitishaji wote unafanywa na seva kupitia **Firebase Authentication** (Barua Pepe na Nenosiri lenye angalau herufi 8).
   - Usimamizi wa mamlaka (Super Admin na Admin) unathibitishwa kupitia **Firebase Custom Claims** (`superadmin: true`, `admin: true`) na sheria za seva (Firestore & Storage Security Rules).

2. **Ulinzi wa Kifaa Kimoja (Single Device Lock & Binding):**
   - Kila mtumiaji anaposajiliwa au kuingia kwa mara ya kwanza, kitambulisho cha kipekee cha kifaa (`device_id` - UUID ya siri) kinazalishwa na kuhifadhiwa ndani ya **Android Keystore** kupitia `EncryptedSharedPreferences`.
   - Firestore inafungamanisha akaunti na kifaa hicho. Kuingia kwenye simu nyingine bila idhini ya Msimamizi Mkuu kunazuiwa moja kwa moja (`DEVICE_NOT_ALLOWED`).
   - Msimamizi Mkuu ana uwezo wa kuweka upya kifaa (`resetDevice`) pale mwanafunzi anapopoteza au kubadilisha simu.

3. **Usimamizi wa Idhini ya Akaunti (Pending Approval Flow):**
   - Mwanafunzi mpya akijisajili, akaunti yake inapata hadhi ya `status = "pending"` na anatumiwa kiungo cha kuthibitisha barua pepe yake.
   - Ufikiaji wa masomo na data za ndani unazuiwa hadi Msimamizi Mkuu atakapoidhinisha akaunti hiyo (`status = "approved"`).

4. **Ujumbe Salama wa Kuingia (Generic Login Errors):**
   - Mfumo unatoa ujumbe wa jumla: *"Barua pepe au nenosiri si sahihi."* bila kufichua kama barua pepe ipo au haipo, ili kuzuia mashambulizi ya kubahatisha (Account Enumeration Prevention).

5. **Kuzuia Kunakili na Kuvujisha Maudhui (Anti-Leak & Anti-Copy):**
   - `WindowManager.LayoutParams.FLAG_SECURE` imewashwa kwenye `MainActivity` kuzuia screenshot na screen recording.
   - Nyaraka na video zinalindwa kwa alama ya mtiririko ya barua pepe ya mwanafunzi aliyefungua (`StudentWatermarkOverlay`).
   - Maudhui ya ndani yaliyopakuliwa nje ya mtandao yanasimbwa kwa **AES-256-GCM** kupitia `EncryptedFileStorage`.
   - Mtumiaji akitoka kwenye mfumo (logout), hifadhi yote ya faili zilizosimbwa inafutwa mara moja (`wipeAllCache`).

6. **Maudhui ya Siri ya Wakufunzi (Faculty-Restricted Materials):**
   - Nyaraka kama Marking Schemes na ripoti za mitihani zina alama ya `visibility = "faculty"`. Sheria za seva za Firestore na Storage zinazuia kabisa wanafunzi kuzisoma au kuzipakua.

---

## 📚 Mtaala wa Masomo (Animal Health & Production - Miaka 3, Mihula 6)

Mfumo una jumla ya masomo **20** ya lazima yaliyogawanywa katika miaka 3 ya masomo:

### Mwaka 1
- **Muhula wa 1 (Y1S1):**
  - `AHP 101` — Gross Animal Anatomy (Dkt. Mlinga, Credits 4)
  - `AHP 102` — Animal Physiology & Homeostasis (Dkt. Mwambingu, Credits 4)
  - `AHP 103` — General Animal Husbandry & Handling (Mwl. Chande, Credits 3)
  - `AHP 104` — Biochemistry & Cellular Biology for Animal Health (Dkt. Kessy, Credits 3)
- **Muhula wa 2 (Y1S2):**
  - `AHP 105` — Veterinary Microbiology & Immunology (Prof. Lyimo, Credits 4)
  - `AHP 106` — Veterinary Parasitology & Entomology (Dkt. Hassan, Credits 4)
  - `AHP 107` — Animal Nutrition & Pasture Management (Eng. Baraka, Credits 4)
  - `AHP 108` — Forage Agronomy & Feed Processing (Bi. Fatma, Credits 3)

### Mwaka 2
- **Muhula wa 1 (Y2S1):**
  - `AHP 201` — General Veterinary Pathology & Necropsy (Prof. Kimaro, Credits 4)
  - `AHP 202` — Veterinary Pharmacology & Toxicology (Dkt. Mwangi, Credits 4)
  - `AHP 203` — Dairy Cattle Production & Milk Hygiene (Bi. Joyce, Credits 3)
- **Muhula wa 2 (Y2S2):**
  - `AHP 204` — Beef Cattle, Sheep & Goat Production (Dkt. Juma, Credits 4)
  - `AHP 205` — Poultry & Swine Production (Mwl. Rashid, Credits 3)
  - `AHP 206` — Animal Breeding, Genetics & AI (Dkt. Mlinga, Credits 3)

### Mwaka 3
- **Muhula wa 1 (Y3S1):**
  - `AHP 301` — Infectious Diseases of Livestock & Zoonoses (Dkt. Mwambingu, Credits 4)
  - `AHP 302` — Veterinary Clinical Medicine & Surgery (Prof. Lyimo, Credits 4)
  - `AHP 303` — Theriogenology & Animal Reproduction (Dkt. Kessy, Credits 3)
- **Muhula wa 2 (Y3S2):**
  - `AHP 304` — Meat Inspection & Veterinary Public Health (Dkt. Hassan, Credits 4)
  - `AHP 305` — Veterinary Extension, Agribusiness & Farm Management (Bi. Fatma, Credits 3)
  - `AHP 306` — Field Practical Training & Clinical Attachment (Idara ya Mifugo, Credits 6)

---

## 🚀 Muundo wa Mradi na Maagizo ya Android Studio (Import Guide)

### Muundo wa Folda (Project Structure)
```
├── app/
│   ├── src/main/java/com/example/
│   │   ├── data/
│   │   │   ├── local/          # Room DB, SecureStorageManager, EncryptedFileStorage
│   │   │   ├── model/          # ClassroomModels (Animal Health & Production)
│   │   │   ├── repository/     # ClassroomRepository, RoomAcademicRepository
│   │   │   └── service/        # FcmNotificationManager, FcmService
│   │   ├── ui/
│   │   │   ├── screens/        # AuthScreen, SemesterExplorerScreen, AdminDashboardScreen, etc.
│   │   │   ├── components/     # StudentWatermarkOverlay, etc.
│   │   │   ├── ClassroomApp.kt
│   │   │   └── ClassroomViewModel.kt
│   │   ├── MainActivity.kt     # With FLAG_SECURE protection
│   │   └── AndroidManifest.xml
│   ├── google-services.json    # Firebase project configuration
│   └── build.gradle.kts
├── gradle/
│   └── libs.versions.toml      # Dependency Version Catalog
├── firebase/
│   ├── firestore.rules         # Zero-Trust Firestore Security Rules
│   ├── storage.rules           # Storage security rules
│   └── firestore.indexes.json  # Composite indexes
├── functions/                  # Cloud Functions (TypeScript)
│   ├── src/index.ts            # Device binding & role claims management
│   ├── package.json
│   └── tsconfig.json
├── scripts/
│   ├── set-superadmin.js       # CLI script for setting superadmin custom claims
│   └── seed-subjects.js        # CLI script for seeding 20 subjects
├── build.gradle.kts
├── settings.gradle.kts
├── firebase.json
└── README.md
```

### Hatua za Kufungua Kwenye Android Studio:
1. Fungua **Android Studio** (toleo la Flamingo / Hedgehog / Ladybug au jipya zaidi).
2. Chagua **File -> Open...** kisha chagua folda ya mradi huu.
3. Hakikisha JDK imewekwa kwenye **Java 17 au Java 21**.
4. Weka faili yako halisi ya `google-services.json` kutoka kwenye Firebase Console ndani ya folda ya `app/`.
5. Fanya Gradle Sync (**File -> Sync Project with Gradle Files**).
6. Unganisha simu yako ya Android au anzisha Emulator, kisha bonyeza **Run 'app'**.

---

## ☁️ Hatua za Kuweka Firebase (Firebase Deployment)

### 1. Kuingia na Kuchagua Mradi
```bash
npm install -g firebase-tools
firebase login
firebase use <project-id>
```

### 2. Kuweka Sheria na Kazi za Wingu (Deploy Rules & Functions)
```bash
# Kutuma sheria za Firestore na Storage
firebase deploy --only firestore:rules,firestore:indexes,storage

# Kujenga na kutuma Cloud Functions
cd functions
npm install
npm run build
cd ..
firebase deploy --only functions
```

### 3. Kuteua Super Admin wa Kwanza (CLI Script)
Hakikisha umepakua Service Account Key kutoka Firebase Console (`Project Settings -> Service Accounts -> Generate new private key`) na kuiweka kama `serviceAccountKey.json`:

```bash
cd scripts
npm install
node set-superadmin.js mkuu@suza.ac.tz
```

Hii itampa mtumiaji huyo mamlaka ya `superadmin: true` kwenye Firebase Custom Claims na kuweka hadhi yake kuwa `approved` ndani ya mkusanyiko wa `users`.

### 4. Kupakia Masomo 20 Kwenye Firestore (Seed Script)
```bash
node seed-subjects.js
```

---

## 🧪 Majaribio (Testing)

Ili kuendesha majaribio yote ya JVM na Robolectric:
```bash
gradle :app:testDebugUnitTest
```

Majaribio yanahakikisha:
- Hakuna nenosiri gumu linaloruhusiwa kupita.
- Mfumo wa hifadhi ya ndani (SQLite Room) unafanya kazi kikamilifu nje ya mtandao.
- Usimbaji wa faili (AES-256-GCM) unalinda nyaraka za wanafunzi.
- Masomo 20 ya Afya na Uzalishaji wa Wanyama yamepangiliwa kwa ufasaha katika mihula 6.
