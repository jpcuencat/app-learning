package com.example.ai

import android.util.Log
import com.example.model.ConversationTurn
import com.example.model.EvaluationOutcome
import com.example.model.EvaluationSource
import com.example.model.TurnFeedback
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiTutorService"

interface OnlineTutorService {
    /** False when the AI backend is not configured (e.g. no google-services.json). */
    val isAvailable: Boolean get() = true

    suspend fun evaluateResponse(
        lessonTitle: String,
        sceneGoal: String,
        turn: ConversationTurn,
        userAnswer: String
    ): Result<TurnFeedback>

    /**
     * Free role-play after the scripted turns. With an empty [history] it returns the
     * partner's opening line; otherwise it replies to the learner's last message and adds a
     * short coaching tip.
     */
    suspend fun continueConversation(
        sceneGoalEs: String,
        partnerRoleEs: String,
        history: List<FreeTalkMessage>
    ): Result<FreeTalkReply>
}

data class FreeTalkMessage(val fromLearner: Boolean, val textEn: String)

data class FreeTalkReply(
    val replyEn: String,
    /** Spanish coaching tip about the learner's last message (empty for the opener). */
    val tipEs: String,
    /** A more natural way to say the learner's last message, if it could be improved. */
    val betterPhrasingEn: String?
)

class GeminiTutorService(
    /** Whether a FirebaseApp exists in this process; without it every call fails. */
    override val isAvailable: Boolean = true
) : OnlineTutorService {

    private val evaluationSchema = Schema.obj(
        properties = mapOf(
            "outcome" to Schema.enumeration(
                values = listOf("PASSED", "REVIEW_ANSWER", "RETRY"),
                description = "PASSED if the learner accomplished the communicative task politely and intelligibly in English; REVIEW_ANSWER if mostly understandable but missing politeness or a key detail; RETRY if off-topic, in Spanish, or unclear."
            ),
            "explanationEs" to Schema.string(
                description = "Clear, encouraging explanation in Spanish (2-3 short sentences) explaining why the learner's English phrase works or what should be adjusted."
            ),
            "reusableTipEs" to Schema.string(
                description = "Short reusable tip in Spanish showing how to reuse the expression in other daily situations."
            ),
            "modelExampleEn" to Schema.string(
                description = "Natural everyday English example sentence that fulfills this turn."
            )
        )
    )

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = evaluationSchema
            }
        )
    }

    private val freeTalkSchema = Schema.obj(
        properties = mapOf(
            "replyEn" to Schema.string(description = "Your next line in the role-play, in simple natural English (max 2 short sentences), staying in character and ending with something the learner can answer."),
            "tipEs" to Schema.string(description = "One short, encouraging coaching tip in Spanish about the learner's last message. Empty string if there is no learner message yet."),
            "betterPhrasingEn" to Schema.string(description = "A more natural English version of the learner's last message, or an empty string if it was already natural or there is no learner message.")
        )
    )

    private val freeTalkModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = freeTalkSchema
            }
        )
    }

    override suspend fun continueConversation(
        sceneGoalEs: String,
        partnerRoleEs: String,
        history: List<FreeTalkMessage>
    ): Result<FreeTalkReply> {
        val prompt = buildString {
            appendLine("Estás haciendo un role-play para practicar inglés cotidiano con un hispanohablante (nivel A1-B1).")
            appendLine("Tu personaje: $partnerRoleEs, en Nueva York.")
            appendLine("Situación: $sceneGoalEs. El estudiante ya completó la parte guiada; ahora conversen libremente sobre la misma escena.")
            appendLine("Usa frases cortas y claras. No cambies de tema. No uses español en replyEn.")
            appendLine()
            if (history.isEmpty()) {
                appendLine("Empieza tú con una pregunta natural que continúe la escena.")
            } else {
                appendLine("Conversación hasta ahora:")
                history.forEach { m -> appendLine((if (m.fromLearner) "Estudiante: " else "Tú: ") + m.textEn) }
                appendLine()
                appendLine("Responde al último mensaje del estudiante y da un consejo breve en español.")
            }
        }
        return try {
            val response = withTimeout(30_000L) { freeTalkModel.generateContent(prompt) }
            val json = JSONObject(response.text ?: return Result.failure(IllegalStateException("Respuesta vacía")))
            Result.success(
                FreeTalkReply(
                    replyEn = json.optString("replyEn").ifBlank { return Result.failure(IllegalStateException("Sin respuesta")) },
                    tipEs = json.optString("tipEs"),
                    betterPhrasingEn = json.optString("betterPhrasingEn").takeIf { it.isNotBlank() }
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Free talk timed out", e)
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Free talk failed", e)
            Result.failure(e)
        }
    }

    override suspend fun evaluateResponse(
        lessonTitle: String,
        sceneGoal: String,
        turn: ConversationTurn,
        userAnswer: String
    ): Result<TurnFeedback> {
        val prompt = buildString {
            appendLine("Eres un tutor amable de inglés cotidiano para hispanohablantes.")
            appendLine("Lección: $lessonTitle")
            appendLine("Objetivo de la escena: $sceneGoal")
            appendLine("Lo que dijo la otra persona (inglés): \"${turn.partnerLineEn}\"")
            appendLine("Tarea del estudiante (español): \"${turn.taskInstructionEs}\"")
            appendLine("Frase modelo de referencia: \"${turn.modelExampleEn}\"")
            appendLine("Respuesta del estudiante: \"$userAnswer\"")
            appendLine()
            appendLine("Evalúa si el estudiante cumplió el objetivo del turno en inglés.")
            appendLine("Sé flexible con variaciones naturales de inglés cotidiano, pero exige que responda en inglés y cumpla la intención del turno.")
            appendLine("Responde en español claro, cercano y breve siguiendo el esquema JSON.")
        }

        return try {
            val response = withTimeout(45_000L) {
                model.generateContent(prompt)
            }
            val jsonText = response.text
                ?: return Result.failure(IllegalStateException("El tutor devolvió una respuesta vacía."))
            val json = JSONObject(jsonText)
            val outcomeStr = json.optString("outcome", "REVIEW_ANSWER")
            val outcome = when (outcomeStr) {
                "PASSED" -> EvaluationOutcome.PASSED
                "RETRY" -> EvaluationOutcome.RETRY
                else -> EvaluationOutcome.REVIEW_ANSWER
            }
            val explanation = json.optString("explanationEs", turn.defaultSuccessExplanationEs)
            val reusableTip = json.optString("reusableTipEs", turn.reusableTipEs)
            val modelExample = json.optString("modelExampleEn", turn.modelExampleEn)

            Result.success(
                TurnFeedback(
                    outcome = outcome,
                    explanationEs = explanation,
                    reusableTipEs = reusableTip,
                    modelExampleEn = modelExample,
                    evaluatedText = userAnswer,
                    source = EvaluationSource.AI_TUTOR
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI tutor evaluation timed out", e)
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI tutor evaluation failed", e)
            Result.failure(e)
        }
    }
}
