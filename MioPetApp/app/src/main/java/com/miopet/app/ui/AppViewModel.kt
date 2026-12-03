package com.miopet.app.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseUser
import com.miopet.app.core.AiPet
import com.miopet.app.core.AiPolicy
import com.miopet.app.core.AlertState
import com.miopet.app.core.Assistant
import com.miopet.app.core.AssistantContext
import com.miopet.app.core.AssistantReply
import com.miopet.app.core.DoneLog
import com.miopet.app.core.Engine
import com.miopet.app.core.Entry
import com.miopet.app.core.EntryType
import com.miopet.app.core.F
import com.miopet.app.core.FoodStock
import com.miopet.app.core.HOUR_MS
import com.miopet.app.core.InsightsResult
import com.miopet.app.core.Insight
import com.miopet.app.core.Pet
import com.miopet.app.core.Reminder
import com.miopet.app.core.Role
import com.miopet.app.core.Species
import com.miopet.app.core.dayKey
import com.miopet.app.data.ChatMsg
import com.miopet.app.data.Repository
import com.miopet.app.data.SupportMsg
import com.miopet.app.util.AiQuota
import com.miopet.app.util.GeminiApi
import com.miopet.app.util.VoiceNoteStore
import com.miopet.app.util.PhotoStore
import com.miopet.app.util.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId

