package com.tvquizlock.mvp.data

/** One remote-friendly multiple-choice question. All MVP questions have exactly 4 options. */
data class Question(
    val id: String,
    val city: String,          // beijing | guangzhou
    val grade: Int,            // 1..6
    val subject: String,       // chinese | math | english
    val knowledgePoint: String,
    val stem: String,
    val options: List<String>, // size == 4
    val answerIndex: Int,      // 0..3
    val explanation: String,
    val difficulty: Int        // 1 easy, 2 medium, 3 hard
)
