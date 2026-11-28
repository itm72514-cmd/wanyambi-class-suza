# Security Summary

**Reviewed Files**: 22
**Issues Resolved**: 10

### Issues Resolved
| Area | File | Line | What Was Happening | Impact | Status | How It Was Fixed |
|---|---|---|---|---|---|---|
| Plaintext Network & Internal Host Access (SSRF) | `app/src/main/java/com/example/data/repository/MediaStorageManager.kt` | 123 | External material URLs and redirects could resolve over unencrypted HTTP or target private/loopback/cloud-metadata IP ranges. | High | Fixed | Disabled automatic OkHttp redirects and enforced hop-by-hop strict HTTPS and private-network blocking via `AppSecurityGuard.validateHttpsUrl()`, paired with global `network_security_config.xml` cleartext denial (`usesCleartextTraffic="false"`). |
| Path Traversal in Cache & FileProvider Storage | `app/src/main/java/com/example/data/local/EncryptedFileStorage.kt` | 62 | Material IDs and filenames could contain `../` or path separators when resolving local cache files, and `file_paths.xml` broadly exposed root cache paths. | High | Fixed | Enforced `AppSecurityGuard.resolveConfinedFile()` canonical path confinement across `EncryptedFileStorage`, `MediaStorageManager`, and `GitHubAppUpdateManager`, and narrowed `file_paths.xml` to dedicated subdirectories. |
| Missing Privilege Guards & Weak Session Gate | `app/src/main/java/com/example/data/repository/ClassroomRepository.kt` | 276 | Repository mutation functions (material moderation, student status/role promotion, passcode/PIN updates, announcements, timetable) relied primarily on UI hiding instead of repository-level role verification, and `ClassroomApp.kt` checked `currentUser == null` without checking `isAuthenticated`. | High | Fixed | Enforced authenticated role checks (`hasStaffPrivilege()`, `hasSuperAdminPrivilege()`, `hasStaffOrCrPrivilege()`) inside `ClassroomRepository` and strengthened `ClassroomApp.kt` line 85 to require `activeUser.isAuthenticated`. |
| Plaintext PIN & Passcode Storage & Gate Leakage | `app/src/main/java/com/example/data/repository/ClassroomRepository.kt` | 290 | Admin PIN and Class Passcode were saved and compared as plaintext strings, and `SemesterSecurityGateScreen.kt` exposed hints/autofill helpers in the UI. | High | Fixed | Added salted PBKDF2-HMAC-SHA256 hashing (`AppSecurityGuard.hashSecret()`) and constant-time comparison (`MessageDigest.isEqual`), masked Admin PIN inputs, removed passcode hints from `SemesterSecurityGateScreen.kt`, and isolated `class_settings/admin_security` behind staff-only Firestore rules. |
| Brute-Force Authentication & PIN Enumeration | `app/src/main/java/com/example/ui/ClassroomViewModel.kt` | 785 | Login, Admin PIN, Private Content PIN, and Semester/Discussion Passcode prompts allowed unlimited rapid guessing without lockout. | Medium | Fixed | Integrated exponential lockout throttling (`AppSecurityGuard.RateLimiter`) across Firebase login, Admin PIN, Private Content PIN, and Passcode gates (locking after 5 consecutive failures). |
| Unencrypted Local Profile Preferences & Bookmark Sync Leak | `app/src/main/java/com/example/data/local/SecureStorageManager.kt` | 22 | Personal profile preferences (bio, specialization, photo URI, email visibility) were saved in unencrypted `SharedPreferences`, and bookmarks wrote shared Firestore fields. | Medium | Fixed | Migrated preferences to Android Keystore `EncryptedSharedPreferences` (AES256-SIV keys / AES256-GCM values), deleted legacy plaintext XML prefs after migration, and kept bookmarks strictly local inside encrypted storage. |
| Firestore Rules Over-Permission & Email Directory Exposure | `firestore.rules` | 65 | Student directory publishing exposed hidden emails, while profile writes and security settings needed stricter field validation, device-ID binding, and staff-only separation. | High | Fixed | Filtered hidden emails before `publishMemberDirectoryToFirestore()` (`ClassroomRepository.kt:1320`), added `validSelfProfileFields()` and `approvedAndBound()` checks to `firestore.rules`, isolated `class_settings/admin_security` (`isStaff()` read / `isSuper()` write), and synced `storage.rules` caps. |
| Untrusted Avatar & Meeting URL Input | `app/src/main/java/com/example/ui/screens/StudentAccountProfileDialog.kt` | 1822 | Custom avatar URLs and scheduled meeting links accepted arbitrary `http://`, `file://`, or local network URLs. | Medium | Fixed | Applied `AppSecurityGuard.validateHttpsUrl()` on avatar URL confirmation (`StudentAccountProfileDialog.kt:1822`) and `ClassroomRepository.scheduleMeeting()` (`ClassroomRepository.kt:2379`). |
| Sensitive Logcat & Cloud Backup Exposure | `app/proguard-rules.pro` | 1 | Android cloud backups could copy cached files and verbose `printStackTrace()` / info logs could leak diagnostic details in release APKs. | Medium | Fixed | Disabled cloud/device backup (`allowBackup="false"`, restrictive `data_extraction_rules.xml` & `backup_rules.xml`), replaced raw stack traces, and stripped `android.util.Log` calls (`v/d/i/w`) via ProGuard rules. |
| Unverified Direct Update Distribution | `app/src/main/java/com/example/data/service/GitHubAppUpdateManager.kt` | 65 | App lacked an integrity-verified direct update mechanism from official GitHub Releases without risky dynamic code loading or broad install permissions. | Medium | Fixed | Implemented strict GitHub host allowlisting (`api.github.com`, `github.com`, `objects.githubusercontent.com`), redirect validation, semantic version checks, and mandatory SHA-256 checksum verification (`verifyFileSha256`) backed by GitHub Actions release checksums and Play-compliant MediaStore/`FileProvider` installation. |

