package fr.personal.mesbons.importer

import java.time.DateTimeException
import java.time.LocalDate
import java.util.Locale

data class ParsedReceipt(
    val store: String = "",
    val purchaseDate: LocalDate? = null,
    val totalCents: Long? = null,
)

/**
 * Best-effort extraction of store, purchase date and total from a receipt's text (OCR of a photo, or the text of an
 * invoice PDF). Anything not found stays empty; the user checks the form before saving.
 */
object ReceiptTextParser {

    /** Stores we recognise anywhere in the text; checked before guessing the store from the header lines. */
    private val KNOWN_STORES = listOf(
        "Leroy Merlin", "Castorama", "Brico Dépôt", "Fnac", "Darty", "Boulanger", "Decathlon", "Ikea", "Amazon",
        "Cdiscount", "Apple", "Carrefour", "Auchan", "Leclerc", "Intermarché", "Lidl", "Monoprix", "Conforama",
        "But", "Cultura", "Sephora", "Zara", "H&M", "Uniqlo", "Intersport", "Go Sport", "Action", "Gifi",
    )

    private val NUMERIC_DATE = Regex("""\b(\d{1,2})[/.\-](\d{1,2})[/.\-](\d{2,4})\b""")
    private val ISO_DATE = Regex("""\b(20\d{2})-(\d{2})-(\d{2})\b""")
    private val TEXT_DATE = Regex(
        """\b(\d{1,2})(?:er)?\s+(janv(?:ier)?|f[ée]vr?(?:ier)?|mars|avr(?:il)?|mai|juin|juil(?:let)?|ao[uû]t|sept(?:embre)?|oct(?:obre)?|nov(?:embre)?|d[ée]c(?:embre)?)\.?\s+(20\d{2})\b""",
        RegexOption.IGNORE_CASE,
    )
    private val DATE_LABEL = Regex("""date\s*(?:de\s+(?:la\s+)?)?(?:commande|facture|facturation|achat|vente)?""", RegexOption.IGNORE_CASE)
    private val AMOUNT = Regex("""(?<![\d,.])(\d{1,5}(?:[  .]\d{3})*[.,]\d{2})(?![\d])""")

