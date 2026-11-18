package com.example

import com.example.data.model.MaterialType
import com.example.data.repository.ClassroomRepository
import com.example.ui.ClassroomViewModel
import com.example.ui.screens.formatVideoDuration
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
class LessonVideoPlayerTest {

    private lateinit var repository: ClassroomRepository
    private lateinit var viewModel: ClassroomViewModel

    @Before
    fun setUp() {
        repository = ClassroomRepository()
        viewModel = ClassroomViewModel(repository)
    }

    @Test
    fun testFormatVideoDurationZeroAndNegative() {
        assertEquals("00:00", formatVideoDuration(0L))
        assertEquals("00:00", formatVideoDuration(-500L))
    }

    @Test
    fun testFormatVideoDurationMinutesAndSeconds() {
        // 45 seconds
        assertEquals("00:45", formatVideoDuration(45_000L))

        // 3 minutes and 25 seconds = 205 seconds = 205,000 ms
        assertEquals("03:25", formatVideoDuration(205_000L))

        // 12 minutes and 08 seconds
        assertEquals("12:08", formatVideoDuration(728_000L))
    }

    @Test
    fun testFormatVideoDurationHoursMinutesAndSeconds() {
        // 1 hour, 2 minutes, and 30 seconds = 3750 seconds = 3,750,000 ms
        assertEquals("01:02:30", formatVideoDuration(3_750_000L))

        // 2 hours, 0 minutes, and 5 seconds
        assertEquals("02:00:05", formatVideoDuration(7_205_000L))
    }

    @Test
    fun testRepositoryContainsHostedVideoMaterials() {
        val materials = viewModel.materials.value
        val videoMaterials = materials.filter { it.type == MaterialType.VIDEO }

        assertTrue("Expected repository to contain video materials", videoMaterials.isNotEmpty())

        val firstVideo = videoMaterials.firstOrNull()
        assertNotNull("Video material should exist in repository", firstVideo)
        assertTrue(
            "Video path/URL should point to an MP4 stream or file",
            firstVideo?.urlOrPath?.endsWith(".mp4") == true
        )

        viewModel.uploadMaterial(
            courseId = "AHP101",
            semesterId = "Y1S1",
            title = "Video ya Mhadhara",
            description = "Maelezo ya vitendo",
            type = MaterialType.VIDEO,
            urlOrPath = "https://cdn.example.org/lectures/ahp101_lecture.mp4"
        )
        val added = viewModel.materials.value.firstOrNull { it.title == "Video ya Mhadhara" }
        assertNotNull(added)
        assertTrue(
            added?.urlOrPath?.startsWith("https://") == true && added.urlOrPath.endsWith(".mp4")
        )
    }

    @Test
    fun testAllVideoMaterialsHaveValidTitlesAndHostedEndpoints() {
        val materials = viewModel.materials.value
        val videoMaterials = materials.filter { it.type == MaterialType.VIDEO }

        for (video in videoMaterials) {
            assertTrue("Video title should not be blank: ${video.id}", video.title.isNotBlank())
            assertTrue("Video author should not be blank: ${video.id}", video.authorName.isNotBlank())
            assertTrue(
                "Video urlOrPath should be non-blank: ${video.id}",
                video.urlOrPath.isNotBlank()
            )
        }
    }
}
