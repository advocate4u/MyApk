package com.myapk.assistant.automation

import org.junit.Assert.*
import org.junit.Test

class LocalCommandRouterTest {
    @Test fun routesSettingsWithoutClaimingToToggleThem() {
        assertEquals(AssistantCommand.OpenWifiSettings, LocalCommandRouter.parse("open wifi settings")?.command)
        assertEquals(AssistantCommand.OpenBluetoothSettings, LocalCommandRouter.parse("Bluetooth settings")?.command)
        assertEquals(AssistantCommand.OpenInternetSettings, LocalCommandRouter.parse("open mobile data settings")?.command)
        assertEquals(AssistantCommand.OpenPhoneControl("turn on bluetooth"), LocalCommandRouter.parse("turn on bluetooth")?.command)
        assertEquals(AssistantCommand.OpenPhoneControl("turn on wifi"), LocalCommandRouter.parse("turn on wifi")?.command)
    }

    @Test fun extractsAlarmAndValidatesTime() {
        assertEquals(AssistantCommand.SetAlarm(7, 30, null), LocalCommandRouter.parse("set alarm at 07:30")?.command)
        assertEquals(AssistantCommand.SetAlarm(7, 30, null), LocalCommandRouter.parse("set alarm for 7:30")?.command)
        assertEquals(AssistantCommand.SetAlarm(19, 30, null), LocalCommandRouter.parse("set alarm for 7:30 PM")?.command)
        assertEquals(AssistantCommand.SetAlarm(0, 5, null), LocalCommandRouter.parse("alarm at 12:05 AM")?.command)
        assertNull(LocalCommandRouter.parse("set alarm at 25:90"))
        assertNull(LocalCommandRouter.parse("set alarm at 13:90 PM"))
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
    @Test fun routesPhoneControlsAndSecretaryTasksToTheirDedicatedScreens() {
        assertEquals(AssistantCommand.OpenPhoneControl("turn on torch"), LocalCommandRouter.parse("turn on torch")?.command)
        assertEquals(AssistantCommand.OpenPhoneControl("open phone control center"), LocalCommandRouter.parse("open phone control center")?.command)
        assertEquals(AssistantCommand.OpenPhoneControl("पेयर नया डिवाइस"), LocalCommandRouter.parse("पेयर नया डिवाइस")?.command)
        assertEquals(AssistantCommand.OpenPhoneControl("connect new device"), LocalCommandRouter.parse("connect new device")?.command)
        assertEquals(AssistantCommand.OpenPhoneControl("turn off flashlight"), LocalCommandRouter.parse("turn off flashlight")?.command)
        assertEquals(AssistantCommand.OpenSecretary("schedule meeting"), LocalCommandRouter.parse("schedule meeting")?.command)
        assertEquals(AssistantCommand.OpenSecretary("मुझे रिमाइंडर सेट करना है"), LocalCommandRouter.parse("मुझे रिमाइंडर सेट करना है")?.command)
    }

    @Test fun recognizesCommonHindiAndHinglishPhoneControlPhrases() {
        listOf(
            "wifi chalu karo",
            "वाई-फाई चालू करो",
            "bluetooth connect karo",
            "connect headphones",
            "हेडफोन कनेक्ट करो",
            "mobile data off",
            "डेटा बंद करो",
            "इंटरनेट चालू करो",
            "flight mode on",
            "हवाई जहाज मोड बंद करो",
            "लाइट चालू करो",
            "turn on light",
            "do not disturb on"
        ).forEach { phrase ->
            assertEquals(
                "Expected phone-control routing for: $phrase",
                AssistantCommand.OpenPhoneControl(phrase),
                LocalCommandRouter.parse(phrase)?.command
            )
        }
    }

    @Test fun doesNotTreatGeneralConversationAsPhoneControl() {
        assertNull(LocalCommandRouter.parse("I am worried about my mobile data bill"))
        assertNull(LocalCommandRouter.parse("please explain what Bluetooth is"))
    }

    @Test fun everyParsedCommandRequiresExplicitReviewByDefault() {
        listOf(
            "open calendar", "schedule meeting", "open phone control",
            "open wifi settings", "open bluetooth settings", "call +919876543210",
            "send sms to 9876543210", "set alarm at 08:15"
        ).forEach { input ->
            assertTrue("Expected a supported command for: $input", LocalCommandRouter.parse(input)?.requiresUserReview == true)
        }
    }

    @Test fun parsesSpokenContactNamesWithoutManualNumbers() {
        assertEquals("Mom", (LocalCommandRouter.parse("call Mom")?.command as AssistantCommand.OpenDialer).contactName)
        val sms = LocalCommandRouter.parse("text Rahul saying I am running late")?.command as AssistantCommand.ComposeSms
        assertEquals("Rahul", sms.contactName)
        assertEquals("I am running late", sms.message)
        val hindi = LocalCommandRouter.parse("मुझे पापा को फोन करो")?.command as AssistantCommand.OpenDialer
        assertEquals("पापा", hindi.contactName)
    }

}
