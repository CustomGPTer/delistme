// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.letters

import android.net.Uri
import uk.jj.removal.data.Detail
import uk.jj.removal.data.Firm
import uk.jj.removal.data.Profile
import java.security.SecureRandom

data class Letter(val to: String, val subject: String, val body: String)

/** Writes each firm's letter in the language it works in. Only the details passed in [share] are ever included. */
object Letters {
    private const val ALPHABET = "23456789ABCDEFGHJKMNPQRSTVWXYZ"

    /** A short code in the subject line, so a reply can be matched to its letter without giving anything away. */
    fun newRef(random: SecureRandom = SecureRandom()) = "DR-" + (1..6).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("")

    /** What a firm gets by default: what it needs, and nothing the user hasn't given. */
    fun defaultShare(f: Firm, p: Profile): Set<Detail> = f.needs.filter { p.value(it) != null }.toSet() + Detail.NAME

    /** Everything that could be added, in a fixed order. */
    fun available(p: Profile): List<Detail> = Detail.entries.filter { p.value(it) != null }

    fun write(f: Firm, p: Profile, share: Set<Detail>, ref: String): Letter {
        val uk = f.uk(p)
        val t = TEXTS[f.lang] ?: TEXTS.getValue("en")
        val law = if (uk) "UK GDPR" else t.law
        val details = Detail.entries.filter { it in share }.mapNotNull { d -> p.value(d)?.let { "${t.labels.getValue(d)}: ${it.clean()}" } }
        val body = buildString {
            append(t.greeting).append("\n\n")
            append(t.intro.fill(f, law)).append("\n\n")
            t.asks.forEachIndexed { i, a -> append(i + 1).append(". ").append(a.fill(f, law)).append('\n') }
            append('\n')
            if (f.credit) append(t.credit).append("\n\n")
            append(t.nothing).append("\n\n")
            append(t.find).append('\n')
            details.forEach { append("- ").append(it).append('\n') }
            append('\n').append(t.deadline.fill(f, law)).append("\n\n")
            append(t.close).append('\n').append(p.fullName.clean()).append("\n\n")
            append(t.ref).append(": ").append(ref)
        }
        return Letter(f.email.orEmpty(), "${t.subject} ($ref)", body)
    }

    /** The letter asking a council to take the user off the open register. */
    fun openRegister(p: Profile) = "Dear Electoral Services,\n\nPlease remove my name and address from the open register (the version that can be sold). I want to stay on the full electoral register.\n\nName: ${p.fullName.clean()}\nAddress: ${p.address.oneLine().clean()}\n\nPlease confirm when this has been done.\n\nKind regards,\n${p.fullName.clean()}"

    /** Royal Mail posts its leaflet opt-out form to the address before it will stop them. */
    fun royalMail(p: Profile) = Letter("optout@royalmail.com", "Door to Door opt-out form", "Hello,\n\nPlease send me a Door to Door opt-out form, so I can stop unaddressed mail at my address.\n\nName: ${p.fullName.clean()}\nAddress: ${p.address.oneLine().clean()}\n\nKind regards,\n${p.fullName.clean()}")

    /** A mailto link, opened only by the email app on this phone. */
    fun mailto(l: Letter): Uri = Uri.parse("mailto:" + Uri.encode(l.to, "@") + "?subject=" + Uri.encode(l.subject) + "&body=" + Uri.encode(l.body.replace("\n", "\r\n")))

    internal fun String.clean() = replace(Regex("[\\r\\n\\t]+"), " ").trim()
    private fun String.fill(f: Firm, law: String) = replace("{firm}", f.name).replace("{law}", law)

