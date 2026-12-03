package ru.nto.team

import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

/** Служебный метод охраны; ключ `X-Admin-Key` проверяет `AdminKeyInterceptor`. */
@RestController
class AdminRequestController(private val service: RequestService) {
    @PatchMapping("/api/admin/requests/{id}")
    fun decide(@PathVariable id: Long, @RequestBody body: DecisionBody): RequestDetailsDto =
        service.decide(id, body)
}
