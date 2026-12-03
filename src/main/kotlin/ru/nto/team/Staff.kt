package ru.nto.team

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table

/**
 * Сотрудник, которому принадлежат заявки. Таблица `staff`.
 *
 * Свойства сопоставлены с колонками один к одному: `id` -> `id`, `code` -> `code`, `fullName` -> `full_name`.
 */
@Entity
@Table(name = "staff")
class Staff(
    @field:Id
    @field:GeneratedValue(strategy = GenerationType.IDENTITY)
    @field:Column(name = "id")
    var id: Long = 0,

    @field:Column(name = "code", nullable = false, unique = true, length = 4)
    var code: String = "",

    @field:Column(name = "full_name", nullable = false, length = 150)
    var fullName: String = "",
)
