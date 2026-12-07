package app.nicegram

import android.content.Context
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import com.appvillis.core_domain.usecase.usernotes.GetTgUserNoteUseCase
import com.appvillis.core_navigation.UserNotesRoute
import com.appvillis.feature_user_notes.R
import com.appvillis.feature_user_notes.api.UserNotesEntryPoint
import dagger.hilt.EntryPoints
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.UserConfig
import org.telegram.messenger.Utilities

object UserNotesHelper {

    private fun entryPoint() =
        EntryPoints.get(ApplicationLoader.applicationContext, UserNotesEntryPoint::class.java)

    private fun ownerId(currentAccount: Int): Long = UserConfig.getInstance(currentAccount).getClientUserId()

    @JvmStatic
    fun observeNote(currentAccount: Int, userId: Long, onNote: Utilities.Callback<String>): DisposableHandle {
        val entryPoint = entryPoint()
        val param = GetTgUserNoteUseCase.Param(ownerId(currentAccount), userId)
        val job = entryPoint.appScope().launch {
            val scope = this
            entryPoint.getTgUserNoteUseCase()(param)
                .distinctUntilChanged()
                .collect { note ->
                    AndroidUtilities.runOnUIThread {
                        if (scope.isActive) onNote.run(note.orEmpty())
                    }
                }
        }
        return DisposableHandle { job.cancel() }
    }

    @JvmStatic
    fun openEdit(context: Context?, currentAccount: Int, userId: Long) {
        NgNavigation.open(context, UserNotesRoute.EditNote(ownerId(currentAccount), userId))
    }

    @JvmStatic
    fun rowText(note: String, accentColor: Int): CharSequence {
        if (note.isNotBlank()) return note.trim()
        val text = ApplicationLoader.applicationContext.getString(R.string.NgUserNotes_SetNote)
        return SpannableString(text).apply {
            setSpan(ForegroundColorSpan(accentColor), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    @JvmStatic
    fun rowLabel(): String = ApplicationLoader.applicationContext.getString(R.string.NgUserNotes_Note).lowercase()
}
