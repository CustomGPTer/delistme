// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal.letters

import uk.jj.removal.data.*

/** What a firm's reply seems to say. */
enum class Guess { REMOVED, STOPPED, NOTHING, ID, LINK, FORM, INFO, REFUSED, MORE_TIME, RECEIVED }

/** [because] is the firm's own sentence, so the user can check the suggestion. */
data class Reading(val guess: Guess?, val because: String?, val sources: List<Firm>, val register: Boolean)

/**
 * Reads a firm's reply on the phone, with plain word rules. It only ever suggests: the user decides what the reply means.
 * When the rules are unsure they say so, and "removed" is never suggested from a promise, a condition or a "not".
 */
object ReplyReader {
    private const val MAX = 40_000
    /** Word edges and letters that also work for é, ü and the like, on every Android version. */
    private const val L = "[\\p{L}\\p{N}_]"
    private fun re(s: String) = Regex(s.replace("\\b", "(?:(?<!$L)(?=$L)|(?<=$L)(?!$L))").replace("\\w", L), RegexOption.IGNORE_CASE)
    private fun rx(vararg s: String) = s.map(::re)

    private val GONE = "deleted|erased|removed|anonymi[sz]ed|purged|gelöscht|entfernt|anonymisiert|supprimée?s?|effacée?s?|cancellat[oiae]|eliminat[oiae]|rimoss[oiae]|suprimid[oa]s?|eliminad[oa]s?|borrad[oa]s?"
    private val STOP = "suppressed|unsubscribed|opted[ -]out|suppression (?:list|file)|do[ -]not[ -](?:contact|mail)|removed from (?:our|all|any) (?:marketing|mailing)|no longer (?:be )?(?:use|used|receive|process|processed)[^.]{0,40}marketing|sperrliste|werbesperre|liste d'opposition|liste repoussoir|lista di (?:esclusione|opposizione)|lista de exclusión|lista robinson"

