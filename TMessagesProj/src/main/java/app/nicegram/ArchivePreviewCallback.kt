package app.nicegram

import com.appvillis.feature_account_export.domain.Account

internal class ArchivePreviewCallback(
    private val onParsed: (List<Account>) -> Unit,
    private val onFailure: (Throwable) -> Unit,
) : AccountsExportHelper.CompletionCallback<List<Account>> {
    override fun onSuccess(result: List<Account>) = onParsed(result)

    override fun onError(t: Throwable) = onFailure(t)
}
