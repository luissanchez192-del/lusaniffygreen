package com.lusanify.music

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.view.View
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.core.content.ContextCompat
import androidx.mediarouter.app.MediaRouteButton
import coil.compose.AsyncImage
import com.google.android.gms.cast.framework.CastButtonFactory
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import java.util.Calendar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Green = Color(0xFF1DB954)
private val Background = Color(0xFF0A0A12)
private val Surface1 = Color(0xFF181818)
private val Surface2 = Color(0xFF282828)

private data class Category(val label: String, val query: String, val color: Color)

private val categories = listOf(
    Category("Pop", "pop hits", Color(0xFFE13300)),
    Category("Rock", "rock clásico", Color(0xFF8D67AB)),
    Category("Reggaetón", "reggaetón", Color(0xFFE8115B)),
    Category("Regional mexicano", "regional mexicano", Color(0xFF1E3264)),
    Category("Cumbia", "cumbia", Color(0xFFBA5D07)),
    Category("Electrónica", "música electrónica", Color(0xFF477D95)),
    Category("Hip hop", "hip hop", Color(0xFF7358FF)),
    Category("Lo-fi", "lofi para concentrarte", Color(0xFF509BF5)),
    Category("Baladas", "baladas románticas", Color(0xFFAF2896)),
    Category("Entrenar", "música para entrenar", Color(0xFF148A08))
)

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Green,
                    background = Background,
                    surface = Surface1,
                    onBackground = Color.White,
                    onSurface = Color.White
                )
            ) {
                LusanifyApp()
            }
        }
    }
}

@Composable
fun LusanifyApp(vm: MusicViewModel = viewModel()) {
    // Sin cuenta no se puede entrar a la app.
    if (vm.session == null) {
        AuthScreen(vm)
    } else {
        MainScaffold(vm)
    }
}

