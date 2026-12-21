package app.nicegram

import org.junit.Assert.assertEquals
import org.junit.Test
import org.telegram.tgnet.TLRPC

class PrivacyFailureDiagnosticTest {
    @Test fun distinguishesRejectedRpcFromUnexpectedReplyWithoutRecordingPayload() {
        assertEquals("setPrivacy failed: rule=7 rpc=403 response=null", privacyRuleFailureDiagnostic(7, 403, null))
        val response = TLRPC.TL_error().apply { text = "private fixture" }
        assertEquals("setPrivacy failed: rule=7 rpc=none response=TL_error", privacyRuleFailureDiagnostic(7, null, response))
    }
}
