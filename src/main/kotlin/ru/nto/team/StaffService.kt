package ru.nto.team

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class StaffService(private val staffRepository: StaffRepository) {
    /** Профиль сотрудника по коду: `200 {"name":"ФИО"}`. */
    @Transactional(readOnly = true)
    fun profile(code: String): ProfileDto {
        val staff = StaffLookup.requireStaff(staffRepository, code)
        return ProfileDto(staff.fullName)
    }
}