@Composable
private fun MainScaffold(vm: MusicViewModel) {
    var tab by remember { mutableIntStateOf(0) }
    var expanded by remember { mutableStateOf(false) }
    var dockHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var localBarPx by remember { mutableIntStateOf(0) }
    var nowPlaying by remember { mutableStateOf(false) }
    var videosMode by remember { mutableStateOf(false) }
    // Si un álbum o lista se abrió desde el inicio, al cerrarlo se vuelve al inicio.
    var returnTab by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(vm.openCollection) {
        if (vm.openCollection == null) returnTab?.let { tab = it; returnTab = null }
    }

    // Música propia: suena en segundo plano y se puede mandar a una bocina con Cast.
    val local = remember { LocalPlayback(context.applicationContext) }
    DisposableEffect(Unit) {
        local.connect()
        onDispose { local.release() }
    }
    val notificationPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                // Sin este permiso Android no muestra los controles en la pantalla de bloqueo ni la notificación.
                Toast.makeText(context, "Activa las notificaciones de Sonify para ver los controles en la pantalla de bloqueo", Toast.LENGTH_LONG).show()
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        }
    // Pide el permiso desde que se abre la app (Android 13+), no hasta la primera canción.
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    // Una canción de YouTube reemplaza a la música propia que estuviera sonando.
    LaunchedEffect(vm.current?.youtubeId) {
        if (vm.current != null) local.stop()
    }
    // Reproduce una cola en el servicio de segundo plano (permiso de notificación en Android 13+).
    val playMedia: (List<androidx.media3.common.MediaItem>, Int) -> Unit = { items, startIndex ->
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        vm.closePlayer()
        local.playQueue(items, startIndex)
        nowPlaying = true
    }
    val playTracks: (List<Track>, Int) -> Unit = { list, start ->
        scope.launch { vm.prepareQueue(list, start)?.let { (items, i) -> playMedia(items, i) } }
    }
    val playOnline: (List<OnlineTrack>, Int) -> Unit = { list, start ->
        scope.launch { vm.prepareOnline(list, start)?.let { (items, i) -> playMedia(items, i) } }
    }
    // Guarda lo que escuchas para armar "Escuchado recientemente" y las sugerencias.
    LaunchedEffect(local.mediaId) {
        val id = local.mediaId
        vm.loadAlbumFor(id, local.title, local.artist)
        if (id != null && id.startsWith("piped:") && local.title.isNotBlank()) {
            vm.recordPlayed(
                OnlineTrack(id, OnlineMusic.PIPED, local.title, local.artist, local.artwork, id.removePrefix("piped:"), (local.duration / 1000).toInt())
            )
        }
    }
    // Listas largas de Piped: al acercarse al final de la cola se agrega el siguiente tramo.
    LaunchedEffect(local.mediaId, local.lastMediaId) {
        if (local.active && (local.itemsAhead <= 3 || (local.shuffle && local.queueSize < 40))) {
            val more = vm.nextChunk(local.lastMediaId)
            if (more.isNotEmpty()) local.appendItems(more)
        }
    }
    // La posición avanza mientras haya música propia o en línea cargada.
    LaunchedEffect(local.active) {
        while (local.active) {
            local.refreshPosition()
            delay(500)
        }
        nowPlaying = false
    }

    // Si se cierra el reproductor, la pantalla completa también se cierra.
    LaunchedEffect(vm.current == null) {
        if (vm.current == null) expanded = false
    }

    var songToAdd by remember { mutableStateOf<Song?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    val onAdd: (Song) -> Unit = { songToAdd = it }

    LaunchedEffect(vm.current?.youtubeId) {
        vm.current?.let { vm.addRecent(it) }
    }
    LaunchedEffect(vm.notice) {
        vm.notice?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.clearNotice()
        }
    }

    val pickCategory: (String) -> Unit = { query ->
        vm.query = query
        vm.search()
        videosMode = true
        tab = 1
    }
    val pickGenre: (String) -> Unit = { genre ->
        vm.searchOnline(genre)
        videosMode = false
        tab = 1
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Background,
            bottomBar = {
                Column {
                    BottomNav(selected = tab, onSelect = { tab = it; returnTab = null })
                }
            }
        ) { padding ->
            val dockHeight = when {
                vm.current != null -> with(density) { dockHeightPx.toDp() }
                local.active -> with(density) { localBarPx.toDp() }
                else -> 0.dp
            }
            Box(
                modifier = Modifier
                    .padding(padding)
                    .padding(bottom = dockHeight)
                    .fillMaxSize()
                    .background(Background)
            ) {
                when (tab) {
                    0 -> DiscoverHome(
                        vm = vm,
                        onPlay = playOnline,
                        onGenre = pickGenre,
                        onCollection = { c -> returnTab = 0; tab = 1; videosMode = false; vm.showCollection(c) },
                        goLibrary = { tab = 2 },
                        onSettings = { showSettings = true },
                        onHelp = { showHelp = true }
                    )
                    1 -> SearchHub(
                        vm = vm,
                        local = local,
                        videosMode = videosMode,
                        onMode = { videosMode = it },
                        onPlay = playOnline,
                        onGenre = pickGenre
                    ) { SearchScreen(vm, pickCategory, onAdd) }
                    2 -> LibraryScreen(vm, onAdd, local, playTracks, playOnline)
                    else -> FeedScreen(vm, onAdd)
                }
            }
        }

        // El reproductor vive fuera del Scaffold para poder crecer a pantalla completa
        // sin reiniciar el video.
        vm.current?.let { song ->
            PlayerLayer(
                vm = vm,
                song = song,
                expanded = expanded,
                onExpand = { expanded = true },
                onCollapse = { expanded = false },
                onCollapsedHeight = { dockHeightPx = it },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        if (local.active && vm.current == null) {
            MiniPlayer(
                local = local,
                bottomPadding = NavHeight,
                onExpand = { nowPlaying = true },
                onClose = { local.stop() },
                onHeight = { localBarPx = it },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        if (nowPlaying && local.active && vm.current == null) {
            BackHandler(enabled = true) { nowPlaying = false }
            NowPlayingScreen(
                local = local,
                onCollapse = { nowPlaying = false },
                onClose = { local.stop() },
                album = vm.nowAlbum,
                albumLoading = vm.nowAlbumLoading,
                onAlbum = {
                    vm.nowAlbum?.let { m ->
                        nowPlaying = false
                        returnTab = tab
                        tab = 1
                        videosMode = false
                        vm.showCollection(m.album)
                    }
                },
                onArtist = {
                    nowPlaying = false
                    videosMode = false
                    tab = 1
                    vm.searchOnline(local.artist)
                },
                onShuffle = {
                    val turningOn = !local.shuffle
                    local.toggleShuffle()
                    if (turningOn) vm.reshuffleRest()
                },
                onVideo = {
                    nowPlaying = false
                    vm.playOfficialVideo(local.title, local.artist)
                },
                favorite = local.mediaId?.let { id ->
                    OnlineMusic.isOnlineId(id) && vm.isFavorite(Song(id, local.title, local.artist, local.artwork))
                } ?: false,
                onFavorite = local.mediaId?.takeIf { OnlineMusic.isOnlineId(it) }?.let { id ->
                    { vm.toggleFavorite(Song(id, local.title, local.artist, local.artwork)) }
                }
            )
        }

        if (showCreate) {
            NamePlaylistDialog(
                onConfirm = {
                    vm.createPlaylist(it)
                    showCreate = false
                },
                onDismiss = { showCreate = false }
            )
        }

        if (showHelp) {
            AlertDialog(
                onDismissRequest = { showHelp = false },
                title = { Text("Ayuda") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("• Busca canciones en la pestaña Buscar o toca un género.")
                        Text("• Toca el corazón para guardar una canción en «Tus me gusta».")
                        Text("• Toca el nombre de la canción que suena para abrir la pantalla completa.")
                        Text("• «En bucle» repite tus favoritas; «Mix aleatorio» mezcla tus canciones.")
                        Text("• Feed muestra las novedades y lo que está en tendencia.")
                        Text("• En Tu biblioteca > Mi música subes tus propias canciones: suenan con la pantalla apagada y, con el icono de Cast, en tu bocina Google Home.")
                    }
                },
                confirmButton = { TextButton(onClick = { showHelp = false }) { Text("Entendido", color = Green) } }
            )
        }

        if (showSettings) {
            AlertDialog(
                onDismissRequest = { showSettings = false },
                title = { Text("Ajustes") },
                text = {
                    Column {
                        Text("Cuenta", color = Color.Gray)
                        Text(vm.session?.email.orEmpty(), color = Color.White)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showSettings = false
                        vm.signOut()
                    }) { Text("Cerrar sesión", color = Color(0xFFFF6B6B)) }
                },
                dismissButton = { TextButton(onClick = { showSettings = false }) { Text("Cerrar") } }
            )
        }

        songToAdd?.let { song ->
            AddToPlaylistDialog(
                playlists = vm.playlists,
                onPick = {
                    vm.addToPlaylist(it, song)
                    songToAdd = null
                },
                onCreate = {
                    vm.createPlaylist(it, song)
                    songToAdd = null
                },
                onDismiss = { songToAdd = null }
            )
        }
    }
}