### Safeguards Verified
| Area | File | How It's Protected |
|---|---|---|
| Network Transport Security | `app/src/main/res/xml/network_security_config.xml` | Disables all cleartext HTTP traffic (`cleartextTrafficPermitted="false"`) and trusts system certificate authorities only. |
| Cloud Storage Security Rules | `storage.rules` | Requires authenticated Firebase sessions; limits study materials (250 MB max) to staff writes, chat attachments (50 MB max) to owner-prefixed paths, and avatars (5 MB max image-only) to owner-prefixed paths. |
| Hardware-Backed Material Encryption | `app/src/main/java/com/example/data/local/EncryptedFileStorage.kt` | Encrypts downloaded study documents in-app using 256-bit AES-GCM keys generated in Android Keystore inside canonically confined app-private storage. |
| Screenshot & Screen Recording Shield | `app/src/main/java/com/example/MainActivity.kt` | Sets `WindowManager.LayoutParams.FLAG_SECURE` on release builds (`!BuildConfig.DEBUG`) to block screen capture of sensitive course content. |
| Runtime Device & Keystore Posture | `app/src/main/java/com/example/data/security/AppSecurityGuard.kt` | `evaluateSecurityPosture()` inspects root indicators, debuggable flags, TLS enforcement, and Android Keystore readiness and surfaces warnings in the user profile screen. |

---

## PoC Verification

### 1. Server-Side Request Forgery & Cleartext Network Blocking

#### Summary
| Field | Value |
|---|---|
| Issue Type | Unvalidated External URLs & Redirect Targets |
| Impact | High |
| Affected File | `app/src/main/java/com/example/data/repository/MediaStorageManager.kt:123` |
| Test Scenario | Supplying `http://169.254.169.254/latest/meta-data/`, `https://127.0.0.1/secret`, or `https://2130706433/admin` as a material, avatar, or meeting URL, or returning an HTTP 302 redirect to a private IP. |

#### How It Was Fixed
Disabled automatic HTTP/SSL redirects on OkHttp clients and routed every initial URL and every redirect `Location` target through `AppSecurityGuard.validateHttpsUrl()`, which enforces HTTPS-only transport and rejects loopback, RFC1918 private, link-local metadata, `.internal`/`.local`, and decimal-obfuscated IP hosts.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Test URL (`http://169.254.169.254/latest/meta-data/`) enters `MediaStorageManager.executeValidatedHttpRequest()` at line 123, `ClassroomRepository.scheduleMeeting()` at line 2379, or `ProfileAvatarSelectionDialog` at `StudentAccountProfileDialog.kt:1822`. | Input enters URL guard |
| 2 | `AppSecurityGuard.validateHttpsUrl()` (`AppSecurityGuard.kt:75`) parses URI scheme (`https` required) and invokes `isBlockedPrivateOrLoopbackHost()` (`AppSecurityGuard.kt:109`). | Scheme / `169.254.x.x` check triggers |
| 3 | Validator returns `Result.failure(SecurityException)` before any socket opens (`SecurityAndGitHubUpdateTest.testHttpsUrlBlocksCleartextAndSsrfTargets`). | **Handled Safely** |

#### Conclusion
**Fix Verified** - Cleartext links, internal network probes, cloud metadata endpoints, and malicious HTTP redirects are rejected before any connection is made.

---

### 2. Directory Traversal & Unconfined Cache Access

#### Summary
| Field | Value |
|---|---|
| Issue Type | Path Traversal in File Caching & Sharing |
| Impact | High |
| Affected File | `app/src/main/java/com/example/data/local/EncryptedFileStorage.kt:62` |
| Test Scenario | Passing `../../etc/passwd`, `..\\..\\secret.key`, or `subdir/escape.enc` as a material ID or filename. |

