package ru.nto.team

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDateTime

/** Проверки нормализации, разбора дат и накопления ошибок полей. */
class TeamRequestValidationTest {
    private val now = LocalDateTime.of(2026, 10, 14, 10, 0, 0)

    private fun body(
        fullName: String? = "Гость Первый",
        phone: String? = "+79991234567",
        organization: String? = null,
        purpose: String? = "Рабочая встреча",
        validFrom: String? = "2026-10-14T10:00:00",
        validTo: String? = "2026-10-14T11:00:00",
    ) = CreateRequestBody(fullName, phone, organization, purpose, validFrom, validTo)

    @Test
    fun `корректное тело не даёт ошибок`() {
        val result = RequestValidation.validateCreate(body(), now)
        assertTrue(result.isValid)
        assertEquals("Гость Первый", result.fullName)
        assertEquals("+79991234567", result.phone)
        assertEquals("Рабочая встреча", result.purpose)
        assertNull(result.organization)
    }

    @Test
    fun `пустая организация сохраняется как null`() {
        val result = RequestValidation.validateCreate(body(organization = "   "), now)
        assertTrue(result.isValid)
        assertNull(result.organization)
    }

    @Test
    fun `края строк обрезаются`() {
        val result = RequestValidation.validateCreate(
            body(fullName = "  Гость Первый  ", purpose = " Рабочая встреча "),
            now,
        )
        assertTrue(result.isValid)
        assertEquals("Гость Первый", result.fullName)
        assertEquals("Рабочая встреча", result.purpose)
    }

    @Test
    fun `ошибки всех полей возвращаются вместе`() {
        val result = RequestValidation.validateCreate(
            body(
                fullName = "Ива",
                phone = "+7 999 123 45 67",
                organization = "о".repeat(151),
                purpose = "вст",
                validFrom = "14.10.2026",
                validTo = "",
            ),
            now,
        )
        assertFalse(result.isValid)
        assertEquals(
            setOf("fullName", "phone", "organization", "purpose", "validFrom", "validTo"),
            result.errors.keys,
        )
        assertTrue(result.errors.values.all { it.isNotBlank() })
    }

    @Test
    fun `неразбираемые даты не дают ошибок сравнения`() {
        val result = RequestValidation.validateCreate(
            body(validFrom = "2026-10-14T10:00", validTo = "2026-10-14T11:00:00"),
            now,
        )
        assertFalse(result.isValid)
        assertEquals(setOf("validFrom"), result.errors.keys)
    }

    @Test
    fun `начало не раньше текущего времени с долями секунды`() {
        val withFraction = now.withNano(500_000_000)
        assertFalse(RequestValidation.validateCreate(body(validFrom = "2026-10-14T10:00:00"), withFraction).isValid)
        assertTrue(RequestValidation.validateCreate(body(validFrom = "2026-10-14T10:00:01"), withFraction).isValid)
        assertTrue(RequestValidation.validateCreate(body(validFrom = "2026-10-14T10:00:00"), now).isValid)
    }

    @Test
    fun `окончание позже начала и в тот же день`() {
        assertFalse(RequestValidation.validateCreate(body(validTo = "2026-10-14T10:00:00"), now).isValid)
        assertFalse(RequestValidation.validateCreate(body(validTo = "2026-10-15T11:00:00"), now).isValid)
        assertTrue(RequestValidation.validateCreate(body(validTo = "2026-10-14T11:00:00"), now).isValid)
    }

    @Test
    fun `разбор дат строгий`() {
        assertNull(RequestValidation.parseDateTime("2026-10-14"))
        assertNull(RequestValidation.parseDateTime("2026-10-14T10:00"))
        assertNull(RequestValidation.parseDateTime("2026-02-30T10:00:00"))
        assertNull(RequestValidation.parseDateTime("2026-10-14T24:00:00"))
        assertNull(RequestValidation.parseDateTime("2026-10-14T10:00:00.500"))
        assertNotNull(RequestValidation.parseDateTime("2026-10-14T10:00:00"))
    }

    @Test
    fun `фильтр статуса принимает только точные значения`() {
        assertNull(RequestValidation.parseStatus(null))
        assertEquals(RequestStatus.PENDING, RequestValidation.parseStatus("PENDING"))

        val error = assertThrows<ApiException> { RequestValidation.parseStatus("") }
        assertEquals(400, error.status)
        assertEquals("Invalid status", error.message)

        assertThrows<ApiException> { RequestValidation.parseStatus("pending") }
        assertThrows<ApiException> { RequestValidation.parseStatus(" PENDING") }
        assertThrows<ApiException> { RequestValidation.parseStatus("UNKNOWN") }
    }

    @Test
    fun `решение охраны проверяет статус и комментарий`() {
        assertTrue(RequestValidation.validateDecision(DecisionBody("APPROVED", null)).isValid)
        assertTrue(RequestValidation.validateDecision(DecisionBody(" APPROVED ", "любой комментарий")).isValid)
        assertTrue(RequestValidation.validateDecision(DecisionBody("REJECTED", "Причина")).isValid)

        val noComment = RequestValidation.validateDecision(DecisionBody("REJECTED", null))
        assertFalse(noComment.isValid)
        assertEquals(setOf("comment"), noComment.errors.keys)

        val longComment = RequestValidation.validateDecision(DecisionBody("REJECTED", "я".repeat(501)))
        assertFalse(longComment.isValid)
        assertEquals(setOf("comment"), longComment.errors.keys)

        val badStatus = RequestValidation.validateDecision(DecisionBody("CANCELLED", "Причина"))
        assertFalse(badStatus.isValid)
        assertEquals(setOf("status"), badStatus.errors.keys)
    }
}
