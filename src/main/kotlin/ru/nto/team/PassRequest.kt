package ru.nto.team

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import java.time.LocalDateTime

/**
 * Заявка на пропуск. Таблица `pass_request`.
 *
 * Каждое сохраняемое свойство соответствует ровно одной колонке, вычисляемых свойств (`@Formula`)
 * и коллекций нет. Даты — `LocalDateTime`, база хранит их без смещения с точностью до секунды.
 */
@Entity
@Table(name = "pass_request")
class PassRequest(
    @field:Id
    @field:GeneratedValue(strategy = GenerationType.IDENTITY)
    @field:Column(name = "id")
    var id: Long = 0,

    @field:ManyToOne(fetch = FetchType.LAZY, optional = false)
    @field:JoinColumn(name = "host_id", nullable = false)
    var host: Staff = Staff(),

    @field:Column(name = "full_name", nullable = false, length = 150)
    var fullName: String = "",

    @field:Column(name = "phone", nullable = false, length = 12)
    var phone: String = "",

    @field:Column(name = "organization", length = 150)
    var organization: String? = null,

    @field:Column(name = "purpose", nullable = false, length = 200)
    var purpose: String = "",

    @field:Column(name = "valid_from", nullable = false)
    var validFrom: LocalDateTime = LocalDateTime.MIN,

    @field:Column(name = "valid_to", nullable = false)
    var validTo: LocalDateTime = LocalDateTime.MIN,

    @field:Enumerated(EnumType.STRING)
    @field:Column(name = "status", nullable = false, length = 20)
    var status: RequestStatus = RequestStatus.PENDING,

    @field:Column(name = "comment", length = 500)
    var comment: String? = null,

    @field:Column(name = "created_at", nullable = false)
    var createdAt: LocalDateTime = LocalDateTime.MIN,

    @field:Column(name = "updated_at", nullable = false)
    var updatedAt: LocalDateTime = LocalDateTime.MIN,
)
