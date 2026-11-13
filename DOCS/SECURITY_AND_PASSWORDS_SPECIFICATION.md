# Mfumo wa Usalama na Uthibitishaji (Security & Authentication Specification)
## Wanyambi Class — Afya na Uzalishaji wa Wanyama (State University of Zanzibar - SUZA)

Waraka huu unaeleza kwa kina usanifu wa usalama wa hali ya juu (Zero-Trust Security Architecture), ngazi za mamlaka (Tiered Role-Based Access Control), ufungaji wa kifaa kimoja (Hardware Device Binding), usalama wa nakala za sauti (`meeting_transcripts`), na sera za faragha za wanafunzi wa darasa la **Wanyambi Class (Animal Health & Production - State University of Zanzibar, SUZA)**.

---

## 1. Kanuni Kuu: Usalama Usio na Manenosiri Magumu (Zero-Hardcoded Credentials)

1. **Hakuna Nenosiri wala PIN Ndani ya Msimbo au Hati:**
   - Hakuna nenosiri la kudumu, PIN ya siri, wala passcode ngumu iliyoandikwa ndani ya kodi ya programu (`.kt`), SQLite Room Database, au hati za mfumo.
   - Uthibitishaji wote unaendeshwa upande wa seva (Server-side Enforcement) kupitia **Firebase Authentication** (Barua pepe + Nenosiri lililosimbwa kwa njia salama).
   - Hakuna nambari kama `superadmin123`, `coadmin123`, `7890`, au `1234` zilizobaki kwenye mfumo.

2. **Viwango vya Nenosiri (Password Constraints):**
   - Nenosiri la mtumiaji yeyote (Mwanafunzi, Mwalimu, au Kiongozi) lazima liwe na **angalau herufi 8** (`length >= 8`).
   - Mfumo unalazimisha uthibitishaji upya kabla ya mabadiliko nyeti ya akaunti.
   - Kipengele cha *"Umesahau Nenosiri?"* kinatuma kiungo salama cha kurejesha nenosiri kupitia barua pepe rasmi ya mwanafunzi au mhadhiri (`sendPasswordResetEmail`).

3. **Ulinzi dhidi ya Ukaguzi wa Akaunti (Account Enumeration Prevention):**
   - Majaribio yote ya kuingia yasiyo sahihi hutoa ujumbe mmoja tu wa jumla:  
     **"Barua pepe au nenosiri si sahihi."**  
     Bila kufichua kama akaunti hiyo ipo au haipo kwenye mfumo ili kuzuia mashambulizi ya wavamizi.

---

## 2. Ngazi za Mamlaka (Role-Based Access Control) Kupitia Firebase Custom Claims

Mamlaka ya mtumiaji hayalinganishwi kwa kutumia maandishi ya upande wa programu pekee; yanasimamiwa na **Firebase Auth Custom Claims** na sheria za usalama za Firestore (`firestore.rules`):

| Jukumu | Custom Claim | Mamlaka na Uwezo Kwenye Mfumo | Njia ya Utoaji wa Jukumu |
|---|---|---|---|
| **Super Admin** | `{ superadmin: true, admin: true }` | Udhibiti kamili: Kuidhinisha au kusimamisha wanafunzi, kuteua/kuondoa wasimamizi, kufuta nyenzo au nakala, kuweka upya vifaa vya wanafunzi (`resetDevice`), kuona nyaraka za siri za kitivo, na kukagua kumbukumbu za ulinzi (`audit_logs`). | Huteuliwa kwa CLI script kupitia Firebase Admin SDK. |
| **Co-Admin / Mwalimu / CR** | `{ admin: true }` au `{ cr: true }` | Kupakia nyenzo za masomo, video za mafunzo, kupanga mikutano ya darasa (Google Meet / Zoom), kurekodi nakala za sauti za mihadhara, na kutangaza taarifa rasmi. **Hawezi** kuzuia au kuwasimamia ma-admin wengine. | Hupewa jukumu na Super Admin kupitia paneli ya utawala. |
| **Mwanafunzi (Student)** | *Hana claim ya utawala* | Kusoma na kupakua nyaraka za umma za masomo 20 ya Animal Health, kusikiliza/kusoma nakala za sauti za mikutano, kutazama video za mafunzo, na kushiriki majadiliano. **Hawezi kuona nyaraka za siri za wakufunzi (`visibility == 'faculty'`).** | Hujisajili mwenyewe; anahitaji idhini ya Msimamizi (`status == 'approved'`) ili kuanza kutumia app. |

---

## 3. Usalama wa Nakala za Sauti (Meeting Transcripts Security)

