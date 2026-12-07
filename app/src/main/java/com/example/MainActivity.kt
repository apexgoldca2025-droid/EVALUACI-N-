package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.QuizRepository
import com.example.data.authStateFlow
import com.example.data.signOut
import com.example.model.DefaultQuestions
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AdminPinScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.QuizActiveScreen
import com.example.ui.screens.QuizCompletedScreen
import com.example.ui.screens.RegistrationScreen
import com.example.ui.screens.SubmissionDetailScreen
import com.example.ui.theme.QuizAulaTheme
import com.example.viewmodel.AppRoute
import com.example.viewmodel.QuizViewModel
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            QuizAulaTheme {
                QuizAulaApp()
            }
        }
    }
}

@Composable
fun QuizAulaApp() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedQuizRoot(currentUserId = uid)
        }
    }
}

@Composable
private fun AuthenticatedQuizRoot(currentUserId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: QuizViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                QuizViewModel(QuizRepository(db), currentUserId)
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val submissionsState by viewModel.submissionsState.collectAsStateWithLifecycle()
    val customQuestionsState by viewModel.customQuestionsState.collectAsStateWithLifecycle()
    val adminConfigState by viewModel.adminConfigState.collectAsStateWithLifecycle()
    val quizSettings by viewModel.quizSettingsState.collectAsStateWithLifecycle()

    val activeQuestionList = remember(customQuestionsState) {
        val custom = (customQuestionsState as? UiState.Success)?.data
        if (!custom.isNullOrEmpty()) custom else DefaultQuestions.list
    }

    val currentUserEmail = remember(currentUserId) { Firebase.auth.currentUser?.email }

    when (uiState.route) {
        AppRoute.Registration -> {
            RegistrationScreen(
                studentInput = uiState.studentInput,
                errorMessage = uiState.registrationError,
                questionCount = activeQuestionList.size,
                timerSeconds = quizSettings.timerSeconds,
                currentUserEmail = currentUserEmail,
                isStarting = uiState.isStartingQuiz,
                onInputChanged = viewModel::onStudentInputChanged,
                onSaveAndStart = viewModel::startQuiz,
                onOpenAdmin = viewModel::openAdminGate,
                onSwitchAccount = {
                    signOut(credentialManager = credentialManager, scope = scope)
                }
            )
        }

        AppRoute.QuizActive -> {
            val question = uiState.currentQuestion
            if (question != null) {
                QuizActiveScreen(
                    studentName = uiState.activeStudentName,
                    question = question,
                    questionIndex = uiState.currentQuestionIndex,
                    totalQuestions = uiState.activeQuizQuestions.size,
                    selectedOptionIndex = uiState.selectedOptionIndex,
                    activeTimerSeconds = uiState.activeTimerSeconds,
                    remainingSeconds = uiState.remainingSeconds,
                    showTimeUpNotice = uiState.showTimeUpNotice,
                    onSelectOption = viewModel::selectOption,
                    onAcknowledgeTimeUp = viewModel::acknowledgeTimeUpAndFinish,
                    onExitToRegistration = viewModel::startNewStudentSession
                )
            } else {
                QuizCompletedScreen(
                    studentName = uiState.activeStudentName,
                    correctCount = uiState.liveCorrectCount,
                    totalQuestions = uiState.activeQuizQuestions.size,
                    gradeScore = uiState.liveGradeScore,
                    endedByTimeout = uiState.endedByTimeout,
                    isServerSynced = uiState.isServerSynced,
                    isRetryingSync = uiState.isRetryingSync,
                    onRetrySync = viewModel::retrySaveCompletedQuiz,
                    onFinishForNextStudent = viewModel::startNewStudentSession
                )
            }
        }

        AppRoute.QuizCompleted -> {
            QuizCompletedScreen(
                studentName = uiState.activeStudentName,
                correctCount = uiState.liveCorrectCount,
                totalQuestions = uiState.activeQuizQuestions.size,
                gradeScore = uiState.liveGradeScore,
                endedByTimeout = uiState.endedByTimeout,
                isServerSynced = uiState.isServerSynced,
                isRetryingSync = uiState.isRetryingSync,
                onRetrySync = viewModel::retrySaveCompletedQuiz,
                onFinishForNextStudent = viewModel::startNewStudentSession
            )
        }

        AppRoute.AdminPinGate -> {
            AdminPinScreen(
                adminConfigState = adminConfigState,
                pinError = uiState.pinError,
                isSavingPin = uiState.isSavingPin,
                onVerifyPin = viewModel::verifyAdminPin,
                onSetupPin = viewModel::setupAdminPin,
                onBack = viewModel::exitAdminPanel
            )
        }

        AppRoute.AdminDashboard -> {
            AdminDashboardScreen(
                submissionsState = submissionsState,
                customQuestionsState = customQuestionsState,
                timerSeconds = quizSettings.timerSeconds,
                isGlobalAdmin = viewModel.isGlobalAdmin,
                feedbackMessage = uiState.adminFeedbackMessage,
                onClearFeedback = viewModel::clearAdminMessage,
                onOpenSubmission = viewModel::openSubmissionDetail,
                onDeleteSubmission = viewModel::deleteSubmission,
                onClearSubmissions = viewModel::clearAllSubmissions,
                onResetQuestions = viewModel::resetDefaultQuestions,
                onResetAllData = viewModel::resetAllData,
                onSaveQuestion = viewModel::saveCustomQuestion,
                onDeleteQuestion = viewModel::deleteCustomQuestion,
                onSaveTimerSeconds = viewModel::saveTimerSeconds,
                onChangePin = viewModel::updateAdminPinFromDashboard,
                onExitAdmin = viewModel::exitAdminPanel,
                onSignOutGoogle = {
                    signOut(credentialManager = credentialManager, scope = scope)
                }
            )
        }

        AppRoute.SubmissionDetail -> {
            val submissions = (submissionsState as? UiState.Success)?.data.orEmpty()
            val selected = submissions.firstOrNull { it.id == uiState.selectedSubmissionId }
            SubmissionDetailScreen(
                submission = selected,
                onBack = viewModel::backToAdminDashboard,
                onDelete = viewModel::deleteSubmission
            )
        }
    }
}