    private val RULES: List<Pair<Guess, List<Regex>>> = listOf(
        Guess.ID to rx(
            "\\b(?:proof of (?:your )?(?:id|identity|address)|passport|driving licen[cs]e|driver'?s licen[cs]e|photo(?:graphic)? id|identity document|identification document|copy of (?:your |an? )?(?:id|identification|identity)|(?:verify|confirm|validate|establish) your identity|utility bill|bank statement)\\b",
            "\\b(?:identitätsnachweis|ausweiskopie|personalausweis|reisepass|identität (?:nachzuweisen|bestätigen|überprüfen))\\b|\\b(?:pièce d'identité|justificatif d'identité|carte d'identité|passeport)\\b|\\b(?:documento d['i ]+(?:identità|riconoscimento)|carta d'identità|passaporto)\\b|\\b(?:documento de identidad|copia (?:de su|del) dni|dni|pasaporte)\\b",
        ),
        Guess.LINK to rx(
            "\\b(?:click|tap|follow|use|press)\\b[^.]{0,50}\\b(?:link|button)\\b[^.]{0,80}\\b(?:confirm|verify|validate|complete|continue)", "\\b(?:confirm|verify|validate)\\b[^.]{0,60}\\bby (?:clicking|following|tapping)",
            "\\bbestätigen\\b[^.]{0,80}\\blink\\b|\\blink\\b[^.]{0,80}\\bbestätigen\\b|\\bcliquez\\b[^.]{0,60}\\blien\\b[^.]{0,60}\\bconfirm|\\bclic\\b[^.]{0,60}\\b(?:link|enlace)\\b[^.]{0,60}\\bconferm|\\b(?:clic|pulse)\\b[^.]{0,60}\\benlace\\b[^.]{0,60}\\bconfirm",
        ),
        Guess.FORM to rx(
            "\\b(?:complete|fill (?:in|out)|use|submit|visit|via|through|using)\\b[^.]{0,70}\\b(?:(?:web|online|request|opt-out|removal|contact)[ -]?form|form|portal|privacy cent(?:er|re)|online tool)\\b",
            "\\b(?:formular|online-portal|kontaktformular)\\b[^.]{0,60}\\b(?:ausfüllen|nutzen|verwenden|aus)\\b|\\b(?:nutzen|verwenden|füllen)\\b[^.]{0,60}\\b(?:formular|portal)|\\b(?:remplir|utiliser|compléter)\\b[^.]{0,60}\\bformulaire\\b|\\b(?:compilare|utilizzare|usare)\\b[^.]{0,60}\\bmodulo\\b|\\b(?:rellenar?|cumplimentar?|utilizar?|usar?|complete)\\b[^.]{0,60}\\bformulario\\b",
        ),
        Guess.INFO to rx(
            "\\b(?:provide|supply|send|give|confirm|tell|need|require|let us (?:know|have))\\b[^.]{0,70}\\b(?:email address(?:es)?|postal address|(?:previous|full|current|home) address(?:es)?|full name|date of birth|(?:phone|telephone|mobile) number|(?:further|more|additional|extra) (?:information|details|info))\\b",
            "\\b(?:weitere|zusätzliche|nähere) (?:angaben|informationen|daten)\\b|\\b(?:informations?|renseignements|précisions) (?:complémentaires?|supplémentaires?)\\b|\\b(?:ulteriori|maggiori) (?:informazioni|dettagli|dati)\\b|\\b(?:más|mayor) (?:información|datos|detalles)\\b|\\b(?:datos|información) adicional(?:es)?\\b",
        ),
        Guess.REFUSED to rx(
            "\\b(?:cannot|can ?not|can't|unable to|not able to|will not|won't|decline to|refuse to|not required to|not obliged to|do not have to|don't have to)\\b[^.]{0,90}\\b(?:erase|delete|remove|comply|fulfil|accept|agree|action|erasure|deletion)",
            "\\b(?:declin(?:e|ed|ing)|refus(?:e|ed|ing)|reject(?:ed|ing)?)\\b[^.]{0,40}\\b(?:request|erasure|deletion)", "\\b(?:legitimate interests?|manifestly unfounded|exempt(?:ion)?|(?:legal|regulatory|statutory) obligation|(?:required|obliged) (?:by law )?to (?:keep|retain)|must (?:keep|retain)|(?:right to erasure|article 17) does not apply)\\b",
            "\\b(?:können|dürfen)\\b[^.]{0,80}\\bnicht\\b[^.]{0,30}\\b(?:löschen|gelöscht|entsprechen|nachkommen)|\\bberechtigte[sn]? interesse|\\bgesetzliche[nr]? aufbewahrung|\\bablehnen\\b", "\\bne (?:pouvons|pourrons)\\b[^.]{0,80}\\b(?:effacer|supprimer|donner suite|accéder)|\\bintérêts? légitimes?\\b|\\bobligation légale\\b|\\brefus(?:ons|er|ée?)\\b",
            "\\bnon (?:possiamo|è possibile)\\b[^.]{0,80}\\b(?:cancellare|eliminare|accogliere|procedere)|\\b(?:legittim[oi] interess[ei]|obbligo (?:di legge|legale))\\b|\\brifiut", "\\bno (?:podemos|es posible)\\b[^.]{0,80}\\b(?:suprimir|eliminar|borrar|atender|acceder)|\\b(?:interés(?:es)? legítimos?|obligación legal)\\b|\\b(?:rechazar|denegar|denegad[oa])\\b",
        ),
        Guess.NOTHING to rx(
            "\\b(?:do not|don't|does not|doesn't|did not|didn't|no longer|not)\\b(?: \\w+){0,2} (?:hold|have|store|process|possess|find|locate|holding|storing|processing)\\b[^.]{0,60}\\b(?:data|information|records?|details|match|entry|profile|account|anything|you)\\b",
            "\\b(?:no|zero) (?:\\w+ ){0,3}(?:data|information|records?|details|match(?:es)?|entries|results?|profile|trace)\\b[^.]{0,60}\\b(?:found|held|about you|relating|matching|for you|in our|on you|exists?)\\b", "\\b(?:unable to|could not|couldn't|cannot|can't|not able to) (?:find|locate|identify|match|trace)\\b", "\\b(?:hold|have|found|find|holds?) (?:no|nothing)\\b",
            "\\bkeine (?:\\w+ ){0,3}(?:daten|informationen|einträge|datensätze)\\b", "\\b(?:aucune?|pas de|pas) (?:\\w+ ){0,3}(?:données?|informations?)\\b", "\\b(?:nessun|alcun) ?(?:dato|informazione|dati)|\\bnon (?:abbiamo|risult|deteniamo|conserviamo)[^.]{0,50}\\b(?:dati|informazioni|dato)\\b", "\\b(?:ningún|ninguna?|no (?:tenemos|disponemos|conservamos|constan|hemos encontrado))\\b[^.]{0,50}\\b(?:datos?|información|registros?)\\b",
        ),
        Guess.MORE_TIME to rx(
            "\\b(?:extend|extending|extended|extension|additional|further|extra|more)\\b[^.]{0,30}\\b(?:(?:one|two|three|1|2|3) months?|time|months?|weeks?|period|deadline)\\b", "\\bneed(?:s|ing)? (?:longer|more time)|\\btake(?:s)? longer\\b",
            "\\bfrist(?:verlängerung)?\\b[^.]{0,60}\\bverläng|\\bfristverlängerung\\b|\\bmehr zeit\\b|\\bprolong(?:er|ation|eons|é)\\b[^.]{0,40}\\b(?:délai|mois)|\\b(?:proroga|prorogare)\\b|\\b(?:prórroga|prorrogar|ampliar el plazo)\\b",
        ),
        Guess.RECEIVED to rx(
            "\\b(?:(?:have |has )?(?:been )?received|acknowledg\\w*|looking into|will (?:now )?(?:respond|reply|review|process|investigate|action|get back|be in touch|delete|erase|remove|be (?:deleted|erased|removed|processed|reviewed))|passed (?:this |it |your \\w+ )?(?:on )?to|ticket|case (?:number|reference)|thank you for (?:your|contacting|getting))\\b",
            "\\b(?:erhalten|eingegangen|bearbeit\\w+|vielen dank)\\b|\\b(?:bien reçu|accusons réception|traitée?|merci pour)\\b|\\b(?:ricevut[oa]|prend(?:iamo|eremo) in carico|grazie per)\\b|\\b(?:hemos recibido|tramitar\\w*|gracias por)\\b",
        ),
    )
    private val DONE = re("\\b(?:$GONE)\\b"); private val STOPPED = re("\\b(?:$STOP)")
    private val FULLY = re("\\b(?:deletion|erasure|removal)\\b[^.]{0,40}\\b(?:is|are|has been|have been|now)\\b[^.]{0,20}\\b(?:complete|completed|done|confirmed)")
    /** Words that mean it hasn't happened: "not", "will be", "if", or simply describing what the user asked for. */
    private val NOT_YET = re("\\b(?:not|cannot|can't|unable|won't|will|shall|would|going to|to be|to have|please|whether|if|once|until|before|unless|should|may|might|could|request(?:s|ed|ing)?|asked|asking|wish|want|right to|how to|nicht|wird|werden|falls|sobald|wenn|bevor|pas|sera|seront|serons|vont être|lorsque|dès que|demandez|souhaitez|non|sarà|saranno|verranno|verrà|quando|una volta|chiede\\w*|será|serán|van a ser|cuando|una vez|solicit\\w*)\\b")
    private val PROMISE_OK = re("\\b(?:has|have|had|'ve|we|was|were|is now|are now) (?:now |already |therefore |also |since |successfully )?(?:been )?(?:now |already |permanently |fully |successfully |completely )?(?:$GONE)\\b")
    private val UNSURE = re("\\b(?:not|cannot|can't|unable|if|once|whether|before|until|when|asked|should|to have|sobald|falls|wenn|nicht)\\b")
    /** "Nothing has been deleted" and "your data was never deleted" are the opposite of good news, wherever the "no" sits before the verb. */
    private val NEVER = re("\\b(?:not|never|nothing|none|neither|nor|no (?:\\w+ ){0,3}?(?:data|information|records?|details|deletion|erasure|removal)|keine[rnms]?|nichts|niemals|nie|aucune?|rien|jamais|nessun[oa]?|niente|mai|ningún|ninguna?|nada|nunca|no (?:han?|hemos|se|fue|fueron|está|están))\\b")
    private fun said(r: Regex, x: String) = r.find(x)?.let { !NEVER.containsMatchIn(x.substring(0, it.range.last + 1)) } == true
    private val ASKED = re("\\b(?:if|to be|request\\w*|wish|want|not|cannot|can't|unable|once)\\b")
    /** Closing lines such as "if you need more information, contact us" say nothing about the request. */
    private val POLITE = re("^\\W*(?:please note that )?(?:if|should|when|falls|wenn|sollten|si|se|qualora|en cas)\\b[^.]{0,30}\\b(?:you|sie|vous|desidera|lei|usted|desea|tiene)\\b")
    private val NO_NEED = re("\\b(?:do not|don't|no need|not|nicht|pas besoin|non)\\b[^.]{0,20}\\b(?:need|require|send|provide|necessary|erforderlich|nécessaire|necessari[oa])\\b|\\b(?:thank you|thanks) for (?:sending|providing|confirming|verifying)")
    private val REGISTER = re("\\b(?:open|edited|electoral) (?:electoral )?(?:register|roll)\\b")

