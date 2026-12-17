package com.myapk.assistant.knowledge

enum class RtiDraftLanguage { ENGLISH, HINDI }

data class RtiDraftRequest(
    val applicantName: String,
    val postalAddress: String,
    val publicAuthority: String,
    val subject: String,
    val background: String,
    val informationRequested: List<String>,
    val feeDetails: String = "",
    val contactDetails: String = "",
    val language: RtiDraftLanguage = RtiDraftLanguage.ENGLISH,
    val sourcePassages: List<KnowledgePassage> = emptyList()
)

/**
 * Deterministic offline RTI application template.
 * It formats user-supplied facts and questions; it does not invent legal advice or infer facts.
 */
object RtiDraftBuilder {
    private const val MAX_FIELD_CHARS = 4_000
    private const val MAX_QUESTIONS = 30
    private const val MAX_SOURCE_NOTES = 8

    fun build(request: RtiDraftRequest): String {
        val name = required(request.applicantName, "Applicant name")
        val address = required(request.postalAddress, "Postal address")
        val authority = required(request.publicAuthority, "Public authority")
        val subject = required(request.subject, "Subject")
        val questions = request.informationRequested
            .map { bounded(it, "Information item") }
            .filter { it.isNotBlank() }
        require(questions.isNotEmpty()) { "Enter at least one item of information requested." }
        require(questions.size <= MAX_QUESTIONS) { "Limit the request to $MAX_QUESTIONS information items." }
        val background = bounded(request.background, "Background")
        val fee = bounded(request.feeDetails, "Fee details")
        val contact = bounded(request.contactDetails, "Contact details")
        val sources = request.sourcePassages.take(MAX_SOURCE_NOTES)

        return if (request.language == RtiDraftLanguage.HINDI) {
            buildHindi(name, address, authority, subject, background, questions, fee, contact, sources)
        } else {
            buildEnglish(name, address, authority, subject, background, questions, fee, contact, sources)
        }
    }

    private fun buildEnglish(
        name: String, address: String, authority: String, subject: String, background: String,
        questions: List<String>, fee: String, contact: String, sources: List<KnowledgePassage>
    ) = buildString {
        appendLine("To,")
        appendLine("The State Public Information Officer / Central Public Information Officer,")
        appendLine(authority)
        appendLine()
        appendLine("Subject: Application under the Right to Information Act, 2005 — $subject")
        appendLine()
        appendLine("Sir/Madam,")
        appendLine("Kindly treat this as an application under the Right to Information Act, 2005. I request the following information held by or under the control of your public authority.")
        if (background.isNotBlank()) {
            appendLine()
            appendLine("Brief background:")
            appendLine(background)
        }
        appendLine()
        appendLine("Information requested:")
        questions.forEachIndexed { index, item -> appendLine("${index + 1}. $item") }
        appendLine()
        appendLine("Where any part of the requested information is held by another public authority, kindly transfer that part in accordance with Section 6(3) of the Act, where applicable, and inform me.")
        appendLine("Please provide the information in the requested available form and within the period prescribed by law. If additional fee is payable, kindly intimate the amount and calculation as required by the Act.")
        if (fee.isNotBlank()) {
            appendLine()
            appendLine("Application fee / payment details:")
            appendLine(fee)
        }
        if (sources.isNotEmpty()) {
            appendLine()
            appendLine("Local reference material consulted (verify the original document before filing):")
            sources.forEachIndexed { index, source ->
                appendLine("${index + 1}. ${source.sourceName}${source.pageNumber?.let { ", page $it" }.orEmpty()}")
                appendLine("   Extract: ${source.text.replace(Regex("\\s+"), " ").take(280)}")
            }
        }
        appendLine()
        appendLine("Applicant details:")
        appendLine(name)
        appendLine(address)
        if (contact.isNotBlank()) appendLine(contact)
        appendLine()
        appendLine("Date: ____________________")
        appendLine("Place: ___________________")
        appendLine()
        appendLine("Signature: ____________________")
        appendLine(name)
    }.trim()

    private fun buildHindi(
        name: String, address: String, authority: String, subject: String, background: String,
        questions: List<String>, fee: String, contact: String, sources: List<KnowledgePassage>
    ) = buildString {
        appendLine("सेवा में,")
        appendLine("राज्य / केंद्रीय लोक सूचना अधिकारी,")
        appendLine(authority)
        appendLine()
        appendLine("विषय: सूचना का अधिकार अधिनियम, 2005 के अंतर्गत आवेदन — $subject")
        appendLine()
        appendLine("महोदय / महोदया,")
        appendLine("कृपया इस पत्र को सूचना का अधिकार अधिनियम, 2005 के अंतर्गत आवेदन मानते हुए आपके लोक प्राधिकरण के पास उपलब्ध अथवा उसके नियंत्रणाधीन निम्नलिखित सूचना प्रदान करने की कृपा करें।")
        if (background.isNotBlank()) {
            appendLine()
            appendLine("संक्षिप्त पृष्ठभूमि:")
            appendLine(background)
        }
        appendLine()
        appendLine("मांगी गई सूचना:")
        questions.forEachIndexed { index, item -> appendLine("${index + 1}. $item") }
        appendLine()
        appendLine("यदि मांगी गई सूचना का कोई भाग किसी अन्य लोक प्राधिकरण के पास उपलब्ध हो, तो जहां लागू हो अधिनियम की धारा 6(3) के अनुसार संबंधित भाग स्थानांतरित कर मुझे सूचित करने की कृपा करें।")
        appendLine("कृपया सूचना विधि में निर्धारित अवधि के भीतर उपलब्ध कराएं। यदि अतिरिक्त शुल्क देय हो, तो अधिनियम के अनुसार उसकी राशि और गणना सूचित करें।")
        if (fee.isNotBlank()) {
            appendLine()
            appendLine("आवेदन शुल्क / भुगतान का विवरण:")
            appendLine(fee)
        }
        if (sources.isNotEmpty()) {
            appendLine()
            appendLine("स्थानीय संदर्भ सामग्री (दाखिल करने से पहले मूल दस्तावेज़ से सत्यापित करें):")
            sources.forEachIndexed { index, source ->
                appendLine("${index + 1}. ${source.sourceName}${source.pageNumber?.let { ", पृष्ठ $it" }.orEmpty()}")
                appendLine("   अंश: ${source.text.replace(Regex("\\s+"), " ").take(280)}")
            }
        }
        appendLine()
        appendLine("आवेदक का विवरण:")
        appendLine(name)
        appendLine(address)
        if (contact.isNotBlank()) appendLine(contact)
        appendLine()
        appendLine("दिनांक: ____________________")
        appendLine("स्थान: ____________________")
        appendLine()
        appendLine("हस्ताक्षर: ____________________")
        appendLine(name)
    }.trim()

    private fun required(value: String, label: String): String =
        bounded(value, label).also {
            require(it.isNotBlank()) { "$label is required." }
        }

    private fun bounded(value: String, label: String): String =
        clean(value).also {
            require(it.length <= MAX_FIELD_CHARS) { "$label is too long." }
        }

    private fun clean(value: String): String =
        value.replace("\u0000", "").trim()
}
