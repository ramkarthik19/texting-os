package com.texting.app

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TextingApp() }
    }
}

private data class ChatMessage(val body: String, val mine: Boolean, val time: String)
private data class Conversation(val name: String, val preview: String, val time: String, val unread: Int = 0)

@Composable
private fun TextingApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = isSystemInDarkTheme()
    val ink = if (dark) Color(0xFFF1F0DF) else Color(0xFF29251F)
    val muted = if (dark) Color(0xFFCAC8B8) else Color(0xFF686057)
    val card = if (dark) Color(0xFF303D34).copy(alpha = 0.94f) else Color(0xFFF9F5E9).copy(alpha = 0.96f)
    var updateStatus by remember { mutableStateOf("") }
    var showIntro by remember { mutableStateOf(true) }
    var phone by remember { mutableStateOf("") }
    var countryCode by remember { mutableStateOf("+91") }
    var otp by remember { mutableStateOf("") }
    var showOtp by remember { mutableStateOf(false) }
    var verified by remember { mutableStateOf(false) }
    var screen by remember { mutableStateOf("chats") }
    var selectedChat by remember { mutableStateOf("Welcome to Texting") }
    var draft by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("Texting user") }
    var about by remember { mutableStateOf("Available") }
    var notifications by remember { mutableStateOf(true) }
    var privateProfile by remember { mutableStateOf(true) }
    val messages = remember { mutableStateMapOf<String, MutableList<ChatMessage>>() }
    val conversations = listOf(
        Conversation("Welcome to Texting", "Your private messaging space starts here.", "Now"),
        Conversation("Messages stay simple", "No stories. No ads. Just messages.", "Yesterday")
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
        Box(Modifier.fillMaxSize()) {
            AnalogBackground(dark)
            when {
                showIntro -> IntroScreen { showIntro = false }
                !verified && !showOtp -> {
                    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(28.dp), verticalArrangement = Arrangement.Center) {
                        Text("Texting", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = ink)
                        Spacer(Modifier.height(8.dp))
                        Text("Simple. Private. Just messages.", color = muted)
                        Spacer(Modifier.height(36.dp))
                        Text("Your phone number", style = MaterialTheme.typography.headlineSmall, color = ink)
                        Spacer(Modifier.height(8.dp))
                        Text("Use your number to set up your account.", color = muted)
                        Spacer(Modifier.height(20.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(value = countryCode, onValueChange = { v -> countryCode = v.filter { it.isDigit() || it == '+' }.take(4) }, modifier = Modifier.weight(0.32f), label = { Text("Code") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                            OutlinedTextField(value = phone, onValueChange = { phone = it.filter(Char::isDigit).take(15) }, modifier = Modifier.weight(0.68f), label = { Text("Mobile number") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                        }
                        Spacer(Modifier.height(18.dp))
                        Button(onClick = { showOtp = true }, modifier = Modifier.fillMaxWidth(), enabled = countryCode.startsWith("+") && countryCode.length > 1 && phone.length >= 8) { Text("Continue") }
                        Spacer(Modifier.height(12.dp))
                        Text("Verification will connect when the server is ready. No SMS is sent in this prototype.", color = muted, style = MaterialTheme.typography.bodySmall)
                        if (BuildConfig.DEBUG) {
                            Spacer(Modifier.height(18.dp))
                            TextButton(onClick = { verified = true; showOtp = false; screen = "chats" }, modifier = Modifier.fillMaxWidth()) {
                                Text("Preview app without verification")
                            }
                            Text("Development preview only. This does not create or verify an account.", color = muted, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                !verified && showOtp -> {
                    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(28.dp), verticalArrangement = Arrangement.Center) {
                        TextButton(onClick = { showOtp = false; otp = "" }) { Text("Back") }
                        Spacer(Modifier.height(18.dp))
                        Text("Verify your number", style = MaterialTheme.typography.headlineSmall, color = ink)
                        Spacer(Modifier.height(8.dp))
                        Text("Enter the six-digit code for $countryCode $phone.", color = muted)
                        Spacer(Modifier.height(22.dp))
                        OutlinedTextField(value = otp, onValueChange = { otp = it.filter(Char::isDigit).take(6) }, modifier = Modifier.fillMaxWidth(), label = { Text("Verification code") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) { Text("Verify") }
                        Spacer(Modifier.height(12.dp))
                        Text("OTP sending and verification are not connected yet.", color = muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
                screen == "chat" -> {
                    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { screen = "chats" }) { Text("Back") }
                            Column(Modifier.weight(1f)) {
                                Text(selectedChat, color = ink, fontWeight = FontWeight.SemiBold)
                                Text("Conversation", color = muted, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val chatMessages = messages[selectedChat].orEmpty()
                            if (chatMessages.isEmpty()) {
                                item { Text("This conversation is empty. Send a message to start.", color = muted, modifier = Modifier.fillMaxWidth().padding(top = 32.dp), textAlign = TextAlign.Center) }
                            }
                            items(chatMessages) { msg ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (msg.mine) Arrangement.End else Arrangement.Start) {
                                    Card(colors = CardDefaults.cardColors(containerColor = card), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(0.82f)) {
                                        Column(Modifier.padding(12.dp)) {
                                            Text(msg.body, color = ink)
                                            Text(msg.time, color = muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.End))
                                        }
                                    }
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = draft, onValueChange = { draft = it }, modifier = Modifier.weight(1f), placeholder = { Text("Message") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text), singleLine = true)
                            Button(onClick = {
                                val value = draft.trim()
                                if (value.isNotEmpty()) {
                                    val list = messages[selectedChat]?.toMutableList() ?: mutableListOf()
                                    list.add(ChatMessage(value, true, "Now"))
                                    messages[selectedChat] = list
                                    draft = ""
                                }
                            }, enabled = draft.isNotBlank()) { Text("Send") }
                        }
                        Text("Local demo only — messages are not sent to another device.", color = muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                screen == "settings" -> {
                    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(22.dp)) {
                        TextButton(onClick = { screen = "chats" }) { Text("Back to chats") }
                        Text("Settings", fontSize = 30.sp, fontWeight = FontWeight.SemiBold, color = ink)
                        Spacer(Modifier.height(20.dp))
                        SettingRow("Notifications", if (notifications) "On" else "Off", { notifications = !notifications }, card, ink, muted)
                        SettingRow("Private profile", if (privateProfile) "On" else "Off", { privateProfile = !privateProfile }, card, ink, muted)
                        SettingRow("Appearance", if (dark) "System dark theme" else "System light theme", {}, card, ink, muted)
                        SettingRow("Check for updates", updateStatus.ifBlank { "Check now" }, {
                            scope.launch {
                                updateStatus = "Checking for updates..."
                                updateStatus = UpdateManager.checkAndInstall(context as Activity)
                                while (updateStatus == "Update downloading...") {
                                    delay(1000)
                                    updateStatus = UpdateManager.getDownloadStatus(context) ?: break
                                }
                            }
                        }, card, ink, muted)
                        Spacer(Modifier.height(20.dp))
                        Text("Texting is currently an offline interface prototype. Account sync and real messaging will be connected to the server.", color = muted, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(18.dp))
                        TextButton(onClick = { verified = false; showOtp = false; screen = "chats" }) { Text("Sign out") }
                    }
                }
                screen == "profile" -> {
                    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(22.dp)) {
                        TextButton(onClick = { screen = "chats" }) { Text("Back to chats") }
                        Text("Profile", fontSize = 30.sp, fontWeight = FontWeight.SemiBold, color = ink)
                        Spacer(Modifier.height(22.dp))
                        OutlinedTextField(value = displayName, onValueChange = { displayName = it.take(40) }, modifier = Modifier.fillMaxWidth(), label = { Text("Display name") }, singleLine = true)
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(value = about, onValueChange = { about = it.take(80) }, modifier = Modifier.fillMaxWidth(), label = { Text("About") }, singleLine = true)
                        Spacer(Modifier.height(12.dp))
                        Text("Phone: $countryCode $phone", color = muted)
                        Text("Profile changes are stored only on this screen for now.", color = muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
                else -> {
                    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Texting", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = ink)
                                Text("Your conversations", color = muted)
                            }
                            TextButton(onClick = { screen = "profile" }) { Text("Profile") }
                            TextButton(onClick = { screen = "settings" }) { Text("Settings") }
                        }
                        Spacer(Modifier.height(20.dp))
                        OutlinedTextField(value = "", onValueChange = {}, modifier = Modifier.fillMaxWidth(), enabled = false, placeholder = { Text("Search conversations (coming soon)") }, singleLine = true)
                        Spacer(Modifier.height(14.dp))
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(conversations) { item ->
                                Card(modifier = Modifier.fillMaxWidth().clickable { selectedChat = item.name; screen = "chat" }, shape = RoundedCornerShape(8.dp), colors = CardDefaults.cardColors(containerColor = card)) {
                                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(item.name, fontWeight = FontWeight.SemiBold, color = ink)
                                            Text(item.preview, color = muted, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(item.time, color = muted, style = MaterialTheme.typography.labelSmall)
                                            if (item.unread > 0) Text(item.unread.toString(), color = ink)
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("Demo conversations only. Contacts and live messages are not connected.", color = muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (updateStatus.isNotBlank() && !showIntro) {
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().background(if (dark) Color(0xFF263B31).copy(alpha = 0.96f) else Color(0xFFF2EBD8).copy(alpha = 0.96f)).padding(horizontal = 20.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(updateStatus, color = ink, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    if (updateStatus == "Update downloaded. Tap Install update.") {
                        Spacer(Modifier.height(6.dp))
                        Button(onClick = {
                            try { UpdateManager.installDownloadedUpdate(context) }
                            catch (e: Exception) { updateStatus = "Couldn't open installer: ${e.localizedMessage ?: "try again"}" }
                        }) { Text("Install update") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingRow(title: String, value: String, onClick: () -> Unit, background: Color, ink: Color, muted: Color) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable { onClick() }, colors = CardDefaults.cardColors(containerColor = background), shape = RoundedCornerShape(8.dp)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = ink, modifier = Modifier.weight(1f))
            Text(value, color = muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun IntroScreen(onContinue: () -> Unit) {
    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.Center) {
        TextButton(onClick = onContinue, modifier = Modifier.padding(24.dp)) {
            Text("Let's begin", color = Color(0xFFF1F0DF), fontSize = 34.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.SansSerif, letterSpacing = 0.4.sp)
        }
    }
}

@Composable
private fun AnalogBackground(dark: Boolean) {
    val board = Color(0xFF263B31)
    val paper = Color(0xFFF2EBD8)
    Box(Modifier.fillMaxSize().background(if (dark) board else paper).drawBehind {
        val width = size.width
        val height = size.height
        if (dark) {
            for (i in 0..22) {
                val y = height * i / 22f
                drawLine(Color.White.copy(alpha = 0.025f), Offset(0f, y), Offset(width, y + 3f), 1.2f)
            }
            for (i in 0..34) {
                val x = width * i / 34f
                drawLine(Color.White.copy(alpha = 0.018f), Offset(x, 0f), Offset(x + 5f, height), 0.7f)
            }
        } else {
            for (row in 0..46) for (column in 0..23) {
                val x = width * (column + if (row % 2 == 0) 0.28f else 0.72f) / 24f
                val y = height * (row + 0.35f) / 47f
                drawCircle(Color(0xFF786D5B).copy(alpha = 0.035f), 0.65f, Offset(x, y))
            }
        }
    })
}
