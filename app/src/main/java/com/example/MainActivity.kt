package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import com.example.ui.ClassroomApp
import com.example.ui.theme.MyApplicationTheme

/**
 * MainActivity for Wanyambi Class (Animal Health and Production Academic Hub).
 * Enforces FLAG_SECURE window flags to prevent unauthorized screenshots and screen recordings
 * of academic curriculum, exams, and proprietary course materials.
 */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Block screenshots and screen recording in release APKs while keeping debug emulator visible
        if (!BuildConfig.DEBUG) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        }

        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ClassroomApp()
                }
            }
        }
    }
}
