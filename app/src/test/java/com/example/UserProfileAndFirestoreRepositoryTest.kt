package com.example

import com.example.data.model.StudentStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.FirestoreClassroomRepository
import org.junit.Assert.*
import org.junit.Test
class UserProfileAndFirestoreRepositoryTest {

    @Test
    fun testUserProfileDefaultConstructorForFirestore() {
        val profile = UserProfile()
        assertEquals("", profile.id)
        assertEquals("", profile.name)
        assertEquals("", profile.reg_no)
        assertEquals("student", profile.role)
        assertEquals("pending", profile.status)
        assertFalse(profile.isAdmin)
        assertTrue(profile.isStudent)
    }

    @Test
    fun testSuperAdminRoleBasedAccessControl() {
        val superAdmin = UserProfile(
            id = "admin_01",
            name = "Prof. Juma (Super Admin)",
            email = "admin@suza.ac.tz",
            reg_no = "ADM/SUZA/01",
            role = "superadmin",
            status = "approved"
        )

        assertTrue(superAdmin.isAdmin)
        assertTrue(superAdmin.isSuperAdmin)
        assertFalse(superAdmin.isStudent)
        assertEquals(StudentStatus.ACTIVE, superAdmin.studentStatus)
    }

    @Test
    fun testCoAdminRoleBasedAccessControl() {
        val coAdmin = UserProfile(
            id = "co_01",
            name = "Eng. Baraka (Co-Admin)",
            email = "baraka@suza.ac.tz",
            reg_no = "CO/SUZA/02",
            role = "admin",
            status = "approved"
        )

        assertTrue(coAdmin.isAdmin)
        assertFalse(coAdmin.isSuperAdmin)
        assertFalse(coAdmin.isStudent)
        assertEquals(UserRole.ADMIN, coAdmin.userRole)
    }

    @Test
    fun testStudentRoleBasedAccessControlRestrictions() {
        val student = UserProfile(
            id = "std_01",
            name = "Amina Ally",
            email = "amina@suza.ac.tz",
            reg_no = "AHP/22/010",
            role = "student",
            status = "pending"
        )

        assertFalse(student.isAdmin)
        assertFalse(student.isSuperAdmin)
        assertTrue(student.isStudent)
        assertEquals(StudentStatus.PENDING, student.studentStatus)
    }

    @Test
    fun testClassRepresentativeRoleBasedAccessControl() {
        val cr = UserProfile(
            id = "cr_01",
            name = "Peter Joseph (CR)",
            email = "peter@suza.ac.tz",
            reg_no = "AHP/22/001",
            role = "cr",
            status = "approved"
        )

        assertFalse(cr.isAdmin)
        assertFalse(cr.isStudent)
        assertEquals(UserRole.CR, cr.userRole)
    }

    @Test
    fun testFirestoreSerializationAndDeserialization() {
        val original = UserProfile(
            id = "user_firestore_test_123",
            name = "Fatma Said",
            email = "fatma@suza.ac.tz",
            reg_no = "AHP/22/045",
            year = 2,
            role = "student",
            status = "approved",
            device_id = "DEV_UUID_TEST_99",
            avatar_id = "avatar_cow",
            registered_at = 1700000000000L
        )

        val map = original.toMap()
        assertEquals("user_firestore_test_123", map["id"])
        assertEquals("Fatma Said", map["name"])
        assertEquals("AHP/22/045", map["reg_no"])
        assertEquals("student", map["role"])
        assertEquals("approved", map["status"])
        assertEquals("DEV_UUID_TEST_99", map["device_id"])

        val deserialized = UserProfile.fromMap("user_firestore_test_123", map)
        assertEquals(original.id, deserialized.id)
        assertEquals(original.name, deserialized.name)
        assertEquals(original.reg_no, deserialized.reg_no)
        assertEquals(original.role, deserialized.role)
        assertEquals(original.status, deserialized.status)
        assertEquals(original.device_id, deserialized.device_id)
        assertEquals(original.year, deserialized.year)
        assertEquals(original.registered_at, deserialized.registered_at)
    }
}
