package fr.personal.mesbons.importer

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ReceiptTextParserTest {
    private val today = LocalDate.of(2026, 11, 30)

    @Test
    fun `parses a store ticket from OCR`() {
        val ocr = """
            BOULANGER
            Centre Commercial Velizy 2
            78140 VELIZY
            Tel 01 23 45 67 89
            Ticket 0042 Caisse 3
            12/03/2026 14:32
            ASPIRATEUR BALAI XYZ      249,99
            EXTENSION GARANTIE         29,00
            SOUS-TOTAL                278,99
            TOTAL TTC
            278,99 EUR
            dont TVA 20%               46,50
            CB                        278,99
            Merci de votre visite
        """.trimIndent()

        val parsed = ReceiptTextParser.parse(ocr, today)

        assertEquals("Boulanger", parsed.store)
        assertEquals(LocalDate.of(2026, 3, 12), parsed.purchaseDate)
        assertEquals(27899L, parsed.totalCents)
    }

    @Test
    fun `parses an online invoice using the invoice date`() {
        val invoice = """
            Facture
            Date de facturation / Date de livraison 18 février 2026
            Date de commande : 15 février 2026
            Numéro de commande 402-1234567-1234567
            Casque audio sans fil    1   199,00 €
            Total HT                     165,83 €
            TVA 20 %                      33,17 €
            Montant total TTC            199,00 €
            Vendu par Amazon EU S.à r.l.
        """.trimIndent()

        val parsed = ReceiptTextParser.parse(invoice, today)

        assertEquals("Amazon", parsed.store)
        assertEquals(LocalDate.of(2026, 2, 18), parsed.purchaseDate)
        assertEquals(19900L, parsed.totalCents)
    }

    @Test
    fun `unknown store is taken from the capitalised header line`() {
        val ocr = """
            QUINCAILLERIE DUPONT
            12 rue de la Paix
            75002 PARIS
            05.09.25
            PERCEUSE 89.90
            A PAYER 89.90
        """.trimIndent()

        val parsed = ReceiptTextParser.parse(ocr, today)

        assertEquals("Quincaillerie Dupont", parsed.store)
        assertEquals(LocalDate.of(2025, 9, 5), parsed.purchaseDate)
        assertEquals(8990L, parsed.totalCents)
    }

    @Test
    fun `ignores future dates and falls back to the largest amount`() {
        val ocr = """
            MAGASIN
            Garantie jusqu'au 01/01/2030
            Achat le 02/11/2026
            Article 15,00
            Article 25,50
        """.trimIndent()

        val parsed = ReceiptTextParser.parse(ocr, today)

        assertEquals(LocalDate.of(2026, 11, 2), parsed.purchaseDate)
        assertEquals(2550L, parsed.totalCents)
    }

    @Test
    fun `recognises a known store despite OCR punctuation`() {
        assertEquals("Boulanger", ReceiptTextParser.parse("BOUL.ANGER\n12/03/2026\nTOTAL TTC 10,00", today).store)
    }

    @Test
    fun `empty text gives empty result`() {
        assertEquals(ParsedReceipt(), ReceiptTextParser.parse("", today))
    }
}
