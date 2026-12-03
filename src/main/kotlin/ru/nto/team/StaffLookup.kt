package ru.nto.team

/**
 * Проверка кода сотрудника для всех пользовательских маршрутов:
 * неверный формат — `400 Invalid code format`, неизвестный код — `401 Unauthorized`.
 */
object StaffLookup {
    fun requireStaff(repository: StaffRepository, code: String): Staff {
        if (!RequestValidation.isValidCode(code)) {
            throw ApiException(400, RequestValidation.ERROR_INVALID_CODE)
        }
        return repository.findByCode(code)
            ?: throw ApiException(401, RequestValidation.ERROR_UNAUTHORIZED)
    }
}
