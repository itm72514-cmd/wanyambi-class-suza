import * as functions from "firebase-functions";
import * as admin from "firebase-admin";

admin.initializeApp();
const db = admin.firestore();

/**
 * Super Admin callable to assign or modify roles (custom claims).
 * Only a user with `superadmin === true` can invoke this.
 * Merges with existing claims and revokes refresh tokens to ensure immediate enforcement.
 */
export const setUserRole = functions.https.onCall(async (data, context) => {
  if (!context.auth) {
    throw new functions.https.HttpsError("unauthenticated", "Lazima uwe umeingia kwenye mfumo.");
  }

  // Super Admin validation
  if (context.auth.token.superadmin !== true) {
    throw new functions.https.HttpsError(
      "permission-denied",
      "Mamlaka ya Msimamizi Mkuu (Super Admin) pekee yanahitajika kutekeleza operesheni hii."
    );
  }

  const { targetUid, role } = data;
  if (!targetUid || typeof targetUid !== "string") {
    throw new functions.https.HttpsError("invalid-argument", "UID ya mtumiaji inahitajika.");
  }

  const validRoles = ["student", "admin", "superadmin"];
  if (!role || !validRoles.includes(role)) {
    throw new functions.https.HttpsError("invalid-argument", "Jukumu lililochaguliwa si sahihi.");
  }

  const targetUser = await admin.auth().getUser(targetUid);
  const currentClaims = targetUser.customClaims || {};

  const updatedClaims: Record<string, any> = {
    ...currentClaims,
    admin: role === "admin" || role === "superadmin",
    superadmin: role === "superadmin",
  };

  if (role === "student") {
    delete updatedClaims.admin;
    delete updatedClaims.superadmin;
  }

  await admin.auth().setCustomUserClaims(targetUid, updatedClaims);
  await admin.auth().revokeRefreshTokens(targetUid);

  // Update user document role in Firestore
  await db.collection("users").doc(targetUid).update({
    role: role,
    updated_at: Date.now(),
  });

  // Log in audit logs
  await db.collection("audit_logs").add({
    event_type: "ROLE_ASSIGNED",
    user_id: targetUid,
    operator_id: context.auth.uid,
    device_id: context.auth.token.device || "SERVER_API",
    timestamp: Date.now(),
    details: `Jukumu la ${role} limekabidhiwa kwa mtumiaji ${targetUid}`,
  });

  return { success: true, message: `Jukumu la ${role} limesasishwa kikamilifu.` };
});

/**
 * Device binding and verification on login.
 * Runs in a transaction to prevent race conditions.
 * Sets the `device` custom claim on the user's auth token.
 */
