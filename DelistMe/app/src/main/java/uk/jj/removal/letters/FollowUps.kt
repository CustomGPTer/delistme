// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.letters

import uk.jj.removal.data.*
import uk.jj.removal.letters.Letters.clean
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Letters that come after the first one, and what each one records on the timeline. */
enum class Follow(val act: Act) { CHASE(Act.CHASED), ID(Act.ID_ANSWER), FORM(Act.FORM_ANSWER), INFO(Act.INFO_SENT), REFUSED(Act.PUSHED), COMPLAINT(Act.COMPLAINED), REGULATOR(Act.REGULATOR) }

fun Rules.Step.follow() = when (this) { Rules.Step.CHASE -> Follow.CHASE; Rules.Step.PUSH -> Follow.REFUSED; Rules.Step.COMPLAIN -> Follow.COMPLAINT; Rules.Step.REGULATOR -> Follow.REGULATOR; else -> null }

/** The public body that deals with complaints, for the country whose law applies. */
data class Regulator(val country: String, val name: String, val page: String, val lang: String)

object Regulators {
    private val ALL = listOf(
        Regulator("GB", "Information Commissioner’s Office (ICO)", "https://ico.org.uk/make-a-complaint/data-protection-complaints/data-protection-complaints/", "en"),
        Regulator("DE", "Datenschutzaufsicht des Bundeslandes", "https://www.bfdi.bund.de/EN/Service/Anschriften/Laender/Laender-node.html", "de"),
        Regulator("AT", "Österreichische Datenschutzbehörde", "https://www.dsb.gv.at/", "de"),
        Regulator("FR", "CNIL", "https://www.cnil.fr/fr/plaintes", "fr"),
        Regulator("BE", "Autorité de protection des données", "https://www.dataprotectionauthority.be/citizen/actions/lodge-a-complaint", "fr"),
        Regulator("IT", "Garante per la protezione dei dati personali", "https://www.garanteprivacy.it/it/diritti/come-agire-per-tutelare-i-tuoi-dati-personali/reclamo", "it"),
        Regulator("ES", "Agencia Española de Protección de Datos", "https://www.aepd.es/preguntas-frecuentes/13-reclamaciones-ante-aepd-y-ante-otros-organismos-competentes/FAQ-1301-como-puedo-interponer-una-reclamacion-si-han-vulnerado-mis-datos-de-caracter-personal", "es"),
        Regulator("NL", "Autoriteit Persoonsgegevens", "https://autoriteitpersoonsgegevens.nl/", "en"),
        Regulator("SE", "Integritetsskyddsmyndigheten (IMY)", "https://www.imy.se/en/complaint", "en"),
    )
    /** For countries without an entry of their own: the EU's list of every authority. */
    private val OTHER = Regulator("", "National data protection authority", "https://www.edpb.europa.eu/contact/file-a-complaint_en", "en")

    fun of(f: Firm, p: Profile): Regulator {
        val c = if (f.uk(p)) "GB" else f.countries.firstOrNull { it != "*" } ?: p.countries.sorted().firstOrNull { c -> ALL.any { it.country == c } }
        return ALL.firstOrNull { it.country == c } ?: OTHER
    }
}

