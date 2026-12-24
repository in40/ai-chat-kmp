package com.in40.aichat.kmp.shared.automation

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Исполнитель автоматизации: шаги строго по порядку, состояние — в [vars].
 * Ошибка шага останавливает прогон (в логе видно, где). Инструменты и LLM
 * внедряются колбэками, чтобы исполнитель не зависел от контроллеров.
 */
class AutomationExecutor(
    private val toolCall: suspend (name: String, argsJson: String) -> String,
    private val llmCall: suspend (system: String, prompt: String) -> String,
    private val onProgress: (String) -> Unit,
) {
    sealed interface Result {
        data class Html(val title: String, val html: String, val dataJson: String, val md: String, val log: List<String>) : Result
        data class Text(val text: String, val log: List<String>) : Result
        data class Failed(val stepId: String, val message: String, val log: List<String>) : Result
    }

    suspend fun run(plan: AutomationPlan, inputs: Map<String, String>, extraVars: Map<String, String> = emptyMap()): Result {
        val vars = LinkedHashMap<String, String>()
        plan.params.forEach { p -> vars[p.name] = inputs[p.name]?.takeIf { it.isNotBlank() } ?: p.default }
        vars += extraVars
        val log = mutableListOf<String>()

        for ((n, step) in plan.steps.withIndex()) {
            val tag = "Шаг ${n + 1}/${plan.steps.size}"
            try {
                when (step) {
                    is AutoStep.Tool -> {
                        onProgress("$tag: ${step.tool}…")
                        val args = buildJsonObject {
                            step.args.forEach { (k, v) -> put(k, TemplateResolver.resolve(v, vars, ::extractFrom)) }
                        }
                        val out = toolCall(step.tool, args.toString())
                        if (out.startsWith("EPA HTTP") || out.startsWith("Ошибка") || out.contains("не указан")) {
                            return Result.Failed(step.id, out.take(300), log)
                        }
                        vars[step.id] = out
                        com.in40.aichat.kmp.shared.util.AppLog.add("auto ${step.tool} → ${out.take(200)}")
                        log += "$tag ${step.tool}: ${out.length} символов"
                    }
                    is AutoStep.Llm -> {
                        onProgress("$tag: анализ (модель)…")
                        val out = llmCall("Отвечай кратко и по делу, без пояснений.", TemplateResolver.resolve(step.prompt, vars, ::extractFrom))
                        vars[step.id] = out
                        log += "$tag llm: ${out.length} символов"
                    }
                    is AutoStep.Dashboard -> {
                        // Данные раскладывает приложение; модель (если задана) — только вывод.
                        val sections = step.sections.map {
                            it.title to TemplateResolver.resolve(it.from, vars, ::extractFrom)
                        }
                        val summary = step.summary.takeIf { it.isNotBlank() }?.let {
                            onProgress("$tag: формулирую вывод (модель)…")
                            llmCall("Сформулируй 2-3 коротких вывода для клиентского менеджера. Пиши без markdown.",
                                    TemplateResolver.resolve(it, vars, ::extractFrom))
                        }.orEmpty()
                        onProgress("$tag: собираю HTML…")
                        val html = DashboardHtml.render(plan.title, sections, summary)
                        log += "$tag dashboard: ${'$'}{sections.size} секций"
                        return Result.Html(plan.title, html, sections.joinToString("\n") { (t, v) -> "## $t\n$v" },
                            DashboardHtml.renderMarkdown(plan.title, sections, summary), log)
                    }
                }
            } catch (e: Exception) {
                log += "$tag ${step.id}: СБОЙ ${e.javaClass.simpleName}: ${e.message}"
                return Result.Failed(step.id, e.message ?: e.javaClass.simpleName, log)
            }
        }
        // Финального дашборда не было — отдаём последний текстовый/инструментальный шаг.
        return Result.Text(vars.values.lastOrNull().orEmpty(), log)
    }

    /** {step.key} — рекурсивный поиск ключа в JSON-ответе шага. */
    private fun extractFrom(stepJson: String, key: String): String? = TemplateResolver.extract(stepJson, key)
}
