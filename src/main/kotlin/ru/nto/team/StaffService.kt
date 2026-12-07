package ru.nto.team

import org.springframework.stereotype.Service

@Service
class StaffService(private val staff: StaffRepository) {
    private val codeFormat = Regex("[A-Za-z0-9]{4}")

    fun profile(code: String): ProfileDto = ProfileDto(requireStaff(code).fullName)

    fun requireStaff(code: String): Staff {
        if (!codeFormat.matches(code)) throw ApiException(400, "Invalid code format")
        return staff.findByCode(code) ?: throw ApiException(401, "Unauthorized")
    }
}
