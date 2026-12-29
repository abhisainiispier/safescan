package com.safescan.scanner.permissions

/**
 * Heuristic review labels for notable Android permissions. These labels are
 * indicators for user review, not proof of malicious behaviour.
 */
object PermissionRiskClassifier {
    private val highRisk = mapOf(
        "android.permission.READ_SMS" to ("Read SMS" to "Can read SMS messages, which may expose one-time codes and private conversations."),
        "android.permission.RECEIVE_SMS" to ("Receive SMS" to "Can receive SMS broadcasts and may process message contents."),
        "android.permission.SEND_SMS" to ("Send SMS" to "Can send text messages, potentially causing charges or abuse."),
        "android.permission.READ_CALL_LOG" to ("Read call history" to "Can access call-log details, including numbers and timestamps."),
        "android.permission.WRITE_CALL_LOG" to ("Modify call history" to "Can modify call-log records."),
        "android.permission.RECORD_AUDIO" to ("Record audio" to "Can access the microphone when Android grants access."),
        "android.permission.CAMERA" to ("Use camera" to "Can access camera hardware when Android grants access."),
        "android.permission.ACCESS_FINE_LOCATION" to ("Precise location" to "Can access precise device location when granted."),
        "android.permission.READ_CONTACTS" to ("Read contacts" to "Can access saved contact information."),
        "android.permission.READ_CALENDAR" to ("Read calendar" to "Can access calendar events and associated details."),
        "android.permission.SYSTEM_ALERT_WINDOW" to ("Display over other apps" to "Can draw overlays over other apps, which may be abused for deceptive screens."),
        "android.permission.REQUEST_INSTALL_PACKAGES" to ("Request package installation" to "Can request installation of other packages; review the app's purpose."),
        "android.permission.WRITE_CONTACTS" to ("Modify contacts" to "Can add or change saved contact information."),
        "android.permission.CALL_PHONE" to ("Place phone calls" to "Can initiate phone calls; review whether this is expected for the app."),
        "android.permission.ACCESS_BACKGROUND_LOCATION" to ("Background location" to "Can access location while the app is not in use when the user grants this access."),
        "android.permission.MANAGE_EXTERNAL_STORAGE" to ("Manage all files" to "Can request broad access to shared storage; review the app's purpose carefully.")
    )
    private val mediumRisk = mapOf(
        "android.permission.ACCESS_COARSE_LOCATION" to ("Approximate location" to "Can access approximate device location when granted."),
        "android.permission.READ_PHONE_STATE" to ("Read phone state" to "Can access certain phone and network state information."),
        "android.permission.READ_PHONE_NUMBERS" to ("Read phone numbers" to "Can access phone numbers associated with the device or subscriptions."),
        "android.permission.READ_EXTERNAL_STORAGE" to ("Read shared storage" to "Can request access to shared storage, subject to Android version and scoped-storage rules."),
        "android.permission.READ_MEDIA_IMAGES" to ("Read images" to "Can access images selected or made available under Android media permissions."),
        "android.permission.READ_MEDIA_VIDEO" to ("Read videos" to "Can access videos made available under Android media permissions."),
        "android.permission.READ_MEDIA_AUDIO" to ("Read audio" to "Can access audio files made available under Android media permissions."),
        "android.permission.BLUETOOTH_CONNECT" to ("Connect to Bluetooth devices" to "Can communicate with paired Bluetooth devices."),
        "android.permission.POST_NOTIFICATIONS" to ("Post notifications" to "Can send notifications that may be used for alerts or promotion.")
    )

    fun classify(permission: String): PermissionFinding? {
        val high = highRisk[permission]
        if (high != null) return PermissionFinding(permission, PermissionRisk.HIGH, high.first, high.second, false)
        val medium = mediumRisk[permission]
        if (medium != null) return PermissionFinding(permission, PermissionRisk.MEDIUM, medium.first, medium.second, false)
        return null
    }
}
