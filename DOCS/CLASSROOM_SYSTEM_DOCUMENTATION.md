# Nyaraka Kamili ya Mfumo wa Darasa (Classroom System Documentation)
## Wanyambi Class — Afya na Uzalishaji wa Wanyama (State University of Zanzibar - SUZA)

Hii ni nyaraka rasmi ya kiufundi inayoeleza muundo wa mfumo, mifano ya data (Data Models), mtiririko wa kiolesura (Jetpack Compose UI Flows), miingiliano ya API, huduma ya unakili wa sauti (Speech-to-Text), na hifadhidata ya Cloud Firestore ya **Wanyambi Class** katika **State University of Zanzibar (SUZA)**.

---

## 1. Usanifu wa Mfumo (Architecture Overview)

Mradi umejengwa kwa kutumia muundo thabiti wa **Clean Architecture + MVVM** (Model-View-ViewModel):

1. **Safu ya Kiolesura (UI Layer - Jetpack Compose):**
   - Inajengwa kwa **Jetpack Compose** pekee na kufuata miongozo ya **Material Design 3 (M3)**.
   - Hali ya skrini (UI States) inasimamiwa na `ClassroomViewModel` kupitia `StateFlow` na `asStateFlow()`.
   - Inajumuisha muundo msikivu (*Responsive & Adaptive*) unaolingana na simu za mkononi, tableti, na foldables.
   - Inalinda faragha ya mwanafunzi kupitia watermark ya barua pepe inayoelea juu ya video na nyaraka (`StudentWatermarkOverlay`).

2. **Safu ya Hifadhi ya Data (Data Layer):**
   - **Cloud Firestore & Firebase Auth:** Hifadhi kuu ya wingu inayotunza wasifu wa wanafunzi (`users`), nyenzo za masomo (`study_materials`), ratiba za mikutano (`meetings`), nakala za sauti (`meeting_transcripts`), majadiliano (`chat_messages`), na taarifa rasmi (`announcements`).
   - **SQLite Room Database (Local Caching):** Database ya ndani yenye KSP kwa ajili ya kuhifadhi masomo, mikutano, na orodha ya nyaraka nje ya mtandao (`AcademicEntities`).
   - **Hifadhi Iliyosimbwa kwa Ufunguo wa Kifaa:** Android Keystore kupitia `EncryptedSharedPreferences` (`SecureStorageManager`) na `EncryptedFileStorage` (AES-256-GCM) kwa faili zilizopakuliwa.

3. **Safu ya Huduma za Mtandao na Mawasiliano (Service Layer):**
   - **`MeetingSpeechTranscriber`:** Huduma ya unakili wa sauti ya maikrofoni kuwa maandishi kwa wakati halisi (`SpeechRecognizer`), ikiwa na usaidizi wa lugha ya Kiswahili (`sw-TZ`) na Kiingereza (`en-US`), pamoja na kiashiria cha mawimbi ya sauti (`audio RMS visualizer`).
   - **`FcmNotificationManager` & `AppFirebaseMessagingService`:** Usimamizi wa arifa za ndani (in-app notifications) na mfumo wa arifa za dharura za mikutano na nyenzo mpya.

---

## 2. Mtaala wa Masomo (20 Academic Subjects across 6 Semesters)

Darasa la Wanyambi Class lina mtaala kamili wa miaka 3 na mihula 6 wa Shahada/Stashahada ya Afya na Uzalishaji wa Wanyama (SUZA):

### Mwaka wa 1 (Year 1)
- **Muhula 1 (Y1S1):**
  - `AHP 101`: Gross Animal Anatomy (Dkt. Mlinga, Credits 4)
  - `AHP 102`: Animal Physiology & Homeostasis (Dkt. Mwambingu, Credits 4)
  - `AHP 103`: General Animal Husbandry & Handling (Mwl. Chande, Credits 3)
  - `AHP 104`: Biochemistry & Cellular Biology for Animal Health (Dkt. Kessy, Credits 3)
- **Muhula 2 (Y1S2):**
  - `AHP 105`: Veterinary Microbiology & Immunology (Prof. Lyimo, Credits 4)
  - `AHP 106`: Veterinary Parasitology & Entomology (Dkt. Hassan, Credits 4)
  - `AHP 107`: Animal Nutrition & Pasture Management (Eng. Baraka, Credits 4)
  - `AHP 108`: Forage Agronomy & Feed Processing (Bi. Fatma, Credits 3)

### Mwaka wa 2 (Year 2)
- **Muhula 1 (Y2S1):**
  - `AHP 201`: General Veterinary Pathology & Necropsy (Prof. Kimaro, Credits 4)
  - `AHP 202`: Veterinary Pharmacology & Toxicology (Dkt. Mwangi, Credits 4)
  - `AHP 203`: Dairy Cattle Production & Milk Hygiene (Bi. Joyce, Credits 3)