Kipengele kipya cha unakili wa sauti kuwa maandishi kupitia maikrofoni kinalindwa kwa sheria zifuatazo za usalama kwenye Cloud Firestore:

1. **Upatikanaji wa Kusoma:**
   - Wanafunzi na walimu walioidhinishwa pekee (`request.auth != null && getUserData().status == 'approved'`) wanaweza kufungua na kusoma nakala za masomo na mikutano.
2. **Upatikanaji wa Kuandika:**
   - Mwanafunzi au mwalimu yeyote aliyeidhinishwa anaweza kutumia maikrofoni kurekodi maelezo ya mhadhara na kuhifadhi kwenye mkusanyiko wa `meeting_transcripts`.
3. **Ulinzi dhidi ya Ufutaji Usioidhinishwa:**
   - Nakala inaweza kufutwa au kurekebishwa na mtu aliyeirekodi pekee (`request.auth.uid == resource.data.authorId`) au Msimamizi/Super Admin wa darasa.

---

## 4. Ufungaji wa Kifaa Kimoja (Single Device Lock & Hardware Binding)

Ili kuzuia kushiriki akaunti moja kwa wanafunzi wengi:
1. **Kitambulisho cha Kifaa (`device_id`):** Kila simu inazalisha UUID ya siri inayohifadhiwa ndani ya **Android Keystore** kupitia `EncryptedSharedPreferences` (`SecureStorageManager`).
2. **Ufungamanishaji:**
   - Wakati wa kuingia mara ya kwanza, mfumo unafungamanisha UUID hiyo kwenye wasifu wa mwanafunzi.
   - Ikiwa mwanafunzi anajaribu kuingia kutoka simu nyingine yenye UUID tofauti, muamala unakataliwa mara moja na kurekodi tukio la `DEVICE_BINDING_VIOLATION` kwenye kumbukumbu za ulinzi.
3. **Kuweka Upya Kifaa (Admin Device Reset):**
   - Mwanafunzi akipoteza simu au kubadilisha kifaa, Msimamizi ana kitufe cha *"Weka Upya Kifaa (Reset Device)"* kinachofuta `device_id` ya zamani na kuruhusu kuingia kwenye simu mpya.

---

## 5. Ulinzi wa Maudhui ya Ndani na Kuzuia Uvujishaji (Content Protection)

1. **Alama ya Mtiririko (Dynamic Student Email Watermark):**
   - Kicheza video cha masomo (`LessonVideoPlayerDialog`) na wasomaji wa nyaraka wanaweka watermark ya barua pepe na namba ya usajili ya mwanafunzi (`StudentWatermarkOverlay`) inayoelea juu ya maudhui. Ikiwa mtu anapiga picha ya skrini kwa simu nyingine, kitambulisho chake kinaonekana wazi.
2. **Muonekano Salama wa Skrini (Stream-Safe Display Rendering):**
   - Mfumo hutumia usimamizi thabiti wa safu ya usalama unaohakikisha skrini haipati hitilafu ya kuwa nyeusi (*Black Screen bug*) kwenye emulators au streaming surfaces, huku data ya mtumiaji ikilindwa na vikao vya usalama vilivyosimbwa (Encrypted Session Tokens).
3. **Usimbaji wa Hifadhi ya Nje ya Mtandao (AES-256-GCM Encrypted Cache):**
   - Nyaraka zilizopakuliwa zinasimbwa kwa funguo za Android Keystore kupitia `EncryptedFileStorage`.
   - Mtumiaji akibonyeza *Toka (Logout)* au akisimamishwa (`status == 'blocked'`), mfumo unafuta mara moja faili zote za ndani zilizopakuliwa (`wipeAllCache`).

---

## 6. Mfumo wa Ukaguzi wa Ulinzi (Audit Logs)

Matukio yote muhimu ya kiusalama yanarekodiwa moja kwa moja kwenye mkusanyiko wa `/audit_logs`:
- `USER_LOGIN`: Mtumiaji ameingia kikamilifu kwenye kifaa kilichoidhinishwa.
- `DEVICE_BOUND`: Kifaa kimefungamanishwa na akaunti kwa mara ya kwanza.
- `DEVICE_BINDING_VIOLATION`: Jaribio la kuingia kutoka simu isiyoruhusiwa.
- `DEVICE_RESET`: Msimamizi ameweka upya kifaa cha mwanafunzi.
- `ROLE_ASSIGNED`: Mamlaka ya mtumiaji yamebadilishwa na Super Admin.
- `TRANSCRIPT_SAVED`: Nakala mpya ya mazungumzo ya mkutano imehifadhiwa Firestore.
- `TRANSCRIPT_DELETED`: Nakala ya mkutano imefutwa kwenye mfumo.
