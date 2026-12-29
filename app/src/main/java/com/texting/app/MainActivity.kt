package com.texting.app

import android.os.Bundle
import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.isSystemInDarkTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TextingApp() }
    }
}

private data class ConversationPreview(val name: String, val message: String, val time: String)

@Composable
private fun TextingApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var updateStatus by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var signedIn by remember { mutableStateOf(false) }
    var showIntro by remember { mutableStateOf(true) }
    val dark = isSystemInDarkTheme()
    val ink = if (dark) Color(0xFFF1F0DF) else Color(0xFF29251F)
    val mutedInk = if (dark) Color(0xFFCAC8B8) else Color(0xFF686057)
    val previews = listOf(
        ConversationPreview("Welcome to Texting", "Your private messaging space starts here.", "Now"),
        ConversationPreview("Messages stay simple", "No stories. No ads. Just messages.", "")
    )

    // Check for an update once whenever the app is opened.
    LaunchedEffect(Unit) {
        updateStatus = "Checking for updates..."
        updateStatus = UpdateManager.checkAndInstall(context as Activity)
        while (updateStatus == "Update downloading...") {
            delay(1000)
            updateStatus = UpdateManager.getDownloadStatus(context) ?: break
        }
    }

    MaterialTheme {
        Box(modifier = Modifier.fillMaxSize()) {
            AnalogBackground(dark = dark)
            if (showIntro) {
                IntroScreen(
                    dark = dark,
                    ink = ink,
                    mutedInk = mutedInk,
                    onContinue = { showIntro = false }
                )
            } else if (!signedIn) {
                Column(
                    modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(28.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("Texting", fontSize = 40.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.SansSerif, color = ink)
                    Spacer(Modifier.height(8.dp))
                    Text("Simple. Private. Just messages.", color = mutedInk, fontFamily = FontFamily.SansSerif)
                    Spacer(Modifier.height(36.dp))
                    Text("Get started", style = MaterialTheme.typography.headlineSmall, color = ink, fontFamily = FontFamily.SansSerif)
                    Spacer(Modifier.height(8.dp))
                    Text("Enter your phone number to begin.", color = ink, fontFamily = FontFamily.SansSerif)
                    Spacer(Modifier.height(20.dp))
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it.filter(Char::isDigit).take(15) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Phone number") },
                        placeholder = { Text("Include country code") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { if (phone.length >= 8) signedIn = true },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = phone.length >= 8
                    ) { Text("Continue") }
                    Spacer(Modifier.height(12.dp))
                    Text("Prototype only — account verification is not connected yet.", color = mutedInk, style = MaterialTheme.typography.bodySmall)
                }
            } else {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Texting", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = ink, fontFamily = FontFamily.SansSerif)
                            Text("Your conversations", color = mutedInk)
                        }
                        TextButton(onClick = { signedIn = false }) { Text("Sign out") }
                    }
                    Spacer(Modifier.height(24.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(previews) { item ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                colors = CardDefaults.cardColors(containerColor = if (dark) Color(0xFF303D34).copy(alpha = 0.88f) else Color(0xFFF9F5E9).copy(alpha = 0.92f))
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(item.name, fontWeight = FontWeight.SemiBold, color = ink)
                                        Text(item.message, color = mutedInk)
                                    }
                                    Text(item.time, color = mutedInk, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Offline UI prototype. Real messaging is not connected yet.", color = mutedInk, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = {
                        scope.launch {
                            updateStatus = "Checking for updates..."
                            updateStatus = UpdateManager.checkAndInstall(context as Activity)
                            while (updateStatus == "Update downloading...") {
                                delay(1000)
                                updateStatus = UpdateManager.getDownloadStatus(context) ?: break
                            }
                        }
                    }) { Text("Check for updates") }
                }
            }
            if (updateStatus.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .background(if (dark) Color(0xFF263B31).copy(alpha = 0.96f) else Color(0xFFF2EBD8).copy(alpha = 0.96f))
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        updateStatus,
                        color = ink,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center
                    )
                    if (updateStatus == "Update downloaded. Tap Install update.") {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                try {
                                    UpdateManager.installDownloadedUpdate(context)
                                } catch (e: Exception) {
                                    updateStatus = "Couldn't open installer: ${e.localizedMessage ?: "try again"}"
                                }
                            }
                        ) {
                            Text("Install update")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IntroScreen(
    dark: Boolean,
    ink: Color,
    mutedInk: Color,
    onContinue: () -> Unit
) {
    val principles = listOf("ads", "bloatware", "distraction")
    var active by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(2200)
            active = (active + 1) % principles.size
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 30.dp, vertical = 44.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(id = R.drawable.logo),
            contentDescription = "Texting logo",
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .clip(RoundedCornerShape(38.dp))
        )
        Spacer(Modifier.height(14.dp))
        Text(
            "A little less noise. A little more human.",
            color = mutedInk,
            fontSize = 16.sp,
            fontFamily = FontFamily.SansSerif,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(58.dp))
        Row(
            modifier = Modifier.width(300.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            // Reserve a fixed slot for the zero so changing word widths never move it.
            Box(
                modifier = Modifier.width(48.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "0",
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif,
                    color = ink
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier.width(220.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                AnimatedContent(
                    targetState = principles[active],
                    transitionSpec = {
                        (slideInVertically { it } + fadeIn()) togetherWith
                            (slideOutVertically { -it } + fadeOut())
                    },
                    label = "principle-word"
                ) { word ->
                    Text(
                        word,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif,
                        color = ink
                    )
                }
            }
        }
        Spacer(Modifier.height(28.dp))
        Text(
            "💯 Emotion",
            fontSize = 25.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.SansSerif,
            color = ink
        )
        Spacer(Modifier.height(58.dp))
        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
            Text("Let's begin")
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "Made for conversations, not attention.",
            color = mutedInk,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AnalogBackground(dark: Boolean) {
    val board = Color(0xFF263B31)
    val paper = Color(0xFFF2EBD8)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (dark) board else paper)
            .drawBehind {
                val width = size.width
                val height = size.height
                if (dark) {
                    // Subtle chalk dust and imperfect board marks.
                    for (i in 0..22) {
                        val y = height * i / 22f
                        drawLine(
                            color = Color.White.copy(alpha = 0.025f),
                            start = Offset(0f, y),
                            end = Offset(width, y + 3f),
                            strokeWidth = 1.2f
                        )
                    }
                    for (i in 0..34) {
                        val x = width * i / 34f
                        drawLine(
                            color = Color.White.copy(alpha = 0.018f),
                            start = Offset(x, 0f),
                            end = Offset(x + 5f, height),
                            strokeWidth = 0.7f
                        )
                    }
                } else {
                    // Faint ruled-paper lines and a soft pencil margin.
                    for (i in 1..32) {
                        val y = height * i / 33f
                        drawLine(
                            color = Color(0xFF718E9B).copy(alpha = 0.17f),
                            start = Offset(0f, y),
                            end = Offset(width, y),
                            strokeWidth = 1f
                        )
                    }
                    drawLine(
                        color = Color(0xFFB66F68).copy(alpha = 0.28f),
                        start = Offset(width * 0.105f, 0f),
                        end = Offset(width * 0.105f, height),
                        strokeWidth = 1.5f
                    )
                }
            }
    )
}
