package fr.personal.mesbons.importer

import fr.personal.mesbons.data.ValueType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Fixtures mirror the real BoursoBank PDFs' extracted text, with codes and PINs replaced by fake values. */
class VoucherTextParserTest {

    private val giftCardText = """
        REDUC FACTORY - N°AB12CD
        VOTRE E-CARTE CADEAU
        LEROY MERLIN
        50,00 €
        Valable jusqu'au
        14/06/2027
         inclus
        Votre code :
        11112222333344445555
        Code PIN :
        0123
        Comment utiliser ma carte cadeau Leroy Merlin ?
        Carte cadeau valable 1 an ... dans la limite de 3000€ Conditions d'utilisation
        Une question ? Rendez-vous sur : https://contact-boursobank.qwertys.fr
    """.trimIndent()

    private val cinemaText = """
        REDUC FACTORY	-	N°ZZ99YY
        VOTRE	CINECARTE
        PATHE
        1	place	de	cinéma
        Valable	jusqu'au
        30/11/2026
        	inclus
        Votre	code	:
        ABCDE1234
        Code	PIN	:
        9876
        Cinécarte valable pour une séance standard ... limitées à 20 places par adhérent et par an.
    """.trimIndent()

    private val giftCardLinks = listOf(
        "https://www.leroymerlin.fr/cartes-cadeaux/consultation.html",
        "https://www.leroymerlin.fr/cartes-cadeaux",
        "https://contact-boursobank.qwertys.fr/",
    )

    @Test
    fun `parses gift card with amount`() {
        val parsed = VoucherTextParser.parse(giftCardText, giftCardLinks)

        assertEquals("Leroy Merlin", parsed.brand)
        assertEquals("E-Carte Cadeau Leroy Merlin", parsed.title)
        assertEquals(ValueType.AMOUNT, parsed.valueType)
        assertEquals(5000L, parsed.value)
        assertEquals(LocalDate.of(2027, 6, 14), parsed.expiryDate)
        assertEquals("11112222333344445555", parsed.code)
        assertEquals("0123", parsed.pin)
        assertEquals("AB12CD", parsed.orderRef)
        assertEquals("BoursoBank", parsed.issuer)
    }

    @Test
    fun `classifies links`() {
        val parsed = VoucherTextParser.parse(giftCardText, giftCardLinks)

        assertEquals("https://www.leroymerlin.fr/cartes-cadeaux/consultation.html", parsed.balanceUrl)
        assertEquals("https://www.leroymerlin.fr/cartes-cadeaux", parsed.websiteUrl)
        assertEquals("https://contact-boursobank.qwertys.fr/", parsed.supportUrl)
    }

    @Test
    fun `parses cinema ticket with units and tab separated text`() {
        val parsed = VoucherTextParser.parse(cinemaText, listOf("https://pathe.com/fr/"))

        assertEquals("Pathe", parsed.brand)
        assertEquals(ValueType.UNITS, parsed.valueType)
        assertEquals(1L, parsed.value)
        assertEquals("place de cinéma", parsed.unitLabel)
        assertEquals(LocalDate.of(2026, 11, 30), parsed.expiryDate)
        assertEquals("ABCDE1234", parsed.code)
        assertEquals("9876", parsed.pin)
        assertEquals("ZZ99YY", parsed.orderRef)
        assertEquals("", parsed.balanceUrl)
        assertEquals("https://pathe.com/fr/", parsed.websiteUrl)
    }

    private val fnacText = """
        REDUC	FACTORY	-	N°QQ11RR
        VOTRE	E-CARTE	CADEAU
        FNAC	|	DARTY
        30,93	€
        Valable	jusqu'au
        08/05/2027
        	inclus
        Votre	code	:
        1234567890123456789
        Code	PIN	:
        4321
        Non valable sur les produits Marketplace
        Votre carte est déjà activée. Le solde et la date de validité de la carte peuvent être communiqués au point
        accueil des magasins Fnac et Darty et
        au 08 21 08 10 30 (0.12 euros/min).
    """.trimIndent()

    @Test
    fun `parses Fnac Darty card with pipe in title and balance phone`() {
        val links = listOf(
            "http://www.fnac.com/", "https://www.fnac.com/", "http://www.darty.com/",
            "https://contact-boursobank.qwertys.fr/",
        )
        val parsed = VoucherTextParser.parse(fnacText, links)

        assertEquals("Fnac Darty", parsed.brand)
        assertEquals("E-Carte Cadeau Fnac | Darty", parsed.title)
        assertEquals(3093L, parsed.value)
        assertEquals(LocalDate.of(2027, 5, 8), parsed.expiryDate)
        assertEquals("1234567890123456789", parsed.code)
        assertEquals("4321", parsed.pin)
        assertEquals("tel:0821081030", parsed.balanceUrl)
        assertEquals("http://www.fnac.com/", parsed.websiteUrl)
    }

    @Test
    fun `unknown document leaves fields empty`() {
        val parsed = VoucherTextParser.parse("Hello world")

        assertEquals("", parsed.brand)
        assertEquals(null, parsed.value)
        assertEquals(null, parsed.expiryDate)
        assertEquals("", parsed.code)
    }

    @Test
    fun `parses amounts in cents`() {
        assertEquals(5000L, VoucherTextParser.parseCents("50,00"))
        assertEquals(123450L, VoucherTextParser.parseCents("1 234,50"))
        assertEquals(2000L, VoucherTextParser.parseCents("20"))
        assertEquals(1250L, VoucherTextParser.parseCents("12.50"))
    }
}