@Composable
private fun BottomNav(selected: Int, onSelect: (Int) -> Unit) {
    val colors = NavigationBarItemDefaults.colors(
        selectedIconColor = Color.White,
        selectedTextColor = Color.White,
        indicatorColor = Surface2,
        unselectedIconColor = Color.Gray,
        unselectedTextColor = Color.Gray
    )
    NavigationBar(
        containerColor = Color(0xFF0B0B0B),
        modifier = Modifier.clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
    ) {
        NavigationBarItem(
            selected = selected == 0,
            onClick = { onSelect(0) },
            icon = { Icon(Icons.Filled.Home, contentDescription = null) },
            label = { Text("Inicio") },
            colors = colors
        )
        NavigationBarItem(
            selected = selected == 1,
            onClick = { onSelect(1) },
            icon = { Icon(Icons.Filled.Search, contentDescription = null) },
            label = { Text("Buscar") },
            colors = colors
        )
        NavigationBarItem(
            selected = selected == 2,
            onClick = { onSelect(2) },
            icon = { Icon(Icons.Filled.LibraryMusic, contentDescription = null) },
            label = { Text("Biblioteca", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            colors = colors
        )
        NavigationBarItem(
            selected = selected == 3,
            onClick = { onSelect(3) },
            icon = { Icon(Icons.Filled.DynamicFeed, contentDescription = null) },
            label = { Text("Feed") },
            colors = colors
        )
    }
}

private fun greeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        hour < 12 -> "Buenos días"
        hour < 19 -> "Buenas tardes"
        else -> "Buenas noches"
    }
}

@Composable
private fun ScreenTitle(text: String) {
    Text(
        text,
        color = Color.White,
        fontSize = 26.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
}

private data class RecentCell(
    val label: String,
    val cover: Brush,
    val icon: ImageVector,
    val onClick: () -> Unit
)

@Composable
private fun HomeScreen(
    vm: MusicViewModel,
    onPick: (String) -> Unit,
    goLibrary: () -> Unit,
    onSettings: () -> Unit,
    onHelp: () -> Unit,
    onCreatePlaylist: () -> Unit
) {
    val genreRows = remember { categories.chunked(2) }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { HomeHeader(vm, goLibrary, onSettings, onHelp) }
        item { HomeChips(vm) }
        when (vm.homeMode) {
            HomeMode.MUSIC -> {
                item { SectionHeader("Reproducciones recientes") }
                item { RecentGrid(vm, goLibrary, onCreatePlaylist) }
                if (vm.recents.isNotEmpty()) {
                    item { SectionHeader("Escuchado recientemente") }
                    item { Carousel(vm, vm.recents) }
                }
                if (vm.trending.isNotEmpty()) {
                    item { SectionHeader("Lanzamientos destacados") }
                    item { Carousel(vm, vm.trending) }
                }
                item { SectionHeader("Explora por género") }
                items(genreRows.size) { row ->
                    val pair = genreRows[row]
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { category ->
                            CategoryCard(category, Modifier.weight(1f)) { onPick(category.query) }
                        }
                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
            HomeMode.PODCASTS -> item { FeedSection(vm, "Podcasts populares", vm.podcasts) }
            HomeMode.LIVE -> item { FeedSection(vm, "En directo ahora", vm.liveNow) }
        }
    }
}

@Composable
private fun HomeHeader(vm: MusicViewModel, goLibrary: () -> Unit, onSettings: () -> Unit, onHelp: () -> Unit) {
    val initial = vm.session?.email?.firstOrNull()?.uppercase() ?: "L"
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val subtitle = when {
        hour < 12 -> "¿Listo para comenzar el día?"
        hour < 19 -> "¿Qué quieres escuchar hoy?"
        else -> "Un poco de música para cerrar el día"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(Color(0xFF0B0B0B))
            .padding(start = 16.dp, end = 8.dp, top = 20.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(52.dp).clickable(onClick = goLibrary)) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Surface2)
                    .align(Alignment.CenterStart),
                contentAlignment = Alignment.Center
            ) {
                Text(initial, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
            // Punto verde: sesión iniciada.
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0B0B0B))
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(Green)
                    .align(Alignment.BottomEnd)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(greeting(), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color.Gray, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        CastButton()
        IconButton(onClick = onHelp) {
            Icon(Icons.Filled.HelpOutline, contentDescription = "Ayuda", tint = Color.White)
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Filled.Settings, contentDescription = "Ajustes", tint = Color.White)
        }
    }
}

