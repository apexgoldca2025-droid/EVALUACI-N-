package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.DefaultQuestions
import com.example.model.QuizQuestion
import com.example.model.QuizSubmission
import com.example.ui.theme.LocalQuizColors
import com.example.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Locale

private enum class SubmissionFilter(val label: String) {
    ALL("Todos"),
    COMPLETED("Completados"),
    IN_PROGRESS("En curso")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    submissionsState: UiState<List<QuizSubmission>>,
    customQuestionsState: UiState<List<QuizQuestion>>,
    timerSeconds: Int,
    isGlobalAdmin: Boolean,
    feedbackMessage: String?,
    onClearFeedback: () -> Unit,
    onOpenSubmission: (String) -> Unit,
    onDeleteSubmission: (String) -> Unit,
    onClearSubmissions: () -> Unit,
    onResetQuestions: () -> Unit,
    onResetAllData: () -> Unit,
    onSaveQuestion: (String?, String, List<String>, Int, String) -> Unit,
    onDeleteQuestion: (String) -> Unit,
    onSaveTimerSeconds: (Int) -> Unit,
    onChangePin: (String) -> Unit,
    onExitAdmin: () -> Unit,
    onSignOutGoogle: () -> Unit
) {
    BackHandler { onExitAdmin() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(SubmissionFilter.ALL) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var editingQuestion by remember { mutableStateOf<QuizQuestion?>(null) }
    var showNewQuestionDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedbackMessage) {
        if (feedbackMessage != null) {
            snackbarHostState.showSnackbar(feedbackMessage)
            onClearFeedback()
        }
    }

    if (showChangePinDialog) {
        ChangePinDialog(
            onDismiss = { showChangePinDialog = false },
            onConfirm = { newPin ->
                showChangePinDialog = false
                onChangePin(newPin)
            }
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("¿Cerrar sesión de Google?") },
            text = { Text("Se cerrará la sesión actual de Google en este dispositivo.") },
            confirmButton = {
                TextButton(onClick = {
                    showSignOutDialog = false
                    onSignOutGoogle()
                }) { Text("Cerrar sesión") }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showResetDialog) {
        ResetDataDialog(
            onDismiss = { showResetDialog = false },
            onClearGrades = {
                showResetDialog = false
                onClearSubmissions()
            },
            onResetQuestions = {
                showResetDialog = false
                onResetQuestions()
            },
            onResetAll = {
                showResetDialog = false
                onResetAllData()
            }
        )
    }

    if (showNewQuestionDialog || editingQuestion != null) {
        QuestionEditorDialog(
            existing = editingQuestion,
            onDismiss = {
                showNewQuestionDialog = false
                editingQuestion = null
            },
            onSave = { prompt, options, correctIdx, category ->
                onSaveQuestion(editingQuestion?.id, prompt, options, correctIdx, category)
                showNewQuestionDialog = false
                editingQuestion = null
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Panel Administrador",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = if (isGlobalAdmin) "Vista global docente" else "Vista del dispositivo",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onExitAdmin,
                        modifier = Modifier.testTag("close_admin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Cerrar panel y bloquear"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showResetDialog = true },
                        modifier = Modifier.testTag("reset_data_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RestartAlt,
                            contentDescription = "Restablecer datos"
                        )
                    }
                    IconButton(
                        onClick = { showChangePinDialog = true },
                        modifier = Modifier.testTag("change_pin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Key,
                            contentDescription = "Cambiar PIN de administrador"
                        )
                    }
                    IconButton(
                        onClick = { showSignOutDialog = true },
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = "Cerrar sesión de Google"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 1) {
                FloatingActionButton(
                    onClick = { showNewQuestionDialog = true },
                    modifier = Modifier.testTag("add_question_fab")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Agregar nueva pregunta"
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Calificaciones") },
                    icon = { Icon(Icons.Filled.Assessment, contentDescription = null) },
                    modifier = Modifier.testTag("tab_grades")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Preguntas") },
                    icon = { Icon(Icons.Filled.Quiz, contentDescription = null) },
                    modifier = Modifier.testTag("tab_questions")
                )
            }

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                if (selectedTab == 0) {
                    SubmissionsTab(
                        submissionsState = submissionsState,
                        isGlobalAdmin = isGlobalAdmin,
                        searchQuery = searchQuery,
                        onSearchChanged = { searchQuery = it },
                        activeFilter = activeFilter,
                        onFilterChanged = { activeFilter = it },
                        onOpenSubmission = onOpenSubmission,
                        onDeleteSubmission = onDeleteSubmission
                    )
                } else {
                    QuestionsTab(
                        customQuestionsState = customQuestionsState,
                        timerSeconds = timerSeconds,
                        onSaveTimerSeconds = onSaveTimerSeconds,
                        onResetQuestions = onResetQuestions,
                        onEditQuestion = { editingQuestion = it },
                        onDeleteQuestion = onDeleteQuestion
                    )
                }
            }
        }
    }
}

