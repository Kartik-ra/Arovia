package com.arovia.app

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.arovia.app.ai.Gemini
import com.arovia.app.ai.Llm
import com.arovia.app.ai.ImageTools
import com.arovia.app.data.AroviaDb
import com.arovia.app.data.ChatMessage
import com.arovia.app.data.DoseActions
import com.arovia.app.data.FoodEntry
import com.arovia.app.data.ManualMetric
import com.arovia.app.data.Medicine
import com.arovia.app.data.PrefsRepo
import com.arovia.app.data.UserPrefs
import com.arovia.app.data.WaterLog
import com.arovia.app.health.HcStatus
import com.arovia.app.health.HealthBundle
import com.arovia.app.health.HealthConnectSource
import com.arovia.app.health.HType
import com.arovia.app.health.SampleHealth
import com.arovia.app.logic.Adherence
import com.arovia.app.logic.DoseItem
import com.arovia.app.logic.ExtractedPrescription
import com.arovia.app.logic.FoodAi
import com.arovia.app.logic.FoodEstimate
import com.arovia.app.logic.LabelData
import com.arovia.app.logic.LabelParser
import com.arovia.app.logic.Prescriptions
import com.arovia.app.logic.Schedule
import com.arovia.app.reminders.ReminderScheduler
import com.arovia.app.util.Fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

sealed interface JobState<out T> {
    data object Idle : JobState<Nothing>
    data class Working(val message: String) : JobState<Nothing>
    data class Done<T>(val value: T) : JobState<T>
    data class Failed(val message: String, val needsKey: Boolean = false) : JobState<Nothing>
}

data class RxResult(val rx: ExtractedPrescription, val imagePath: String?)
data class FoodScanResult(val estimate: FoodEstimate, val imagePath: String?, val fromText: Boolean)
data class LabelResult(val label: LabelData, val imagePath: String?)

