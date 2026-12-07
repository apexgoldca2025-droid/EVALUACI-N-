package com.example.model

object DefaultQuestions {
    val list: List<QuizQuestion> = listOf(
        QuizQuestion(
            id = "def_q1",
            prompt = "¿Cuál es el planeta más cercano al Sol en el sistema solar?",
            options = listOf(
                "Venus",
                "Mercurio",
                "Marte",
                "Plutón"
            ),
            correctIndex = 1,
            category = "Ciencias",
            orderIndex = 0
        ),
        QuizQuestion(
            id = "def_q2",
            prompt = "¿En qué año llegó Cristóbal Colón por primera vez a América?",
            options = listOf(
                "1492",
                "1498",
                "1482",
                "1502"
            ),
            correctIndex = 0,
            category = "Historia",
            orderIndex = 1
        ),
        QuizQuestion(
            id = "def_q3",
            prompt = "¿Cuál es el resultado exacto de multiplicar 12 × 8?",
            options = listOf(
                "86",
                "94",
                "96",
                "98"
            ),
            correctIndex = 2,
            category = "Matemáticas",
            orderIndex = 2
        ),
        QuizQuestion(
            id = "def_q4",
            prompt = "¿Cuál es el río más largo y caudaloso de América del Sur?",
            options = listOf(
                "Río Orinoco",
                "Río Paraná",
                "Río Magdalena",
                "Río Amazonas"
            ),
            correctIndex = 3,
            category = "Geografía",
            orderIndex = 3
        )
    )
}
