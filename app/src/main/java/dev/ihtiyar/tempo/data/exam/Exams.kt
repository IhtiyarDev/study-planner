package dev.ihtiyar.tempo.data.exam

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** One test inside an exam (e.g. "Türkçe", 30 questions). */
@Serializable
data class ExamSubject(val name: String, val questions: Int, val subjectId: String? = null)

/** A part of an exam (e.g. "Genel Yetenek"). [fields] limits it to score types (AYT: SAY, EA…); empty = always. */
@Serializable
data class ExamSection(val name: String, val subjects: List<ExamSubject>, val fields: List<String> = emptyList())

/** An exam template: built-in (editable, resettable) or the user's own. */
@Serializable
data class ExamTemplate(
    val id: String,
    val name: String,
    val short: String,
    val color: Long,
    /** Wrong answers that cancel one correct answer; 0 = wrong answers don't count. */
    val penalty: Double,
    val sections: List<ExamSection>,
    /** Score types to choose from (AYT: SAY, EA, SÖZ, DİL); empty = none. */
    val fields: List<String> = emptyList(),
    /** Levels for score estimate (KPSS: Lisans, Önlisans, Ortaöğretim). */
    val levels: List<String> = emptyList(),
    val builtIn: Boolean = false,
) {
    fun sectionsFor(field: String?) = sections.filter { it.fields.isEmpty() || field == null || field in it.fields }
}

/** Correct / wrong answers of one test in a saved exam. */
@Serializable
data class ExamResult(val section: String, val subject: String, val questions: Int, val correct: Int?, val wrong: Int?) {
    /** null = test not taken (left completely empty) → not counted as zero. */
    fun net(penalty: Double): Double? = if (correct == null && wrong == null) null
    else (correct ?: 0) - (if (penalty > 0) (wrong ?: 0) / penalty else 0.0)
    val blank get() = questions - (correct ?: 0) - (wrong ?: 0)
}

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
fun encodeResults(l: List<ExamResult>) = json.encodeToString(ListSerializer(ExamResult.serializer()), l)
fun decodeResults(s: String?): List<ExamResult> = s?.let { runCatching { json.decodeFromString(ListSerializer(ExamResult.serializer()), it) }.getOrNull() }.orEmpty()
fun encodeTemplate(t: ExamTemplate) = json.encodeToString(ExamTemplate.serializer(), t)
fun decodeTemplate(s: String): ExamTemplate? = runCatching { json.decodeFromString(ExamTemplate.serializer(), s) }.getOrNull()

