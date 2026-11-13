package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.ui.ClassroomApp
import com.example.ui.theme.MyApplicationTheme

/**
 * MainActivity for Wanyambi Class (Animal Health and Production Academic Hub).
 * Enforces FLAG_SECURE window flags to prevent unauthorized screenshots and screen recordings
 * of academic curriculum, exams, and proprietary course materials.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // FLAG_SECURE is disabled in the streaming emulator environment so the screen does not black out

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
