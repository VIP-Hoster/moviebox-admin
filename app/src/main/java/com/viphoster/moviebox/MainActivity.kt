package com.viphoster.moviebox

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
    var catalog by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }

    suspend fun refreshCatalog(pw: String) {
        if (pw.isBlank()) return
        loading = true
        try {
            catalog = ApiClient.api.getCatalog("Bearer $pw").items
        } catch (e: Exception) {
            Toast.makeText(context, "Load failed: ${e.message}", Toast.LENGTH_SHORT).show()
        } finally {
            loading = false
        }
    }

    LaunchedEffect(adminPass) {
        if (adminPass.isNotBlank()) refreshCatalog(adminPass)
    }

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
                value = passInput,
                onValueChange = { passInput = it },
                label = { Text("Admin Password") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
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
            ) {
                Text("Unlock Admin Panel", fontWeight = FontWeight.Bold)
            }
        }
        return
    }

    val bearer = remember(adminPass) { "Bearer $adminPass" }
    val filtered = remember(catalog, search) {
        val q = search.trim()
        if (q.isEmpty()) catalog
        else catalog.filter { it.displayTitle().contains(q, ignoreCase = true) }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("MovieBox Admin", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("${catalog.size} library items", color = Color.Gray, fontSize = 12.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { scope.launch { refreshCatalog(adminPass) } }) {
                    Text("Refresh", fontSize = 12.sp)
                }
                OutlinedButton(onClick = {
                    prefs.edit().remove("admin_pass").apply()
                    adminPass = ""
                }) {
                    Text("Lock", fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                enabled = !busy,
                onClick = {
                    scope.launch {
                        busy = true
                        try {
                            ApiClient.api.adminSync(bearer)
                            Toast.makeText(context, "Drive sync started!", Toast.LENGTH_SHORT).show()
                            refreshCatalog(adminPass)
                        } catch (e: Exception) {
                            Toast.makeText(context, "Sync error: ${e.message}", Toast.LENGTH_SHORT).show()
                        } finally { busy = false }
                    }
                },
                modifier = Modifier.weight(1.2f),
                shape = RoundedCornerShape(10.dp)
            ) { Text("Sync Drive", fontSize = 12.sp, fontWeight = FontWeight.Bold) }

            OutlinedButton(
                enabled = !busy,
                onClick = {
                    scope.launch {
                        busy = true
                        try {
                            ApiClient.api.adminPublicAll(bearer)
                            Toast.makeText(context, "All items set to Public", Toast.LENGTH_SHORT).show()
                            refreshCatalog(adminPass)
                        } catch (e: Exception) {
                            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                        } finally { busy = false }
                    }
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) { Text("Public All", fontSize = 12.sp) }

            OutlinedButton(
                enabled = !busy,
                onClick = {
                    scope.launch {
                        busy = true
                        try {
                            ApiClient.api.adminPrivateAll(bearer)
                            Toast.makeText(context, "All items set to Private", Toast.LENGTH_SHORT).show()
                            refreshCatalog(adminPass)
                        } catch (e: Exception) {
                            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                        } finally { busy = false }
                    }
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) { Text("Private All", fontSize = 12.sp) }
        }

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Filter admin items (${catalog.size})...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(10.dp))

        if (loading && catalog.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    val isPub = item.public != false
                    val is18 = item.isAdult == true
                    Surface(
                        color = Color(0xFF131A2A),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(item.displayTitle(), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(
                                    "${item.category ?: "Media"} • ${if (isPub) "Public" else "Private"}${if (is18) " • 18+" else ""}",
                                    color = Color.Gray,
                                    fontSize = 12.sp
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = isPub,
                                    onClick = {
                                        scope.launch {
                                            try {
                                                ApiClient.api.setMediaVisibility(bearer, item.id, mapOf("public" to !isPub))
                                                refreshCatalog(adminPass)
                                            } catch (e: Exception) {
                                                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    label = { Text(if (isPub) "Public" else "Private", fontSize = 11.sp) }
                                )
                                FilterChip(
                                    selected = is18,
                                    onClick = {
                                        scope.launch {
                                            try {
                                                ApiClient.api.setMediaAdult(bearer, item.id, mapOf("is_adult" to !is18, "adult" to !is18))
                                                refreshCatalog(adminPass)
                                            } catch (e: Exception) {
                                                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    label = { Text("18+", fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