    /** One detail per line, labelled in the firm's language. */
    internal fun details(lang: String, p: Profile, share: Set<Detail>) = Detail.entries.filter { it in share }.mapNotNull { d -> p.value(d)?.let { "- ${(TEXTS[lang] ?: TEXTS.getValue("en")).labels.getValue(d)}: ${it.clean()}" } }.joinToString("\n")
    /** The line that introduces the user's details, so a web form's message can stop just before it. */
    internal fun findLine(f: Firm) = (TEXTS[f.lang] ?: TEXTS.getValue("en")).find
    internal fun frame(lang: String) = (TEXTS[lang] ?: TEXTS.getValue("en")).let { Triple(it.greeting, it.close, it.law) }

    private class Text(
        val law: String, val subject: String, val greeting: String, val intro: String, val asks: List<String>, val credit: String, val nothing: String,
        val find: String, val deadline: String, val close: String, val ref: String, val labels: Map<Detail, String>,
    )

    private fun labels(vararg s: String) = Detail.entries.zip(s.toList()).toMap()

    private val TEXTS = mapOf(
        "en" to Text(
            law = "GDPR", subject = "Data protection request: erase my data and stop marketing use", greeting = "Dear Data Protection Team,",
            intro = "This is a formal request under the {law}. Please:",
            asks = listOf(
                "Erase the personal data {firm} holds about me (Article 17).",
                "Stop using my data for direct marketing, including profiling (Article 21(2)), and add me to your suppression list so I am not added again.",
                "Tell me where you got my data and who you have shared it with (Article 15), and pass this erasure request on to them (Article 19).",
            ),
            credit = "This is about marketing data only. Please do not change my credit file.",
            nothing = "If you hold nothing about me, please confirm that and do not keep the details below for longer than you need to answer.",
            find = "Details to help you find my records:",
            deadline = "Please reply within one month, as Article 12(3) requires. If you refuse any part of this, please tell me why.",
            close = "Kind regards,", ref = "Reference", labels = labels("Name", "Previous names", "Address", "Previous addresses", "Email", "Phone", "Work email", "Date of birth"),
        ),
        "de" to Text(
            law = "DSGVO", subject = "Datenschutzanfrage: Löschung und Werbewiderspruch", greeting = "Sehr geehrte Damen und Herren,",
            intro = "hiermit mache ich meine Rechte nach der {law} geltend. Bitte:",
            asks = listOf(
                "Löschen Sie die personenbezogenen Daten, die {firm} über mich gespeichert hat (Art. 17).",
                "Nutzen Sie meine Daten nicht mehr für Direktwerbung, einschließlich Profiling (Art. 21 Abs. 2), und nehmen Sie mich in Ihre Sperrliste auf, damit ich nicht erneut erfasst werde.",
                "Teilen Sie mir mit, woher Sie meine Daten haben und an wen Sie sie weitergegeben haben (Art. 15), und informieren Sie diese Empfänger über die Löschung (Art. 19).",
            ),
            credit = "Es geht nur um Marketingdaten. Bitte ändern Sie meine Bonitätsdaten nicht.",
            nothing = "Falls Sie keine Daten über mich gespeichert haben, bestätigen Sie mir das bitte und bewahren Sie die folgenden Angaben nicht länger auf, als es für die Antwort nötig ist.",
            find = "Angaben, damit Sie meine Daten finden:",
            deadline = "Bitte antworten Sie innerhalb eines Monats (Art. 12 Abs. 3). Falls Sie etwas ablehnen, nennen Sie mir bitte die Gründe.",
            close = "Mit freundlichen Grüßen", ref = "Referenz", labels = labels("Name", "Frühere Namen", "Adresse", "Frühere Adressen", "E-Mail", "Telefon", "Geschäftliche E-Mail", "Geburtsdatum"),
        ),
        "fr" to Text(
            law = "RGPD", subject = "Demande RGPD : effacement et opposition à la prospection", greeting = "Madame, Monsieur,",
            intro = "Je vous adresse une demande formelle au titre du {law}. Merci de :",
            asks = listOf(
                "Effacer les données personnelles que {firm} détient à mon sujet (article 17).",
                "Cesser d'utiliser mes données à des fins de prospection, y compris le profilage (article 21, paragraphe 2), et m'inscrire sur votre liste d'opposition afin que mes données ne soient pas ajoutées de nouveau.",
                "M'indiquer la source de mes données et leurs destinataires (article 15), et transmettre cette demande d'effacement à ces derniers (article 19).",
            ),
            credit = "Cette demande concerne uniquement les données marketing.",
            nothing = "Si vous ne détenez aucune donnée à mon sujet, merci de me le confirmer et de ne pas conserver les informations ci-dessous plus longtemps que nécessaire pour me répondre.",
            find = "Informations pour retrouver mes données :",
            deadline = "Merci de me répondre dans un délai d'un mois, conformément à l'article 12, paragraphe 3. En cas de refus, merci d'en préciser les motifs.",
            close = "Cordialement,", ref = "Référence", labels = labels("Nom", "Anciens noms", "Adresse", "Anciennes adresses", "E-mail", "Téléphone", "E-mail professionnel", "Date de naissance"),
        ),
        "it" to Text(
            law = "GDPR", subject = "Richiesta GDPR: cancellazione e opposizione al marketing", greeting = "Gentili Signori,",
            intro = "Vi invio una richiesta formale ai sensi del {law}. Vi chiedo di:",
            asks = listOf(
                "Cancellare i dati personali che {firm} conserva su di me (articolo 17).",
                "Non usare più i miei dati per il marketing diretto, compresa la profilazione (articolo 21, paragrafo 2), e inserirmi nella vostra lista di esclusione affinché i miei dati non vengano aggiunti di nuovo.",
                "Indicarmi da dove provengono i miei dati e a chi li avete comunicati (articolo 15), e inoltrare loro questa richiesta di cancellazione (articolo 19).",
            ),
            credit = "Questa richiesta riguarda solo i dati di marketing.",
            nothing = "Se non conservate alcun dato su di me, vi chiedo di confermarlo e di non conservare le informazioni qui sotto più a lungo del necessario per rispondermi.",
            find = "Informazioni per trovare i miei dati:",
            deadline = "Vi chiedo di rispondere entro un mese, come previsto dall'articolo 12, paragrafo 3. In caso di rifiuto, vi chiedo di indicarne i motivi.",
            close = "Cordiali saluti,", ref = "Riferimento", labels = labels("Nome", "Nomi precedenti", "Indirizzo", "Indirizzi precedenti", "E-mail", "Telefono", "E-mail di lavoro", "Data di nascita"),
        ),
        "es" to Text(
            law = "RGPD", subject = "Solicitud RGPD: supresión y oposición al marketing", greeting = "A quien corresponda:",
            intro = "Les envío una solicitud formal en virtud del {law}. Les pido que:",
            asks = listOf(
                "Supriman los datos personales que {firm} conserva sobre mí (artículo 17).",
                "Dejen de usar mis datos para marketing directo, incluida la elaboración de perfiles (artículo 21, apartado 2), y me añadan a su lista de exclusión para que no vuelvan a incluirme.",
                "Me indiquen de dónde obtuvieron mis datos y a quién los han comunicado (artículo 15), y trasladen esta solicitud de supresión a esos destinatarios (artículo 19).",
            ),
            credit = "Esta solicitud se refiere únicamente a los datos de marketing.",
            nothing = "Si no conservan ningún dato sobre mí, les ruego que lo confirmen y que no guarden la información siguiente más tiempo del necesario para responderme.",
            find = "Información para localizar mis datos:",
            deadline = "Les ruego que respondan en el plazo de un mes, tal como exige el artículo 12, apartado 3. Si rechazan alguna parte, indíquenme los motivos.",
            close = "Atentamente,", ref = "Referencia", labels = labels("Nombre", "Nombres anteriores", "Dirección", "Direcciones anteriores", "Correo electrónico", "Teléfono", "Correo de trabajo", "Fecha de nacimiento"),
        ),
    )
}
