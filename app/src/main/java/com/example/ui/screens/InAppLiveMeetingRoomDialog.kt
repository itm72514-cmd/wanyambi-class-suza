package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ClassMeeting
import com.example.data.model.UserRole
import com.example.ui.ClassroomViewModel
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InAppLiveMeetingRoomDialog(
    meeting: ClassMeeting,
    viewModel: ClassroomViewModel,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val currentUser by viewModel.currentUser.collectAsState()

    var isMicMuted by remember { mutableStateOf(false) }
    var isVideoOn by remember { mutableStateOf(true) }
    var isHandRaised by remember { mutableStateOf(false) }
    var currentCaption by remember { mutableStateOf("Mkutano umeanza. Karibu kwenye chumba cha mazungumzo cha Wanyambi Class.") }
    val simulatedCaptions = listOf(
        "Msimamizi: Karibuni wote kwenye kipindi hiki cha leo.",
        "Mzungumzaji: Tunapitia mada kuu na maswali ya mitihani ya NACTVET.",
        "Mwanafunzi: Naomba kuuliza kuhusu kanuni za utendaji kazi.",
        "Msimamizi: Swali zuri sana, ngoja nifafanue kwa kina..."
    )

    // Rotate simulated live captions in real time for captioning feature demonstration
    LaunchedEffect(Unit) {
        var index = 0
        while (true) {
            delay(5000L)
            index = (index + 1) % simulatedCaptions.size
            currentCaption = simulatedCaptions[index]
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(RoseAccent)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Wanyambi Live Room",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = TextPrimaryDark)
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Funga")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 420.dp, max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Meeting Title Banner
                Surface(
                    color = IndigoContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = meeting.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = IndigoPrimary)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Mwenyeji: ${meeting.hostName} • ${meeting.platform}",
                            style = MaterialTheme.typography.labelSmall.copy(color = TextSecondaryDark)
                        )
                    }
                }

                // Video / Audio Grid Simulation Surface
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(AcademicNavyDark, AcademicNavy)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(88.dp)
                                .clip(CircleShape)
                                .background(EmeraldAccent.copy(alpha = 0.2f))
                                .border(2.dp, EmeraldAccent, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isVideoOn) Icons.Default.Person else Icons.Default.VideocamOff,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = currentUser?.name ?: "Mwanachama",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = Color.White)
                        )
                        Text(
                            text = if (isMicMuted) "Imenyamazishwa (Muted)".uppercase() else "Inazungumza (Speaking)".uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (isMicMuted) RoseAccent else EmeraldAccent,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }

                    // Live Hand Raised Badge
                    if (isHandRaised) {
                        Surface(
                            color = AmberGold,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.PanTool, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Mkono Umenyanyuliwa", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }

                // Real-Time Live Captioning / Transcription Ticker Box
                Surface(
                    color = SurfaceVariantLight,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, IndigoPrimary.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.ClosedCaption,
                            contentDescription = "Live Captions",
                            tint = IndigoPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Matini Hai (Live Captions)",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = IndigoPrimary)
                            )
                            Text(
                                text = currentCaption,
                                style = MaterialTheme.typography.bodySmall.copy(color = TextPrimaryDark, fontSize = 12.sp),
                                maxLines = 2
                            )
                        }
                    }
                }

                // In-Meeting Control Bar (Mute, Video, Hand, Save Transcript)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Mute / Unmute
                    FilledTonalIconButton(
                        onClick = { isMicMuted = !isMicMuted },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (isMicMuted) RoseContainer else SurfaceVariantLight
                        ),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (isMicMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = "Mic",
                            tint = if (isMicMuted) RoseAccent else IndigoPrimary
                        )
                    }

                    // Video On/Off
                    FilledTonalIconButton(
                        onClick = { isVideoOn = !isVideoOn },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (!isVideoOn) RoseContainer else SurfaceVariantLight
                        ),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (isVideoOn) Icons.Default.Videocam else Icons.Default.VideocamOff,
                            contentDescription = "Video",
                            tint = if (!isVideoOn) RoseAccent else IndigoPrimary
                        )
                    }

                    // Raise Hand
                    FilledTonalIconButton(
                        onClick = { isHandRaised = !isHandRaised },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (isHandRaised) AmberGold.copy(alpha = 0.3f) else SurfaceVariantLight
                        ),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PanTool,
                            contentDescription = "Mkono",
                            tint = if (isHandRaised) AmberGold else TextSecondaryDark
                        )
                    }

                    // Save Transcript
                    FilledTonalIconButton(
                        onClick = {
                            viewModel.saveMeetingTranscript(
                                meetingId = meeting.id,
                                meetingTitle = meeting.title,
                                courseCode = meeting.courseCode ?: "AHP",
                                text = "Nakala ya Mkutano: ${meeting.title}. Maelezo: $currentCaption",
                                isSummary = false,
                                language = "sw"
                            )
                            Toast.makeText(context, "Nakala ya mkutano imehifadhiwa kwenye wingu!", Toast.LENGTH_SHORT).show()
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = EmeraldContainer),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SaveAs,
                            contentDescription = "Hifadhi Nakala",
                            tint = EmeraldAccent
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = RoseAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.CallEnd, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Toka Kwenye Mkutano (Leave)", fontWeight = FontWeight.Bold)
            }
        }
    )
}
