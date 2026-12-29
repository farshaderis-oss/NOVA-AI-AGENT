package com.example.novaaiagent

import com.example.novaaiagent.platform.tools.DiagnosticCheckResult
import com.example.novaaiagent.platform.tools.DiagnosticScope
import com.example.novaaiagent.platform.tools.SafeDiagnosticsContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Test_SafeDiagnosticsContract {
    @Test
    fun allowsOnlyListedReadOnlyScopesAndDeniesShellOrScan() {
        val ok = SafeDiagnosticsContract.authorize("battery") as DiagnosticCheckResult.Permitted
        assertEquals(DiagnosticScope.BATTERY, ok.scope)
        assertTrue(ok.readOnly)

        assertEquals(DiagnosticCheckResult.Denied("FORBIDDEN_SHELL_OR_SCAN"), SafeDiagnosticsContract.authorize("nmap 192.168.1.1"))
        assertEquals(DiagnosticCheckResult.Denied("FORBIDDEN_SHELL_OR_SCAN"), SafeDiagnosticsContract.authorize("sh -c id"))
        assertEquals(DiagnosticCheckResult.Denied("UNLISTED_DIAGNOSTIC_SCOPE"), SafeDiagnosticsContract.authorize("wifi_passwords"))
    }
}
