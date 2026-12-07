package com.example.data

import android.content.Context
import com.example.R
import com.example.model.AdminConfig
import com.example.model.AnswerRecord
import com.example.model.QuizQuestion
import com.example.model.QuizSettings
import com.example.model.QuizSubmission
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.round

class QuizRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val ADMIN_EMAIL = "belandrialfredo@gmail.com"
        private const val ADMIN_CONFIG_DOC = "admin_config"
        private const val QUIZ_SETTINGS_DOC = "default"
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para continuar.")
    }

    fun isGlobalAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.email?.equals(ADMIN_EMAIL, ignoreCase = true) == true && user.isEmailVerified
    }

    fun observeSubmissions(userId: String, includeGlobal: Boolean): Flow<List<QuizSubmission>> = flow {
        require(userId.isNotBlank()) { "El usuario debe estar autenticado." }
        if (includeGlobal) {
            val appSubmissionsFlow = db.collection("submissions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        QuizSubmission::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            val linkSubmissionsFlow = db.collection("link_submissions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        QuizSubmission::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { sub ->
                        if (sub.source.isBlank()) sub.copy(source = "web_link") else sub
                    }
                }
            emitAll(
                combine(appSubmissionsFlow, linkSubmissionsFlow) { appList, linkList ->
                    (appList + linkList).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }.catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, "submissions+link_submissions")
                    }
                    throw error
                }
            )
        } else {
            val query = db.collection("submissions").whereEqualTo("userId", userId)
            emitAll(
                query.snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            QuizSubmission::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val exceptionToLog = firestoreError ?: (error as? Exception)
                        if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                            handleFirestoreError(exceptionToLog, OperationType.LIST, "submissions")
                        }
                        throw error
                    }
            )
        }
    }

    fun observeSharedQuestions(): Flow<List<QuizQuestion>> = flow {
        val path = "questions"
        emitAll(
            db.collection("questions")
                .whereEqualTo("published", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        QuizQuestion::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.orderIndex }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCustomQuestions(userId: String): Flow<List<QuizQuestion>> = flow {
        require(userId.isNotBlank()) { "El usuario debe estar autenticado." }
        val path = "users/$userId/questions"
        emitAll(
            db.collection("users").document(userId).collection("questions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        QuizQuestion::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.orderIndex }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeQuizSettings(): Flow<QuizSettings> = flow {
        val path = "quiz_settings/$QUIZ_SETTINGS_DOC"
        emitAll(
            db.collection("quiz_settings").document(QUIZ_SETTINGS_DOC)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            QuizSettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: QuizSettings()
                    } else {
                        QuizSettings()
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveTimerSeconds(timerSeconds: Int): Result<Unit> {
        val docPath = "quiz_settings/$QUIZ_SETTINGS_DOC"
        return try {
            requireUserId()
            val clamped = timerSeconds.coerceIn(0, 14400)
            val docRef = db.collection("quiz_settings").document(QUIZ_SETTINGS_DOC)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "timerSeconds" to clamped,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "timerSeconds" to clamped,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeAdminConfig(userId: String): Flow<AdminConfig?> = flow {
        require(userId.isNotBlank()) { "El usuario debe estar autenticado." }
        val path = "users/$userId/settings/$ADMIN_CONFIG_DOC"
        emitAll(
            db.collection("users").document(userId)
                .collection("settings").document(ADMIN_CONFIG_DOC)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            AdminConfig::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveAdminPin(userId: String, pin: String): Result<Unit> {
        val docPath = "users/$userId/settings/$ADMIN_CONFIG_DOC"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "La sesión activa cambió." }
            require(pin.length == 4 && pin.all { it.isDigit() }) {
                "El PIN debe tener exactamente 4 dígitos numéricos."
            }
            val docRef = db.collection("users").document(uid)
                .collection("settings").document(ADMIN_CONFIG_DOC)
            val existing = docRef.get().await()
            val hash = sha256Pin(pin)
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "pinHash" to hash,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "pinHash" to hash,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createSubmission(studentInfo: String, totalQuestions: Int): Result<String> {
        var docPath = "submissions"
        return try {
            val uid = requireUserId()
            val trimmed = studentInfo.trim()
            require(trimmed.length in 3..120) {
                "Ingresa grado, nombre y apellido (entre 3 y 120 caracteres)."
            }
            require(totalQuestions in 1..50) {
                "El quiz debe tener entre 1 y 50 preguntas."
            }
            val docRef = db.collection("submissions").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "studentInfo" to trimmed,
                "status" to QuizSubmission.STATUS_IN_PROGRESS,
                "totalQuestions" to totalQuestions,
                "answeredCount" to 0,
                "correctCount" to 0,
                "gradeScore" to 0.0,
                "answers" to emptyList<Map<String, Any>>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordAnswer(
        submissionId: String,
        answers: List<AnswerRecord>,
        totalQuestions: Int,
        isFinal: Boolean
    ): Result<Unit> {
        val docPath = "submissions/$submissionId"
        return try {
            requireUserId()
            require(submissionId.isNotBlank()) { "ID de envío inválido." }
            require(totalQuestions in 1..50) { "Total de preguntas inválido." }
            val answeredCount = answers.size
            val correctCount = answers.count { it.correct }
            val rawGrade = (correctCount.toDouble() / totalQuestions.toDouble()) * 10.0
            val roundedGrade = round(rawGrade * 10.0) / 10.0
            val status = if (isFinal) {
                QuizSubmission.STATUS_COMPLETED
            } else {
                QuizSubmission.STATUS_IN_PROGRESS
            }

            db.collection("submissions").document(submissionId)
                .update(
                    mapOf(
                        "status" to status,
                        "answeredCount" to answeredCount,
                        "correctCount" to correctCount,
                        "gradeScore" to roundedGrade,
                        "answers" to answers.map { it.toMap() },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSubmission(submissionId: String): Result<Unit> {
        val collectionName = if (submissionId.startsWith("web_")) "link_submissions" else "submissions"
        val docPath = "$collectionName/$submissionId"
        return try {
            requireUserId()
            require(submissionId.isNotBlank()) { "ID inválido." }
            db.collection(collectionName).document(submissionId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCustomQuestion(
        userId: String,
        questionId: String?,
        prompt: String,
        options: List<String>,
        correctIndex: Int,
        category: String,
        orderIndex: Int
    ): Result<Unit> {
        var docPath = "users/$userId/questions"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "La sesión activa cambió." }
            val cleanPrompt = prompt.trim()
            val cleanCategory = category.trim().ifEmpty { "General" }.take(60)
            val cleanOptions = options.map { it.trim() }
            require(cleanPrompt.length in 3..300) { "La pregunta debe tener entre 3 y 300 caracteres." }
            require(cleanOptions.size == 4 && cleanOptions.all { it.length in 1..150 }) {
                "Debes completar las 4 opciones (1 a 150 caracteres cada una)."
            }
            require(correctIndex in 0..3) { "Selecciona la respuesta correcta." }

            val collection = db.collection("users").document(uid).collection("questions")
            if (questionId.isNullOrBlank()) {
                val docRef = collection.document()
                docPath = docRef.path
                docRef.set(
                    mapOf(
                        "prompt" to cleanPrompt,
                        "options" to cleanOptions,
                        "correctIndex" to correctIndex,
                        "category" to cleanCategory,
                        "orderIndex" to orderIndex.coerceIn(0, 200),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val docRef = collection.document(questionId)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "prompt" to cleanPrompt,
                        "options" to cleanOptions,
                        "correctIndex" to correctIndex,
                        "category" to cleanCategory,
                        "orderIndex" to orderIndex.coerceIn(0, 200),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomQuestion(userId: String, questionId: String): Result<Unit> {
        val docPath = "users/$userId/questions/$questionId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "La sesión activa cambió." }
            require(questionId.isNotBlank()) { "ID inválido." }
            db.collection("users").document(uid)
                .collection("questions").document(questionId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAllSubmissions(submissionIds: List<String>): Result<Unit> {
        return try {
            requireUserId()
            if (submissionIds.isEmpty()) return Result.success(Unit)
            submissionIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id ->
                    if (id.isNotBlank()) {
                        val col = if (id.startsWith("web_")) "link_submissions" else "submissions"
                        batch.delete(db.collection(col).document(id))
                    }
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "submissions")
            Result.failure(e)
        }
    }

    suspend fun replaceAllCustomQuestions(
        userId: String,
        questions: List<QuizQuestion>
    ): Result<Unit> {
        val basePath = "users/$userId/questions"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "La sesión activa cambió." }
            val collection = db.collection("users").document(uid).collection("questions")
            val existing = collection.get().await()

            val batch = db.batch()
            existing.documents.forEach { doc ->
                batch.delete(doc.reference)
            }
            questions.forEachIndexed { idx, q ->
                val docRef = collection.document("q_${idx + 1}_${System.currentTimeMillis()}")
                batch.set(
                    docRef,
                    mapOf(
                        "prompt" to q.prompt.trim(),
                        "options" to q.options.map { it.trim() },
                        "correctIndex" to q.correctIndex.coerceIn(0, 3),
                        "category" to q.category.trim().ifEmpty { "General" }.take(60),
                        "orderIndex" to idx.coerceIn(0, 200),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, basePath)
            Result.failure(e)
        }
    }

    suspend fun saveSharedQuestion(
        questionId: String?,
        prompt: String,
        options: List<String>,
        correctIndex: Int,
        category: String,
        orderIndex: Int
    ): Result<Unit> {
        var docPath = "questions"
        return try {
            requireUserId()
            val cleanPrompt = prompt.trim()
            val cleanCategory = category.trim().ifEmpty { "General" }.take(60)
            val cleanOptions = options.map { it.trim() }
            require(cleanPrompt.length in 3..300) { "La pregunta debe tener entre 3 y 300 caracteres." }
            require(cleanOptions.size == 4 && cleanOptions.all { it.length in 1..150 }) {
                "Debes completar las 4 opciones (1 a 150 caracteres cada una)."
            }
            require(correctIndex in 0..3) { "Selecciona la respuesta correcta." }

            val collection = db.collection("questions")
            if (questionId.isNullOrBlank()) {
                val docRef = collection.document()
                docPath = docRef.path
                docRef.set(
                    mapOf(
                        "prompt" to cleanPrompt,
                        "options" to cleanOptions,
                        "correctIndex" to correctIndex,
                        "category" to cleanCategory,
                        "orderIndex" to orderIndex.coerceIn(0, 200),
                        "published" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val docRef = collection.document(questionId)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "prompt" to cleanPrompt,
                        "options" to cleanOptions,
                        "correctIndex" to correctIndex,
                        "category" to cleanCategory,
                        "orderIndex" to orderIndex.coerceIn(0, 200),
                        "published" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSharedQuestion(questionId: String): Result<Unit> {
        val docPath = "questions/$questionId"
        return try {
            requireUserId()
            require(questionId.isNotBlank()) { "ID inválido." }
            db.collection("questions").document(questionId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun replaceAllSharedQuestions(questions: List<QuizQuestion>): Result<Unit> {
        val basePath = "questions"
        return try {
            requireUserId()
            val collection = db.collection("questions")
            val existing = collection.get().await()

            val batch = db.batch()
            existing.documents.forEach { doc ->
                batch.delete(doc.reference)
            }
            questions.forEachIndexed { idx, q ->
                val docRef = collection.document("q_${idx + 1}_${System.currentTimeMillis()}")
                batch.set(
                    docRef,
                    mapOf(
                        "prompt" to q.prompt.trim(),
                        "options" to q.options.map { it.trim() },
                        "correctIndex" to q.correctIndex.coerceIn(0, 3),
                        "category" to q.category.trim().ifEmpty { "General" }.take(60),
                        "orderIndex" to idx.coerceIn(0, 200),
                        "published" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, basePath)
            Result.failure(e)
        }
    }

    suspend fun migrateLegacyUserQuestionsIfNeeded(userId: String) {
        try {
            val uid = requireUserId()
            if (uid != userId) return
            val sharedSnap = db.collection("questions")
                .whereEqualTo("published", true)
                .limit(1)
                .get()
                .await()
            if (!sharedSnap.isEmpty) return

            val legacySnap = db.collection("users")
                .document(uid)
                .collection("questions")
                .get()
                .await()
            if (legacySnap.isEmpty) return

            val legacyQuestions = legacySnap.toObjects(
                QuizQuestion::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedBy { it.orderIndex }

            if (legacyQuestions.isNotEmpty()) {
                replaceAllSharedQuestions(legacyQuestions)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Non-fatal background migration
        }
    }
}