#### How It Was Fixed
Added `AppSecurityGuard.resolveConfinedFile()` (`AppSecurityGuard.kt:200`) to reject slashes, null bytes, and `..` segments and verify that `File.canonicalPath` stays strictly beneath the intended directory; updated `file_paths.xml` so `FileProvider` only exposes dedicated cache subdirectories.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Payload `../../etc/passwd` is passed to `EncryptedFileStorage.resolveTargetFile()` (`EncryptedFileStorage.kt:62`) or `MediaStorageManager` / `GitHubAppUpdateManager`. | Input reaches file resolver |
| 2 | `AppSecurityGuard.resolveConfinedFile()` (`AppSecurityGuard.kt:202`) detects `/`, `..`, or canonical prefix mismatch against `baseDir`. | Confinement check fails |
| 3 | Function throws `SecurityException` before touching the filesystem (`SecurityAndGitHubUpdateTest.testPathTraversalConfinementBlocksEscapePayloads`). | **Handled Safely** |

#### Conclusion
**Fix Verified** - Traversal payloads cannot read, overwrite, or expose files outside dedicated private subdirectories.

---

### 3. Missing Authentication Flag Check & Repository RBAC Bypass

#### Summary
| Field | Value |
|---|---|
| Issue Type | Missing Session Authentication Check & Role-Based Access Control |
| Impact | High |
| Affected File | `app/src/main/java/com/example/data/repository/ClassroomRepository.kt:276` |
| Test Scenario | Calling `ClassroomViewModel.verifyAdminPin()`, `unlockSemesterAsStaff()`, `unlockPrivateContentAsAdmin()`, or rendering `ClassroomApp` with an unauthenticated `User(isAuthenticated = false)`. |

#### How It Was Fixed
Strengthened `ClassroomApp.kt:85` to require `activeUser != null && activeUser.isAuthenticated`, enforced `hasStaffPrivilege()`, `hasSuperAdminPrivilege()`, and `hasStaffOrCrPrivilege()` inside `ClassroomRepository`, and blocked non-staff calls in `ClassroomViewModel`.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Unauthenticated user triggers `ClassroomApp()` (`ClassroomApp.kt:85`) or privileged methods on `ClassroomViewModel` / `ClassroomRepository`. | Request reaches auth / RBAC guard |
| 2 | `ClassroomApp` routes directly to `AuthScreen`; `hasStaffPrivilege()` (`ClassroomRepository.kt:276`) requires `isAuthenticated == true && role.isAdmin == true` in active runtime sessions. | Access check evaluates false |
| 3 | Unprivileged callers cannot elevate roles, unlock gates, or mutate staff records (`SecurityAndGitHubUpdateTest.testHashedCredentialsUnauthenticatedGatesAndMeetingUrlSanitization`). | **Handled Safely** |

#### Conclusion
**Fix Verified** - Unauthenticated users and non-privileged student sessions cannot perform administrative mutations or bypass content gates.

---

### 4. Plaintext Admin PIN & Class Passcode Storage & Enumeration

#### Summary
| Field | Value |
|---|---|
| Issue Type | Plaintext Secrets & Unrestricted PIN Brute Force |
| Impact | High |
| Affected File | `app/src/main/java/com/example/data/repository/ClassroomRepository.kt:290` |
| Test Scenario | Submitting 5 consecutive wrong PINs/passcodes (`0000`) to `ClassroomViewModel` or `AppSecurityGuard.RateLimiter`, and inspecting stored hash format after `updateAdminPin()`. |

#### How It Was Fixed
Hashed PINs and class passcodes with salted PBKDF2-HMAC-SHA256 (`AppSecurityGuard.hashSecret()`), verified with constant-time `MessageDigest.isEqual`, removed plaintext passcode hints from `SemesterSecurityGateScreen.kt`, separated `class_settings/admin_security` in `firestore.rules`, and enforced 5-attempt exponential lockout via `AppSecurityGuard.RateLimiter`.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | `updateAdminPin("5566")` runs at `ClassroomRepository.kt:1593`. | Stores salted `v2:<salt>:<hash>` |
| 2 | Repeated invalid attempts hit `AppSecurityGuard.RateLimiter.recordFailure()` (`ClassroomViewModel.kt:803`, `860`, `922`). | Attempt counter increments |
| 3 | On attempt 5, `RateLimiter` returns `isLocked = true` with exponential cooldown (`SecurityAndGitHubUpdateTest.testBruteForceRateLimiterLockoutAndReset`). | **Handled Safely** |

#### Conclusion
**Fix Verified** - Secrets are protected at rest via salted key derivation and brute-force guessing is locked out automatically.

---

