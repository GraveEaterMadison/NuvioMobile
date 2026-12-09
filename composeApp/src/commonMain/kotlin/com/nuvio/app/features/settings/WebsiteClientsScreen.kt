package com.nuvio.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nuvio.app.features.simkl.SimklAuthRepository
import com.nuvio.app.features.simkl.SimklConnectionMode
import com.nuvio.app.features.simkl.SimklLibraryEntry
import com.nuvio.app.features.simkl.SimklListStatus
import com.nuvio.app.features.simkl.SimklSyncRepository
import com.nuvio.app.features.tracking.TrackingRefreshIntent

private enum class WebsiteClientTab { SIMKL, MY_DRAMA_LIST }

private data class LibraryFilter(val label: String, val status: SimklListStatus?)

private val libraryFilters = listOf(
    LibraryFilter("All", null),
    LibraryFilter("Watching", SimklListStatus.WATCHING),
    LibraryFilter("Plan to watch", SimklListStatus.PLAN_TO_WATCH),
    LibraryFilter("Completed", SimklListStatus.COMPLETED),
    LibraryFilter("On hold", SimklListStatus.ON_HOLD),
    LibraryFilter("Dropped", SimklListStatus.DROPPED),
)

/**
 * Native tracking hub. Simkl uses Nuvio's existing authenticated API and sync
 * repositories; MyDramaList remains browseable until the user supplies an API key.
 */
@Composable
internal fun WebsiteClientsScreen(onBack: () -> Unit) {
    var selectedTab by rememberSaveable { mutableStateOf(WebsiteClientTab.SIMKL) }
    var selectedFilter by rememberSaveable { mutableStateOf("All") }
    val uriHandler = LocalUriHandler.current

    SimklAuthRepository.ensureLoaded()
    SimklSyncRepository.ensureLoaded()
    val authState by SimklAuthRepository.uiState.collectAsStateWithLifecycle()
    val syncState by SimklSyncRepository.state.collectAsStateWithLifecycle()

    LaunchedEffect(authState.mode) {
        if (authState.mode == SimklConnectionMode.CONNECTED) {
            SimklSyncRepository.refreshAsync(TrackingRefreshIntent.INVALIDATED)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = onBack, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                Text("Back")
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Your trackers", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Your watchlists, progress and ratings", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ClientTabChip("Simkl", selectedTab == WebsiteClientTab.SIMKL) {
                selectedTab = WebsiteClientTab.SIMKL
            }
            ClientTabChip("MyDramaList", selectedTab == WebsiteClientTab.MY_DRAMA_LIST) {
                selectedTab = WebsiteClientTab.MY_DRAMA_LIST
            }
        }

        when (selectedTab) {
            WebsiteClientTab.SIMKL -> SimklLibraryContent(
                authState = authState,
                entries = syncState.snapshot.entries,
                isLoading = syncState.isLoading || authState.isLoading,
                errorMessage = syncState.errorMessage,
                selectedFilter = selectedFilter,
                onFilterSelected = { selectedFilter = it },
                onConnect = {
                    SimklAuthRepository.onConnectRequested()?.let(uriHandler::openUri)
                },
                onSync = {
                    SimklSyncRepository.refreshAsync(TrackingRefreshIntent.INVALIDATED)
                },
                onOpenWebsite = { uriHandler.openUri("https://simkl.com/") },
                onDisconnect = SimklAuthRepository::onDisconnectRequested,
            )
            WebsiteClientTab.MY_DRAMA_LIST -> MyDramaListContent(
                onOpenWebsite = { uriHandler.openUri("https://mydramalist.com/") },
                onOpenApiDocs = { uriHandler.openUri("https://mydramalist.github.io/MDL-API/") },
            )
        }
    }
}

@Composable
private fun ClientTabChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
    )
}