    private val QUOTE_START = re("^\\s*(?:-{2,}\\s*(?:original message|forwarded message|ursprüngliche nachricht|message d'origine|messaggio originale|mensaje original).*|_{10,}|on .{4,120}\\bwrote:?\\s*|am .{4,120}\\bschrieb.{0,80}:?\\s*|le .{4,120}\\ba écrit\\s*:?\\s*|il .{4,120}\\bha scritto:?\\s*|el .{4,120}\\bescribió:?\\s*)$")
    private val QUOTE_HEADER = re("^\\s*\\*?(?:from|von|de|da)\\s?:\\*?\\s.+"); private val QUOTE_NEXT = re("^\\s*\\*?(?:sent|date|gesendet|datum|envoyé|inviato|data|enviado|fecha|to|an|à|a|para|subject|betreff|objet|oggetto|asunto)\\s?:")

    /** Only the firm's own words: quoted text, and any line of the user's own letters, is left out. */
    internal fun own(text: String, mine: List<String>): String {
        fun key(s: String) = s.trim().trimStart('>', ' ', '*').lowercase().replace(Regex("\\s+"), " ")
        val ours = mine.flatMap { it.lines() }.map(::key).filter { it.length > 12 }.toSet()
        val lines = text.take(MAX).replace("\r", "").replace('\u00a0', ' ').replace('’', '\'').lines(); val out = StringBuilder()
        for ((i, l) in lines.withIndex()) {
            if (QUOTE_START.matches(l) && out.isNotBlank()) break
            if (QUOTE_HEADER.matches(l) && out.isNotBlank() && lines.drop(i + 1).take(3).any { QUOTE_NEXT.containsMatchIn(it) }) break
            if (l.trimStart().startsWith(">") || key(l) in ours) continue
            out.append(l).append('\n')
        }
        // A letter pasted back as one long paragraph is caught here.
        return ours.filter { it.length > 40 }.fold(out.toString()) { t, o -> t.replace(o, " ", ignoreCase = true) }
    }
    /** Joins wrapped lines, then splits into sentences. */
    private fun sentences(t: String) = t.split(Regex("\\n\\s*\\n")).flatMap { it.replace(Regex("\\s*\\n\\s*"), " ").split(Regex("(?<=[.!?:;])\\s+(?=[\\p{Lu}\"“'(\\d•-])")) }.map { it.trim() }.filter { it.length > 3 }.map { it.take(700) }

