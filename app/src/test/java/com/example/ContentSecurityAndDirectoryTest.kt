package com.example

import com.example.data.model.MaterialType
import com.example.data.model.UserRole
import com.example.data.repository.ClassroomRepository
import com.example.ui.ClassroomViewModel
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
class ContentSecurityAndDirectoryTest {

    private lateinit var repository: ClassroomRepository
    private lateinit var viewModel: ClassroomViewModel

    @Before
    fun setUp() {
        repository = ClassroomRepository()
        viewModel = ClassroomViewModel(repository)
    }

    @Test
    fun testValidatePrivateContentPinSuccessWithConfiguredPin() {
        assertFalse(viewModel.isPrivateContentUnlocked.value)

        // Set secure dynamic PIN in repository
        repository.updateAdminPin("5566")

        // Validate with correct PIN
        val success = viewModel.validatePrivateContentPin("5566")
        assertTrue(success)
        assertTrue(viewModel.isPrivateContentUnlocked.value)

        // Lock again
        viewModel.lockPrivateContent()
        assertFalse(viewModel.isPrivateContentUnlocked.value)
    }

    @Test
    fun testValidatePrivateContentPinRejectsInvalidPin() {
        assertFalse(viewModel.isPrivateContentUnlocked.value)
        repository.updateAdminPin("5566")

        val success = viewModel.validatePrivateContentPin("9999")
        assertFalse(success)
        assertFalse(viewModel.isPrivateContentUnlocked.value)
    }

    @Test
    fun testDiscussionProtectionToggleAndUnlock() {
        assertFalse(viewModel.isDiscussionProtectedWithPin.value)
        assertTrue(viewModel.isDiscussionUnlocked.value)

        // Configure class access code
        repository.updateClassPasscode("WANYAMBI2026")

        // Enable protection on discussion
        viewModel.toggleDiscussionPinProtection(true)
        assertTrue(viewModel.isDiscussionProtectedWithPin.value)
        assertFalse(viewModel.isDiscussionUnlocked.value)

        // Unlock discussion with valid access code
        val unlockResult = viewModel.unlockDiscussion("WANYAMBI2026")
        assertTrue(unlockResult)
        assertTrue(viewModel.isDiscussionUnlocked.value)

        // Disable protection
        viewModel.toggleDiscussionPinProtection(false)
        assertFalse(viewModel.isDiscussionProtectedWithPin.value)
        assertTrue(viewModel.isDiscussionUnlocked.value)
    }

    @Test
    fun testMaterialDirectoryOrganizationBySemesterAndSubject() {
        val materials = repository.materials.value
        val courses = repository.courses.value

        // Verify 20 subjects exist across 6 semesters
        assertEquals(20, courses.size)

        // Verify Semester Y1S1 has materials
        val y1s1Materials = materials.filter { it.semesterId == "Y1S1" }
        assertTrue("Y1S1 must contain study materials", y1s1Materials.isNotEmpty())

        // Verify categorized counts for AHP101 in Y1S1
        val ahp101Materials = materials.filter { it.courseId == "AHP101" }
        assertTrue(ahp101Materials.any { it.type == MaterialType.VIDEO })
        assertTrue(ahp101Materials.any { it.type == MaterialType.DOCUMENT || it.type == MaterialType.NOTES })

        // Verify faculty-only materials exist and have restriction flag set
        val facultyMaterials = materials.filter { it.isFacultyOnly }
        assertTrue("Restricted faculty materials must exist in repository", facultyMaterials.isNotEmpty())
        assertTrue(facultyMaterials.all { it.isFacultyOnly })
    }

    @Test
    fun testAdminBypassForPrivateContent() {
        assertFalse(viewModel.isPrivateContentUnlocked.value)

        // Elevate current user to Admin
        viewModel.switchRole(UserRole.ADMIN)

        // Admin bypass
        viewModel.unlockPrivateContentAsAdmin()
        assertTrue(viewModel.isPrivateContentUnlocked.value)
    }
}
