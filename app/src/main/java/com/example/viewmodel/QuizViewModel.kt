package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.QuizRepository
import com.example.data.sha256Pin
import com.example.model.AdminConfig
import com.example.model.AnswerRecord
import com.example.model.DefaultQuestions
import com.example.model.QuizQuestion
import com.example.model.QuizSettings
import com.example.model.QuizSubmission
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.round

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class AppRoute {
    Registration,
    QuizActive,
    QuizCompleted,
    AdminPinGate,
    AdminDashboard,
    SubmissionDetail
}

data class QuizUiState(
    val route: AppRoute = AppRoute.Registration,
    val studentInput: String = "",
    val registrationError: String? = null,
    val isStartingQuiz: Boolean = false,
    val activeSubmissionId: String? = null,
    val activeStudentName: String = "",
    val activeQuizQuestions: List<QuizQuestion> = DefaultQuestions.list,
    val currentQuestionIndex: Int = 0,
    val selectedOptionIndex: Int? = null,
    val isTransitioning: Boolean = false,
    val recordedAnswers: List<AnswerRecord> = emptyList(),
    val activeTimerSeconds: Int = 0,
    val remainingSeconds: Int = 0,
    val showTimeUpNotice: Boolean = false,
    val endedByTimeout: Boolean = false,
    val isServerSynced: Boolean = true,
    val isRetryingSync: Boolean = false,
    val selectedSubmissionId: String? = null,
    val isAdminUnlocked: Boolean = false,
    val pinError: String? = null,
    val isSavingPin: Boolean = false,
    val adminFeedbackMessage: String? = null
) {
    val currentQuestion: QuizQuestion?
        get() = activeQuizQuestions.getOrNull(currentQuestionIndex)

    val liveCorrectCount: Int
        get() = recordedAnswers.count { it.correct }

    val liveGradeScore: Double
        get() {
            val total = activeQuizQuestions.size
            if (total == 0) return 0.0
            val raw = (liveCorrectCount.toDouble() / total.toDouble()) * 10.0
            return round(raw * 10.0) / 10.0
        }
}

