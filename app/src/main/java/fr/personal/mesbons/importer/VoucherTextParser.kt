package fr.personal.mesbons.importer

import fr.personal.mesbons.data.ValueType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/** Fields read from a voucher document. Anything not found is left empty for the user to fill in. */
data class ParsedVoucher(
    val brand: String = "",
    val title: String = "",
    val valueType: ValueType = ValueType.AMOUNT,
    /** Cents for AMOUNT, count for UNITS; null when not found. */
    val value: Long? = null,
    val unitLabel: String = "",
    val code: String = "",
    val pin: String = "",
    val expiryDate: LocalDate? = null,
    val orderRef: String = "",
    val issuer: String = "",
    val balanceUrl: String = "",
    val websiteUrl: String = "",
    val supportUrl: String = "",
)

/**
 * Extracts voucher fields from the text of a PDF.
 *
 * Tuned for the BoursoBank / Reduc Factory e-vouchers ("VOTRE E-CARTE CADEAU LEROY MERLIN", "VOTRE CINECARTE PATHE"),
 * but every rule is generic French wording, so other e-vouchers usually parse at least partially.
 */
object VoucherTextParser {
    private val FRENCH_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    private val ORDER_REF = Regex("""N°\s*([A-Z0-9]{4,})""")
    /** Uppercase title up to the face value; allows "FNAC | DARTY", "M&M'S", "A/B". */
    private val TITLE = Regex("""VOTRE\s+([A-ZÀ-Ý0-9'’ |&/+-]+?)\s+(?=\d)""")

    /** "Le solde ... peuvent être communiqués ... au 08 21 08 10 30": a balance hotline when there's no web page. */
    private val BALANCE_PHONE = Regex("""solde.{0,250}?\bau\s+(0\d(?:[ .]?\d{2}){4})""", RegexOption.IGNORE_CASE)
    private val AMOUNT = Regex("""(\d{1,3}(?:[  .]\d{3})*,\d{2}|\d+)\s*(?:€|EUR\b)""")
    private val UNITS = Regex("""\b(\d{1,3})\s+((?:places?|billets?|entrées?|séances?)(?:\s+de\s+[\p{L}]+)?)""", RegexOption.IGNORE_CASE)
    private val EXPIRY = Regex("""(?:jusqu['’]au|expire le|validité\s*:?)\s*(\d{2}/\d{2}/\d{4})""", RegexOption.IGNORE_CASE)
    private val ANY_DATE = Regex("""\b(\d{2}/\d{2}/\d{4})\b""")
    private val CODE = Regex("""(?:Votre\s+)?code\s*(?:carte|e-billet)?\s*:\s*([A-Za-z0-9-]{4,})""", RegexOption.IGNORE_CASE)
    private val PIN = Regex("""(?:Code\s+)?PIN\s*:\s*(\d{3,8})""", RegexOption.IGNORE_CASE)

    /** Product words in front of the brand name, longest first so "E-CARTE CADEAU" wins over "E-CARTE". */
    private val PRODUCT_PREFIXES = listOf(
        "E-CARTE CADEAU", "CARTE CADEAU", "E-CARTE", "CINECARTE", "CINÉCARTE", "E-BILLET", "BILLET",
        "BON D'ACHAT", "BON D’ACHAT", "CHEQUE CADEAU", "CHÈQUE CADEAU", "E-CHEQUE", "E-CHÈQUE",
    )

    fun parse(rawText: String, links: List<String> = emptyList()): ParsedVoucher {
        val text = rawText.replace(Regex("""\s+"""), " ").trim()
        val title = TITLE.find(text)?.groupValues?.get(1)?.trim().orEmpty()
        val afterTitle = if (title.isEmpty()) text else text.substringAfter(title)

        val amount = AMOUNT.find(afterTitle)
        val units = UNITS.find(afterTitle)
        // Whichever value appears first after the title is the voucher's face value.
        val useUnits = units != null && (amount == null || units.range.first < amount.range.first)

        return ParsedVoucher(
            brand = brandOf(title),
            title = prettify(title),
            valueType = if (useUnits) ValueType.UNITS else ValueType.AMOUNT,
            value = if (useUnits) units!!.groupValues[1].toLong() else amount?.let { parseCents(it.groupValues[1]) },
            unitLabel = if (useUnits) units!!.groupValues[2].lowercase(Locale.FRENCH) else "",
            code = CODE.find(text)?.groupValues?.get(1).orEmpty(),
            pin = PIN.find(text)?.groupValues?.get(1).orEmpty(),
            expiryDate = (EXPIRY.find(text) ?: ANY_DATE.find(text))?.groupValues?.get(1)?.let(::parseDate),
            orderRef = ORDER_REF.find(text)?.groupValues?.get(1).orEmpty(),
            issuer = issuerOf(text),
            balanceUrl = links.firstOrNull { BALANCE_HINTS.any(it.lowercase()::contains) }
                ?: BALANCE_PHONE.find(text)?.let { "tel:" + it.groupValues[1].filter(Char::isDigit) }
                ?: "",
            supportUrl = links.firstOrNull { "contact" in it.lowercase() }.orEmpty(),
            websiteUrl = links.firstOrNull { link ->
                "contact" !in link.lowercase() && BALANCE_HINTS.none(link.lowercase()::contains)
            }.orEmpty(),
        )
    }

    private val BALANCE_HINTS = listOf("consultation", "solde", "balance")

    /** "50,00" -> 5000, "1 234,50" -> 123450, "20" -> 2000, "12.50" -> 1250. */
    fun parseCents(value: String): Long? {
        val compact = value.trim().replace(Regex("""[\s  ]"""), "")
        // With a decimal comma, dots are thousand separators; otherwise a dot is the decimal mark.
        val normalized = if (',' in compact) compact.replace(".", "").replace(',', '.') else compact
        return normalized.toBigDecimalOrNull()?.movePointRight(2)?.toLong()
    }

    private fun parseDate(value: String): LocalDate? = try {
        LocalDate.parse(value, FRENCH_DATE)
    } catch (_: DateTimeParseException) {
        null
    }

    private fun brandOf(title: String): String {
        val upper = title.uppercase(Locale.FRENCH)
        val prefix = PRODUCT_PREFIXES.firstOrNull { upper.startsWith("$it ") }
        val brand = if (prefix != null) title.substring(prefix.length).trim() else title
        // "FNAC | DARTY" -> "Fnac Darty"
        return prettify(brand.replace(Regex("""\s*\|\s*"""), " "))
    }

    private fun issuerOf(text: String): String {
        val lower = text.lowercase()
        return when {
            "boursobank" in lower || "boursorama" in lower -> "BoursoBank"
            "reduc factory" in lower -> "Reduc Factory"
            else -> ""
        }
    }

    /** "LEROY MERLIN" -> "Leroy Merlin", "E-CARTE CADEAU" -> "E-Carte Cadeau". */
    private fun prettify(value: String): String =
        value.lowercase(Locale.FRENCH).split(" ").joinToString(" ") { word ->
            word.split("-").joinToString("-") { part -> part.replaceFirstChar { it.titlecase(Locale.FRENCH) } }
        }
}
