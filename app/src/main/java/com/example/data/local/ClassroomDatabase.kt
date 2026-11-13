package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.AcademicHierarchyDao
import com.example.data.local.entity.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        AcademicYearEntity::class,
        SemesterEntity::class,
        SubjectEntity::class,
        StudyMaterialEntity::class,
        MeetingEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class ClassroomDatabase : RoomDatabase() {

    abstract fun academicHierarchyDao(): AcademicHierarchyDao

    companion object {
        @Volatile
        private var INSTANCE: ClassroomDatabase? = null

        fun getInstance(context: Context): ClassroomDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    ClassroomDatabase::class.java,
                    "classroom_hierarchy.db"
                )
                    .addCallback(DatabasePrepopulateCallback())
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }

        private class DatabasePrepopulateCallback : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                INSTANCE?.let { database ->
                    CoroutineScope(Dispatchers.IO).launch {
                        populateInitialAcademicData(database.academicHierarchyDao())
                    }
                }
            }
        }

        private suspend fun populateInitialAcademicData(dao: AcademicHierarchyDao) {
            // Level 1: 3 Academic Years
            val years = listOf(
                AcademicYearEntity(1, "Mwaka wa Kwanza", "Year 1"),
                AcademicYearEntity(2, "Mwaka wa Pili", "Year 2"),
                AcademicYearEntity(3, "Mwaka wa Tatu", "Year 3")
            )
            dao.insertYears(years)

            // Level 2: 6 Semesters
            val semesters = listOf(
                SemesterEntity("Y1S1", 1, 1, "Muhula wa 1", "Semester 1", "Misingi ya Uhandisi na Sayansi ya Kompyuta"),
                SemesterEntity("Y1S2", 1, 2, "Muhula wa 2", "Semester 2", "Mfumo wa Hifadhidata na Upangaji wa Mifumo"),
                SemesterEntity("Y2S1", 2, 1, "Muhula wa 1", "Semester 1", "Mitandao ya Kompyuta na Mifumo ya Uendeshaji"),
                SemesterEntity("Y2S2", 2, 2, "Muhula wa 2", "Semester 2", "Ukuzaji wa Programu za Simu (Mobile Apps) na Wavuti"),
                SemesterEntity("Y3S1", 3, 1, "Muhula wa 1", "Semester 1", "Akili Mnemba (AI) na Usalama wa Kimtandao"),
                SemesterEntity("Y3S2", 3, 2, "Muhula wa 2", "Semester 2", "Mradi wa Kuhitimu (Final Project) na Ujasiriamali")
            )
            dao.insertSemesters(semesters)

            // Level 3: Subjects
            val subjects = listOf(
                // Year 1 Semester 1
                SubjectEntity("CS101", "Y1S1", "CS 101", "Programming Fundamentals (Python)", "Dkt. Mwangi", 4, "Misingi ya kanuni za uandishi wa mifumo na mantiki ya programu", 0xFF4338CA),
                SubjectEntity("CS102", "Y1S1", "CS 102", "Web Development Basics (HTML/CSS/JS)", "Bi. Neema", 3, "Kujenga kurasa za wavuti na muundo unaovutia", 0xFF059669),
                SubjectEntity("MATH101", "Y1S1", "MATH 101", "Discrete Mathematics for CS", "Prof. Juma", 3, "Hisabati ya kompyuta, mantiki ya mahesabu na michoro", 0xFFD97706),
                SubjectEntity("CS103", "Y1S1", "CS 103", "Communication Skills & ICT Ethics", "Dkt. Sarah", 2, "Uwasilishaji wa kitaaluma na maadili ya teknolojia", 0xFF7C3AED),

                // Year 1 Semester 2
                SubjectEntity("CS104", "Y1S2", "CS 104", "Object-Oriented Programming (Java)", "Dkt. Mwangi", 4, "Madarasa, urithi, polymorphism na ujenzi wa mifumo thabiti", 0xFF2563EB),
                SubjectEntity("CS105", "Y1S2", "CS 105", "Database Systems (SQL & Relational)", "Eng. Baraka", 4, "Ubunifu wa hifadhidata, normalization na queries", 0xFF0D9488),
                SubjectEntity("MATH102", "Y1S2", "MATH 102", "Linear Algebra & Matrices", "Prof. Juma", 3, "Vekta, matrisi na matumizi yake katika michoro na data", 0xFFEA580C),
                SubjectEntity("CS106", "Y1S2", "CS 106", "Data Structures & Basic Algorithms", "Dkt. Kessy", 4, "Arrays, Stacks, Queues, Trees na utafutaji wa data", 0xFF4F46E5),

                // Year 2 Semester 1
                SubjectEntity("CS201", "Y2S1", "CS 201", "Operating Systems Architecture", "Prof. Kimaro", 4, "Memory management, process scheduling na kernel basics", 0xFF3B82F6),
                SubjectEntity("CS202", "Y2S1", "CS 202", "Computer Networks & Protocols", "Eng. Daudi", 4, "TCP/IP, routing, subnetting na mawasiliano ya vifaa", 0xFF10B981),
                SubjectEntity("CS203", "Y2S1", "CS 203", "Systems Analysis & Design", "Bi. Joyce", 3, "Uchambuzi wa mahitaji ya mifumo na michoro ya UML", 0xFF8B5CF6),

                // Year 2 Semester 2
                SubjectEntity("CS204", "Y2S2", "CS 204", "Mobile Application Dev (Android Kotlin)", "Eng. Baraka", 4, "Jetpack Compose, usanifu wa MVVM na Android Studio", 0xFF059669),
                SubjectEntity("CS205", "Y2S2", "CS 205", "Software Engineering & Agile", "Dkt. Mwangi", 3, "Mbinu za Scrum, testing na usimamizi wa miradi mikubwa", 0xFF0284C7),
                SubjectEntity("CS206", "Y2S2", "CS 206", "Cloud Computing & DevOps", "Eng. Daudi", 3, "Containers, Docker, CI/CD na miundombinu ya wingu", 0xFFD97706),

                // Year 3 Semester 1
                SubjectEntity("CS301", "Y3S1", "CS 301", "Artificial Intelligence & ML", "Prof. Lyimo", 4, "Neural networks, mafunzo ya mashine na AI algorithms", 0xFF6366F1),
                SubjectEntity("CS302", "Y3S1", "CS 302", "Cybersecurity & Cryptography", "Dkt. Hassan", 3, "Usalama wa taarifa, usimbaji fiche na ulinzi dhidi ya mashambulizi", 0xFFDC2626),
                SubjectEntity("PRJ301", "Y3S1", "PRJ 301", "Final Year Research Project I", "Idara ya CS", 4, "Kuandika mapendekezo (Proposal) na utafiti wa awali", 0xFF7C3AED),

                // Year 3 Semester 2
                SubjectEntity("PRJ302", "Y3S2", "PRJ 302", "Final Year Capstone Project II", "Idara ya CS", 6, "Kutengeneza na kuwasilisha mfumo kamili mbele ya jopo", 0xFF4338CA),
                SubjectEntity("BUS301", "Y3S2", "BUS 301", "Technology Entrepreneurship", "Bi. Fatma", 3, "Kuanzisha kampuni ya teknolojia, mikakati ya biashara na masoko", 0xFF16A34A),
                SubjectEntity("CS303", "Y3S2", "CS 303", "IoT & Embedded Systems", "Eng. Baraka", 3, "Sensorer, Arduino, Raspberry Pi na mifumo iliyojengwa", 0xFFEA580C)
            )
            dao.insertSubjects(subjects)

            // Level 4: Study Materials (Public & Access-controlled Faculty Only)
            val materials = listOf(
                StudyMaterialEntity(
                    materialId = "room_mat1",
                    subjectId = "CS101",
                    semesterId = "Y1S1",
                    title = "Video ya Kujifunza: Misingi ya Python na Loops",
                    description = "Video mafunzo ya kina jinsi ya kutumia For Loops na While Loops kwa vitendo.",
                    type = "VIDEO",
                    urlOrPath = "https://youtube.com/watch?v=python_loops_full",
                    authorName = "Dkt. Mwangi (Admin)",
                    authorRole = "ADMIN",
                    uploadedAt = "2026-10-15 10:30",
                    isApproved = true,
                    viewsCount = 78,
                    isFacultyOnly = false
                ),
                StudyMaterialEntity(
                    materialId = "room_mat2",
                    subjectId = "CS101",
                    semesterId = "Y1S1",
                    title = "Picha ya Ubao: Memory Stack vs Heap Diagram",
                    description = "Picha ya ubao wa darasa ikieleza mtiririko wa kumbukumbu na vigezo.",
                    type = "PHOTO",
                    urlOrPath = "board_diagram_memory.jpg",
                    authorName = "Peter Joseph (CR)",
                    authorRole = "CR",
                    uploadedAt = "2026-10-18 14:15",
                    isApproved = true,
                    viewsCount = 65,
                    isFacultyOnly = false
                ),
                StudyMaterialEntity(
                    materialId = "room_mat3",
                    subjectId = "CS101",
                    semesterId = "Y1S1",
                    title = "Nyaraka: Muhtasari wa Topic 1 - 4 (PDF Notes)",
                    description = "Nothi zilizochambuliwa vizuri kwa ajili ya maandalizi ya jaribio la kwanza (Test 1).",
                    type = "NOTES",
                    urlOrPath = "python_summary_notes.pdf",
                    authorName = "Amina Ally (Student)",
                    authorRole = "STUDENT",
                    uploadedAt = "2026-10-20 09:00",
                    isApproved = true,
                    viewsCount = 142,
                    isFacultyOnly = false
                ),
                StudyMaterialEntity(
                    materialId = "room_mat4_faculty",
                    subjectId = "CS101",
                    semesterId = "Y1S1",
                    title = "Mwongozo wa Siri wa Kusahihisha (Marking Scheme)",
                    description = "Nyaraka maalum ya wakufunzi na Admin kwa ajili ya vigezo vya kutoa alama.",
                    type = "DOCUMENT",
                    urlOrPath = "faculty_cs101_marking_scheme.pdf",
                    authorName = "Dkt. Mwangi (Admin)",
                    authorRole = "ADMIN",
                    uploadedAt = "2026-10-29 14:00",
                    isApproved = true,
                    viewsCount = 15,
                    isFacultyOnly = true
                )
            )
            dao.insertMaterials(materials)

            // Level 5: Initial Scheduled Meetings (Chronological order)
            val now = System.currentTimeMillis()
            val meetings = listOf(
                MeetingEntity(
                    meetingId = "room_meet_live",
                    title = "Mkutano wa Majadiliano: Maandalizi ya Practical Test",
                    description = "Kikao cha kuulizana maswali magumu ya Programming na kupitia mifano ya hesabu.",
                    scheduledTime = "Leo saa 11:00 Jioni (5:00 PM)",
                    duration = "Dakika 60",
                    platform = "Google Meet",
                    meetLink = "https://meet.google.com/abc-class-study",
                    hostName = "Peter Joseph (CR)",
                    isLive = true,
                    scheduledDateEpochMs = now - 900000L, // Started 15 mins ago
                    dateDisplay = "Leo",
                    timeDisplay = "11:00",
                    courseCode = "CS 101",
                    isCompleted = false,
                    createdByRole = "CR"
                ),
                MeetingEntity(
                    meetingId = "room_meet_today_2",
                    title = "Darasa la Ziada: Database Normalization (BCNF)",
                    description = "Mwalimu Mkuu atapitia 1NF hadi BCNF na mifano ya mitihani ya NACTVET.",
                    scheduledTime = "Leo saa 16:30 Jioni",
                    duration = "Dakika 75",
                    platform = "Google Meet",
                    meetLink = "https://meet.google.com/dbs-bcnf-study",
                    hostName = "Dkt. Mwangi (Admin)",
                    isLive = false,
                    scheduledDateEpochMs = now + 7200000L, // 2 hours from now
                    dateDisplay = "Leo",
                    timeDisplay = "16:30",
                    courseCode = "CS 105",
                    isCompleted = false,
                    createdByRole = "ADMIN"
                ),
                MeetingEntity(
                    meetingId = "room_meet_tomorrow",
                    title = "Kikao cha Usanifu wa Miradi ya Simu (Android Kotlin)",
                    description = "Mapitio ya UI wireframes na State Management kwa kutumia Jetpack Compose.",
                    scheduledTime = "Kesho saa 14:00 Mchana",
                    duration = "Dakika 90",
                    platform = "Zoom",
                    meetLink = "https://zoom.us/j/98765432100",
                    hostName = "Eng. Baraka (Admin)",
                    isLive = false,
                    scheduledDateEpochMs = now + 86400000L, // Tomorrow
                    dateDisplay = "Kesho",
                    timeDisplay = "14:00",
                    courseCode = "CS 204",
                    isCompleted = false,
                    createdByRole = "ADMIN"
                ),
                MeetingEntity(
                    meetingId = "room_meet_past",
                    title = "Kikao cha Uzinduzi wa Muhula Mpya (Orientation)",
                    description = "Kikao cha kueleza ratiba na kanuni za darasa kwa wanafunzi wote.",
                    scheduledTime = "Jana saa 10:00 Asubuhi",
                    duration = "Dakika 45",
                    platform = "Google Meet",
                    meetLink = "https://meet.google.com/orientation-cs",
                    hostName = "Admin Mkuu",
                    isLive = false,
                    scheduledDateEpochMs = now - 172800000L, // 2 days ago
                    dateDisplay = "Jana",
                    timeDisplay = "10:00",
                    courseCode = "General",
                    isCompleted = true,
                    createdByRole = "SUPER_ADMIN"
                )
            )
            dao.insertMeetings(meetings)
        }
    }
}
