package ai.projectnova.app

import android.app.Activity
import android.os.Bundle
import android.content.Context
import android.graphics.Typeface
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.util.UUID

/** Native app shell. Model inference is not wired up yet. */
class MainActivity : Activity() {
    private lateinit var storage: NovaStorage
    private lateinit var transcript: LinearLayout
    private lateinit var input: EditText
    private lateinit var status: TextView
    private var activeChatId: String = UUID.randomUUID().toString()
    private var isForeground = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        storage = NovaStorage(this)
        activeChatId = savedInstanceState?.getString(KEY_CHAT_ID) ?: storage.createChatId()
        buildUi()
        restoreChat()
    }

    override fun onStart() {
        super.onStart()
        isForeground = true
        status.text = "Ready • on-device foundation"
    }

    override fun onStop() {
        // Any future inference/download task must be cancelled here.
        // No background service, worker, alarm, or boot receiver is used.
        isForeground = false
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(KEY_CHAT_ID, activeChatId)
        super.onSaveInstanceState(outState)
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 18)
            setBackgroundColor(0xFF10131B.toInt())
        }
        root.addView(TextView(this).apply {
            text = "NOVA AI"
            textSize = 25f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFFF2F4FA.toInt())
        })
        status = TextView(this).apply {
            text = "Starting…"
            textSize = 12f
            setTextColor(0xFF9BA8BD.toInt())
            setPadding(0, 4, 0, 16)
        }
        root.addView(status)

        val scroll = ScrollView(this)
        transcript = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(transcript)
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        input = EditText(this).apply {
            hint = "Message Nova…"
            textSize = 16f
            setSingleLine(false)
            setTextColor(0xFFF2F4FA.toInt())
            setHintTextColor(0xFF7F8BA1.toInt())
        }
        root.addView(input)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        actions.addView(Button(this).apply {
            text = "Send"
            setOnClickListener { sendMessage() }
        })
        actions.addView(Button(this).apply {
            text = "New chat"
            setOnClickListener {
                activeChatId = storage.createChatId()
                transcript.removeAllViews()
                addBubble("Nova", "New local conversation. The AI engine will be integrated in a later milestone.")
            }
        })
        actions.addView(Button(this).apply {
            text = "Delete chat"
            setOnClickListener {
                storage.deleteChat(activeChatId)
                activeChatId = storage.createChatId()
                transcript.removeAllViews()
                addBubble("Nova", "Conversation and its chat-linked generated files deleted.")
            }
        })
        root.addView(actions)
        setContentView(root)
    }

    private fun sendMessage() {
        if (!isForeground) return
        val message = input.text.toString().trim()
        if (message.isEmpty()) return
        storage.appendMessage(activeChatId, "You", message)
        addBubble("You", message)
        input.text.clear()
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(input.windowToken, 0)

        // Placeholder is explicit: no network call and no fake model response.
        val placeholder = "Chat UI is ready. A local language model is not integrated yet."
        addBubble("Nova", placeholder)
        storage.appendMessage(activeChatId, "Nova", placeholder)
    }

    private fun restoreChat() {
        storage.readMessages(activeChatId).forEach { (speaker, message) -> addBubble(speaker, message) }
        if (transcript.childCount == 0) {
            addBubble("Nova", "Welcome to Project Nova AI. This is the first local Android build.")
        }
    }

    private fun addBubble(speaker: String, message: String) {
        val view = TextView(this).apply {
            text = "$speaker\n$message"
            textSize = 15f
            setTextColor(0xFFE7EBF4.toInt())
            setBackgroundColor(if (speaker == "You") 0xFF26344A.toInt() else 0xFF1B2230.toInt())
            setPadding(16, 12, 16, 12)
        }
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, 0, 0, 12) }
        transcript.addView(view, params)
    }

    companion object { private const val KEY_CHAT_ID = "active_chat_id" }
}

private class NovaStorage(context: Context) {
    private val root = File(context.filesDir, "nova").apply { mkdirs() }
    private val chats = File(root, "chats").apply { mkdirs() }
    private val generated = File(root, "generated").apply { mkdirs() }
    // Shared model files are deliberately separate from chat-owned files.
    @Suppress("unused")
    private val models = File(root, "models").apply { mkdirs() }

    fun createChatId(): String = UUID.randomUUID().toString()

    fun appendMessage(chatId: String, speaker: String, message: String) {
        val safeMessage = message.replace("\n", " ")
        chatFile(chatId).appendText("$speaker\t$safeMessage\n", Charsets.UTF_8)
    }

    fun readMessages(chatId: String): List<Pair<String, String>> {
        val file = chatFile(chatId)
        if (!file.exists()) return emptyList()
        return file.readLines(Charsets.UTF_8).mapNotNull { line ->
            val split = line.split("\t", limit = 2)
            if (split.size == 2) split[0] to split[1] else null
        }
    }

    fun deleteChat(chatId: String) {
        chatFile(chatId).delete()
        // Only assets belonging to this chat are removed.
        File(generated, chatId).deleteRecursively()
        File(chats, chatId).deleteRecursively()
    }

    private fun chatFile(chatId: String): File = File(chats, "$chatId.txt")
}
