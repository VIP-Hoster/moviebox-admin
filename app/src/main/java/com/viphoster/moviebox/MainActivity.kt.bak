package com.viphoster.moviebox
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Tab
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.viphoster.moviebox.data.ApiClient
import com.viphoster.moviebox.data.MediaItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFF3B82F6),
                background = Color(0xFF0B0F19),
                surface = Color(0xFF131A2A)
            )) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0B0F19)) {
                    AdminControlApp()
                }
                }
            }
        }
    }

@Composable
fun AdminControlApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("mbx_admin_prefs", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()

    var adminPass by remember { mutableStateOf(prefs.getString("admin_pass", "") ?: "") }
    var passInput by remember { mutableStateOf("VIP-99206654") }
    var selectedTab by remember { mutableStateOf(0) }

    var catalog by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var invitesList by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var sessionsList by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var usersList by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }

    var loading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }

    var syncRunning by remember { mutableStateOf(false) }
    var syncProgress by remember { mutableStateOf(0) }
    var syncMessage by remember { mutableStateOf("") }
    var syncStartedAtMs by remember { mutableStateOf(0L) }

    var newLabel by remember { mutableStateOf("") }
    var newDays by remember { mutableStateOf("30") }
    var newAllow18 by remember { mutableStateOf(false) }

    fun copyText(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "Copied: $text", Toast.LENGTH_SHORT).show()
    }

    suspend fun refreshAll(pw: String) {
        if (pw.isBlank()) return
        loading = true
        val bearer = "Bearer $pw"
        coroutineScope {
            val catJob = async {
                try { catalog = ApiClient.api.getCatalog(bearer).items } catch (_: Exception) {}
            }
            val ovJob = async {
                try {
                    val ov = ApiClient.api.getAdminOverview(bearer)
                    val rawInv = ov["invites"]
                    invitesList = when (rawInv) {
                        is List<*> -> rawInv.mapNotNull { it as? Map<String, Any?> }
                        is Map<*, *> -> rawInv.entries.map { (k, v) ->
                            val m = (v as? Map<String, Any?>)?.toMutableMap() ?: mutableMapOf()
                            if (!m.containsKey("code")) m["code"] = k.toString()
                            m
                        }
                        else -> emptyList()
                    }
                    val rawSess = ov["sessions"]
                    sessionsList = when (rawSess) {
                        is List<*> -> rawSess.mapNotNull { it as? Map<String, Any?> }
                        is Map<*, *> -> rawSess.entries.map { (k, v) ->
                            val m = (v as? Map<String, Any?>)?.toMutableMap() ?: mutableMapOf()
                            if (!m.containsKey("token")) m["token"] = k.toString()
                            m
                        }
                        else -> emptyList()
                    }
                } catch (_: Exception) {}
            }
            val usersJob = async {
                try {
                    val uRes = ApiClient.api.getAdminUsers(bearer)
                    usersList = (uRes["users"] as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()
                } catch (_: Exception) {}
            }
            catJob.await()
            ovJob.await()
            usersJob.await()
        }
        loading = false
    }

    LaunchedEffect(adminPass, syncRunning) {
        if (adminPass.isBlank()) return@LaunchedEffect
        val bearer = "Bearer $adminPass"
        while (true) {
            try {
                val st = ApiClient.api.getAdminSyncStatus(bearer)
                val running = st["running"] == true
                val prog = (st["progress"] as? Number)?.toInt() ?: 0
                val msg = st["message"]?.toString().orEmpty()
                if (running && !syncRunning) syncStartedAtMs = System.currentTimeMillis()
                val wasRunning = syncRunning
                syncRunning = running
                syncProgress = prog.coerceIn(0, 100)
                syncMessage = msg
                if (wasRunning && !running) refreshAll(adminPass)
                if (!running) break
            } catch (_: Exception) { break }
            delay(1200)
        }
    }

    LaunchedEffect(adminPass) { if (adminPass.isNotBlank()) refreshAll(adminPass) }

    if (adminPass.isBlank()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("MovieBox Admin", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("Admin Control Panel", color = Color.Gray, fontSize = 14.sp)
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(
                value = passInput, onValueChange = { passInput = it },
                label = { Text("Admin Password") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    val pw = passInput.trim()
                    if (pw.isNotEmpty()) {
                        prefs.edit().putString("admin_pass", pw).apply()
                        adminPass = pw
                    }
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Unlock Admin Panel", fontWeight = FontWeight.Bold) }
        }
        return
    }

    val bearer = remember(adminPass) { "Bearer $adminPass" }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("MovieBox Admin", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("${catalog.size} items • ${usersList.size} users • ${invitesList.size} codes", color = Color.Gray, fontSize = 12.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { scope.launch { refreshAll(adminPass) } }) { Text("Refresh", fontSize = 12.sp) }
                OutlinedButton(onClick = { prefs.edit().remove("admin_pass").apply(); adminPass = "" }) { Text("Lock", fontSize = 12.sp) }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (syncRunning || syncProgress in 1..99 || syncMessage.isNotBlank()) {
            val etaText = remember(syncProgress, syncStartedAtMs, syncRunning) {
                if (!syncRunning || syncProgress <= 5 || syncStartedAtMs == 0L) ""
                else {
                    val elapsedSec = ((System.currentTimeMillis() - syncStartedAtMs) / 1000.0).coerceAtLeast(1.0)
                    val remSec = ((elapsedSec / syncProgress) * (100 - syncProgress)).toInt()
                    if (remSec > 0) " • ~${remSec}s left" else ""
                }
            }
            Surface(color = Color(0xFF16213A), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (syncRunning) "Syncing Google Drive..." else "Drive Sync Status", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("${syncProgress}%$etaText", color = Color(0xFF60A5FA), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(progress = { syncProgress / 100f }, modifier = Modifier.fillMaxWidth().height(6.dp))
                    if (syncMessage.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(syncMessage, color = Color.LightGray, fontSize = 11.sp)
                    }
 var tab by remember { mutableIntStateOf(1) }
                           }
            }
        }

        var tab by remember { mutableIntStateOf(1) }
            val adminTabs = listOf(
                "Users (${usersList.size})",
                "Media (${catalog.size})",
                "Storage",
                "Network (${invitesList.size})",
                "Server Info",
                "Admin Bot"
            )
            ScrollableTabRow(
                selectedTabIndex = tab.coerceIn(0, 5),
                edgePadding = 0.dp,
                containerColor = Color.Transparent,
                contentColor = Color.White,
                divider = {}
            ) {
                adminTabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = tab == idx,
                        onClick = { tab = idx },
                        text = {
                            Text(
                                text = label,
                                fontSize = 13.sp,
                                fontWeight = if (tab == idx) FontWeight.Bold else FontWeight.Normal,
                                color = if (tab == idx) Color(0xFF60A5FA) else Color.Gray
                            )
                        }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (tab == 2) {
                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF161B26), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Storage Management", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                        Text("Catalog Items: ${catalog.size}", color = Color.LightGray, fontSize = 13.sp)
                        Button(onClick = { scope.launch { try { ApiClient.api.adminSync(bearer); refreshAll(adminPass) } catch (e: Exception) { Toast.makeText(context, "${e.message}", Toast.LENGTH_SHORT).show() } } }) {
                            Text("Sync Google Drive")
                        }
                    }
                }
            } else if (tab == 3) {
                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF161B26), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Network Management", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                        Text("Cloudflare DoH: Enabled (1.1.1.1 / 1.0.0.1)", color = Color(0xFF34D399), fontSize = 12.sp)
                        Text("Active Invite Codes: ${invitesList.size}", color = Color.LightGray, fontSize = 13.sp)
                    }
                }
            } else if (tab == 4) {
                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF161B26), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Server Info", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                        Text("Backend: https://moviebox-cloud-1.onrender.com", color = Color.LightGray, fontSize = 12.sp)
                        Text("Timeout: 60s • Status: Online", color = Color(0xFF34D399), fontSize = 12.sp)
                    }
                }
            } else if (tab == 5) {
                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF161B26), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Admin Bot", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)
                        Text("Automation & bulk actions ready.", color = Color.Gray, fontSize = 12.sp)
                    }
                }
            }

        Spacer(Modifier.height(10.dp))

        if (selectedTab == 0) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !busy && !syncRunning,
                    onClick = {
                        scope.launch {
                            busy = true
                            try {
                                ApiClient.api.adminSync(bearer)
                                syncStartedAtMs = System.currentTimeMillis()
                                syncProgress = 5
                                syncMessage = "Starting Drive scan..."
                                syncRunning = true
                            } catch (e: Exception) { Toast.makeText(context, "Sync error: ${e.message}", Toast.LENGTH_SHORT).show() }
                            finally { busy = false }
                        }
                    },
                    modifier = Modifier.weight(1.2f), shape = RoundedCornerShape(10.dp)
                ) { Text(if (syncRunning) "Syncing..." else "Sync Drive", fontSize = 12.sp, fontWeight = FontWeight.Bold) }

                OutlinedButton(
                    enabled = !busy,
                    onClick = { scope.launch { busy = true; try { ApiClient.api.adminPublicAll(bearer); refreshAll(adminPass) } finally { busy = false } } },
                    modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)
                ) { Text("Public All", fontSize = 12.sp) }

                OutlinedButton(
                    enabled = !busy,
                    onClick = { scope.launch { busy = true; try { ApiClient.api.adminPrivateAll(bearer); refreshAll(adminPass) } finally { busy = false } } },
                    modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)
                ) { Text("Private All", fontSize = 12.sp) }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value = search, onValueChange = { search = it }, placeholder = { Text("Filter admin items (${catalog.size})...") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            val filtered = remember(catalog, search) {
                val q = search.trim()
                if (q.isEmpty()) catalog else catalog.filter { it.displayTitle().contains(q, ignoreCase = true) }
            }
            if (loading && catalog.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else if (tab == 0) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(filtered, key = { it.id }) { item ->
                        val isPub = item.public != false
                        val is18 = item.isAdult == true
                        Surface(color = Color(0xFF131A2A), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(item.displayTitle(), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text("${item.category ?: "Media"} • ${if (isPub) "Public" else "Private"}", color = Color.Gray, fontSize = 12.sp)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    var localPub by remember(item.id, isPub) { mutableStateOf(isPub) }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (localPub) "Public" else "Private",
                            color = if (localPub) Color(0xFF34D399) else Color.Gray,
                            fontSize = 12.sp
                        )
                        Switch(
                            checked = localPub,
                            onCheckedChange = { checked ->
                                localPub = checked
                                scope.launch {
                                    try {
                                        ApiClient.api.setMediaVisibility(
                                            bearer,
                                            item.id,
                                            mapOf("public" to checked)
                                        )
                                        refreshAll(adminPass)
                                    } catch (e: Exception) {
                                        localPub = !checked
                                        Toast.makeText(context, "Toggle failed: ${e.message}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )
                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
                item {
                    Surface(color = Color(0xFF131A2A), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Generate Access Invite Code", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = newLabel, onValueChange = { newLabel = it }, placeholder = { Text("Friend / Label") }, singleLine = true, modifier = Modifier.weight(1.6f))
                                OutlinedTextField(value = newDays, onValueChange = { newDays = it.filter { c -> c.isDigit() } }, placeholder = { Text("Days") }, singleLine = true, modifier = Modifier.weight(0.8f))
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                FilterChip(selected = newAllow18, onClick = { newAllow18 = !newAllow18 }, label = { Text(if (newAllow18) "18+ Enabled" else "18+ Off", fontSize = 12.sp) })
                                Button(
                                    enabled = !busy,
                                    onClick = {
                                        scope.launch {
                                            busy = true
                                            try {
                                                val daysInt = newDays.toIntOrNull()?.coerceIn(1, 3650) ?: 30
                                                val res = ApiClient.api.createAdminInvite(bearer, mapOf("label" to newLabel.trim(), "days" to daysInt, "allow_18" to newAllow18))
                                                val createdCode = res["code"]?.toString().orEmpty()
                                                if (createdCode.isNotEmpty()) copyText("Invite Code", createdCode)
                                                newLabel = ""
                                                refreshAll(adminPass)
                                            } catch (e: Exception) { Toast.makeText(context, "Create failed: ${e.message}", Toast.LENGTH_SHORT).show() }
                                            finally { busy = false }
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) { Text("Generate & Copy", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }

                item {
                    Text("Users Logged In With Invite Codes (${usersList.size})", color = Color(0xFF93C5FD), fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                }

                if (usersList.isEmpty()) {
                    item { Text("No Google-bound invite users recorded yet.", color = Color.Gray, fontSize = 12.sp) }
                } else {
                    usersList.forEach { u -> item {
                        val email = u["email"]?.toString().orEmpty()
                        val name = u["name"]?.toString().orEmpty()
                        val label = u["label"]?.toString().orEmpty()
                        val code = u["invite_code"]?.toString().orEmpty()
                        val lastLogin = u["last_login"]?.toString().orEmpty().take(19).replace("T", " ")
                        val allow18 = u["allow_18"] == true
                        val revoked = u["revoked"] == true
                        val watchingCnt = (u["watching"] as? List<*>)?.size ?: 0
                        val watchedCnt = (u["watched"] as? List<*>)?.size ?: 0

                        Surface(color = Color(0xFF131A2A), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(if (name.isNotBlank()) "$name ($label)" else label.ifBlank { email }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(if (revoked) "REVOKED" else if (allow18) "18+ ON" else "Standard", color = if (revoked) Color(0xFFF87171) else Color(0xFF34D399), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                if (email.isNotBlank()) Text("Email: $email", color = Color.LightGray, fontSize = 12.sp)
                                Text("Code: $code • Watching: $watchingCnt • Watched: $watchedCnt", color = Color(0xFF60A5FA), fontSize = 12.sp)
                                if (lastLogin.isNotBlank()) Text("Last login: $lastLogin UTC", color = Color.Gray, fontSize = 11.sp)
                            }
                        }
                    }
                }

        }

                item {
                    Text("Active Sessions (${sessionsList.size})", color = Color(0xFF93C5FD), fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                }

                if (sessionsList.isEmpty()) {
                    item { Text("No active guest sessions right now.", color = Color.Gray, fontSize = 12.sp) }
                } else {
                    sessionsList.forEach { s -> item {
                        val sLabel = s["label"]?.toString() ?: s["email"]?.toString() ?: "Session"
                        val sRole = s["role"]?.toString() ?: "guest"
                        val sCode = s["invite_code"]?.toString().orEmpty()
                        val sExp = s["expires_at"]?.toString().orEmpty().take(10)
                        Surface(color = Color(0xFF131A2A), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("$sLabel ($sRole)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(listOfNotNull(sCode.takeIf { it.isNotBlank() }?.let { "Code: $it" }, sExp.takeIf { it.isNotBlank() }?.let { "Expires: $it" }).joinToString(" • ").ifBlank { "Active" }, color = Color.Gray, fontSize = 11.sp)
                            }
                        }
                    }
                }

        }

                item {
                    Text("Issued Invite Codes (${invitesList.size})", color = Color(0xFF93C5FD), fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                }

                invitesList.forEach { inv -> item {
                    val code = inv["code"]?.toString().orEmpty()
                    val label = inv["label"]?.toString().orEmpty()
                    val boundEmail = inv["bound_email"]?.toString() ?: inv["email"]?.toString().orEmpty()
                    val exp = inv["expires_at"]?.toString().orEmpty().take(10)
                    val is18 = inv["allow_18"] == true

                    Surface(color = Color(0xFF131A2A), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("$code • $label", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(if (boundEmail.isNotBlank()) "Used by: $boundEmail • Exp: $exp" else "Unused • Expires: $exp", color = if (boundEmail.isNotBlank()) Color(0xFF34D399) else Color.Gray, fontSize = 11.sp)
                                }
                                OutlinedButton(onClick = { copyText("Invite Code", code) }) { Text("Copy", fontSize = 11.sp) }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = is18, onClick = { scope.launch { ApiClient.api.toggleAdminInviteAdult(bearer, code, mapOf("allow_18" to !is18)); refreshAll(adminPass) } }, label = { Text(if (is18) "18+ Allowed" else "No 18+", fontSize = 11.sp) })
                                OutlinedButton(onClick = { scope.launch { ApiClient.api.revokeAdminInvite(bearer, code); Toast.makeText(context, "Revoked $code", Toast.LENGTH_SHORT).show(); refreshAll(adminPass) } }) {
                                    Text("Revoke", color = Color(0xFFF87171), fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
                }
            }
        }
    }
}
