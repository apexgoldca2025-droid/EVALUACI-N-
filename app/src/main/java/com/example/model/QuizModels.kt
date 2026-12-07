package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class AnswerRecord(
    val questionId: String = "",
    val questionText: String = "",
    val selectedIndex: Int = 0,
    val selectedText: String = "",
    val correctIndex: Int = 0,
    val correctText: String = "",
    val correct: Boolean = false
) {
    fun toMap(): Map<String, Any> = mapOf(
        "questionId" to questionId,
        "questionText" to questionText,
        "selectedIndex" to selectedIndex,
        "selectedText" to selectedText,
        "correctIndex" to correctIndex,
        "correctText" to correctText,
        "correct" to correct
    )
}

@Keep
@IgnoreExtraProperties
data class QuizSubmission(
    @DocumentId val id: String = "",
    val userId: String = "",
    val studentInfo: String = "",
    val status: String = STATUS_IN_PROGRESS,
    val totalQuestions: Long = 0L,
    val answeredCount: Long = 0L,
    val correctCount: Long = 0L,
    val gradeScore: Double = 0.0,
    val answers: List<AnswerRecord> = emptyList(),
    val source: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val STATUS_IN_PROGRESS = "in_progress"
        const val STATUS_COMPLETED = "completed"
    }
}

@Keep
@IgnoreExtraProperties
data class QuizQuestion(
    @DocumentId val id: String = "",
    val prompt: String = "",
    val options: List<String> = emptyList(),
    val correctIndex: Int = 0,
    val category: String = "General",
    val orderIndex: Int = 0,
    val published: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminConfig(
    @DocumentId val id: String = "",
    val pinHash: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class QuizSettings(
    @DocumentId val id: String = "",
    val timerSeconds: Int = 0,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
