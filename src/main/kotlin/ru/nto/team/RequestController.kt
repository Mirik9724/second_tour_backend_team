package ru.nto.team

import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/{code}/requests")
class RequestController(private val service: RequestService) {
    /** Свои заявки; `status` необязателен, неизвестное значение — `400 Invalid status`. */
    @GetMapping
    fun list(
        @PathVariable code: String,
        @RequestParam(required = false) status: String?,
    ): List<RequestListDto> = service.list(code, status)

    /** Детали своей заявки. */
    @GetMapping("/{id}")
    fun details(@PathVariable code: String, @PathVariable id: Long): RequestDetailsDto =
        service.details(code, id)

    /** Создание заявки: `201` и полный объект деталей. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun create(@PathVariable code: String, @RequestBody body: CreateRequestBody): RequestDetailsDto =
        service.create(code, body)

    /** Отмена своей заявки, пока статус `PENDING`. */
    @PostMapping("/{id}/cancel")
    fun cancel(@PathVariable code: String, @PathVariable id: Long): RequestDetailsDto =
        service.cancel(code, id)
}