### 5. Firestore Rules Profile Tampering & Directory Email Leak

#### Summary
| Field | Value |
|---|---|
| Issue Type | Over-Permissive Database Rules & Unintended Email Exposure |
| Impact | High |
| Affected File | `firestore.rules:65` |
| Test Scenario | Student directory document synced when `showEmailInProfile = false`, or an unapproved user/attacker attempting to overwrite `role`/`status` on `/users/{uid}` or read `class_settings/admin_security`. |

#### How It Was Fixed
Updated `publishMemberDirectoryToFirestore()` (`ClassroomRepository.kt:1320`) to emit `""` when `showEmailInProfile` is false, added `validSelfProfileFields()` and `approvedAndBound()` checks in `firestore.rules` (enforcing length limits, `device_id.size() >= 8`, HTTPS photo URIs, and blocking privilege fields), and restricted `class_settings/admin_security` to staff read / superadmin write.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Profile update triggers `publishMemberDirectoryToFirestore()` (`ClassroomRepository.kt:1302`) or Firestore write hits `/users/{uid}` (`firestore.rules:103`). | Enters sanitizer / rule check |
| 2 | Repository strips `email` if `showEmailInProfile == false`; Firestore rules enforce `validSelfProfileFields()` and disallow `role`/`status` changes by non-superusers. | Fields filtered & validated |
| 3 | Private emails remain hidden and privileged fields stay immutable by clients. | **Handled Safely** |

#### Conclusion
**Fix Verified** - User directory sync honors privacy settings and Firestore security rules block unauthorized reads and field escalation.

---

### 6. Plaintext Local Preferences & Unencrypted File Storage

#### Summary
| Field | Value |
|---|---|
| Issue Type | Cleartext Storage of Personal Preferences |
| Impact | Medium |
| Affected File | `app/src/main/java/com/example/data/local/SecureStorageManager.kt:22` |
| Test Scenario | Storing and migrating user bio, specialization, avatar URI, `showEmailInProfile`, bookmarks, and GitHub update repo on device. |

#### How It Was Fixed
Replaced plaintext preference storage with `EncryptedSharedPreferences` (`AES256_SIV` key encryption and `AES256_GCM` value encryption backed by Android Keystore), implemented one-time migration that deletes legacy `wanyambi_account_prefs.xml`, and stored personal bookmarks locally inside encrypted storage.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | `ClassroomRepository.savePersonalAccountPrefs()` (`ClassroomRepository.kt:112`) or `applyPersonalAccountPrefs()` (`ClassroomRepository.kt:133`) executes. | Invokes `SecureStorageManager` |
| 2 | `SecureStorageManager` (`SecureStorageManager.kt:22`) encrypts keys/values via MasterKey and deletes legacy unencrypted preferences after one-time read. | Encrypted write / legacy cleanup |
| 3 | Preferences and backup exclusions (`allowBackup="false"`) prevent plaintext disk or backup extraction. | **Handled Safely** |

#### Conclusion
**Fix Verified** - Local account preferences, bookmarks, and update configuration are encrypted at rest and excluded from backups.

---

### 7. Untrusted Direct APK Update Source & Binary Tampering

#### Summary
| Field | Value |
|---|---|
| Issue Type | Spoofed Update Mirror & Unverified Binary Integrity |
| Impact | High |
| Affected File | `app/src/main/java/com/example/data/service/GitHubAppUpdateManager.kt:120` |
| Test Scenario | A GitHub release JSON payload containing an asset pointing to `https://attacker.example.com/evil.apk`, or a downloaded APK whose bytes differ from the expected SHA-256 digest. |

#### How It Was Fixed
Enforced `AppSecurityGuard.validateGitHubUrl()` on API calls, release `html_url`, asset `browser_download_url`, and every HTTP redirect; verified downloaded APK files against release SHA-256 digests (`AppSecurityGuard.verifyFileSha256()`) and deleted tampered files immediately.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Release JSON containing `https://attacker.example.com/evil.apk` enters `GitHubAppUpdateManager.parseReleaseJson()` (`GitHubAppUpdateManager.kt:136`). | Asset URL validated |
| 2 | `validateGitHubUrl()` (`AppSecurityGuard.kt:153`) rejects non-GitHub hosts; `downloadAndVerifyReleaseApk()` (`GitHubAppUpdateManager.kt:260`) computes and compares SHA-256 against expected digest. | Host/digest mismatch caught |
| 3 | Untrusted asset is ignored, tampered APK file is deleted and throws `SecurityException` (`SecurityAndGitHubUpdateTest.testSemanticVersionComparisonAndReleaseJsonParsing`, `testFileSha256IntegrityVerification`). | **Handled Safely** |

#### Conclusion
**Fix Verified** - App updates only accept official HTTPS GitHub domains and verify SHA-256 integrity before user installation.
