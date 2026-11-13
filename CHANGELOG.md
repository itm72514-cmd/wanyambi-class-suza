# Taarifa ya Maboresho (CHANGELOG) — Wanyambi Class

Mabadiliko yote muhimu yaliyofanywa kwenye mfumo wa **Wanyambi Class** (Afya na Uzalishaji wa Wanyama — Animal Health & Production, SUZA).

---

## [Toleo 2.0.0] - 2026-11-06

### 🛡️ Usalama & Uthibitishaji (Zero-Trust Security & Authentication)
- **Kuondolewa kwa Manenosiri Magumu (Zero Hardcoded Passwords):**
  - Manenosiri na PIN zote zilizokuwa zimebainishwa wazi kwenye kodi au hifadhi (`superadmin123`, `coadmin123`, `7890`, `1234`, `DARASA2026`, `amina2026`, n.k.) zimeondolewa kabisa.
  - Uthibitishaji wote sasa unafanywa salama na seva kupitia **Firebase Authentication** (Email & Password).
  - Nenosiri lazima liwe na angalau herufi 8 (`length >= 8`).
- **Mamlaka Kupitia Firebase Custom Claims:**
  - Wajibu wa Super Admin na Admin unathibitishwa kupitia Custom Claims (`superadmin: true`, `admin: true`) zilizowekwa kwa njia salama na seva/Admin SDK badala ya kulinganisha maneno kwenye app.
- **Ufungamanishaji Salama wa Kifaa (Single Device Hardware Binding):**
  - Kila kifaa kinazalisha UUID ya siri inayohifadhiwa kwenye **Android Keystore** kupitia `EncryptedSharedPreferences`.
  - Firestore inazuia kuingia kwenye simu nyingine bila idhini ya Super Admin (`resetDevice`).
- **Idhini ya Akaunti Mpya (Pending Approval Flow):**
  - Wanafunzi wapya wanaojisajili wanapata hadhi ya `status = "pending"` na hawawezi kufungua masomo hadi Msimamizi Mkuu atakapoidhinisha akaunti zao.
- **Ujumbe Salama wa Kuingia (Generic Login Error):**
  - Hitilafu za kuingia zinalindwa kwa kutoa ujumbe wa jumla: *"Barua pepe au nenosiri si sahihi."* bila kufichua uwepo wa akaunti.
- **Kuzuia Kurekodi na Kunakili (Anti-Leak & Anti-Copy):**
  - `FLAG_SECURE` imewashwa kwenye dirisha la programu kuzuia screenshots na screen recording.
  - Alama ya usalama ya mtiririko (`StudentWatermarkOverlay`) yenye barua pepe ya mwanafunzi inawekwa kiulaini juu ya video na faili za siri.
  - Hifadhi ya nyaraka za ndani inalindwa kwa usimbaji wa **AES-256-GCM** kupitia `EncryptedFileStorage`.
  - Hifadhi yote inafutwa (`wipeAllCache`) mtumiaji anapotoka kwenye akaunti (logout).

### 🎓 Mtaala & Masomo ya Wanyambi Class
- **Mtaala Rasmi wa Miaka 3 (Mihula 6):**
  - Masomo 20 ya lazima ya **Afya na Uzalishaji wa Wanyama (Animal Health and Production)** yameingizwa na kupangwa kwa ufasaha kuanzia `AHP 101` hadi `AHP 306`.
  - Programu na wasifu wa mwanafunzi vimebadilishwa kutoka mifumo ya awali na kuwa darasa rasmi la **Wanyambi Class (SUZA)**.
- **Nyaraka za Siri za Wakufunzi (Faculty Only):**
  - Nyenzo nyeti (Marking schemes, mitihani) zimelindwa kwa sheria za Firestore & Storage (`visibility = "faculty"`), zikiruhusiwa kufunguliwa na walimu na wasimamizi pekee.

### 📱 Maboresho ya Kiolesura (UI & UX)
- **Kiolesura Kipya cha Kuingia & Kujisajili (AuthScreen):**
  - Kisanduku cha lazima cha Ridhaa ya Faragha na Ulinzi wa Data ya Wanafunzi (Data Privacy Consent Checkbox).
  - Chagua Avatar ya Wanyama (Ng'ombe, Mbuzi, Kondoo, Kuku, Daktari wa Mifugo, Farasi, n.k.).
  - Upatikanaji wa dirisha la *"Umesahau Nenosiri?"* kwa ajili ya kutumiwa maelekezo ya kurejesha nenosiri.
- **Player ya Kisasa ya Video (LessonVideoPlayerDialog):**
  - Mtiririko wa video zenye ulinzi wa alama ya mtiririko wa barua pepe.
  - Udhibiti wa kasi ya uchezaji (0.75x, 1.0x, 1.25x, 1.5x, 2.0x).
- **Hifadhi ya Ndani (Offline Caching):**
  - Usawazishaji otomatiki na SQLite Room Database mtandao ukirudi.

### 💻 Zana za Utawala (Backend & CLI Scripts)
- `firebase/firestore.rules` & `storage.rules`: Sheria za kiwango cha juu za seva.
- `functions/src/index.ts`: Kazi 4 za TypeScript za Cloud Functions.
- `scripts/set-superadmin.js`: CLI script ya kuteua Super Admin kwa Admin SDK.
- `scripts/seed-subjects.js`: CLI script ya kupakia masomo 20 ya Animal Health kwenye Firestore.
- `README.md`: Mwongozo kamili wa kufungua kwenye Android Studio na kupeleka kwenye Firebase.
