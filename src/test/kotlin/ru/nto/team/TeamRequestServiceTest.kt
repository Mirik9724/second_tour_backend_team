package ru.nto.team

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Optional

/**
 * `Mockito.any()` возвращает `null`, а параметры репозитория в Kotlin не принимают `null`.
 * Хелперы регистрируют matcher и подставляют непустое значение-заглушку.
 */
private fun anyPassRequest(): PassRequest = Mockito.any(PassRequest::class.java) ?: PassRequest()
private fun anyString(): String = Mockito.any(String::class.java) ?: ""
private fun anyStatuses(): Collection<RequestStatus> {
    @Suppress("UNCHECKED_CAST")
    val matcher = Mockito.any(Collection::class.java) as Collection<RequestStatus>?
    return matcher ?: emptyList()
}
private fun anyDateTime(): LocalDateTime = Mockito.any(LocalDateTime::class.java) ?: LocalDateTime.MIN

/** Проверки доменной логики: коды, переходы, дубликаты, отметки времени. */
class TeamRequestServiceTest {
    private val staffRepository = Mockito.mock(StaffRepository::class.java)
    private val passRequestRepository = Mockito.mock(PassRequestRepository::class.java)
    private val clock: Clock = Clock.fixed(Instant.parse("2026-10-14T07:00:00Z"), ZoneId.of("Europe/Moscow"))
    private val service = RequestService(staffRepository, passRequestRepository, clock)
    private val staffService = StaffService(staffRepository)

    private val staff = Staff(id = 1, code = "1111", fullName = "Иванов Иван Иванович")

    private fun givenStaff(code: String = "1111") {
        Mockito.`when`(staffRepository.findByCode(code)).thenReturn(staff)
    }

    private fun request(
        status: RequestStatus = RequestStatus.PENDING,
        phone: String = "+79991234567",
    ) = PassRequest(
        id = 10,
        host = staff,
        fullName = "Гость Первый",
        phone = phone,
        organization = null,
        purpose = "Рабочая встреча",
        validFrom = LocalDateTime.of(2026, 10, 14, 10, 0),
        validTo = LocalDateTime.of(2026, 10, 14, 11, 0),
        status = status,
        comment = null,
        createdAt = LocalDateTime.of(2026, 10, 9, 9, 0),
        updatedAt = LocalDateTime.of(2026, 10, 9, 9, 0),
    )

    private fun createBody(
        fullName: String? = "Гость Первый",
        phone: String? = "+79991234567",
        organization: String? = null,
        purpose: String? = "Рабочая встреча",
        validFrom: String? = "2026-10-14T10:00:00",
        validTo: String? = "2026-10-14T11:00:00",
    ) = CreateRequestBody(fullName, phone, organization, purpose, validFrom, validTo)

    @Test
    fun `профиль известного сотрудника`() {
        givenStaff()
        assertEquals("Иванов Иван Иванович", staffService.profile("1111").name)
    }

    @Test
    fun `неверный формат кода даёт 400`() {
        val error = assertThrows<ApiException> { staffService.profile("11") }
        assertEquals(400, error.status)
        assertEquals("Invalid code format", error.message)
    }

    @Test
    fun `неизвестный код даёт 401`() {
        val error = assertThrows<ApiException> { staffService.profile("9999") }
        assertEquals(401, error.status)
        assertEquals("Unauthorized", error.message)
    }

    @Test
    fun `список отдаёт заявки сотрудника`() {
        givenStaff()
        Mockito.`when`(
            passRequestRepository.findAllByHostIdOrderByValidFromAscIdAsc(1),
        ).thenReturn(listOf(request()))
        val items = service.list("1111", null)
        assertEquals(1, items.size)
        assertEquals(10L, items[0].id)
        assertEquals(RequestStatus.PENDING, items[0].status)
    }

    @Test
    fun `список с неизвестным статусом даёт 400`() {
        givenStaff()
        val error = assertThrows<ApiException> { service.list("1111", "SOMETHING") }
        assertEquals(400, error.status)
        assertEquals("Invalid status", error.message)
    }

    @Test
    fun `чужая заявка даёт 404`() {
        givenStaff()
        Mockito.`when`(passRequestRepository.findByIdAndHostId(10, 1)).thenReturn(null)
        val error = assertThrows<ApiException> { service.details("1111", 10) }
        assertEquals(404, error.status)
        assertEquals("Request not found", error.message)
    }