@Composable
private fun SimklLibraryContent(
    authState: com.nuvio.app.features.simkl.SimklAuthUiState,
    entries: List<SimklLibraryEntry>,
    isLoading: Boolean,
    errorMessage: String?,
    selectedFilter: String,
    onFilterSelected: (String) -> Unit,
    onConnect: () -> Unit,
    onSync: () -> Unit,
    onOpenWebsite: () -> Unit,
    onDisconnect: () -> Unit,
) {
    if (authState.mode != SimklConnectionMode.CONNECTED) {
        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Simkl", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Connect your account to bring your shows, movies and anime into Nuvio. Your existing Simkl sync, progress and rating features will be used.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = onConnect, enabled = !authState.isLoading) {
                        Text(if (authState.isLoading) "Connecting…" else "Connect Simkl")
                    }
                    if (authState.error != null) {
                        Text("Connection needs attention: ${authState.error.name.lowercase().replace('_', ' ')}", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            OutlinedButton(onClick = onOpenWebsite) { Text("Open Simkl website") }
        }
        return
    }

    val activeFilter = libraryFilters.firstOrNull { it.label == selectedFilter } ?: libraryFilters.first()
    val visibleEntries = entries.filter { activeFilter.status == null || it.status == activeFilter.status }
    val watchingCount = entries.count { it.status == SimklListStatus.WATCHING }
    val plannedCount = entries.count { it.status == SimklListStatus.PLAN_TO_WATCH }
    val completedCount = entries.count { it.status == SimklListStatus.COMPLETED }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StatCard("Watching", watchingCount.toString(), Modifier.weight(1f))
            StatCard("Planned", plannedCount.toString(), Modifier.weight(1f))
            StatCard("Completed", completedCount.toString(), Modifier.weight(1f))
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(authState.username?.let { "Hi, $it" } ?: "Your Simkl library", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("${entries.size} tracked titles", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = onSync, enabled = !isLoading) {
                if (isLoading) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (isLoading) "Syncing" else "Sync")
            }
        }

        if (errorMessage != null) {
            Text(
                errorMessage,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(libraryFilters, key = { it.label }) { filter ->
                FilterChip(
                    selected = selectedFilter == filter.label,
                    onClick = { onFilterSelected(filter.label) },
                    label = { Text(filter.label, maxLines = 1) },
                )
            }
        }

        if (visibleEntries.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                when {
                    isLoading && entries.isEmpty() -> Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator()
                        Text(
                            "Loading your Simkl library…",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    entries.isEmpty() -> Text(
                        "Your Simkl library will appear here after syncing.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> Text(
                        "No titles in ${activeFilter.label.lowercase()} yet.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 112.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(visibleEntries, key = { it.stableKey() ?: "${it.media?.title}-${it.status}" }) { entry ->
                    SimklPosterCard(entry)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButtonLike("Open Simkl", onOpenWebsite)
            TextButtonLike("Disconnect", onDisconnect)
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun SimklPosterCard(entry: SimklLibraryEntry) {
    val media = entry.media
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(0.68f)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            val poster = entry.localPosterUrl ?: media?.poster
            if (!poster.isNullOrBlank()) {
                AsyncImage(
                    model = poster,
                    contentDescription = media?.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("NUVIO", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            entry.status?.let { status ->
                Surface(
                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                    shape = RoundedCornerShape(7.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                ) {
                    Text(status.apiValue.replace("plantowatch", "Plan to watch").replaceFirstChar { it.uppercase() }, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Text(media?.title ?: "Untitled", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val progress = if (entry.totalEpisodesCount > 0) "${entry.watchedEpisodesCount}/${entry.totalEpisodesCount} episodes" else media?.year?.toString().orEmpty()
        if (progress.isNotBlank()) Text(progress, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TextButtonLike(label: String, onClick: () -> Unit) {
    Text(
        label,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelLarge,
    )
}

@Composable
private fun MyDramaListContent(
    onOpenWebsite: () -> Unit,
    onOpenApiDocs: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("MyDramaList", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "The native tracker is not connected yet. MyDramaList requires its own developer API key; Nuvio’s existing MDBList ratings integration is a separate service and cannot be used to sign in here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(onClick = onOpenWebsite, modifier = Modifier.fillMaxWidth()) {
                        Text("Open MyDramaList")
                    }
                    OutlinedButton(onClick = onOpenApiDocs, modifier = Modifier.fillMaxWidth()) {
                        Text("API documentation")
                    }
                }
            }
        }

        Text("What API access enables", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FeatureLine("Search dramas, movies and people")
            FeatureLine("Browse title details, posters, cast and reviews")
            FeatureLine("Read your watchlists and completion status")
            FeatureLine("Update episode progress, ratings and reviews")
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Setup requirements", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "A MyDramaList developer API key is required for API requests. Personal list changes also need an authorized OAuth bearer token. The API key is not stored by Nuvio yet, so this page stays read-only until the native account flow is implemented.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FeatureLine(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