    /** Lines that state the amount paid, best first. Subtotals, tax and pre-tax totals are excluded. */
    private val TOTAL_LABELS = listOf(
        Regex("""\b(net|montant)\s+[àa]\s+payer\b""", RegexOption.IGNORE_CASE),
        Regex("""\btotal\s+(ttc|[àa]\s+payer|pay[ée]|eur|€)""", RegexOption.IGNORE_CASE),
        Regex("""\bmontant\s+(total|ttc)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b[àa]\s+payer\b""", RegexOption.IGNORE_CASE),
        Regex("""^\s*total\b""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)),
    )
    private val NOT_TOTAL = Regex("""sous[\s-]?total|total\s+ht|\bht\b|tva|remise|économis|economis|articles?""", RegexOption.IGNORE_CASE)

    private val HEADER_NOISE = Regex(
        """ticket|facture|invoice|bienvenue|merci|t[ée]l|tel\b|www|http|siret|siren|rcs|tva|rue|avenue|bd\b|cedex|caisse|date|\d{5}""",
        RegexOption.IGNORE_CASE,
    )

    private val MONTHS = mapOf(
        "jan" to 1, "fe" to 2, "fé" to 2, "mar" to 3, "av" to 4, "mai" to 5, "juin" to 6,
        "juil" to 7, "ao" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "de" to 12, "dé" to 12,
    )

    fun parse(text: String, today: LocalDate = LocalDate.now()): ParsedReceipt {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return ParsedReceipt(
            store = storeOf(text, lines),
            purchaseDate = dateOf(text, today),
            totalCents = totalOf(lines),
        )
    }

    private fun storeOf(text: String, lines: List<String>): String {
        // OCR often adds stray dots or quotes inside words ("BOUL.ANGER"), so compare without punctuation.
        val plain = lettersOnly(text)
        KNOWN_STORES.firstOrNull { Regex("""\b${Regex.escape(lettersOnly(it))}\b""").containsMatchIn(plain) }
            ?.let { return it }
        // Otherwise the store name is usually one of the first lines, in capitals.
        return lines.take(6)
            .filter { line -> line.count(Char::isLetter) >= 3 && !HEADER_NOISE.containsMatchIn(line) }
            .maxByOrNull { line -> line.count(Char::isUpperCase) - lines.indexOf(line) }
            ?.let(::prettify)
            .orEmpty()
    }

    private fun dateOf(text: String, today: LocalDate): LocalDate? {
        fun plausible(d: LocalDate?) = d?.takeIf { it.year >= 2000 && !it.isAfter(today.plusDays(1)) }

        // A date right after "Date de commande", "Date :" etc. wins over other dates (delivery, due date...).
        DATE_LABEL.findAll(text).forEach { label ->
            val after = text.substring(label.range.last + 1).take(40)
            datesIn(after).firstNotNullOfOrNull(::plausible)?.let { return it }
        }
        // Otherwise the first date that isn't in the future (skips "valid until 2030"-style dates).
        return datesIn(text).firstNotNullOfOrNull(::plausible)
    }

    /** All dates in [text], in reading order. */
    private fun datesIn(text: String): List<LocalDate> {
        val numeric = NUMERIC_DATE.findAll(text).map { m ->
            val (d, mo, y) = m.destructured
            m.range.first to toDate(normaliseYear(y.toInt()), mo.toInt(), d.toInt())
        }
        val iso = ISO_DATE.findAll(text).map { m ->
            val (y, mo, d) = m.destructured
            m.range.first to toDate(y.toInt(), mo.toInt(), d.toInt())
        }
        val written = TEXT_DATE.findAll(text).map { m ->
            val (d, month, y) = m.destructured
            m.range.first to toDate(y.toInt(), monthNumber(month), d.toInt())
        }
        return (numeric + iso + written).sortedBy { it.first }.mapNotNull { it.second }.toList()
    }

    private fun totalOf(lines: List<String>): Long? {
        for (label in TOTAL_LABELS) {
            lines.forEachIndexed { i, line ->
                if (label.containsMatchIn(line) && !NOT_TOTAL.containsMatchIn(line)) {
                    // The amount is on the same line, or alone on the next one (common in OCR output).
                    val amount = AMOUNT.findAll(line).lastOrNull() ?: lines.getOrNull(i + 1)?.let { AMOUNT.find(it) }
                    amount?.let { return VoucherTextParser.parseCents(it.groupValues[1]) }
                }
            }
        }
        // Fallback: the largest amount on the receipt is usually the total.
        return lines.flatMap { AMOUNT.findAll(it).toList() }
            .mapNotNull { VoucherTextParser.parseCents(it.groupValues[1]) }
            .maxOrNull()
    }

    private fun lettersOnly(value: String): String =
        value.lowercase(Locale.FRENCH).replace(Regex("""[^\p{L}\d\s&]"""), "")

    private fun normaliseYear(year: Int) = if (year < 100) 2000 + year else year

    private fun monthNumber(name: String): Int {
        val lower = name.lowercase(Locale.FRENCH)
        return MONTHS.entries.firstOrNull { lower.startsWith(it.key) }?.value ?: 0
    }

    private fun toDate(year: Int, month: Int, day: Int): LocalDate? = try {
        LocalDate.of(year, month, day)
    } catch (_: DateTimeException) {
        null
    }

    private fun prettify(value: String): String =
        value.lowercase(Locale.FRENCH).split(" ").filter { it.isNotBlank() }
            .joinToString(" ") { word -> word.replaceFirstChar { it.titlecase(Locale.FRENCH) } }
}
