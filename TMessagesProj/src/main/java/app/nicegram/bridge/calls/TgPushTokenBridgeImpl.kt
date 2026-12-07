package app.nicegram.bridge.calls

import com.appvillis.core_domain.bridge.TgPushTokenBridge
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.suspendCancellableCoroutine
import timber.log.Timber
import javax.inject.Inject
import kotlin.coroutines.resume

class TgPushTokenBridgeImpl @Inject constructor() : TgPushTokenBridge {

    override suspend fun pushToken(): String? = try {
        suspendCancellableCoroutine { continuation ->
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                continuation.resume(if (task.isSuccessful) task.result else null)
            }
        }
    } catch (e: IllegalStateException) {
        Timber.e(e, "Firebase messaging is not available")
        null
    }
}
