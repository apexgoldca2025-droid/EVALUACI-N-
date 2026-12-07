package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.QuizQuestion
import com.example.ui.components.QuizWatermarkBackground
import com.example.ui.theme.LocalQuizColors
import java.util.Locale

@Composable
fun QuizActiveScreen(
    studentName: String,
    question: QuizQuestion,
    questionIndex: Int,
    totalQuestions: Int,
    selectedOptionIndex: Int?,
    activeTimerSeconds: Int = 0,
    remainingSeconds: Int = 0,
    showTimeUpNotice: Boolean = false,
    onSelectOption: (Int) -> Unit,
    onAcknowledgeTimeUp: () -> Unit = {},
    onExitToRegistration: () -> Unit
) {
    var showExitDialog by remember { mutableStateOf(false) }
    val quizColors = LocalQuizColors.current

    BackHandler {
        if (!showTimeUpNotice) {
            showExitDialog = true
        }
    }

    if (showTimeUpNotice) {
        AlertDialog(
            onDismissRequest = {},
            icon = {
                Icon(
                    imageVector = Icons.Filled.Timer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = { Text("¡Se acabó el tiempo!") },
            text = {
                Text("Se acabó el tiempo del examen. El quiz se cerró y tus datos, respuestas y nota quedaron guardados.")
            },
            confirmButton = {
                Button(
                    onClick = onAcknowledgeTimeUp,
                    modifier = Modifier.testTag("time_up_confirm_button")
                ) {
                    Text("Ver nota")
                }
            }
        )
    }

    if (showExitDialog && !showTimeUpNotice) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("¿Salir del quiz?") },
            text = { Text("Tu progreso actual quedará guardado en el panel del profesor.") },
            confirmButton = {
                TextButton(onClick = {
                    showExitDialog = false
                    onExitToRegistration()
                }) {
                    Text("Salir")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) {
                    Text("Continuar")
                }
            }
        )
    }

    val progressTarget = if (totalQuestions > 0) {
        (questionIndex + if (selectedOptionIndex != null) 1 else 0).toFloat() / totalQuestions.toFloat()
    } else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget.coerceIn(0f, 1f),
        animationSpec = tween(300),
        label = "quiz_progress"
    )

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            QuizWatermarkBackground()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Header: student pill & question counter
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = studentName,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.size(8.dp))

                    if (activeTimerSeconds > 0) {
                        val isLowTime = remainingSeconds <= 30
                        val mins = remainingSeconds / 60
                        val secs = remainingSeconds % 60
                        Surface(
                            color = if (isLowTime) MaterialTheme.colorScheme.errorContainer
                            else MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("quiz_timer_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Timer,
                                    contentDescription = "Tiempo restante",
                                    tint = if (isLowTime) MaterialTheme.colorScheme.onErrorContainer
                                    else MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = String.format(Locale.US, "%02d:%02d", mins, secs),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isLowTime) MaterialTheme.colorScheme.onErrorContainer
                                    else MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                        Spacer(modifier = Modifier.size(6.dp))
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "${questionIndex + 1} / $totalQuestions",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    strokeCap = StrokeCap.Round,
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                AnimatedContent(
                    targetState = questionIndex to question,
                    transitionSpec = {
                        (slideInHorizontally { it / 3 } + fadeIn(tween(240)))
                            .togetherWith(slideOutHorizontally { -it / 3 } + fadeOut(tween(180)))
                    },
                    label = "question_transition"
                ) { (idx, currentQ) ->
                    Column(
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Card(
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = Color.Transparent
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(22.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = currentQ.category.uppercase(Locale.getDefault()),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }

                                Text(
                                    text = "Pregunta ${idx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                Text(
                                    text = currentQ.prompt,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        val letters = listOf("A", "B", "C", "D")
                        currentQ.options.forEachIndexed { optionIndex, optionText ->
                            val isSelected = selectedOptionIndex == optionIndex
                            val isCorrect = optionIndex == currentQ.correctIndex

                            val containerColor by animateColorAsState(
                                targetValue = when {
                                    isSelected && isCorrect -> quizColors.correctContainer
                                    isSelected && !isCorrect -> quizColors.wrongContainer
                                    else -> MaterialTheme.colorScheme.surface
                                },
                                animationSpec = tween(180),
                                label = "option_bg_$optionIndex"
                            )

                            val borderColor by animateColorAsState(
                                targetValue = when {
                                    isSelected && isCorrect -> quizColors.correct
                                    isSelected && !isCorrect -> quizColors.wrong
                                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                                },
                                animationSpec = tween(180),
                                label = "option_border_$optionIndex"
                            )

                            val textColor = when {
                                isSelected && isCorrect -> quizColors.onCorrectContainer
                                isSelected && !isCorrect -> quizColors.onWrongContainer
                                else -> MaterialTheme.colorScheme.onSurface
                            }

                            val badgeColor = when {
                                isSelected && isCorrect -> quizColors.correct
                                isSelected && !isCorrect -> quizColors.wrong
                                else -> MaterialTheme.colorScheme.primaryContainer
                            }

                            val badgeTextColor = when {
                                isSelected -> MaterialTheme.colorScheme.onPrimary
                                else -> MaterialTheme.colorScheme.onPrimaryContainer
                            }

                            Surface(
                                onClick = { onSelectOption(optionIndex) },
                                enabled = selectedOptionIndex == null && !showTimeUpNotice,
                                shape = RoundedCornerShape(18.dp),
                                color = containerColor,
                                border = BorderStroke(
                                    width = if (isSelected) 2.5.dp else 1.2.dp,
                                    color = borderColor
                                ),
                                tonalElevation = if (isSelected) 4.dp else 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quiz_option_$optionIndex")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(badgeColor),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = letters.getOrElse(optionIndex) { "${optionIndex + 1}" },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeTextColor
                                        )
                                    }

                                    Text(
                                        text = optionText,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = textColor,
                                        modifier = Modifier.weight(1f)
                                    )

                                    if (isSelected) {
                                        Icon(
                                            imageVector = if (isCorrect) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
                                            contentDescription = if (isCorrect) "Respuesta correcta" else "Respuesta incorrecta",
                                            tint = if (isCorrect) quizColors.correct else quizColors.wrong,
                                            modifier = Modifier.size(26.dp)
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
}

@Composable
fun QuizCompletedScreen(
    studentName: String,
    correctCount: Int,
    totalQuestions: Int,
    gradeScore: Double,
    endedByTimeout: Boolean = false,
    isServerSynced: Boolean = true,
    isRetryingSync: Boolean = false,
    onRetrySync: () -> Unit = {},
    onFinishForNextStudent: () -> Unit
) {
    val quizColors = LocalQuizColors.current

    BackHandler {
        onFinishForNextStudent()
    }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentAlignment = Alignment.Center
        ) {
            QuizWatermarkBackground()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(if (endedByTimeout) MaterialTheme.colorScheme.errorContainer else quizColors.goldContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (endedByTimeout) Icons.Filled.Timer else Icons.Filled.EmojiEvents,
                        contentDescription = if (endedByTimeout) "Se acabó el tiempo" else "Quiz completado",
                        tint = if (endedByTimeout) MaterialTheme.colorScheme.error else quizColors.gold,
                        modifier = Modifier.size(48.dp)
                    )
                }

                Text(
                    text = if (endedByTimeout) "¡Se acabó el tiempo!" else "¡Quiz Completado!",
                    style = MaterialTheme.typography.displaySmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Text(
                    text = studentName,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.primary
                )

                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "TU CALIFICACIÓN",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f / 10", gradeScore),
                            style = MaterialTheme.typography.displaySmall,
                            color = if (gradeScore >= 6.0) quizColors.correct else quizColors.wrong
                        )
                        Text(
                            text = "$correctCount de $totalQuestions respuestas correctas",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            color = if (isServerSynced) quizColors.correctContainer
                            else MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = if (isServerSynced) {
                                    "Tus respuestas y nota quedaron guardadas en el servidor"
                                } else {
                                    "No se pudo confirmar el guardado en el servidor"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isServerSynced) quizColors.onCorrectContainer
                                else MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                        if (!isServerSynced) {
                            TextButton(
                                onClick = onRetrySync,
                                enabled = !isRetryingSync,
                                modifier = Modifier.testTag("retry_sync_button")
                            ) {
                                Text(if (isRetryingSync) "Guardando..." else "Reintentar guardar en servidor")
                            }
                        }
                    }
                }

                Button(
                    onClick = onFinishForNextStudent,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("next_student_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Text(
                        text = "Nuevo Estudiante",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}