data class PetData(
    val entries: List<Entry>,
    val reminders: List<Reminder>,
    val doneLogs: List<DoneLog>,
    val food: FoodStock?
)

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(private val app: Application) : AndroidViewModel(app) {

    /** False when app/google-services.json is missing: the UI then shows a setup screen. */
    val configured: Boolean = FirebaseApp.getApps(app).isNotEmpty()

    private val repoLazy = lazy { Repository() }
    private val repo: Repository get() = repoLazy.value
    private val zone: ZoneId = ZoneId.systemDefault()
    private val prefs = app.getSharedPreferences("miopet", Context.MODE_PRIVATE)

    /** One-off messages for the snackbar. */
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 32)

    private val ticker: Flow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(60_000L)
        }
    }

    // ------------------------------------------------------------ session

    val user: StateFlow<FirebaseUser?> =
        if (configured) repo.authState().stateIn(viewModelScope, SharingStarted.Eagerly, repo.currentUser)
        else MutableStateFlow<FirebaseUser?>(null)

    val userName: StateFlow<String> = user.flatMapLatest { u ->
        if (u == null) flowOf("")
        else repo.userNameFlow(u.uid).map { it.ifBlank { u.email?.substringBefore('@') ?: "Friend" } }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, "")

    /** null while loading, empty list when the user has no pets. */
    val pets: StateFlow<List<Pet>?> = user.flatMapLatest<FirebaseUser?, List<Pet>?> { u ->
        if (u == null) flowOf(null) else repo.petsFlow(u.uid)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val selectedId = MutableStateFlow(prefs.getString("selectedPet", null))

    val selectedPet: StateFlow<Pet?> = combine(pets, selectedId) { list, id ->
        list?.let { l -> l.firstOrNull { it.id == id } ?: l.firstOrNull() }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val myRole: StateFlow<Role?> = combine(selectedPet, user) { p, u ->
        if (p == null || u == null) null else p.members[u.uid]
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun selectPet(id: String) {
        selectedId.value = id
        prefs.edit().putString("selectedPet", id).apply()
    }

    private val petId: Flow<String?> = selectedPet.map { it?.id }.distinctUntilChanged()

    // ------------------------------------------------- data of the selected pet

    val entries: StateFlow<List<Entry>> = combine(
        selectedPet,
        petId.flatMapLatest { id -> if (id == null) flowOf(emptyList<Entry>()) else repo.entriesFlow(id) }
    ) { p, list -> list.filter { it.petId == p?.id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val reminders: StateFlow<List<Reminder>> = combine(
        selectedPet,
        petId.flatMapLatest { id -> if (id == null) flowOf(emptyList<Reminder>()) else repo.remindersFlow(id) }
    ) { p, list -> list.filter { it.petId == p?.id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val doneLogs: StateFlow<List<DoneLog>> = combine(
        selectedPet,
        petId.flatMapLatest { id ->
            if (id == null) flowOf(emptyList<DoneLog>())
            else repo.doneLogsFlow(id, java.time.LocalDate.now().minusDays(14).toString())
        }
    ) { p, list -> list.filter { it.petId == p?.id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val food: StateFlow<FoodStock?> = petId.flatMapLatest { id ->
        if (id == null) flowOf(null) else repo.foodFlow(id).onStart { emit(null) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val alertStates: StateFlow<List<AlertState>> = combine(user, petId) { u, id -> u?.uid to id }
        .flatMapLatest { (uid, id) ->
            if (uid == null || id == null) flowOf(emptyList<AlertState>()) else repo.alertStatesFlow(uid, id)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val petData: Flow<PetData> = combine(entries, reminders, doneLogs, food) { e, r, d, f -> PetData(e, r, d, f) }

    /** All insights (before cooldown/snooze filtering). Recomputed on data change and every minute. */
    val insights: StateFlow<InsightsResult?> = combine(selectedPet, petData, ticker) { p, d, now ->
        if (p == null) null else Engine.compute(p.name, d.entries, d.reminders, d.doneLogs, d.food, now, zone)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val visibleAlerts: StateFlow<List<Insight>> = combine(insights, alertStates, ticker) { i, s, now ->
        val hidden = Engine.hiddenKeys(s, now)
        i?.alerts.orEmpty().filter { it.key !in hidden }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val visiblePatterns: StateFlow<List<Insight>> = combine(insights, alertStates, ticker) { i, s, now ->
        val hidden = Engine.hiddenKeys(s, now)
        i?.patterns.orEmpty().filter { it.key !in hidden }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun feedbackFor(key: String): String = alertStates.value.firstOrNull { it.key == key }?.feedback ?: ""

    val chat: StateFlow<List<ChatMsg>> = user.flatMapLatest { u ->
        if (u == null) flowOf(emptyList<ChatMsg>()) else repo.chatFlow(u.uid)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val support: StateFlow<List<SupportMsg>> = user.flatMapLatest { u ->
        if (u == null) flowOf(emptyList<SupportMsg>()) else repo.supportFlow(u.uid)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // ----------------------------------------- reminders of every pet (notifications)

    private val allReminders = MutableStateFlow<Map<String, List<Reminder>>>(emptyMap())
    private val reminderJobs = mutableMapOf<String, Job>()

    init {
        if (configured) {
            viewModelScope.launch { repo.errors.collect { messages.tryEmit(it) } }

            viewModelScope.launch {
                user.collect { u -> if (u != null) repo.ensureUserDoc(u) }
            }

            // keep local notifications in step with every pet's reminders
            viewModelScope.launch {
                pets.collect { list ->
                    val current = list.orEmpty()
                    val ids = current.map { it.id }.toSet()
                    for (gone in reminderJobs.keys - ids) {
                        reminderJobs.remove(gone)?.cancel()
                        allReminders.value[gone].orEmpty().forEach { ReminderScheduler.cancel(app, it.id) }
                        allReminders.update { it - gone }
                    }
                    for (p in current) {
                        if (p.id in reminderJobs) continue
                        reminderJobs[p.id] = launch {
                            repo.remindersFlow(p.id).collect { rs ->
                                val previous = allReminders.value[p.id].orEmpty()
                                (previous.map { it.id }.toSet() - rs.map { it.id }.toSet()).forEach { ReminderScheduler.cancel(app, it) }
                                allReminders.update { m -> m + (p.id to rs) }
                                val name = pets.value?.firstOrNull { it.id == p.id }?.name ?: p.name
                                rs.forEach { ReminderScheduler.schedule(app, it, name) }
                            }
                        }
                    }
                }
            }

            // food stock notifications (7 and 3 days left)
            viewModelScope.launch {
                combine(selectedPet, entries, food) { p, e, f -> Triple(p, e, f) }.collect { (p, e, f) ->
                    if (p != null) {
                        val st = Engine.foodStatus(f, e, System.currentTimeMillis(), zone)
                        ReminderScheduler.scheduleFood(app, p.id, p.name, st.daysLeft)
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------- auth

    fun signIn(email: String, password: String, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            try {
                repo.signIn(email, password)
                onResult(null)
            } catch (e: Exception) {
                onResult(friendlyAuthError(e))
            }
        }
    }

    fun register(name: String, email: String, password: String, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            try {
                repo.register(name, email, password)
                onResult(null)
            } catch (e: Exception) {
                onResult(friendlyAuthError(e))
            }
        }
    }

    fun resetPassword(email: String, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            try {
                repo.sendPasswordReset(email)
                onResult(null)
            } catch (e: Exception) {
                onResult(friendlyAuthError(e))
            }
        }
    }

    private fun friendlyAuthError(e: Exception): String {
        val m = e.message ?: ""
        return when {
            m.contains("AUTH_TIMEOUT") ->
                "Could not reach the login server. Check that the phone has internet, the date and time are set automatically, and Google Play services is up to date. Then try again."
            m.contains("password is invalid", true) || m.contains("INVALID_LOGIN_CREDENTIALS", true) || m.contains("supplied auth credential", true) ->
                "Email or password is not correct."
            m.contains("no user record", true) -> "No account found with that email."
            m.contains("already in use", true) -> "An account with this email already exists. Try logging in."
            m.contains("badly formatted", true) -> "That email address does not look right."
            m.contains("at least 6", true) || m.contains("weak", true) -> "Password must be at least 6 characters."
            m.contains("network", true) || m.contains("unreachable", true) || m.contains("timeout", true) -> "No internet connection. Please try again."
            m.contains("CONFIGURATION_NOT_FOUND", true) || m.contains("operation is not allowed", true) ->
                "Email/Password sign-in is not enabled in your Firebase project (Authentication > Sign-in method)."
            else -> m.ifBlank { "Something went wrong. Please try again." }
        }
    }

    fun signOut() {
        ReminderScheduler.cancelAll(app)
        reminderJobs.values.forEach { it.cancel() }
        reminderJobs.clear()
        allReminders.value = emptyMap()
        selectedId.value = null
        prefs.edit().remove("selectedPet").apply()
        repo.signOut()
    }

    fun updateName(name: String) {
        val u = user.value ?: return
        viewModelScope.launch {
            try {
                repo.updateUserName(u.uid, name)
                messages.tryEmit("Name updated")
            } catch (e: Exception) {
                messages.tryEmit("Could not update name: ${e.message}")
            }
        }
    }

    fun deleteAccount(onResult: (String?) -> Unit) {
        val u = user.value ?: return
        viewModelScope.launch {
            try {
                ReminderScheduler.cancelAll(app)
                repo.deleteAccount(u.uid)
                selectedId.value = null
                onResult(null)
            } catch (e: Exception) {
                onResult(
                    if ((e.message ?: "").contains("recent", true)) "For safety, please log out, log in again, then delete the account."
                    else "Could not delete the account: ${e.message}"
                )
            }
        }
    }

    // ------------------------------------------------------------------- pets

    fun newPetId(): String = repo.newPetId()

    fun addPet(p: Pet): String {
        val u = user.value ?: return ""
        val id = p.id.ifBlank { repo.newPetId() }
        val pet = p.copy(
            id = id,
            ownerId = u.uid,
            members = mapOf(u.uid to Role.OWNER),
            memberNames = mapOf(u.uid to userName.value.ifBlank { "Me" })
        )
        repo.savePet(pet)
        selectPet(id)
        return id
    }

    fun updatePet(p: Pet) = repo.updatePetProfile(p)

    fun deletePet(id: String) {
        viewModelScope.launch {
            try {
                allReminders.value[id].orEmpty().forEach { ReminderScheduler.cancel(app, it.id) }
                repo.deletePet(id)
                PhotoStore.delete(app, id)
                VoiceNoteStore.deleteAll(app, id)
                messages.tryEmit("Pet deleted")
            } catch (e: Exception) {
                messages.tryEmit("Could not delete the pet: ${e.message}")
            }
        }
    }

    // ---------------------------------------------------------------- records

    fun saveEntry(petId: String, e: Entry) {
        val u = user.value ?: return
        val entry = if (e.id.isBlank()) e.copy(petId = petId, loggedBy = u.uid, loggedByName = userName.value.ifBlank { "Me" }) else e
        repo.saveEntry(petId, entry)
        messages.tryEmit(if (e.id.isBlank()) "Saved" else "Updated")
    }

    fun deleteEntry(petId: String, id: String) {
        repo.deleteEntry(petId, id)
        messages.tryEmit("Record deleted")
    }

    /** Returns the duplicate-care warning text, or null if there is none (rule D-01, never blocks saving). */
    fun duplicateWarning(type: EntryType, medName: String?, ts: Long, ignoreId: String?): String? {
        val pet = selectedPet.value ?: return null
        val u = user.value ?: return null
        val interval = if (type == EntryType.MEDICATION) {
            reminders.value.firstOrNull { it.type == com.miopet.app.core.ReminderType.MEDICATION && it.title.equals(medName, true) }?.doseIntervalHours
        } else null
        val dup = Engine.findDuplicate(entries.value, type, medName, ts, interval, ignoreId) ?: return null
        return Engine.duplicateMessage(dup, ts, pet.name, u.uid)
    }

    // -------------------------------------------------------------- reminders

    fun saveReminder(petId: String, r: Reminder) {
        val id = repo.saveReminder(petId, r)
        val name = pets.value?.firstOrNull { it.id == petId }?.name ?: "your pet"
        val saved = r.copy(id = id, petId = petId)
        if (saved.enabled) ReminderScheduler.schedule(app, saved, name) else ReminderScheduler.cancel(app, id)
        messages.tryEmit("Reminder saved")
    }

    fun deleteReminder(petId: String, r: Reminder) {
        ReminderScheduler.cancel(app, r.id)
        repo.deleteReminder(petId, r.id)
        messages.tryEmit("Reminder deleted")
    }

    fun markDone(petId: String, r: Reminder, done: Boolean) {
        val u = user.value ?: return
        val key = dayKey(System.currentTimeMillis(), zone)
        if (done) repo.markDone(petId, r.id, key, u.uid, userName.value.ifBlank { "Me" }) else repo.undoDone(petId, r.id, key)
    }

    // ------------------------------------------------------------------- food

    fun saveFood(petId: String, s: FoodStock) {
        repo.saveFood(petId, s)
        messages.tryEmit("Food stock saved")
    }

    fun clearFood(petId: String) = repo.clearFood(petId)

    // ----------------------------------------------------------------- alerts

    fun hideAlert(key: String, hours: Long) {
        val u = user.value ?: return
        val p = selectedPet.value ?: return
        repo.saveAlertState(u.uid, p.id, AlertState(key, System.currentTimeMillis() + hours * HOUR_MS, feedbackFor(key)))
    }

    fun restoreHidden() {
        val u = user.value ?: return
        val p = selectedPet.value ?: return
        alertStates.value.filter { it.hiddenUntil > 0 }.forEach { repo.saveAlertState(u.uid, p.id, it.copy(hiddenUntil = 0L)) }
        messages.tryEmit("Hidden alerts restored")
    }

    fun alertFeedback(key: String, feedback: String) {
        val u = user.value ?: return
        val p = selectedPet.value ?: return
        val hidden = alertStates.value.firstOrNull { it.key == key }?.hiddenUntil ?: 0L
        repo.saveAlertState(u.uid, p.id, AlertState(key, hidden, feedback))
        messages.tryEmit("Thanks for the feedback")
    }

    // ------------------------------------------------------------ Care Circle

    fun addMember(petId: String, email: String, role: Role, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            try {
                onResult(repo.addMemberByEmail(petId, email, role))
            } catch (e: Exception) {
                onResult("Could not add: ${e.message}")
            }
        }
    }

    fun changeRole(petId: String, uid: String, role: Role) = repo.changeMemberRole(petId, uid, role)
    fun removeMember(petId: String, uid: String) = repo.removeMember(petId, uid)

    // -------------------------------------------------------------- assistant

    /** true while a Gemini answer is on its way (the chat shows "Thinking..."). */
    val aiThinking = MutableStateFlow(false)
    private var lastAiMs = 0L

    fun ask(text: String) {
        val u = user.value ?: return
        val p = selectedPet.value
        val now = System.currentTimeMillis()
        val rules = Assistant.reply(
            text,
            AssistantContext(p?.name ?: "your pet", p?.species ?: Species.DOG, entries.value, insights.value, now, zone)
        )
        if (!AiPolicy.needsAi(rules)) {
            repo.addChat(u.uid, ChatMsg(fromUser = true, text = text, timestamp = now))
            repo.addChat(
                u.uid,
                ChatMsg(fromUser = false, text = rules.text, bullets = rules.bullets, ruleId = rules.ruleId, offerContact = rules.offerContact, timestamp = now + 1)
            )
            return
        }
        // Not covered by the reviewed answers: try Gemini (if a key is built in), otherwise the normal fallback.
        if (aiThinking.value) { messages.tryEmit("Please wait for the current answer."); return }
        if (GeminiApi.available && AiPolicy.tooFast(lastAiMs, now)) { messages.tryEmit("One moment please, then ask again."); return }

        val history = chat.value.takeLast(12).map { it.fromUser to it.text }
        repo.addChat(u.uid, ChatMsg(fromUser = true, text = text, timestamp = now))

        fun post(r: AssistantReply, ruleId: String? = null) {
            repo.addChat(
                u.uid,
                ChatMsg(fromUser = false, text = r.text, bullets = r.bullets, ruleId = ruleId ?: r.ruleId, offerContact = r.offerContact, timestamp = System.currentTimeMillis() + 1)
            )
        }

        if (!GeminiApi.available) { post(rules); return }
        if (!AiQuota.canAsk(app)) { post(AssistantReply(AiPolicy.limitText(), intent = "limit")); return }

        aiThinking.value = true
        lastAiMs = now
        viewModelScope.launch {
            try {
                val petInfo = p?.let {
                    AiPet(it.name, it.species, it.breed, it.ageText(java.time.LocalDate.now(zone).year), it.weightKg, it.neutered)
                }
                when (val r = GeminiApi.ask(AiPolicy.systemPrompt(petInfo), history, text)) {
                    is GeminiApi.Result.Ok -> {
                        AiQuota.record(app)
                        post(AiPolicy.toReply(AiPolicy.clean(r.text)), "AI")
                    }
                    is GeminiApi.Result.Fail -> post(
                        when (r.kind) {
                            GeminiApi.Kind.OFFLINE -> AssistantReply("I could not reach the AI. Please check your internet and try again.", intent = "ai_error")
                            GeminiApi.Kind.LIMIT -> AssistantReply("The free AI service is busy right now. Please try again in a minute.", intent = "ai_error")
                            GeminiApi.Kind.BAD_KEY -> AssistantReply("The AI key inside this app is not working. Please tell the team through Contact Us.", intent = "ai_error", offerContact = true)
                            GeminiApi.Kind.BLOCKED -> AssistantReply("I can't help with that question. Try asking about your pet's feeding, walking, grooming or daily care.", intent = "ai_error")
                            else -> if (r.detail.isNotBlank()) AssistantReply("The AI could not answer: ${r.detail}", intent = "ai_error", offerContact = true) else rules
                        }
                    )
                }
            } catch (e: Exception) {
                post(rules)
            } finally {
                aiThinking.value = false
            }
        }
    }

    fun clearChat() {
        val u = user.value ?: return
        viewModelScope.launch {
            try {
                repo.clearChat(u.uid)
            } catch (e: Exception) {
                messages.tryEmit("Could not clear chat: ${e.message}")
            }
        }
    }

    fun sendSupport(subject: String, text: String) {
        val u = user.value ?: return
        repo.sendSupport(u.uid, u.email ?: "", subject, text)
        messages.tryEmit("Message sent to the MioPet team")
    }

    // ------------------------------------------------------------------- demo

    fun loadDemo() {
        val u = user.value ?: return
        viewModelScope.launch {
            try {
                messages.tryEmit("Adding demo data...")
                messages.tryEmit(repo.seedDemo(u.uid, userName.value))
            } catch (e: Exception) {
                messages.tryEmit("Could not add demo data: ${e.message}")
            }
        }
    }

    fun loadTestSet() {
        val u = user.value ?: return
        viewModelScope.launch {
            try {
                messages.tryEmit("Adding 6 test pets with 60 days of synthetic data. This can take a minute...")
                messages.tryEmit(repo.seedDemo(u.uid, userName.value, test = true))
            } catch (e: Exception) {
                messages.tryEmit("Could not add test pets: ${e.message}")
            }
        }
    }

    fun removeDemo() {
        val u = user.value ?: return
        viewModelScope.launch {
            try {
                val n = repo.removeDemo(u.uid)
                messages.tryEmit(if (n == 0) "No demo data found" else "Demo data removed")
            } catch (e: Exception) {
                messages.tryEmit("Could not remove demo data: ${e.message}")
            }
        }
    }

    fun petNames(): List<String> = pets.value.orEmpty().map { it.name }

    /** Draft produced by the voice parser; the record form reads and clears it. */
    var pendingDraft: com.miopet.app.core.VoiceDraft? = null
}
