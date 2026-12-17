package com.myapk.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.content.ContextCompat
import com.myapk.assistant.security.ActionDispatchResult
import com.myapk.assistant.security.ActionRisk
import com.myapk.assistant.security.InstructionOrigin
import com.myapk.assistant.security.ProposedAction
import com.myapk.assistant.security.SecurityStore
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Detects keyboard visibility and handles explicit draft insertion requests.
 * It never reads typed text, password values, or editable node contents.
 */
class KeyboardVisibilityService : AccessibilityService() {
    @Volatile private var lastPublishedVisibility: Boolean? = null

    private val queryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == EdgeHandleService.ACTION_QUERY_KEYBOARD_VISIBILITY) {
                publishKeyboardVisibility(force = true)
            }
        }
    }

    private val insertionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != KeyboardVisibilityService.ACTION_INSERT_TEXT) return
            val text = intent.getStringExtra(KeyboardVisibilityService.EXTRA_INSERT_TEXT).orEmpty()
            Handler(Looper.getMainLooper()).postDelayed({ insertTextAtFocusedField(text) }, INSERT_RETURN_DELAY_MS)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        serviceInfo = serviceInfo.apply {
            // Window lifecycle events are sufficient; do not subscribe to focused-view events.
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                AccessibilityEvent.TYPE_WINDOWS_CHANGED or
                AccessibilityEvent.TYPE_VIEW_FOCUSED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            notificationTimeout = 150
        }
        ContextCompat.registerReceiver(
            this,
            queryReceiver,
            IntentFilter(EdgeHandleService.ACTION_QUERY_KEYBOARD_VISIBILITY),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        ContextCompat.registerReceiver(
            this,
            insertionReceiver,
            IntentFilter(KeyboardVisibilityService.ACTION_INSERT_TEXT),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        publishKeyboardVisibility()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        publishKeyboardVisibility()
    }

    /**
     * Inserts only after an explicit user request. It inspects editable/password flags,
     * never reads AccessibilityNodeInfo.text or surrounding field contents.
     * The draft temporarily replaces the system clipboard to use ACTION_PASTE at cursor.
     */
    private fun insertTextAtFocusedField(text: String) {
        if (text.isBlank() || text.length > KeyboardVisibilityService.MAX_INSERT_CHARS) {
            Toast.makeText(this, "Draft is empty or exceeds the insertion limit.", Toast.LENGTH_SHORT).show()
            return
        }
        val activeRoot = rootInActiveWindow
        val target = activeRoot?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        activeRoot?.recycle()
        if (target == null || !target.isEditable || target.isPassword ||
            !target.isEnabled || !target.isVisibleToUser) {
            target?.recycle()
            Toast.makeText(this, "No safe editable field is focused. Draft was not inserted.", Toast.LENGTH_LONG).show()
            return
        }
        val inserted = runCatching {
            SecurityStore(applicationContext).use { security ->
                var pasted = false
                val result = security.actionDispatcher.dispatch(
                    ProposedAction("INSERT_APPROVED_DRAFT_AT_CURSOR", InstructionOrigin.USER),
                    ActionRisk.SENSITIVE,
                    userConfirmed = true
                ) {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("MyAssist draft", text))
                    pasted = target.performAction(AccessibilityNodeInfo.ACTION_PASTE)
                    check(pasted) { "The target app did not accept the paste action." }
                }
                result == ActionDispatchResult.EXECUTED && pasted
            }
        }.getOrElse {
            Toast.makeText(this, "Insertion failed safely: ${it.message ?: "security or paste error"}", Toast.LENGTH_LONG).show()
            false
        }
        target.recycle()
        Toast.makeText(
            this,
            if (inserted) "Draft pasted at the cursor. Clipboard now contains this draft."
            else "Draft was not inserted. Check the target field and try again.",
            Toast.LENGTH_LONG
        ).show()
    }

    override fun onInterrupt() {
        // Re-evaluate actual window state instead of assuming the keyboard closed.
        publishKeyboardVisibility()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(queryReceiver) }
        runCatching { unregisterReceiver(insertionReceiver) }
        publishVisibility(false, force = true)
        super.onDestroy()
    }

    private fun publishKeyboardVisibility(force: Boolean = false) {
        // Some devices briefly make the interactive window list unavailable during transitions.
        // Do not convert an unavailable list into a false "keyboard hidden" event.
        val currentWindows = runCatching { windows }.getOrNull() ?: return
        val isKeyboardVisible = currentWindows.any { window ->
            window.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD
        }
        publishVisibility(isKeyboardVisible, force)
    }

    private fun publishVisibility(visible: Boolean, force: Boolean = false) {
        if (!force && lastPublishedVisibility == visible) return
        lastPublishedVisibility = visible
        sendBroadcast(
            Intent(EdgeHandleService.ACTION_KEYBOARD_VISIBILITY_CHANGED)
                .setPackage(packageName)
                .putExtra(EdgeHandleService.EXTRA_KEYBOARD_VISIBLE, visible)
        )
    }

    companion object {
        const val ACTION_INSERT_TEXT = "com.myapk.assistant.INSERT_TEXT_AT_CURSOR"
        const val EXTRA_INSERT_TEXT = "com.myapk.assistant.EXTRA_INSERT_TEXT"
        private const val MAX_INSERT_CHARS = 50_000
        private const val INSERT_RETURN_DELAY_MS = 800L
    }
}