    fun read(text: String, request: Request?, firm: Firm?, firms: List<Firm>, p: Profile): Reading {
        val own = own(text, request?.events?.filter { it.act != Act.REPLY }?.map { it.text }.orEmpty()); val hits = LinkedHashMap<Guess, String>()
        for (x in sentences(own)) {
            if (POLITE.containsMatchIn(x) && !DONE.containsMatchIn(x)) {
                // "If you've moved, please send your previous addresses" still asks for something.
                val ask = x.substringAfter(',', ""); for ((g, r) in RULES) if (g == Guess.ID || g == Guess.INFO) if (r.any { it.containsMatchIn(ask) }) hits.putIfAbsent(g, x)
                continue
            }
            val done = said(FULLY, x) || said(PROMISE_OK, x) && PROMISE_OK.find(x)?.let { !UNSURE.containsMatchIn(x.substring(0, it.range.last + 1)) } == true || said(DONE, x) && !NOT_YET.containsMatchIn(x)
            if (STOPPED.containsMatchIn(x) && !ASKED.containsMatchIn(x)) hits.putIfAbsent(Guess.STOPPED, x) else if (done) hits.putIfAbsent(Guess.REMOVED, x)
            for ((g, r) in RULES) if (r.any { it.containsMatchIn(x) } && !(g in setOf(Guess.ID, Guess.FORM, Guess.INFO) && NO_NEED.containsMatchIn(x)) && !(done && g != Guess.REFUSED)) hits.putIfAbsent(g, x)
        }
        val g = when {
            Guess.REMOVED in hits && Guess.REFUSED in hits -> Guess.STOPPED
            Guess.REMOVED in hits -> Guess.REMOVED
            Guess.ID in hits -> Guess.ID
            Guess.STOPPED in hits -> Guess.STOPPED
            Guess.INFO in hits && Guess.REFUSED !in hits -> Guess.INFO
            Guess.NOTHING in hits && Guess.REFUSED !in hits -> Guess.NOTHING
            else -> listOf(Guess.LINK, Guess.FORM, Guess.REFUSED, Guess.INFO, Guess.NOTHING, Guess.MORE_TIME, Guess.RECEIVED).firstOrNull { it in hits }
        }
        val because = when { g == Guess.STOPPED && Guess.STOPPED !in hits -> hits[Guess.REFUSED]; else -> hits[g] }
        return Reading(g, because?.let { if (it.length > 220) it.take(217).trimEnd() + "…" else it }, sources(own, firm, firms, p), REGISTER.containsMatchIn(own))
    }

