package com.example.ui.navigation

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CourseSubject
import com.example.data.model.SemesterInfo
import com.example.ui.theme.*

/**
 * Sealed destination hierarchy representing the strict 3-Year, 6-Semester academic tree:
 * Level 1: YearsOverview (3 Years)
 * Level 2: YearSemesters (Year 1/2/3 -> 2 Semesters each)
 * Level 3: SemesterCourses (Specific Semester -> Courses)
 * Level 4: CourseContentView (Course -> Access-Controlled Content for Students & Admins)
 */
sealed interface AcademicDestination {
    object YearsOverview : AcademicDestination

    data class YearSemesters(
        val yearNumber: Int
    ) : AcademicDestination

    data class SemesterCourses(
        val yearNumber: Int,
        val semesterId: String
    ) : AcademicDestination

    data class CourseContentView(
        val yearNumber: Int,
        val semesterId: String,
        val courseId: String
    ) : AcademicDestination
}

@Composable
fun AcademicBreadcrumbBar(
    currentDestination: AcademicDestination,
    semesters: List<SemesterInfo>,
    courses: List<CourseSubject>,
    onNavigateToYears: () -> Unit,
    onNavigateToYear: (Int) -> Unit,
    onNavigateToSemester: (Int, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Surface(
        color = SurfaceVariantLight,
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Level 1: Miaka 3
            BreadcrumbPill(
                label = "Miaka 3",
                icon = Icons.Default.AccountBalance,
                isActive = currentDestination is AcademicDestination.YearsOverview,
                onClick = onNavigateToYears,
                testTag = "breadcrumb_years"
            )

            // Level 2: Mwaka X
            val currentYear = when (currentDestination) {
                is AcademicDestination.YearsOverview -> null
                is AcademicDestination.YearSemesters -> currentDestination.yearNumber
                is AcademicDestination.SemesterCourses -> currentDestination.yearNumber
                is AcademicDestination.CourseContentView -> currentDestination.yearNumber
            }

            if (currentYear != null) {
                BreadcrumbSeparator()
                BreadcrumbPill(
                    label = "Mwaka wa $currentYear",
                    icon = Icons.Default.School,
                    isActive = currentDestination is AcademicDestination.YearSemesters,
                    onClick = { onNavigateToYear(currentYear) },
                    testTag = "breadcrumb_year_$currentYear"
                )
            }

            // Level 3: Semester Y
            val currentSemesterId = when (currentDestination) {
                is AcademicDestination.SemesterCourses -> currentDestination.semesterId
                is AcademicDestination.CourseContentView -> currentDestination.semesterId
                else -> null
            }

            if (currentSemesterId != null && currentYear != null) {
                val semInfo = semesters.find { it.id == currentSemesterId }
                BreadcrumbSeparator()
                BreadcrumbPill(
                    label = semInfo?.titleSwahili ?: currentSemesterId,
                    icon = Icons.Default.DateRange,
                    isActive = currentDestination is AcademicDestination.SemesterCourses,
                    onClick = { onNavigateToSemester(currentYear, currentSemesterId) },
                    testTag = "breadcrumb_sem_$currentSemesterId"
                )
            }

            // Level 4: Somo Z
            val currentCourseId = when (currentDestination) {
                is AcademicDestination.CourseContentView -> currentDestination.courseId
                else -> null
            }

            if (currentCourseId != null) {
                val courseInfo = courses.find { it.id == currentCourseId }
                BreadcrumbSeparator()
                BreadcrumbPill(
                    label = courseInfo?.code ?: currentCourseId,
                    icon = Icons.Default.MenuBook,
                    isActive = true,
                    onClick = {},
                    testTag = "breadcrumb_course_$currentCourseId"
                )
            }
        }
    }
}

@Composable
private fun BreadcrumbPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isActive: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = if (isActive) IndigoPrimary else Color.White,
        shape = RoundedCornerShape(12.dp),
        shadowElevation = if (isActive) 2.dp else 0.dp,
        modifier = Modifier
            .clickable(enabled = !isActive, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isActive) Color.White else IndigoPrimary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    color = if (isActive) Color.White else TextPrimaryDark
                )
            )
        }
    }
}

@Composable
private fun BreadcrumbSeparator() {
    Icon(
        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
        contentDescription = null,
        tint = TextMutedDark,
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .size(12.dp)
    )
}
