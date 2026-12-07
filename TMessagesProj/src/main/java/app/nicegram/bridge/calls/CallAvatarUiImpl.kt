package app.nicegram.bridge.calls

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import com.appvillis.core_ui.contract.calls.CallAvatarUi
import org.telegram.messenger.ImageLocation
import org.telegram.messenger.MessagesController
import org.telegram.messenger.UserConfig
import org.telegram.ui.Components.BackupImageView
import javax.inject.Inject

class CallAvatarUiImpl @Inject constructor() : CallAvatarUi {

    @Composable
    override fun Avatar(telegramId: Long, name: String, modifier: Modifier) {
        val account = UserConfig.selectedAccount
        val user by produceState(MessagesController.getInstance(account).getUser(telegramId), account, telegramId) {
            if (value == null) value = loadCallUserFromStorage(account, telegramId)
        }
        BoxWithConstraints(modifier = modifier) {
            val radius = with(LocalDensity.current) { minOf(maxWidth, maxHeight).roundToPx() / 2 }
            AndroidView(
                factory = { context -> BackupImageView(context) },
                modifier = Modifier.matchParentSize(),
                update = { view ->
                    view.setRoundRadius(radius)
                    val current = user
                    if (current?.photo != null) {
                        view.setImage(
                            ImageLocation.getForUserOrChat(current, ImageLocation.TYPE_BIG),
                            null,
                            ImageLocation.getForUserOrChat(current, ImageLocation.TYPE_SMALL),
                            null,
                            0,
                            current,
                        )
                    } else {
                        view.setImageDrawable(null)
                    }
                },
            )
        }
    }
}
