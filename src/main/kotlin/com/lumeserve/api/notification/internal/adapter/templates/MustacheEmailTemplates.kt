package com.lumeserve.api.notification.internal.adapter.templates

import com.lumeserve.api.notification.internal.core.application.port.EmailTemplates
import com.lumeserve.api.notification.internal.core.application.port.Rendered
import com.lumeserve.api.notification.internal.core.domain.EmailKind
import com.lumeserve.api.shared.Language
import com.samskivert.mustache.Mustache
import com.samskivert.mustache.Template
import org.springframework.stereotype.Component

@Component
class MustacheEmailTemplates : EmailTemplates {
    private val templates: Map<Pair<EmailKind, Language>, Templates> =
        EmailKind.entries
            .flatMap { kind -> Language.entries.map { language -> kind to language } }
            .associateWith { (kind, language) -> load("${kind.key}.${language.key}") }

    override fun render(
        kind: EmailKind,
        language: Language,
        values: Map<String, String>,
    ): Rendered {
        val template = templates.getValue(kind to language)
        return Rendered(
            subject = template.subject.execute(values),
            html = template.html.execute(values),
            text = template.text.execute(values),
        )
    }

    private fun load(name: String): Templates =
        Templates(
            subject = text.compile(read("$name.subject")),
            html = html.compile(read("$name.html")),
            text = text.compile(read("$name.txt")),
        )

    private fun read(file: String): String =
        checkNotNull(javaClass.getResource(file)) {
            "No email template $file: build them with pnpm --dir emails build"
        }.readText()

    private class Templates(
        val subject: Template,
        val html: Template,
        val text: Template,
    )

    private companion object {
        val html: Mustache.Compiler = Mustache.compiler()
        val text: Mustache.Compiler = Mustache.compiler().escapeHTML(false)
    }
}
