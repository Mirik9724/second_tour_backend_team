package ru.nto.team

/** Статусы заявки. Разрешены только переходы `PENDING` -> `APPROVED`/`REJECTED`/`CANCELLED`. */
enum class RequestStatus { PENDING, APPROVED, REJECTED, CANCELLED }
