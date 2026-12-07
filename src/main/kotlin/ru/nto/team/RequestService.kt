package ru.nto.team

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

@Service
class RequestService(
    private val staff: StaffService,
    private val requests: PassRequestRepository,
    private val clock: Clock,
) {
    private val duplicateStatuses = setOf(RequestStatus.PENDING, RequestStatus.APPROVED)

    @Transactional(readOnly = true)
    fun list(code: String, status: String?): List<RequestListDto> {
        val host = staff.requireStaff(code)
        val results = if (status == null) {
            requests.findAllByHostIdOrderByValidFromAscIdAsc(host.id)
        } else {
            val filter = RequestStatus.entries.firstOrNull { it.name == status }
                ?: throw ApiException(400, "Invalid status")
            requests.findAllByHostIdAndStatusOrderByValidFromAscIdAsc(host.id, filter)
        }
        return results.map { RequestListDto(it.id, it.fullName, it.validFrom, it.validTo, it.status) }
    }

    @Transactional(readOnly = true)
    fun details(code: String, id: Long): RequestDetailsDto = findOwnedRequest(code, id).toDetails()

    @Transactional
    fun create(code: String, body: CreateRequestBody): RequestDetailsDto {
        val host = staff.requireStaff(code)
        val request = RequestValidation.newRequest(body, host, LocalDateTime.now(clock))
        val exists = requests.existsByHostIdAndPhoneAndStatusInAndValidFromLessThanAndValidToGreaterThan(
            host.id, request.phone, duplicateStatuses, request.validTo, request.validFrom,
        )
        if (exists) throw ApiException(409, "Duplicate request")
        return requests.save(request).toDetails()
    }

    @Transactional
    fun cancel(code: String, id: Long): RequestDetailsDto =
        transition(findOwnedRequest(code, id), RequestStatus.CANCELLED, null)

    @Transactional
    fun decide(id: Long, body: DecisionBody): RequestDetailsDto {
        val request = requests.findById(id).orElseThrow { ApiException(404, "Request not found") }
        val (status, comment) = RequestValidation.decision(body)
        return transition(request, status, comment)
    }

    private fun findOwnedRequest(code: String, id: Long): PassRequest {
        val host = staff.requireStaff(code)
        return requests.findByIdAndHostId(id, host.id) ?: throw ApiException(404, "Request not found")
    }

    private fun transition(request: PassRequest, status: RequestStatus, comment: String?): RequestDetailsDto {
        if (request.status != RequestStatus.PENDING) throw ApiException(409, "Invalid status transition")
        request.status = status
        request.comment = comment
        request.updatedAt = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS)
        return request.toDetails()
    }

    private fun PassRequest.toDetails() = RequestDetailsDto(
        id, fullName, phone, organization, purpose, validFrom, validTo, status, comment, createdAt, updatedAt,
    )
}