class QuizViewModel(
    private val repository: QuizRepository,
    private val currentUserId: String
) : ViewModel() {

    val isGlobalAdmin: Boolean = repository.isGlobalAdmin()

    init {
        if (isGlobalAdmin) {
            viewModelScope.launch {
                repository.migrateLegacyUserQuestionsIfNeeded(currentUserId)
            }
        }
    }

    private var timerJob: Job? = null
    private val _uiState = MutableStateFlow(QuizUiState())
    val uiState: StateFlow<QuizUiState> = _uiState.asStateFlow()

    val quizSettingsState: StateFlow<QuizSettings> =
        repository.observeQuizSettings()
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing quiz settings", error)
                emit(QuizSettings())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = QuizSettings()
            )

    val submissionsState: StateFlow<UiState<List<QuizSubmission>>> =
        repository.observeSubmissions(currentUserId, isGlobalAdmin)
            .map<List<QuizSubmission>, UiState<List<QuizSubmission>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing submissions", rootError)
                emit(UiState.Error(rootError.message ?: "Error al cargar calificaciones."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val customQuestionsState: StateFlow<UiState<List<QuizQuestion>>> =
        repository.observeSharedQuestions()
            .map<List<QuizQuestion>, UiState<List<QuizQuestion>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing questions", rootError)
                emit(UiState.Error(rootError.message ?: "Error al cargar preguntas."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val adminConfigState: StateFlow<UiState<AdminConfig?>> =
        repository.observeAdminConfig(currentUserId)
            .map<AdminConfig?, UiState<AdminConfig?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing admin config", rootError)
                emit(UiState.Error(rootError.message ?: "Error al verificar configuración de administrador."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    fun onStudentInputChanged(value: String) {
        _uiState.update {
            it.copy(
                studentInput = value.take(120),
                registrationError = null
            )
        }
    }

    fun startQuiz() {
        val current = _uiState.value
        if (current.isStartingQuiz) return
        val trimmed = current.studentInput.trim()
        if (trimmed.length < 3) {
            _uiState.update {
                it.copy(registrationError = "Escribe tu grado, nombre y apellido (mínimo 3 caracteres).")
            }
            return
        }

        val questions = resolveActiveQuestions()
        if (questions.isEmpty()) {
            _uiState.update {
                it.copy(registrationError = "No hay preguntas configuradas en el quiz.")
            }
            return
        }

        val configuredTimer = quizSettingsState.value.timerSeconds.coerceIn(0, 14400)
        timerJob?.cancel()

        _uiState.update { it.copy(isStartingQuiz = true, registrationError = null) }
        viewModelScope.launch {
            val result = repository.createSubmission(trimmed, questions.size)
            result.onSuccess { submissionId ->
                _uiState.update {
                    it.copy(
                        route = AppRoute.QuizActive,
                        isStartingQuiz = false,
                        activeSubmissionId = submissionId,
                        activeStudentName = trimmed,
                        activeQuizQuestions = questions,
                        currentQuestionIndex = 0,
                        selectedOptionIndex = null,
                        isTransitioning = false,
                        recordedAnswers = emptyList(),
                        activeTimerSeconds = configuredTimer,
                        remainingSeconds = configuredTimer,
                        showTimeUpNotice = false,
                        endedByTimeout = false
                    )
                }
                if (configuredTimer > 0) {
                    startCountdownTimer()
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isStartingQuiz = false,
                        registrationError = err.localizedMessage ?: "No se pudo guardar el registro. Verifica tu conexión."
                    )
                }
            }
        }
    }

    private fun startCountdownTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val state = _uiState.value
                if (state.route != AppRoute.QuizActive || state.showTimeUpNotice || state.endedByTimeout) {
                    break
                }
                val nextRemaining = (state.remainingSeconds - 1).coerceAtLeast(0)
                _uiState.update { it.copy(remainingSeconds = nextRemaining) }
                if (nextRemaining <= 0) {
                    onTimerExpired()
                    break
                }
            }
        }
    }

    private fun onTimerExpired() {
        val state = _uiState.value
        if (state.route != AppRoute.QuizActive || state.showTimeUpNotice) return
        val submissionId = state.activeSubmissionId
        _uiState.update {
            it.copy(
                isTransitioning = true,
                showTimeUpNotice = true,
                endedByTimeout = true
            )
        }
        if (submissionId != null) {
            viewModelScope.launch {
                val res = repository.recordAnswer(
                    submissionId = submissionId,
                    answers = state.recordedAnswers,
                    totalQuestions = state.activeQuizQuestions.size,
                    isFinal = true
                )
                _uiState.update { it.copy(isServerSynced = res.isSuccess) }
            }
        }
    }

    fun retrySaveCompletedQuiz() {
        val state = _uiState.value
        val submissionId = state.activeSubmissionId ?: return
        if (state.isRetryingSync) return
        _uiState.update { it.copy(isRetryingSync = true) }
        viewModelScope.launch {
            val res = repository.recordAnswer(
                submissionId = submissionId,
                answers = state.recordedAnswers,
                totalQuestions = state.activeQuizQuestions.size,
                isFinal = true
            )
            _uiState.update {
                it.copy(
                    isRetryingSync = false,
                    isServerSynced = res.isSuccess
                )
            }
        }
    }

    fun acknowledgeTimeUpAndFinish() {
        timerJob?.cancel()
        _uiState.update {
            it.copy(
                route = AppRoute.QuizCompleted,
                showTimeUpNotice = false,
                selectedOptionIndex = null,
                isTransitioning = false,
                endedByTimeout = true
            )
        }
    }

    fun selectOption(optionIndex: Int) {
        val state = _uiState.value
        if (state.isTransitioning || state.selectedOptionIndex != null || state.showTimeUpNotice || state.endedByTimeout) return
        val question = state.currentQuestion ?: return
        val submissionId = state.activeSubmissionId ?: return
        if (optionIndex !in question.options.indices) return

        val isCorrect = optionIndex == question.correctIndex
        val record = AnswerRecord(
            questionId = question.id.ifBlank { "q_${state.currentQuestionIndex + 1}" },
            questionText = question.prompt,
            selectedIndex = optionIndex,
            selectedText = question.options[optionIndex],
            correctIndex = question.correctIndex,
            correctText = question.options.getOrElse(question.correctIndex) { "" },
            correct = isCorrect
        )

        val updatedAnswers = state.recordedAnswers + record
        val isFinal = state.currentQuestionIndex >= state.activeQuizQuestions.lastIndex
        if (isFinal) {
            timerJob?.cancel()
        }

        _uiState.update {
            it.copy(
                selectedOptionIndex = optionIndex,
                isTransitioning = true,
                recordedAnswers = updatedAnswers
            )
        }

        viewModelScope.launch {
            // Live grade sync to Firestore immediately after each selection
            val res = repository.recordAnswer(
                submissionId = submissionId,
                answers = updatedAnswers,
                totalQuestions = state.activeQuizQuestions.size,
                isFinal = isFinal
            )
            // Brief feedback pause so student clearly sees green/red before next question loads automatically
            delay(850L)
            _uiState.update { latest ->
                if (latest.showTimeUpNotice || latest.endedByTimeout) {
                    latest
                } else if (isFinal) {
                    latest.copy(
                        route = AppRoute.QuizCompleted,
                        selectedOptionIndex = null,
                        isTransitioning = false,
                        isServerSynced = res.isSuccess
                    )
                } else {
                    latest.copy(
                        currentQuestionIndex = latest.currentQuestionIndex + 1,
                        selectedOptionIndex = null,
                        isTransitioning = false,
                        isServerSynced = res.isSuccess
                    )
                }
            }
        }
    }

    fun startNewStudentSession() {
        timerJob?.cancel()
        _uiState.update {
            it.copy(
                route = AppRoute.Registration,
                studentInput = "",
                registrationError = null,
                activeSubmissionId = null,
                activeStudentName = "",
                currentQuestionIndex = 0,
                selectedOptionIndex = null,
                isTransitioning = false,
                recordedAnswers = emptyList(),
                activeTimerSeconds = 0,
                remainingSeconds = 0,
                showTimeUpNotice = false,
                endedByTimeout = false
            )
        }
    }

    fun openAdminGate() {
        timerJob?.cancel()
        _uiState.update {
            it.copy(
                route = if (it.isAdminUnlocked) AppRoute.AdminDashboard else AppRoute.AdminPinGate,
                pinError = null
            )
        }
    }

    fun verifyAdminPin(enteredPin: String) {
        val configState = adminConfigState.value
        val config = (configState as? UiState.Success)?.data
        if (config == null) {
            _uiState.update { it.copy(pinError = "Primero configura tu PIN de administrador.") }
            return
        }
        if (enteredPin.length != 4 || !enteredPin.all { it.isDigit() }) {
            _uiState.update { it.copy(pinError = "Ingresa los 4 dígitos del PIN.") }
            return
        }
        if (sha256Pin(enteredPin) == config.pinHash) {
            _uiState.update {
                it.copy(
                    isAdminUnlocked = true,
                    route = AppRoute.AdminDashboard,
                    pinError = null
                )
            }
        } else {
            _uiState.update { it.copy(pinError = "PIN incorrecto. Solo el administrador puede entrar.") }
        }
    }

    fun setupAdminPin(pin: String, confirmPin: String) {
        if (pin.length != 4 || !pin.all { it.isDigit() }) {
            _uiState.update { it.copy(pinError = "El PIN debe tener exactamente 4 dígitos.") }
            return
        }
        if (pin != confirmPin) {
            _uiState.update { it.copy(pinError = "Los PIN ingresados no coinciden.") }
            return
        }
        _uiState.update { it.copy(isSavingPin = true, pinError = null) }
        viewModelScope.launch {
            repository.saveAdminPin(currentUserId, pin)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSavingPin = false,
                            isAdminUnlocked = true,
                            route = AppRoute.AdminDashboard,
                            pinError = null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSavingPin = false,
                            pinError = err.localizedMessage ?: "No se pudo guardar el PIN."
                        )
                    }
                }
        }
    }

    fun updateAdminPinFromDashboard(newPin: String) {
        if (newPin.length != 4 || !newPin.all { it.isDigit() }) {
            _uiState.update { it.copy(adminFeedbackMessage = "El nuevo PIN debe tener 4 dígitos.") }
            return
        }
        viewModelScope.launch {
            repository.saveAdminPin(currentUserId, newPin)
                .onSuccess {
                    _uiState.update { it.copy(adminFeedbackMessage = "PIN de administrador actualizado.") }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(adminFeedbackMessage = err.localizedMessage ?: "Error al actualizar PIN.")
                    }
                }
        }
    }

    fun exitAdminPanel() {
        _uiState.update {
            it.copy(
                route = AppRoute.Registration,
                isAdminUnlocked = false,
                selectedSubmissionId = null,
                pinError = null
            )
        }
    }

    fun openSubmissionDetail(submissionId: String) {
        _uiState.update {
            it.copy(
                route = AppRoute.SubmissionDetail,
                selectedSubmissionId = submissionId
            )
        }
    }

    fun backToAdminDashboard() {
        _uiState.update {
            it.copy(
                route = AppRoute.AdminDashboard,
                selectedSubmissionId = null
            )
        }
    }

    fun deleteSubmission(submissionId: String) {
        viewModelScope.launch {
            repository.deleteSubmission(submissionId)
                .onSuccess {
                    _uiState.update {
                        val nextRoute = if (it.route == AppRoute.SubmissionDetail && it.selectedSubmissionId == submissionId) {
                            AppRoute.AdminDashboard
                        } else it.route
                        it.copy(
                            route = nextRoute,
                            selectedSubmissionId = if (nextRoute == AppRoute.AdminDashboard) null else it.selectedSubmissionId,
                            adminFeedbackMessage = "Registro eliminado."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(adminFeedbackMessage = err.localizedMessage ?: "No se pudo eliminar.")
                    }
                }
        }
    }

    fun saveCustomQuestion(
        questionId: String?,
        prompt: String,
        options: List<String>,
        correctIndex: Int,
        category: String
    ) {
        if (!isGlobalAdmin) {
            _uiState.update {
                it.copy(adminFeedbackMessage = "Solo la cuenta docente principal puede modificar las preguntas del servidor.")
            }
            return
        }
        val currentShared = (customQuestionsState.value as? UiState.Success)?.data.orEmpty()
        val cleanPrompt = prompt.trim()
        val cleanCategory = category.trim().ifEmpty { "General" }.take(60)
        val cleanOptions = options.map { it.trim() }

        viewModelScope.launch {
            if (currentShared.isEmpty()) {
                val baseList = DefaultQuestions.list.toMutableList()
                val editedIdx = if (questionId != null) baseList.indexOfFirst { it.id == questionId } else -1
                if (editedIdx >= 0) {
                    baseList[editedIdx] = baseList[editedIdx].copy(
                        prompt = cleanPrompt,
                        options = cleanOptions,
                        correctIndex = correctIndex,
                        category = cleanCategory,
                        published = true
                    )
                } else {
                    baseList.add(
                        QuizQuestion(
                            id = "new_${baseList.size + 1}",
                            prompt = cleanPrompt,
                            options = cleanOptions,
                            correctIndex = correctIndex,
                            category = cleanCategory,
                            orderIndex = baseList.size,
                            published = true
                        )
                    )
                }
                repository.replaceAllSharedQuestions(baseList)
                    .onSuccess {
                        _uiState.update { it.copy(adminFeedbackMessage = "Pregunta guardada en el servidor para todos los enlaces.") }
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(adminFeedbackMessage = err.localizedMessage ?: "Error al guardar la pregunta.")
                        }
                    }
            } else {
                val orderIndex = if (questionId == null) {
                    currentShared.size
                } else {
                    currentShared.firstOrNull { it.id == questionId }?.orderIndex ?: currentShared.size
                }
                repository.saveSharedQuestion(
                    questionId = questionId,
                    prompt = cleanPrompt,
                    options = cleanOptions,
                    correctIndex = correctIndex,
                    category = cleanCategory,
                    orderIndex = orderIndex
                ).onSuccess {
                    _uiState.update { it.copy(adminFeedbackMessage = "Pregunta guardada en el servidor para todos los enlaces.") }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(adminFeedbackMessage = err.localizedMessage ?: "Error al guardar la pregunta.")
                    }
                }
            }
        }
    }

    fun deleteCustomQuestion(questionId: String) {
        if (!isGlobalAdmin) {
            _uiState.update {
                it.copy(adminFeedbackMessage = "Solo la cuenta docente principal puede modificar las preguntas del servidor.")
            }
            return
        }
        val currentShared = (customQuestionsState.value as? UiState.Success)?.data.orEmpty()
        val activeList = if (currentShared.isNotEmpty()) currentShared else DefaultQuestions.list
        if (activeList.size <= 1) {
            _uiState.update {
                it.copy(adminFeedbackMessage = "El quiz debe tener al menos 1 pregunta.")
            }
            return
        }

        viewModelScope.launch {
            if (currentShared.isEmpty()) {
                val remaining = DefaultQuestions.list.filterNot { it.id == questionId }
                repository.replaceAllSharedQuestions(remaining)
                    .onSuccess {
                        _uiState.update { it.copy(adminFeedbackMessage = "Pregunta eliminada del servidor.") }
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(adminFeedbackMessage = err.localizedMessage ?: "No se pudo eliminar la pregunta.")
                        }
                    }
            } else {
                repository.deleteSharedQuestion(questionId)
                    .onSuccess {
                        _uiState.update { it.copy(adminFeedbackMessage = "Pregunta eliminada del servidor.") }
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(adminFeedbackMessage = err.localizedMessage ?: "No se pudo eliminar la pregunta.")
                        }
                    }
            }
        }
    }

    fun clearAllSubmissions() {
        val submissions = (submissionsState.value as? UiState.Success)?.data.orEmpty()
        if (submissions.isEmpty()) {
            _uiState.update { it.copy(adminFeedbackMessage = "No hay calificaciones para borrar.") }
            return
        }
        viewModelScope.launch {
            repository.deleteAllSubmissions(submissions.map { it.id })
                .onSuccess {
                    _uiState.update { it.copy(adminFeedbackMessage = "Todas las calificaciones fueron eliminadas.") }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(adminFeedbackMessage = err.localizedMessage ?: "Error al restablecer calificaciones.")
                    }
                }
        }
    }

    fun resetDefaultQuestions() {
        if (!isGlobalAdmin) {
            _uiState.update {
                it.copy(adminFeedbackMessage = "Solo la cuenta docente principal puede restablecer las preguntas del servidor.")
            }
            return
        }
        viewModelScope.launch {
            repository.replaceAllSharedQuestions(DefaultQuestions.list)
                .onSuccess {
                    _uiState.update {
                        it.copy(adminFeedbackMessage = "Preguntas restablecidas en el servidor a las 4 originales.")
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(adminFeedbackMessage = err.localizedMessage ?: "Error al restablecer preguntas.")
                    }
                }
        }
    }

    fun saveTimerSeconds(seconds: Int) {
        if (!isGlobalAdmin) {
            _uiState.update {
                it.copy(adminFeedbackMessage = "Solo la cuenta docente principal puede modificar el temporizador del servidor.")
            }
            return
        }
        val clamped = seconds.coerceIn(0, 14400)
        viewModelScope.launch {
            repository.saveTimerSeconds(clamped)
                .onSuccess {
                    val msg = if (clamped == 0) {
                        "Temporizador desactivado (sin límite de tiempo)."
                    } else {
                        val mins = clamped / 60
                        val secs = clamped % 60
                        String.format("Temporizador guardado: %02d:%02d para todos los alumnos.", mins, secs)
                    }
                    _uiState.update { it.copy(adminFeedbackMessage = msg) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(adminFeedbackMessage = err.localizedMessage ?: "Error al guardar el temporizador.")
                    }
                }
        }
    }

    fun resetAllData() {
        val submissions = (submissionsState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            val delRes = repository.deleteAllSubmissions(submissions.map { it.id })
            val qRes = if (isGlobalAdmin) {
                repository.replaceAllSharedQuestions(DefaultQuestions.list)
            } else {
                Result.success(Unit)
            }
            val tRes = if (isGlobalAdmin) {
                repository.saveTimerSeconds(0)
            } else {
                Result.success(Unit)
            }
            if (delRes.isSuccess && qRes.isSuccess && tRes.isSuccess) {
                _uiState.update {
                    it.copy(adminFeedbackMessage = "Todos los datos fueron restablecidos.")
                }
            } else {
                _uiState.update {
                    it.copy(adminFeedbackMessage = "No se pudieron restablecer todos los datos.")
                }
            }
        }
    }

    fun clearAdminMessage() {
        _uiState.update { it.copy(adminFeedbackMessage = null) }
    }

    private fun resolveActiveQuestions(): List<QuizQuestion> {
        val custom = (customQuestionsState.value as? UiState.Success)?.data
        return if (!custom.isNullOrEmpty()) custom else DefaultQuestions.list
    }

    private companion object {
        const val TAG = "QuizVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