    @Test
    fun `создание заявки сохраняет PENDING и отметки времени`() {
        givenStaff()
        Mockito.`when`(
            passRequestRepository.findOverlapping(
                Mockito.anyLong(), anyString(), anyStatuses(), anyDateTime(), anyDateTime(),
            ),
        ).thenReturn(emptyList())
        Mockito.`when`(passRequestRepository.save(anyPassRequest())).thenAnswer { it.getArgument(0) }

        val created = service.create("1111", createBody())
        assertEquals(RequestStatus.PENDING, created.status)
        assertNull(created.comment)
        assertNull(created.organization)
        assertEquals(LocalDateTime.of(2026, 10, 14, 10, 0), created.createdAt)
        assertEquals(LocalDateTime.of(2026, 10, 14, 10, 0), created.updatedAt)
        assertEquals(LocalDateTime.of(2026, 10, 14, 10, 0), created.validFrom)
    }

    @Test
    fun `ошибки полей создания возвращаются вместе`() {
        givenStaff()
        val error = assertThrows<FieldErrorsException> {
            service.create("1111", createBody(fullName = "Ива", phone = "8999"))
        }
        assertEquals(setOf("fullName", "phone"), error.errors.keys)
    }

    @Test
    fun `дубликат даёт 409`() {
        givenStaff()
        Mockito.`when`(
            passRequestRepository.findOverlapping(
                Mockito.anyLong(), anyString(), anyStatuses(), anyDateTime(), anyDateTime(),
            ),
        ).thenReturn(listOf(request()))
        val error = assertThrows<ApiException> { service.create("1111", createBody()) }
        assertEquals(409, error.status)
        assertEquals("Duplicate request", error.message)
    }

    @Test
    fun `отмена из PENDING меняет статус`() {
        givenStaff()
        val entity = request()
        Mockito.`when`(passRequestRepository.findByIdAndHostId(10, 1)).thenReturn(entity)
        Mockito.`when`(passRequestRepository.save(anyPassRequest())).thenAnswer { it.getArgument(0) }

        val cancelled = service.cancel("1111", 10)
        assertEquals(RequestStatus.CANCELLED, cancelled.status)
        assertEquals(LocalDateTime.of(2026, 10, 14, 10, 0), cancelled.updatedAt)
    }

    @Test
    fun `отмена рассмотренной заявки даёт 409`() {
        givenStaff()
        Mockito.`when`(passRequestRepository.findByIdAndHostId(10, 1)).thenReturn(request(RequestStatus.APPROVED))
        val error = assertThrows<ApiException> { service.cancel("1111", 10) }
        assertEquals(409, error.status)
        assertEquals("Invalid status transition", error.message)
    }

    @Test
    fun `одобрение охраны игнорирует комментарий`() {
        Mockito.`when`(passRequestRepository.findById(10)).thenReturn(Optional.of(request()))
        Mockito.`when`(passRequestRepository.save(anyPassRequest())).thenAnswer { it.getArgument(0) }

        val decided = service.decide(10, DecisionBody("APPROVED", "неважно"))
        assertEquals(RequestStatus.APPROVED, decided.status)
        assertNull(decided.comment)
    }

    @Test
    fun `отклонение сохраняет комментарий`() {
        Mockito.`when`(passRequestRepository.findById(10)).thenReturn(Optional.of(request()))
        Mockito.`when`(passRequestRepository.save(anyPassRequest())).thenAnswer { it.getArgument(0) }

        val decided = service.decide(10, DecisionBody("REJECTED", "Сотрудник отсутствует"))
        assertEquals(RequestStatus.REJECTED, decided.status)
        assertEquals("Сотрудник отсутствует", decided.comment)
    }

    @Test
    fun `решение с неверным статусом даёт ошибку поля`() {
        Mockito.`when`(passRequestRepository.findById(10)).thenReturn(Optional.of(request()))
        val error = assertThrows<FieldErrorsException> { service.decide(10, DecisionBody("CANCELLED", null)) }
        assertEquals(setOf("status"), error.errors.keys)
    }

    @Test
    fun `решение по отсутствующей заявке даёт 404`() {
        Mockito.`when`(passRequestRepository.findById(99)).thenReturn(Optional.empty())
        val error = assertThrows<ApiException> { service.decide(99, DecisionBody("APPROVED", null)) }
        assertEquals(404, error.status)
    }

    @Test
    fun `решение по рассмотренной заявке даёт 409`() {
        Mockito.`when`(passRequestRepository.findById(10)).thenReturn(Optional.of(request(RequestStatus.REJECTED)))
        val error = assertThrows<ApiException> { service.decide(10, DecisionBody("APPROVED", null)) }
        assertEquals(409, error.status)
        assertEquals("Invalid status transition", error.message)
    }
}