data class HealthUi(
    val status: HcStatus = HcStatus.UNSUPPORTED,
    val granted: Set<HType> = emptySet(),
    val loading: Boolean = false,
    val bundle: HealthBundle? = null,
    val error: String? = null,
    val lastRefresh: Instant? = null,
    val checked: Boolean = false,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx: Context = app.applicationContext
    val prefsRepo = PrefsRepo.get(ctx)
    val prefs: StateFlow<UserPrefs> = prefsRepo.flow
    private val db = AroviaDb.get(ctx)
    private val hc by lazy { HealthConnectSource(ctx) }

    private fun <T> kotlinx.coroutines.flow.Flow<T>.eager(init: T): StateFlow<T> = stateIn(viewModelScope, SharingStarted.Eagerly, init)

    val medicines = db.medicines().observeAll().eager(emptyList())
    val doseLogs = db.doses().observeAll().eager(emptyList())
    val foods = db.food().observeAll().eager(emptyList())
    val water = db.water().observeAll().eager(emptyList())
    val chat = db.chat().observeAll().eager(emptyList())
    val manual = db.manual().observeAll().eager(emptyList())

    private val _now = MutableStateFlow(LocalDateTime.now())
    val now: StateFlow<LocalDateTime> = _now

    val todayDoses: StateFlow<List<DoseItem>> =
        combine(medicines, doseLogs, _now) { m, l, n -> Schedule.dosesFor(m, l, n.toLocalDate().toEpochDay(), n) }
            .eager(emptyList())

    val waterTodayMl: StateFlow<Int> = combine(water, _now) { w, n ->
        val d = n.toLocalDate().toEpochDay(); w.filter { it.epochDay == d }.sumOf { it.ml }
    }.eager(0)

    val adherence7: StateFlow<Adherence> = combine(medicines, doseLogs, _now) { m, l, n ->
        val t = n.toLocalDate().toEpochDay(); Schedule.adherence(m, l, t - 6, t, n)
    }.eager(Adherence(0, 0, 0))

    // UI plumbing -----------------------------------------------------------------
    var pendingChatPrompt: String? by mutableStateOf(null)

    // ----------------------------------------------------------------- profile / prefs
    fun updatePrefs(block: (UserPrefs) -> UserPrefs) = prefsRepo.update(block)

    fun finishOnboarding(p: UserPrefs) {
        prefsRepo.update { p.copy(onboarded = true, geminiKey = it.geminiKey, geminiModel = it.geminiModel, demoMode = it.demoMode) }
        viewModelScope.launch(Dispatchers.IO) { ReminderScheduler.rescheduleAll(ctx) }
        refreshHealth()
    }

    fun rescheduleReminders() = viewModelScope.launch(Dispatchers.IO) { ReminderScheduler.rescheduleAll(ctx) }

    // ----------------------------------------------------------------- health
    private val _health = MutableStateFlow(HealthUi())
    val health: StateFlow<HealthUi> = _health

    private suspend fun loadBundle(from: LocalDate, to: LocalDate): Pair<HealthUi, HealthBundle?> {
        val p = prefs.value
        if (p.demoMode) {
            val b = SampleHealth.load(from, to, p.weightKg, p.heightCm)
            return HealthUi(HcStatus.AVAILABLE, b.granted, false, b, null, Instant.now(), true) to b
        }
        if (!p.healthReadingEnabled) return HealthUi(HcStatus.AVAILABLE, emptySet(), false, null, null, null, true) to null
        val st = hc.status()
        if (st != HcStatus.AVAILABLE) return HealthUi(st, emptySet(), false, null, null, null, true) to null
        val g = hc.granted()
        if (g.isEmpty()) return HealthUi(st, g, false, null, null, null, true) to null
        val b = hc.load(from, to)
        return HealthUi(st, g, false, b, null, Instant.now(), true) to b
    }

    private var lastRefreshMs = 0L
    private data class CacheKey(val from: LocalDate, val to: LocalDate, val demo: Boolean, val enabled: Boolean)
    private var cacheKey: CacheKey? = null
    private var cacheAt = 0L
    private var cacheVal: HealthBundle? = null

    /** force = false is used for "app came to foreground" so we don't re-read Health Connect more than once a minute. */
    fun refreshHealth(force: Boolean = true) {
        val now = System.currentTimeMillis()
        if (!force && now - lastRefreshMs < 60_000 && _health.value.checked) return
        lastRefreshMs = now
        cacheKey = null
        viewModelScope.launch {
            _health.update { it.copy(loading = true, error = null) }
            try {
                val today = LocalDate.now()
                val (ui, _) = withContext(Dispatchers.IO) { loadBundle(today.minusDays(14), today) }
                _health.value = ui
            } catch (e: Exception) {
                _health.update { it.copy(loading = false, error = e.message ?: "Couldn't read health data", checked = true) }
            }
        }
    }

    /** For screens that need their own date range (My Health, Reports). Null = no source / no permission. Cached for 60 s. */
    suspend fun fetchHealth(from: LocalDate, to: LocalDate): HealthBundle? = withContext(Dispatchers.IO) {
        val p = prefs.value
        val k = CacheKey(from, to, p.demoMode, p.healthReadingEnabled)
        val t = System.currentTimeMillis()
        if (k == cacheKey && t - cacheAt < 60_000) return@withContext cacheVal
        try {
            val b = loadBundle(from, to).second
            cacheKey = k; cacheAt = t; cacheVal = b
            b
        } catch (_: Exception) { null }
    }

    // ----------------------------------------------------------------- water & manual metrics
    fun addWater(ml: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            db.water().insert(WaterLog(epochDay = LocalDate.now().toEpochDay(), ml = ml, timestamp = System.currentTimeMillis()))
        }
    }

    fun undoLastWater() {
        val last = water.value.firstOrNull { it.epochDay == LocalDate.now().toEpochDay() } ?: return
        viewModelScope.launch(Dispatchers.IO) { db.water().delete(last.id) }
    }

    fun addManual(type: String, value: Double, value2: Double? = null) {
        viewModelScope.launch(Dispatchers.IO) { db.manual().insert(ManualMetric(type = type, value = value, value2 = value2, timestamp = System.currentTimeMillis())) }
    }

    fun deleteManual(id: Long) { viewModelScope.launch(Dispatchers.IO) { db.manual().delete(id) } }

    // ----------------------------------------------------------------- medicines
    fun saveMedicine(m: Medicine, onDone: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = withContext(Dispatchers.IO) {
                val old = if (m.id != 0L) db.medicines().get(m.id) else null
                old?.let { ReminderScheduler.cancelMedicine(ctx, it) }
                val newId = db.medicines().upsert(m)
                ReminderScheduler.scheduleMedicine(ctx, m.copy(id = newId))
                newId
            }
            onDone(id)
        }
    }

    fun saveMedicines(list: List<Medicine>, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                for (m in list) {
                    val id = db.medicines().upsert(m)
                    ReminderScheduler.scheduleMedicine(ctx, m.copy(id = id))
                }
            }
            onDone()
        }
    }

    fun deleteMedicine(m: Medicine) {
        viewModelScope.launch(Dispatchers.IO) {
            ReminderScheduler.cancelMedicine(ctx, m)
            db.doses().deleteForMedicine(m.id)
            db.medicines().delete(m.id)
        }
    }

    fun setMedicineActive(m: Medicine, active: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!active) ReminderScheduler.cancelMedicine(ctx, m)
            val n = m.copy(active = active)
            db.medicines().upsert(n)
            if (active) ReminderScheduler.scheduleMedicine(ctx, n)
        }
    }

    fun markDose(item: DoseItem, status: String) {
        viewModelScope.launch(Dispatchers.IO) { DoseActions.record(ctx, item.medicine.id, item.epochDay, item.time, status) }
    }

    fun undoDose(item: DoseItem) {
        viewModelScope.launch(Dispatchers.IO) { DoseActions.clear(ctx, item.medicine.id, item.epochDay, item.time) }
    }

    // ----------------------------------------------------------------- prescription scan
    private val _rx = MutableStateFlow<JobState<RxResult>>(JobState.Idle)
    val rxScan: StateFlow<JobState<RxResult>> = _rx
    fun resetRx() { _rx.value = JobState.Idle }

    fun scanPrescription(uri: Uri) {
        viewModelScope.launch {
            _rx.value = JobState.Working("Reading the prescription…")
            val bmp = ImageTools.load(ctx, uri)
            if (bmp == null) { _rx.value = JobState.Failed("Couldn't open that image. Try another photo."); return@launch }
            val p = prefs.value
            val ocr = try { ImageTools.ocr(bmp) } catch (_: Exception) { "" }
            var rx: ExtractedPrescription? = null
            var notice: String? = null
            val key = p.effectiveKey
            if (key.isNotBlank()) {
                _rx.value = JobState.Working("Understanding the layout and handwriting with AI…")
                val r = Llm.generate(p, Prescriptions.SYSTEM_PROMPT,
                    listOf(Gemini.Turn("user", listOf(
                        Gemini.Part(text = "OCR text hint (may contain errors):\n$ocr\n\nExtract the prescription as JSON."),
                        Gemini.Part(imageJpeg = ImageTools.jpeg(bmp)),
                    ))),
                    json = true, temperature = 0.1,
                )
                when (r) {
                    is Gemini.Result.Ok -> rx = Prescriptions.fromGeminiJson(r.text, p, ocr, null)
                        ?: run { notice = "The AI answer couldn't be read, so on-device text recognition was used."; null }
                    is Gemini.Result.Err -> notice = "AI reading unavailable (${Gemini.friendly(r)}). Used on-device text recognition only."
                }
            } else notice = "No Gemini key is set, so only on-device text recognition was used. Handwriting is often misread — check every field."
            if (rx == null || rx.medicines.isEmpty()) {
                val h = Prescriptions.heuristic(ocr, p, notice ?: rx?.notice)
                rx = if (rx != null && rx.medicines.isEmpty() && h.medicines.isEmpty()) rx.copy(notice = "No medicines could be found in this photo.") else h
            }
            val path = ImageTools.savePrivate(ctx, bmp, "prescriptions")
            _rx.value = JobState.Done(RxResult(rx ?: Prescriptions.heuristic(ocr, p, notice), path))
        }
    }

    // ----------------------------------------------------------------- food scan
    private val _foodScan = MutableStateFlow<JobState<FoodScanResult>>(JobState.Idle)
    val foodScan: StateFlow<JobState<FoodScanResult>> = _foodScan
    fun resetFoodScan() { _foodScan.value = JobState.Idle }

    private fun aiFailure(e: Gemini.Result.Err): JobState.Failed =
        JobState.Failed(Gemini.friendly(e), e.kind == Gemini.ErrKind.NO_KEY || e.kind == Gemini.ErrKind.INVALID_KEY)

    fun scanFoodPhoto(uri: Uri) {
        viewModelScope.launch {
            val p = prefs.value
            if (p.effectiveKey.isBlank()) { _foodScan.value = JobState.Failed(Gemini.friendly(Gemini.Result.Err(Gemini.ErrKind.NO_KEY, "")), true); return@launch }
            _foodScan.value = JobState.Working("Looking at your meal…")
            val bmp = ImageTools.load(ctx, uri, 1280)
            if (bmp == null) { _foodScan.value = JobState.Failed("Couldn't open that image."); return@launch }
            val r = Llm.generate(p, FoodAi.SYSTEM_PROMPT,
                listOf(Gemini.Turn("user", listOf(Gemini.Part(text = "Estimate the nutrition of the food in this photo."), Gemini.Part(imageJpeg = ImageTools.jpeg(bmp, 82))))),
                json = true, temperature = 0.2,
            )
            when (r) {
                is Gemini.Result.Err -> _foodScan.value = aiFailure(r)
                is Gemini.Result.Ok -> {
                    val est = FoodAi.parse(r.text)
                    if (est == null) _foodScan.value = JobState.Failed("The AI answer couldn't be understood. Try again or add the food manually.")
                    else _foodScan.value = JobState.Done(FoodScanResult(est, ImageTools.savePrivate(ctx, bmp, "meals"), false))
                }
            }
        }
    }

    fun estimateFoodText(description: String) {
        viewModelScope.launch {
            val p = prefs.value
            if (p.effectiveKey.isBlank()) { _foodScan.value = JobState.Failed(Gemini.friendly(Gemini.Result.Err(Gemini.ErrKind.NO_KEY, "")), true); return@launch }
            _foodScan.value = JobState.Working("Estimating…")
            val r = Llm.generate(p, FoodAi.SYSTEM_PROMPT,
                listOf(Gemini.Turn("user", listOf(Gemini.Part(text = "Estimate the nutrition for this meal described by the user: $description")))),
                json = true, temperature = 0.2,
            )
            when (r) {
                is Gemini.Result.Err -> _foodScan.value = aiFailure(r)
                is Gemini.Result.Ok -> {
                    val est = FoodAi.parse(r.text)
                    _foodScan.value = if (est == null || est.items.isEmpty()) JobState.Failed("Couldn't estimate that. Try describing it differently.")
                    else JobState.Done(FoodScanResult(est, null, true))
                }
            }
        }
    }

    fun addFood(e: FoodEntry) { viewModelScope.launch(Dispatchers.IO) { db.food().insert(e) } }
    fun addFoods(list: List<FoodEntry>) { viewModelScope.launch(Dispatchers.IO) { list.forEach { db.food().insert(it) } } }
    fun deleteFood(id: Long) { viewModelScope.launch(Dispatchers.IO) { db.food().delete(id) } }

    // ----------------------------------------------------------------- label scan
    private val _label = MutableStateFlow<JobState<LabelResult>>(JobState.Idle)
    val labelScan: StateFlow<JobState<LabelResult>> = _label
    fun resetLabel() { _label.value = JobState.Idle }

    fun scanLabel(uri: Uri) {
        viewModelScope.launch {
            val p = prefs.value
            _label.value = JobState.Working("Reading the label…")
            val bmp = ImageTools.load(ctx, uri, 1800)
            if (bmp == null) { _label.value = JobState.Failed("Couldn't open that image."); return@launch }
            val ocr = try { ImageTools.ocr(bmp) } catch (_: Exception) { "" }
            var label: LabelData? = null
            var notice: String? = null
            val key = p.effectiveKey
            if (key.isNotBlank()) {
                _label.value = JobState.Working("Extracting nutrition facts and ingredients…")
                val r = Llm.generate(p, LabelParser.SYSTEM_PROMPT,
                    listOf(Gemini.Turn("user", listOf(
                        Gemini.Part(text = "OCR text hint (may contain errors):\n$ocr\n\nExtract the label as JSON."),
                        Gemini.Part(imageJpeg = ImageTools.jpeg(bmp, 88)),
                    ))),
                    json = true, temperature = 0.0,
                )
                when (r) {
                    is Gemini.Result.Ok -> label = LabelParser.fromGeminiJson(r.text, null)
                    is Gemini.Result.Err -> notice = "AI reading unavailable (${Gemini.friendly(r)}). Used on-device text recognition only."
                }
            } else notice = "No Gemini key set — used on-device text recognition only. Please double-check the numbers."
            if (label == null) {
                if (ocr.isBlank()) { _label.value = JobState.Failed("No text was found. Hold the camera steady and photograph the nutrition table in good light."); return@launch }
                label = LabelParser.parse(ocr).let { l -> if (notice != null) l.copy(warnings = listOf(notice) + l.warnings) else l }
            }
            _label.value = JobState.Done(LabelResult(label, ImageTools.savePrivate(ctx, bmp, "labels")))
        }
    }

    // ----------------------------------------------------------------- assistant
    private val _chatBusy = MutableStateFlow(false)
    val chatBusy: StateFlow<Boolean> = _chatBusy

    fun sendChat(text: String) {
        val q = text.trim()
        if (q.isEmpty() || _chatBusy.value) return
        viewModelScope.launch {
            _chatBusy.value = true
            val p = prefs.value
            withContext(Dispatchers.IO) { db.chat().insert(ChatMessage(role = "user", text = q, timestamp = System.currentTimeMillis())) }
            if (Assistant.looksUrgent(q)) {
                withContext(Dispatchers.IO) { db.chat().insert(ChatMessage(role = "emergency", text = Assistant.emergencyText(p.country), timestamp = System.currentTimeMillis())) }
                _chatBusy.value = false
                return@launch
            }
            val key = p.effectiveKey
            if (key.isBlank()) {
                withContext(Dispatchers.IO) { db.chat().insert(ChatMessage(role = "error", text = Gemini.friendly(Gemini.Result.Err(Gemini.ErrKind.NO_KEY, "")), timestamp = System.currentTimeMillis())) }
                _chatBusy.value = false
                return@launch
            }
            val bundle = if (p.aiShareHealth) fetchHealth(LocalDate.now().minusDays(13), LocalDate.now()) else null
            val context = Assistant.buildContext(p, bundle, medicines.value, todayDoses.value, adherence7.value, foods.value, waterTodayMl.value, _now.value)
            val system = Assistant.systemPrompt(p, context, _now.value)
            val history = withContext(Dispatchers.IO) { if (p.aiUseHistory) db.chat().last(14).reversed() else emptyList() }
                .filter { it.role == "user" || it.role == "model" }
            val turns = ArrayList<Gemini.Turn>()
            for (m in history) {
                val role = if (m.role == "user") "user" else "model"
                if (turns.isEmpty() && role != "user") continue
                if (turns.isNotEmpty() && turns.last().role == role) turns.removeAt(turns.lastIndex)
                turns += Gemini.Turn(role, listOf(Gemini.Part(text = m.text)))
            }
            if (turns.isEmpty() || turns.last().role != "user") turns += Gemini.Turn("user", listOf(Gemini.Part(text = q)))
            val r = Llm.generate(p, system, turns, json = false, temperature = 0.4)
            withContext(Dispatchers.IO) {
                when (r) {
                    is Gemini.Result.Ok -> db.chat().insert(ChatMessage(role = "model", text = r.text, timestamp = System.currentTimeMillis()))
                    is Gemini.Result.Err -> db.chat().insert(ChatMessage(role = "error", text = Gemini.friendly(r), timestamp = System.currentTimeMillis()))
                }
            }
            _chatBusy.value = false
        }
    }

    fun retryLastQuestion() {
        val lastUser = chat.value.lastOrNull { it.role == "user" } ?: return
        sendChat(lastUser.text)
    }

    fun clearChat() { viewModelScope.launch(Dispatchers.IO) { db.chat().clear() } }

    /** "Is my key working?" check for Settings. [provider] defaults to the selected one; uses the key typed there. */
    suspend fun testAi(provider: String? = null): String {
        val p0 = prefs.value
        val p = if (provider != null) p0.copy(aiProvider = provider) else p0
        if (p.effectiveKey.isBlank()) return "No API key entered yet for ${com.arovia.app.ai.Provider.byId(p.aiProvider).label}."
        return when (val r = Llm.generate(p, null, listOf(Gemini.Turn("user", listOf(Gemini.Part(text = "Reply with the single word: OK")))), temperature = 0.0)) {
            is Gemini.Result.Ok -> "Connected ✓ ${com.arovia.app.ai.Provider.byId(p.aiProvider).label} (model: ${r.modelUsed})"
            is Gemini.Result.Err -> Gemini.friendly(r)
        }
    }

    // ----------------------------------------------------------------- privacy
    fun deleteAllData(onDone: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                medicines.value.forEach { ReminderScheduler.cancelMedicine(ctx, it) }
                db.medicines().clear(); db.doses().clear(); db.food().clear(); db.water().clear(); db.chat().clear(); db.manual().clear()
                listOf("prescriptions", "meals", "labels").forEach { File(ctx.filesDir, it).deleteRecursively() }
                File(ctx.cacheDir, "captures").deleteRecursively(); File(ctx.cacheDir, "reports").deleteRecursively()
                prefsRepo.reset()
                ReminderScheduler.rescheduleGeneralOnly(ctx)
            }
            _health.value = HealthUi(checked = true)
            onDone()
        }
    }

    // IMPORTANT: this init block must stay at the END of the class. Kotlin runs property initialisers
    // and init blocks top-to-bottom, and refreshHealth() uses _health which is declared further up/down.
    init {
        viewModelScope.launch {
            while (true) { delay(30_000); _now.value = LocalDateTime.now() }
        }
        refreshHealth()
    }

    fun greetingName(): String = prefs.value.name.trim().split(" ").firstOrNull().orEmpty()
    @Suppress("unused") fun today(): LocalDate = LocalDate.now()
    @Suppress("unused") fun fmt() = Fmt
}