/** Turkey's major exams, as of 2026 (question counts can be edited by the user). */
object ExamPresets {
    private fun s(n: String, q: Int, id: String? = null) = ExamSubject(n, q, id)
    val all: List<ExamTemplate> = listOf(
        ExamTemplate(
            "kpss_gygk", "KPSS GY-GK", "KPSS", 0xFF2B4AD6, 4.0,
            listOf(
                ExamSection("Genel Yetenek", listOf(s("Türkçe", 30, "kpss"), s("Matematik", 30, "kpss"))),
                ExamSection("Genel Kültür", listOf(s("Tarih", 27, "kpss"), s("Coğrafya", 18, "kpss"), s("Vatandaşlık", 9, "kpss"), s("Güncel", 6, "kpss"))),
            ),
            levels = listOf("Lisans (P3)", "Önlisans (P93)", "Ortaöğretim (P94)"), builtIn = true,
        ),
        ExamTemplate("kpss_eb", "KPSS Eğitim Bilimleri", "EB", 0xFF2B4AD6, 4.0, listOf(
            ExamSection("Eğitim Bilimleri", listOf(s("Eğitim Psikolojisi", 16), s("Gelişim Psikolojisi", 12), s("Öğretim Yöntem ve Teknikleri", 16), s("Program Geliştirme", 12), s("Ölçme ve Değerlendirme", 14), s("Rehberlik", 10))),
        ), builtIn = true),
        ExamTemplate("tyt", "TYT", "TYT", 0xFF0E7C66, 4.0, listOf(
            ExamSection("Türkçe", listOf(s("Türkçe", 40))),
            ExamSection("Sosyal Bilimler", listOf(s("Tarih", 5), s("Coğrafya", 5), s("Felsefe", 5), s("Din Kültürü", 5))),
            ExamSection("Temel Matematik", listOf(s("Matematik", 40))),
            ExamSection("Fen Bilimleri", listOf(s("Fizik", 7), s("Kimya", 7), s("Biyoloji", 6))),
        ), builtIn = true),
        ExamTemplate("ayt", "AYT", "AYT", 0xFF6D3FC0, 4.0, listOf(
            ExamSection("Matematik", listOf(s("Matematik", 40)), listOf("SAY", "EA")),
            ExamSection("Fen Bilimleri", listOf(s("Fizik", 14), s("Kimya", 13), s("Biyoloji", 13)), listOf("SAY")),
            ExamSection("Edebiyat - Sosyal 1", listOf(s("Türk Dili ve Edebiyatı", 24), s("Tarih-1", 10), s("Coğrafya-1", 6)), listOf("EA", "SÖZ")),
            ExamSection("Sosyal Bilimler 2", listOf(s("Tarih-2", 11), s("Coğrafya-2", 11), s("Felsefe Grubu", 12), s("Din Kültürü", 6)), listOf("SÖZ")),
        ), fields = listOf("SAY", "EA", "SÖZ"), builtIn = true),
        ExamTemplate("ydt", "YKS-DİL (YDT)", "YDT", 0xFF475569, 4.0, listOf(ExamSection("Yabancı Dil", listOf(s("Yabancı Dil", 80)))), builtIn = true),
        ExamTemplate("lgs", "LGS", "LGS", 0xFFB45309, 3.0, listOf(
            ExamSection("Sözel", listOf(s("Türkçe", 20), s("T.C. İnkılap Tarihi", 10), s("Din Kültürü", 10), s("Yabancı Dil", 10))),
            ExamSection("Sayısal", listOf(s("Matematik", 20), s("Fen Bilimleri", 20))),
        ), builtIn = true),
        ExamTemplate("ales", "ALES", "ALES", 0xFFBE185D, 4.0, listOf(
            ExamSection("Sayısal", listOf(s("Sayısal", 50))), ExamSection("Sözel", listOf(s("Sözel", 50))),
        ), builtIn = true),
        ExamTemplate("dgs", "DGS", "DGS", 0xFF0891B2, 4.0, listOf(
            ExamSection("Sayısal", listOf(s("Sayısal", 50))), ExamSection("Sözel", listOf(s("Sözel", 50))),
        ), builtIn = true),
        ExamTemplate("yds", "YDS", "YDS", 0xFF475569, 0.0, listOf(ExamSection("Yabancı Dil", listOf(s("Yabancı Dil", 80)))), builtIn = true),
        ExamTemplate("msu", "MSÜ", "MSÜ", 0xFF15803D, 4.0, listOf(
            ExamSection("Türkçe", listOf(s("Türkçe", 30))),
            ExamSection("Sosyal Bilimler", listOf(s("Tarih", 7), s("Coğrafya", 7), s("Felsefe", 6))),
            ExamSection("Temel Matematik", listOf(s("Matematik", 30))),
            ExamSection("Fen Bilimleri", listOf(s("Fizik", 7), s("Kimya", 7), s("Biyoloji", 6))),
        ), builtIn = true),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }

    /**
     * Rough score estimate from total net (not ÖSYM's formula, which changes every year).
     * Returns null when no estimate is offered for this exam.
     */
    fun estimate(templateId: String?, net: Double, level: String?): Double? = when (templateId) {
        "kpss_gygk" -> when {
            level?.startsWith("Önlisans") == true -> 44.0 + net * 0.47
            level?.startsWith("Ortaöğretim") == true -> 46.0 + net * 0.45
            else -> 41.5 + net * 0.49
        }.coerceAtMost(100.0)
        "tyt" -> (100 + net * 3.3).coerceAtMost(500.0)
        "lgs" -> (net / 90.0 * 500).coerceAtMost(500.0)
        else -> null
    }
}