@Composable
private fun HomeChips(vm: MusicViewModel) {
    val chips = listOf(
        HomeMode.MUSIC to "Música",
        HomeMode.PODCASTS to "Podcasts",
        HomeMode.LIVE to "En directo"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        chips.forEach { (mode, label) ->
            val selected = vm.homeMode == mode
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (selected) Green else Surface2)
                    .clickable { vm.selectHomeMode(mode) }
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                Text(
                    label,
                    color = if (selected) Color.Black else Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        color = Color.White,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 12.dp)
    )
}

@Composable
private fun RecentGrid(vm: MusicViewModel, goLibrary: () -> Unit, onCreatePlaylist: () -> Unit) {
    val cells = buildList {
        add(
            RecentCell(
                "Tus me gusta",
                Brush.linearGradient(listOf(Color(0xFF4B2BEF), Color(0xFF9AA8FF))),
                Icons.Filled.Favorite
            ) { goLibrary() }
        )
        add(
            RecentCell(
                "En bucle",
                Brush.linearGradient(listOf(Color(0xFFE040C0), Color(0xFF8E2DE2))),
                Icons.Filled.Repeat
            ) { vm.playFavoritesLoop() }
        )
        add(
            RecentCell(
                "Mix aleatorio",
                Brush.linearGradient(listOf(Color(0xFF00C9A7), Color(0xFF2E6FF2))),
                Icons.Filled.Shuffle
            ) { vm.playMix() }
        )
        vm.playlists.take(2).forEach { playlist ->
            add(
                RecentCell(
                    playlist.name,
                    Brush.linearGradient(listOf(Color(0xFF509BF5), Color(0xFF1E3264))),
                    Icons.Filled.LibraryMusic
                ) {
                    vm.showPlaylist(playlist)
                    goLibrary()
                }
            )
        }
        // Los espacios que sobran hasta completar 6 invitan a crear una playlist.
        while (size < 6) {
            add(
                RecentCell(
                    "Crear playlist",
                    Brush.linearGradient(listOf(Surface2, Surface2)),
                    Icons.Filled.Add
                ) { onCreatePlaylist() }
            )
        }
    }
    Column(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        cells.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { cell -> RecentCard(cell, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RecentCard(cell: RecentCell, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Surface2)
            .clickable(onClick = cell.onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(56.dp).background(cell.cover),
            contentAlignment = Alignment.Center
        ) {
            Icon(cell.icon, contentDescription = null, tint = Color.White)
        }
        Text(
            cell.label,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp)
        )
    }
}

@Composable
private fun Carousel(vm: MusicViewModel, songs: List<Song>) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        itemsIndexed(songs) { position, song ->
            Column(
                modifier = Modifier
                    .width(140.dp)
                    .clickable { vm.play(songs, position) }
            ) {
                AsyncImage(
                    model = song.thumbnail,
                    contentDescription = null,
                    modifier = Modifier.size(140.dp).clip(RoundedCornerShape(8.dp))
                )
                Text(
                    song.title,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    song.artist,
                    color = Color.Gray,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FeedSection(vm: MusicViewModel, title: String, songs: List<Song>) {
    SectionHeader(title)
    when {
        songs.isNotEmpty() -> Carousel(vm, songs)
        vm.feedLoading -> Box(
            modifier = Modifier.fillMaxWidth().padding(32.dp),
            contentAlignment = Alignment.Center
        ) { CircularProgressIndicator(color = Green) }
        else -> Text(
            "No hay resultados por ahora.",
            color = Color.Gray,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}

@Composable
private fun CategoryCard(category: Category, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(96.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(category.color)
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Text(category.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
}

@Composable
private fun FeedScreen(vm: MusicViewModel, onAdd: (Song) -> Unit) {
    LaunchedEffect(Unit) { vm.loadTrending() }
    val songs = remember(vm.trending, vm.recents) {
        (vm.trending + vm.recents).distinctBy { it.youtubeId }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        ScreenTitle("Feed")
        if (songs.isEmpty()) {
            Text(
                "Todavía no hay novedades. Revisa tu conexión y vuelve a abrir esta pestaña.",
                color = Color.Gray,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                itemsIndexed(songs, key = { _, song -> song.youtubeId }) { position, song ->
                    val isCurrent = vm.current?.youtubeId == song.youtubeId
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { vm.play(songs, position) }
                        ) {
                            AsyncImage(
                                model = song.thumbnail,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(12.dp)
                                    .size(48.dp)
                                    .background(Green, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = "Reproducir",
                                    tint = Color.Black,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    song.title,
                                    color = if (isCurrent) Green else Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(song.artist, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            FavoriteButton(vm, song)
                            IconButton(onClick = { onAdd(song) }) {
                                Icon(Icons.Filled.PlaylistAdd, contentDescription = "Agregar a playlist", tint = Color.Gray)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchScreen(vm: MusicViewModel, onPick: (String) -> Unit, onAdd: (Song) -> Unit) {
    val focus = LocalFocusManager.current
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = vm.query,
            onValueChange = { vm.query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text("Busca el video oficial de una canción") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (vm.query.isNotEmpty()) {
                    IconButton(onClick = { vm.clearSearch() }) {
                        Icon(Icons.Filled.Close, contentDescription = "Borrar")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(8.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                vm.search()
                focus.clearFocus()
            }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
                focusedTextColor = Color.Black,
                unfocusedTextColor = Color.Black,
                cursorColor = Color.Black,
                focusedBorderColor = Green,
                unfocusedBorderColor = Color.Transparent,
                focusedPlaceholderColor = Color.DarkGray,
                unfocusedPlaceholderColor = Color.DarkGray,
                focusedLeadingIconColor = Color.Black,
                unfocusedLeadingIconColor = Color.Black,
                focusedTrailingIconColor = Color.Black,
                unfocusedTrailingIconColor = Color.Black
            )
        )
        Spacer(modifier = Modifier.height(8.dp))
        when {
            vm.loading -> Box(
                modifier = Modifier.fillMaxWidth().padding(32.dp),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator(color = Green) }

            vm.error != null -> Text(
                vm.error.orEmpty(),
                color = Color.White,
                modifier = Modifier.padding(16.dp)
            )

            vm.results.isNotEmpty() -> SongList(vm, vm.results, onAdd)

            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Explorar todo") }
                items(categories) { category ->
                    CategoryCard(category) { onPick(category.query) }
                }
            }
        }
    }
}

@Composable
private fun LibraryScreen(
    vm: MusicViewModel,
    onAdd: (Song) -> Unit,
    local: LocalPlayback,
    playTracks: (List<Track>, Int) -> Unit,
    playOnline: (List<OnlineTrack>, Int) -> Unit
) {
    var showFavorites by remember { mutableStateOf(false) }
    var showMyMusic by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Playlist?>(null) }
    val openPlaylist = vm.openPlaylist

    when {
        openPlaylist != null -> PlaylistScreen(vm, openPlaylist, onAdd)
        showFavorites -> FavoritesScreen(vm, onAdd, playOnline) { showFavorites = false }
        showMyMusic -> MyMusicScreen(vm, local, playTracks) { showMyMusic = false }
        else -> Column(modifier = Modifier.fillMaxSize()) {
            ScreenTitle("Tu biblioteca")
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    vm.session?.email.orEmpty(),
                    color = Color.Gray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { vm.signOut() }) {
                    Text("Cerrar sesión", color = Green)
                }
            }
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item {
                    LibraryEntry(
                        icon = Icons.Filled.Favorite,
                        cover = Brush.linearGradient(listOf(Color(0xFF4B2BEF), Color(0xFF9AA8FF))),
                        title = "Canciones que te gustan",
                        subtitle = "${vm.favorites.size} canciones",
                        onClick = { showFavorites = true }
                    )
                }
                item {
                    LibraryEntry(
                        icon = Icons.Filled.MusicNote,
                        cover = Brush.linearGradient(listOf(Color(0xFF00B09B), Color(0xFF96C93D))),
                        title = "Mi música",
                        subtitle = "Tus canciones · pantalla apagada y Google Home",
                        onClick = { showMyMusic = true }
                    )
                }
                items(vm.playlists.size) { position ->
                    val playlist = vm.playlists[position]
                    LibraryEntry(
                        icon = Icons.Filled.LibraryMusic,
                        cover = Brush.linearGradient(listOf(Surface2, Color(0xFF3A3A3A))),
                        title = playlist.name,
                        subtitle = "Playlist",
                        onClick = { vm.showPlaylist(playlist) },
                        trailing = {
                            IconButton(onClick = { toDelete = playlist }) {
                                Icon(Icons.Filled.Close, contentDescription = "Borrar playlist", tint = Color.Gray)
                            }
                        }
                    )
                }
                item {
                    TextButton(
                        onClick = { showCreate = true },
                        modifier = Modifier.padding(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = Green)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Nueva playlist", color = Green)
                    }
                }
            }
        }
    }

    if (showCreate) {
        NamePlaylistDialog(
            onConfirm = {
                vm.createPlaylist(it)
                showCreate = false
            },
            onDismiss = { showCreate = false }
        )
    }
    toDelete?.let { playlist ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Borrar playlist") },
            text = { Text("¿Borrar «${playlist.name}»? Las canciones no se borran de YouTube.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deletePlaylist(playlist)
                    toDelete = null
                }) { Text("Borrar", color = Color(0xFFFF6B6B)) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
internal fun CastButton() {
    // Solo aparece cuando hay una bocina o Chromecast en tu red Wi-Fi.
    AndroidView(
        modifier = Modifier.size(48.dp),
        factory = { ctx ->
            MediaRouteButton(ctx).apply {
                try {
                    CastButtonFactory.setUpMediaRouteButton(ctx.applicationContext, this)
                } catch (e: Exception) {
                    visibility = View.GONE
                }
            }
        }
    )
}

@Composable
private fun MyMusicScreen(
    vm: MusicViewModel,
    local: LocalPlayback,
    playTracks: (List<Track>, Int) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(enabled = true) { onBack() }
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.loadTracks() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.uploadTracks(context.contentResolver, uris)
    }
    var toDelete by remember { mutableStateOf<Track?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Volver", tint = Color.White)
            }
            Text(
                "Mi música",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Text(
                "${vm.tracks.size} canciones · suenan con la pantalla apagada y las puedes mandar a tu bocina con Cast",
                color = Color.Gray,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { playTracks(vm.tracks, 0) },
                    enabled = vm.tracks.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.Black),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reproducir", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { picker.launch(arrayOf("audio/*")) },
                    enabled = !vm.uploading,
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = Green)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Subir música", color = Color.White)
                }
            }
            if (vm.uploading) {
                LinearProgressIndicator(
                    color = Green,
                    trackColor = Surface2,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                )
                Text(
                    "Subiendo… no cierres la app.",
                    color = Color.Gray,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 8.dp, top = 4.dp)
                )
            }
        }
        if (vm.tracks.isEmpty() && !vm.uploading) {
            Text(
                "Aún no tienes música. Toca «Subir música» y elige archivos de tu teléfono (MP3, M4A, WAV…, hasta 50 MB cada uno). Sube solo música que tengas derecho a escuchar.",
                color = Color.Gray,
                modifier = Modifier.padding(16.dp)
            )
        }
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            itemsIndexed(vm.tracks, key = { _, track -> track.id }) { position, track ->
                val isCurrent = local.mediaId == track.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { playTracks(vm.tracks, position) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(52.dp).clip(RoundedCornerShape(6.dp)).background(Surface2),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.MusicNote, contentDescription = null, tint = if (isCurrent) Green else Color.Gray)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            track.title,
                            color = if (isCurrent) Green else Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            track.artist.ifBlank { "Mi música" },
                            color = Color.Gray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { toDelete = track }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Borrar canción", tint = Color.Gray)
                    }
                }
            }
        }
    }

    toDelete?.let { track ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Borrar canción") },
            text = { Text("¿Borrar «${track.title}» de tu música? El archivo se elimina de tu cuenta.") },
            confirmButton = {
                TextButton(onClick = {
                    if (local.mediaId == track.id) local.stop()
                    vm.deleteTrack(track)
                    toDelete = null
                }) { Text("Borrar", color = Color(0xFFFF6B6B)) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun LibraryEntry(
    icon: ImageVector,
    cover: Brush,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(6.dp)).background(cover),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = Color.White)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(subtitle, color = Color.Gray)
        }
        trailing?.invoke()
    }
}

@Composable
private fun DetailHeader(title: String, subtitle: String, onBack: () -> Unit, onPlay: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        IconButton(onClick = onBack) {
            Icon(Icons.Filled.ArrowBack, contentDescription = "Volver", tint = Color.White)
        }
        Text(
            title,
            color = Color.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Text(subtitle, color = Color.Gray, modifier = Modifier.padding(horizontal = 8.dp))
        Button(
            onClick = onPlay,
            colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.Black),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.width(4.dp))
            Text("Reproducir", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun FavoritesScreen(
    vm: MusicViewModel,
    onAdd: (Song) -> Unit,
    playOnline: (List<OnlineTrack>, Int) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(enabled = true) { onBack() }
    // Las canciones en línea (Audius/Jamendo/YouTube sin anuncios) suenan en el reproductor propio;
    // las de YouTube clásicas, en el reproductor de video. Cada tipo se reproduce como su propia cola.
    val playFavorite: (List<Song>, Int) -> Unit = { list, position ->
        val chosen = list.getOrNull(position)
        if (chosen != null) {
            if (OnlineMusic.isOnlineId(chosen.youtubeId)) {
                val online = list.filter { OnlineMusic.isOnlineId(it.youtubeId) }
                val tracks = online.mapNotNull { OnlineMusic.trackFor(it) }
                playOnline(tracks, tracks.indexOfFirst { it.id == chosen.youtubeId }.coerceAtLeast(0))
            } else {
                val yt = list.filterNot { OnlineMusic.isOnlineId(it.youtubeId) }
                vm.play(yt, yt.indexOfFirst { it.youtubeId == chosen.youtubeId }.coerceAtLeast(0))
            }
        }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        DetailHeader(
            title = "Canciones que te gustan",
            subtitle = "${vm.favorites.size} canciones",
            onBack = onBack,
            onPlay = { if (vm.favorites.isNotEmpty()) playFavorite(vm.favorites, 0) }
        )
        if (vm.favorites.isEmpty()) {
            Text(
                "Aún no tienes canciones guardadas. Toca el corazón en cualquier canción.",
                color = Color.Gray,
                modifier = Modifier.padding(16.dp)
            )
        } else {
            SongList(vm, vm.favorites, onAdd, onPlay = playFavorite)
        }
    }
}

@Composable
private fun PlaylistScreen(vm: MusicViewModel, playlist: Playlist, onAdd: (Song) -> Unit) {
    BackHandler(enabled = true) { vm.closeOpenPlaylist() }
    val songs = vm.openPlaylistSongs
    Column(modifier = Modifier.fillMaxSize()) {
        DetailHeader(
            title = playlist.name,
            subtitle = "${songs.size} canciones",
            onBack = { vm.closeOpenPlaylist() },
            onPlay = { if (songs.isNotEmpty()) vm.play(songs, 0) }
        )
        if (songs.isEmpty()) {
            Text(
                "Esta playlist está vacía. Usa el botón de agregar a playlist en cualquier canción.",
                color = Color.Gray,
                modifier = Modifier.padding(16.dp)
            )
        } else {
            SongList(vm, songs, onAdd, onRemove = { vm.removeFromPlaylist(playlist, it) })
        }
    }
}

@Composable
private fun NamePlaylistDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva playlist") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(80) },
                label = { Text("Nombre") },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) {
                Text("Crear", color = Green)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun AddToPlaylistDialog(
    playlists: List<Playlist>,
    onPick: (Playlist) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        NamePlaylistDialog(onConfirm = onCreate, onDismiss = { creating = false })
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Agregar a playlist") },
        text = {
            Column(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                TextButton(onClick = { creating = true }) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = Green)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Nueva playlist", color = Green)
                }
                if (playlists.isEmpty()) {
                    Text("Aún no tienes playlists.", color = Color.Gray, modifier = Modifier.padding(8.dp))
                }
                playlists.forEach { playlist ->
                    Text(
                        playlist.name,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(playlist) }
                            .padding(horizontal = 8.dp, vertical = 14.dp)
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun SongList(
    vm: MusicViewModel,
    songs: List<Song>,
    onAdd: (Song) -> Unit,
    onRemove: ((Song) -> Unit)? = null,
    onPlay: ((List<Song>, Int) -> Unit)? = null
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        itemsIndexed(songs, key = { _, song -> song.youtubeId }) { position, song ->
            val isCurrent = vm.current?.youtubeId == song.youtubeId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { if (onPlay != null) onPlay(songs, position) else vm.play(songs, position) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = song.thumbnail,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(6.dp))
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        song.title,
                        color = if (isCurrent) Green else Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(song.artist, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FavoriteButton(vm, song)
                if (onRemove != null) {
                    IconButton(onClick = { onRemove(song) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Quitar de la playlist", tint = Color.Gray)
                    }
                } else {
                    IconButton(onClick = { onAdd(song) }) {
                        Icon(Icons.Filled.PlaylistAdd, contentDescription = "Agregar a playlist", tint = Color.Gray)
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteButton(vm: MusicViewModel, song: Song) {
    val favorite = vm.isFavorite(song)
    IconButton(onClick = { vm.toggleFavorite(song) }) {
        Icon(
            imageVector = if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = if (favorite) "Quitar de favoritos" else "Agregar a favoritos",
            tint = if (favorite) Green else Color.Gray
        )
    }
}

private val NavHeight = 80.dp

private fun formatTime(seconds: Float): String {
    val total = seconds.toInt()
    return "%d:%02d".format(total / 60, total % 60)
}

@Composable
private fun PlayerLayer(
    vm: MusicViewModel,
    song: Song,
    expanded: Boolean,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onCollapsedHeight: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var player by remember { mutableStateOf<YouTubePlayer?>(null) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableFloatStateOf(0f) }
    var duration by remember { mutableFloatStateOf(0f) }
    var seeking by remember { mutableStateOf(false) }
    var playerError by remember { mutableStateOf<String?>(null) }
    val onEnded by rememberUpdatedState({ vm.onTrackEnded() })

    // Un solo reproductor para toda la sesión: al cambiar de canción solo se carga otro video.
    LaunchedEffect(song.youtubeId, player) {
        playerError = null
        position = 0f
        duration = 0f
        player?.loadVideo(song.youtubeId, 0f)
    }
    LaunchedEffect(vm.replayTick) {
        if (vm.replayTick > 0) {
            player?.seekTo(0f)
            player?.play()
        }
    }
    BackHandler(enabled = expanded) { onCollapse() }

    val togglePlay: () -> Unit = { player?.let { if (playing) it.pause() else it.play() } }
    val close: () -> Unit = {
        player?.pause()
        vm.closePlayer()
    }

    val rootModifier = if (expanded) {
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF2E5B3E), Background)))
            .padding(horizontal = 8.dp)
    } else {
        modifier
            .fillMaxWidth()
            .padding(bottom = NavHeight)
            .onSizeChanged { onCollapsedHeight(it.height) }
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF28463A))
            .padding(8.dp)
    }
    val videoModifier = if (expanded) {
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(220.dp).clip(RoundedCornerShape(12.dp))
    } else {
        Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp))
    }

    Column(modifier = rootModifier) {
        if (expanded) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCollapse) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Minimizar",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Text(
                    "Reproduciendo",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = close) {
                    Icon(Icons.Filled.Close, contentDescription = "Cerrar reproductor", tint = Color.White)
                }
            }
        }

        AndroidView(
            factory = { ctx ->
                YouTubePlayerView(ctx).apply {
                    // YouTube exige un origen para incrustar; usamos el paquete de la app.
                    enableAutomaticInitialization = false
                    lifecycleOwner.lifecycle.addObserver(this)
                    val options = IFramePlayerOptions.Builder()
                        .controls(0)
                        .origin("https://com.lusanify.music")
                        .build()
                    initialize(object : AbstractYouTubePlayerListener() {
                        override fun onReady(youTubePlayer: YouTubePlayer) {
                            player = youTubePlayer
                        }

                        override fun onError(
                            youTubePlayer: YouTubePlayer,
                            error: PlayerConstants.PlayerError
                        ) {
                            playerError = error.name
                        }

                        override fun onStateChange(
                            youTubePlayer: YouTubePlayer,
                            state: PlayerConstants.PlayerState
                        ) {
                            playing = state == PlayerConstants.PlayerState.PLAYING
                            if (state == PlayerConstants.PlayerState.ENDED) onEnded()
                        }

                        override fun onCurrentSecond(youTubePlayer: YouTubePlayer, second: Float) {
                            if (!seeking) position = second
                        }

                        override fun onVideoDuration(youTubePlayer: YouTubePlayer, duration2: Float) {
                            duration = duration2
                        }
                    }, true, options)
                }
            },
            onRelease = {
                lifecycleOwner.lifecycle.removeObserver(it)
                it.release()
            },
            modifier = videoModifier
        )

        playerError?.let {
            Text(
                "No se pudo reproducir ($it). Prueba otra canción.",
                color = Color.White,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (expanded) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp, start = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        song.title,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(song.artist, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FavoriteButton(vm, song)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatTime(position), color = Color.LightGray, fontSize = 12.sp)
                Slider(
                    value = position.coerceIn(0f, maxOf(duration, 1f)),
                    onValueChange = {
                        seeking = true
                        position = it
                    },
                    onValueChangeFinished = {
                        player?.seekTo(position)
                        seeking = false
                    },
                    valueRange = 0f..maxOf(duration, 1f),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Surface2
                    ),
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                Text(formatTime(duration), color = Color.LightGray, fontSize = 12.sp)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { vm.toggleShuffle() }) {
                    Icon(
                        Icons.Filled.Shuffle,
                        contentDescription = "Aleatorio",
                        tint = if (vm.shuffle) Green else Color.White
                    )
                }
                IconButton(onClick = { vm.previous() }, enabled = vm.hasPrevious) {
                    Icon(
                        Icons.Filled.SkipPrevious,
                        contentDescription = "Anterior",
                        tint = if (vm.hasPrevious) Color.White else Color.DarkGray,
                        modifier = Modifier.size(34.dp)
                    )
                }
                IconButton(
                    onClick = togglePlay,
                    modifier = Modifier.size(64.dp).background(Color.White, CircleShape)
                ) {
                    Icon(
                        imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playing) "Pausar" else "Reproducir",
                        tint = Color.Black,
                        modifier = Modifier.size(38.dp)
                    )
                }
                IconButton(onClick = { vm.next() }, enabled = vm.canNext) {
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = "Siguiente",
                        tint = if (vm.canNext) Color.White else Color.DarkGray,
                        modifier = Modifier.size(34.dp)
                    )
                }
                IconButton(onClick = { vm.cycleRepeat() }) {
                    Icon(
                        imageVector = if (vm.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        contentDescription = "Repetir",
                        tint = if (vm.repeatMode == RepeatMode.OFF) Color.White else Green
                    )
                }
            }

            Text(
                "A continuación",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 4.dp)
            )
            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(vm.queue) { queuePosition, queued ->
                    val isCurrent = queuePosition == vm.index
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.jumpTo(queuePosition) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = queued.thumbnail,
                            contentDescription = null,
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(4.dp))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                queued.title,
                                color = if (isCurrent) Green else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(queued.artist, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        } else {
            LinearProgressIndicator(
                progress = if (duration > 0f) (position / duration).coerceIn(0f, 1f) else 0f,
                color = Green,
                trackColor = Surface2,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(2.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onExpand).padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        song.title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(song.artist, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FavoriteButton(vm, song)
                IconButton(onClick = togglePlay) {
                    Icon(
                        imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playing) "Pausar" else "Reproducir",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                IconButton(onClick = { vm.next() }, enabled = vm.canNext) {
                    Icon(
                        Icons.Filled.SkipNext,
                        contentDescription = "Siguiente",
                        tint = if (vm.canNext) Color.White else Color.DarkGray
                    )
                }
                IconButton(onClick = close) {
                    Icon(Icons.Filled.Close, contentDescription = "Cerrar reproductor", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun AuthScreen(vm: MusicViewModel) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var register by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val submit = {
        focus.clearFocus()
        vm.authenticate(email, password, register)
    }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedBorderColor = Green,
        unfocusedBorderColor = Color.Gray,
        cursorColor = Green,
        focusedLabelColor = Green,
        unfocusedLabelColor = Color.Gray
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1B3A28), Background)))
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(R.drawable.sonify_logo),
            contentDescription = "Sonify",
            modifier = Modifier.size(96.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text("SONIFY", color = Green, fontSize = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = 6.sp)
        Text("Tu música, tu cuenta", color = Color.Gray)
        Spacer(modifier = Modifier.height(32.dp))

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Correo") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Contraseña") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
        )

        vm.authError?.let {
            Text(it, color = Color(0xFFFF6B6B), modifier = Modifier.padding(top = 12.dp))
        }
        vm.authInfo?.let {
            Text(it, color = Color.White, modifier = Modifier.padding(top = 12.dp))
        }

        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = { submit() },
            enabled = !vm.authLoading,
            colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = Color.Black),
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            if (vm.authLoading) {
                CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            } else {
                Text(if (register) "Crear cuenta" else "Entrar", fontWeight = FontWeight.Bold)
            }
        }
        TextButton(onClick = { register = !register }) {
            Text(
                if (register) "¿Ya tienes cuenta? Inicia sesión" else "¿No tienes cuenta? Regístrate",
                color = Color.White
            )
        }
    }
}
