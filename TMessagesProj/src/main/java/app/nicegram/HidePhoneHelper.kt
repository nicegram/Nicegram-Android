package app.nicegram

import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ContactsController
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.tgnet.TLRPC

object HidePhoneHelper {

    @JvmStatic
    fun isOwnPhoneHidden(currentAccount: Int, user: TLRPC.User?): Boolean =
        user != null &&
            user.id == UserConfig.getInstance(currentAccount).getClientUserId() &&
            PrefsHelper.hidePhoneNumber(currentAccount)

    @JvmStatic
    fun getUserName(currentAccount: Int, user: TLRPC.User?): String {
        val name = UserObject.getUserName(user)
        if (user == null || !isOwnPhoneHidden(currentAccount, user)) return name
        val formattedName = AndroidUtilities.removeRTL(
            AndroidUtilities.removeDiacritics(ContactsController.formatName(user.first_name, user.last_name))
        )
        if (formattedName.isNotEmpty()) return name
        val username = UserObject.getPublicUsername(user)
        return if (username.isNullOrEmpty()) formattedName else "@$username"
    }
}
