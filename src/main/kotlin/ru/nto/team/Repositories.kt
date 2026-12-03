package ru.nto.team

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.LocalDateTime

interface StaffRepository : JpaRepository<Staff, Long> {
    fun findByCode(code: String): Staff?
}

interface PassRequestRepository : JpaRepository<PassRequest, Long> {
    /** Свои заявки: по возрастанию `validFrom`, затем по возрастанию `id`. */
    fun findAllByHostIdOrderByValidFromAscIdAsc(hostId: Long): List<PassRequest>

    /** Свои заявки с фильтром по статусу, тот же порядок сортировки. */
    fun findAllByHostIdAndStatusOrderByValidFromAscIdAsc(
        hostId: Long,
        status: RequestStatus,
    ): List<PassRequest>

    /** Заявка существует и принадлежит сотруднику; иначе заявки для сотрудника нет. */
    fun findByIdAndHostId(id: Long, hostId: Long): PassRequest?

    /**
     * Пересекающиеся интервалы того же автора с тем же телефоном в статусах `PENDING`/`APPROVED`.
     * Полуоткрытые интервалы: `newFrom < existingTo && existingFrom < newTo`.
     */
    @Query(
        """
        select p from PassRequest p
        where p.host.id = :hostId
          and p.phone = :phone
          and p.status in :statuses
          and p.validFrom < :newTo
          and p.validTo > :newFrom
        """,
    )
    fun findOverlapping(
        @Param("hostId") hostId: Long,
        @Param("phone") phone: String,
        @Param("statuses") statuses: Collection<RequestStatus>,
        @Param("newFrom") newFrom: LocalDateTime,
        @Param("newTo") newTo: LocalDateTime,
    ): List<PassRequest>
}
