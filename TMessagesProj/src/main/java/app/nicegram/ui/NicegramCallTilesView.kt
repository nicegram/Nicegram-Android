package app.nicegram.ui

import android.annotation.SuppressLint
import android.content.Context
import com.appvillis.nicegram.NicegramCallsHelper
import org.telegram.messenger.AndroidUtilities.dp
import org.telegram.messenger.R
import org.telegram.ui.Components.ProfileActionsView
import org.telegram.ui.Components.RecyclerListView

@SuppressLint("ViewConstructor")
class NicegramCallTilesView(context: Context) : ProfileActionsView(context, dp(ACTIONS_HEIGHT), true) {

    private var userId = 0L
    private var userName = ""

    init {
        tag = RecyclerListView.TAG_NOT_SECTION
        ngSetCustomActions(
            intArrayOf(KEY_NICEGRAM_CALL, KEY_CALL_WITH_LINK),
            intArrayOf(R.drawable.filled_profile_call_24, R.drawable.media_link_24),
            intArrayOf(R.drawable.outline_profile_call_24, R.drawable.media_link_24),
            arrayOf(
                NicegramCallsHelper.profileCallTitle(context),
                NicegramCallsHelper.profileConferenceCallTitle(context),
            ),
        )
        setOnActionClickListener { key, _, _ ->
            when (key) {
                KEY_NICEGRAM_CALL -> NicegramCallsHelper.openCall(context, userId, userName)
                KEY_CALL_WITH_LINK -> NicegramCallsHelper.openConferenceCall(context, userId, userName)
            }
        }
    }

    fun setUser(userId: Long, name: String) {
        this.userId = userId
        userName = name
    }

    private companion object {
        const val ACTIONS_HEIGHT = 74f
        const val KEY_NICEGRAM_CALL = 0
        const val KEY_CALL_WITH_LINK = 1
    }
}
