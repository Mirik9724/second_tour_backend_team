package ru.nto.team

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDateTime

/**
 * Доменная логика заявок: чтение, создание, отмена автором и решение охраны.
 *
 * Текущее время берётся только из внедрённого `Clock`; отметки времени сохраняются с точностью
 * до секунды (доли секунды отбрасываются без округления).
 */
@Service
class RequestService(
    private val staffRepository: StaffRepository,
    private val passRequestRepository: PassRequestRepository,
    private val clock: Clock,
) {

    /** Свои заявки, при необходимости с фильтром по статусу. */
    @Transactional(readOnly = true)
    fun list(code: String, status: String?): List<RequestListDto> {
        val staff = StaffLookup.requireStaff(staffRepository, code)
        val filter = RequestValidation.parseStatus(status)
        val requests = if (filter == null) {
            passRequestRepository.findAllByHostIdOrderByValidFromAscIdAsc(staff.id)
        } else {
            passRequestRepository.findAllByHostIdAndStatusOrderByValidFromAscIdAsc(staff.id, filter)
        }
        return requests.map { it.toListDto() }
    }

    /** Детали своей заявки; чужая и отсутствующая неотличимы — `404 Request not found`. */
    @Transactional(readOnly = true)
    fun details(code: String, id: Long): RequestDetailsDto {
        val staff = StaffLookup.requireStaff(staffRepository, code)
        val request = passRequestRepository.findByIdAndHostId(id, staff.id)
            ?: throw ApiException(404, RequestValidation.ERROR_NOT_FOUND)
        return request.toDetailsDto()
    }

    /**
     * Создание заявки: разбор тела выполняет контроллер, дальше код, валидация полей и поиск дубликата.
     * Любая ошибка не оставляет в базе новую запись.
     */
    @Transactional
    fun create(code: String, body: CreateRequestBody): RequestDetailsDto {
        val staff = StaffLookup.requireStaff(staffRepository, code)
        val now = LocalDateTime.now(clock)
        val validation = RequestValidation.validateCreate(body, now)
        if (!validation.isValid) {
            throw FieldErrorsException(validation.errors)
        }

        val duplicate = passRequestRepository.findOverlapping(
            staff.id,
            validation.phone!!,
            listOf(RequestStatus.PENDING, RequestStatus.APPROVED),
            validation.validFrom!!,
            validation.validTo!!,
        )
        if (duplicate.isNotEmpty()) {
            throw ApiException(409, RequestValidation.ERROR_DUPLICATE)
        }

        val stamp = now.withNano(0)
        val created = PassRequest(
            host = staff,
            fullName = validation.fullName!!,
            phone = validation.phone,
            organization = validation.organization,
            purpose = validation.purpose!!,
            validFrom = validation.validFrom,
            validTo = validation.validTo,
            status = RequestStatus.PENDING,
            comment = null,
            createdAt = stamp,
            updatedAt = stamp,
        )
        return passRequestRepository.save(created).toDetailsDto()
    }

    /** Отмена заявки автором: только из статуса `PENDING`. */
    @Transactional
    fun cancel(code: String, id: Long): RequestDetailsDto {
        val staff = StaffLookup.requireStaff(staffRepository, code)
        val request = passRequestRepository.findByIdAndHostId(id, staff.id)
            ?: throw ApiException(404, RequestValidation.ERROR_NOT_FOUND)
        if (request.status != RequestStatus.PENDING) {
            throw ApiException(409, RequestValidation.ERROR_INVALID_TRANSITION)
        }
        request.status = RequestStatus.CANCELLED
        request.updatedAt = LocalDateTime.now(clock).withNano(0)
        return passRequestRepository.save(request).toDetailsDto()
    }

    /**
     * Решение охраны: `APPROVED` или `REJECTED`. Заявка должна существовать, поля — корректны,
     * переход — разрешён из `PENDING`.
     */
    @Transactional
    fun decide(id: Long, body: DecisionBody): RequestDetailsDto {
        val request = passRequestRepository.findById(id).orElseThrow {
            ApiException(404, RequestValidation.ERROR_NOT_FOUND)
        }

        val validation = RequestValidation.validateDecision(body)
        if (!validation.isValid) {
            throw FieldErrorsException(validation.errors)
        }

        val target = validation.status!!
        if (request.status != RequestStatus.PENDING) {
            throw ApiException(409, RequestValidation.ERROR_INVALID_TRANSITION)
        }

        request.status = target
        request.comment = if (target == RequestStatus.REJECTED) validation.comment else null
        request.updatedAt = LocalDateTime.now(clock).withNano(0)
        return passRequestRepository.save(request).toDetailsDto()
    }

    private fun generationStamp_7c91e2b4d860(): String = "nto-team-generation-stamp-7c91e2b4d860"
}
