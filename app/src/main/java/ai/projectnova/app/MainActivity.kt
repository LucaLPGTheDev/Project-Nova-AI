package ai.projectnova.app

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.util.UUID

/**
 * Screenshot-inspired chat shell.
 *
 * Model discovery and selection are implemented, but generation remains disabled
 * until a tested Android inference backend is connected.
 */
class MainActivity : Activity() {
    private lateinit var storage: NovaStorage
    private lateinit var transcript: LinearLayout
    private lateinit var input: EditText
    private lateinit var status: TextView
    private lateinit var modelButton: TextView
    private lateinit var scroll: ScrollView
    private var activeChatId: String = UUID.randomUUID().toString()
    private var activeModel: String? = null
    private var isForeground = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        storage = NovaStorage(this)
        activeChatId = savedInstanceState?.getString(KEY_CHAT_ID) ?: storage.createChatId()
        activeModel = savedInstanceState?.getString(KEY_MODEL)
        if (activeModel == null || storage.findModel(activeModel!!) == null) activeModel = null
        buildUi()
        restoreChat()
        refreshModelLabel()
    }

    override fun onStart() {
        super.onStart()
        isForeground = true
        status.text = if (activeModel == null) "Offline • choose a local model" else "Selected • inference engine not connected"
    }

    override fun onStop() {
        // Future inference and downloads must be cancelled here.
        isForeground = false
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(KEY_CHAT_ID, activeChatId)
        outState.putString(KEY_MODEL, activeModel)
        super.onSaveInstanceState(outState)
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(8))
            setBackgroundColor(BLACK)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(roundButton("☰", 48) { showChatActions() })
        modelButton = roundButton("Nova", 0) { showModelPicker() }.apply {
            textSize = 16f
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding(dp(18), 0, dp(18), 0)
        }
        val modelParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
            leftMargin = dp(10); rightMargin = dp(10)
        }
        header.addView(modelButton, modelParams)
        header.addView(roundButton("•••", 48) { showModelPicker() })
        root.addView(header)

        status = TextView(this).apply {
            text = "Offline • choose a local model"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(0xFF969696.toInt())
            setPadding(0, dp(8), 0, dp(6))
        }
        root.addView(status)

        scroll = ScrollView(this).apply { isFillViewport = true }
        transcript = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(12), dp(2), dp(12))
        }
        scroll.addView(transcript)
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(6), dp(8), dp(6))
            background = rounded(0xFF292929.toInt(), 100)
        }
        composer.addView(roundButton("+", 42) { showChatActions() }.apply {
            background = null
            textSize = 27f
        })
        input = EditText(this).apply {
            hint = "Message Nova…"
            textSize = 16f
            setSingleLine(false)
            maxLines = 4
            setTextColor(WHITE)
            setHintTextColor(0xFFB0B0B0.toInt())
            setBackgroundColor(0x00000000)
            setPadding(dp(8), dp(4), dp(4), dp(4))
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) {
                    sendMessage(); true
                } else false
            }
        }
        composer.addView(input, LinearLayout.LayoutParams(0, dp(48), 1f))
        composer.addView(roundButton("🎙", 42) {
            Toast.makeText(this, "Voice input is not enabled yet.", Toast.LENGTH_SHORT).show()
        }.apply { background = null; textSize = 19f })
        composer.addView(roundButton("↑", 46) { sendMessage() }.apply {
            textSize = 27f
            setTextColor(WHITE)
            background = rounded(0xFF3985F6.toInt(), 100)
        })
        root.addView(composer, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(58)
        ).apply { topMargin = dp(8) })

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        }
        nav.addView(navItem("⌂", true) { showChatActions() }, LinearLayout.LayoutParams(0, dp(48), 1f))
        nav.addView(navItem("▧", false) { showModelPicker() }, LinearLayout.LayoutParams(0, dp(48), 1f))
        nav.addView(navItem("⠿", false) { showChatActions() }, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(nav)

        setContentView(root)
    }

    private fun sendMessage() {
        if (!isForeground) return
        val message = input.text.toString().trim()
        if (message.isEmpty()) return
        input.text.clear()
        hideKeyboard()
        addBubble("You", message)
        storage.appendMessage(activeChatId, "You", message)

        if (isModelSwitchCommand(message)) {
            val installed = storage.listModels()
            val reply = if (installed.isEmpty()) {
                "There are no local GGUF models installed yet. Open the model selector after adding a .gguf model to Nova's Models folder."
            } else {
                "Available local models:\n" + installed.mapIndexed { i, file -> "${i + 1}. ${file.nameWithoutExtension}" }.joinToString("\n") +
                    "\n\nType the exact model name to select it, or use the model selector at the top."
            }
            addAssistantNotice(reply)
            return
        }

        val chosen = storage.findModelByName(message)
        if (chosen != null) {
            activeModel = chosen.name
            refreshModelLabel()
            val reply = "Selected model: ${chosen.nameWithoutExtension}. The model is detected, but text generation is not available until Nova's Android inference engine is integrated."
            addAssistantNotice(reply)
            return
        }

        val reply = if (activeModel == null) {
            "No local model is selected. Type “switch model” to see installed models, or tap the model name at the top."
        } else {
            "“${activeModel!!.removeSuffix(".gguf")}” is selected, but Nova's local inference engine is not connected yet. I won't display a fake AI response."
        }
        addAssistantNotice(reply)
    }

    private fun isModelSwitchCommand(text: String): Boolean {
        val normalized = text.lowercase()
        return normalized.contains("switch model") || normalized == "models" ||
            normalized == "change model" || normalized == "list models"
    }

    private fun addAssistantNotice(message: String) {
        addBubble("Nova", message)
        storage.appendMessage(activeChatId, "Nova", message)
    }

    private fun restoreChat() {
        storage.readMessages(activeChatId).forEach { (speaker, message) -> addBubble(speaker, message) }
        if (transcript.childCount == 0) {
            addWelcome()
        }
    }

    private fun addWelcome() {
        val welcome = TextView(this).apply {
            text = "What would you like to work on?"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(WHITE)
            setPadding(dp(12), dp(30), dp(12), dp(30))
        }
        transcript.addView(welcome, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT
        ))
    }

    private fun addBubble(speaker: String, message: String) {
        val view = TextView(this).apply {
            text = message
            textSize = 16f
            setTextColor(WHITE)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = rounded(if (speaker == "You") 0xFF292929.toInt() else 0xFF171717.toInt(), 20)
        }
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            setMargins(if (speaker == "You") dp(38) else 0, dp(7), if (speaker == "You") 0 else dp(38), dp(7))
        }
        transcript.addView(view, params)
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun showModelPicker() {
        val models = storage.listModels()
        val labels = models.map { it.nameWithoutExtension }.toMutableList()
        labels.add("Import model later")
        AlertDialog.Builder(this)
            .setTitle("Choose a local model")
            .setItems(labels.toTypedArray()) { _, which ->
                if (which < models.size) {
                    activeModel = models[which].name
                    refreshModelLabel()
                    status.text = "Selected • inference engine not connected"
                    addAssistantNotice("Selected model: ${models[which].nameWithoutExtension}. Generation will work after the local inference engine is integrated.")
                } else {
                    AlertDialog.Builder(this).setTitle("Model files")
                        .setMessage("Nova currently detects .gguf files in its private Models folder. A model download/import screen is planned but is not implemented yet.")
                        .setPositiveButton("OK", null).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showChatActions() {
        val actions = arrayOf("New chat", "Delete current chat", "Choose model", "Show installed models")
        AlertDialog.Builder(this).setTitle("Nova")
            .setItems(actions) { _, which ->
                when (which) {
                    0 -> {
                        activeChatId = storage.createChatId()
                        transcript.removeAllViews()
                        addWelcome()
                    }
                    1 -> {
                        storage.deleteChat(activeChatId)
                        activeChatId = storage.createChatId()
                        transcript.removeAllViews()
                        addWelcome()
                    }
                    2 -> showModelPicker()
                    3 -> sendCommand("switch model")
                }
            }.show()
    }

    private fun sendCommand(command: String) {
        addBubble("You", command)
        storage.appendMessage(activeChatId, "You", command)
        val models = storage.listModels()
        val reply = if (models.isEmpty()) "No local .gguf models found. The model folder is currently empty." else
            "Installed models:\n" + models.joinToString("\n") { "• ${it.nameWithoutExtension}" } +
                "\n\nType a model name to select it."
        addAssistantNotice(reply)
    }

    private fun refreshModelLabel() {
        modelButton.text = activeModel?.removeSuffix(".gguf") ?: "Nova · Select model"
    }

    private fun hideKeyboard() {
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(input.windowToken, 0)
    }

    private fun roundButton(label: String, width: Int, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            textSize = 20f
            setTextColor(WHITE)
            background = rounded(0xFF292929.toInt(), 100)
            setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(if (width == 0) -2 else dp(width), dp(48))
        }

    private fun navItem(label: String, selected: Boolean, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(if (selected) WHITE else 0xFFAAAAAA.toInt())
            if (selected) background = rounded(0xFF242424.toInt(), 100)
            setOnClickListener { action() }
        }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val KEY_CHAT_ID = "active_chat_id"
        private const val KEY_MODEL = "active_model"
        private const val BLACK = 0xFF000000.toInt()
        private const val WHITE = 0xFFFFFFFF.toInt()
    }
}

private class NovaStorage(context: Context) {
    private val root = File(context.filesDir, "nova").apply { mkdirs() }
    private val chats = File(root, "chats").apply { mkdirs() }
    private val generated = File(root, "generated").apply { mkdirs() }
    val models = File(root, "models").apply { mkdirs() }

    fun createChatId(): String = UUID.randomUUID().toString()

    fun appendMessage(chatId: String, speaker: String, message: String) {
        val safeMessage = message.replace("\t", " ").replace("\n", " ")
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

    fun listModels(): List<File> = models.listFiles()
        ?.filter { it.isFile && it.extension.equals("gguf", ignoreCase = true) }
        ?.sortedBy { it.name.lowercase() } ?: emptyList()

    fun findModel(name: String): File? = listModels().firstOrNull { it.name == name }

    fun findModelByName(name: String): File? = listModels().firstOrNull {
        it.name.equals(name.trim(), ignoreCase = true) ||
            it.nameWithoutExtension.equals(name.trim(), ignoreCase = true)
    }

    fun deleteChat(chatId: String) {
        chatFile(chatId).delete()
        File(generated, chatId).deleteRecursively()
        File(chats, chatId).deleteRecursively()
    }

    private fun chatFile(chatId: String): File = File(chats, "$chatId.txt")
}