    /** A firm's trading name without the country, so "Acxiom Deutschland" also matches "Acxiom". */
    internal fun brand(f: Firm) = f.name.substringBefore(" (").split(' ').filterNot { it in setOf("UK", "Deutschland", "Österreich", "France", "Italia", "España", "Nederland", "Belgium", "Das") }.joinToString(" ")
    private fun mentions(t: String, f: Firm) = Regex("(?<![\\p{L}\\d.])" + Regex.escape(brand(f)) + "(?![\\p{L}\\d])").containsMatchIn(t) || (f.id == "gbg" && Regex("\\bGB Group\\b").containsMatchIn(t))

    /** Firms from the app's own list that the reply names. An unknown name is never turned into a firm by itself. */
    private fun sources(t: String, firm: Firm?, firms: List<Firm>, p: Profile) = firms.filter { it.kind != Kind.CUSTOM && (firm == null || brand(it) != brand(firm)) && mentions(t, it) }
        .groupBy { brand(it) }.mapNotNull { (_, l) -> l.firstOrNull { f -> f.countries.any { it == "*" || it in p.countries } } ?: l.singleOrNull() }

    /** Whether a message is about data protection at all, used to skip a firm's ordinary newsletters. */
    private val ABOUT = re("\\b(?:data protection|gdpr|erasure|personal data|privacy (?:team|office|request)|suppress\\w*|(?:data|removal|deletion|erasure|opt-out|your) request|articles? 1[57]|dsgvo|datenschutz\\w*|löschung|rgpd|effacement|données personnelles|cancellazione|dati personali|supresión|datos personales)\\b")
    fun aboutData(text: String) = ABOUT.containsMatchIn(text)

    /** Which open request a shared reply belongs to: by reference, then by the firm's email domain, then by name. */
    fun match(text: String, s: AppState, firms: List<Firm>): String? {
        val open = s.requests.values.toList(); open.firstOrNull { it.ref in text }?.let { return it.firm }
        val mine = open.mapNotNull { r -> firms.firstOrNull { it.id == r.firm } }
        fun domain(f: Firm) = f.email?.substringAfter('@')?.lowercase()
        mine.filter { f -> domain(f)?.let { it in text.lowercase() } == true }.let { if (it.size == 1) return it[0].id }
        return mine.filter { mentions(text, it) }.singleOrNull()?.id
    }
}
