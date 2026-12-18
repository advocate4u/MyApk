package com.myapk.assistant.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantCoordinatorTest {
    @Test fun blankAndOversizedInputAreRejected() {
        assertEquals(AssistantUnderstanding.InvalidInput, AssistantCoordinator.understand("  "))
        assertEquals(AssistantUnderstanding.InvalidInput, AssistantCoordinator.understand("x".repeat(1001)))
    }

    @Test fun supportedCommandsAreReadyForReview() {
        assertTrue(AssistantCoordinator.understand("open calendar") is AssistantUnderstanding.Ready)
        assertTrue(AssistantCoordinator.understand("turn on bluetooth") is AssistantUnderstanding.Ready)
        assertTrue(AssistantCoordinator.understand("set alarm for 7:30") is AssistantUnderstanding.Ready)
    }

    @Test fun callsAndMessagesAskForRecipientWhenMissing() {
        assertTrue(AssistantCoordinator.understand("call") is AssistantUnderstanding.NeedsDetails)
        assertTrue(AssistantCoordinator.understand("send sms") is AssistantUnderstanding.NeedsDetails)
    }

    @Test fun unsupportedConversationIsNotPretendedToBeUnderstood() {
        assertEquals(AssistantUnderstanding.Unsupported, AssistantCoordinator.understand("tell me a story about space"))
    }

    @Test fun namedContactCommandsProceedToContactResolution() {
        assertTrue(AssistantCoordinator.understand("call Papa") is AssistantUnderstanding.Ready)
        assertTrue(AssistantCoordinator.understand("text Rahul saying I am late") is AssistantUnderstanding.Ready)
    }
}
