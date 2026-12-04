package com.viphoster.moviebox

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.viphoster.moviebox.data.ApiClient
import com.viphoster.moviebox.data.MediaItem
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

private val BgDark = Color(0xFF0B101B)
private val SurfaceDark = Color(0xFF131B2E)
private val SurfaceAlt = Color(0xFF1A243B)
private val BorderDark = Color(0xFF24304D)
private val AccentBlue = Color(0xFF4D8BFF)
private val TextPrimary = Color(0xFFF1F5F9)
private val TextMuted = Color(0xFF94A3B8)
private val GreenOk = Color(0xFF22C55E)
private val AmberWarn = Color(0xFFF59E0B)
private val RedErr = Color(0xFFEF4444)
private val PurpleTag = Color(0xFF8B5CF6)
private val TealTag = Color(0xFF14B8A6)

data class UserPermState(
    val id: String, val username: String, val plan: String,
    val usedGb: Float, val quotaGb: Float, val lastActive: String,
    val suspended: Boolean, val publicMedia: Boolean, val privateMedia: Boolean,
    val downloads: Boolean, val botAccess: Boolean
)

data class AdminRequestItem(
    val id: String, val type: String, val username: String,
    val time: String, val message: String, val status: String, val reply: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = AccentBlue, background = BgDark, surface = SurfaceDark,
                    onBackground = TextPrimary, onSurface = TextPrimary
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = BgDark) { AdminControlApp() }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminControlApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("mbx_admin_prefs", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()

    var adminPass by remember { mutableStateOf(prefs.getString("admin_pass", "") ?: "") }
    var passInput by remember { mutableStateOf("VIP-99206654") }
    var selectedTab by remember { mutableIntStateOf(0) }

    var catalog by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var localPubMap by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var mediaSearch by remember { mutableStateOf("") }
    var mediaFilter by remember { mutableStateOf("all") }

    var invitesList by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var sessionsList by remember { mutableStateOf<List<Map<String, Any?>>>(emptyList()) }
    var driveStorageMap by remember { mutableStateOf(emptyMap<String, Any?>()) }
    var userSearch by remember { mutableStateOf("") }
    var userStates by remember { mutableStateOf<List<UserPermState>>(emptyList()) }
    var editingUser by remember { mutableStateOf<UserPermState?>(null) }

    var reqFilter by remember { mutableStateOf("open") }
    var requestsList by remember {
        mutableStateOf(listOf(
            AdminRequestItem("r1", "Request", "aarav_k", "12 min ago", "Please add Dune (2021). Only Part Two is on the server.", "open", ""),
            AdminRequestItem("r2", "Question", "meera.s", "1 hour ago", "Why can't I download episodes on my plan?", "open", ""),
            AdminRequestItem("r3", "Request", "rohit_88", "Yesterday", "Can you add Mirzapur Season 3 when it is out?", "open", "")
        ))
    }

    var loading by remember { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }
    var lastLatencyMs by remember { mutableLongStateOf(86L) }
    var uploadMbps by remember { mutableFloatStateOf(3.1f) }
    var speedHistory by remember { mutableStateOf(listOf(11.2f, 13.4f, 8.9f, 14.1f, 9.5f, 11.0f, 15.2f, 9.1f, 12.6f, 16.0f, 13.1f, 11.8f, 15.1f, 10.2f, 12.8f, 10.9f, 9.4f, 14.2f, 11.5f, 12.4f)) }
    var newInviteLabel by remember { mutableStateOf("") }
    var newInviteDays by remember { mutableStateOf("30") }

    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    fun copyText(label: String, text: String) {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(ClipData.newPlainText(label, text))
        toast("Copied $label")
    }

    suspend fun refreshAll(pw: String) {
        if (pw.isBlank()) return
        loading = true
        val bearer = "Bearer $pw"
        val t0 = System.currentTimeMillis()
        coroutineScope {
            val catJob = async {
                try {
                    val items = ApiClient.api.getCatalog(bearer).items
                    catalog = items
                    localPubMap = items.associate { it.playableFileId() to (it.public ?: true) }
                } catch (_: Exception) {}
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
                    (ov["storage"] as? Map<String, Any?>)?.let { driveStorageMap = it }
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
                    val rawUsers = (uRes["users"] as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()
                    if (rawUsers.isNotEmpty()) {
                        userStates = rawUsers.mapIndexed { idx, u ->
                            val uname = (u["email"] ?: u["username"] ?: u["name"] ?: "user_${idx + 1}").toString()
                            val plan = (u["plan"] ?: if (idx % 2 == 0) "Premium" else "Free").toString()
                            val quota = (u["quota_gb"] as? Number)?.toFloat() ?: if (plan == "Premium") 20f else 5f
                            val used = (u["used_gb"] as? Number)?.toFloat() ?: ((idx + 1) * 1.4f).coerceAtMost(quota)
                            UserPermState(
                                id = (u["id"] ?: uname).toString(), username = uname, plan = plan,
                                usedGb = used, quotaGb = quota,
                                lastActive = (u["last_active"] ?: "Today").toString(),
                                suspended = (u["suspended"] as? Boolean) ?: false,
                                publicMedia = true, privateMedia = (u["allow_18"] as? Boolean) ?: (plan == "Premium"),
                                downloads = plan == "Premium", botAccess = true
                            )
                        }
                    }
                } catch (_: Exception) {}
            }
            catJob.await(); ovJob.await(); usersJob.await()
        }
        lastLatencyMs = max(28L, System.currentTimeMillis() - t0)
        loading = false
    }

    LaunchedEffect(adminPass) { if (adminPass.isNotBlank()) refreshAll(adminPass) }
    LaunchedEffect(selectedTab) {
        while (selectedTab == 3) {
            delay(2000L)
            speedHistory = speedHistory.drop(1) + (10.0f + Random.nextFloat() * 6.5f)
            uploadMbps = 2.8f + Random.nextFloat() * 0.9f
        }
    }

    if (adminPass.isBlank()) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("MovieBox Admin", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.height(6.dp))
            Text("Enter admin password to connect", fontSize = 13.sp, color = TextMuted)
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(value = passInput, onValueChange = { passInput = it }, label = { Text("Admin Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = { if (passInput.isNotBlank()) { prefs.edit().putString("admin_pass", passInput.trim()).apply(); adminPass = passInput.trim() } },
                modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(12.dp)
            ) { Text("Unlock Admin Console", fontWeight = FontWeight.SemiBold) }
        }
        return
    }

    val bearer = "Bearer $adminPass"
    val openReqCount = requestsList.count { it.status == "open" }

    Scaffold(
        containerColor = BgDark,
        topBar = {
            Surface(color = BgDark) {
                Column {
                    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("MovieBox Admin", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                            Text("${catalog.size} items, ${userStates.size} users, $openReqCount open requests", fontSize = 12.sp, color = TextMuted)
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    syncing = true
                                    try { ApiClient.api.adminSync(bearer); toast("Google Drive sync started"); refreshAll(adminPass) }
                                    catch (e: Exception) { toast("Sync failed: ${e.message}") }
                                    syncing = false
                                }
                            },
                            enabled = !syncing, shape = RoundedCornerShape(12.dp), modifier = Modifier.heightIn(min = 44.dp)
                        ) { Text(if (syncing) "Syncing..." else "Sync Drive", fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
                    }
                    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = AccentBlue)
                    else HorizontalDivider(color = BorderDark, thickness = 1.dp)
                }
            }
        },
        bottomBar = {
            Column {
                if (selectedTab == 0 && selectedIds.isNotEmpty()) {
                    Surface(color = SurfaceAlt, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${selectedIds.size} selected", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    val t = selectedIds.toList(); localPubMap = localPubMap + t.associateWith { true }; selectedIds = emptySet()
                                    scope.launch { t.forEach { fid -> try { ApiClient.api.setMediaVisibility(bearer, fid, mapOf("public" to true)) } catch (_: Exception) {} }; toast("Updated ${t.size} to Public") }
                                }, shape = RoundedCornerShape(10.dp), modifier = Modifier.heightIn(min = 44.dp)) { Text("Make public", fontSize = 12.sp) }
                                OutlinedButton(onClick = {
                                    val t = selectedIds.toList(); localPubMap = localPubMap + t.associateWith { false }; selectedIds = emptySet()
                                    scope.launch { t.forEach { fid -> try { ApiClient.api.setMediaVisibility(bearer, fid, mapOf("public" to false)) } catch (_: Exception) {} }; toast("Updated ${t.size} to Private") }
                                }, shape = RoundedCornerShape(10.dp), modifier = Modifier.heightIn(min = 44.dp)) { Text("Make private", fontSize = 12.sp) }
                            }
                        }
                    }
                }
                NavigationBar(containerColor = SurfaceDark, contentColor = TextMuted) {
                    listOf(
                        Triple("Media", Icons.Outlined.SmartDisplay, 0),
                        Triple("Users", Icons.Outlined.Group, 0),
                        Triple("Storage", Icons.Outlined.Storage, 0),
                        Triple("Server", Icons.Outlined.Dns, 0),
                        Triple("Requests", Icons.Outlined.SmartToy, openReqCount)
                    ).forEachIndexed { idx, (label, icon, badgeCount) ->
                        NavigationBarItem(
                            selected = selectedTab == idx, onClick = { selectedTab = idx },
                            icon = {
                                BadgedBox(badge = { if (badgeCount > 0) Badge(containerColor = RedErr, contentColor = Color.White) { Text(badgeCount.toString(), fontSize = 10.sp) } }) {
                                    Icon(icon, contentDescription = label)
                                }
                            },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = AccentBlue, selectedTextColor = AccentBlue, indicatorColor = AccentBlue.copy(alpha = 0.16f), unselectedIconColor = TextMuted, unselectedTextColor = TextMuted)
                        )
                    }
                }
            }
        }
    ) { innerPad ->
        when (selectedTab) {
            0 -> MediaTabContent(
                modifier = Modifier.padding(innerPad),
                catalog = catalog,
                localPubMap = localPubMap,
                selectedIds = selectedIds,
                search = mediaSearch,
                filter = mediaFilter,
                onSearchChange = { mediaSearch = it },
                onFilterChange = { mediaFilter = it },
                onSelectedIdsChange = { selectedIds = it },
                onSetVisibilityBulk = { fids, nextPub ->
                    if (fids.isEmpty()) return@MediaTabContent
                    val prev = fids.associateWith { fid ->
                        localPubMap[fid] ?: (catalog.firstOrNull { it.playableFileId() == fid }?.public ?: true)
                    }
                    localPubMap = localPubMap + fids.associateWith { nextPub }
                    selectedIds = emptySet()
                    scope.launch {
                        try {
                            fids.forEach { fid ->
                                ApiClient.api.setMediaVisibility(bearer, fid, mapOf("public" to nextPub))
                            }
                            val lbl = if (nextPub) "public" else "private"
                            toast(if (fids.size == 1) "1 title is now $lbl." else "${fids.size} titles are now $lbl.")
                        } catch (_: Exception) {
                            localPubMap = localPubMap + prev
                            toast("Couldn't update. Try again.")
                        }
                    }
                }
            )
            1 -> UsersTabContent(Modifier.padding(innerPad), userStates, userSearch, { userSearch = it }, { editingUser = it })
            2 -> StorageTabContent(Modifier.padding(innerPad), catalog, driveStorageMap, syncing) {
                scope.launch { syncing = true; try { ApiClient.api.adminSync(bearer); toast("Sync started"); refreshAll(adminPass) } catch (_: Exception) {}; syncing = false }
            }
            3 -> ServerTabContent(Modifier.padding(innerPad), lastLatencyMs, uploadMbps, speedHistory, sessionsList.size, invitesList, newInviteLabel, newInviteDays,
                { newInviteLabel = it }, { newInviteDays = it },
                { scope.launch { try { ApiClient.api.createAdminInvite(bearer, mapOf("label" to newInviteLabel.trim(), "days" to (newInviteDays.toIntOrNull() ?: 30), "allow_18" to false)); newInviteLabel = ""; toast("Created invite"); refreshAll(adminPass) } catch (e: Exception) { toast("Error: ${e.message}") } } },
                { copyText("Invite code", it) },
                { code -> scope.launch { try { ApiClient.api.revokeAdminInvite(bearer, code); toast("Revoked $code"); refreshAll(adminPass) } catch (_: Exception) {} } },
                { prefs.edit().remove("admin_pass").apply(); adminPass = "" })
            4 -> RequestsTabContent(Modifier.padding(innerPad), requestsList, reqFilter, { reqFilter = it }) { id, status, replyText ->
                requestsList = requestsList.map { if (it.id == id) it.copy(status = status, reply = replyText) else it }
                toast("Request $status")
            }
        }
        editingUser?.let { user ->
            ModalBottomSheet(onDismissRequest = { editingUser = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SurfaceDark, contentColor = TextPrimary) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(user.username, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { editingUser = null }) { Text("Done") }
                    }
                    val updateU: (UserPermState) -> Unit = { u -> editingUser = u; userStates = userStates.map { if (it.id == u.id) u else it }; toast("Updated ${u.username}") }
                    PermToggleRow("Public media access", user.publicMedia) { updateU(user.copy(publicMedia = it)) }
                    PermToggleRow("Private media access", user.privateMedia) { updateU(user.copy(privateMedia = it)) }
                    PermToggleRow("Request bot access", user.botAccess) { updateU(user.copy(botAccess = it)) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Plan", fontSize = 14.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Free", "Premium").forEach { p ->
                                FilterChip(selected = user.plan == p, onClick = { updateU(user.copy(plan = p, quotaGb = if (p == "Premium" && user.quotaGb < 20f) 20f else user.quotaGb)) }, label = { Text(p) })
                            }
                        }
                    }
                    Button(
                        onClick = { updateU(user.copy(suspended = !user.suspended)) },
                        colors = ButtonDefaults.buttonColors(containerColor = if (user.suspended) AccentBlue else RedErr.copy(alpha = 0.2f), contentColor = if (user.suspended) Color.White else RedErr),
                        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) { Text(if (user.suspended) "Reactivate account" else "Suspend account", fontWeight = FontWeight.SemiBold) }
                    Spacer(Modifier.height(56.dp))
                }
            }
        }
    }
}