- **Muhula 2 (Y2S2):**
  - `AHP 204`: Beef Cattle, Sheep & Goat Production (Dkt. Juma, Credits 4)
  - `AHP 205`: Poultry & Swine Production (Mwl. Rashid, Credits 3)
  - `AHP 206`: Animal Breeding, Genetics & Reproductive Technology (Prof. Mshana, Credits 4)

### Mwaka wa 3 (Year 3)
- **Muhula 1 (Y3S1):**
  - `AHP 301`: Clinical Veterinary Medicine & Herd Health (Dkt. Salim, Credits 4)
  - `AHP 302`: Veterinary Epidemiology & Zoonoses (Dkt. Hamad, Credits 3)
  - `AHP 303`: Veterinary Surgery, Anesthesia & Obstetrics (Prof. Lyimo, Credits 4)
- **Muhula 2 (Y3S2):**
  - `AHP 304`: Meat Inspection, Abattoir Management & Food Safety (Dkt. Kessy, Credits 3)
  - `AHP 305`: Veterinary Extension, Economics & Farm Management (Mwl. Bakari, Credits 3)
  - `AHP 306`: Research Project & Field Practical Training in Animal Health (Idara ya Mifugo, Credits 6)

---

## 3. Miundo Mikuu ya Data (Core Data Models)

1. **`CurrentUser` & `UserProfile`:**
   - Inasimamia jina, barua pepe, namba ya usajili ya SUZA (`regNumber`), hadhi ya akaunti (`ACTIVE`, `PENDING`, `BLOCKED`), jukumu (`STUDENT`, `CR`, `CO_ADMIN`, `SUPER_ADMIN`), na kitambulisho cha kifaa (`deviceId`).
2. **`MaterialItem`:**
   - Inajumuisha jina la faili, maelezo, aina (`VIDEO`, `DOCUMENT`, `NOTES`, `PAST_PAPER`, `IMAGE`), ukubwa wa faili, kiungo cha faili, na alama ya ulinzi wa kitivo (`visibility: "public" | "faculty"`).
3. **`ClassMeeting`:**
   - Inasimamia mikutano ya mtandaoni (Google Meet, Zoom) na darasa la ana kwa ana, mpangilio wa tarehe za mpangilio (Chronological sorting: Leo, Kesho, Inayokuja), muda, na hadhi ya kipindi (`isLive`, `isCompleted`).
4. **`MeetingTranscript` (Kipengele Kipya cha Unakili wa Sauti):**
   - `id`: Kitambulisho cha kipekee cha nakala.
   - `meetingId` & `meetingTitle`: Mkutano au mada ya darasa inayohusika.
   - `courseCode`: Somo husika (mfano: `AHP 112`).
   - `text`: Maandishi yaliyotambuliwa kutoka kwenye sauti ya maikrofoni.
   - `authorId` & `authorName`: Mtumiaji aliyerekodi nakala hiyo.
   - `authorRole`: Wadhifa wa mrekodi (Mwalimu au Mwanafunzi).
   - `timestampDisplay`: Tarehe na saa ya unakili (mfano: `09/11/2026 15:30`).
   - `language`: Lugha iliyotumiwa (`sw-TZ` au `en-US`).
5. **`ChatMessage`:**
   - Majadiliano ya wanafunzi na wakufunzi ya mtindo wa WhatsApp yenye uwezo wa kushiriki viambatisho na kutuma nakala za sauti zilizorekodiwa moja kwa moja kwenye mazungumzo.

---

## 4. Sheria za Usalama wa Seva (Firestore Security Rules)

- **`users/{userId}`:** Mtumiaji anaweza kusoma na kutengeneza wasifu wake mwenyewe pekee; kubadilisha jukumu au hadhi ya idhini inaruhusiwa kwa viongozi na Super Admin pekee.
- **`meeting_transcripts/{transcriptId}`:**
  - **Soma na Unda:** Wanafunzi na wakufunzi wote walioidhinishwa (`status == 'approved'`) wanaweza kusoma na kurekodi nakala mpya za sauti.
  - **Sasisha na Futa:** Inaruhusiwa kwa mwandishi wa nakala (`request.auth.uid == resource.data.authorId`) au Super Admin/Admin.
- **`study_materials/{id}`:** Wanafunzi walioidhinishwa (`status == 'approved'`) wanaweza kusoma nyaraka za umma; nyaraka zenye `visibility == 'faculty'` zinasomwa na `admin` na `superadmin` tu.
- **`audit_logs/{id}`:** Kusoma inaruhusiwa kwa Super Admin pekee; uandishi unafanywa kwa njia salama kurekodi matukio yote ya kiusalama.
