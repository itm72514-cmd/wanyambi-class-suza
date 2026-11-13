# AGIZO KWA AI STUDIO: Rekebisha na Boresha "Classic Group Plus"

Wewe ni mhandisi mwandamizi wa Android (Kotlin, Jetpack Compose, Firebase). Rekebisha app ya **Classic Group Plus (SUZA Academic Hub)** kulingana na maelekezo haya. Soma yote kabla ya kuandika msimbo. Fanya kazi kwa awamu, na baada ya kila awamu orodhesha faili ulizobadilisha.

## 0. Sheria za jumla
- Usiweke **nenosiri, PIN, passcode, au funguo** ndani ya msimbo, Room, wala hati. Ondoa `superadmin123`, `coadmin123`, `7890`, `1234`, `DARASA2026` na nenosiri za akaunti za mfano.
- Usalama ulazimishwe **upande wa server** (Firebase Auth, custom claims, Firestore/Storage Rules, Cloud Functions). Ukaguzi wa upande wa app pekee hauhesabiwi kuwa ulinzi.
- Usidai "tests zimefaulu" bila kuziendesha. Andika majaribio halisi na uonyeshe matokeo.
- Weka ujumbe wa makosa wa jumla ambao hauonyeshi kama akaunti ipo.

## 1. Uthibitishaji (Authentication)
1. Tumia **Firebase Auth (Email/Password)** kwa kila mtumiaji, pamoja na Admin. Ondoa kabisa mfumo wa nenosiri zilizohifadhiwa kwenye app.
2. Usajili: jina, namba ya SUZA, email, mwaka, nenosiri (**angalau herufi 8**). Tuma **email verification**. Akaunti mpya ina `status = "pending"` na **haingii moja kwa moja**.
3. Mwanafunzi hapati ufikiaji hadi Admin abadilishe `status` kuwa `approved`.
4. Ondoa "Class Passcode". Idhini ya Admin inachukua nafasi yake.
5. Ujumbe wa kuingia ukishindwa uwe mmoja tu: "Barua pepe au nenosiri si sahihi." Usitaje jina wala namba ya akaunti.
6. Hifadhi token kwa `EncryptedSharedPreferences` / Android Keystore. Usihifadhi nenosiri popote.
7. Kubadilisha nenosiri: tumia `reauthenticate` kisha `updatePassword`, na uweke "Forgot password" kupitia `sendPasswordResetEmail`.

## 2. Ngazi za mamlaka (Roles) kwa custom claims
- `superadmin: true` (Super Admin): anasimamia admin, anaidhinisha/anazuia/anafuta wanafunzi, anabadilisha mipangilio, anaona nyaraka za kitivo.
- `admin: true` (Co-Admin): anapakia nyenzo, video, matangazo na mikutano. **Hawezi** kuzuia au kuwasimamia admin wengine.
- Mwanafunzi: hana claim; anasoma tu.
- Claims zipewe **kupitia Cloud Function ya callable `setUserRole`** inayokagua kwamba mwombaji ana `superadmin == true`. Super Admin wa kwanza apewe kwa script ya Admin SDK nje ya app.
- Unapobadilisha claims, **unganisha na zilizopo** (`{...existing, ...new}`), usifute zote. Kisha `revokeRefreshTokens`.

## 3. Nyaraka za siri za kitivo (Marking Schemes, Mitihani)
- Ondoa ulinzi wa PIN. Ongeza sehemu `visibility: "public" | "faculty"` kwenye kila nyenzo.
- Rules: `faculty` isomwe na `admin` au `superadmin` tu. Wanafunzi wasiione hata kwenye orodha.
- PIN ya haraka ya UI (kama itabaki) iwe urahisi tu, si ulinzi, na isihifadhiwe kwenye msimbo.

## 4. Kufunga kifaa (Device Lock)
- `device_id` = **UUID nasibu** iliyohifadhiwa kwenye Keystore, si `DEV_SUZA_SECURE_...` inayotabirika.
- Binding ifanyike kwa **Cloud Function `verifyDeviceAndLogin`** (callable, `enforceAppCheck: true`) kwa **Firestore transaction**. Function iweke custom claim `device`, na rules zilinganishe `request.auth.token.device == users/{uid}.device_id`.
- Admin hafungwi kwenye kifaa kimoja. Super Admin ana kitufe cha "Reset Device" (kinafuta `device_id`; trigger inafuta claim ya `device` na kufanya `revokeRefreshTokens`).
- Mwanafunzi `blocked`: trigger ya `onDocumentUpdated` ifute claims zake na kufanya revoke papo hapo.
- Kumbuka kikomo: `device_id` inatoka kwa client, kwa hiyo hii ni "device lock + admin reset", si ulinzi kamili.

