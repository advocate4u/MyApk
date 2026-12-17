package com.myapk.assistant.knowledge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RtiDraftBuilderTest {
    private fun request(language: RtiDraftLanguage = RtiDraftLanguage.ENGLISH) = RtiDraftRequest(
        applicantName = "A. Mittal",
        postalAddress = "Karnal, Haryana",
        publicAuthority = "Municipal Committee, Karnal",
        subject = "Street-light maintenance",
        background = "Street lights have remained non-functional in the stated area.",
        informationRequested = listOf(
            "Provide copies of work orders issued during 2025.",
            "Provide the date-wise complaint register entries."
        ),
        feeDetails = "IPO details to be entered before filing.",
        contactDetails = "Mobile / email: __________________",
        language = language,
        sourcePassages = listOf(KnowledgePassage("RTI Act.pdf", 6, "Section 6 text"))
    )

    @Test fun englishDraftIncludesQuestionsTransferAndSourcePage() {
        val draft = RtiDraftBuilder.build(request())
        assertTrue(draft.contains("Right to Information Act, 2005"))
        assertTrue(draft.contains("1. Provide copies of work orders"))
        assertTrue(draft.contains("Section 6(3)"))
        assertTrue(draft.contains("RTI Act.pdf, page 6"))
        assertTrue(draft.contains("Extract: Section 6 text"))
        assertTrue(draft.contains("A. Mittal"))
    }

    @Test fun hindiDraftUsesHindiApplicationHeadings() {
        val draft = RtiDraftBuilder.build(request(RtiDraftLanguage.HINDI))
        assertTrue(draft.contains("सेवा में"))
        assertTrue(draft.contains("मांगी गई सूचना"))
        assertTrue(draft.contains("धारा 6(3)"))
    }

    @Test fun rejectsMissingApplicantOrQuestions() {
        val missingApplicant = request().copy(applicantName = " ")
        assertTrue(runCatching { RtiDraftBuilder.build(missingApplicant) }.isFailure)
        val noQuestions = request().copy(informationRequested = emptyList())
        assertTrue(runCatching { RtiDraftBuilder.build(noQuestions) }.isFailure)
    }

    @Test fun rejectsOversizedFieldsInsteadOfSilentlyTruncating() {
        val tooLong = request().copy(subject = "s".repeat(4_001))
        val error = runCatching { RtiDraftBuilder.build(tooLong) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test fun limitsNumberOfInformationItems() {
        val tooMany = request().copy(informationRequested = (1..31).map { "Question $it" })
        val error = runCatching { RtiDraftBuilder.build(tooMany) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }
}
