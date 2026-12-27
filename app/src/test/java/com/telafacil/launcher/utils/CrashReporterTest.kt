package com.telafacil.launcher.utils

import org.junit.Test

class CrashReporterTest {

    @Test
    fun `log and recordException are safe no-ops before Firebase initialization`() {
        CrashReporter.log("test breadcrumb")
        CrashReporter.recordException("UnitTest", IllegalStateException("expected"))
    }
}