## 5. Firebase App Check
- Washa **Play Integrity** na uweke "Enforce" kwa Firestore, Storage na Functions baada ya siku chache za "Monitor".

## 6. Firestore na Storage Rules (zitumike kama msingi)
```
function isSuper()  { return request.auth != null && request.auth.token.superadmin == true; }
function isStaff()  { return request.auth != null && (request.auth.token.admin == true || request.auth.token.superadmin == true); }
function approvedAndBound() {
  let p = /databases/$(database)/documents/users/$(request.auth.uid);
  return request.auth != null && exists(p)
    && get(p).data.status == 'approved'
    && request.auth.token.device == get(p).data.device_id;
}
// users: read mwenyewe au staff; create: hasOnly([name, email, reg_no, year, role, status, registered_at]),
//        role=='student', status=='pending', email_verified==true; update/delete: isSuper() tu.
// study_materials: read: isStaff() || (approvedAndBound() && resource.data.visibility != 'faculty');
//                  create/update: isStaff(); delete: isSuper().
// audit_logs: read isSuper(); write false (Cloud Functions pekee).
// Storage /academic_materials/** : read kama study_materials; write isStaff().
```
Tumia `hasOnly` kila `create`, tumia `exists()` kabla ya `get()`, na uhifadhi `get()` kwenye `let` ili isomwe mara moja.

## 7. Muundo wa data (ongeza)
- `subjects`: `code`, `name`, `semester` (Y1S1..Y3S2), `lecturer`, `credits`.
- `study_materials`: `subject_id`, `semester`, `type` (`notes` | `videos` | `images` | `past_papers`), `title`, `storage_path` (si URL ya wazi), `file_size` (**bytes**, namba), `visibility`, `uploaded_by`, `uploaded_at`.
- `audit_logs`: `event_type` (codes kama `USER_LOGIN`, `DEVICE_BOUND`, `DEVICE_BINDING_VIOLATION`, `ACCOUNT_BLOCKED`), `user_id`, `device_id`, `timestamp`. Andika kwa Cloud Function tu.
- Composite index: `semester + type + uploaded_at (desc)`, na `subject_id + type + uploaded_at`.
- Masomo 20 yapakiwe kwa **script ya seed ya Admin** mara moja, si kwenye msimbo wa app.

## 8. Wasifu na picha
- Ondoa uwezo wa kuweka picha kwa **URL yoyote**. Ruhusu avatar zilizotayarishwa tu, au upload kwenye Storage (`avatars/{uid}`, ukubwa chini ya 1 MB, aina ya picha tu, rules ziruhusu mwenyewe tu).
- Mtumiaji asiweze kubadilisha `role`, `status`, `device_id` wala `reg_no` mwenyewe.

## 9. Hifadhi ya nje ya mtandao (Offline)
- Room iwe **cache ya metadata tu**. Usihifadhi nenosiri wala maelezo ya siri.
- Faili zilizopakuliwa zisimbwe (AES-256-GCM, ufunguo kwenye Keystore), au tumia Room iliyosimbwa (SQLCipher) kwa metadata.
- Futa cache yote na token wakati wa **logout**, mwanafunzi akiwa **blocked**, au binding ikishindwa.
- Faili zionyeshwe ndani ya app (PDF viewer ya ndani), zisifunguliwe kwa app za nje zikiwa wazi.

## 10. Video na gharama
- Tumia **HLS (.m3u8)** kupitia ExoPlayer/Media3, ikiwezekana kutoka Cloudflare R2 au Bunny.net ili kupunguza gharama za Firebase.
- Usitumie MP4 moja kubwa kwa video ndefu. Weka ukadiriaji wa matumizi ya bandwidth.

## 11. Kuzuia kunakili
- `FLAG_SECURE` kwenye skrini za maudhui (inazuia screenshot na screen recording kwenye Android).
- Watermark yenye **email ya mwanafunzi** kwenye PDF na video zinapoonyeshwa.
- Kumbuka kikomo: haiwezi kuzuia kabisa mtu kupiga picha skrini kwa kifaa kingine.

## 12. Vipengele vya awamu ya pili (usivijenge kabla ya hapo juu kukamilika)
- Matangazo na ratiba ya mikutano (Meet/Zoom): staff tu ndio wanaoandika.
- Gumzo la kikundi: **ongeza usimamizi** (kuripoti ujumbe, admin kufuta, kuzuia mwanafunzi). Rules zizuie mwanafunzi kuhariri au kufuta ujumbe wa wengine.
- Notifications kwa FCM: tumia topics (`year1`, `year2`, `year3`), si kuhifadhi token kwenye ujumbe.

