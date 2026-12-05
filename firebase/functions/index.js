/**
 * Firebase Cloud Functions (Node.js) for server-side FCM call wakeup notifications.
 * Deployed to Firebase Project `adwan-connect` so NO Firebase Admin / Service Account
 * keys ever exist inside the Android APK.
 */
const { onValueCreated } = require("firebase-functions/v2/database");
const admin = require("firebase-admin");

admin.initializeApp();

exports.onIncomingSignalingCreated = onValueCreated(
  {
    ref: "/adwan_signaling/{targetUuid}/{pushId}",
    instance: "adwan-connect-default-rtdb",
  },
  async (event) => {
    const signal = event.data.val();
    if (!signal) return null;

    if (
      signal.type !== "RING_WAKEUP" &&
      signal.type !== "CALL_CANCEL" &&
      signal.type !== "CALL_END" &&
      signal.type !== "CALL_TIMEOUT"
    ) {
      return null;
    }

    const targetUuid = event.params.targetUuid;
    const userSnap = await admin.database().ref(`/adwan_users/${targetUuid}`).once("value");
    const userRecord = userSnap.val();
    const fcmToken = userRecord && userRecord.fcmToken;
    if (!fcmToken) return null;

    return admin.messaging().send({
      token: fcmToken,
      android: {
        priority: "high",
        ttl: 30 * 1000,
      },
      data: {
        type: String(signal.type),
        callId: String(signal.callId || ""),
        senderUuid: String(signal.senderUuid || ""),
        senderName: String(signal.senderName || "Adwan Peer"),
        senderIp: String(signal.senderIp || ""),
        senderPort: String(signal.senderPort || 8443),
        senderFingerprint: String(signal.senderFingerprint || ""),
        senderAvatarUri: String(signal.senderAvatarUri || ""),
        isVideoCall: String(signal.isVideoCall !== false),
      },
    });
  }
);