@Composable
private fun SubmissionsTab(
    submissionsState: UiState<List<QuizSubmission>>,
    isGlobalAdmin: Boolean,
    searchQuery: String,
    onSearchChanged: (String) -> Unit,
    activeFilter: SubmissionFilter,
    onFilterChanged: (SubmissionFilter) -> Unit,
    onOpenSubmission: (String) -> Unit,
    onDeleteSubmission: (String) -> Unit
) {
    val quizColors = LocalQuizColors.current

    when (submissionsState) {
        is UiState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier
                    .padding(20.dp)
                    .widthIn(max = 600.dp)
            ) {
                Text(
                    text = submissionsState.message,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(18.dp)
                )
            }
        }
        is UiState.Success -> {
            val allSubmissions = submissionsState.data
            val completedList = allSubmissions.filter { it.status == QuizSubmission.STATUS_COMPLETED }
            val avgGrade = if (allSubmissions.isNotEmpty()) {
                allSubmissions.map { it.gradeScore }.average()
            } else 0.0

            val filtered = allSubmissions.filter { item ->
                val matchesSearch = searchQuery.isBlank() ||
                    item.studentInfo.contains(searchQuery, ignoreCase = true)
                val matchesFilter = when (activeFilter) {
                    SubmissionFilter.ALL -> true
                    SubmissionFilter.COMPLETED -> item.status == QuizSubmission.STATUS_COMPLETED
                    SubmissionFilter.IN_PROGRESS -> item.status == QuizSubmission.STATUS_IN_PROGRESS
                }
                matchesSearch && matchesFilter
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!isGlobalAdmin) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Para ver automáticamente las respuestas de todos los estudiantes que entren desde cualquier enlace, inicia sesión con Google usando belandrialfredo@gmail.com.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SummaryStatCard(
                            label = "Estudiantes",
                            value = "${allSubmissions.size}",
                            modifier = Modifier.weight(1f)
                        )
                        SummaryStatCard(
                            label = "Completados",
                            value = "${completedList.size}",
                            modifier = Modifier.weight(1f)
                        )
                        SummaryStatCard(
                            label = "Promedio",
                            value = String.format(Locale.US, "%.1f", avgGrade),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChanged,
                        placeholder = { Text("Buscar por grado, nombre o apellido...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_search_input")
                    )
                }

                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SubmissionFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = activeFilter == filter,
                                onClick = { onFilterChanged(filter) },
                                label = { Text(filter.label) }
                            )
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Assessment,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = "Aún no hay calificaciones",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Cuando un estudiante ingrese su grado, nombre y apellido y responda, su nota aparecerá aquí en vivo.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { submission ->
                        val isCompleted = submission.status == QuizSubmission.STATUS_COMPLETED
                        val dateText = submission.createdAt?.toDate()?.let {
                            SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(it)
                        } ?: "Ahora"

                        val scoreColor = when {
                            submission.gradeScore >= 7.0 -> quizColors.correct
                            submission.gradeScore >= 5.0 -> quizColors.gold
                            else -> quizColors.wrong
                        }
                        val scoreBg = when {
                            submission.gradeScore >= 7.0 -> quizColors.correctContainer
                            submission.gradeScore >= 5.0 -> quizColors.goldContainer
                            else -> quizColors.wrongContainer
                        }

                        Card(
                            onClick = { onOpenSubmission(submission.id) },
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("submission_card_${submission.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = submission.studentInfo,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            color = if (isCompleted) quizColors.correctContainer
                                            else MaterialTheme.colorScheme.primaryContainer,
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = if (isCompleted) "Completado" else "En curso...",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isCompleted) quizColors.onCorrectContainer
                                                else MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        if (submission.source == "web_link" || submission.id.startsWith("web_")) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = "Enlace web",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${submission.answeredCount}/${submission.totalQuestions} resp. · $dateText",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Surface(
                                    color = scoreBg,
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = String.format(Locale.US, "%.1f", submission.gradeScore),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = scoreColor
                                        )
                                        Text(
                                            text = "${submission.correctCount}/${submission.totalQuestions}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = scoreColor
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { onDeleteSubmission(submission.id) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Eliminar registro",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun QuestionsTab(
    customQuestionsState: UiState<List<QuizQuestion>>,
    timerSeconds: Int,
    onSaveTimerSeconds: (Int) -> Unit,
    onResetQuestions: () -> Unit,
    onEditQuestion: (QuizQuestion) -> Unit,
    onDeleteQuestion: (String) -> Unit
) {
    val customList = (customQuestionsState as? UiState.Success)?.data.orEmpty()
    val displayed = if (customList.isEmpty()) DefaultQuestions.list else customList

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TimerConfigCard(
                timerSeconds = timerSeconds,
                onSaveTimerSeconds = onSaveTimerSeconds
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${displayed.size} preguntas activas",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onResetQuestions,
                    modifier = Modifier.testTag("reset_questions_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier
                            .size(18.dp)
                            .padding(end = 4.dp)
                    )
                    Text("Restablecer")
                }
            }
        }

        items(displayed, key = { it.id }) { q ->
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = q.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        Row {
                            IconButton(
                                onClick = { onEditQuestion(q) },
                                modifier = Modifier.testTag("edit_question_${q.id}")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = "Editar pregunta")
                            }
                            IconButton(
                                onClick = { onDeleteQuestion(q.id) },
                                modifier = Modifier.testTag("delete_question_${q.id}")
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Eliminar pregunta")
                            }
                        }
                    }

                    Text(
                        text = q.prompt,
                        style = MaterialTheme.typography.titleMedium
                    )

                    q.options.forEachIndexed { idx, opt ->
                        val isCorrect = idx == q.correctIndex
                        Text(
                            text = "${listOf("A", "B", "C", "D").getOrElse(idx) { "$idx" }}. $opt" +
                                if (isCorrect) "  ✓ Correcta" else "",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isCorrect) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCorrect) LocalQuizColors.current.correct
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResetDataDialog(
    onDismiss: () -> Unit,
    onClearGrades: () -> Unit,
    onResetQuestions: () -> Unit,
    onResetAll: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restablecer datos") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Elige qué deseas restablecer:")
                OutlinedButton(
                    onClick = onClearGrades,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset_clear_grades_button")
                ) {
                    Text("Borrar todas las calificaciones")
                }
                OutlinedButton(
                    onClick = onResetQuestions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset_questions_only_button")
                ) {
                    Text("Restablecer preguntas originales")
                }
                Button(
                    onClick = onResetAll,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset_all_data_button")
                ) {
                    Text("Restablecer todo")
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun ChangePinDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cambiar PIN de Administrador") },
        text = {
            OutlinedTextField(
                value = pin,
                onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) pin = it },
                label = { Text("Nuevo PIN (4 dígitos)") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(pin) },
                enabled = pin.length == 4
            ) { Text("Guardar") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun QuestionEditorDialog(
    existing: QuizQuestion?,
    onDismiss: () -> Unit,
    onSave: (String, List<String>, Int, String) -> Unit
) {
    var prompt by remember { mutableStateOf(existing?.prompt ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: "General") }
    var opt0 by remember { mutableStateOf(existing?.options?.getOrNull(0) ?: "") }
    var opt1 by remember { mutableStateOf(existing?.options?.getOrNull(1) ?: "") }
    var opt2 by remember { mutableStateOf(existing?.options?.getOrNull(2) ?: "") }
    var opt3 by remember { mutableStateOf(existing?.options?.getOrNull(3) ?: "") }
    var correctIdx by remember { mutableIntStateOf(existing?.correctIndex ?: 0) }

    val canSave = prompt.trim().length >= 3 &&
        opt0.trim().isNotEmpty() &&
        opt1.trim().isNotEmpty() &&
        opt2.trim().isNotEmpty() &&
        opt3.trim().isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nueva Pregunta" else "Editar Pregunta") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it.take(60) },
                    label = { Text("Materia / Categoría") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it.take(300) },
                    label = { Text("Pregunta") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "4 opciones (marca la 1 correcta):",
                    style = MaterialTheme.typography.labelLarge
                )
                listOf(
                    opt0 to { v: String -> opt0 = v.take(150) },
                    opt1 to { v: String -> opt1 = v.take(150) },
                    opt2 to { v: String -> opt2 = v.take(150) },
                    opt3 to { v: String -> opt3 = v.take(150) }
                ).forEachIndexed { idx, (value, setter) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        RadioButton(
                            selected = correctIdx == idx,
                            onClick = { correctIdx = idx }
                        )
                        OutlinedTextField(
                            value = value,
                            onValueChange = setter,
                            label = { Text("Opción ${listOf("A", "B", "C", "D")[idx]}") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        prompt,
                        listOf(opt0, opt1, opt2, opt3),
                        correctIdx,
                        category
                    )
                },
                enabled = canSave
            ) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun TimerConfigCard(
    timerSeconds: Int,
    onSaveTimerSeconds: (Int) -> Unit
) {
    var minutesText by remember(timerSeconds) {
        mutableStateOf((timerSeconds / 60).toString())
    }
    var secondsText by remember(timerSeconds) {
        mutableStateOf((timerSeconds % 60).toString())
    }

    val statusText = if (timerSeconds > 0) {
        String.format(Locale.US, "Activo: %02d:%02d", timerSeconds / 60, timerSeconds % 60)
    } else {
        "Sin límite"
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Timer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Temporizador del examen",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Surface(
                    color = if (timerSeconds > 0) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (timerSeconds > 0) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    0 to "Sin límite",
                    60 to "1 min",
                    180 to "3 min",
                    300 to "5 min"
                ).forEach { (presetSec, label) ->
                    FilterChip(
                        selected = timerSeconds == presetSec,
                        onClick = { onSaveTimerSeconds(presetSec) },
                        label = { Text(label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { v -> minutesText = v.filter { it.isDigit() }.take(3) },
                    label = { Text("Minutos") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("timer_minutes_input")
                )
                OutlinedTextField(
                    value = secondsText,
                    onValueChange = { v -> secondsText = v.filter { it.isDigit() }.take(2) },
                    label = { Text("Segundos") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("timer_seconds_input")
                )
                Button(
                    onClick = {
                        val m = (minutesText.toIntOrNull() ?: 0).coerceIn(0, 240)
                        val s = (secondsText.toIntOrNull() ?: 0).coerceIn(0, 59)
                        onSaveTimerSeconds((m * 60 + s).coerceIn(0, 14400))
                    },
                    modifier = Modifier.testTag("save_timer_button")
                ) {
                    Text("Guardar")
                }
            }
        }
    }
}