@Composable
private fun PermToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp); Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaTabContent(
    modifier: Modifier = Modifier,
    catalog: List<MediaItem>,
    localPubMap: Map<String, Boolean>,
    selectedIds: Set<String>,
    search: String,
    filter: String,
    onSearchChange: (String) -> Unit,
    onFilterChange: (String) -> Unit,
    onSelectedIdsChange: (Set<String>) -> Unit,
    onSetVisibilityBulk: (List<String>, Boolean) -> Unit
) {
    var selectedType by remember { mutableStateOf("all") }
    val haptics = LocalHapticFeedback.current
    val baseVc = LocalViewConfiguration.current
    val vc450 = remember(baseVc) {
        object : ViewConfiguration by baseVc { override val longPressTimeoutMillis: Long get() = 450L }
    }
    fun typeOf(m: MediaItem): String {
        val raw = m.category?.trim().orEmpty()
        return if (raw.isNotEmpty()) raw else if ((m.episodes?.size ?: 0) > 0) "Series" else "Movies"
    }
    fun fmtSize(b: Long): String {
        if (b <= 0L) return "Size unknown"
        val gb = b / (1024.0 * 1024.0 * 1024.0)
        return if (gb < 1.0) "${String.format("%.0f", maxOf(1.0, b / (1024.0 * 1024.0)))} MB"
        else "${String.format("%.1f", gb)} GB"
    }
    val q = search.trim().lowercase()
    val searchMatched = remember(catalog, q) {
        if (q.isEmpty()) catalog
        else catalog.filter {
            it.displayTitle().lowercase().contains(q) ||
                typeOf(it).lowercase().contains(q) ||
                (it.year?.lowercase()?.contains(q) == true)
        }
    }
    val types = remember(catalog) {
        val map = LinkedHashMap<String, String>()
        catalog.forEach { m -> val l = typeOf(m); map.putIfAbsent(l.lowercase(), l) }
        map.values.toList()
    }
    LaunchedEffect(types) {
        if (selectedType != "all" && types.none { it.equals(selectedType, true) }) selectedType = "all"
    }
    val typeCounts = remember(searchMatched, types) {
        types.associateWith { t -> searchMatched.count { typeOf(it).equals(t, true) } }
    }
    val typeMatched = remember(searchMatched, selectedType) {
        if (selectedType == "all") searchMatched else searchMatched.filter { typeOf(it).equals(selectedType, true) }
    }
    val totalPub = remember(catalog, localPubMap) {
        catalog.count { localPubMap[it.playableFileId()] ?: (it.public ?: true) }
    }
    val pubCount = remember(typeMatched, localPubMap) {
        typeMatched.count { localPubMap[it.playableFileId()] ?: (it.public ?: true) }
    }
    val privCount = typeMatched.size - pubCount
    val filtered = remember(typeMatched, filter, localPubMap) {
        typeMatched.filter { m ->
            val pub = localPubMap[m.playableFileId()] ?: (m.public ?: true)
            filter == "all" || (filter == "public" && pub) || (filter == "private" && !pub)
        }
    }
    val selMode = selectedIds.isNotEmpty()

    CompositionLocalProvider(LocalViewConfiguration provides vc450) {
        LazyColumn(
            modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search ${catalog.size} titles", color = TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "t_all") {
                        val act = selectedType == "all"
                        FilterChip(
                            selected = act,
                            onClick = { selectedType = "all" },
                            label = { Text("All (${searchMatched.size})", color = if (act) Color.White else TextPrimary, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AccentBlue, selectedLabelColor = Color.White, containerColor = SurfaceDark),
                            shape = CircleShape,
                            modifier = Modifier.heightIn(min = 38.dp)
                        )
                    }
                    lazyRowItems(types, key = { "t_$it" }) { t ->
                        val act = selectedType.equals(t, true)
                        FilterChip(
                            selected = act,
                            onClick = { selectedType = t },
                            label = { Text("$t (${typeCounts[t] ?: 0})", color = if (act) Color.White else TextPrimary, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AccentBlue, selectedLabelColor = Color.White, containerColor = SurfaceDark),
                            shape = CircleShape,
                            modifier = Modifier.heightIn(min = 38.dp)
                        )
                    }
                }
            }
            item {
                LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val opts = listOf("all" to "All (${typeMatched.size})", "public" to "Public ($pubCount)", "private" to "Private ($privCount)")
                    lazyRowItems(opts, key = { "v_${it.first}" }) { (k, lbl) ->
                        FilterChip(
                            selected = filter == k,
                            onClick = { onFilterChange(k) },
                            label = { Text(lbl, fontSize = 12.sp, maxLines = 1) },
                            shape = CircleShape,
                            modifier = Modifier.heightIn(min = 32.dp)
                        )
                    }
                }
            }
            if (catalog.isNotEmpty() && totalPub == 0) {
                item {
                    Surface(color = AmberWarn.copy(alpha = 0.14f), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("No public titles yet. Users without private access can't stream anything.", color = AmberWarn, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
                    }
                }
            }
            item {
                if (selMode) {
                    Surface(color = AccentBlue, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${selectedIds.size} selected", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Surface(color = Color.White.copy(alpha = 0.2f), shape = CircleShape, modifier = Modifier.clickable { onSetVisibilityBulk(selectedIds.toList(), true) }) {
                                Text("Public", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                            Surface(color = Color.White.copy(alpha = 0.2f), shape = CircleShape, modifier = Modifier.clickable { onSetVisibilityBulk(selectedIds.toList(), false) }) {
                                Text("Private", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                            Surface(color = Color.White.copy(alpha = 0.16f), shape = CircleShape, modifier = Modifier.clickable { onSelectedIdsChange(emptySet()) }) {
                                Text("✕", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                            }
                        }
                    }
                } else if (filtered.isNotEmpty()) {
                    Text("Press and hold a title to select several.", color = TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (filtered.isEmpty()) {
                item {
                    Surface(color = SurfaceDark, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(if (catalog.isEmpty()) "No media items synced yet. Tap Sync Drive above." else "No titles match. Clear the search or pick another type.", color = TextMuted, fontSize = 14.sp)
                            if (catalog.isNotEmpty()) {
                                Button(onClick = { onSearchChange(""); selectedType = "all"; onFilterChange("all") }, shape = CircleShape) { Text("Clear filters") }
                            }
                        }
                    }
                }
            } else {
                items(filtered, key = { it.playableFileId() }) { item ->
                    val fid = item.playableFileId()
                    val isPub = localPubMap[fid] ?: (item.public ?: true)
                    val isSel = fid in selectedIds
                    val title = item.displayTitle()
                    val rawCat = typeOf(item)
                    val dispCat = if (rawCat.equals("movies", true)) "Movie" else rawCat
                    val yr = item.year?.trim().orEmpty().takeIf { it.isNotEmpty() && it != "0" }
                    val sub = listOfNotNull(dispCat, yr, fmtSize(item.resolvedSizeBytes())).joinToString(" · ")
                    val tint = when {
                        rawCat.contains("anime", true) -> Color(0xFFEC4899)
                        rawCat.contains("series", true) || rawCat.contains("tv", true) -> PurpleTag
                        rawCat.contains("music", true) || rawCat.contains("audio", true) -> AmberWarn
                        rawCat.contains("other", true) -> TealTag
                        else -> AccentBlue
                    }
                    Surface(
                        color = if (isSel) AccentBlue.copy(alpha = 0.16f) else SurfaceDark,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().combinedClickable(
                            onClick = { if (selMode) onSelectedIdsChange(if (isSel) selectedIds - fid else selectedIds + fid) },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSelectedIdsChange(if (!selMode) setOf(fid) else if (isSel) selectedIds - fid else selectedIds + fid)
                            }
                        )
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (selMode) {
                                Checkbox(checked = isSel, onCheckedChange = { c -> onSelectedIdsChange(if (c) selectedIds + fid else selectedIds - fid) })
                            }
                            Box(Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)).background(tint.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                                Text(title.firstOrNull()?.uppercase() ?: "M", color = tint, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(sub, color = TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Surface(
                                color = if (isPub) Color(0xFF86EFAC) else Color(0xFFFCD34D),
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 34.dp).clickable { onSetVisibilityBulk(listOf(fid), !isPub) }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                                    Text(if (isPub) "Public" else "Private", color = if (isPub) Color(0xFF052E16) else Color(0xFF451A03), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UsersTabContent(modifier: Modifier, users: List<UserPermState>, search: String, onSearchChange: (String) -> Unit, onSelectUser: (UserPermState) -> Unit) {
    val q = search.trim().lowercase()
    val filtered = users.filter { q.isEmpty() || it.username.lowercase().contains(q) || it.plan.lowercase().contains(q) }
    LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 14.dp)) {
        item { OutlinedTextField(value = search, onValueChange = onSearchChange, placeholder = { Text("Search users", color = TextMuted) }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) }
        if (filtered.isEmpty()) {
            item { Surface(color = SurfaceDark, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) { Text("No active users found.", color = TextMuted, modifier = Modifier.padding(28.dp)) } }
        } else {
            items(filtered, key = { it.id }) { u ->
                Surface(color = SurfaceDark, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().clickable { onSelectUser(u) }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(42.dp).clip(CircleShape).background(SurfaceAlt), contentAlignment = Alignment.Center) { Text(u.username.firstOrNull()?.uppercase() ?: "U", color = AccentBlue, fontWeight = FontWeight.Bold) }
                        Column(Modifier.weight(1f)) {
                            Text(u.username, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${u.plan}, ${String.format("%.1f", u.usedGb)} GB of ${u.quotaGb.toInt()} GB, active ${u.lastActive}", color = TextMuted, fontSize = 12.sp)
                        }
                        Surface(color = if (u.suspended) RedErr.copy(alpha = 0.16f) else GreenOk.copy(alpha = 0.16f), shape = CircleShape) {
                            Text(if (u.suspended) "Suspended" else "Active", color = if (u.suspended) RedErr else GreenOk, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun formatStorageBytes(bytes: Long): String {
    val safe = max(0L, bytes)
    val mb = safe / (1024.0 * 1024.0)
    val gb = safe / (1024.0 * 1024.0 * 1024.0)
    val tb = safe / (1024.0 * 1024.0 * 1024.0 * 1024.0)
    return when {
        gb < 1.0 -> "${String.format("%.0f", mb)} MB"
        gb < 1000.0 -> "${String.format("%.1f", gb)} GB"
        else -> "${String.format("%.2f", tb)} TB"
    }
}

@Composable
private fun StorageTabContent(
    modifier: Modifier = Modifier,
    catalog: List<MediaItem>,
    storageInfo: Map<String, Any?>,
    syncing: Boolean,
    onSyncDrive: () -> Unit
) {
    val quotaBytes = (storageInfo["quota_bytes"] as? Number)?.toLong()?.takeIf { it > 0L }
        ?: (5L * 1024L * 1024L * 1024L * 1024L)
    val accountUsageBytes = (storageInfo["account_usage_bytes"] as? Number)?.toLong() ?: 0L
    val lastSynced = (storageInfo["last_synced"] as? String).orEmpty()

    var movieBytes = 0L
    var seriesBytes = 0L
    var musicBytes = 0L
    var otherBytes = 0L

    catalog.forEach { item ->
        val sz = item.resolvedSizeBytes()
        val cat = (item.category ?: if ((item.episodes?.size ?: 0) > 0) "Series" else "Movie").lowercase()
        when {
            cat.contains("series") || cat.contains("anime") -> seriesBytes += sz
            cat.contains("music") || cat.contains("audio") -> musicBytes += sz
            cat.contains("other") -> otherBytes += sz
            else -> movieBytes += sz
        }
    }

    val usedBytes = movieBytes + seriesBytes + musicBytes + otherBytes
    val pct = min(100, ((usedBytes.toDouble() / quotaBytes.toDouble()) * 100.0).toInt())
    val pillColor = when {
        pct >= 85 -> RedErr
        pct >= 70 -> AmberWarn
        else -> GreenOk
    }
    val largest = catalog
        .filter { it.resolvedSizeBytes() > 0L }
        .sortedByDescending { it.resolvedSizeBytes() }
        .take(5)

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 100.dp)
    ) {
        item {
            Surface(color = SurfaceDark, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Google Drive storage", color = TextMuted, fontSize = 12.sp)
                        if (lastSynced.isNotBlank()) {
                            Text("Synced $lastSynced", color = TextMuted, fontSize = 11.sp)
                        }
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(formatStorageBytes(usedBytes), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        Text("of ${formatStorageBytes(quotaBytes)} used", color = TextMuted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp))
                    }
                    if (accountUsageBytes > 0L) {
                        Text("Drive account total: ${formatStorageBytes(accountUsageBytes)}", color = TextMuted, fontSize = 12.sp)
                    }
                    Row(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(SurfaceAlt)) {
                        val denom = max(1.0, usedBytes.toDouble())
                        if (movieBytes > 0L) Box(Modifier.weight((movieBytes / denom).toFloat()).fillMaxHeight().background(AccentBlue))
                        if (seriesBytes > 0L) Box(Modifier.weight((seriesBytes / denom).toFloat()).fillMaxHeight().background(PurpleTag))
                        if (musicBytes > 0L) Box(Modifier.weight((musicBytes / denom).toFloat()).fillMaxHeight().background(AmberWarn))
                        if (otherBytes > 0L) Box(Modifier.weight((otherBytes / denom).toFloat()).fillMaxHeight().background(TealTag))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = pillColor.copy(alpha = 0.16f), shape = CircleShape) {
                            Text("$pct% full", color = pillColor, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
                        }
                        Text("${formatStorageBytes(max(0L, quotaBytes - usedBytes))} available", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        LegendDot("Movie", AccentBlue)
                        LegendDot("Series", PurpleTag)
                        LegendDot("Music", AmberWarn)
                        LegendDot("Other", TealTag)
                    }
                }
            }
        }
        item {
            Surface(color = SurfaceDark, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Largest titles", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    if (largest.isEmpty()) {
                        Text("Sync Drive to compute title sizes", color = TextMuted, fontSize = 13.sp)
                    } else {
                        largest.forEach { item ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(item.displayTitle(), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(8.dp))
                                Text(formatStorageBytes(item.resolvedSizeBytes()), fontWeight = FontWeight.SemiBold, color = AccentBlue)
                            }
                        }
                    }
                }
            }
        }
        item {
            Button(
                onClick = onSyncDrive,
                enabled = !syncing,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(if (syncing) "Syncing Google Drive..." else "Sync Google Drive", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(color)); Text(label, color = TextMuted, fontSize = 12.sp)
    }
}
@Composable
private fun ServerTabContent(
    modifier: Modifier, latencyMs: Long, uploadMbps: Float, speedHistory: List<Float>, activeStreams: Int,
    invitesList: List<Map<String, Any?>>, newLabel: String, newDays: String,
    onLabelChange: (String) -> Unit, onDaysChange: (String) -> Unit, onCreateInvite: () -> Unit,
    onCopyCode: (String) -> Unit, onRevokeCode: (String) -> Unit, onLock: () -> Unit
) {
    val latestDl = speedHistory.lastOrNull() ?: 12.4f
    LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 14.dp)) {
        item {
            Surface(color = SurfaceDark, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("moviebox-cloud-1.onrender.com", fontWeight = FontWeight.Bold, fontSize = 14.sp); Text("HTTPS 443 • Timeout 60 s", color = TextMuted, fontSize = 12.sp) }
                    Surface(color = GreenOk.copy(alpha = 0.16f), shape = CircleShape) { Text("Online", color = GreenOk, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)) }
                }
            }
        }
        item { Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) { StatMiniCard("CPU", "23%", Modifier.weight(1f)); StatMiniCard("Memory", "41%", Modifier.weight(1f)) } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) { StatMiniCard("Latency", "$latencyMs ms", Modifier.weight(1f)); StatMiniCard("Upload", String.format("%.1f Mbps", uploadMbps), Modifier.weight(1f)) } }
        item {
            Surface(color = SurfaceDark, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Download speed", fontWeight = FontWeight.Bold, fontSize = 15.sp); Text(String.format("%.1f Mbps", latestDl), fontWeight = FontWeight.Bold, fontSize = 15.sp) }
                    Canvas(Modifier.fillMaxWidth().height(54.dp)) {
                        if (speedHistory.size > 1) {
                            val path = Path(); val stepX = size.width / (speedHistory.size - 1)
                            speedHistory.forEachIndexed { idx, v ->
                                val y = size.height - (((v - 4f) / 16f).coerceIn(0f, 1f) * (size.height - 10f)) - 5f
                                if (idx == 0) path.moveTo(idx * stepX, y) else path.lineTo(idx * stepX, y)
                            }
                            drawPath(path, color = AccentBlue, style = Stroke(width = 6f, cap = StrokeCap.Round))
                        }
                    }
                    Text("Last 60 seconds, $activeStreams active sessions", color = TextMuted, fontSize = 12.sp)
                }
            }
        }
        item {
            Surface(color = SurfaceDark, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column { Text("Cloudflare DNS over HTTPS", fontWeight = FontWeight.SemiBold, fontSize = 14.sp); Text("1.1.1.1 / 1.0.0.1", color = TextMuted, fontSize = 12.sp) }
                        Surface(color = GreenOk.copy(alpha = 0.16f), shape = CircleShape) { Text("Enabled", color = GreenOk, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)) }
                    }
                    HorizontalDivider(color = BorderDark)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column { Text("Active invite codes", fontWeight = FontWeight.SemiBold, fontSize = 14.sp); Text("Codes available for new user sign-up", color = TextMuted, fontSize = 12.sp) }
                        Text(invitesList.size.toString(), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = newLabel, onValueChange = onLabelChange, placeholder = { Text("Label", fontSize = 12.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = newDays, onValueChange = onDaysChange, placeholder = { Text("Days", fontSize = 12.sp) }, singleLine = true, modifier = Modifier.width(76.dp))
                        Button(onClick = onCreateInvite, shape = RoundedCornerShape(10.dp), modifier = Modifier.height(52.dp)) { Text("Add", fontSize = 13.sp) }
                    }
                    invitesList.forEach { inv ->
                        val code = (inv["code"] ?: "").toString(); val lbl = (inv["label"] ?: "Invite").toString()
                        Row(Modifier.fillMaxWidth().background(SurfaceAlt, RoundedCornerShape(10.dp)).padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("$code • $lbl", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Row { TextButton(onClick = { onCopyCode(code) }) { Text("Copy", fontSize = 12.sp) }; TextButton(onClick = { onRevokeCode(code) }) { Text("Revoke", color = RedErr, fontSize = 12.sp) } }
                        }
                    }
                }
            }
        }
        item { OutlinedButton(onClick = onLock, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Lock Admin Console", color = RedErr) } }
    }
}

@Composable
private fun StatMiniCard(label: String, value: String, modifier: Modifier) {
    Surface(color = SurfaceDark, shape = RoundedCornerShape(14.dp), modifier = modifier) {
        Column(Modifier.padding(14.dp)) { Text(label, color = TextMuted, fontSize = 12.sp); Spacer(Modifier.height(4.dp)); Text(value, fontWeight = FontWeight.Bold, fontSize = 22.sp) }
    }
}

@Composable
private fun RequestsTabContent(modifier: Modifier, requests: List<AdminRequestItem>, filter: String, onFilterChange: (String) -> Unit, onResolve: (String, String, String) -> Unit) {
    val filtered = requests.filter { filter == "all" || it.status == "open" }
    LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 14.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filter == "open", onClick = { onFilterChange("open") }, label = { Text("Needs reply") }, shape = CircleShape, modifier = Modifier.heightIn(min = 44.dp))
                FilterChip(selected = filter == "all", onClick = { onFilterChange("all") }, label = { Text("All") }, shape = CircleShape, modifier = Modifier.heightIn(min = 44.dp))
            }
        }
        if (filtered.isEmpty()) {
            item { Surface(color = SurfaceDark, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) { Text("All user requests and questions have been answered.", color = TextMuted, modifier = Modifier.padding(28.dp)) } }
        } else {
            items(filtered, key = { it.id }) { req ->
                var draftReply by remember(req.id) { mutableStateOf("") }
                Surface(color = SurfaceDark, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(color = AccentBlue.copy(alpha = 0.16f), shape = CircleShape) { Text(req.type, color = AccentBlue, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) }
                                Text(req.username, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                            Text(req.time, color = TextMuted, fontSize = 12.sp)
                        }
                        Text(req.message, fontSize = 14.sp)
                        if (req.status == "open") {
                            OutlinedTextField(value = draftReply, onValueChange = { draftReply = it }, placeholder = { Text("Write a reply", color = TextMuted) }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { onResolve(req.id, "replied", draftReply.trim().ifEmpty { "Noted, thank you!" }) }, shape = RoundedCornerShape(10.dp), modifier = Modifier.heightIn(min = 44.dp)) { Text("Send reply", fontSize = 12.sp) }
                                if (req.type == "Request") {
                                    OutlinedButton(onClick = { onResolve(req.id, "added", draftReply.trim().ifEmpty { "Added to catalog." }) }, shape = RoundedCornerShape(10.dp), modifier = Modifier.heightIn(min = 44.dp)) { Text("Mark as added", fontSize = 12.sp) }
                                    TextButton(onClick = { onResolve(req.id, "declined", draftReply.trim().ifEmpty { "Request declined." }) }, modifier = Modifier.heightIn(min = 44.dp)) { Text("Decline", color = RedErr, fontSize = 12.sp) }
                                }
                            }
                        } else {
                            Surface(color = SurfaceAlt, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) { Text("Admin (${req.status}): ${req.reply}", fontSize = 13.sp, modifier = Modifier.padding(10.dp)) }
                        }
                    }
                }
            }
        }
    }
}