object FollowUps {
    /** Marks where the copy of the first letter begins. */
    const val COPY = "\n\n---- "
    /** [english] shows the user what a letter in another language says. */
    fun write(kind: Follow, f: Firm, p: Profile, r: Request, share: Set<Detail> = emptySet(), english: Boolean = false): Letter {
        val reg = Regulators.of(f, p); val lang = if (english) "en" else if (kind == Follow.REGULATOR) reg.lang else f.lang
        val t = TEXTS[lang] ?: TEXTS.getValue("en"); val uk = f.uk(p); val (greeting, close, euLaw) = Letters.frame(lang); val law = if (uk) "UK GDPR" else euLaw
        fun LocalDate.said(): String = format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(if (lang == "en") Locale.UK else Locale.forLanguageTag(lang)))
        val events = r.events.filter { it.act in t.acts }.joinToString("\n") { "- ${it.day.said()}: ${t.acts.getValue(it.act)}" }
        val said = when (kind) {
            Follow.CHASE -> t.chase; Follow.ID -> t.id; Follow.FORM -> t.form; Follow.INFO -> t.info; Follow.REFUSED -> t.refused
            Follow.COMPLAINT -> COMPLAINT; Follow.REGULATOR -> if (uk) ICO else t.regulator
        }
        val body = buildString {
            append(if (kind == Follow.REGULATOR) t.regulatorGreeting else greeting).append("\n\n")
            append(said.second.replace("{firm}", f.name.clean()).replace("{contact}", f.email ?: f.form.orEmpty()).replace("{law}", law).replace("{date}", r.sent.said()).replace("{ref}", r.ref).replace("{details}", Letters.details(lang, p, share)).replace("{events}", events)
                .replace("{outcome}", if (r.outcome == Outcome.REFUSED || r.has(Act.REFUSED)) "You refused my request." else "I still have not had a full answer."))
            append("\n\n").append(close).append('\n').append(p.fullName.clean())
            if (kind == Follow.REGULATOR) append('\n').append(p.email.clean())
            // The firm already has this letter, so nothing new is given away by copying it.
            if (kind in setOf(Follow.CHASE, Follow.FORM, Follow.COMPLAINT) && r.letter.isNotBlank()) append(COPY).append(t.original).append(" ----\n\n").append(r.letter.trim())
        }
        return Letter(if (kind == Follow.REGULATOR) "" else f.email.orEmpty(), "${said.first} (${r.ref})", body)
    }

    private class Text(
        val chase: Pair<String, String>, val id: Pair<String, String>, val form: Pair<String, String>, val info: Pair<String, String>, val refused: Pair<String, String>,
        val regulatorGreeting: String, val regulator: Pair<String, String>, val original: String, val acts: Map<Act, String>,
    )

    private fun acts(vararg s: String) = listOf(Act.SENT, Act.CHASED, Act.COMPLAINED, Act.ID_ANSWER, Act.FORM_ANSWER, Act.INFO_SENT, Act.PUSHED, Act.REPLY, Act.MORE_TIME, Act.REFUSED).zip(s.toList()).toMap()

    /** UK only. Since 19 June 2026 every organisation must take complaints and acknowledge them within 30 days. */
    private val COMPLAINT = "Data protection complaint" to """
        This is a formal complaint under section 164A of the Data Protection Act 2018.

        What has happened:
        {events}

        {outcome}

        What I want you to do:
        1. Erase my personal data and confirm it in writing.
        2. Stop using it for direct marketing, as Article 21(3) of the UK GDPR requires.
        3. Tell me where you got it and who you have shared it with.
        4. If you keep anything, tell me exactly what, why, and for how long.

        Please acknowledge this complaint within 30 days and deal with it without undue delay, as section 164A requires. If it is not put right, I will complain to the Information Commissioner's Office.
    """.trimIndent()

    private val ICO = "Complaint about how my personal data was handled" to """
        I am complaining about {firm} ({contact}).

        I asked them to erase my personal data, stop using it for direct marketing, and tell me where they got it. They have not done this in full.

        What has happened:
        {events}

        I have complained to them directly, and that has not put it right.

        Please look into whether {firm} has followed the UK GDPR, and get them to deal with my request. I can send copies of every letter and reply.
    """.trimIndent()

    private val TEXTS = mapOf(
        "en" to Text(
            chase = "Overdue: my data protection request" to "On {date} I asked you to erase my data and stop using it for marketing (reference {ref}). The time limit in Article 12(3) of the {law} has passed, and I still have not had a full answer.\n\nPlease reply within 14 days. Tell me what you have done and where you got my data. If you do not, I will make a formal complaint.",
            id = "My request and your need for ID" to "You have asked me for proof of identity for my request of {date} (reference {ref}).\n\nArticle 12(6) of the {law} lets you ask for this only if you have reasonable doubts about who I am. You already have the details you need to find my records.\n\nPlease go ahead using those details. If you still have a real doubt, tell me what it is and the least you need to settle it. Please do not ask for a passport or driving licence if something simpler would do.",
            form = "My request does not need your form" to "You have asked me to use your form or website for my request of {date} (reference {ref}).\n\nThe {law} does not say I must use a particular form. My email was a valid request, and the time limit started when you received it. Article 12(2) says you must make it easy for me to use my rights.\n\nPlease deal with my original request, which is copied below.",
            info = "The details you asked for" to "You asked for more details for my request of {date} (reference {ref}). Here they are:\n\n{details}\n\nPlease use them only for this request, delete them afterwards, and complete my request.",
            refused = "Please think again about your refusal" to "You have refused my request of {date} (reference {ref}).\n\nI object to my data being used for direct marketing. Under Article 21(3) of the {law}, you must then stop using it for that purpose, whatever other reason you have for holding it.\n\nPlease confirm within 14 days that you have stopped, and erase everything you do not have to keep by law. If you keep anything, tell me exactly what, the legal ground, and for how long. Otherwise I will complain to the data protection authority.",
            regulatorGreeting = "Hello,",
            regulator = "Complaint under Article 77 GDPR" to "I am complaining about {firm} ({contact}) under Article 77 of the {law}.\n\nI asked them to erase my personal data, stop using it for direct marketing, and tell me where they got it. They have not done this in full.\n\nWhat has happened:\n{events}\n\nPlease look into this and get them to deal with my request. I can send copies of every letter and reply.",
            original = "My original request",
            acts = acts("I sent my request", "I sent a reminder", "I made a formal complaint", "They asked for ID and I replied", "They asked me to use a form and I replied", "I sent the extra details they asked for", "I asked them to think again about their refusal", "They replied", "They said they needed more time", "They refused"),
        ),
        "de" to Text(
            chase = "Überfällig: meine Datenschutzanfrage" to "am {date} habe ich Sie gebeten, meine Daten zu löschen und nicht mehr für Werbung zu nutzen (Referenz {ref}). Die Frist nach Art. 12 Abs. 3 {law} ist abgelaufen, und ich habe noch keine vollständige Antwort erhalten.\n\nBitte antworten Sie innerhalb von 14 Tagen. Teilen Sie mir mit, was Sie unternommen haben und woher Sie meine Daten haben. Andernfalls werde ich mich bei der zuständigen Datenschutzaufsichtsbehörde beschweren.",
            id = "Meine Anfrage und Ihr Identitätsnachweis" to "Sie haben für meine Anfrage vom {date} (Referenz {ref}) einen Identitätsnachweis verlangt.\n\nNach Art. 12 Abs. 6 {law} dürfen Sie das nur, wenn Sie begründete Zweifel an meiner Identität haben. Die Angaben, die Sie zum Auffinden meiner Daten brauchen, haben Sie bereits.\n\nBitte bearbeiten Sie meine Anfrage mit diesen Angaben. Falls Sie weiterhin begründete Zweifel haben, nennen Sie mir bitte den Grund und die geringste Angabe, die Sie benötigen. Bitte verlangen Sie keine Ausweiskopie, wenn ein einfacherer Weg ausreicht.",
            form = "Meine Anfrage braucht kein Formular" to "Sie haben mich gebeten, für meine Anfrage vom {date} (Referenz {ref}) Ihr Formular oder Ihre Website zu nutzen.\n\nDie {law} schreibt kein bestimmtes Formular vor. Meine E-Mail war eine gültige Anfrage, und die Frist läuft seit ihrem Eingang. Nach Art. 12 Abs. 2 müssen Sie mir die Ausübung meiner Rechte erleichtern.\n\nBitte bearbeiten Sie meine ursprüngliche Anfrage, die Sie unten finden.",
            info = "Die gewünschten Angaben" to "Sie haben für meine Anfrage vom {date} (Referenz {ref}) weitere Angaben erbeten. Hier sind sie:\n\n{details}\n\nBitte verwenden Sie sie nur für diese Anfrage, löschen Sie sie danach und schließen Sie meine Anfrage ab.",
            refused = "Bitte überdenken Sie Ihre Ablehnung" to "Sie haben meine Anfrage vom {date} (Referenz {ref}) abgelehnt.\n\nIch widerspreche der Nutzung meiner Daten für Direktwerbung. Nach Art. 21 Abs. 3 {law} dürfen Sie sie dann nicht mehr für diesen Zweck verarbeiten, unabhängig davon, aus welchem anderen Grund Sie sie speichern.\n\nBitte bestätigen Sie innerhalb von 14 Tagen, dass Sie die Nutzung eingestellt haben, und löschen Sie alles, was Sie nicht gesetzlich aufbewahren müssen. Falls Sie Daten behalten, nennen Sie mir bitte genau, welche, die Rechtsgrundlage und die Speicherdauer. Andernfalls werde ich mich bei der zuständigen Datenschutzaufsichtsbehörde beschweren.",
            regulatorGreeting = "Sehr geehrte Damen und Herren,",
            regulator = "Beschwerde nach Art. 77 DSGVO" to "hiermit beschwere ich mich nach Art. 77 {law} über {firm} ({contact}).\n\nIch habe darum gebeten, meine Daten zu löschen, sie nicht mehr für Direktwerbung zu nutzen und mir ihre Herkunft mitzuteilen. Das ist bisher nicht vollständig geschehen.\n\nAblauf:\n{events}\n\nBitte prüfen Sie den Vorgang und wirken Sie darauf hin, dass meine Anfrage erfüllt wird. Kopien aller Schreiben und Antworten kann ich vorlegen.",
            original = "Meine ursprüngliche Anfrage",
            acts = acts("Anfrage gesendet", "Erinnerung gesendet", "Förmliche Beschwerde gesendet", "Auf die Forderung nach einem Identitätsnachweis geantwortet", "Auf den Verweis auf ein Formular geantwortet", "Gewünschte Angaben gesendet", "Der Ablehnung widersprochen", "Antwort erhalten", "Das Unternehmen hat eine Verlängerung der Frist mitgeteilt", "Das Unternehmen hat die Anfrage abgelehnt"),
        ),
        "fr" to Text(
            chase = "Relance : ma demande RGPD" to "Le {date}, je vous ai demandé d'effacer mes données et de ne plus les utiliser à des fins de prospection (référence {ref}). Le délai prévu à l'article 12, paragraphe 3, du {law} est dépassé et je n'ai toujours pas reçu de réponse complète.\n\nMerci de me répondre sous 14 jours, en m'indiquant ce que vous avez fait et la source de mes données. À défaut, je déposerai une plainte auprès de l'autorité de protection des données.",
            id = "Ma demande et votre justificatif d'identité" to "Vous me demandez un justificatif d'identité pour ma demande du {date} (référence {ref}).\n\nL'article 12, paragraphe 6, du {law} ne le permet que si vous avez des doutes raisonnables sur mon identité. Vous disposez déjà des informations nécessaires pour retrouver mes données.\n\nMerci de traiter ma demande avec ces informations. Si un doute réel subsiste, merci de m'en indiquer la raison et l'information minimale dont vous avez besoin. Merci de ne pas demander de copie de pièce d'identité si un moyen plus simple suffit.",
            form = "Ma demande ne nécessite pas votre formulaire" to "Vous me demandez d'utiliser votre formulaire ou votre site pour ma demande du {date} (référence {ref}).\n\nLe {law} n'impose aucun formulaire particulier. Mon e-mail constitue une demande valable et le délai court depuis sa réception. L'article 12, paragraphe 2, vous demande de faciliter l'exercice de mes droits.\n\nMerci de traiter ma demande initiale, copiée ci-dessous.",
            info = "Les informations demandées" to "Vous m'avez demandé des informations supplémentaires pour ma demande du {date} (référence {ref}). Les voici :\n\n{details}\n\nMerci de les utiliser uniquement pour cette demande, de les supprimer ensuite et de finaliser ma demande.",
            refused = "Merci de réexaminer votre refus" to "Vous avez refusé ma demande du {date} (référence {ref}).\n\nJe m'oppose à l'utilisation de mes données à des fins de prospection. Selon l'article 21, paragraphe 3, du {law}, vous devez alors cesser de les utiliser à cette fin, quelle que soit l'autre raison pour laquelle vous les conservez.\n\nMerci de me confirmer sous 14 jours que cette utilisation a cessé, et d'effacer tout ce que la loi ne vous oblige pas à conserver. Pour les données conservées, merci de préciser lesquelles, la base légale et la durée. À défaut, je déposerai une plainte auprès de l'autorité de protection des données.",
            regulatorGreeting = "Madame, Monsieur,",
            regulator = "Plainte au titre de l'article 77 du RGPD" to "Je dépose une plainte contre {firm} ({contact}) au titre de l'article 77 du {law}.\n\nJ'ai demandé l'effacement de mes données, l'arrêt de leur utilisation à des fins de prospection et l'indication de leur source. Cela n'a pas été fait intégralement.\n\nDéroulement :\n{events}\n\nMerci d'examiner cette situation et de faire en sorte que ma demande soit traitée. Je peux fournir une copie de tous les courriers et réponses.",
            original = "Ma demande initiale",
            acts = acts("Demande envoyée", "Relance envoyée", "Réclamation officielle envoyée", "Réponse à la demande de justificatif d'identité", "Réponse à la demande d'utiliser un formulaire", "Informations supplémentaires envoyées", "Demande de réexamen du refus", "Réponse reçue", "L'entreprise a annoncé un délai supplémentaire", "L'entreprise a refusé la demande"),
        ),
        "it" to Text(
            chase = "Sollecito: la mia richiesta GDPR" to "Il {date} vi ho chiesto di cancellare i miei dati e di non usarli più per il marketing (riferimento {ref}). Il termine previsto dall'articolo 12, paragrafo 3, del {law} è scaduto e non ho ancora ricevuto una risposta completa.\n\nVi chiedo di rispondere entro 14 giorni, indicando che cosa avete fatto e da dove provengono i miei dati. In caso contrario presenterò un reclamo all'autorità per la protezione dei dati.",
            id = "La mia richiesta e il documento d'identità" to "Mi avete chiesto una prova d'identità per la mia richiesta del {date} (riferimento {ref}).\n\nL'articolo 12, paragrafo 6, del {law} lo consente solo se avete ragionevoli dubbi sulla mia identità. Avete già le informazioni necessarie per trovare i miei dati.\n\nVi chiedo di procedere con queste informazioni. Se avete ancora un dubbio reale, indicatemi il motivo e il minimo che vi serve per chiarirlo. Vi prego di non chiedere una copia di un documento se basta un modo più semplice.",
            form = "La mia richiesta non richiede il vostro modulo" to "Mi avete chiesto di usare il vostro modulo o sito per la mia richiesta del {date} (riferimento {ref}).\n\nIl {law} non impone un modulo particolare. La mia e-mail era una richiesta valida e il termine decorre da quando l'avete ricevuta. L'articolo 12, paragrafo 2, vi chiede di agevolare l'esercizio dei miei diritti.\n\nVi chiedo di trattare la mia richiesta originale, copiata qui sotto.",
            info = "Le informazioni richieste" to "Mi avete chiesto altre informazioni per la mia richiesta del {date} (riferimento {ref}). Eccole:\n\n{details}\n\nVi chiedo di usarle solo per questa richiesta, di cancellarle in seguito e di completare la mia richiesta.",
            refused = "Vi chiedo di riconsiderare il rifiuto" to "Avete rifiutato la mia richiesta del {date} (riferimento {ref}).\n\nMi oppongo all'uso dei miei dati per il marketing diretto. Secondo l'articolo 21, paragrafo 3, del {law}, dovete quindi smettere di usarli per questa finalità, qualunque sia l'altro motivo per cui li conservate.\n\nVi chiedo di confermare entro 14 giorni che avete smesso e di cancellare tutto ciò che la legge non vi obbliga a conservare. Se conservate dei dati, indicate esattamente quali, la base giuridica e per quanto tempo. In caso contrario presenterò un reclamo all'autorità per la protezione dei dati.",
            regulatorGreeting = "Gentili Signori,",
            regulator = "Reclamo ai sensi dell'articolo 77 del GDPR" to "Presento un reclamo contro {firm} ({contact}) ai sensi dell'articolo 77 del {law}.\n\nHo chiesto di cancellare i miei dati, di non usarli più per il marketing diretto e di indicarne la provenienza. Questo non è stato fatto in modo completo.\n\nChe cosa è successo:\n{events}\n\nVi chiedo di esaminare il caso e di fare in modo che la mia richiesta venga soddisfatta. Posso fornire copia di tutte le lettere e le risposte.",
            original = "La mia richiesta originale",
            acts = acts("Richiesta inviata", "Sollecito inviato", "Reclamo formale inviato", "Risposta alla richiesta di un documento d'identità", "Risposta alla richiesta di usare un modulo", "Informazioni aggiuntive inviate", "Richiesta di riconsiderare il rifiuto", "Risposta ricevuta", "L'azienda ha comunicato una proroga", "L'azienda ha rifiutato la richiesta"),
        ),
        "es" to Text(
            chase = "Recordatorio: mi solicitud RGPD" to "El {date} les pedí que suprimieran mis datos y dejaran de usarlos para marketing (referencia {ref}). El plazo del artículo 12, apartado 3, del {law} ha vencido y todavía no he recibido una respuesta completa.\n\nLes ruego que respondan en un plazo de 14 días y me indiquen qué han hecho y de dónde obtuvieron mis datos. De lo contrario, presentaré una reclamación ante la autoridad de protección de datos.",
            id = "Mi solicitud y su petición de identificación" to "Me han pedido una prueba de identidad para mi solicitud del {date} (referencia {ref}).\n\nEl artículo 12, apartado 6, del {law} solo lo permite si tienen dudas razonables sobre mi identidad. Ya disponen de los datos necesarios para localizar mis registros.\n\nLes ruego que tramiten mi solicitud con esos datos. Si aún tienen una duda real, indíquenme el motivo y lo mínimo que necesitan para resolverla. Les ruego que no pidan una copia de un documento de identidad si basta con algo más sencillo.",
            form = "Mi solicitud no necesita su formulario" to "Me han pedido que use su formulario o sitio web para mi solicitud del {date} (referencia {ref}).\n\nEl {law} no exige un formulario concreto. Mi correo era una solicitud válida y el plazo empezó cuando lo recibieron. El artículo 12, apartado 2, les pide que faciliten el ejercicio de mis derechos.\n\nLes ruego que tramiten mi solicitud original, copiada más abajo.",
            info = "Los datos que me pidieron" to "Me han pedido más datos para mi solicitud del {date} (referencia {ref}). Son estos:\n\n{details}\n\nLes ruego que los usen solo para esta solicitud, que los supriman después y que completen mi solicitud.",
            refused = "Les pido que reconsideren su negativa" to "Han rechazado mi solicitud del {date} (referencia {ref}).\n\nMe opongo al uso de mis datos para marketing directo. Según el artículo 21, apartado 3, del {law}, deben dejar de usarlos con ese fin, sea cual sea el otro motivo por el que los conservan.\n\nLes ruego que confirmen en un plazo de 14 días que han dejado de hacerlo y que supriman todo lo que la ley no les obligue a conservar. Si conservan algo, indíquenme exactamente qué, la base jurídica y durante cuánto tiempo. De lo contrario, presentaré una reclamación ante la autoridad de protección de datos.",
            regulatorGreeting = "A quien corresponda:",
            regulator = "Reclamación conforme al artículo 77 del RGPD" to "Presento una reclamación contra {firm} ({contact}) conforme al artículo 77 del {law}.\n\nPedí que suprimieran mis datos, dejaran de usarlos para marketing directo y me indicaran su procedencia. No lo han hecho por completo.\n\nQué ha ocurrido:\n{events}\n\nLes ruego que examinen el caso y hagan que se atienda mi solicitud. Puedo aportar copia de todas las cartas y respuestas.",
            original = "Mi solicitud original",
            acts = acts("Solicitud enviada", "Recordatorio enviado", "Reclamación formal enviada", "Respuesta a la petición de identificación", "Respuesta a la petición de usar un formulario", "Datos adicionales enviados", "Petición de reconsiderar la negativa", "Respuesta recibida", "La empresa comunicó una prórroga", "La empresa rechazó la solicitud"),
        ),
    )
}