export const verifyDeviceAndLogin = functions.https.onCall(async (data, context) => {
  if (!context.auth) {
    throw new functions.https.HttpsError("unauthenticated", "Lazima uwe umeingia kwenye mfumo.");
  }

  const uid = context.auth.uid;
  const { deviceId } = data;

  if (!deviceId || typeof deviceId !== "string" || deviceId.trim().length < 8) {
    throw new functions.https.HttpsError("invalid-argument", "Namba ya kifaa (Device ID) haipo au si sahihi.");
  }

  const userRef = db.collection("users").doc(uid);

  return await db.runTransaction(async (transaction) => {
    const userDoc = await transaction.get(userRef);

    if (!userDoc.exists) {
      throw new functions.https.HttpsError("not-found", "Akaunti ya mtumiaji haikupatikana.");
    }

    const userData = userDoc.data()!;
    const status = userData.status || "pending";

    if (status === "pending") {
      throw new functions.https.HttpsError(
        "permission-denied",
        "Akaunti yako bado inasubiri kuidhinishwa na Msimamizi wa Chuo (Admin)."
      );
    }

    if (status === "blocked") {
      throw new functions.https.HttpsError(
        "permission-denied",
        "Akaunti hii imesimamishwa. Wasiliana na Uongozi wa Darasa."
      );
    }

    const boundDeviceId = userData.device_id;

    // First time login - bind device
    if (!boundDeviceId || boundDeviceId === "") {
      transaction.update(userRef, {
        device_id: deviceId,
        last_login_at: Date.now(),
      });

      // Set custom claim
      const user = await admin.auth().getUser(uid);
      const claims = { ...(user.customClaims || {}), device: deviceId };
      await admin.auth().setCustomUserClaims(uid, claims);

      await db.collection("audit_logs").add({
        event_type: "DEVICE_BOUND",
        user_id: uid,
        device_id: deviceId,
        timestamp: Date.now(),
        details: "Kifaa kimefungamanishwa na akaunti kwa mara ya kwanza.",
      });

      return { success: true, bound: true, message: "Kifaa kimefungamanishwa kikamilifu." };
    }

    // Existing device binding check
    if (boundDeviceId !== deviceId) {
      await db.collection("audit_logs").add({
        event_type: "DEVICE_BINDING_VIOLATION",
        user_id: uid,
        device_id: deviceId,
        timestamp: Date.now(),
        details: `Jaribio la kuingia kutoka kifaa kisicho sahihi. Kilichofungwa: ${boundDeviceId}, Kilichojaribu: ${deviceId}`,
      });

      throw new functions.https.HttpsError(
        "failed-precondition",
        "Akaunti hii imefungwa kwenye kifaa kingine. Wasiliana na Admin kuweka upya kifaa chako."
      );
    }

    // Matching device - ensure custom claim exists
    const user = await admin.auth().getUser(uid);
    const existingClaims = user.customClaims || {};
    if (existingClaims.device !== deviceId) {
      const claims = { ...existingClaims, device: deviceId };
      await admin.auth().setCustomUserClaims(uid, claims);
    }

    await db.collection("audit_logs").add({
      event_type: "USER_LOGIN",
      user_id: uid,
      device_id: deviceId,
      timestamp: Date.now(),
      details: "Mtumiaji ameingia kikamilifu kwenye kifaa chake kilichoidhinishwa.",
    });

    return { success: true, bound: true, message: "Umeingia kikamilifu." };
  });
});

/**
 * Super Admin callable to reset device lock for a student.
 */
export const resetDevice = functions.https.onCall(async (data, context) => {
  if (!context.auth) {
    throw new functions.https.HttpsError("unauthenticated", "Lazima uwe umeingia kwenye mfumo.");
  }

  // Admin or Super Admin check
  if (context.auth.token.admin !== true && context.auth.token.superadmin !== true) {
    throw new functions.https.HttpsError(
      "permission-denied",
      "Mamlaka ya Admin yanahitajika kuweka upya kifaa."
    );
  }

  const { targetUid } = data;
  if (!targetUid || typeof targetUid !== "string") {
    throw new functions.https.HttpsError("invalid-argument", "UID ya mtumiaji inahitajika.");
  }

  const userRef = db.collection("users").doc(targetUid);
  await userRef.update({
    device_id: "",
    updated_at: Date.now(),
  });

  // Remove device claim and revoke tokens
  const targetUser = await admin.auth().getUser(targetUid);
  const claims = { ...(targetUser.customClaims || {}) };
  delete claims.device;

  await admin.auth().setCustomUserClaims(targetUid, claims);
  await admin.auth().revokeRefreshTokens(targetUid);

  await db.collection("audit_logs").add({
    event_type: "DEVICE_RESET",
    user_id: targetUid,
    operator_id: context.auth.uid,
    device_id: context.auth.token.device || "ADMIN_CONSOLE",
    timestamp: Date.now(),
    details: `Kifaa cha mtumiaji ${targetUid} kimewekwa upya na Admin ${context.auth.uid}.`,
  });

  return { success: true, message: "Kifaa kimewekwa upya. Mwanafunzi ataweza kufungamanisha simu yake mpya." };
});

/**
 * Trigger when user status changes in Firestore.
 * If status is updated to 'blocked', revoke claims and refresh tokens immediately.
 */
export const onUserStatusUpdated = functions.firestore
  .document("users/{userId}")
  .onUpdate(async (change, context) => {
    const before = change.before.data();
    const after = change.after.data();
    const userId = context.params.userId;

    if (before.status !== "blocked" && after.status === "blocked") {
      await admin.auth().setCustomUserClaims(userId, {});
      await admin.auth().revokeRefreshTokens(userId);

      await db.collection("audit_logs").add({
        event_type: "ACCOUNT_BLOCKED",
        user_id: userId,
        device_id: after.device_id || "SYSTEM_TRIGGER",
        timestamp: Date.now(),
        details: `Akaunti ya ${userId} imezuiwa na token zote zimefutwa.`,
      });
    }
  });
