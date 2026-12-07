package ru.nto.team

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

object RequestValidation {
    private val phoneFormat = Regex("\\+7[0-9]{10}")
    private val dateFormat = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}")
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss", Locale.ROOT)
        .withResolverStyle(ResolverStyle.STRICT)

    fun newRequest(body: CreateRequestBody, host: Staff, now: LocalDateTime): PassRequest {
        val fullName = body.fullName.orEmpty().trim()
        val phone = body.phone.orEmpty().trim()
        val organization = body.organization?.trim()?.takeIf { it.isNotEmpty() }
        val purpose = body.purpose.orEmpty().trim()
        val start = parseDate(body.validFrom.orEmpty().trim())
        val end = parseDate(body.validTo.orEmpty().trim())
        val errors = linkedMapOf<String, String>()

        if (fullName.characterCount() !in 5..150) errors["fullName"] = "Укажите ФИО от 5 до 150 символов"
        if (!phoneFormat.matches(phone)) errors["phone"] = "Введите номер в формате +7XXXXXXXXXX"
        if (organization != null && organization.characterCount() > 150) errors["organization"] = "До 150 символов"
        if (purpose.characterCount() !in 5..200) errors["purpose"] = "Укажите цель от 5 до 200 символов"

        when {
            start == null -> errors["validFrom"] = "Укажите корректные дату и время начала"
            start.isBefore(now) -> errors["validFrom"] = "Начало визита уже прошло"
        }
        when {
            end == null -> errors["validTo"] = "Укажите корректные дату и время окончания"
            start != null && (end.toLocalDate() != start.toLocalDate() || !end.isAfter(start)) ->
                errors["validTo"] = "Окончание должно быть позже начала в тот же день"
        }
        if (errors.isNotEmpty()) throw FieldValidationException(errors)

        val creationTime = now.truncatedTo(ChronoUnit.SECONDS)
        return PassRequest(
            host = host,
            fullName = fullName,
            phone = phone,
            organization = organization,
            purpose = purpose,
            validFrom = checkNotNull(start),
            validTo = checkNotNull(end),
            status = RequestStatus.PENDING,
            comment = null,
            createdAt = creationTime,
            updatedAt = creationTime,
        )
    }

    fun decision(body: DecisionBody): Pair<RequestStatus, String?> = when (body.status?.trim()) {
        RequestStatus.APPROVED.name -> RequestStatus.APPROVED to null
        RequestStatus.REJECTED.name -> {
            val comment = body.comment.orEmpty().trim()
            if (comment.characterCount() !in 1..500) {
                throw FieldValidationException(mapOf("comment" to "Укажите причину от 1 до 500 символов"))
            }
            RequestStatus.REJECTED to comment
        }
        else -> throw FieldValidationException(mapOf("status" to "Укажите APPROVED или REJECTED"))
    }

    private fun parseDate(text: String): LocalDateTime? {
        if (!dateFormat.matches(text)) return null
        return try {
            LocalDateTime.parse(text, dateTimeFormatter).takeIf { it.year >= 1 }
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private fun String.characterCount(): Int = codePointCount(0, length)
}
