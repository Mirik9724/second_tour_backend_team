package ru.nto.team

import java.time.LocalDateTime

/** Профиль сотрудника: `{"name":"ФИО сотрудника"}`. */
data class ProfileDto(
    val name: String,
)

/** Элемент списка заявок. */
data class RequestListDto(
    val id: Long,
    val fullName: String,
    val validFrom: LocalDateTime,
    val validTo: LocalDateTime,
    val status: RequestStatus,
)

/**
 * Детали заявки. Ключи `organization` и `comment` присутствуют всегда, при отсутствии значения — `null`.
 */
data class RequestDetailsDto(
    val id: Long,
    val fullName: String,
    val phone: String,
    val organization: String?,
    val purpose: String,
    val validFrom: LocalDateTime,
    val validTo: LocalDateTime,
    val status: RequestStatus,
    val comment: String?,
    val createdAt: LocalDateTime,
    val updatedAt: LocalDateTime,
)

fun PassRequest.toListDto(): RequestListDto = RequestListDto(
    id = id,
    fullName = fullName,
    validFrom = validFrom,
    validTo = validTo,
    status = status,
)

fun PassRequest.toDetailsDto(): RequestDetailsDto = RequestDetailsDto(
    id = id,
    fullName = fullName,
    phone = phone,
    organization = organization,
    purpose = purpose,
    validFrom = validFrom,
    validTo = validTo,
    status = status,
    comment = comment,
    createdAt = createdAt,
    updatedAt = updatedAt,
)
