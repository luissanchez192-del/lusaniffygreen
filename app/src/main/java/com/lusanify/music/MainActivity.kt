package com.lusanify.music

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.google.android.gms.ads.MobileAds
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import java.util.Calendar

private val Green = Color(0xFF1DB954)
private val Background = Color(0xFF121212)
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MobileAds.initialize(this)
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
    val context = LocalContext.current

    LaunchedEffect(Unit) { InterstitialManager.load(context) }
    LaunchedEffect(vm.current?.youtubeId) {
        if (vm.current != null) {
            (context as? Activity)?.let { InterstitialManager.onSongStarted(it) }
        }
    }

    val pickCategory: (String) -> Unit = { query ->
        vm.query = query
        vm.search()
        tab = 1
    }

    Scaffold(
        containerColor = Background,
        bottomBar = {
            Column {
                // El banner solo aparece cuando no hay reproductor abierto, para no quitar espacio.
                if (vm.current == null) BannerAd()
                vm.current?.let { PlayerDock(vm, it) }
                BottomNav(selected = tab, onSelect = { tab = it })
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize().background(Background)) {
            when (tab) {
                0 -> HomeScreen(vm, pickCategory)
                1 -> SearchScreen(vm, pickCategory)
                else -> LibraryScreen(vm)
            }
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
    NavigationBar(containerColor = Color.Black) {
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
            label = { Text("Tu biblioteca") },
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

@Composable
private fun HomeScreen(vm: MusicViewModel, onPick: (String) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(greeting(), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        }
        if (vm.favorites.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Tus favoritos") }
            item(span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(vm.favorites, key = { _, song -> song.youtubeId }) { position, song ->
                        Column(
                            modifier = Modifier
                                .width(130.dp)
                                .clickable { vm.play(vm.favorites, position) }
                        ) {
                            AsyncImage(
                                model = song.thumbnail,
                                contentDescription = null,
                                modifier = Modifier.size(130.dp).clip(RoundedCornerShape(8.dp))
                            )
                            Text(
                                song.title,
                                color = Color.White,
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Explora por género") }
        items(categories) { category ->
            CategoryCard(category) { onPick(category.query) }
        }
    }
}

@Composable
private fun CategoryCard(category: Category, onClick: () -> Unit) {
    Box(
        modifier = Modifier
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
private fun SearchScreen(vm: MusicViewModel, onPick: (String) -> Unit) {
    val focus = LocalFocusManager.current
    Column(modifier = Modifier.fillMaxSize()) {
        ScreenTitle("Buscar")
        OutlinedTextField(
            value = vm.query,
            onValueChange = { vm.query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            placeholder = { Text("¿Qué quieres escuchar?") },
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

            vm.results.isNotEmpty() -> SongList(vm, vm.results)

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
private fun LibraryScreen(vm: MusicViewModel) {
    Column(modifier = Modifier.fillMaxSize()) {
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
        if (vm.favorites.isEmpty()) {
            Text(
                "Aún no tienes canciones guardadas. Toca el corazón en cualquier canción.",
                color = Color.Gray,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        } else {
            SongList(vm, vm.favorites)
        }
    }
}

@Composable
private fun SongList(vm: MusicViewModel, songs: List<Song>) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        itemsIndexed(songs, key = { _, song -> song.youtubeId }) { position, song ->
            val isCurrent = vm.current?.youtubeId == song.youtubeId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.play(songs, position) }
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

private fun formatTime(seconds: Float): String {
    val total = seconds.toInt()
    return "%d:%02d".format(total / 60, total % 60)
}

@Composable
private fun PlayerDock(vm: MusicViewModel, song: Song) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var player by remember { mutableStateOf<YouTubePlayer?>(null) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableFloatStateOf(0f) }
    var duration by remember { mutableFloatStateOf(0f) }
    var seeking by remember { mutableStateOf(false) }
    var playerError by remember { mutableStateOf<String?>(null) }
    val onEnded by rememberUpdatedState({ vm.next() })

    // Un solo reproductor para toda la sesión: al cambiar de canción solo se carga otro video.
    LaunchedEffect(song.youtubeId, player) {
        playerError = null
        position = 0f
        duration = 0f
        player?.loadVideo(song.youtubeId, 0f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Surface1)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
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
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(12.dp))
        )

        playerError?.let {
            Text(
                "No se pudo reproducir ($it). Prueba otra canción.",
                color = Color.White,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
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
            IconButton(onClick = {
                player?.pause()
                vm.closePlayer()
            }) {
                Icon(Icons.Filled.Close, contentDescription = "Cerrar reproductor", tint = Color.White)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(formatTime(position), color = Color.Gray, fontSize = 12.sp)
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
            Text(formatTime(duration), color = Color.Gray, fontSize = 12.sp)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.previous() }, enabled = vm.hasPrevious) {
                Icon(
                    Icons.Filled.SkipPrevious,
                    contentDescription = "Anterior",
                    tint = if (vm.hasPrevious) Color.White else Color.DarkGray,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            IconButton(
                onClick = { player?.let { if (playing) it.pause() else it.play() } },
                modifier = Modifier.size(56.dp).background(Color.White, CircleShape)
            ) {
                Icon(
                    imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (playing) "Pausar" else "Reproducir",
                    tint = Color.Black,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            IconButton(onClick = { vm.next() }, enabled = vm.hasNext) {
                Icon(
                    Icons.Filled.SkipNext,
                    contentDescription = "Siguiente",
                    tint = if (vm.hasNext) Color.White else Color.DarkGray,
                    modifier = Modifier.size(32.dp)
                )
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
        Text("Lusanify", color = Green, fontSize = 42.sp, fontWeight = FontWeight.Bold)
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
