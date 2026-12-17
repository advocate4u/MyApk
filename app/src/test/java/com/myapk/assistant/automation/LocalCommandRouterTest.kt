package com.myapk.assistant.automation

import org.junit.Assert.*
import org.junit.Test

class LocalCommandRouterTest {
    @Test fun routesSettingsWithoutClaimingToToggleThem() {
        assertEquals(AssistantCommand.OpenWifiSettings, LocalCommandRouter.parse("open wifi settings")?.command)
        assertEquals(AssistantCommand.OpenBluetoothSettings, LocalCommandRouter.parse("Bluetooth settings")?.command)
        assertEquals(AssistantCommand.OpenInternetSettings, LocalCommandRouter.parse("open mobile data settings")?.command)
    }

    @Test fun extractsAlarmAndValidatesTime() {
        assertEquals(AssistantCommand.SetAlarm(7, 30, null), LocalCommandRouter.parse("set alarm at 07:30")?.command)
        assertNull(LocalCommandRouter.parse("set alarm at 25:90"))
    }

    @Test fun communicationRequiresReview() {
        val call = LocalCommandRouter.parse("call +919876543210")!!
        assertEquals(CommandRisk.SENSITIVE, call.risk)
        assertTrue(call.requiresUserReview)
        assertEquals(AssistantCommand.OpenDialer("+919876543210"), call.command)
    }

    @Test fun rejectsAmbiguousAndOversizedInput() {
        assertNull(LocalCommandRouter.parse("do the thing"))
        assertNull(LocalCommandRouter.parse("x".repeat(1001)))
        assertNull(LocalCommandRouter.parse("   "))
    }
}
