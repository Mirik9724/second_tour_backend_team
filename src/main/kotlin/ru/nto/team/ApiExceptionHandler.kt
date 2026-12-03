package ru.nto.team

import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException

/** Ошибка с фиксированным текстом: `{"error":"..."}`. */
class ApiException(val status: Int, message: String) : RuntimeException(message)

/** Ошибки полей: `{"errors":{"поле":"..."}}`. */
class FieldErrorsException(val errors: Map<String, String>) : RuntimeException("Validation failed")

@RestControllerAdvice
class ApiExceptionHandler {
    @ExceptionHandler(ApiException::class)
    fun api(error: ApiException): ResponseEntity<Map<String, String>> =
        ResponseEntity.status(error.status).body(mapOf("error" to error.message!!))

    @ExceptionHandler(FieldErrorsException::class)
    fun fieldErrors(error: FieldErrorsException): ResponseEntity<Map<String, Map<String, String>>> =
        ResponseEntity.badRequest().body(mapOf("errors" to error.errors))

    /** Некорректный тип параметра пути или запроса — тот же формат, что и для неразбираемого тела. */
    @ExceptionHandler(MethodArgumentTypeMismatchException::class)
    fun typeMismatch(error: MethodArgumentTypeMismatchException): ResponseEntity<Map<String, String>> =
        ResponseEntity.badRequest().body(mapOf("error" to "Invalid request body"))
}