## 13. Ubora, faragha na gharama
- Onyesha **ridhaa ya wazi** wakati wa usajili: data inayokusanywa ni email, namba ya SUZA, na `device_id`, kwa ajili ya ulinzi wa akaunti tu.
- Washa **Crashlytics**, na usirekodi data binafsi kwenye logs.
- Kwenye Firebase weka **budget alert** (Blaze).
- Weka kwenye `.gitignore`: `google-services.json` (ikiwa ya production), `serviceAccountKey.json`, `local.properties`, `*.keystore`.

## 14. Utaratibu wa kazi (fuata mpangilio)
1. **Awamu 1:** Auth (sehemu 1), roles (2), rules (6), Cloud Functions (4).
2. **Awamu 2:** Data model (7), faculty visibility (3), wasifu (8).
3. **Awamu 3:** Offline iliyosimbwa (9), App Check (5), `FLAG_SECURE` na watermark (11).
4. **Awamu 4:** HLS (10), kisha vipengele vya awamu ya pili (12).

Baada ya kila awamu: orodhesha faili zilizobadilishwa, eleza jinsi ya kuijaribu kwenye **Firebase Emulator Suite** na **Rules Playground**, na taja mapungufu yaliyobaki kwa uwazi.

## 15. Vigezo vya kukubalika (Acceptance Criteria)
- Hakuna nenosiri/PIN/passcode kwenye msimbo wala kwenye hati.
- Mwanafunzi `pending` au `blocked` hawezi kusoma Firestore wala Storage (imethibitishwa kwenye Emulator).
- Mwanafunzi hawezi kubadilisha `role`, `status` wala `device_id` wake.
- Co-Admin hawezi kuzuia/kufuta mwanafunzi wala kubadilisha claims.
- Nyaraka `faculty` hazisomeki na mwanafunzi hata kwa SDK ya moja kwa moja.
- Kutumia token kwenye kifaa kingine (bila `device` claim sahihi) kunashindwa.
- Logout au `blocked` kunafuta cache yote ya nje ya mtandao.

## 16. Jinsi ya kutoa matokeo (Output & Export) - LAZIMA
Matokeo yote lazima yawe **tayari kupakuliwa na kufunguliwa kwenye Android Studio**. Maelekezo:
1. Toa mradi kama **faili halisi** (artifacts/project files), si maelezo ya maandishi tu. Kama kuna chaguo la **Export / Download ZIP / Push to GitHub**, liwashe na ulitumie, kisha uniambie nilipate wapi.
2. Kila faili litolewe **kamili**, likiwa na njia yake juu yake (mfano `app/src/main/java/.../AuthViewModel.kt`). **Hairuhusiwi** kutumia `...`, `// code hapa`, wala "rudia kama awali".
3. Muundo wa mradi uwe wa kawaida wa Gradle (Kotlin DSL) unaofunguka moja kwa moja kwa **File → Open** kwenye Android Studio:
   - `app/` (msimbo wa Android, `build.gradle.kts`, `AndroidManifest.xml`)
   - `gradle/libs.versions.toml`, `settings.gradle.kts`, `build.gradle.kts`
   - `firebase/firestore.rules`, `firebase/storage.rules`, `firebase/firestore.indexes.json`, `firebase.json`
   - `functions/` (TypeScript: `src/index.ts`, `package.json`, `tsconfig.json`)
   - `scripts/` (`set-superadmin.js`, `seed-subjects.js`)
   - `README.md` na `CHANGELOG.md`
   - `.gitignore` (iwe na `serviceAccountKey.json`, `local.properties`, `*.keystore`)
4. Weka dependencies zote zinazohitajika (Firebase BoM, Auth, Firestore, Storage, Functions, App Check Play Integrity, Messaging, Compose, Media3 ExoPlayer, Room, Coil, security-crypto) kwenye `libs.versions.toml`, kwa matoleo thabiti yanayojulikana.
5. Mradi lazima **ujengeke** (`./gradlew assembleDebug`). Kama huwezi kuthibitisha, sema wazi "sijathibitisha kujengeka" badala ya kudai umefaulu.
6. **Usiweke funguo za siri.** `google-services.json` iwe faili la mfano lenye maelezo ya mahali pa kuweka lile halisi kutoka Firebase Console. Weka `serviceAccountKey.json` kwenye `.gitignore` tu.
7. `README.md` iwe na hatua za kuanza kwa mpangilio: kufungua kwenye Android Studio, kuunda mradi wa Firebase, kuweka `google-services.json`, `firebase deploy` (rules na functions), kuendesha script ya Super Admin, kujaribu kwenye Emulator, na kuendesha app.
8. Kila awamu itolewe kama **toleo tofauti** (ZIP au commit tofauti: `phase-1`, `phase-2`...), ili niweze kuyapitia moja baada ya jingine.
9. Mwishoni mwa kila awamu, toa **orodha ya faili zilizobadilishwa** na **maelezo mafupi ya jinsi ya kuijaribu**.
