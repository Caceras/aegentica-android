package com.caceras.surfacelab

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * The assistant panel, opened above the current app by [AssistantSession]
 * (or directly from Settings, without screen context). It shows what Android
 * shared and asks the phone agent about it ([AgentSession]: OpenRouter, with the
 * screen's text and screenshot attached). Gemini Nano, or the connected model
 * after its own opt-in, answers when OpenRouter cannot be reached or no key is
 * saved, and says so. Hold the microphone to talk; it sends when you let go.
 * Generated text is never run as a command: tools go through the playbook and
 * the hands' own checks, and every follow-up is a button the owner presses.
 */
class AssistantActivity : Activity() {
    private lateinit var identity: TextView
    private lateinit var route: TextView
    private lateinit var close: ImageButton
    private lateinit var thumbnail: ImageView
    private lateinit var seen: TextView
    private lateinit var history: LinearLayout
    private lateinit var feedback: TextView
    private lateinit var recovery: LinearLayout
    private lateinit var quiet: ImageButton
    private val capture = AssistantCapture()
    private val completed = mutableListOf<Turn>()
    private var successful = false
    private var foreground = false
    private var listening = false
    private var dictating = false
    private var micWasOn = false
    private var pendingMic = false
    private var audioOn = false
    private var localOnly = false
    private val stream by lazy { StreamUpdates { answer.text = Markdown.render(it, dp(18), true) } }
    private val automaticMic = Runnable {
        if (foreground && !isFinishing && !listening && !busy() && question.isBlank() && input.text.isBlank() &&
            (ears ?: Ears(this).also { ears = it }).available()) listen()
    }
    private val noScreen = Runnable { settled = true; showContext() }
    private var dictationBase = ""
    private var renderedSteps = emptyList<AgentStep>()
    private lateinit var chip: LinearLayout
    private lateinit var suggestions: HorizontalScrollView
    private lateinit var chips: LinearLayout
    private lateinit var card: LinearLayout
    private lateinit var asked: TextView
    private lateinit var input: EditText
    private lateinit var mic: ImageButton
    private lateinit var send: ImageButton
    private lateinit var plus: ImageButton
    private lateinit var model: ImageButton
    private val sendFill = GradientDrawable().apply { shape = GradientDrawable.OVAL }
    /** The floating window draws the sheet, including the rounded corners. */
    private val sheet = GradientDrawable()
    private lateinit var status: TextView
    private lateinit var answer: TextView
    private lateinit var actions: LinearLayout
    private lateinit var follows: LinearLayout
    private val main = Handler(Looper.getMainLooper())
    private var unlisten: (() -> Unit)? = null
    private var brain: SurfaceBrain? = null
    private var ears: Ears? = null
    private var mouth: Mouth? = null
    private var request = 0
    private var question = ""
    private var reply = ""
    private var settled = false
    private var invocation = 0
    /** Text selected in another app (the selection menu's "Ægentica"); null for the assistant gesture. */
    private var selection: String? = null
    /** The selection came from an editable field, so an answer can replace it. */
    private var editable = false
    private var source = ""
    private lateinit var steps: LinearLayout
    private lateinit var approvalCard: LinearLayout
    private lateinit var scroll: CappedScroll
    /** The phone agent's conversation for this invocation; null until a question goes to it. */
    private var agent: AgentSession? = null
    /** The screen goes with the first question of an invocation only; follow-ups continue the same conversation. */
    private var agentScreenSent = false
    /** The current exchange runs on the agent, not on Nano or the connected model. */
    private var agentMode = false
    /** The agent's finished exchange was handled once (actions shown, reply read). */
    private var agentSettled = false
    private var micDownAt = 0L
    /** The agent started using the hands: the rabbit's bar has the conversation now, so leaving stops nothing. */
    private var handedOver = false
    private val stepAside: () -> Unit = { if (agentMode && agentRunning() && !isFinishing) { handedOver = true; finish() } }
    /** Where "Replace" sends the answer when the sheet was opened from inside the app (the keyboard). */
    private var handback: ((String) -> Unit)? = null
    /** A job handed to the server agent on aegentica.se, shown below the answer. */
    private lateinit var jobs: JobCard
    /** The composer's next words go to this job (or answer its question) instead of a new question. */
    private var telling: Pair<ServerJobs.Job, ServerJobs.Input?>? = null
    /** The last question was spoken, so a priced step is read back and may be approved by voice. */
    private var voiceFirst = false
    private val jobWatcher: (ServerJobs.Job) -> Unit = { job -> if (!isFinishing) jobChanged(job) }
    /** The browser inside the sheet, where the agent (and the owner) browse: its pages and the one on screen. */
    private lateinit var browserBox: LinearLayout
    private lateinit var browserFrame: android.widget.FrameLayout
    private lateinit var browserTabs: LinearLayout
    private val browserWatcher: () -> Unit = { if (!isFinishing) renderBrowser() }

    /** The answer goes back to whoever opened the sheet with text: the selection menu's caller, or [withText]'s handback. */
    private fun handBack(text: String) {
        val back = handback
        if (back != null) { handback = null; back(text) } else setResult(RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, text))
        finish()
    }

    private fun prefs() = getSharedPreferences("surfacelab", 0)
    /** The owner can leave the screen out of a question with one tap on the context chip. */
    private fun screenOn() = prefs().getBoolean("assistant_screen", true)
    private fun sharedScreen() = ScreenContexts.current.takeIf { invocation == ScreenContexts.invocation } ?: ScreenContext()

    private fun hint() = when {
        listening -> "Listening…"
        telling != null -> telling?.second?.let { "Answer: " + it.prompt.oneLine().take(60) } ?: "Tell the job…"
        agentRunning() -> "Add an instruction"
        successful -> "Ask a follow-up"
        selection != null -> "Ask about the selection"
        !sharedScreen().empty && screenOn() -> "Ask about this screen"
        else -> "Ask anything"
    }

    private fun context(): ScreenContext = selection?.let { ScreenContext(source, it, null, true) }
        ?: sharedScreen().takeIf { screenOn() } ?: ScreenContext()

    private fun press() = ColorStateList.valueOf(ink(R.color.ask_press))
    private fun pill(fill: Int?, radius: Int) = GradientDrawable().apply { fill?.let { setColor(ink(it)) }; cornerRadius = dp(radius).toFloat() }

    /**
     * The sheet's surface: opaque, in the theme's own colours, like aegentica.se's composer and
     * popovers (its design contract excludes blur and glass), so it reads the same over any app.
     */
    private fun surface() {
        sheet.setColor(ink(R.color.ask_surface))
        if (android.os.Build.VERSION.SDK_INT >= 31) window.setBackgroundBlurRadius(0)
    }

    private fun icon(drawable: Int, description: String, tagName: String, size: Int = 18, action: () -> Unit) = ImageButton(this).apply {
        setImageResource(drawable); imageTintList = ColorStateList.valueOf(ink(R.color.ask_ink_3)); scaleType = ImageView.ScaleType.FIT_CENTER
        contentDescription = description; tag = tagName
        background = RippleDrawable(press(), null, null)
        val side = (dp(40) - dp(size)) / 2; setPadding(side, side, side, side)
        setOnClickListener { performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); action() }
    }

    /** A quiet rounded chip: suggestions before the first question, links and numbers after an answer. */
    private fun chipView(title: String, tagName: String?, lead: Int? = null, run: () -> Unit) = label(title, 13.5f).apply {
        tag = tagName; gravity = Gravity.CENTER_VERTICAL; maxLines = 1; setLineSpacing(0f, 1f); isFocusable = true; buttonSemantics()
        setTextColor(ink(R.color.ask_ink_2))
        background = InsetDrawable(RippleDrawable(press(), pill(R.color.ask_fill, 16), null), 0, dp(6), 0, dp(6))
        setPadding(dp(if (lead != null) 10 else 14), 0, dp(14), 0)
        lead?.let { getDrawable(it)!!.mutate().apply { setTint(ink(R.color.ask_ink_3)); setBounds(0, 0, dp(15), dp(15)) } }?.let { setCompoundDrawablesRelative(it, null, null, null); compoundDrawablePadding = dp(6) }
        setOnClickListener { run() }
    }

    private fun TextView.singleLine() {
        maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setLineSpacing(0f, 1f)
    }

    private fun strip(row: View) = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        addView(row)
    }

    private fun questionView() = label("", 14f).apply {
        background = pill(R.color.ask_fill, 18); setTextColor(ink(R.color.ask_ink_2))
        padDp(13, 8, 13, 8); setTextIsSelectable(true)
    }

    private fun questionParams() = LinearLayout.LayoutParams(-2, -2).apply {
        gravity = Gravity.END; marginStart = dp(30); marginEnd = dp(4); topMargin = dp(8); bottomMargin = dp(4)
    }

    private fun answerView() = label("", 16f).apply {
        setTextColor(ink(R.color.ask_ink)); setTextIsSelectable(true); setLineSpacing(0f, 1.23f)
        padDp(2, 7, 8, 2)
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val metrics = resources.displayMetrics
        val width = minOf(metrics.widthPixels - dp(20), dp(680))
        // Keep the source and destination visible before the first send and on every follow-up.
        model = icon(R.drawable.ic_surface, "Model", "assistant-model", 20) { modelTapped() }.apply {
            imageTintList = ColorStateList.valueOf(ink(R.color.ask_on_ink))
            background = InsetDrawable(pill(R.color.ask_ink, 18), dp(6))
            padDp(13, 13, 13, 13)
        }
        identity = label("Ægentica", 16f).apply {
            tag = "assistant-signum"; medium(); setTextColor(ink(R.color.ask_ink)); singleLine()
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        route = label("", 12f).apply { tag = "assistant-route"; singleLine(); setTextColor(ink(R.color.ask_ink_3)) }
        val name = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(identity); addView(route)
            setOnClickListener { model.performClick() }
        }
        thumbnail = ImageView(this).apply {
            tag = "assistant-thumbnail"; scaleType = ImageView.ScaleType.CENTER_CROP
            background = pill(R.color.ask_fill, 5); clipToOutline = true
        }
        seen = label("", 13f).apply {
            tag = "assistant-seen"; medium(); singleLine(); setTextColor(ink(R.color.ask_ink_2))
            maxWidth = (width * 0.22f).toInt()
        }
        chip = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; tag = "assistant-screen"; isFocusable = true; buttonSemantics()
            background = InsetDrawable(RippleDrawable(press(), pill(R.color.ask_fill, 18), null), 0, dp(6), 0, dp(6))
            padDp(12, 0, 12, 0)
            addView(thumbnail, LinearLayout.LayoutParams(dp(19), dp(26)).apply { marginEnd = dp(7) })
            addView(seen, LinearLayout.LayoutParams(-2, -2))
            setOnClickListener { chipTapped() }
            setOnLongClickListener { previewContext(); true }
        }
        close = icon(R.drawable.ic_close, "Dismiss assistant", "assistant-close", 17) {
            if (card.visibility == View.VISIBLE || capture.waiting) clearThread() else finish()
        }
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; padDp(4, 0, 0, 0)
            addView(model, LinearLayout.LayoutParams(dp(48), dp(48)))
            addView(name, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(4); marginEnd = dp(6) })
            addView(chip, LinearLayout.LayoutParams(-2, dp(48)))
            addView(close, LinearLayout.LayoutParams(dp(46), dp(48)))
        }

        history = LinearLayout(this).apply { tag = "assistant-history"; orientation = LinearLayout.VERTICAL }
        asked = questionView().apply { tag = "assistant-question" }
        answer = answerView().apply { tag = "assistant-answer" }
        follows = LinearLayout(this).apply { tag = "assistant-follows"; gravity = Gravity.CENTER_VERTICAL }
        status = label("", 13f).apply {
            tag = "assistant-status"; setLineSpacing(0f, 1.08f); setTextColor(ink(R.color.ask_ink_3))
            padDp(2, 6, 8, 6); accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        recovery = LinearLayout(this).apply { tag = "assistant-recovery" }
        actions = LinearLayout(this).apply { tag = "assistant-actions"; gravity = Gravity.CENTER_VERTICAL }
        steps = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; tag = "assistant-steps"; visibility = View.GONE; padDp(0, 4, 4, 2) }
        approvalCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; tag = "assistant-approval"; visibility = View.GONE; padDp(12, 10, 12, 8)
            background = pill(R.color.ask_fill, 18)
        }
        val threadBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(history, LinearLayout.LayoutParams(-1, -2))
            addView(asked, questionParams())
            addView(steps, LinearLayout.LayoutParams(-1, -2))
            addView(answer, LinearLayout.LayoutParams(-1, -2))
            addView(approvalCard, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8); marginEnd = dp(10) })
            jobs = JobCard(this@AssistantActivity, object : JobCard.Host {
                override fun tell(job: ServerJobs.Job, input: ServerJobs.Input?) = tellJob(job, input)
                override fun opened() { finish() }
            })
            addView(jobs.view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8); marginEnd = dp(10) })
            addView(status, LinearLayout.LayoutParams(-1, -2))
            addView(strip(recovery), LinearLayout.LayoutParams(-1, -2))
            addView(strip(follows), LinearLayout.LayoutParams(-1, -2))
            addView(strip(actions), LinearLayout.LayoutParams(-1, -2))
        }
        card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; tag = "assistant-card"; visibility = View.GONE; padDp(12, 0, 8, 0)
            scroll = CappedScroll(this@AssistantActivity).apply {
                tag = "assistant-scroll"; addView(threadBody); isVerticalScrollBarEnabled = true
            }
            addView(scroll, LinearLayout.LayoutParams(-1, -2))
        }
        chips = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; padDp(6, 0, 6, 0) }
        suggestions = strip(chips).apply { tag = "assistant-suggestions" }
        feedback = label("", 14f).apply {
            tag = "assistant-feedback"; visibility = View.GONE; padDp(12, 6, 12, 6)
            setTextColor(ink(R.color.ask_ink_2)); accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        input = EditText(this).apply {
            tag = "assistant-input"; textSize = 16f; background = null; gravity = Gravity.CENTER_VERTICAL
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                android.text.InputType.TYPE_TEXT_FLAG_AUTO_CORRECT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 1; maxLines = 3; minHeight = dp(52); isSaveEnabled = false
            setTextColor(ink(R.color.ask_ink)); setHintTextColor(ink(R.color.ask_ink_3)); padDp(0, 12, 4, 12)
            imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setOnEditorActionListener { _, action, event ->
                val enter = event?.keyCode == android.view.KeyEvent.KEYCODE_ENTER && !event.isShiftPressed
                if (action != EditorInfo.IME_ACTION_SEND && !enter) false else {
                    if (event == null || event.action == android.view.KeyEvent.ACTION_UP && !event.isCanceled) {
                        if (!capture.waiting && (brain == null || input.text.isNotBlank())) ask(text.toString(), false)
                    }
                    true
                }
            }
            afterChange {
                if (!dictating && listening) cancelListening()
                if (capture.waiting) capture.cancel()
                if (it.isNotBlank()) main.removeCallbacks(automaticMic)
                updateSend(); showSuggestions()
            }
            setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                    main.removeCallbacks(automaticMic)
                    if (listening) cancelListening()
                }
                false
            }
        }
        mic = icon(R.drawable.ic_mic_line, "Speak your question", "assistant-mic", 22) { toggleListen() }.apply {
            imageTintList = ColorStateList.valueOf(ink(R.color.ask_ink))
            padDp(13, 13, 13, 13)
            setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        micDownAt = android.os.SystemClock.uptimeMillis()
                        v.isPressed = true; micWasOn = listening
                        if (!micWasOn) listen()
                    }
                    MotionEvent.ACTION_UP -> {
                        v.isPressed = false
                        if (micWasOn || android.os.SystemClock.uptimeMillis() - micDownAt >= HOLD_MS) finishListening()
                    }
                    MotionEvent.ACTION_CANCEL -> { v.isPressed = false; cancelListening() }
                }
                true
            }
        }
        send = ImageButton(this).apply {
            tag = "assistant-ask"; contentDescription = "Ask"; scaleType = ImageView.ScaleType.FIT_CENTER
            background = InsetDrawable(RippleDrawable(press(), sendFill, null), dp(5))
            setOnClickListener {
                when {
                    listening -> finishListening()
                    agentRunning() && input.text.isNotBlank() -> ask(input.text.toString(), false)
                    busy() -> interruptAnswer()
                    input.text.isBlank() && (question.isNotBlank() || context().empty && !waitingForScreen()) -> focusEditor()
                    else -> ask(input.text.toString(), false)
                }
            }
        }
        plus = icon(R.drawable.ic_plus, "More options", "assistant-plus", 18) { morePanel() }
        quiet = icon(R.drawable.ic_mute, "Stop reading aloud", "assistant-quiet", 19) { silence() }.apply { visibility = View.GONE }
        val bar = LinearLayout(this).apply {
            tag = "assistant-bar"; gravity = Gravity.CENTER_VERTICAL
            background = pill(R.color.ask_fill, 26)
            padDp(2, 0, 2, 0)
            addView(plus, LinearLayout.LayoutParams(dp(44), dp(48)))
            addView(input, LinearLayout.LayoutParams(0, -2, 1f))
            addView(quiet, LinearLayout.LayoutParams(dp(44), dp(48)))
            addView(mic, LinearLayout.LayoutParams(dp(48), dp(48)))
            addView(send, LinearLayout.LayoutParams(dp(48), dp(48)))
        }
        // The browser: page chips, open outside, close; the page itself below.
        browserTabs = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        browserFrame = android.widget.FrameLayout(this).apply { tag = "assistant-browser-page"; background = pill(R.color.ask_fill, 16); clipToOutline = true }
        browserBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; tag = "assistant-browser"; visibility = View.GONE; padDp(10, 2, 4, 6)
            addView(LinearLayout(this@AssistantActivity).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(HorizontalScrollView(this@AssistantActivity).apply { isHorizontalScrollBarEnabled = false; addView(browserTabs) }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(icon(R.drawable.ic_arrow_up_right, "Open this page in your browser", "assistant-browser-outside", 16) { openPageOutside() }, LinearLayout.LayoutParams(dp(40), dp(40)))
                addView(icon(R.drawable.ic_close, "Close the pages", "assistant-browser-close", 16) { SheetBrowser.closeAll() }, LinearLayout.LayoutParams(dp(40), dp(40)))
            }, LinearLayout.LayoutParams(-1, -2))
            addView(browserFrame, LinearLayout.LayoutParams(-1, minOf((metrics.heightPixels * 0.4f).toInt(), dp(420))).apply { marginEnd = dp(6) })
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; tag = "assistant-sheet"; padDp(6, 6, 6, 8)
            addView(header, LinearLayout.LayoutParams(-1, -2))
            addView(browserBox, LinearLayout.LayoutParams(-1, -2))
            // Let the thread give up room first when the IME leaves a short window.
            addView(card, LinearLayout.LayoutParams(-1, -2, 1f))
            addView(suggestions, LinearLayout.LayoutParams(-1, -2))
            addView(feedback, LinearLayout.LayoutParams(-1, -2))
            addView(bar, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5); marginStart = dp(2); marginEnd = dp(2) })
        }
        setContentView(root)
        // One floating sheet near the bottom, above the navigation bar and the keyboard.
        sheet.cornerRadius = dp(28).toFloat(); sheet.setStroke(dp(1), ink(R.color.ask_edge))
        window.setBackgroundDrawable(sheet)
        window.setElevation(dp(14).toFloat())
        window.setLayout(width, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        window.setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        window.attributes = window.attributes.apply {
            y = dp(10)
            // Never under the gesture bar or the keyboard, whatever the content does while it streams.
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                fitInsetsTypes = SHEET_INSETS
                fitInsetsSides = WindowInsets.Side.all()
                isFitInsetsIgnoringVisibility = false
            }
        }
        // The answer area's room follows the keyboard and the bars, so the sheet never outgrows its space.
        root.setOnApplyWindowInsetsListener { v, insets -> scroll.requestLayout(); v.onApplyWindowInsets(insets) }
        setFinishOnTouchOutside(true)
        surface()
        root.post { root.arrive() }
        unlisten = ScreenContexts.listen {
            if (invocation >= 0 && invocation != ScreenContexts.invocation) {
                cancelListening(); capture.cancel()
            }
            showContext()
        }
        Hands.onActive = stepAside
        ServerJobs.addObserver(jobWatcher)
        SheetBrowser.listener = browserWatcher
        start(intent, lastNonConfigurationInstance as? Retained, recreated = state != null)
        renderBrowser()
    }

    // ---------------------------------------------------------------- the browser inside the sheet

    /** The pages the agent opened: a chip each (the one on screen in ink), and the page on screen below. */
    private fun renderBrowser() {
        val pages = SheetBrowser.pages.toList()
        browserBox.visibility = if (pages.isEmpty()) View.GONE else View.VISIBLE
        browserTabs.removeAllViews()
        pages.forEach { page ->
            val on = page === SheetBrowser.active
            browserTabs.addView(chipView((page.title.ifBlank { page.host.ifBlank { "Page" } }).take(28) + if (page.loading) " …" else "", "assistant-browser-tab") { SheetBrowser.show(page) }.apply {
                setTextColor(ink(if (on) R.color.ask_ink else R.color.ask_ink_3)); contentDescription = "Page ${page.id}: ${page.title.ifBlank { page.url }}"
            }, LinearLayout.LayoutParams(-2, dp(40)).apply { marginEnd = dp(6) })
        }
        SheetBrowser.attach(browserFrame, this)
        SheetBrowser.active?.blocked?.let { status.text = it }
        scroll.taken = if (pages.isEmpty()) 0 else (browserFrame.layoutParams.height + dp(46))
        scroll.requestLayout()
    }

    private fun openPageOutside() {
        val url = SheetBrowser.active?.url?.takeIf { it.startsWith("http") } ?: return
        open(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
    }

    // ---------------------------------------------------------------- jobs on aegentica.se

    /** A job changed: the sheet adopts one its own conversation just handed over, and reads a price aloud when the owner talks. */
    private fun jobChanged(job: ServerJobs.Job) {
        if (jobs.job == null && !job.finished && agentMode && agent != null) { jobs.show(job); card.visibility = View.VISIBLE }
        if (jobs.job !== job) return
        if (telling?.first === job && telling?.second != null && job.inputs.none { it.requestId == telling?.second?.requestId }) endTelling()
        val priced = job.inputs.firstOrNull { it.priced && it.requestId !in job.readBack }
        if (priced != null && voiceFirst && agent?.running != true) readPrice(job, priced)
    }

    /** The composer talks to the job now: its next words steer it, or answer its question. */
    private fun tellJob(job: ServerJobs.Job, question: ServerJobs.Input?) {
        telling = job to question
        input.hint = question?.let { "Answer: " + it.prompt.oneLine().take(60) } ?: "Tell the job…"
        input.requestFocus()
        getSystemService(InputMethodManager::class.java)?.showSoftInput(input, 0)
    }

    private fun endTelling() { telling = null; input.hint = hint() }

    /** Words for the job: an answer to its open question, else its newest instruction. */
    private fun sendToJob(raw: String): Boolean {
        val (job, question) = telling ?: return false
        val text = raw.trim()
        if (text.isEmpty()) return true
        input.setText(""); hideKeyboard(); endTelling()
        status.text = "Sending to the job…"
        ServerJobs.tell(this, job, text, question) { error -> if (!isFinishing) status.text = error ?: "Sent to the job." }
        return true
    }

    /** A step that costs money, read back aloud; only then may a spoken yes approve it. */
    private fun readPrice(job: ServerJobs.Job, priced: ServerJobs.Input) {
        val voice = mouth ?: Mouth(this).also { mouth = it }
        val e = ears ?: Ears(this).also { ears = it }
        PriceVoice.ask(this, job, priced, voice, e) { line -> if (!isFinishing) status.text = line }
    }

    private fun waitingForScreen() = invocation == ScreenContexts.invocation && screenOn() && ScreenContexts.pending
    private fun agentRunning() = agent?.let { it.running && !it.stopping } == true
    private fun busy() = capture.waiting || brain != null || agentRunning()

    private fun updateSend() {
        val steering = agentRunning() && input.text.isNotBlank()
        val stopping = busy() && !steering && !listening
        val hasScreen = question.isEmpty() && !context().empty
        val filled = stopping || listening || input.text.isNotBlank() || hasScreen
        send.setImageResource(if (stopping || listening) R.drawable.ic_stop else R.drawable.ic_arrow_up)
        send.imageTintList = ColorStateList.valueOf(ink(if (filled) R.color.ask_on_ink else R.color.ask_ink_3))
        sendFill.setColor(ink(if (filled) R.color.ask_ink else R.color.ask_fill))
        val pad = if (stopping || listening) 10 else 14
        send.padDp(pad, pad, pad, pad)
        send.contentDescription = when {
            listening -> "Finish speaking"
            stopping -> "Stop"
            steering -> "Tell the agent"
            input.text.isBlank() && hasScreen -> if (selection != null) "Explain selection" else "Explain screen"
            input.text.isBlank() -> "Type a question"
            else -> "Ask"
        }
        close.contentDescription = if (card.visibility == View.VISIBLE || capture.waiting) "Clear the conversation" else "Dismiss assistant"
        identity.text = when {
            listening -> "Listening…"
            capture.waiting -> "Reading…"
            audioOn && mouth?.speaking() == true -> "Speaking…"
            busy() -> "Working…"
            else -> "Ægentica"
        }
        input.hint = hint()
    }

    private fun showSuggestions() {
        val visible = card.visibility != View.VISIBLE && !capture.waiting && input.text.isBlank() && !listening
        suggestions.visibility = if (visible) View.VISIBLE else View.GONE
        if (!visible) return
        chips.removeAllViews()
        fun add(view: View) = chips.addView(view, LinearLayout.LayoutParams(-2, dp(48)).apply { marginEnd = dp(6) })
        val picked = selection
        if (!context().empty) {
            val choices = if (picked == null) SCREEN_SUGGESTIONS else SELECTION_SUGGESTIONS
            choices.forEach { (title, prompt) ->
                add(chipView(title, "assistant-suggestion", when (title) {
                    "Summarize" -> R.drawable.ic_nav_notes
                    "Draft a reply", "Improve" -> R.drawable.ic_compose
                    else -> R.drawable.ic_sparkle
                }) { ask(prompt, false, shown = title) })
            }
            if (picked != null) add(chipView("Listen", "assistant-listen", R.drawable.ic_volume) { ReadingService.start(this, picked); finish() })
            add(chipView("Chat about this", "assistant-chat", R.drawable.ic_arrow_up_right) { chatAbout() }.apply {
                contentDescription = "Open a draft on aegentica.se with the " + if (picked != null) "selection" else "screen"
            })
        } else if (!waitingForScreen()) {
            add(chipView("Phone tools", "assistant-tools", R.drawable.ic_tune) { phoneTools() })
            add(chipView("New note", "assistant-note", R.drawable.ic_compose) {
                open(WorkspaceActivity.intent(this).putExtra("capture", true))
            })
            add(chipView("Transcribe", "assistant-transcribe", R.drawable.ic_waves) { open(TranscribeActivity.intent(this)) })
        }
        if (PhoneAgent.enabled(this) && PhoneAgent.key(this) == null) {
            add(chipView("Sign in to OpenRouter", "assistant-sign-in", R.drawable.ic_arrow_up_right) {
                OpenRouterSignIn.start(this); finish()
            })
        }
    }

    private fun phoneTools() {
        main.removeCallbacks(automaticMic)
        cancelListening(); silence()
        NativeActions.show(this, input.text.toString())
    }

    private fun previewContext() {
        val screen = context()
        if (screen.empty) return
        cancelListening()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; padDp(20, 8, 20, 8)
            screen.screenshot?.let { image ->
                addView(ImageView(context).apply { setImageBitmap(image); adjustViewBounds = true; maxHeight = dp(320) })
            }
            if (screen.text.isNotBlank()) addView(label(screen.text, 15f).apply { setTextIsSelectable(true); padDp(0, 8, 0, 0) })
        }
        AlertDialog.Builder(this).setTitle(if (selection != null) "Selected text" else "Shared screen")
            .setView(ScrollView(this).apply { addView(content) }).setPositiveButton("Done", null).showProtected(this)
    }

    /** The cross ends the current question and returns to the suggestions. */
    private fun clearThread() {
        stop()
        agent?.let { Backend.saveConversation(applicationContext, it) }
        jobs.show(null); endTelling(); SheetBrowser.closeAll()
        // A new conversation next time: the agent forgets this one.
        agent?.listener = null; agent = null; agentScreenSent = false; agentMode = false
        completed.clear(); history.removeAllViews(); successful = false
        question = ""; reply = ""; answer.text = ""; asked.text = ""; status.text = ""
        feedback.visibility = View.GONE; recovery.removeAllViews(); actions.removeAllViews(); follows.removeAllViews()
        renderedSteps = emptyList()
        steps.removeAllViews(); steps.visibility = View.GONE; approvalCard.visibility = View.GONE; scroll.reset()
        card.visibility = View.GONE; showContext()
    }

    private fun chipTapped() {
        if (selection != null) { previewContext(); return }
        if (sharedScreen().empty) { if (settled) { cancelListening(); setup(this) }; return }
        val on = !screenOn()
        // The agent replays prior messages on every request. Leaving out the screen must also
        // leave out the screenshot in the first message and any answers derived from it.
        if (!on && (question.isNotBlank() || capture.waiting)) clearThread()
        prefs().edit().putBoolean("assistant_screen", on).apply()
        showContext()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        stop()
        agent?.let { Backend.saveConversation(applicationContext, it) }
        if (intent.action == Intent.ACTION_PROCESS_TEXT || intent.getBooleanExtra(DIRECT, false)) ScreenContexts.clear(invocation)
        setIntent(intent)
        start(intent)
    }

    /** Rotation keeps words in memory. Screen data and drafts never go in the saved-state bundle. */
    private data class Retained(
        val owner: Int, val draft: String, val cursor: Int, val question: String, val shown: String,
        val answer: String, val successful: Boolean, val history: List<Turn>, val agent: AgentSession?,
        val screenSent: Boolean, val handback: ((String) -> Unit)?, val editable: Boolean, val local: Boolean,
    )

    override fun onRetainNonConfigurationInstance(): Any = Retained(
        invocation, input.text.toString(), input.selectionStart, question, asked.text.toString(), reply,
        successful, completed.toList(), agent, agentScreenSent, handback, editable, localOnly,
    )

    private fun start(intent: Intent?, restored: Retained? = null, recreated: Boolean = false) {
        main.removeCallbacks(noScreen); main.removeCallbacks(automaticMic)
        pendingMic = false
        localOnly = restored?.local == true
        completed.clear(); history.removeAllViews(); recovery.removeAllViews()
        feedback.visibility = View.GONE; successful = false
        selection = intent?.takeIf { it.action == Intent.ACTION_PROCESS_TEXT }
            ?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.takeIf { it.isNotBlank() }?.take(ScreenContexts.MAX_TEXT)
        editable = selection != null && intent?.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false) == false
        source = intent?.getStringExtra(SOURCE_APP)?.takeIf { it.isNotBlank() } ?: callingPackage ?: referrer?.host.orEmpty()
        handback = intent?.getStringExtra(HANDBACK)?.let { takeHandback(it) }
        // A selection is not a screen invocation: closing must not clear a shared screen.
        val internal = intent?.component?.className == AssistantActivity::class.java.name
        val direct = !internal || intent?.getBooleanExtra(DIRECT, false) == true
        invocation = restored?.owner ?: if (selection != null || direct || intent?.action == Intent.ACTION_PROCESS_TEXT) -1 else ScreenContexts.invocation
        settled = invocation < 0
        if (!settled) main.postDelayed(noScreen, 1800)
        question = ""; reply = ""; answer.text = ""; asked.text = ""; status.text = ""; actions.removeAllViews(); follows.removeAllViews(); input.setText("")
        agent?.listener = null; agent = null; agentScreenSent = false; agentMode = false
        renderedSteps = emptyList()
        steps.removeAllViews(); steps.visibility = View.GONE; approvalCard.visibility = View.GONE; scroll.reset()
        card.visibility = View.GONE
        endTelling()
        val job = intent?.takeIf { internal }?.getStringExtra(JOB)?.let { ServerJobs.jobs[it] }
        jobs.show(job)
        showContext()
        if (restored != null) {
            handback = restored.handback; editable = restored.editable
            agent = restored.agent; agentScreenSent = restored.screenSent; agentMode = agent != null
            agentSettled = true
            agent?.listener = { if (foreground && agent === it) renderAgent(it) }
            completed.addAll(restored.history)
            question = restored.question; asked.text = restored.shown
            reply = restored.answer; successful = restored.successful
            input.setText(restored.draft); input.setSelection(restored.cursor.coerceIn(0, input.length()))
            if (question.isNotBlank()) {
                card.visibility = View.VISIBLE; renderHistory()
                answer.text = Markdown.render(reply, dp(18))
                if (successful) { status.text = modelLabel(); showActions() }
                else recover("Paused. Review your question before sending again.")
            } else if (job != null) card.visibility = View.VISIBLE
            showContext()
            return
        }
        if (job != null) { card.visibility = View.VISIBLE; if (PhoneAgent.current == null) { asked.text = job.title.ifBlank { "A job on aegentica.se" }; showSuggestions(); return } }
        // Opened from the rabbit's "Open the answer": the same conversation, in the sheet.
        if (internal && (intent?.getBooleanExtra(RESUME, false) == true || job != null)) PhoneAgent.current?.let { session ->
            agent = session; agentMode = true; agentScreenSent = true; agentSettled = false
            // Continued from the keyboard: the answer can go back into the field it came from.
            if (handback != null) editable = true
            session.listener = { if (foreground && !isFinishing && agent === it) renderAgent(it) }
            question = session.view().question; asked.text = question
            card.visibility = View.VISIBLE; showSuggestions(); renderAgent(session)
            return
        }
        // A request the owner already made (the keyboard's genie, a door with words): the genie starts on it at once.
        if (recreated || !internal) return
        intent?.getStringExtra(BAR_DRAFT)?.let { token ->
            val draft = barDraft?.takeIf { it.first == token }?.second.orEmpty()
            barDraft = null
            input.setText(draft); input.setSelection(input.length())
            return
        }
        // Only the private activity entry can carry an instruction. The public selection alias
        // provides data, never a request to execute.
        intent?.getStringExtra(Genie.EXTRA_REQUEST)?.trim()?.takeIf { it.isNotEmpty() }?.let { request ->
            intent.removeExtra(Genie.EXTRA_REQUEST)
            val token = this.request
            main.post { if (foreground && !isFinishing && token == this.request && question.isEmpty()) { input.setText(request); ask(request, false) } }
            return
        }
        // Voice first: a fresh assistant invocation starts listening when the microphone is already allowed.
        if (invocation >= 0 && prefs().getBoolean("assistant_listen", true) &&
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            main.postDelayed(automaticMic, 300)
    }

    /** Who answers, in the status line. A Nano answer while the agent is set up says it is the offline stand-in. */
    private fun modelLabel(): String = when {
        localOnly -> "Gemini Nano · on this phone"
        agentMode -> PhoneAgent.label(this)
        PhoneAgent.ready(this) -> "Offline · Gemini Nano on this phone"
        ConnectedAI.forVoice(this) -> ConnectedAI.label(this)
        else -> "Gemini Nano · on this phone"
    }

    private fun appName(pkg: String): String = if (pkg.isBlank()) "" else runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrElse { pkg.substringAfterLast('.').replaceFirstChar(Char::uppercase) }

    /** The chip says what the next question will include. */
    private fun showContext() {
        val c = sharedScreen()
        val photo = c.screenshot.takeIf { screenOn() && selection == null }
        thumbnail.setImageBitmap(photo)
        thumbnail.visibility = if (photo == null) View.GONE else View.VISIBLE
        chip.padDp(if (photo == null) 12 else 6, 0, 12, 0)
        showModel()
        if (selection != null) {
            seen.text = "Selection"
            chip.contentDescription = "Including the text you selected" + appName(source).let { if (it.isBlank()) "" else " in $it" }
            chip.alpha = 1f
            updateSend(); showSuggestions()
            return
        }
        val on = screenOn()
        val app = appName(c.app).ifBlank { "Screen" }
        if (c.arrived && !ScreenContexts.pending) settled = true
        seen.text = when {
            !c.empty && on -> app
            !c.empty -> "Screen off"
            !settled -> "Reading…"
            else -> "No screen"
        }
        chip.contentDescription = when {
            !c.empty && on -> "Including $app: " + listOfNotNull("screenshot".takeIf { c.screenshot != null }, "screen text".takeIf { c.text.isNotBlank() }).joinToString(" and ") + ". Hold to preview. Tap to start fresh without this screen."
            !c.empty -> "The screen is left out. Tap to include it."
            !settled -> "Reading the screen"
            intent?.getBooleanExtra(DIRECT, false) == true -> "No screen shared. Tap to set up the assistant gesture."
            else -> "Android shared nothing from this screen. Tap for assistant settings."
        }
        chip.alpha = if (!c.empty && !on) 0.55f else 1f
        updateSend(); showSuggestions()
    }

    /**
     * A question goes to the phone agent when it is set up and online; words sent while it works
     * steer it. Otherwise Nano (or the connected model after its opt-in) answers, labelled.
     */
    private fun ask(raw: String, aloud: Boolean, shown: String? = null, afterCapture: Boolean = false) {
        if (isFinishing || !foreground) return
        main.removeCallbacks(automaticMic)
        cancelListening()
        if (telling != null && sendToJob(raw)) return
        voiceFirst = aloud
        if (agentRunning()) { steer(raw, aloud); return }
        if (raw.isBlank() && question.isNotEmpty()) { focusEditor(); return }
        if (!afterCapture && waitingForScreen() && !agentScreenSent) {
            hideKeyboard()
            capture.await(invocation) { ask(raw, aloud, shown, afterCapture = true) }
            updateSend(); showSuggestions()
            return
        }
        val screen = context()
        val words = raw.trim().ifEmpty {
            when {
                screen.empty -> {
                    inform("No screen was shared. Type a question or tap the screen control for setup.")
                    focusEditor(); updateSend(); showSuggestions()
                    return
                }
                selection != null -> "Explain this."
                else -> "Explain what is on this screen."
            }
        }
        stop()
        if (successful) {
            completed.add(Turn(question, reply))
            if (completed.size > 6) completed.removeAt(0)
            renderHistory()
        }
        successful = false
        question = words; reply = ""; asked.text = shown ?: question
        answer.text = ""; actions.removeAllViews(); follows.removeAllViews(); recovery.removeAllViews()
        renderedSteps = emptyList()
        steps.removeAllViews(); steps.visibility = View.GONE; approvalCard.visibility = View.GONE
        feedback.visibility = View.GONE; card.visibility = View.VISIBLE
        scroll.reset(); scroll.reveal(asked)
        input.setText(""); hideKeyboard()
        showModel()
        if (!localOnly && PhoneAgent.ready(this) && PhoneAgent.online(this)) askAgent(screen, aloud)
        else askBrain(aloud)
        showSuggestions(); updateSend()
    }

    private fun renderHistory() {
        history.removeAllViews()
        completed.forEach { turn ->
            history.addView(questionView().apply { text = turn.you }, questionParams())
            history.addView(answerView().apply { text = Markdown.render(turn.reply, dp(18)) })
        }
        scroll.reveal(asked)
    }

    private fun askBrain(aloud: Boolean) {
        agentMode = false
        val screen = context()
        val chosen = if (localOnly || PhoneAgent.ready(this)) Brains.get() else ConnectedAI.assistantBrain(this)
        brain = chosen
        val connected = chosen === ConnectedAI.brain
        val text = screen.text.take(if (connected) ScreenContexts.MAX_TEXT else ScreenContexts.NANO_TEXT)
        val image = screen.screenshot?.takeIf { chosen.seesImages(this) }
        val token = ++request
        val prompt = Prompts.conversation(completed, question)
        updateSend()
        status.text = (if (screen.empty) "Thinking" else if (selection != null) "Reading the selection" else "Reading the screen") + " · " + modelLabel() + if (image != null) " · sees the screenshot" else ""
        val voice = if (aloud) speak() else null
        val partial = { p: String ->
            if (token == request && foreground && !isFinishing) {
                reply = Prompts.reply(p); stream.offer(reply); status.text = modelLabel()
                voice?.follow(Markdown.strip(reply, streaming = true))
            }
        }
        val done = { r: BrainResult ->
            if (token == request && foreground && !isFinishing) {
                request++
                brain = null; stream.cancel()
                val result = Prompts.reply(r.text)
                if (r.ok && result.isNotBlank() && !Prompts.isEcho(result, Task.ASSIST)) {
                    reply = result; answer.text = Markdown.render(reply, dp(18))
                    status.text = r.note ?: modelLabel()
                    voice?.finish(Markdown.strip(reply))
                    complete()
                } else recover(r.note ?: "No usable answer. Check your question and try again.")
            }
        }
        try {
            if (image != null) chosen.look(this, Task.ASSIST, text, prompt, image, partial, done)
            else chosen.run(this, Task.ASSIST, text, prompt, partial, done)
        } catch (_: Exception) {
            done(BrainResult.failure("Couldn’t start the model. Check its setup and try again."))
        }
    }

    private fun complete() {
        successful = true
        showActions(); updateSend()
    }

    /** Incomplete output stays readable but never becomes an answer to copy, replace or replay. */
    private fun recover(message: String, allowRetry: Boolean = true) {
        successful = false
        silence()
        stream.cancel()
        status.text = message
        actions.removeAllViews(); follows.removeAllViews(); recovery.removeAllViews()
        if (input.text.isBlank()) {
            input.setText(question); input.setSelection(input.length())
        }
        fun option(title: String, tag: String, run: () -> Unit) {
            recovery.addView(chipView(title, tag, run = run), LinearLayout.LayoutParams(-2, dp(48)).apply { marginEnd = dp(6) })
        }
        if (allowRetry) option("Try again", "assistant-retry") {
            ask(input.text.toString().ifBlank { question }, false)
        }
        if (agentMode || !localOnly && ConnectedAI.forVoice(this)) option("Use Nano", "assistant-local") {
            localOnly = true; showModel()
            ask(input.text.toString().ifBlank { question }, false)
        } else if (PhoneAgent.enabled(this) && PhoneAgent.key(this) == null) {
            option("Sign in to OpenRouter", "assistant-sign-in") { OpenRouterSignIn.start(this); finish() }
        }
        option("Edit", "assistant-edit") { focusEditor() }
        scroll.reveal(status)
        updateSend()
    }

    private fun interruptAnswer() {
        val waiting = capture.waiting
        val retry = agent?.view()?.steps.isNullOrEmpty()
        stop()
        if (waiting) { inform("Stopped before sending."); showSuggestions(); return }
        recover("Stopped.", allowRetry = retry)
    }

    private fun inform(message: String) {
        feedback.text = message
        feedback.visibility = View.VISIBLE
    }

    private fun focusEditor() {
        main.removeCallbacks(automaticMic)
        cancelListening()
        input.requestFocus(); input.setSelection(input.length())
        getSystemService(InputMethodManager::class.java)?.showSoftInput(input, 0)
    }

    private fun showActions() {
        actions.removeAllViews(); follows.removeAllViews()
        fun add(icon: Int, description: String, tagName: String, run: () -> Unit) = actions.addView(icon(icon, description, tagName) { run() }.apply { padDp(14, 14, 14, 14) }, LinearLayout.LayoutParams(dp(48), dp(48)))
        add(R.drawable.ic_copy, "Copy", "assistant-copy") {
            NativePrivacy.copy(this, "Ægentica", Markdown.strip(reply))
            toast("Copied. Paste it where you need it.")
        }
        add(R.drawable.ic_bookmark, "Save to notes", "assistant-save") {
            val app = appName(context().app)
            WorkspaceStore(this).use { it.save(Record(title = ("Assistant · " + question).take(120), body = Markdown.strip(reply),
                source = "Assistant · ${modelLabel()}" + if (app.isNotBlank()) " · about $app" else "")) }
            toast("Saved to Notes.")
        }
        add(R.drawable.ic_share_line, "Share", "assistant-share") { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Markdown.strip(reply)), "Share answer")) }
        add(R.drawable.ic_volume, "Read aloud", "assistant-read") { cancelListening(); speak().finish(Markdown.strip(reply)) }
        if (!context().empty) add(R.drawable.ic_compose, "Chat about this on aegentica.se", "assistant-continue") { chatAbout() }
        if (Live.available() && ConnectedAI.geminiConfigured(this)) add(R.drawable.ic_waves, "Talk live about this screen", "assistant-live") {
            Live.pendingScreen = context().takeIf { !it.empty }
            startActivity(LiveActivity.intent(this, start = true)); finish()
        }
        if (editable) follows.addView(chipView(if (selection != null) "Replace selection" else "Put it in the field", "assistant-replace", R.drawable.ic_arrow_up_right) {
            handBack(Markdown.strip(reply))
        }, LinearLayout.LayoutParams(-2, dp(44)).apply { marginEnd = dp(6) })
        AssistantActions.detect(reply).forEach { (title, intent) ->
            follows.addView(chipView(title, "assistant-follow", R.drawable.ic_arrow_up_right) { open(intent) }, LinearLayout.LayoutParams(-2, dp(44)).apply { marginEnd = dp(6) })
        }
    }

    private fun open(intent: Intent) {
        try { startActivity(intent) } catch (_: Exception) { toast("No app on this phone can open that.") }
    }

    /**
     * A new chat on aegentica.se with this screen (its text and a smaller copy of the screenshot)
     * or the selection in the message box. Nothing is sent there until the owner sends it.
     */
    private fun chatAbout() {
        val screen = context()
        if (screen.empty) return
        val app = appName(screen.app).ifBlank { null }
        val picked = selection != null
        val what = ShellActivity.Handed(
            kind = if (picked) "selection" else "screen",
            text = screen.text,
            title = (if (picked) "Selected text" else "My screen") + (app?.let { " in $it" } ?: ""),
            app = app,
            screenshot = if (picked) null else screen.screenshot?.let { ScreenContexts.dataUrl(it) })
        startActivity(ShellActivity.handOver(AegenticaActivity.intent(this), what))
        finish()
    }

    private fun listen() {
        main.removeCallbacks(automaticMic)
        if (!foreground || isFinishing || listening || capture.waiting) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST)
            return
        }
        val e = ears ?: Ears(this).also { ears = it }
        if (!e.available()) {
            inform("Offline speech isn’t ready. Type here or set up voice from +.")
            focusEditor()
            return
        }
        if (brain != null) interruptAnswer()
        silence()
        feedback.visibility = View.GONE
        dictationBase = input.text.toString().trimEnd()
        listening = true; showMic()
        hideKeyboard()
        e.listen(
            onLevel = { mic.speechLevel(it) },
            onPartial = { if (listening) transcript(it) },
            onFinal = { heard ->
                if (listening && foreground) {
                    transcript(heard)
                    listening = false; showMic()
                    // Dictation in an existing draft is an edit. Only standalone speech auto-sends.
                    if (dictationBase.isEmpty()) ask(heard, true)
                }
            },
            onStop = { problem ->
                if (listening) {
                    listening = false; showMic()
                    if (problem != null) inform(problem.message)
                }
            },
        )
    }

    private fun transcript(words: String) {
        dictating = true
        input.setText(if (dictationBase.isBlank()) words else "$dictationBase $words")
        input.setSelection(input.length())
        dictating = false
    }

    private fun showMic() {
        mic.contentDescription = if (listening) "Finish speaking" else "Speak a question. Hold to talk or tap to start."
        mic.setImageResource(if (listening) R.drawable.ic_waves else R.drawable.ic_mic_line)
        mic.imageTintList = ColorStateList.valueOf(ink(if (listening) R.color.listening else R.color.ask_ink))
        if (!listening) mic.speechLevel(0f)
        showSuggestions(); updateSend()
    }

    private fun finishListening() {
        if (!listening) return
        runCatching { ears?.stop() }.onFailure { cancelListening() }
    }

    private fun cancelListening() {
        main.removeCallbacks(automaticMic)
        if (!listening) return
        ears?.cancel(); listening = false; showMic()
    }

    private fun speak(): Mouth {
        val voice = mouth ?: Mouth(this).also { mouth = it }
        voice.onIdle = { showPlayback(false) }
        voice.onProblem = { if (foreground && audioOn) { inform(it); showPlayback(false) } }
        showPlayback(true)
        voice.begin(Ears(this).locale())
        return voice
    }

    private fun silence() {
        speaking = false
        mouth?.hush()
        showPlayback(false)
    }

    private fun showPlayback(active: Boolean) {
        audioOn = active
        quiet.visibility = if (active) View.VISIBLE else View.GONE
        updateSend()
    }

    private fun showModel() {
        val ready = PhoneAgent.ready(this)
        val agentOn = !localOnly && ready && PhoneAgent.online(this)
        val id = PhoneAgent.model(this)
        model.setImageResource(if (agentOn) Makers.logo(id) ?: R.drawable.ic_surface else R.drawable.ic_surface)
        route.text = when {
            agentOn -> id.substringAfter('/').replace('-', ' ').replaceFirstChar(Char::uppercase)
            !localOnly && !ready && ConnectedAI.forVoice(this) -> ConnectedAI.label(this)
            else -> "Nano · On device"
        }
        model.contentDescription = when {
            agentOn -> "Model: ${id.substringAfter('/')} through OpenRouter. Tap to choose another."
            localOnly -> "Gemini Nano on this phone. Tap to switch back."
            ready -> "Offline. Gemini Nano on this phone."
            ConnectedAI.forVoice(this) -> ConnectedAI.label(this)
            PhoneAgent.enabled(this) -> "Gemini Nano on this phone. Tap to sign in to OpenRouter for the full agent."
            else -> "Gemini Nano on this phone."
        }
    }

    private fun modelTapped() {
        cancelListening()
        if (localOnly) { localOnly = false; showModel(); return }
        if (!PhoneAgent.enabled(this)) { toast("The agent is off in Settings, so Gemini Nano answers on this phone."); return }
        if (PhoneAgent.key(this) == null) { OpenRouterSignIn.start(this); finish(); return }
        toast("Loading OpenRouter's models…")
        Thread {
            val result = runCatching { ConnectedAI.fetchModels() }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                result.onSuccess { list ->
                    // The agent sees screenshots and calls tools, so only models that do both are offered.
                    ConnectedAI.chooseModel(this, list.filter { it.vision && it.tools }) { m -> PhoneAgent.choose(this, m); showModel(); toast("The agent now uses ${m.name}.") }
                }.onFailure { toast(it.message ?: "Could not load the model list.") }
            }
        }.start()
    }

    /** The + menu: the screen, the conversation on aegentica.se, voice and the agent's settings. */
    private fun morePanel() {
        cancelListening()
        val menu = android.widget.PopupMenu(this, plus)
        val screen = context()
        menu.menu.add(0, 8, 0, "Phone tools")
        if (!screen.empty) menu.menu.add(0, 9, 0, "Preview what’s shared")
        if (selection == null && !sharedScreen().empty) menu.menu.add(0, 1, 0, "Include the screen").apply { isCheckable = true; isChecked = screenOn() }
        if (!screen.empty) menu.menu.add(0, 2, 0, "Chat about this on aegentica.se")
        if (Live.available() && ConnectedAI.geminiConfigured(this)) menu.menu.add(0, 3, 0, "Talk live about this screen")
        if (PhoneAgent.enabled(this)) menu.menu.add(0, 4, 0, if (PhoneAgent.key(this) == null) "Sign in to OpenRouter" else "Choose the agent's model")
        menu.menu.add(0, 6, 0, if (Hands.connected) "Ægentica hands · on" else "Let it use your phone (Ægentica hands)")
        menu.menu.add(0, 7, 0, if (Backend.token(this) != null) "Ægentica on aegentica.se · connected" else "Connect to Ægentica (memory, Inbox, server jobs)")
        if (PhoneAgent.ready(this) || ConnectedAI.forVoice(this)) menu.menu.add(0, 10, 0, "Use Nano on this phone").apply {
            isCheckable = true; isChecked = localOnly
        }
        menu.menu.add(0, 11, 0, "Set up voice")
        menu.menu.add(0, 12, 0, "Phone agent settings")
        menu.menu.add(0, 5, 0, "Assistant settings")
        menu.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> chipTapped()
                2 -> chatAbout()
                3 -> { Live.pendingScreen = context().takeIf { !it.empty }; startActivity(LiveActivity.intent(this, start = true)); finish() }
                4 -> modelTapped()
                5 -> setup(this)
                6 -> HandsSetup.show(this)
                7 -> BackendSetup.show(this)
                8 -> phoneTools()
                9 -> previewContext()
                10 -> { localOnly = !localOnly; showModel() }
                11 -> open(Intent(this, VoiceActivity::class.java).putExtra("setup", true))
                12 -> PhoneAgent.settings(this) { showContext() }
            }
            true
        }
        menu.show()
    }

    /** For TalkBack and keyboards: the microphone button starts listening, or sends what it heard. */
    private fun toggleListen() { if (listening) finishListening() else listen() }

    private fun hideKeyboard() {
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(input.windowToken, 0)
    }

    // ---------------------------------------------------------------- the phone agent

    private fun askAgent(screen: ScreenContext, aloud: Boolean) {
        val session = agent?.takeUnless { it.stopping } ?: PhoneAgent.session(this, fresh = true).also {
            agent = it; agentScreenSent = false
        }
        session.listener = { if (foreground && !isFinishing && agent === it) renderAgent(it) }
        agentMode = true; agentSettled = false
        val first = !agentScreenSent && !screen.empty
        if (aloud) speak()
        speaking = aloud
        PhoneAgent.ask(this, session, question, screen = screen, appName = appName(screen.app), selection = selection != null,
            aloud = aloud, firstOfInvocation = !agentScreenSent)
        if (first) agentScreenSent = true
        status.text = (if (screen.empty) "Thinking" else if (selection != null) "Reading the selection" else "Reading the screen") + " · " + PhoneAgent.label(this) +
            if (first && screen.screenshot != null && PhoneAgent.vision(this)) " · sees the screenshot" else ""
        updateSend()
    }

    /** Words sent while the agent works: its newest instruction. */
    private fun steer(raw: String, aloud: Boolean) {
        val text = raw.trim()
        if (text.isEmpty()) return
        input.setText(""); hideKeyboard()
        agentSettled = false
        if (aloud) { speaking = true; speak() }
        agent?.send(AgentTurn.User(text, aloud = aloud))
        status.text = "Got it. Changing course…"
    }

    /** Whether the current agent answer is read aloud (the question was spoken). */
    private var speaking = false
    private var shownApproval: String? = null

    private fun renderAgent(session: AgentSession) {
        val view = session.view()
        updateSend()
        if (view.steps != renderedSteps) {
            renderedSteps = view.steps
            renderSteps(view.steps)
        }
        if (view.answer.isNotBlank()) {
            val next = Prompts.reply(view.answer)
            if (next != reply) {
                reply = next
                stream.offer(reply)
                if (speaking) mouth?.follow(Markdown.strip(reply, streaming = true))
            }
        }
        renderApproval(view.approval)
        val running = view.steps.lastOrNull { it.status == "running" }
        val cost = view.cost?.let { if (it < 0.01) " · under 1 öre" else String.format(java.util.Locale.ROOT, " · $%.3f", it) }.orEmpty()
        status.text = when {
            view.approval != null -> "Waiting for you · " + view.approval.label
            view.busy && running != null -> running.label + "…"
            view.busy -> "Thinking · " + PhoneAgent.label(this)
            view.error != null -> view.error
            view.stopped -> "Stopped."
            else -> PhoneAgent.label(this) + cost
        }
        if (!view.busy && !agentSettled) settleAgent(view)
    }

    /** The run ended: read the answer, show the follow-ups, or let Nano answer when OpenRouter was unreachable. */
    private fun settleAgent(view: AgentView) {
        agentSettled = true
        stream.cancel()
        if (view.offline && !view.stopped && view.answer.isBlank() && view.steps.isEmpty()) {
            // No connection: Gemini Nano answers on the phone, and says so.
            agent?.listener = null; agent = null; agentScreenSent = false
            showModel(); askBrain(speaking)
            return
        }
        if (view.stopped || view.error != null || reply.isBlank()) {
            val message = if (view.stopped) "Stopped." else view.error ?: "The agent returned no answer."
            recover(if (view.steps.isEmpty()) message else "$message Check the steps above before asking again.", allowRetry = view.steps.isEmpty())
            return
        }
        if (speaking) mouth?.finish(Markdown.strip(reply))
        speaking = false
        answer.text = Markdown.render(reply, dp(18))
        complete()
    }

    private fun renderSteps(list: List<AgentStep>) {
        steps.removeAllViews()
        steps.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
        val shown = list.takeLast(4)
        if (list.size > shown.size) steps.addView(label("${list.size - shown.size} earlier steps", 12f).apply { setTextColor(ink(R.color.ask_ink_4)) })
        shown.forEach { step ->
            val mark = when (step.status) { "done" -> "✓"; "error" -> "!"; "denied" -> "✕"; "awaiting-approval" -> "?"; else -> "•" }
            steps.addView(label("$mark  ${step.label}", 13f).apply {
                tag = "assistant-step"; maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(ink(if (step.status == "running" || step.status == "awaiting-approval") R.color.ask_ink_2 else R.color.ask_ink_3))
                padDp(0, 2, 0, 2)
            })
        }
    }

    /** An Allow prompt, when the sheet is in front. Steps that always ask say why and are never remembered. */
    private fun renderApproval(approval: Approval?) {
        if (approval == null) { approvalCard.visibility = View.GONE; approvalCard.removeAllViews(); return }
        if (approvalCard.visibility == View.VISIBLE && shownApproval == approval.call.id) return
        approvalCard.removeAllViews(); shownApproval = approval.call.id
        approvalCard.visibility = View.VISIBLE
        scroll.reveal(approvalCard)
        approvalCard.addView(label(approval.label, 15f).apply { medium(); setTextColor(ink(R.color.ask_ink)) })
        val detail = listOfNotNull(approval.reason, approval.appName.takeIf { it.isNotBlank() }?.let { "In $it" }).joinToString(" · ")
        if (detail.isNotBlank()) approvalCard.addView(label(detail, 13f).apply { setTextColor(ink(R.color.ask_ink_3)); padDp(0, 2, 0, 6) })
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        fun button(title: String, tagName: String, decision: Decision) = row.addView(chipView(title, tagName) {
            approvalCard.visibility = View.GONE; agent?.decide(approval.call.id, decision)
        }, LinearLayout.LayoutParams(-2, dp(44)).apply { marginEnd = dp(6) })
        button(if (approval.risk == Risk.ALWAYS) "Allow once" else "Allow", "assistant-allow", Decision(true))
        if (approval.rememberable) button("Always in ${approval.appName}", "assistant-always", Decision(true, always = true))
        button("Don't", "assistant-deny", Decision(false))
        approvalCard.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) })
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code != REQUEST) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            if (foreground) listen() else pendingMic = true
        } else inform("Microphone access is off. You can still type a question.")
    }

    /** Invalidate callbacks before cancellation, including callbacks already queued on the main thread. */
    private fun stop() {
        request++
        capture.cancel(); stream.cancel()
        cancelListening(); ears?.cancel()
        brain?.cancel(); brain = null
        agent?.listener = null
        agent?.stop()
        silence()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    override fun onResume() {
        super.onResume()
        foreground = true
        NativePrivacy.apply(this, window)
        if (pendingMic) { pendingMic = false; listen() }
    }

    override fun onPause() {
        foreground = false
        if (!handedOver) {
            val interrupted = busy()
            stop()
            if (interrupted && !successful && question.isNotEmpty()) {
                recover("Stopped when you left. Ask again to continue.", allowRetry = agent?.view()?.steps.isNullOrEmpty())
            }
        } else { cancelListening(); silence() }
        super.onPause()
    }
    /** Like the system assistant overlay, the panel closes once the owner leaves it. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) finish()
    }
    override fun onDestroy() {
        if (!handedOver) stop()
        // The conversation goes to Ægentica's chat history once it is over (when the phone is connected).
        if (!handedOver && !isChangingConfigurations) agent?.let { Backend.saveConversation(applicationContext, it) }
        ServerJobs.removeObserver(jobWatcher); jobs.detach()
        SheetBrowser.detach(browserFrame); if (SheetBrowser.listener === browserWatcher) SheetBrowser.listener = null
        PriceVoice.cancel(ears)
        unlisten?.invoke(); unlisten = null
        agent?.listener = null
        if (Hands.onActive === stepAside) Hands.onActive = null
        main.removeCallbacksAndMessages(null)
        mouth?.close(); mouth = null
        if (!isChangingConfigurations) ScreenContexts.clear(invocation)
        super.onDestroy()
    }

    /**
     * A scroll area that grows with the answer up to half the screen (460dp at most), and never
     * past the room the keyboard and the system bars leave, so the bar stays in view. While an
     * answer streams it never gets shorter (a re-rendered paragraph can measure a little less),
     * until the next question; only less room (the keyboard opening) makes it smaller.
     */
    class CappedScroll(context: Context) : ScrollView(context) {
        private var tallest = 0
        /** Room left on screen for the answer, in pixels; null measures the window. */
        internal var roomForTest: Int? = null
        /** Pixels the browser above the answer takes. */
        var taken = 0

        private var target: View? = null
        fun reset() { tallest = 0; target = null; scrollTo(0, 0); requestLayout() }
        fun reveal(view: View) { target = view; requestLayout() }

        override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) target = null
            return super.onInterceptTouchEvent(event)
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            super.onLayout(changed, l, t, r, b)
            // Stay with the new turn while it grows into view. Once its start is visible at
            // the top, or the reader touches the thread, streaming must not move it again.
            target?.let {
                scrollTo(0, it.top)
                if (scrollY >= it.top) target = null
            }
        }

        /** Height the system bars, the cutout and the keyboard leave, minus the sheet's bar and margins. */
        private fun room(): Int {
            roomForTest?.let { return it }
            val density = resources.displayMetrics.density
            val screen = resources.displayMetrics.heightPixels
            val taken = if (android.os.Build.VERSION.SDK_INT >= 30) runCatching {
                val wm = context.getSystemService(android.view.WindowManager::class.java)
                val insets = wm.currentWindowMetrics.windowInsets.getInsets(SHEET_INSETS)
                insets.top + insets.bottom
            }.getOrDefault(0) else 0
            // Header, one-line editor and margins. The parent's measure spec accounts for wrapping.
            return screen - taken - this.taken - (144 * density).toInt()
        }

        override fun onMeasure(widthSpec: Int, heightSpec: Int) {
            val density = resources.displayMetrics.density
            val available = if (MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED) Int.MAX_VALUE else MeasureSpec.getSize(heightSpec)
            val cap = minOf(available, (resources.displayMetrics.heightPixels * 0.5f).toInt(), (460 * density).toInt(), room().coerceAtLeast((64 * density).toInt()))
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST))
            val height = maxOf(measuredHeight, minOf(tallest, cap))
            tallest = maxOf(tallest, height)
            setMeasuredDimension(measuredWidth, height)
        }
    }

    companion object {
        const val DIRECT = "direct"
        /** Held this long, the microphone sends when the finger lifts. */
        const val HOLD_MS = 350L
        /** What the sheet's window keeps clear of: the status and navigation bars, the cutout and the keyboard. */
        @get:android.annotation.TargetApi(30)
        val SHEET_INSETS get() = WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout()
        /** Kept for older renders; the sheet is opaque either way. */
        internal var blurForTest: Boolean? = null
        private const val REQUEST = 46
        internal val SCREEN_SUGGESTIONS = listOf(
            "Explain" to "Explain what is on this screen in plain language. Focus on the most important part.",
            "Summarize" to "Summarize this screen in three brief points. Include any deadline or action I need to take.",
            "Draft a reply" to "Write a short reply to this message in its language. Give just the draft. Do not send it.",
            "Fill in gaps" to "Suggest entries for the missing fields in order. Flag anything that needs my input."
        )
        /** Chips for selected text: what the owner sees, then what the model is asked. */
        val SELECTION_SUGGESTIONS = listOf(
            "Explain" to "Explain this in plain words.",
            "Summarize" to "Summarize this in a few short lines.",
            "Draft a reply" to "Draft a short, friendly reply to this, ready to send.",
            "Improve" to "Rewrite this so it reads clearly and naturally, keeping its meaning and language. Reply with the rewritten text only.")
        fun intent(context: Context, direct: Boolean = false) = Intent(context, AssistantActivity::class.java).putExtra(DIRECT, direct)

        const val SOURCE_APP = "com.caceras.surfacelab.extra.SOURCE_APP"
        // An unsent draft is handed off in memory, never through an exported intent.
        private const val BAR_DRAFT = "com.caceras.surfacelab.extra.BAR_DRAFT"
        private var barDraft: Pair<String, String>? = null
        internal fun fromBar(context: Context, draft: String, share: Boolean): Intent {
            val token = UUID()
            barDraft = token to draft
            Handler(Looper.getMainLooper()).postDelayed({ if (barDraft?.first == token) barDraft = null }, 30_000)
            return intent(context, direct = !share).putExtra(BAR_DRAFT, token).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        private const val RESUME = "com.caceras.surfacelab.extra.RESUME"

        /** The current agent conversation in the sheet, from outside an activity (the rabbit, a notification). */
        fun resume(context: Context, handback: ((String) -> Unit)? = null): Intent = intent(context, direct = true).putExtra(RESUME, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .apply { if (handback != null) UUID().let { token -> handbacks[token] = handback; putExtra(HANDBACK, token) } }
        private const val JOB = "com.caceras.surfacelab.extra.JOB"

        /** A job on aegentica.se in the sheet (from its notification), with the conversation that started it. */
        fun showJob(context: Context, jobId: String): Intent = resume(context).putExtra(JOB, jobId)
        private const val HANDBACK = "com.caceras.surfacelab.extra.HANDBACK"
        private val handbacks = java.util.concurrent.ConcurrentHashMap<String, (String) -> Unit>()
        private fun takeHandback(token: String) = handbacks.remove(token)

        /**
         * Opens the sheet over the current app with [text] as its context, the way the selection
         * menu does: a selection, or what the owner typed in a field (the keyboard's agent button).
         * [app] is the package it came from. With [editable], an answer can replace the text: it
         * goes to [handback] when given (held in memory for this one opening, never in the intent),
         * otherwise back to the caller as the selection menu's result.
         */
        fun withText(context: Context, text: String, app: String? = null, editable: Boolean = false, handback: ((String) -> Unit)? = null): Intent =
            Intent(context, AssistantActivity::class.java).setAction(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
                .putExtra(Intent.EXTRA_PROCESS_TEXT, text).putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, !editable)
                .apply {
                    app?.let { putExtra(SOURCE_APP, it) }
                    if (handback != null) UUID().let { token -> handbacks[token] = handback; putExtra(HANDBACK, token) }
                    if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }

        private fun UUID() = java.util.UUID.randomUUID().toString()

        /** How to make Ægentica the phone's assistant, with a shortcut to the right settings page. */
        fun setup(activity: Activity) {
            AlertDialog.Builder(activity).setTitle("Make Ægentica your phone's assistant")
                .setMessage("1. Open Default apps → Digital assistant app and choose Ægentica AI (this replaces Gemini there).\n" +
                    "2. On the same page, turn on Use text from screen and Use screenshot.\n" +
                    "3. Swipe up from a bottom corner, or hold the power button if it is set to Digital assistant, in any app.\n\n" +
                    "The screen is read only when you invoke the assistant. Answers come from the phone agent on OpenRouter once you sign in (Settings → Phone agent); the screen text and screenshot then go to OpenRouter with your question. Without a connection or a sign-in, Gemini Nano answers on the phone.")
                .setNegativeButton("Not now", null)
                .setNeutralButton("Try without screen") { _, _ -> activity.startActivity(intent(activity, direct = true)) }
                .setPositiveButton("Open settings") { _, _ ->
                    val tries = listOf(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS), Intent(Settings.ACTION_VOICE_INPUT_SETTINGS), Intent(Settings.ACTION_SETTINGS))
                    tries.firstOrNull { runCatching { activity.startActivity(it) }.isSuccess }
                }.showProtected(activity)
        }
    }
}

/** Follow-ups found in an answer. Each opens the target app's own screen; nothing runs by itself. */
object AssistantActions {
    private val PHONE = Regex("(?<![\\w+])\\+?\\d[\\d ()-]{6,18}\\d")
    private val LINK = Regex("https://[\\w.-]+(?:/[^\\s)\\]]*)?")
    fun detect(text: String): List<Pair<String, Intent>> {
        val found = mutableListOf<Pair<String, Intent>>()
        LINK.findAll(text).map { it.value.trimEnd('.', ',', ';') }.distinct().take(2).forEach { url ->
            found += "Open ${Uri.parse(url).host}" to Intent(Intent.ACTION_VIEW, Uri.parse(url))
        }
        PHONE.findAll(LINK.replace(text, " ")).map { it.value.trim() }.filter { n -> n.count { it.isDigit() } in 7..15 }.distinct().take(2).forEach { number ->
            runCatching { NativeActions.dial(number) }.getOrNull()?.let { found += "Call $number" to it }
        }
        return found
    }
}
