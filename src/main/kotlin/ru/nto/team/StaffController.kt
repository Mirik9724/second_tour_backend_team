package ru.nto.team

import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RestController

@RestController
class StaffController(private val service: StaffService) {
    /** Профиль сотрудника по четырёхсимвольному коду. */
    @GetMapping("/api/{code}/auth")
    fun profile(@PathVariable code: String): ProfileDto = service.profile(code)
}
