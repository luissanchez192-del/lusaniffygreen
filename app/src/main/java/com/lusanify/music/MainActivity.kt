package com.lusanify.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView

private val Green = Color(0xFF1DB954)
private val Background = Color(0xFF121212)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                LusanifyApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LusanifyApp(vm: MusicViewModel = viewModel()) {
    var tab by remember { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Lusanify Green", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Green)
            )
        },
        bottomBar = {
            vm.current?.let { song ->
                PlayerBar(vm = vm, song = song)
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().background(Background)) {
            TabRow(selectedTabIndex = tab, containerColor = Background, contentColor = Green) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Buscar") })
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text("Favoritos (${vm.favorites.size})") }
                )
            }
            if (tab == 0) SearchTab(vm) else FavoritesTab(vm)
        }
    }
}

@Composable
private fun SearchTab(vm: MusicViewModel) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = vm.query,
        onValueChange = { vm.query = it },
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        placeholder = { Text("Buscar canciones, artistas...") },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(24.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            vm.search()
            focus.clearFocus()
        }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White
        )
    )
    when {
        vm.loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Green)
        }
        vm.error != null -> Text(
            vm.error.orEmpty(),
            color = Color.White,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        vm.results.isEmpty() -> Text(
            "Escribe lo que quieras escuchar y presiona buscar.",
            color = Color.Gray,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        else -> SongList(vm, vm.results)
    }
}

@Composable
private fun FavoritesTab(vm: MusicViewModel) {
    if (vm.favorites.isEmpty()) {
        Text(
            "Aún no tienes favoritos. Toca el corazón en cualquier canción.",
            color = Color.Gray,
            modifier = Modifier.padding(16.dp)
        )
    } else {
        SongList(vm, vm.favorites)
    }
}

@Composable
private fun SongList(vm: MusicViewModel, songs: List<Song>) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        itemsIndexed(songs, key = { _, song -> song.youtubeId }) { position, song ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.play(songs, position) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = song.thumbnail,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        song.title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(song.artist, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FavoriteButton(vm, song)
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

@Composable
private fun PlayerBar(vm: MusicViewModel, song: Song) {
    Column(modifier = Modifier.fillMaxWidth().background(Color.Black).padding(8.dp)) {
        YouTubePlayerComposable(youtubeId = song.youtubeId, onEnded = { vm.next() })
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.previous() }, enabled = vm.hasPrevious) {
                Icon(Icons.Filled.SkipPrevious, contentDescription = "Anterior", tint = Color.White)
            }
            Text(
                song.title,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            FavoriteButton(vm, song)
            IconButton(onClick = { vm.next() }, enabled = vm.hasNext) {
                Icon(Icons.Filled.SkipNext, contentDescription = "Siguiente", tint = Color.White)
            }
        }
    }
}

@Composable
fun YouTubePlayerComposable(youtubeId: String, onEnded: () -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    key(youtubeId) {
        var playerError by remember { mutableStateOf<String?>(null) }
        Column {
            AndroidView(
                factory = { ctx ->
                    YouTubePlayerView(ctx).apply {
                        // YouTube exige un origen para incrustar; usamos el paquete de la app.
                        enableAutomaticInitialization = false
                        lifecycleOwner.lifecycle.addObserver(this)
                        val options = IFramePlayerOptions.Builder()
                            .controls(1)
                            .origin("https://com.lusanify.music")
                            .build()
                        initialize(object : AbstractYouTubePlayerListener() {
                            override fun onReady(youTubePlayer: YouTubePlayer) {
                                youTubePlayer.loadVideo(youtubeId, 0f)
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
                                if (state == PlayerConstants.PlayerState.ENDED) onEnded()
                            }
                        }, true, options)
                    }
                },
                onRelease = {
                    lifecycleOwner.lifecycle.removeObserver(it)
                    it.release()
                },
                modifier = Modifier.fillMaxWidth().height(200.dp)
            )
            playerError?.let {
                Text(
                    "No se pudo reproducir ($it). Prueba otra canción.",
                    color = Color.White,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}
