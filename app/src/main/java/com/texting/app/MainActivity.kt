package com.texting.app

import android.os.Bundle
import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
    var countryCode by remember { mutableStateOf("+91") }
    var otp by remember { mutableStateOf("") }
    var showOtp by remember { mutableStateOf(false) }
    var signedIn by remember { mutableStateOf(false) }
    var showIntro by remember { mutableStateOf(true) }
    val dark = isSystemInDarkTheme()
    val ink = if (dark) Color(0xFFF1F0DF) else Color(0xFF29251F)
    val mutedInk = if (dark) Color(0xFFCAC8B8) else Color(0xFF686057)
    val previews = listOf(
        ConversationPreview("Welcome to Texting", "Your private messaging space starts here.", "Now"),
        ConversationPreview("Messages stay simple", "No stories. No ads. Just messages.", "")
    )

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
                IntroScreen(onContinue = { showIntro = false })
            } else if (!signedIn && !showOtp) {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp), verticalArrangement = Arrangement.Center) {
                    Text("Texting", fontSize = 40.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.SansSerif, color = ink)
                    Spacer(Modifier.height(8.dp))
                    Text("Simple. Private. Just messages.", color = mutedInk, fontFamily = FontFamily.SansSerif)
                    Spacer(Modifier.height(36.dp))
                    Text("Your phone number", style = MaterialTheme.typography.headlineSmall, color = ink, fontFamily = FontFamily.SansSerif)
                    Spacer(Modifier.height(8.dp))
                    Text("We'll use this number for your account.", color = mutedInk, fontFamily = FontFamily.SansSerif)
                    Spacer(Modifier.height(20.dp))
                    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = countryCode, onValueChange = { value -> countryCode = value.filter { it.isDigit() || it == '+' }.take(4).let { if (it.isEmpty()) "+" else if (it.startsWith("+")) it else "+$it" } }, modifier = Modifier.weight(0.32f), label = { Text("Code") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                        OutlinedTextField(value = phone, onValueChange = { phone = it.filter(Char::isDigit).take(15) }, modifier = Modifier.weight(0.68f), label = { Text("Mobile number") }, placeholder = { Text("Enter number") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                    }
                    Spacer(Modifier.height(18.dp))
                    Button(onClick = { showOtp = true; otp = "" }, modifier = Modifier.fillMaxWidth(), enabled = countryCode.length >= 2 && phone.length >= 8) { Text("Continue") }
                    Spacer(Modifier.height(12.dp))
                    Text("Phone verification will be enabled when the server is connected.", color = mutedInk, style = MaterialTheme.typography.bodySmall)
                }
            } else if (!signedIn && showOtp) {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(28.dp), verticalArrangement = Arrangement.Center) {
                    TextButton(onClick = { showOtp = false; otp = "" }) { Text("Back") }
                    Spacer(Modifier.height(18.dp))
                    Text("Verify your number", style = MaterialTheme.typography.headlineSmall, color = ink, fontFamily = FontFamily.SansSerif)
                    Spacer(Modifier.height(8.dp))
                    Text("Enter the six-digit code for $countryCode $phone.", color = mutedInk)
                    Spacer(Modifier.height(22.dp))
                    OutlinedTextField(value = otp, onValueChange = { otp = it.filter(Char::isDigit).take(6) }, modifier = Modifier.fillMaxWidth(), label = { Text("Verification code") }, placeholder = { Text("6-digit code") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = {}, modifier = Modifier.fillMaxWidth(), enabled = false) { Text("Verify") }
                    Spacer(Modifier.height(12.dp))
                    Text("OTP sending and verification will be connected to your Raspberry Pi server. No code has been sent yet.", color = mutedInk, style = MaterialTheme.typography.bodySmall)
                }
            } else {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp)) {
                    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Texting", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = ink, fontFamily = FontFamily.SansSerif)
                            Text("Your conversations", color = mutedInk)
                        }
                        TextButton(onClick = { signedIn = false; showOtp = false; otp = "" }) { Text("Sign out") }
                    }
                    Spacer(Modifier.height(24.dp))
                    androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(previews) { item ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                colors = CardDefaults.cardColors(containerColor = if (dark) Color(0xFF303D34).copy(alpha = 0.88f) else Color(0xFFF9F5E9).copy(alpha = 0.92f))
                            ) {
                                androidx.compose.foundation.layout.Row(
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
            if (updateStatus.isNotBlank() && !showIntro) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .background(if (dark) Color(0xFF263B31).copy(alpha = 0.96f) else Color(0xFFF2EBD8).copy(alpha = 0.96f))
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(updateStatus, color = ink, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    if (updateStatus == "Update downloaded. Tap Install update.") {
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = {
                            try {
                                UpdateManager.installDownloadedUpdate(context)
                            } catch (e: Exception) {
                                updateStatus = "Couldn't open installer: ${e.localizedMessage ?: "try again"}"
                            }
                        }) { Text("Install update") }
                    }
                }
            }
        }
    }
}

@Composable
private fun IntroScreen(onContinue: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        TextButton(
            onClick = onContinue,
            modifier = Modifier.padding(24.dp)
        ) {
            Text(
                text = "Let's begin",
                color = Color(0xFFF1F0DF),
                fontSize = 34.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Cursive,
                letterSpacing = 0.4.sp
            )
        }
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
                    for (row in 0..46) {
                        for (column in 0..23) {
                            val x = width * (column + if (row % 2 == 0) 0.28f else 0.72f) / 24f
                            val y = height * (row + 0.35f) / 47f
                            drawCircle(
                                color = Color(0xFF786D5B).copy(alpha = 0.035f),
                                radius = 0.65f,
                                center = Offset(x, y)
                            )
                        }
                    }
                }
            }
    )
}
