/**
 * Script ya Mwanzo ya Kuteua Super Admin wa Kwanza (Bootstrap Super Admin)
 * 
 * Matumizi:
 * 1. Hakikisha umeweka faili la 'serviceAccountKey.json' kwenye mzizi wa mradi.
 * 2. Kwenye terminal:
 *    node scripts/set-superadmin.js <user_email_or_uid>
 * 
 * Mfano:
 *    node scripts/set-superadmin.js mkuu@wanyambiclass.ac.tz
 */

const admin = require("firebase-admin");
const path = require("path");
const fs = require("fs");

const serviceAccountPath = path.resolve(__dirname, "../serviceAccountKey.json");

if (!fs.existsSync(serviceAccountPath)) {
  console.error("❌ Hitilafu: 'serviceAccountKey.json' haikupatikana kwenye mzizi wa mradi.");
  console.error("Tafadhali pakua Service Account Key kutoka Firebase Console > Project Settings > Service accounts.");
  process.exit(1);
}

const serviceAccount = require(serviceAccountPath);

admin.initializeApp({
  credential: admin.credential.cert(serviceAccount)
});

async function setSuperAdmin(identifier) {
  try {
    let userRecord;
    if (identifier.includes("@")) {
      userRecord = await admin.auth().getUserByEmail(identifier);
    } else {
      userRecord = await admin.auth().getUser(identifier);
    }

    const uid = userRecord.uid;
    console.log(`🔍 Mtumiaji amepatikana: ${userRecord.email} (${uid})`);

    const currentClaims = userRecord.customClaims || {};
    const updatedClaims = {
      ...currentClaims,
      admin: true,
      superadmin: true
    };

    await admin.auth().setCustomUserClaims(uid, updatedClaims);
    await admin.auth().revokeRefreshTokens(uid);

    // Sasisha kwenye Firestore pia
    const db = admin.firestore();
    await db.collection("users").doc(uid).set({
      email: userRecord.email,
      name: userRecord.displayName || "Super Admin",
      role: "superadmin",
      status: "approved",
      updated_at: Date.now()
    }, { merge: true });

    // Rekodi kwenye audit logs
    await db.collection("audit_logs").add({
      event_type: "BOOTSTRAP_SUPERADMIN",
      user_id: uid,
      operator_id: "ADMIN_CLI_SCRIPT",
      device_id: "CLI_MACHINE",
      timestamp: Date.now(),
      details: `Super Admin wa kwanza ameteuliwa kwa script: ${userRecord.email}`
    });

    console.log(`✅ Haki za Super Admin zimewekwa kikamilifu kwa: ${userRecord.email}`);
    console.log("Tokens zimesasishwa na user anapata mamlaka kamili mara tu anapoingia.");
    process.exit(0);
  } catch (error) {
    console.error("❌ Hitilafu wakati wa kuteua Super Admin:", error.message);
    process.exit(1);
  }
}

const target = process.argv[2];
if (!target) {
  console.log("Maelekezo: node scripts/set-superadmin.js <barua_pepe_au_uid>");
  process.exit(1);
}

setSuperAdmin(target);
