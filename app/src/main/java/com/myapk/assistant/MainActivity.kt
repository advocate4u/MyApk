package com.myapk.assistant

import android.Manifest
import android.app.Activity
import android.net.Uri
import android.provider.Settings
import android.os.Build
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.View
import android.widget.*
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.graphics.Color
import android.text.InputType
import android.speech.tts.TextToSpeech
import java.util.Locale
import java.io.File
import com.myapk.assistant.automation.AssistantCommand
import com.myapk.assistant.automation.LocalCommandRouter
import com.myapk.assistant.core.config.AssistantSettings
import com.myapk.assistant.security.ActionDispatchResult
import com.myapk.assistant.security.ActionRisk
import com.myapk.assistant.security.InstructionOrigin
import com.myapk.assistant.security.ProposedAction
import com.myapk.assistant.security.SecurityStore
import com.myapk.assistant.knowledge.KnowledgeTextCache
import com.myapk.assistant.speech.OfflineAudioRecorder
import com.myapk.assistant.speech.SpeechModelStore
import com.myapk.assistant.speech.WhisperNative
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var editor: EditText
    private lateinit var language: Spinner
    private var recognizer: SpeechRecognizer? = null
    @Volatile private var listening = false
    @Volatile private var pendingDictationStart = false
    private var micButton: Button? = null
    private var micStatusView: TextView? = null
    private var offlineRecorder: OfflineAudioRecorder? = null
    private val speechExecutor = Executors.newSingleThreadExecutor()
    // Document OCR/import work must not queue behind time-sensitive microphone recording.
    private val knowledgeExecutor = Executors.newSingleThreadExecutor()
    // Plaintext extraction is cached in bounded process memory only; never persisted.
    private val knowledgeTextCache = KnowledgeTextCache()
    private val speechModels by lazy { SpeechModelStore(this) }
    private val speechModelRequestCode = 2402
    private val knowledgeRequestCode = 2403
    private var selectedTab = "Home"
    private var backToHome: (() -> Unit)? = null
    private val knowledgeDir by lazy { File(filesDir, "knowledge-documents").apply { mkdirs() } }
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeakAfterInit = false
    private var pendingAssistantSpeech: String? = null
    private var commandInput: EditText? = null
    private var voiceCommandMode = false
    private var pendingFollowUpPrefix: String? = null
    private var pendingContactInstruction: String? = null
    private var ttsStatusView: TextView? = null
    private val languages = listOf("Auto detect" to "auto", "हिन्दी (भारत)" to "hi-IN", "English (India)" to "en-IN")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Thread {
            try {
                SecurityStore(applicationContext).use { it.auditLog.append("APP_SESSION_STARTED") }
            } catch (error: Exception) {
                android.util.Log.e("MyAssistSecurity", "Encrypted audit log could not be opened", error)
            }
        }.start()
        buildUi()
        // Use the Android system-selected TTS engine. MyAssist does not bundle or download voices.
        tts = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            runOnUiThread {
                updateTtsStatus()
                if (!ttsReady) {
                    pendingSpeakAfterInit = false
                    toast("The phone's selected text-to-speech engine could not start. Check system TTS settings.")
                } else {
                    pendingAssistantSpeech?.let { message ->
                        pendingAssistantSpeech = null
                        speakAssistantMessage(message)
                    }
                    if (pendingSpeakAfterInit) {
                        pendingSpeakAfterInit = false
                        speakText()
                    }
                }
            }
        }
        if (intent?.action == Intent.ACTION_PROCESS_TEXT) {
            editor.setText(intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty())
        }
        handleQuickAction(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!intent?.getStringExtra("myassist_open_tab").isNullOrBlank()) buildUi()
        else handleQuickAction(intent)
    }

    private fun handleQuickAction(source: Intent?) {
        when (source?.getStringExtra(EdgeHandleService.EXTRA_QUICK_ACTION)) {
            EdgeHandleService.ACTION_DICTATE -> {
                editor.requestFocus()
                editor.post { startDictation() }
            }
            EdgeHandleService.ACTION_CLIPBOARD -> {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = clipboard.primaryClip
                if (clip != null && clip.itemCount > 0) {
                    editor.setText(clip.getItemAt(0).coerceToText(this))
                    editor.setSelection(editor.text.length)
                    toast("Clipboard text loaded. Review before sharing.")
                } else toast("Clipboard is empty.")
            }
        }
    }

    private fun buildUi() {
        window.statusBarColor = MyAssistDesign.PAGE
        window.navigationBarColor = MyAssistDesign.PAGE
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(8))
            setBackgroundColor(MyAssistDesign.PAGE)
            // Android 15+ enforces edge-to-edge for targetSdk 35. Keep the header and
            // bottom tab bar inside the system-bar/gesture insets on Samsung One UI too.
            setOnApplyWindowInsetsListener { view, insets ->
                val leftInset: Int
                val topInset: Int
                val rightInset: Int
                val bottomInset: Int
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
                    val ime = insets.getInsets(android.view.WindowInsets.Type.ime())
                    leftInset = bars.left
                    topInset = bars.top
                    rightInset = bars.right
                    bottomInset = maxOf(bars.bottom, if (insets.isVisible(android.view.WindowInsets.Type.ime())) ime.bottom else 0)
                } else {
                    leftInset = insets.systemWindowInsetLeft
                    topInset = insets.systemWindowInsetTop
                    rightInset = insets.systemWindowInsetRight
                    bottomInset = insets.systemWindowInsetBottom
                }
                view.setPadding(
                    leftInset + dp(18),
                    topInset + dp(12),
                    rightInset + dp(18),
                    bottomInset + dp(10)
                )
                insets
            }
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), dp(5), dp(4), dp(10)) }
        val logo = ImageView(this).apply { setImageResource(R.drawable.myassist_logo); scaleType = ImageView.ScaleType.FIT_CENTER; contentDescription = "MyAssist logo" }
        header.addView(logo, LinearLayout.LayoutParams(dp(42), dp(42)))
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(12, 0, 0, 0) }
        brand.addView(TextView(this).apply { text = "MyAssist"; textSize = 22f; typeface = Typeface.create("sans-serif", Typeface.BOLD); setTextColor(MyAssistDesign.INK) })
        brand.addView(TextView(this).apply { text = "YOUR PRIVATE ON-DEVICE ASSISTANT"; textSize = 9f; letterSpacing = 0.08f; setTextColor(MyAssistDesign.MUTED) })
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(header)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { clipToPadding = false; isFillViewport = false; overScrollMode = View.OVER_SCROLL_NEVER; setPadding(0, 0, 0, dp(12)); addView(content) }
        var navView: LinearLayout? = null
        fun show(tab: String) {
            selectedTab = tab
            navView?.let { bar ->
                for (index in 0 until bar.childCount) {
                    val item = bar.getChildAt(index) as? LinearLayout ?: continue
                    val active = item.tag == tab
                    item.background = if (active) MyAssistDesign.selectedNavBackground(this@MainActivity) else null
                    for (childIndex in 0 until item.childCount) {
                        (item.getChildAt(childIndex) as? TextView)?.setTextColor(
                            if (active) MyAssistDesign.ACCENT else MyAssistDesign.MUTED
                        )
                    }
                }
            }
            content.removeAllViews()
            content.addView(TextView(this).apply {
                text = when (tab) { "Home" -> "Good day"; "Assistant" -> "Assistant"; "Knowledge" -> "Knowledge Studio"; else -> "Settings" }
                textSize = 28f; typeface = Typeface.create("sans-serif", Typeface.BOLD); setTextColor(MyAssistDesign.INK)
                setPadding(dp(2), dp(10), dp(2), dp(10))
            })
            when (tab) {
                "Home" -> {
                    val hero = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(20), dp(22), dp(20), dp(22))
                        background = MyAssistDesign.heroBackground(this@MainActivity)
                    }
                    hero.addView(TextView(this).apply {
                        text = "YOUR PRIVATE ASSISTANT"
                        textSize = 11f; letterSpacing = 0.1f
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        setTextColor(MyAssistDesign.ACCENT)
                    })
                    hero.addView(TextView(this).apply {
                        text = "How can I help?"
                        textSize = 27f; typeface = Typeface.create("sans-serif", Typeface.BOLD)
                        setTextColor(MyAssistDesign.INK)
                        setPadding(0, dp(8), 0, dp(4))
                    })
                    hero.addView(TextView(this).apply {
                        text = "Speak naturally in Hindi or English. Call contacts, manage your phone, write and organise your day — privately on this device."
                        textSize = 14f; setTextColor(MyAssistDesign.MUTED)
                        setLineSpacing(dp(3).toFloat(), 1f)
                    })
                    hero.addView(button("🎙  Talk to MyAssist") {
                        show("Assistant")
                        editor.post { voiceCommandMode = true; startDictation() }
                    }.apply {
                        background = MyAssistDesign.primaryButtonBackground(this@MainActivity)
                        setTextColor(Color.WHITE)
                        layoutParams = LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(16) }
                    })
                    content.addView(hero, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8); bottomMargin = dp(12) })

                    // Home is the single entry point for supported assistant instructions.
                    val homeInstruction = EditText(this).apply {
                        hint = "Try: Call Papa • कल सुबह 9 बजे याद दिलाना • Turn on Bluetooth"
                        minLines = 2
                        maxLines = 3
                        textSize = 15f
                        setPadding(dp(14), dp(13), dp(14), dp(13))
                        setTextColor(MyAssistDesign.INK)
                        background = MyAssistDesign.fieldBackground(this@MainActivity)
                        contentDescription = "Enter a Hindi or English instruction for MyAssist"
                    }
                    content.addView(sectionLabel("ASK MYASSIST", "Enter a supported Hindi or English instruction. MyAssist will show what it understood before opening another app or changing a setting."))
                    content.addView(homeInstruction, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
                    content.addView(button("Review instruction  →") {
                        val instruction = homeInstruction.text.toString().trim()
                        if (instruction.isBlank()) toast("Type an instruction or use the voice button.")
                        else {
                            show("Assistant")
                            commandInput?.setText(instruction)
                            reviewLocalInstruction(instruction)
                        }
                    })
                    content.addView(button("🎙  Speak an instruction") {
                        show("Assistant")
                        editor.post { voiceCommandMode = true; startDictation() }
                    })

                    content.addView(TextView(this).apply {
                        text = "QUICK ACTIONS"
                        textSize = 12f; letterSpacing = 0.08f
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        setTextColor(MyAssistDesign.MUTED)
                        setPadding(dp(4), dp(8), dp(4), dp(8))
                    })
                    val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    row1.addView(quickTile("✍", "Write", "Draft, edit and listen") { show("Assistant") }, LinearLayout.LayoutParams(0, dp(112), 1f).apply { rightMargin = dp(6) })
                    row1.addView(quickTile("⌕", "Phone controls", "Wi-Fi, Bluetooth, torch") {
                        startActivity(Intent(this@MainActivity, PhoneControlActivity::class.java))
                    }, LinearLayout.LayoutParams(0, dp(112), 1f).apply { leftMargin = dp(6) })
                    content.addView(row1)
                    val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    row2.addView(quickTile("▤", "Knowledge", "Your private library") { show("Knowledge") }, LinearLayout.LayoutParams(0, dp(112), 1f).apply { rightMargin = dp(6) })
                    row2.addView(quickTile("▦", "Secretary", "Meetings and reminders") {
                        startActivity(Intent(this@MainActivity, SecretaryActivity::class.java))
                    }, LinearLayout.LayoutParams(0, dp(112), 1f).apply { leftMargin = dp(6) })
                    content.addView(row2)

                    content.addView(sectionLabel("FLOATING ASSISTANT", "A movable shortcut that can appear alongside your keyboard."))
                    content.addView(button("Enable floating assistant") { enableEdgeHandle() })
                    content.addView(sectionLabel("KEYBOARD INTEGRATION", "Connect keyboard detection so the assistant can appear when you type."))
                    content.addView(button("Keyboard detection setup  →") {
                        startActivity(Intent(this@MainActivity, KeyboardSetupActivity::class.java))
                    })
                    content.addView(TextView(this).apply {
                        text = "●  PRIVATE BY DESIGN     •     HINDI + ENGLISH     •     ON-DEVICE PROCESSING"
                        textSize = 10f; letterSpacing = 0.02f
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        setTextColor(MyAssistDesign.SUCCESS)
                        gravity = Gravity.CENTER
                        setPadding(dp(8), dp(18), dp(8), dp(10))
                    })
                }
                "Assistant" -> {
                    val assistantBanner = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(16), dp(16), dp(16), dp(14))
                        background = MyAssistDesign.heroBackground(this@MainActivity)
                    }
                    assistantBanner.addView(TextView(this).apply {
                        text = "🤖  MyAssist Assistant"
                        textSize = 19f
                        typeface = Typeface.create("sans-serif", Typeface.BOLD)
                        setTextColor(MyAssistDesign.INK)
                    })
                    assistantBanner.addView(TextView(this).apply {
                        text = "Hindi • English • Hinglish   |   Offline on this device"
                        textSize = 12f
                        setTextColor(MyAssistDesign.MUTED)
                        setPadding(0, dp(4), 0, 0)
                    })
                    assistantBanner.addView(TextView(this).apply {
                        text = "Namaste! Main aapki kaise madad kar sakta hoon?\n\nAsk me to draft, dictate, read text, or review a supported phone instruction."
                        textSize = 14f
                        setTextColor(MyAssistDesign.INK)
                        setPadding(dp(14), dp(12), dp(14), dp(12))
                        background = MyAssistDesign.cardBackground(this@MainActivity)
                    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
                    content.addView(assistantBanner, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
                    val assistantActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
                    assistantActions.addView(button("🎙 Speak") { voiceCommandMode = false; startDictation() }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(4) })
                    assistantActions.addView(button("⌨ Type") { editor.requestFocus(); val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager; imm.showSoftInput(editor, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT) }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { leftMargin = dp(4); rightMargin = dp(4) })
                    assistantActions.addView(button("✍ Draft") { editor.requestFocus(); toast("Write your draft below. Use Clean, Read aloud or Share when ready.") }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { leftMargin = dp(4); rightMargin = dp(4) })
                    assistantActions.addView(button("🔊 Read") { speakText() }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { leftMargin = dp(4) })
                    content.addView(assistantActions, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
                    content.addView(sectionLabel("WRITE & DICTATE", "Your draft stays on this device. Offline dictation requires an imported Whisper model."))
                    language = Spinner(this).apply {
                        adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, languages.map { it.first })
                        background = MyAssistDesign.fieldBackground(this@MainActivity)
                        setPadding(dp(12), dp(8), dp(12), dp(8))
                    }
                    language.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                        override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
                        override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                            updateTtsStatus()
                        }
                    }
                    content.addView(language, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(8); bottomMargin = dp(8) })
                    editor = EditText(this).apply {
                        hint = "Type your draft or dictate in Hindi / English…"
                        gravity = Gravity.TOP or Gravity.START
                        minLines = 7
                        textSize = 16f
                        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                        setPadding(dp(14), dp(14), dp(14), dp(14))
                        setTextColor(Color.rgb(35, 52, 75))
                        setHintTextColor(Color.rgb(130, 143, 160))
                        background = MyAssistDesign.fieldBackground(this@MainActivity)
                    }
                    content.addView(editor, LinearLayout.LayoutParams(-1, dp(230)))
                    content.addView(sectionLabel("PHONE INSTRUCTIONS", "Speak a command or type one. Say a contact name instead of entering a number; MyAssist looks it up on your phone and asks you to confirm."))
                    val commandEditor = EditText(this).apply {
                        hint = "Say: Call Mom / Text Rahul saying I am late / Turn on flashlight / Set alarm for 7:30"
                        minLines = 2
                        maxLines = 3
                        textSize = 14f
                        setPadding(dp(14), dp(12), dp(14), dp(12))
                        setTextColor(Color.rgb(35,52,75))
                        background = MyAssistDesign.fieldBackground(this@MainActivity)
                    }
                    commandInput = commandEditor
                    content.addView(commandEditor, LinearLayout.LayoutParams(-1, dp(82)).apply { topMargin = dp(8) })
                    content.addView(button("Review instruction") { reviewLocalInstruction(commandInput?.text?.toString().orEmpty()) })
                    content.addView(TextView(this).apply {
                        text = "Try: Call Mom • Text Rahul saying I am running late • turn on flashlight • open Wi-Fi • remind me to call Dad. Contact lookup requires your permission. Calls and messages still open for your final approval."
                        textSize = 12f
                        setTextColor(Color.rgb(90,105,125))
                        setPadding(dp(4), dp(6), dp(4), dp(10))
                    })
                    content.addView(sectionLabel("VOICE INPUT", "Offline dictation needs a speech model imported from your phone."))
                    val voiceActions = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(0, dp(8), 0, dp(4))
                    }
                    micButton = Button(this).apply {
                        text = "🎙  Start dictation"
                        isAllCaps = false
                        textSize = 14f
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        setTextColor(Color.rgb(31, 68, 111))
                        background = MyAssistDesign.buttonBackground(this@MainActivity)
                        minHeight = dp(50)
                        contentDescription = "Start offline voice dictation"
                        setOnClickListener { if (listening) stopDictation() else startDictation() }
                    }
                    voiceActions.addView(micButton, LinearLayout.LayoutParams(-1, -2))
                    voiceActions.addView(button("🎙 Voice phone command") {
                        voiceCommandMode = true
                        startDictation()
                    })
                    voiceActions.addView(button("Import model") { chooseSpeechModel() })
                    content.addView(voiceActions)
                    micStatusView = TextView(this).apply {
                        textSize = 12f
                        setTextColor(Color.rgb(75, 85, 100))
                        setPadding(dp(12), dp(10), dp(12), dp(10))
                        background = MyAssistDesign.cardBackground(this@MainActivity)
                        text = speechStatusMessage()
                    }
                    content.addView(micStatusView)
                    content.addView(button("Use dictated text as instruction") {
                        val dictated = editor.text.toString().trim()
                        if (dictated.isBlank()) toast("Dictate an instruction first.")
                        else {
                            commandInput?.setText(dictated.take(1000))
                            reviewLocalInstruction(dictated)
                        }
                    })
                    ttsStatusView = TextView(this).apply {
                        textSize = 12f; setTextColor(Color.rgb(75,85,100))
                        setPadding(dp(12), dp(10), dp(12), dp(10))
                        background = MyAssistDesign.cardBackground(this@MainActivity)
                    }
                    content.addView(ttsStatusView)
                    content.addView(sectionLabel("WRITING TOOLS", "Clean, convert, listen to, copy or share your draft."))
                    content.addView(button("Phone text-to-speech settings") { openTtsSettings() })
                    content.addView(button("Clean text") { cleanText() }); content.addView(button("Roman Hindi to हिन्दी") { transliterate() }); content.addView(button("Read aloud") { speakText() }); content.addView(button("Stop reading") { tts?.stop() }); content.addView(button("Copy") { copyText() }); content.addView(button(if (intent?.action == Intent.ACTION_PROCESS_TEXT) "Apply to field" else "Share") { if (intent?.action == Intent.ACTION_PROCESS_TEXT) applyToField() else shareText() }); if (intent?.action != Intent.ACTION_PROCESS_TEXT) content.addView(button("Preview & insert at cursor") { previewAndInsertAtCursor() }); content.addView(button("Create RTI draft from local library") { showRtiDraftDialog() }); content.addView(button("Import offline speech model") { chooseSpeechModel() })
                    updateTtsStatus()
                }
                "Knowledge" -> {
                    val knowledgeHero = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(16), dp(16), dp(16), dp(16))
                        background = MyAssistDesign.heroBackground(this@MainActivity)
                    }
                    knowledgeHero.addView(TextView(this).apply { text = "📚  Knowledge Studio"; textSize = 20f; typeface = Typeface.DEFAULT_BOLD; setTextColor(MyAssistDesign.INK) })
                    knowledgeHero.addView(TextView(this).apply { text = "Your private document library • local search & Q&A"; textSize = 12f; setTextColor(MyAssistDesign.MUTED); setPadding(0, dp(4), 0, 0) })
                    content.addView(knowledgeHero, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
                    content.addView(sectionLabel("MY DOCUMENTS", "Import Acts, rules, judgments, notices and reference files. Supported imports are encrypted on this device."))
                    content.addView(button("＋  Add documents or images") { chooseKnowledgeDocuments() })
                    val docs = knowledgeDir.listFiles()?.filter { it.isFile && !it.name.endsWith(".partial") }?.sortedByDescending { it.lastModified() }.orEmpty()
                    content.addView(sectionLabel("SAVED DOCUMENTS", "${docs.size} file(s) on this device"))
                    val knowledgeQuery = EditText(this).apply {
                        hint = "Search your saved Acts, rules and documents…"
                        setSingleLine(true)
                        textSize = 15f
                        setPadding(dp(14), dp(12), dp(14), dp(12))
                        background = MyAssistDesign.fieldBackground(this@MainActivity)
                        setTextColor(Color.rgb(35,52,75))
                        setHintTextColor(Color.rgb(130,143,160))
                    }
                    content.addView(knowledgeQuery)
                    content.addView(button("⌕  Ask from files") {
                        val query = knowledgeQuery.text.toString().trim()
                        if (query.isBlank()) {
                            toast("Enter a question or search phrase first.")
                        } else if (docs.isEmpty()) {
                            toast("Add a document to Knowledge Studio first.")
                        } else {
                            toast("Searching documents locally…")
                            knowledgeExecutor.execute {
                                val passages = mutableListOf<com.myapk.assistant.knowledge.KnowledgePassage>()
                                val skipped = mutableListOf<String>()
                                docs.forEach { file ->
                                    runCatching {
                                        val extracted = extractKnowledgeText(file)
                                        passages += com.myapk.assistant.knowledge.KnowledgeSearchEngine.passages(knowledgeDisplayName(file), extracted)
                                    }.onFailure { skipped += file.name }
                                }
                                val results = com.myapk.assistant.knowledge.KnowledgeSearchEngine.search(query, passages, 5)
                                runOnUiThread {
                                    if (isFinishing || isDestroyed) return@runOnUiThread
                                    val message = buildString {
                                        if (results.isEmpty()) append("No matching passages found in the locally readable documents.")
                                        results.forEachIndexed { index, result ->
                                            if (index > 0) append("\n\n")
                                            append(result.passage.sourceName)
                                            result.passage.pageNumber?.let { append(" • page ").append(it) }
                                            append("\n").append(result.passage.text)
                                        }
                                        if (skipped.isNotEmpty()) append("\n\nCould not read: ").append(skipped.joinToString())
                                        append("\n\nThese are retrieved source passages, not an AI-generated legal opinion. Verify the original document before relying on it.")
                                    }
                                    val body = TextView(this@MainActivity).apply {
                                        text = message
                                        textSize = 14f
                                        setTextIsSelectable(true)
                                        setPadding(24, 16, 24, 16)
                                    }
                                    val scrollResults = ScrollView(this@MainActivity).apply { addView(body) }
                                    android.app.AlertDialog.Builder(this@MainActivity)
                                        .setTitle("Local knowledge results")
                                        .setView(scrollResults)
                                        .setPositiveButton("Close", null)
                                        .show()
                                }
                            }
                        }
                    })
                    if (docs.isEmpty()) content.addView(TextView(this).apply { text = "No documents yet. Add an Act, rule, judgment, RTI reference or personal document."; textSize = 13f; setPadding(0,8,0,8) })
                    docs.forEach { file ->
                        val row = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(dp(12), dp(10), dp(12), dp(10))
                            background = MyAssistDesign.cardBackground(this@MainActivity)
                        }
                        val fileName = knowledgeDisplayName(file)
                        val fileKind = when (fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
                            "pdf" -> "📕  PDF"
                            "doc", "docx" -> "📘  DOC"
                            "txt" -> "📄  TXT"
                            "jpg", "jpeg", "png", "webp" -> "🖼  IMAGE"
                            else -> "📁  FILE"
                        }
                        val details = TextView(this).apply { text = "$fileKind   $fileName\\n" + String.format(Locale.ROOT, "%.1f MB", file.length() / 1048576.0) + if (file.name.endsWith(".enc")) " • encrypted" else " • local file"; textSize = 13f; setPadding(4,10,4,10); setTextColor(MyAssistDesign.INK) }
                        row.addView(details, LinearLayout.LayoutParams(-1,-2))
                        row.addView(button("Preview / OCR") {
                            toast("Processing locally on this phone…")
                            knowledgeExecutor.execute {
                                val extracted = runCatching { extractKnowledgeText(file) }
                                runOnUiThread {
                                    if (isFinishing || isDestroyed) return@runOnUiThread
                                    if (extracted.isSuccess) {
                                        val text = extracted.getOrThrow()
                                        android.app.AlertDialog.Builder(this@MainActivity)
                                            .setTitle("Local extraction • " + file.name)
                                            .setMessage(if (text.isBlank()) "No readable text found." else text.take(20_000) + if (text.length > 20_000) "\n\n[Preview shortened. Use local search to retrieve relevant passages.]" else "")
                                            .setPositiveButton("Close", null).show()
                                    } else {
                                        android.app.AlertDialog.Builder(this@MainActivity)
                                            .setTitle("Text preview unavailable")
                                            .setMessage(extracted.exceptionOrNull()?.message ?: "This file could not be processed locally.")
                                            .setPositiveButton("OK", null).show()
                                    }
                                }
                            }
                        })
                        if (!file.name.endsWith(".enc")) {
                            row.addView(button("Encrypt") {
                                android.app.AlertDialog.Builder(this@MainActivity)
                                    .setTitle("Encrypt this legacy document?")
                                    .setMessage("MyAssist will create and verify an encrypted copy using Android Keystore, then delete the plaintext original only if verification succeeds. Keep the app open until migration finishes.")
                                    .setNegativeButton("Cancel", null)
                                    .setPositiveButton("Encrypt & replace") { _, _ ->
                                        toast("Encrypting and verifying locally…")
                                        knowledgeExecutor.execute {
                                            val encrypted = File(knowledgeDir, file.name + ".enc")
                                            var deleted = false
                                            val result = runCatching {
                                                com.myapk.assistant.security.SecurityStore(applicationContext).use { security ->
                                                    val migration = security.actionDispatcher.dispatch(
                                                        com.myapk.assistant.security.ProposedAction(
                                                            "MIGRATE_KNOWLEDGE_DOCUMENT",
                                                            com.myapk.assistant.security.InstructionOrigin.USER
                                                        ),
                                                        com.myapk.assistant.security.ActionRisk.SENSITIVE,
                                                        userConfirmed = true
                                                    ) {
                                                        com.myapk.assistant.knowledge.KnowledgeDocumentStore(this@MainActivity)
                                                            .encryptLegacyCopy(file, encrypted)
                                                    }
                                                    check(migration == com.myapk.assistant.security.ActionDispatchResult.EXECUTED) {
                                                        "Security policy blocked document encryption."
                                                    }
                                                    val removal = security.actionDispatcher.dispatch(
                                                        com.myapk.assistant.security.ProposedAction(
                                                            "DELETE_LEGACY_PLAINTEXT",
                                                            com.myapk.assistant.security.InstructionOrigin.USER
                                                        ),
                                                        com.myapk.assistant.security.ActionRisk.DESTRUCTIVE,
                                                        userConfirmed = true
                                                    ) {
                                                        deleted = file.delete()
                                                        check(deleted) { "Encrypted copy verified, but plaintext original could not be deleted; both copies remain." }
                                                    }
                                                    check(removal == com.myapk.assistant.security.ActionDispatchResult.EXECUTED) {
                                                        "Security policy blocked plaintext removal."
                                                    }
                                                }
                                            }
                                            runOnUiThread {
                                                if (isFinishing || isDestroyed) return@runOnUiThread
                                                when {
                                                    result.isFailure -> toast(result.exceptionOrNull()?.message ?: "Encryption failed; original preserved.")
                                                    deleted -> { knowledgeTextCache.invalidate(file); knowledgeTextCache.invalidate(encrypted); toast("Document encrypted and verified."); buildUi() }
                                                    else -> toast("Encrypted copy verified, but plaintext original could not be deleted. Both copies were kept.")
                                                }
                                            }
                                        }
                                    }.show()
                            })
                        }
                        row.addView(button("Delete") {
                            android.app.AlertDialog.Builder(this@MainActivity)
                                .setTitle("Delete local document?")
                                .setMessage(file.name)
                                .setNegativeButton("Cancel", null)
                                .setPositiveButton("Delete") { _, _ ->
                                    toast("Deleting document locally…")
                                    knowledgeExecutor.execute {
                                        val result = runCatching {
                                            com.myapk.assistant.security.SecurityStore(applicationContext).use { security ->
                                                val dispatch = security.actionDispatcher.dispatch(
                                                    com.myapk.assistant.security.ProposedAction(
                                                        "DELETE_KNOWLEDGE_DOCUMENT",
                                                        com.myapk.assistant.security.InstructionOrigin.USER
                                                    ),
                                                    com.myapk.assistant.security.ActionRisk.DESTRUCTIVE,
                                                    userConfirmed = true
                                                ) {
                                                    check(file.delete()) { "Could not delete document." }
                                                }
                                                check(dispatch == com.myapk.assistant.security.ActionDispatchResult.EXECUTED) {
                                                    "Security policy blocked document deletion."
                                                }
                                            }
                                        }
                                        runOnUiThread {
                                            if (isFinishing || isDestroyed) return@runOnUiThread
                                            if (result.isSuccess) {
                                                knowledgeTextCache.invalidate(file)
                                                toast("Document deleted from this device.")
                                                buildUi()
                                            } else {
                                                toast(result.exceptionOrNull()?.message ?: "Could not delete document.")
                                            }
                                        }
                                    }
                                }.show()
                        })
                        content.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6); bottomMargin = dp(6) })
                    }
                    content.addView(TextView(this).apply { text = "Search returns locally extracted source passages with page references. It does not generate legal advice; verify the original document before relying on it."; textSize = 12f; setTextColor(Color.DKGRAY); setPadding(0,14,0,8) })
                }
                else -> {
                    content.addView(sectionLabel("SETTINGS", "Speech, privacy, floating access and device integration."))
                    val ttsCard = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(14), dp(12), dp(14), dp(12))
                        background = MyAssistDesign.cardBackground(this@MainActivity)
                    }
                    ttsCard.addView(TextView(this).apply { text = "🔊  Text-to-Speech (TTS)"; textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(MyAssistDesign.INK) })
                    ttsCard.addView(TextView(this).apply { text = if (ttsReady) "Installed system TTS • Hindi & English availability depends on downloaded voices" else "Checking installed system TTS…"; textSize = 12f; setTextColor(MyAssistDesign.MUTED); setPadding(0, dp(4), 0, dp(4)) })
                    ttsCard.addView(button("Open TTS settings") { openTtsSettings() })
                    content.addView(ttsCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                    val speechCard = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(14), dp(12), dp(14), dp(12))
                        background = MyAssistDesign.cardBackground(this@MainActivity)
                    }
                    speechCard.addView(TextView(this).apply { text = "🎙  Speech Recognition"; textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(MyAssistDesign.INK) })
                    speechCard.addView(TextView(this).apply { text = speechStatusMessage(); textSize = 12f; setTextColor(MyAssistDesign.MUTED); setPadding(0, dp(4), 0, dp(4)) })
                    speechCard.addView(button("Import / manage offline Whisper model") { chooseSpeechModel() })
                    content.addView(speechCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                    val privacyCard = TextView(this).apply {
                        text = "🛡  Privacy & Security\\nLocal storage • No Internet permission • Offline processing\\nPersonal documents and speech models stay on this device."
                        textSize = 13f
                        setTextColor(MyAssistDesign.INK)
                        setPadding(dp(14), dp(14), dp(14), dp(14))
                        background = MyAssistDesign.cardBackground(this@MainActivity)
                    }
                    content.addView(privacyCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                    content.addView(sectionLabel("PHONE & DEVICE", "Open Android controls for connectivity, display, sound and permissions."))
                    content.addView(button("Phone Control Center") { startActivity(Intent(this@MainActivity, PhoneControlActivity::class.java)) })
                    content.addView(sectionLabel("FLOATING ASSISTANT", "Show the movable assistant bubble when the keyboard is visible."))
                    content.addView(button("Floating assistant & performance settings") { showAssistantSettings() })
                    content.addView(button("Enable floating A button") { enableEdgeHandle() })
                    content.addView(button("Disable floating A button") { disableEdgeHandle() })
                    content.addView(sectionLabel("KEYBOARD INTEGRATION", "Grant Android accessibility and overlay access only if you want the floating assistant alongside your keyboard."))
                    content.addView(button("Keyboard detection setup") { startActivity(Intent(this@MainActivity, KeyboardSetupActivity::class.java)) })
                    content.addView(sectionLabel("OFFLINE SPEECH", "Speech recognition is processed on-device using a model you import. System text-to-speech uses installed voices."))
                    content.addView(button("Import offline speech model") { chooseSpeechModel() })
                    content.addView(TextView(this).apply {
                        text = "PRIVACY: No internet permission. Documents, drafts and speech processing stay local. Android system screens may be required for restricted device controls."
                        textSize = 12f
                        setTextColor(Color.rgb(92,105,123))
                        setPadding(dp(12), dp(12), dp(12), dp(12))
                        background = MyAssistDesign.cardBackground(this@MainActivity)
                    })
                }
            }
        }
        backToHome = { show("Home") }
        root.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(5), dp(5), dp(5), dp(5))
            background = MyAssistDesign.navBackground(this@MainActivity)
            elevation = dp(5).toFloat()
        }
        listOf("Home" to "⌂", "Assistant" to "✎", "Knowledge" to "▤", "Settings" to "⚙").forEach { (tab, glyph) ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                tag = tab
                setPadding(dp(4), dp(7), dp(4), dp(7))
                background = if (selectedTab == tab) MyAssistDesign.selectedNavBackground(this@MainActivity) else null
                setOnClickListener { show(tab) }
            }
            item.addView(TextView(this).apply {
                text = glyph
                textSize = 21f
                gravity = Gravity.CENTER
                setTextColor(if (selectedTab == tab) MyAssistDesign.ACCENT else MyAssistDesign.MUTED)
            })
            item.addView(TextView(this).apply {
                text = when (tab) { "Assistant" -> "Assist"; "Knowledge" -> "Library"; else -> tab }
                textSize = 10f
                typeface = if (selectedTab == tab) Typeface.create("sans-serif-medium", Typeface.BOLD) else Typeface.DEFAULT
                gravity = Gravity.CENTER
                setTextColor(if (selectedTab == tab) MyAssistDesign.ACCENT else MyAssistDesign.MUTED)
            })
            nav.addView(item, LinearLayout.LayoutParams(0, dp(58), 1f))
        }
        navView = nav
        root.addView(nav)
        setContentView(root)
        root.requestApplyInsets()
        val requestedTab = intent?.getStringExtra("myassist_open_tab")
        val validTabs = setOf("Home", "Assistant", "Knowledge", "Settings")
        show(requestedTab?.takeIf { it in validTabs }
            ?: if (intent?.action == Intent.ACTION_PROCESS_TEXT || intent?.getStringExtra(EdgeHandleService.EXTRA_QUICK_ACTION) != null) "Assistant" else selectedTab)
    }
    /**
     * Interprets a small deterministic offline command vocabulary. Nothing is launched
     * until the user reviews the proposal and taps Continue.
     */
    private fun reviewLocalInstruction(input: String) {
        val parsed = when (val understanding = com.myapk.assistant.automation.AssistantCoordinator.understand(input)) {
            is com.myapk.assistant.automation.AssistantUnderstanding.Ready -> understanding.request
            is com.myapk.assistant.automation.AssistantUnderstanding.NeedsDetails -> {
                val detailInput = EditText(this).apply {
                    hint = "Enter a saved contact name"
                    setSingleLine(true)
                    setPadding(dp(16), dp(12), dp(16), dp(12))
                }
                val prefix = when (input.trim().lowercase(Locale.ROOT)) {
                    "call", "phone" -> "call "
                    "sms", "send sms", "send a text", "text" -> "send sms to "
                    else -> ""
                }
                android.app.AlertDialog.Builder(this)
                    .setTitle("A little more detail is needed")
                    .setMessage(understanding.prompt)
                    .setView(detailInput)
                    .setNegativeButton("Cancel", null)
                    .setNeutralButton("Speak") { _, _ ->
                        pendingFollowUpPrefix = prefix
                        voiceCommandMode = true
                        startDictation()
                    }
                    .setPositiveButton("Continue") { _, _ ->
                        val detail = detailInput.text.toString().trim()
                        if (detail.isBlank()) {
                            toast("Please provide the missing detail.")
                        } else {
                            reviewLocalInstruction(prefix + detail)
                        }
                    }
                    .show()
                speakAssistantMessage(understanding.prompt)
                return
            }
            com.myapk.assistant.automation.AssistantUnderstanding.InvalidInput -> {
                toast("Enter an instruction first. Instructions must be under 1,000 characters.")
                return
            }
            com.myapk.assistant.automation.AssistantUnderstanding.Unsupported -> {
                val explanation = "I can't perform that instruction yet. This offline build supports a limited set of commands. Please use a supported command or type your draft."
                speakAssistantMessage(explanation)
                android.app.AlertDialog.Builder(this)
                    .setTitle("I can't perform that instruction yet")
                    .setMessage("This offline build supports a limited set of commands: calls and message drafts to saved contacts, alarms, calendar, secretary reminders, phone-control settings, Wi-Fi and Bluetooth settings. It does not yet understand arbitrary conversation.")
                    .setPositiveButton("OK", null)
                    .show()
                return
            }
        }
        val contactName = when (val command = parsed.command) {
            is AssistantCommand.OpenDialer -> command.contactName
            is AssistantCommand.ComposeSms -> command.contactName
            else -> null
        }
        if (contactName != null) {
            if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                pendingContactInstruction = input
                requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 42)
                return
            }
            resolveVoiceContact(parsed, contactName)
            return
        }
        showVoiceCommandReview(parsed.command)
    }

    private fun resolveVoiceContact(
        parsed: com.myapk.assistant.automation.ParsedAssistantCommand,
        spokenName: String
    ) {
        val matches = mutableListOf<Pair<String, String>>()
        val lookup = android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI
            .buildUpon().appendPath(spokenName).build()
        contentResolver.query(
            lookup,
            arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
            null, null, null
        )?.use { cursor ->
            val nameCol = cursor.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numberCol = cursor.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext() && matches.size < 20) {
                val name = cursor.getString(nameCol).orEmpty()
                val number = cursor.getString(numberCol).orEmpty()
                if (name.isNotBlank() && number.isNotBlank() && matches.none { it.second == number }) matches += name to number
            }
        }
        if (matches.isEmpty()) {
            android.app.AlertDialog.Builder(this).setTitle("Contact not found")
                .setMessage("I couldn't find '$spokenName' in your contacts. Save this person or speak their phone number.")
                .setPositiveButton("OK", null).show()
            return
        }
        fun select(match: Pair<String, String>) {
            val resolved = when (val command = parsed.command) {
                is AssistantCommand.OpenDialer -> command.copy(phoneNumber = match.second, contactName = match.first)
                is AssistantCommand.ComposeSms -> command.copy(phoneNumber = match.second, contactName = match.first)
                else -> command
            }
            showVoiceCommandReview(resolved, match.first)
        }
        if (matches.size == 1) select(matches.first())
        else android.app.AlertDialog.Builder(this).setTitle("Which contact did you mean?")
            .setItems(matches.map { "${it.first} • ${it.second}" }.toTypedArray()) { _, which -> select(matches[which]) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun showVoiceCommandReview(
        command: AssistantCommand,
        contactName: String? = null
    ) {
        val summary = when (val item = command) {
            is AssistantCommand.OpenDialer -> "Open phone dialer" +
                (item.phoneNumber?.let { " for ${contactName ?: item.contactName ?: it} ($it)" } ?: " (choose a contact in the dialer)")
            is AssistantCommand.ComposeSms -> "Open SMS composer" +
                (item.phoneNumber?.let { " for ${contactName ?: item.contactName ?: it} ($it)" } ?: " (choose a contact in the composer)") +
                (item.message?.let { "\nMessage draft: $it" } ?: "")
            AssistantCommand.OpenCalendar -> "Open calendar"
            is AssistantCommand.OpenSecretary -> "Open Personal Secretary\n${item.instruction}"
            is AssistantCommand.OpenPhoneControl -> "Open Phone Control Center\n${item.instruction}"
            is AssistantCommand.SetAlarm -> "Open alarm app for ${"%02d".format(item.hour)}:${"%02d".format(item.minute)}"
            AssistantCommand.OpenWifiSettings -> "Open Wi-Fi settings"
            AssistantCommand.OpenBluetoothSettings -> "Open Bluetooth settings"
            AssistantCommand.OpenInternetSettings -> "Open Internet settings"
        }
        android.app.AlertDialog.Builder(this).setTitle("Review voice command")
            .setMessage("$summary\n\nNothing happens until you tap Continue.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Continue") { _, _ -> executeReviewedCommand(command) }
            .show()
    }

    private fun executeReviewedCommand(command: AssistantCommand) {
        val target = when (command) {
            is AssistantCommand.OpenDialer -> {
                val uri = command.phoneNumber?.let { Uri.parse("tel:" + Uri.encode(it)) }
                Intent(Intent.ACTION_DIAL, uri)
            }
            is AssistantCommand.ComposeSms -> {
                val uri = Uri.parse("smsto:" + Uri.encode(command.phoneNumber.orEmpty()))
                Intent(Intent.ACTION_SENDTO, uri).apply {
                    command.message?.let { putExtra("sms_body", it) }
                }
            }
            AssistantCommand.OpenCalendar ->
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)
            is AssistantCommand.OpenSecretary ->
                Intent(this, SecretaryActivity::class.java)
                    .putExtra(SecretaryActivity.EXTRA_INITIAL_INSTRUCTION, command.instruction)
            is AssistantCommand.OpenPhoneControl ->
                Intent(this, PhoneControlActivity::class.java).putExtra(PhoneControlActivity.EXTRA_INITIAL_INSTRUCTION, command.instruction)
            is AssistantCommand.SetAlarm ->
                Intent(android.provider.AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(android.provider.AlarmClock.EXTRA_HOUR, command.hour)
                    putExtra(android.provider.AlarmClock.EXTRA_MINUTES, command.minute)
                    putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, command.label ?: "MyAssist reminder")
                    putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, false)
                }
            AssistantCommand.OpenWifiSettings -> Intent(Settings.ACTION_WIFI_SETTINGS)
            AssistantCommand.OpenBluetoothSettings -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            AssistantCommand.OpenInternetSettings -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
        }

        val sensitive = command is AssistantCommand.OpenDialer ||
            command is AssistantCommand.ComposeSms || command is AssistantCommand.SetAlarm
        val risk = if (sensitive) ActionRisk.SENSITIVE else ActionRisk.REVERSIBLE
        val actionName = when (command) {
            is AssistantCommand.OpenDialer -> "OPEN_DIALER"
            is AssistantCommand.ComposeSms -> "OPEN_SMS_COMPOSER"
            AssistantCommand.OpenCalendar -> "OPEN_CALENDAR"
            is AssistantCommand.OpenSecretary -> "OPEN_SECRETARY"
            is AssistantCommand.OpenPhoneControl -> "OPEN_PHONE_CONTROL"
            is AssistantCommand.SetAlarm -> "OPEN_ALARM_CREATION"
            AssistantCommand.OpenWifiSettings -> "OPEN_WIFI_SETTINGS"
            AssistantCommand.OpenBluetoothSettings -> "OPEN_BLUETOOTH_SETTINGS"
            AssistantCommand.OpenInternetSettings -> "OPEN_INTERNET_SETTINGS"
        }

        try {
            // The review dialog is the explicit user confirmation. The encrypted audit gate
            // is fail-closed: if the security store cannot be opened, do not launch the action.
            SecurityStore(this).use { security ->
                val result = security.actionDispatcher.dispatch(
                    action = ProposedAction(actionName, InstructionOrigin.USER),
                    risk = risk,
                    userConfirmed = true
                ) { startActivity(target) }
                when (result) {
                    ActionDispatchResult.EXECUTED -> speakAssistantMessage("Opening the requested app or setting.")
                    ActionDispatchResult.CONFIRMATION_REQUIRED ->
                        toast("Please confirm this action before continuing.")
                    ActionDispatchResult.BLOCKED_UNTRUSTED_ORIGIN ->
                        toast("This instruction was not accepted as a direct user command.")
                    ActionDispatchResult.CANCELLED -> toast("Action cancelled.")
                }
            }
        } catch (_: android.content.ActivityNotFoundException) {
            toast("The required Android system app or settings screen is unavailable.")
        } catch (_: SecurityException) {
            toast("Android or the security policy blocked this action.")
        } catch (_: Exception) {
            toast("Secure action logging is unavailable. Nothing was launched.")
        }
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (selectedTab != "Home") {
            backToHome?.invoke()
        } else {
            super.onBackPressed()
        }
    }

    private fun knowledgeDisplayName(file: File): String = file.name.removeSuffix(".enc")

    /** Extracts from a temporary decrypted cache copy; plaintext is deleted immediately afterward. */
    private fun extractKnowledgeText(file: File): String = knowledgeTextCache.getOrLoad(file) {
        val extractor: (File) -> String = { plainFile ->
            val name = plainFile.name.lowercase()
            if (name.endsWith(".pdf") || name.endsWith(".png") || name.endsWith(".jpg") ||
                name.endsWith(".jpeg") || name.endsWith(".webp")) {
                com.myapk.assistant.knowledge.OfflineDocumentOcr.extract(plainFile)
            } else {
                com.myapk.assistant.knowledge.DocumentTextExtractor.extract(plainFile)
            }
        }
        if (file.name.endsWith(".enc")) {
            com.myapk.assistant.knowledge.KnowledgeDocumentStore(this).withDecryptedFile(file, extractor)
        } else {
            // Backward compatibility for documents imported by older pre-encryption builds.
            extractor(file)
        }
    }
    private fun chooseKnowledgeDocuments() { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "*/*"; putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf","application/vnd.openxmlformats-officedocument.wordprocessingml.document","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet","text/plain","image/*")); putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true); addCategory(Intent.CATEGORY_OPENABLE) },knowledgeRequestCode) }

    private fun loadSettingsOrPrompt(): AssistantSettings? = try {
        AssistantSettings.load(this)
    } catch (_: Exception) {
        android.app.AlertDialog.Builder(this)
            .setTitle("Encrypted settings are locked")
            .setMessage("MyAssist could not unlock its local settings. Your encrypted data has been preserved. You can keep it and investigate, or explicitly reset MyAssist settings. Reset cannot recover data encrypted with a lost Keystore key.")
            .setNegativeButton("Keep data", null)
            .setPositiveButton("Reset MyAssist settings") { _, _ ->
                runCatching { AssistantSettings.resetEncryptedSettings(this) }
                    .onSuccess { toast("Encrypted settings reset. Default settings will be used.") }
                    .onFailure { toast("Settings reset failed. Your data was not intentionally erased.") }
            }
            .show()
        null
    }

    private fun showAssistantSettings() {
        val current = loadSettingsOrPrompt() ?: return
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 8, 24, 8)
        }
        fun settingLabel(value: String) = TextView(this).apply {
            text = value
            textSize = 14f
            setTextColor(Color.DKGRAY)
            setPadding(0, 12, 0, 2)
        }
        panel.addView(settingLabel("Floating assistant opacity: ${current.floatingOpacity}%"))
        val opacity = SeekBar(this).apply {
            max = 90
            progress = current.floatingOpacity - 10
        }
        panel.addView(opacity)
        panel.addView(settingLabel("Floating button size: ${current.floatingSizeDp} dp"))
        val size = SeekBar(this).apply {
            max = 40
            progress = current.floatingSizeDp - 40
        }
        panel.addView(size)
        panel.addView(settingLabel("Performance preference"))
        val mode = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Power saver", "Balanced (recommended)", "Responsive"))
            setSelection(when (current.performanceMode) {
                AssistantSettings.PerformanceMode.POWER_SAVER -> 0
                AssistantSettings.PerformanceMode.BALANCED -> 1
                AssistantSettings.PerformanceMode.RESPONSIVE -> 2
            })
        }
        panel.addView(mode)
        val autoStart = CheckBox(this).apply {
            text = "Restore floating button after phone restart"
            isChecked = current.autoStartAfterReboot
        }
        panel.addView(autoStart)
        panel.addView(settingLabel("Privacy: MyAssist keeps its settings on this device. Voice recognition availability and offline support depend on the speech service installed on your phone."))
        android.app.AlertDialog.Builder(this)
            .setTitle("MyAssist settings")
            .setView(panel)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val selectedMode = when (mode.selectedItemPosition) {
                    0 -> AssistantSettings.PerformanceMode.POWER_SAVER
                    2 -> AssistantSettings.PerformanceMode.RESPONSIVE
                    else -> AssistantSettings.PerformanceMode.BALANCED
                }
                val updated = current.copy(
                    floatingOpacity = (opacity.progress + 10).coerceIn(10, 100),
                    floatingSizeDp = (size.progress + 40).coerceIn(40, 80),
                    performanceMode = selectedMode,
                    autoStartAfterReboot = autoStart.isChecked
                )
                AssistantSettings.save(this, updated)
                if (updated.floatingEnabled && Settings.canDrawOverlays(this)) {
                    stopService(Intent(this, EdgeHandleService::class.java))
                    val serviceIntent = Intent(this, EdgeHandleService::class.java)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent) else startService(serviceIntent)
                }
                toast("Settings saved on this device.")
            }.show()
    }

    private fun enableEdgeHandle() {
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            val settings = loadSettingsOrPrompt() ?: return
            AssistantSettings.save(this, settings.copy(pendingEnable = true))
            startActivity(intent)
            toast("Allow display over other apps, then return here.")
            return
        }
        val settings = loadSettingsOrPrompt() ?: return
        AssistantSettings.save(this, settings.copy(floatingEnabled = true, edgeEnabled = true))
        val serviceIntent = Intent(this, EdgeHandleService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent) else startService(serviceIntent)
        toast("Floating assistant service enabled. The bubble appears when the keyboard opens.")
        promptForKeyboardDetection()
    }

    private fun promptForKeyboardDetection() {
        if (isKeyboardDetectionEnabled()) return
        android.app.AlertDialog.Builder(this)
            .setTitle("Enable keyboard detection")
            .setMessage("Enable MyAssist under Android Accessibility settings to detect the keyboard and support optional cursor insertion. MyAssist never reads typed text or field contents. Only after you confirm insertion, it checks editable/password flags and pastes your draft using the clipboard; this replaces the current clipboard.")
            .setNegativeButton("Later", null)
            .setPositiveButton("Open settings") { _, _ -> openKeyboardDetectionSettings() }
            .show()
    }

    private fun openKeyboardDetectionSettings() {
        startActivity(Intent(this, KeyboardSetupActivity::class.java))
    }

    private fun isKeyboardDetectionEnabled(): Boolean {
        val accessibilityGloballyEnabled = Settings.Secure.getInt(
            contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0
        ) == 1
        if (!accessibilityGloballyEnabled) return false
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val expected = android.content.ComponentName(this, KeyboardVisibilityService::class.java)
        return enabled.split(':').mapNotNull { android.content.ComponentName.unflattenFromString(it) }
            .any { it == expected }
    }

    private fun disableEdgeHandle() {
        val settings = loadSettingsOrPrompt() ?: return
        AssistantSettings.save(this, settings.copy(floatingEnabled = false, edgeEnabled = false, pendingEnable = false))
        stopService(Intent(this, EdgeHandleService::class.java))
        toast("Edge handle disabled")
    }

    override fun onResume() {
        super.onResume()
        val current = loadSettingsOrPrompt() ?: return
        if (current.pendingEnable && Settings.canDrawOverlays(this)) {
            AssistantSettings.save(this, current.copy(floatingEnabled = true, pendingEnable = false, edgeEnabled = true))
            val serviceIntent = Intent(this, EdgeHandleService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent) else startService(serviceIntent)
        }
    }

    private fun quickTile(
        glyph: String,
        title: String,
        subtitle: String,
        action: () -> Unit
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        isClickable = true
        isFocusable = true
        setPadding(dp(15), dp(12), dp(12), dp(12))
        background = MyAssistDesign.ripple(this@MainActivity, MyAssistDesign.cardBackground(this@MainActivity))
        elevation = dp(1).toFloat()
        setOnClickListener { action() }
        addView(TextView(this@MainActivity).apply {
            text = glyph; textSize = 21f
            setTextColor(MyAssistDesign.ACCENT)
        })
        addView(TextView(this@MainActivity).apply {
            text = title; textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(MyAssistDesign.INK)
            setPadding(0, dp(4), 0, 0)
        })
        addView(TextView(this@MainActivity).apply {
            text = subtitle; textSize = 11f
            setTextColor(MyAssistDesign.MUTED)
            setPadding(0, dp(2), 0, 0)
        })
    }

    private fun weight() = LinearLayout.LayoutParams(0, 52, 1f).apply { setMargins(3, 5, 3, 5) }
    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun sectionLabel(title: String, subtitle: String): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = MyAssistDesign.cardBackground(this@MainActivity)
            addView(TextView(this@MainActivity).apply {
                text = title
                textSize = 11f
                letterSpacing = 0.08f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(Color.rgb(48, 83, 125))
            })
            addView(TextView(this@MainActivity).apply {
                text = subtitle
                textSize = 13f
                setTextColor(Color.rgb(101, 116, 136))
                setPadding(0, dp(5), 0, 0)
            })
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(10)
                bottomMargin = dp(6)
            }
        }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 14f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(MyAssistDesign.ACCENT)
        background = MyAssistDesign.ripple(this@MainActivity, MyAssistDesign.buttonBackground(this@MainActivity))
        minHeight = dp(52); elevation = dp(1).toFloat(); setPadding(dp(16), dp(10), dp(16), dp(10))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 5; bottomMargin = 5 }
        setOnClickListener { action() }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 42) {
            val instruction = pendingContactInstruction
            pendingContactInstruction = null
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED && instruction != null) reviewLocalInstruction(instruction)
            else toast("Contacts permission is needed to find people by spoken name. You can still speak their phone number.")
        }
        if (requestCode == 41) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                editor.post { startDictation() }
            } else {
                pendingDictationStart = false
                voiceCommandMode = false
                pendingFollowUpPrefix = null
                updateMicUi("Microphone permission denied. Tap the microphone and allow access to dictate.")
                toast("Microphone permission is needed for dictation. You can still type and use the other tools.")
            }
        }
    }


    private fun chooseSpeechModel() {
        android.app.AlertDialog.Builder(this)
            .setTitle("Import an offline speech model")
            .setMessage("Choose a multilingual whisper.cpp GGML model already stored on your phone. For S21 FE, begin with ggml-tiny.bin; ggml-base.bin may be more accurate but uses more memory. MyAssist does not download models or use the internet.")
            .setNegativeButton("Not now") { _, _ ->
                pendingDictationStart = false
                voiceCommandMode = false
                pendingFollowUpPrefix = null
                updateMicUi("Offline speech model not imported. You can still type.")
            }
            .setPositiveButton("Choose file") { _, _ ->
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    type = "application/octet-stream"
                    addCategory(Intent.CATEGORY_OPENABLE)
                }, speechModelRequestCode)
            }.show()
    }

    @Deprecated("Activity result API retained for this Activity's existing callback structure")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == knowledgeRequestCode && resultCode == Activity.RESULT_OK) {
            val uris = mutableListOf<Uri>()
            data?.clipData?.let { clip -> for (i in 0 until clip.itemCount) uris.add(clip.getItemAt(i).uri) }
            data?.data?.let { if (uris.isEmpty()) uris.add(it) }
            if (uris.isEmpty()) return
            toast("Copying documents into private app storage…")
            knowledgeExecutor.execute {
                val outcomes = uris.map { uri ->
                    runCatching {
                        val displayName = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(0) else null
                        } ?: "document"
                        val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(90).ifBlank { "document" }
                        val destination = File(knowledgeDir, "${System.nanoTime()}_$safeName.enc")
                    com.myapk.assistant.knowledge.KnowledgeDocumentStore(this@MainActivity)
                        .importFromUri(uri, destination)
                    destination.name
                    }.onFailure { android.util.Log.e("MyAssistKnowledge", "Document import failed", it) }
                }
                runOnUiThread {
                    val ok = outcomes.count { it.isSuccess }
                    val failed = outcomes.size - ok
                    toast("$ok document(s) saved locally" + if (failed > 0) "; $failed failed" else "")
                    if (selectedTab == "Knowledge") buildUi()
                }
            }
            return
        }
        if (requestCode == speechModelRequestCode && resultCode == Activity.RESULT_OK) {
            val uri = data?.data ?: return
            toast("Importing model locally…")
            speechExecutor.execute {
                try {
                    val model = speechModels.import(this, uri)
                    runOnUiThread {
                        toast("Offline model imported: ${model.bytes / (1024 * 1024)} MB.")
                        updateMicUi("Offline model ready. Microphone is available when you tap Dictate.")
                        if (pendingDictationStart && !isFinishing && !isDestroyed) startDictation()
                    }
                } catch (error: Exception) {
                    runOnUiThread {
                        pendingDictationStart = false
                        voiceCommandMode = false
                        pendingFollowUpPrefix = null
                        toast("Model import failed: ${error.message ?: "invalid model"}")
                        updateMicUi("Model import failed. You can still type or choose another local model.")
                    }
                }
            }
        }
    }

    private fun startDictation() {
        if (listening) return
        pendingDictationStart = true

        // Request permission before checking model state so the microphone action always
        // leads the user through the complete setup path.
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            updateMicUi("Allow microphone access to start private, on-device dictation.")
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
            return
        }

        listening = true
        updateMicUi("Checking the offline speech model…")
        speechExecutor.execute {
            val model = try { speechModels.current() } catch (_: Exception) { null }
            runOnUiThread {
                if (isFinishing || isDestroyed || !listening) return@runOnUiThread
                if (model == null) {
                    listening = false
                    updateMicUi("Offline speech model required. Import a model to enable dictation.")
                    android.app.AlertDialog.Builder(this)
                        .setTitle("Set up offline dictation")
                        .setMessage("Choose a multilingual whisper.cpp GGML model already stored on your phone. MyAssist records only after you tap the microphone and keeps recognition on this device. It will not use Android's online speech service.")
                        .setNegativeButton("Not now") { _, _ ->
                            pendingDictationStart = false
                            voiceCommandMode = false
                            pendingFollowUpPrefix = null
                            updateMicUi("Offline speech model required. Typing remains available.")
                        }
                        .setPositiveButton("Import model") { _, _ -> chooseSpeechModel() }
                        .show()
                } else {
                    pendingDictationStart = false
                    beginOfflineRecording(model)
                }
            }
        }
    }

    private fun beginOfflineRecording(model: com.myapk.assistant.speech.LocalSpeechModel) {
        if (!listening || isFinishing || isDestroyed) return
        updateMicUi("Listening… Tap Stop when you finish. Maximum 30 seconds.")
        val recorder = OfflineAudioRecorder(this)
        offlineRecorder = recorder
        toast("Listening offline… Speak clearly. Maximum 30 seconds.")
        speechExecutor.execute {
            try {
                val pcm = recorder.record()
                if (pcm.isEmpty()) throw IllegalStateException("No audio captured.")
                runOnUiThread {
                    updateMicUi("Transcribing locally…")
                    toast("Transcribing on this phone…")
                }
                val lang = when (language.selectedItemPosition) { 0 -> "auto"; 1 -> "hi"; else -> "en" }
                val result = WhisperNative.transcribe(model.file.absolutePath, pcm, lang)
                runOnUiThread {
                    if (result.startsWith("ERROR:")) {
                        voiceCommandMode = false
                        pendingFollowUpPrefix = null
                        updateMicUi("Transcription failed. Check the model and available memory.")
                        toast("Offline transcription failed. Check the model file and available memory.")
                    } else if (result.isBlank()) {
                        voiceCommandMode = false
                        pendingFollowUpPrefix = null
                        updateMicUi("No speech detected. Tap the microphone to try again.")
                        toast("No speech detected. Please try again.")
                    } else {
                        if (voiceCommandMode) {
                            voiceCommandMode = false
                            val followUpPrefix = pendingFollowUpPrefix
                            pendingFollowUpPrefix = null
                            if (followUpPrefix != null) {
                                updateMicUi("Follow-up recognized. Checking the instruction…")
                                reviewLocalInstruction(followUpPrefix + result.trim())
                            } else {
                                commandInput?.setText(result.trim())
                                updateMicUi("Voice command recognized. Review the action before it runs.")
                                toast("Voice command understood. Review the proposed action.")
                                reviewLocalInstruction(result.trim())
                            }
                        } else {
                            val old = editor.text.toString()
                            editor.setText(if (old.isBlank()) result.trim() else old.trimEnd() + " " + result.trim())
                            editor.setSelection(editor.text.length)
                            updateMicUi("Transcription added to your draft.")
                            toast("Offline transcription complete.")
                        }
                    }
                }
            } catch (error: Throwable) {
                android.util.Log.e("MyAssistSpeech", "Offline dictation failed", error)
                runOnUiThread {
                    if (listening) {
                        voiceCommandMode = false
                        pendingFollowUpPrefix = null
                        updateMicUi("Dictation unavailable. Check the imported model, native runtime and microphone permission.")
                        toast("Offline dictation: ${error.message ?: error.javaClass.simpleName}")
                    }
                }
            } finally {
                listening = false
                offlineRecorder = null
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        micButton?.text = "🎙  Start dictation"
                        micButton?.contentDescription = "Start offline voice dictation"
                        if (micStatusView?.text?.startsWith("Listening") == true ||
                            micStatusView?.text?.startsWith("Transcribing") == true) {
                            updateMicUi("Ready for offline dictation. Tap the microphone to speak.")
                        }
                    }
                }
            }
        }
    }

    private fun stopDictation() {
        pendingDictationStart = false
        pendingFollowUpPrefix = null
        voiceCommandMode = false
        offlineRecorder?.stop()
        recognizer?.stopListening()
        listening = false
        micButton?.text = "🎙  Start dictation"
        micButton?.contentDescription = "Start offline voice dictation"
        updateMicUi("Dictation stopped. Tap the microphone when you are ready.")
    }

    private fun speechStatusMessage(): String {
        val hasPermission = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        return if (hasPermission) {
            "Offline voice capture • Hindi / English • tap the microphone to begin"
        } else {
            "Microphone permission needed • tap the microphone to enable"
        }
    }

    private fun updateMicUi(message: String) {
        micStatusView?.text = message
        micButton?.text = if (listening) "■  Stop dictation" else "🎙  Start dictation"
        micButton?.contentDescription = if (listening) "Stop offline voice dictation" else "Start offline voice dictation"
    }

    // Read aloud only through an already-installed, non-network voice from the system-selected engine.
    private fun selectedTtsLocale(): Locale =
        if (::language.isInitialized && language.selectedItemPosition == 1) Locale("hi", "IN") else Locale("en", "IN")

    /**
     * Prefer the requested language, then the phone's default language, then any
     * already-installed offline voice. Samsung/Google engines often expose a
     * voice for a different locale than the app's current language selection.
     * Never trigger voice-data import automatically.
     */
    private fun installedOfflineVoice(engine: TextToSpeech): android.speech.tts.Voice? {
        val voices = engine.voices.orEmpty().filterNot { it.isNetworkConnectionRequired }
        val defaultOfflineVoice = engine.defaultVoice?.takeUnless { it.isNetworkConnectionRequired }
        val requested = selectedTtsLocale()
        val deviceLocale = Locale.getDefault()
        return voices.firstOrNull { it.locale.language == requested.language && it.locale.country == requested.country }
            ?: voices.firstOrNull { it.locale.language == requested.language }
            ?: voices.firstOrNull { it.locale.language == deviceLocale.language && it.locale.country == deviceLocale.country }
            ?: voices.firstOrNull { it.locale.language == deviceLocale.language }
            ?: defaultOfflineVoice
            ?: voices.firstOrNull()
    }

    private fun updateTtsStatus() {
        val view = ttsStatusView ?: return
        val engine = tts
        if (!ttsReady || engine == null) {
            view.text = "Phone TTS: connecting to the installed system speech engine…"
            return
        }
        val engineName = engine.defaultEngine ?: "System default"
        val voice = installedOfflineVoice(engine)
        view.text = if (voice != null) {
            "Phone TTS: $engineName • ${voice.locale.displayName} • installed voice ready"
        } else {
            "Phone TTS: $engineName • no installed offline voice is exposed by this engine."
        }
    }

    private fun openTtsSettings() {
        // Open settings only. ACTION_INSTALL_TTS_DATA deliberately is not used:
        // it launches the import/download screen and is not required to use an
        // already-installed system voice.
        try {
            startActivity(Intent("com.android.settings.TTS_SETTINGS"))
        } catch (_: Exception) {
            try { startActivity(Intent(Settings.ACTION_SETTINGS)) }
            catch (_: Exception) { toast("Open Android Settings and search for Text-to-speech output.") }
        }
    }

    /** Speak short assistant status messages using only an already-installed offline system voice. */
    private fun speakAssistantMessage(message: String) {
        val engine = tts
        if (!ttsReady || engine == null) {
            pendingAssistantSpeech = message
            return
        }
        val voice = installedOfflineVoice(engine) ?: return
        engine.voice = voice
        engine.setSpeechRate(1.0f)
        engine.speak(message, TextToSpeech.QUEUE_FLUSH, null, "myassist-response")
    }

    private fun speakText() {
        val engine = tts
        if (!ttsReady || engine == null) {
            pendingSpeakAfterInit = true
            toast("Connecting to your phone's installed text-to-speech engine…")
            return
        }
        val voice = installedOfflineVoice(engine)
        if (voice == null) {
            updateTtsStatus()
            toast("No installed offline voice is available in the selected system TTS engine. Check Android Text-to-speech settings.")
            return
        }
        val value = editor.text.toString().trim()
        if (value.isEmpty()) {
            toast("Enter or dictate some text first.")
            return
        }
        engine.voice = voice
        engine.setSpeechRate(1.0f)
        val result = engine.speak(value, TextToSpeech.QUEUE_FLUSH, null, "myassist-read-aloud")
        if (result == TextToSpeech.ERROR) toast("The phone's installed TTS engine could not start playback.")
    }
    private fun cleanText() {
        val cleaned = editor.text.toString().replace(Regex("[ \\t]+"), " ")
            .replace(Regex(" *\\n *"), "\n").replace(Regex("\\n{3,}"), "\n\n").trim()
        editor.setText(cleaned); editor.setSelection(editor.text.length)
    }
    private fun transliterate() {
        val map = mapOf("namaste" to "नमस्ते", "namaskar" to "नमस्कार", "dhanyawad" to "धन्यवाद", "shukriya" to "शुक्रिया", "mera" to "मेरा", "meri" to "मेरी", "hai" to "है", "hain" to "हैं", "aap" to "आप", "kaise" to "कैसे", "ho" to "हो", "main" to "मैं", "kya" to "क्या", "kripya" to "कृपया")
        val result = editor.text.toString().split(Regex("(\\s+)")).joinToString("") { token ->
            map[token.lowercase()] ?: token
        }
        editor.setText(result); editor.setSelection(editor.text.length)
        toast("Basic word conversion applied; this is not full Hindi transliteration.")
    }
    private fun copyText() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Assistant text", editor.text))
        toast("Copied")
    }
    private fun previewAndInsertAtCursor() {
        if (!isKeyboardDetectionEnabled()) {
            promptForKeyboardDetection()
            return
        }
        val draft = editor.text.toString()
        if (draft.isBlank()) {
            toast("Write or dictate a draft first.")
            return
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Preview before inserting")
            .setMessage(draft.take(12_000) + (if (draft.length > 12_000) "\n\n[Preview shortened]" else "") +
                "\n\nOn confirmation, MyAssist returns to the previous app and pastes into its focused editable field. The draft replaces the current clipboard. MyAssist does not read the field's existing text.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Insert at cursor") { _, _ ->
                val request = Intent(com.myapk.assistant.KeyboardVisibilityService.ACTION_INSERT_TEXT)
                    .setPackage(packageName)
                    .putExtra(com.myapk.assistant.KeyboardVisibilityService.EXTRA_INSERT_TEXT, draft)
                sendBroadcast(request)
                finish()
            }
            .show()
    }

    private fun applyToField() {
        setResult(Activity.RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, editor.text.toString()))
        finish()
    }
    private fun showRtiDraftDialog() {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 8, 20, 8)
        }
        fun field(hintText: String, lines: Int = 1): EditText {
            return EditText(this).apply {
                hint = hintText
                minLines = lines
                maxLines = if (lines == 1) 2 else 6
                inputType = InputType.TYPE_CLASS_TEXT or
                    if (lines > 1) InputType.TYPE_TEXT_FLAG_MULTI_LINE else 0
                textSize = 15f
                setPadding(10, 10, 10, 10)
            }.also { form.addView(it) }
        }
        val languageChoice = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("English draft", "हिन्दी प्रारूप"))
        }
        form.addView(TextView(this).apply {
            text = "Offline template + local document retrieval. This does not generate legal advice; verify every fact and legal reference before filing."
            textSize = 13f
            setPadding(0, 4, 0, 10)
        })
        form.addView(languageChoice)
        val applicant = field("Applicant full name")
        val address = field("Complete postal address", 2)
        val authority = field("Public authority / department")
        val subject = field("RTI subject")
        val background = field("Brief facts / background (optional)", 3)
        val questions = field("Information required — one question per line", 4)
        val fee = field("Application fee / payment details (optional)", 2)
        val contact = field("Mobile / email (optional)", 2)
        val scroll = ScrollView(this).apply { addView(form) }
        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle("Create RTI application")
            .setView(scroll)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Build draft", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val questionList = questions.text.toString().lines().map { it.trim() }.filter { it.isNotBlank() }
                val request = com.myapk.assistant.knowledge.RtiDraftRequest(
                    applicantName = applicant.text.toString(),
                    postalAddress = address.text.toString(),
                    publicAuthority = authority.text.toString(),
                    subject = subject.text.toString(),
                    background = background.text.toString(),
                    informationRequested = questionList,
                    feeDetails = fee.text.toString(),
                    contactDetails = contact.text.toString(),
                    language = if (languageChoice.selectedItemPosition == 1)
                        com.myapk.assistant.knowledge.RtiDraftLanguage.HINDI
                    else com.myapk.assistant.knowledge.RtiDraftLanguage.ENGLISH
                )
                val baseDraft = runCatching {
                    com.myapk.assistant.knowledge.RtiDraftBuilder.build(request)
                }
                if (baseDraft.isFailure) {
                    toast(baseDraft.exceptionOrNull()?.message ?: "Please complete the required fields.")
                    return@setOnClickListener
                }
                toast("Searching your local documents and preparing the draft…")
                knowledgeExecutor.execute {
                    val query = listOf(request.subject, request.background, questionList.joinToString(" "))
                        .joinToString(" ").take(4_000)
                    val passages = knowledgeDir.listFiles()
                        ?.filter { it.isFile && !it.name.endsWith(".partial") }
                        ?.take(8)
                        .orEmpty()
                        .flatMap { file ->
                            runCatching {
                                com.myapk.assistant.knowledge.KnowledgeSearchEngine.passages(
                                    file.name.removeSuffix(".enc"), extractKnowledgeText(file)
                                )
                            }.getOrDefault(emptyList())
                        }
                    val references = com.myapk.assistant.knowledge.KnowledgeSearchEngine
                        .search(query, passages, limit = 8)
                        .map { it.passage }
                    val finalDraft = runCatching {
                        com.myapk.assistant.knowledge.RtiDraftBuilder.build(request.copy(sourcePassages = references))
                    }.getOrElse { baseDraft.getOrThrow() }
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        editor.setText(finalDraft)
                        editor.setSelection(0)
                        toast(if (references.isEmpty()) "RTI template ready. No matching local source passages were found."
                            else "RTI draft ready with ${references.size} local source references. Verify original documents.")
                    }
                }
            }
        }
        dialog.show()
    }

    private fun shareText() {
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_TEXT, editor.text.toString())
        }, "Share text"))
    }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
    override fun onDestroy() {
        pendingDictationStart = false
        offlineRecorder?.stop()
        speechExecutor.shutdownNow()
        knowledgeExecutor.shutdownNow()
        knowledgeTextCache.clear()
        recognizer?.destroy()
        recognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }
}
