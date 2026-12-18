package com.bubbleblast.game.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Simple ID + password account system.
 * Andar se Firebase Auth use hota hai (ID ke peeche hidden email: id@bubbleblast.app)
 * aur progress Firestore mein users/{uid} document mein save hoti hai.
 */
class AccountManager(context: Context, private val store: ProgressStore) {

    private val appContext = context.applicationContext

    /** false = google-services.json nahi lagi (Firebase setup baaki hai). */
    val firebaseReady: Boolean = try {
        FirebaseApp.getApps(appContext).isNotEmpty()
    } catch (_: Throwable) {
        false
    }

    /** Login hone par user ki ID, warna null. Compose isse observe karta hai. */
    var currentId by mutableStateOf<String?>(null)
        private set

    /** Cloud se merge hone ke baad badhta hai, taaki UI store dobara padh le. */
    var syncVersion by mutableIntStateOf(0)
        private set

    private val handler = Handler(Looper.getMainLooper())
    private var dirty = false
    private var listenerAttached = false

    private val uploadRunnable = Runnable { uploadNow() }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key != null && ProgressStore.isProgressKey(key)) scheduleUpload()
    }

    init {
        if (firebaseReady) {
            val user = auth().currentUser
            if (user != null) {
                currentId = idOf(user)
                attachListener()
                pullAndMerge(user.uid)
            }
        }
    }

    // ---------------- public API ----------------

    fun register(rawId: String, password: String, onResult: (String?) -> Unit) {
        if (!firebaseReady) return onResult(NOT_READY)
        validate(rawId, password)?.let { return onResult(it) }
        val id = normalize(rawId)
        auth().createUserWithEmailAndPassword(toEmail(id), password)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    // Naya account: abhi tak jo progress is phone par hai wo account mein chali jaati hai
                    currentId = id
                    attachListener()
                    uploadNow()
                    onResult(null)
                } else {
                    onResult(mapError(task.exception))
                }
            }
    }

    fun login(rawId: String, password: String, onResult: (String?) -> Unit) {
        if (!firebaseReady) return onResult(NOT_READY)
        validate(rawId, password)?.let { return onResult(it) }
        val id = normalize(rawId)
        auth().signInWithEmailAndPassword(toEmail(id), password)
            .addOnCompleteListener { task ->
                if (!task.isSuccessful) {
                    onResult(mapError(task.exception))
                    return@addOnCompleteListener
                }
                val uid = task.result?.user?.uid
                if (uid == null) {
                    onResult("Login failed. Please try again.")
                    return@addOnCompleteListener
                }
                db().collection("users").document(uid).get()
                    .addOnCompleteListener { snap ->
                        if (!snap.isSuccessful) {
                            // Progress load nahi hui: purana data mat mitao, login cancel karo
                            auth().signOut()
                            onResult("Could not load your progress. Check internet and try again.")
                            return@addOnCompleteListener
                        }
                        store.clearProgress()
                        @Suppress("UNCHECKED_CAST")
                        val progress = snap.result?.get("progress") as? Map<String, Any?>
                        if (progress != null) store.importProgress(progress, takeMax = false)
                        currentId = id
                        attachListener()
                        syncVersion++
                        onResult(null)
                    }
            }
    }

    fun logout() {
        if (!firebaseReady) return
        handler.removeCallbacks(uploadRunnable)
        detachListener()
        val uid = auth().currentUser?.uid
        currentId = null

        var finished = false
        fun finish() {
            if (finished) return
            finished = true
            // Agar beech mein koi aur login ho gaya ho to usse mat chhedo
            if (auth().currentUser?.uid == uid) {
                auth().signOut()
                store.clearProgress()
            }
        }

        if (uid != null && dirty) {
            dirty = false
            db().collection("users").document(uid).set(buildDoc())
                .addOnCompleteListener { finish() }
            handler.postDelayed({ finish() }, 2500)
        } else {
            finish()
        }
    }

    /** App background mein jaye to pending progress turant bhej do. */
    fun flush() {
        if (dirty && currentId != null) {
            handler.removeCallbacks(uploadRunnable)
            uploadNow()
        }
    }

    // ---------------- internals ----------------

    private fun auth() = FirebaseAuth.getInstance()
    private fun db() = FirebaseFirestore.getInstance()

    private fun attachListener() {
        if (listenerAttached) return
        store.addChangeListener(prefListener)
        listenerAttached = true
    }

    private fun detachListener() {
        if (!listenerAttached) return
        store.removeChangeListener(prefListener)
        listenerAttached = false
    }

    private fun scheduleUpload() {
        dirty = true
        handler.removeCallbacks(uploadRunnable)
        handler.postDelayed(uploadRunnable, 2000)
    }

    private fun buildDoc(): Map<String, Any> = hashMapOf(
        "progress" to store.exportProgress(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun uploadNow() {
        val uid = auth().currentUser?.uid ?: return
        dirty = false
        db().collection("users").document(uid).set(buildDoc())
    }

    /** App start par: dusre phone ki progress aayi ho to level/stars/score ka bada wala rakho. */
    private fun pullAndMerge(uid: String) {
        db().collection("users").document(uid).get().addOnSuccessListener { doc ->
            @Suppress("UNCHECKED_CAST")
            val progress = doc.get("progress") as? Map<String, Any?>
            if (progress != null) {
                store.importProgress(progress, takeMax = true)
                syncVersion++
            }
        }
    }

    private fun idOf(user: FirebaseUser): String =
        user.email?.substringBefore("@")?.takeIf { it.isNotBlank() } ?: "player"

    private fun normalize(id: String) = id.trim().lowercase()

    private fun toEmail(id: String) = "$id@$EMAIL_DOMAIN"

    private fun validate(rawId: String, password: String): String? {
        val id = normalize(rawId)
        if (!ID_REGEX.matches(id)) {
            return "ID must be 3-20 characters: letters, numbers, _ . - only."
        }
        if (password.length < 6) return "Password must be at least 6 characters."
        return null
    }

    private fun mapError(e: Exception?): String = when (e) {
        is FirebaseAuthUserCollisionException -> "This ID is already taken. Try another one."
        is FirebaseAuthWeakPasswordException -> "Password must be at least 6 characters."
        is FirebaseAuthInvalidUserException,
        is FirebaseAuthInvalidCredentialsException -> "Wrong ID or password."
        is FirebaseNetworkException -> "No internet connection. Please try again."
        is FirebaseTooManyRequestsException -> "Too many attempts. Please wait and try again."
        else -> {
            val msg = e?.message.orEmpty()
            when {
                msg.contains("CONFIGURATION_NOT_FOUND") || msg.contains("OPERATION_NOT_ALLOWED") ->
                    "Email/Password login is not enabled in Firebase yet."
                msg.isNotBlank() -> msg
                else -> "Something went wrong. Please try again."
            }
        }
    }

    companion object {
        private const val EMAIL_DOMAIN = "bubbleblast.app"
        private val ID_REGEX = Regex("^[a-z0-9_.-]{3,20}$")
        const val NOT_READY = "Firebase is not set up yet (google-services.json missing)."
    }
}
