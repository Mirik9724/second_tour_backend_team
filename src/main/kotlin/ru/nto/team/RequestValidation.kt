package ru.nto.team

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle

/** Нормализованные значения полей заявки и все найденные ошибки полей. */
data class CreateValidation(
    val fullName: String? = null,
    val phone: String? = null,
    val organization: String? = null,
    val purpose: String? = null,
    val validFrom: LocalDateTime? = null,
    val validTo: LocalDateTime? = null,
    val errors: Map<String, String> = emptyMap(),
) {
    val isValid: Boolean get() = errors.isEmpty()
}

/** Целевой статус и комментарий решения охраны плюс ошибки полей. */
data class DecisionValidation(
    val status: RequestStatus? = null,
    val comment: String? = null,
    val errors: Map<String, String> = emptyMap(),
) {
    val isValid: Boolean get() = errors.isEmpty()
}

/**
 * Нормализация строк, строгий разбор дат и накопление всех доступных ошибок полей.
 *
 * Правила соответствуют разделу «Создание заявки» задания и таблице `openapi.yaml`.
 */
object RequestValidation {
    /** Дата и время без смещения, ровно `yyyy-MM-dd'T'HH:mm:ss`. */
    private val DATE_TIME: DateTimeFormatter =
        DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss").withResolverStyle(ResolverStyle.STRICT)

    /** Ровно четыре ASCII-символа `A-Z`, `a-z`, `0-9`. */
    private val CODE = Regex("^[A-Za-z0-9]{4}$")

    /** `+7` и ровно десять ASCII-цифр. */
    private val PHONE = Regex("^\\+7\\d{10}$")

    const val ERROR_INVALID_CODE = "Invalid code format"
    const val ERROR_UNAUTHORIZED = "Unauthorized"
    const val ERROR_INVALID_STATUS = "Invalid status"
    const val ERROR_NOT_FOUND = "Request not found"
    const val ERROR_DUPLICATE = "Duplicate request"
    const val ERROR_INVALID_TRANSITION = "Invalid status transition"

    fun isValidCode(code: String): Boolean = CODE.matches(code)

    /**
     * Фильтр по статусу: `null` — параметр не передан; пустое, неизвестное значение, пробелы
     * или другой регистр — ошибка `400 Invalid status`.
     */
    fun parseStatus(raw: String?): RequestStatus? {
        if (raw == null) return null
        return RequestStatus.entries.firstOrNull { it.name == raw }
            ?: throw ApiException(400, ERROR_INVALID_STATUS)
    }

    /** Строгий разбор даты и времени; неразбираемое значение — `null`. */
    fun parseDateTime(raw: String?): LocalDateTime? {
        val value = raw?.trim() ?: return null
        if (value.isEmpty()) return null
        return try {
            LocalDateTime.parse(value, DATE_TIME)
        } catch (e: DateTimeParseException) {
            null
        }
    }

    /** Строка обрезается от крайних пробелов; пустая строка и `null` дают `null`. */
    fun normalizeOptional(raw: String?): String? = raw?.trim()?.ifEmpty { null }

    /**
     * Проверка полей создания заявки. Возвращает все найденные ошибки сразу;
     * сравнение дат выполняется только для успешно разобранных значений.
     *
     * @param now текущее время из `Clock` с точностью до долей секунды.
     */
    fun validateCreate(body: CreateRequestBody, now: LocalDateTime): CreateValidation {
        val errors = linkedMapOf<String, String>()

        val fullName = normalizeOptional(body.fullName)
        val phone = normalizeOptional(body.phone)
        val organization = normalizeOptional(body.organization)
        val purpose = normalizeOptional(body.purpose)
        val validFrom = parseDateTime(body.validFrom)
        val validTo = parseDateTime(body.validTo)

        if (fullName == null || fullName.length !in 5..150) {
            errors["fullName"] = "Укажите ФИО гостя: от 5 до 150 символов"
        }
        if (phone == null || !PHONE.matches(phone)) {
            errors["phone"] = "Укажите телефон в формате +7 и десяти цифр"
        }
        if (organization != null && organization.length > 150) {
            errors["organization"] = "Не более 150 символов"
        }
        if (purpose == null || purpose.length !in 5..200) {
            errors["purpose"] = "Укажите цель посещения: от 5 до 200 символов"
        }
        if (validFrom == null) {
            errors["validFrom"] = "Укажите дату и время в формате ГГГГ-ММ-ДДTЧЧ:ММ:СС"
        } else if (validFrom.isBefore(now)) {
            errors["validFrom"] = "Начало не может быть раньше текущего времени"
        }
        if (validTo == null) {
            errors["validTo"] = "Укажите дату и время в формате ГГГГ-ММ-ДДTЧЧ:ММ:СС"
        } else if (validFrom != null) {
            if (!validTo.isAfter(validFrom)) {
                errors["validTo"] = "Окончание должно быть позже начала"
            } else if (validTo.toLocalDate() != validFrom.toLocalDate()) {
                errors["validTo"] = "Окончание должно быть в тот же день, что и начало"
            }
        }

        return CreateValidation(
            fullName = fullName,
            phone = phone,
            organization = organization,
            purpose = purpose,
            validFrom = validFrom,
            validTo = validTo,
            errors = errors,
        )
    }

    /**
     * Проверка решения охраны: целевой статус — только `APPROVED` или `REJECTED`;
     * для `REJECTED` комментарий обязателен (1–500 символов после обрезки пробелов).
     * Для `APPROVED` переданный комментарий игнорируется.
     */
    fun validateDecision(body: DecisionBody): DecisionValidation {
        val errors = linkedMapOf<String, String>()

        val rawStatus = body.status?.trim()
        val status = RequestStatus.entries.firstOrNull { it.name == rawStatus && (it == RequestStatus.APPROVED || it == RequestStatus.REJECTED) }
        val comment = normalizeOptional(body.comment)

        if (status == null) {
            errors["status"] = "Допустимы только APPROVED и REJECTED"
        } else if (status == RequestStatus.REJECTED && (comment == null || comment.length > 500)) {
            errors["comment"] = "Укажите причину отклонения: от 1 до 500 символов"
        }

        return DecisionValidation(
            status = status,
            comment = if (status == RequestStatus.APPROVED) null else comment,
            errors = errors,
        )
    }
}
