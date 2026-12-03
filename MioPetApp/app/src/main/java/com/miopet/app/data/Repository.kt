package com.miopet.app.data

import com.google.android.gms.tasks.OnFailureListener
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.miopet.app.core.AlertState
import com.miopet.app.core.DemoData
import com.miopet.app.core.DoneLog
import com.miopet.app.core.Entry
import com.miopet.app.core.FoodStock
import com.miopet.app.core.Pet
import com.miopet.app.core.Reminder
import com.miopet.app.core.Role
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId

/**
 * All Firebase access lives here.
 * Writes are fire-and-forget (Firestore queues them offline and syncs later); failures are reported on [errors].
 */
class Repository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    val errors = MutableSharedFlow<String>(extraBufferCapacity = 16)

    private fun report(prefix: String): OnFailureListener = OnFailureListener { e ->
        errors.tryEmit("$prefix: ${e.message ?: e.javaClass.simpleName}")
    }

    private fun pets() = db.collection("pets")
    private fun pet(id: String) = pets().document(id)
    private fun user(uid: String) = db.collection("users").document(uid)

    // ------------------------------------------------------------------ auth

    val currentUser: FirebaseUser? get() = auth.currentUser

    fun authState(): Flow<FirebaseUser?> = callbackFlow {
        val l = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(l)
        awaitClose { auth.removeAuthStateListener(l) }
    }

    /** Auth calls never hang forever: after 30 s we stop waiting and show a clear message. */
    private suspend fun <T> authCall(block: suspend () -> T): T? {
        val r = withTimeoutOrNull(30_000L) { block() }
        if (r == null && auth.currentUser == null) throw IllegalStateException("AUTH_TIMEOUT")
        return r
    }

    suspend fun signIn(email: String, password: String) {
        authCall { auth.signInWithEmailAndPassword(email.trim(), password).await() }
    }

    suspend fun register(name: String, email: String, password: String) {
        val res = authCall { auth.createUserWithEmailAndPassword(email.trim(), password).await() }
        val u = res?.user ?: auth.currentUser ?: return
        user(u.uid).set(mapOf("name" to name.trim(), "email" to email.trim().lowercase(), "createdAt" to System.currentTimeMillis()))
            .addOnFailureListener(report("Saving profile"))
    }

    suspend fun sendPasswordReset(email: String) {
        if (withTimeoutOrNull(30_000L) { auth.sendPasswordResetEmail(email.trim()).await(); true } == null) throw IllegalStateException("AUTH_TIMEOUT")
    }

    fun signOut() = auth.signOut()

    suspend fun userName(uid: String): String =
        try {
            user(uid).get().await().getString("name") ?: ""
        } catch (e: Exception) {
            ""
        }

    /** Makes sure users/{uid} has the sign-in email, so family members can find this account to invite it. */
    fun ensureUserDoc(u: FirebaseUser) {
        user(u.uid).set(
            mapOf("email" to (u.email ?: "").lowercase()),
            com.google.firebase.firestore.SetOptions.merge()
        ).addOnFailureListener(report("Saving profile"))
    }

    fun userNameFlow(uid: String): Flow<String> = callbackFlow {
        val reg = user(uid).addSnapshotListener { snap, _ -> trySend(snap?.getString("name") ?: "") }
        awaitClose { reg.remove() }
    }

    suspend fun updateUserName(uid: String, name: String) {
        user(uid).set(mapOf("name" to name.trim()), com.google.firebase.firestore.SetOptions.merge()).await()
    }

    /** Deletes the user's own pets (with all records), their private data, then the account. */
    suspend fun deleteAccount(uid: String) {
        val owned = pets().whereEqualTo("ownerId", uid).get().await()
        for (d in owned.documents) deletePetCascade(d.id)
        for (sub in listOf("alertStates", "chat")) deleteCollection(user(uid).collection(sub))
        user(uid).delete().await()
        auth.currentUser?.delete()?.await()
    }

    // ------------------------------------------------------------------ pets

    fun newPetId(): String = pets().document().id

    fun petsFlow(uid: String): Flow<List<Pet>> = callbackFlow {
        val reg = pets().whereArrayContains("memberIds", uid).addSnapshotListener { snap, err ->
            if (err != null) {
                errors.tryEmit("Loading pets: ${err.message}")
                return@addSnapshotListener
            }
            trySend(snap?.documents?.map { it.toPet() }?.sortedBy { it.name.lowercase() } ?: emptyList())
        }
        awaitClose { reg.remove() }
    }

    fun savePet(p: Pet) {
        pet(p.id).set(p.toMap()).addOnFailureListener(report("Saving pet"))
    }

    /** Updates profile fields only, so member changes made elsewhere are never overwritten. */
    fun updatePetProfile(p: Pet) {
        val m = p.toMap().filterKeys { it !in setOf("members", "memberIds", "memberNames", "ownerId", "isDemo") }
        pet(p.id).update(m).addOnFailureListener(report("Updating pet"))
    }

    suspend fun deletePet(petId: String) {
        deletePetCascade(petId)
    }

    private suspend fun deletePetCascade(petId: String) {
        for (sub in listOf("entries", "reminders", "doneLogs", "state")) deleteCollection(pet(petId).collection(sub))
        pet(petId).delete().await()
    }

    private suspend fun deleteCollection(ref: com.google.firebase.firestore.CollectionReference) {
        val docs = ref.get().await().documents
        docs.chunked(400).forEach { chunk ->
            val b = db.batch()
            chunk.forEach { b.delete(it.reference) }
            b.commit().await()
        }
    }

    // ---------------------------------------------------------------- members

    /** Finds a MioPet user by email and adds them to the pet's Care Circle. Returns an error text or null on success. */
    suspend fun addMemberByEmail(petId: String, email: String, role: Role): String? {
        val e = email.trim().lowercase()
        if (e.isBlank()) return "Enter an email address."
        val snap = db.collection("users").whereEqualTo("email", e).get().await()
        val doc = snap.documents.firstOrNull() ?: return "No MioPet account uses that email. Ask them to register first."
        val uid = doc.id
        val name = doc.getString("name") ?: e
        pet(petId).update(
            mapOf(
                "members.$uid" to role.name,
                "memberNames.$uid" to name,
                "memberIds" to FieldValue.arrayUnion(uid)
            )
        ).await()
        return null
    }

    fun changeMemberRole(petId: String, uid: String, role: Role) {
        pet(petId).update("members.$uid", role.name).addOnFailureListener(report("Changing role"))
    }

    fun removeMember(petId: String, uid: String) {
        pet(petId).update(
            mapOf(
                "members.$uid" to FieldValue.delete(),
                "memberNames.$uid" to FieldValue.delete(),
                "memberIds" to FieldValue.arrayRemove(uid)
            )
        ).addOnFailureListener(report("Removing member"))
    }

    // ---------------------------------------------------------------- entries

    fun entriesFlow(petId: String): Flow<List<Entry>> = callbackFlow {
        val reg = pet(petId).collection("entries").orderBy("timestamp", Query.Direction.DESCENDING).limit(2500)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    errors.tryEmit("Loading records: ${err.message}")
                    return@addSnapshotListener
                }
                trySend(snap?.documents?.map { it.toEntry(petId) } ?: emptyList())
            }
        awaitClose { reg.remove() }
    }

    fun newEntryId(petId: String): String = pet(petId).collection("entries").document().id

    fun saveEntry(petId: String, entry: Entry) {
        val id = entry.id.ifBlank { newEntryId(petId) }
        pet(petId).collection("entries").document(id).set(entry.toMap()).addOnFailureListener(report("Saving record"))
    }

    fun deleteEntry(petId: String, entryId: String) {
        pet(petId).collection("entries").document(entryId).delete().addOnFailureListener(report("Deleting record"))
    }

    // -------------------------------------------------------------- reminders

    fun remindersFlow(petId: String): Flow<List<Reminder>> = callbackFlow {
        val reg = pet(petId).collection("reminders").addSnapshotListener { snap, err ->
            if (err != null) {
                errors.tryEmit("Loading reminders: ${err.message}")
                return@addSnapshotListener
            }
            trySend(snap?.documents?.map { it.toReminder(petId) }?.sortedWith(compareBy({ it.hour }, { it.minute })) ?: emptyList())
        }
        awaitClose { reg.remove() }
    }

    fun saveReminder(petId: String, r: Reminder): String {
        val ref: DocumentReference = if (r.id.isBlank()) pet(petId).collection("reminders").document()
        else pet(petId).collection("reminders").document(r.id)
        ref.set(r.toMap()).addOnFailureListener(report("Saving reminder"))
        return ref.id
    }

    fun deleteReminder(petId: String, id: String) {
        pet(petId).collection("reminders").document(id).delete().addOnFailureListener(report("Deleting reminder"))
    }

    fun doneLogsFlow(petId: String, fromDayKey: String): Flow<List<DoneLog>> = callbackFlow {
        val reg = pet(petId).collection("doneLogs").whereGreaterThanOrEqualTo("dayKey", fromDayKey)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    errors.tryEmit("Loading tasks: ${err.message}")
                    return@addSnapshotListener
                }
                trySend(snap?.documents?.map { it.toDoneLog(petId) } ?: emptyList())
            }
        awaitClose { reg.remove() }
    }

    fun markDone(petId: String, reminderId: String, dayKey: String, uid: String, name: String) {
        val id = "${reminderId}_$dayKey"
        pet(petId).collection("doneLogs").document(id).set(
            DoneLog(reminderId = reminderId, petId = petId, dayKey = dayKey, doneBy = uid, doneByName = name, timestamp = System.currentTimeMillis()).toMap()
        ).addOnFailureListener(report("Marking done"))
    }

    fun undoDone(petId: String, reminderId: String, dayKey: String) {
        pet(petId).collection("doneLogs").document("${reminderId}_$dayKey").delete().addOnFailureListener(report("Undo"))
    }

    // -------------------------------------------------------------- food stock

    fun foodFlow(petId: String): Flow<FoodStock?> = callbackFlow {
        val reg = pet(petId).collection("state").document("foodStock").addSnapshotListener { snap, err ->
            if (err != null) {
                errors.tryEmit("Loading food stock: ${err.message}")
                return@addSnapshotListener
            }
            trySend(snap?.toFoodStock())
        }
        awaitClose { reg.remove() }
    }

    fun saveFood(petId: String, s: FoodStock) {
        pet(petId).collection("state").document("foodStock").set(s.toMap()).addOnFailureListener(report("Saving food stock"))
    }

    fun clearFood(petId: String) {
        pet(petId).collection("state").document("foodStock").delete().addOnFailureListener(report("Clearing food stock"))
    }

    // ------------------------------------------------------------ alert states

    fun alertStatesFlow(uid: String, petId: String): Flow<List<AlertState>> = callbackFlow {
        val reg = user(uid).collection("alertStates").whereEqualTo("petId", petId).addSnapshotListener { snap, err ->
            if (err != null) {
                errors.tryEmit("Loading alert settings: ${err.message}")
                return@addSnapshotListener
            }
            trySend(snap?.documents?.map {
                AlertState(
                    key = it.getString("key") ?: "",
                    hiddenUntil = it.getLong("hiddenUntil") ?: 0L,
                    feedback = it.getString("feedback") ?: ""
                )
            } ?: emptyList())
        }
        awaitClose { reg.remove() }
    }

    fun saveAlertState(uid: String, petId: String, state: AlertState) {
        val id = "${petId}__${state.key.replace('/', '_')}"
        user(uid).collection("alertStates").document(id).set(
            mapOf("petId" to petId, "key" to state.key, "hiddenUntil" to state.hiddenUntil, "feedback" to state.feedback)
        ).addOnFailureListener(report("Saving alert setting"))
    }

    // -------------------------------------------------------------------- chat

    fun chatFlow(uid: String): Flow<List<ChatMsg>> = callbackFlow {
        val reg = user(uid).collection("chat").orderBy("timestamp", Query.Direction.ASCENDING).limitToLast(80)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    errors.tryEmit("Loading chat: ${err.message}")
                    return@addSnapshotListener
                }
                trySend(snap?.documents?.map { it.toChat() } ?: emptyList())
            }
        awaitClose { reg.remove() }
    }

    fun addChat(uid: String, m: ChatMsg) {
        user(uid).collection("chat").document().set(
            mapOf(
                "fromUser" to m.fromUser, "text" to m.text, "bullets" to m.bullets,
                "ruleId" to (m.ruleId ?: ""), "offerContact" to m.offerContact, "timestamp" to m.timestamp
            )
        ).addOnFailureListener(report("Saving chat"))
    }

    suspend fun clearChat(uid: String) {
        deleteCollection(user(uid).collection("chat"))
    }

    // ----------------------------------------------------------- contact us

    fun supportFlow(uid: String): Flow<List<SupportMsg>> = callbackFlow {
        val reg = db.collection("supportMessages").whereEqualTo("userId", uid).addSnapshotListener { snap, err ->
            if (err != null) {
                errors.tryEmit("Loading messages: ${err.message}")
                return@addSnapshotListener
            }
            trySend(snap?.documents?.map { it.toSupport() }?.sortedByDescending { it.timestamp } ?: emptyList())
        }
        awaitClose { reg.remove() }
    }

    fun sendSupport(uid: String, email: String, subject: String, text: String) {
        db.collection("supportMessages").document().set(
            mapOf(
                "userId" to uid, "userEmail" to email, "subject" to subject.trim(), "text" to text.trim(),
                "status" to "Sent", "reply" to "", "timestamp" to System.currentTimeMillis()
            )
        ).addOnFailureListener(report("Sending message"))
    }

    // --------------------------------------------------------------- demo data

    /** Creates demo pets Milo and Luna with 30 days of logs. Returns a status text. */
    suspend fun seedDemo(uid: String, userName: String, zone: ZoneId = ZoneId.systemDefault(), test: Boolean = false): String {
        val now = System.currentTimeMillis()
        val demo = if (test) DemoData.buildTestSet(now, zone) else DemoData.build(now, zone)
        // Pet documents go first, in their own batches: the security rules read the pet document to
        // check membership, and inside one batch they would still see the state from before the batch.
        val petOps = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()
        val ops = mutableListOf<(com.google.firebase.firestore.WriteBatch) -> Unit>()
        for (d in demo) {
            val petRef = pets().document()
            val members = mutableMapOf(uid to Role.OWNER)
            val names = mutableMapOf(uid to userName.ifBlank { "Me" })
            d.extraMembers.forEach { (mid, v) -> members[mid] = v.second; names[mid] = v.first }
            val pet = d.pet.copy(id = petRef.id, ownerId = uid, members = members, memberNames = names, isDemo = true)
            petOps += { b -> b.set(petRef, pet.toMap()) }
            for (e in d.entries) {
                val entry = if (e.loggedBy.isBlank()) e.copy(loggedBy = uid, loggedByName = userName.ifBlank { "Me" }) else e
                val ref = petRef.collection("entries").document()
                ops += { b -> b.set(ref, entry.copy(petId = petRef.id).toMap()) }
            }
            for (r in d.reminders) {
                val ref = petRef.collection("reminders").document("${petRef.id}_${r.id}")
                ops += { b -> b.set(ref, r.copy(petId = petRef.id).toMap()) }
            }
            for (x in d.done) {
                val ref = petRef.collection("doneLogs").document("${petRef.id}_${x.reminderRef}_${x.dayKey}")
                val log = DoneLog(reminderId = "${petRef.id}_${x.reminderRef}", petId = petRef.id, dayKey = x.dayKey, doneBy = uid, doneByName = userName, timestamp = x.timestamp)
                ops += { b -> b.set(ref, log.toMap()) }
            }
            val sref = petRef.collection("state").document("foodStock")
            ops += { b -> b.set(sref, d.stock.toMap()) }
        }
        var offline = false
        for (chunk in petOps.chunked(400) + ops.chunked(400)) {
            val b = db.batch()
            chunk.forEach { it(b) }
            val done = withTimeoutOrNull(20_000L) { b.commit().await(); true }
            if (done == null) offline = true
        }
        return if (offline) "Demo data saved on this phone. It will sync when you are online." else if (test) "Test pets added (6 pets, 60 days each). Open Pets to see them." else "Demo data added: Milo (dog) and Luna (cat)."
    }

    suspend fun removeDemo(uid: String): Int {
        val snap = pets().whereEqualTo("ownerId", uid).whereEqualTo("isDemo", true).get().await()
        for (d in snap.documents) deletePetCascade(d.id)
        return snap.size()
    }
}
