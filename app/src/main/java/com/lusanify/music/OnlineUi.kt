package com.lusanify.music

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.util.Calendar

// ---------- Paleta nueva: fondo casi negro azulado y acentos neón ----------
internal val Ink = Color(0xFF0A0A12)
internal val PanelColor = Color(0xFF15151F)
internal val PanelHigh = Color(0xFF1F1F2C)
internal val Neon = Color(0xFF22E06B)
internal val Cyan = Color(0xFF00D4FF)
internal val Violet = Color(0xFF8B5CF6)
internal val Pink = Color(0xFFFF4D8D)
private val BrandBrush = Brush.linearGradient(listOf(Neon, Cyan))

private data class Genre(val label: String, val query: String, val a: Color, val b: Color)

private val genres = listOf(
    Genre("Electrónica", "electronic", Violet, Cyan),
    Genre("Hip hop", "hip hop", Pink, Color(0xFFFF9A3D)),
    Genre("Lo-fi", "lofi", Color(0xFF3B82F6), Cyan),
    Genre("Rock", "rock", Color(0xFFEF4444), Color(0xFF7F1D1D)),
    Genre("Pop", "pop", Pink, Violet),
    Genre("Latino", "latin", Color(0xFFF59E0B), Pink),
    Genre("Jazz", "jazz", Color(0xFF0EA5E9), Color(0xFF1E3A8A)),
    Genre("Ambient", "ambient", Neon, Color(0xFF0E7490))
)

private fun clock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}

private fun hello(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        hour < 12 -> "Buenos días"
        hour < 19 -> "Buenas tardes"
        else -> "Buenas noches"
    }
}

// Carátula con degradado de respaldo mientras carga o si el tema no trae imagen.
@Composable
internal fun Art(url: String, modifier: Modifier, shape: Shape = RoundedCornerShape(12.dp)) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(Violet, Neon.copy(alpha = 0.7f)))),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Filled.MusicNote, contentDescription = null, tint = Color.White.copy(alpha = 0.7f))
        if (url.isNotBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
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
        letterSpacing = (-0.3).sp,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 12.dp)
    )
}

@Composable
private fun ProviderBadge(name: String) {
    val color = if (name == OnlineMusic.JAMENDO) Pink else Cyan
    Text(
        name,
        color = color,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .border(BorderStroke(1.dp, color.copy(alpha = 0.7f)), RoundedCornerShape(50))
            .padding(horizontal = 6.dp, vertical = 1.dp)
    )
}
// =====================  Inicio estilo Meulify  =====================

@Composable
fun MeulifyQuickCard(
    title: String,
    subtitle: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Default.MusicNote,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clickable { onClick() }
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.22f))
            .border(BorderStroke(1.dp, color.copy(alpha = 0.5f)), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(color),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.Black)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
            Text(subtitle, color = Color.Gray, fontSize = 12.sp, maxLines = 1)
        }
    }
}

@Composable
internal fun DiscoverHome(
    vm: MusicViewModel,
    onPlay: (List<OnlineTrack>, Int) -> Unit,
    onGenre: (String) -> Unit,
    onCollection: (OnlineCollection) -> Unit,
    goLibrary: () -> Unit,
    onSettings: () -> Unit,
    onHelp: () -> Unit
) {
    LaunchedEffect(Unit) {
        vm.loadHot()
        vm.loadSuggestions()
        vm.loadShelves()
    }
    val initial = vm.session?.email?.firstOrNull()?.uppercase() ?: "L"

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        // --- HEADER TIPO MEULIFY ---
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Violet.copy(alpha = 0.40f), Ink)))
                    .padding(start = 20.dp, end = 8.dp, top = 20.dp, bottom = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(40.dp).clip(CircleShape).background(BrandBrush),
                        contentAlignment = Alignment.Center
                    ) { Text(initial, color = Color.Black, fontWeight = FontWeight.Black) }
                    Spacer(modifier = Modifier.weight(1f))
                    CastButton()
                    IconButton(onClick = onHelp) {
                        Icon(Icons.Filled.HelpOutline, contentDescription = "Ayuda", tint = Color.White)
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Ajustes", tint = Color.White)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(hello(), color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp)
                Text(
                    "La música perfecta para tu mañana",
                    color = Color.White,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Black
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModeChip("Música", true) {}
                    ModeChip("Podcasts", false) { onGenre("podcast") }
                    ModeChip("En directo", false) { onGenre("live") }
                }
            }
        }

        // --- REPRODUCCIONES RECIENTES TIPO MEULIFY 2x2 ---
        item { SectionHeader("Reproducciones recientes") }
        item {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MeulifyQuickCard(
                        "Tus me gusta", "Tu biblioteca",
                        Pink, Modifier.weight(1f)
                    ) { goLibrary() }
                    MeulifyQuickCard(
                        "En bucle", "Mezcla sin parar",
                        Neon, Modifier.weight(1f)
                    ) { if (vm.hot.isNotEmpty()) onPlay(vm.hot.shuffled(), 0) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MeulifyQuickCard(
                        "MAI DJ", "Mix aleatorio",
                        Cyan, Modifier.weight(1f)
                    ) { if (vm.hot.isNotEmpty()) onPlay(vm.hot.shuffled(), 0) }
                    MeulifyQuickCard(
                        "Mezcla del día", "¿Qué suena hoy?",
                        Violet, Modifier.weight(1f)
                    ) { if (vm.hot.isNotEmpty()) onPlay(vm.hot.shuffled(), 0) }
                }
            }
        }

        // --- HISTORIAL Y SUGERENCIAS (como YouTube) ---
        if (vm.history.isNotEmpty()) {
            item { SectionHeader("Escuchado recientemente") }
            item { TrackShelf(vm.history) { pos -> onPlay(vm.history, pos) } }
        }
        if (vm.suggestions.isNotEmpty()) {
            item { SectionHeader("Sugerencias para ti") }
            vm.suggestionsFrom?.let { from ->
                item {
                    Text(
                        "Porque escuchaste $from",
                        color = Color.Gray,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp)
                    )
                }
            }
            item { TrackShelf(vm.suggestions) { pos -> onPlay(vm.suggestions, pos) } }
        }

        // --- TENDENCIAS = LANZAMIENTOS DESTACADOS DE MEULIFY ---
        item { SectionHeader("Lanzamientos destacados") }
        item {
            when {
                vm.hotLoading && vm.hot.isEmpty() -> Box(
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator(color = Neon) }

                vm.hot.isEmpty() -> Text(
                    vm.hotError ?: "No hay música por ahora.",
                    color = Color.LightGray,
                    modifier = Modifier.padding(horizontal = 20.dp).clickable { vm.loadHot(force = true) }
                )

                else -> LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(vm.hot, key = { _, t -> t.id }) { position, track ->
                        Column(
                            modifier = Modifier.width(150.dp).clickable { onPlay(vm.hot, position) }
                        ) {
                            Art(track.artwork, Modifier.size(150.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(track.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, color = Color.Gray, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        // --- TOP 10 DE LA SEMANA (lo más tocado) ---
        if (vm.hot.size >= 3) {
            item(key = "top_title") { SectionHeader("Top 10 de la semana") }
            itemsIndexed(vm.hot.take(10), key = { _, t -> "top_${t.id}" }) { position, track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlay(vm.hot.take(10), position) }
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${position + 1}",
                        color = if (position < 3) Neon else Color.Gray,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.width(36.dp)
                    )
                    Art(track.artwork, Modifier.size(52.dp), RoundedCornerShape(8.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(track.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, color = Color.Gray, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val song = OnlineMusic.songFor(track)
                    val liked = vm.isFavorite(song)
                    IconButton(onClick = { vm.toggleFavorite(song) }) {
                        Icon(
                            imageVector = if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (liked) "Quitar de favoritos" else "Agregar a favoritos",
                            tint = if (liked) Neon else Color.Gray
                        )
                    }
                }
            }
            item(key = "top_play") {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Neon)
                        .clickable { onPlay(vm.hot.take(10), 0) }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.Black)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reproducir el Top 10", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }

        // --- LISTAS DE REPRODUCCIÓN DE TODO TIPO ---
        vm.shelves.forEach { shelf ->
            val lists = vm.shelfData[shelf.title]
            if (!lists.isNullOrEmpty()) {
                item(key = "shelf_title_${shelf.title}") { SectionHeader(shelf.title) }
                item(key = "shelf_row_${shelf.title}") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(lists, key = { it.id }) { c -> CollectionCard(c) { onCollection(c) } }
                    }
                }
            }
        }

        item { SectionHeader("Explora por género") }
        items(genres.chunked(2).size) { row ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                genres.chunked(2)[row].forEach { genre ->
                    GenreTile(genre, Modifier.weight(1f)) { onGenre(genre.query) }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp)
                    .clip(RoundedCornerShape(16.dp)).background(PanelColor).clickable { goLibrary() }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.LibraryMusic, contentDescription = null, tint = Neon)
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text("Tu biblioteca", color = Color.White, fontWeight = FontWeight.Bold)
                    Text("Me gusta, playlists y Mi música", color = Color.Gray, fontSize = 13.sp)
                }
            }
        }
    }
}

// Fila horizontal de canciones (historial, sugerencias).
@Composable
private fun TrackShelf(tracks: List<OnlineTrack>, onPlay: (Int) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        itemsIndexed(tracks, key = { _, t -> t.id }) { position, track ->
            Column(modifier = Modifier.width(150.dp).clickable { onPlay(position) }) {
                Art(track.artwork, Modifier.size(150.dp))
                Spacer(modifier = Modifier.height(8.dp))
                Text(track.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, color = Color.Gray, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun GenreTile(genre: Genre, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(76.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(genre.a, genre.b)))
            .clickable(onClick = onClick)
            .padding(14.dp),
        contentAlignment = Alignment.BottomStart
    ) {
        // Nota musical grande y translúcida al fondo: da profundidad sin recargar el texto.
        Icon(
            Icons.Filled.MusicNote,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.22f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(52.dp)
                .offset(x = 10.dp, y = (-6).dp)
                .rotate(-14f)
        )
        Text(genre.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    }
}

// =====================  Buscar  =====================

@Composable
private fun ModeChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Brush.linearGradient(listOf(Neon, Cyan)) else Brush.linearGradient(listOf(PanelHigh, PanelHigh)))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) Color.Black else Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            maxLines = 1
        )
    }
}

@Composable
internal fun SearchHub(
    vm: MusicViewModel,
    local: LocalPlayback,
    videosMode: Boolean,
    onMode: (Boolean) -> Unit,
    onPlay: (List<OnlineTrack>, Int) -> Unit,
    onGenre: (String) -> Unit,
    videos: @Composable () -> Unit
) {
    if (!videosMode && vm.openCollection != null) {
        BackHandler { vm.closeCollection() }
        CollectionScreen(vm, local, onPlay)
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            "Buscar",
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 12.dp)
        )
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ModeChip("Música", !videosMode) { onMode(false) }
            ModeChip("Ver video oficial", videosMode) { onMode(true) }
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (videosMode) {
            videos()
        } else {
            MusicSearch(vm, local, onPlay, onGenre)
        }
    }
}

// Tarjeta de un álbum o lista en la fila horizontal de resultados.
@Composable
private fun CollectionCard(c: OnlineCollection, onClick: () -> Unit) {
    Column(modifier = Modifier.width(140.dp).clickable(onClick = onClick)) {
        Art(c.artwork, Modifier.size(140.dp), RoundedCornerShape(12.dp))
        Spacer(modifier = Modifier.height(8.dp))
        Text(c.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            listOf(if (c.isAlbum) "Álbum" else "Lista", c.subtitle).filter { it.isNotBlank() }.joinToString(" · "),
            color = Color.Gray,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// Pantalla de un álbum o lista completa: todas sus canciones y "Reproducir todo".
@Composable
private fun CollectionScreen(vm: MusicViewModel, local: LocalPlayback, onPlay: (List<OnlineTrack>, Int) -> Unit) {
    val c = vm.openCollection ?: return
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 16.dp, end = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.closeCollection() }) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Volver", tint = Color.White)
            }
            Text(if (c.isAlbum) "Álbum" else "Lista de reproducción", color = Color.Gray, fontSize = 14.sp)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Art(c.artwork, Modifier.size(110.dp), RoundedCornerShape(12.dp))
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(c.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (c.subtitle.isNotBlank()) Text(c.subtitle, color = Color.Gray, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (vm.collectionTracks.isNotEmpty()) Text("${vm.collectionTracks.size} canciones", color = Color.Gray, fontSize = 13.sp)
            }
        }
        if (vm.collectionTracks.isNotEmpty()) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Neon)
                        .clickable { onPlay(vm.collectionTracks, 0) }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.Black)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reproducir todo", color = Color.Black, fontWeight = FontWeight.Bold)
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(PanelHigh)
                        .clickable { onPlay(vm.collectionTracks.shuffled(), 0) }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Shuffle, contentDescription = null, tint = Neon)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Aleatorio", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
        when {
            vm.collectionLoading -> Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Neon)
            }
            vm.collectionError != null -> StatusCard(
                title = "No pudimos cargar la lista",
                detail = vm.collectionError.orEmpty(),
                actionLabel = "Reintentar",
                onAction = { vm.showCollection(c) }
            )
            else -> LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                itemsIndexed(vm.collectionTracks, key = { _, t -> t.id }) { position, track ->
                    OnlineRow(
                        track = track,
                        active = local.mediaId == track.id,
                        playing = local.playing,
                        favorite = vm.isFavorite(OnlineMusic.songFor(track)),
                        onFavorite = { vm.toggleFavorite(OnlineMusic.songFor(track)) },
                        onClick = { onPlay(vm.collectionTracks, position) },
                        onVideo = { vm.playOfficialVideo(track.title, track.artist) }
                    )
                }
                if (vm.similarCollections.isNotEmpty()) {
                    item(key = "similar_title") { SectionHeader("Más recopilaciones de este estilo") }
                    item(key = "similar_row") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(vm.similarCollections, key = { it.id }) { sc -> CollectionCard(sc) { vm.showCollection(sc) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusCard(title: String, detail: String, actionLabel: String?, onAction: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(PanelColor)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Neon, Cyan))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.MusicNote, contentDescription = null, tint = Color.Black)
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            title,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            detail,
            color = Color(0xFF9A9AAE),
            fontSize = 12.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (actionLabel != null) {
            Spacer(modifier = Modifier.height(16.dp))
            ModeChip(actionLabel, selected = true, onClick = onAction)
        }
    }
}

@Composable
private fun MusicSearch(
    vm: MusicViewModel,
    local: LocalPlayback,
    onPlay: (List<OnlineTrack>, Int) -> Unit,
    onGenre: (String) -> Unit
) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = vm.onlineQuery,
        onValueChange = { vm.onlineQuery = it },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        placeholder = { Text("Canciones, álbumes, listas o artistas") },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (vm.onlineQuery.isNotEmpty()) {
                IconButton(onClick = { vm.clearOnlineSearch() }) {
                    Icon(Icons.Filled.Close, contentDescription = "Borrar")
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            vm.searchOnline()
            focus.clearFocus()
        }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = PanelColor,
            unfocusedContainerColor = PanelColor,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            cursorColor = Neon,
            focusedBorderColor = Neon,
            unfocusedBorderColor = Color.Transparent,
            focusedPlaceholderColor = Color.Gray,
            unfocusedPlaceholderColor = Color.Gray,
            focusedLeadingIconColor = Neon,
            unfocusedLeadingIconColor = Color.Gray,
            focusedTrailingIconColor = Color.White,
            unfocusedTrailingIconColor = Color.White
        )
    )
    Spacer(modifier = Modifier.height(8.dp))
    when {
        vm.onlineLoading -> Box(
            modifier = Modifier.fillMaxWidth().padding(32.dp),
            contentAlignment = Alignment.Center
        ) { CircularProgressIndicator(color = Neon) }

        vm.onlineError != null -> StatusCard(
            title = if (vm.onlineError.orEmpty().startsWith("Sin resultados")) "Nada por aquí" else "No pudimos cargar la música",
            detail = vm.onlineError.orEmpty(),
            actionLabel = if (vm.onlineError.orEmpty().startsWith("Sin resultados")) null else "Reintentar",
            onAction = { vm.searchOnline() }
        )

        vm.onlineResults.isNotEmpty() || vm.collections.isNotEmpty() -> LazyColumn(modifier = Modifier.fillMaxSize()) {
            if (vm.collections.isNotEmpty()) {
                item { SectionHeader("Álbumes y listas") }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(vm.collections, key = { it.id }) { c -> CollectionCard(c) { vm.showCollection(c) } }
                    }
                }
            }
            if (vm.onlineResults.isNotEmpty()) {
                item { SectionHeader("Canciones") }
                itemsIndexed(vm.onlineResults, key = { _, t -> t.id }) { position, track ->
                    OnlineRow(
                        track = track,
                        active = local.mediaId == track.id,
                        playing = local.playing,
                        favorite = vm.isFavorite(OnlineMusic.songFor(track)),
                        onFavorite = { vm.toggleFavorite(OnlineMusic.songFor(track)) },
                        onClick = { onPlay(vm.onlineResults, position) },
                        onVideo = { vm.playOfficialVideo(track.title, track.artist) }
                    )
                }
            }
        }

        else -> LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            item { SectionHeader("Explora por género") }
            items(genres.chunked(2).size) { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    genres.chunked(2)[row].forEach { genre ->
                        GenreTile(genre, Modifier.weight(1f)) { onGenre(genre.query) }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnlineRow(
    track: OnlineTrack,
    active: Boolean,
    playing: Boolean,
    favorite: Boolean,
    onFavorite: () -> Unit,
    onClick: () -> Unit,
    onVideo: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Art(track.artwork, Modifier.size(56.dp), RoundedCornerShape(10.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                track.title,
                color = if (active) Neon else Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProviderBadge(track.provider)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    track.artist,
                    color = Color.Gray,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (active && playing) {
            Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = Neon)
        } else if (track.durationSec > 0) {
            Text(clock(track.durationSec * 1000L), color = Color.Gray, fontSize = 12.sp)
        }
        IconButton(onClick = onFavorite) {
            Icon(
                imageVector = if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = if (favorite) "Quitar de favoritos" else "Agregar a favoritos",
                tint = if (favorite) Neon else Color.Gray
            )
        }
        IconButton(onClick = onVideo) {
            Icon(Icons.Filled.OndemandVideo, contentDescription = "Ver video oficial", tint = Color.Gray)
        }
    }
}

// =====================  Reproductor  =====================

@Composable
internal fun MiniPlayer(
    local: LocalPlayback,
    bottomPadding: Dp,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    onHeight: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val total = maxOf(local.duration, 1L)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = bottomPadding)
            .onSizeChanged { onHeight(it.height) }
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(PanelHigh)
            .border(BorderStroke(1.dp, Brush.linearGradient(listOf(Neon.copy(alpha = 0.6f), Violet.copy(alpha = 0.6f)))), RoundedCornerShape(18.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onExpand)
                .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Art(local.artwork, Modifier.size(46.dp), CircleShape)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    local.title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (local.casting) "Sonando en tu bocina" else local.artist.ifBlank { local.source },
                    color = if (local.casting) Neon else Color.LightGray,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { local.toggle() }) {
                Icon(
                    imageVector = if (local.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (local.playing) "Pausar" else "Reproducir",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = "Cerrar reproductor", tint = Color.Gray)
            }
        }
        LinearProgressIndicator(
            progress = { (local.position.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
            color = Neon,
            trackColor = Color.Transparent,
            modifier = Modifier.fillMaxWidth().height(3.dp)
        )
    }
}

@Composable
private fun Vinyl(artwork: String, angle: () -> Float, modifier: Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // Resplandor fijo detrás del disco.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.radialGradient(listOf(Violet.copy(alpha = 0.45f), Color.Transparent)))
        )
        Box(
            modifier = Modifier.fillMaxSize(0.94f).graphicsLayer { rotationZ = angle() },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                drawCircle(Color(0xFF060609), radius = r)
                var ring = r * 0.96f
                while (ring > r * 0.42f) {
                    drawCircle(Color.White.copy(alpha = 0.055f), radius = ring, style = Stroke(width = 1.4f))
                    ring -= r * 0.045f
                }
                drawCircle(
                    brush = Brush.sweepGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.16f),
                            Color.Transparent,
                            Color.White.copy(alpha = 0.12f),
                            Color.Transparent
                        )
                    ),
                    radius = r
                )
                drawCircle(Color.White.copy(alpha = 0.10f), radius = r, style = Stroke(width = 3f))
            }
            Art(artwork, Modifier.fillMaxSize(0.38f), CircleShape)
            Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(Ink))
        }
    }
}

@Composable
internal fun NowPlayingScreen(
    local: LocalPlayback,
    onCollapse: () -> Unit,
    onClose: () -> Unit,
    album: AlbumMatch?,
    albumLoading: Boolean,
    onAlbum: () -> Unit,
    onArtist: () -> Unit,
    onShuffle: () -> Unit,
    onVideo: () -> Unit,
    favorite: Boolean,
    onFavorite: (() -> Unit)?
) {
    // El disco gira solo mientras suena y se detiene suavemente en pausa.
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(local.playing) {
        if (local.playing) {
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                angle = (angle + (now - last) / 1_000_000_000f * 48f) % 360f
                last = now
            }
        }
    }
    var seeking by remember { mutableStateOf(false) }
    var seekValue by remember { mutableFloatStateOf(0f) }
    val total = maxOf(local.duration, 1L)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF2A1B5E), Ink, Ink)))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCollapse) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Minimizar", tint = Color.White, modifier = Modifier.size(32.dp))
            }
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("REPRODUCIENDO DESDE", color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text(local.source.ifBlank { "Mi música" }, color = Color.White, fontWeight = FontWeight.Bold)
            }
            CastButton()
        }
        Spacer(modifier = Modifier.height(20.dp))
        Vinyl(
            artwork = local.artwork,
            angle = { angle },
            modifier = Modifier.fillMaxWidth().aspectRatio(1f)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                local.title,
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (onFavorite != null) {
                IconButton(onClick = onFavorite) {
                    Icon(
                        imageVector = if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (favorite) "Quitar de favoritos" else "Agregar a favoritos",
                        tint = if (favorite) Neon else Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
        Text(
            if (local.casting) "Sonando en tu bocina" else local.artist,
            color = if (local.casting) Neon else Color.LightGray,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        Slider(
            value = if (seeking) seekValue else local.position.coerceIn(0L, total).toFloat(),
            onValueChange = {
                seeking = true
                seekValue = it
            },
            onValueChangeFinished = {
                local.seekTo(seekValue.toLong())
                seeking = false
            },
            valueRange = 0f..total.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Neon,
                inactiveTrackColor = Color.White.copy(alpha = 0.2f)
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(clock(local.position), color = Color.LightGray, fontSize = 12.sp)
            Text(clock(local.duration), color = Color.LightGray, fontSize = 12.sp)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onShuffle, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Filled.Shuffle,
                    contentDescription = if (local.shuffle) "Aleatorio activado" else "Aleatorio",
                    tint = if (local.shuffle) Neon else Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
            IconButton(onClick = { local.previous() }, enabled = local.hasPrevious, modifier = Modifier.size(56.dp)) {
                Icon(
                    Icons.Filled.SkipPrevious,
                    contentDescription = "Anterior",
                    tint = if (local.hasPrevious) Color.White else Color.DarkGray,
                    modifier = Modifier.size(38.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(BrandBrush)
                    .clickable { local.toggle() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (local.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (local.playing) "Pausar" else "Reproducir",
                    tint = Color.Black,
                    modifier = Modifier.size(44.dp)
                )
            }
            IconButton(onClick = { local.next() }, enabled = local.hasNext, modifier = Modifier.size(56.dp)) {
                Icon(
                    Icons.Filled.SkipNext,
                    contentDescription = "Siguiente",
                    tint = if (local.hasNext) Color.White else Color.DarkGray,
                    modifier = Modifier.size(38.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (local.source == OnlineMusic.AUDIUS || local.source == OnlineMusic.JAMENDO || local.source == OnlineMusic.PIPED) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(PanelHigh)
                        .clickable(onClick = onVideo)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.OndemandVideo, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Ver video oficial", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(PanelHigh)
                    .clickable(onClick = onClose)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Cerrar", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        // Información de la canción, su álbum y accesos directos (como Spotify).
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(PanelHigh)
                .padding(16.dp)
        ) {
            Text("Acerca de la canción", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(modifier = Modifier.height(10.dp))
            InfoLine("Canción", local.title)
            InfoLine("Artista", local.artist)
            if (local.source == OnlineMusic.PIPED) {
                when {
                    album != null -> {
                        InfoLine("Álbum", album.album.title)
                        InfoLine("Pista", "${album.number} de ${album.total}")
                    }
                    albumLoading -> InfoLine("Álbum", "Buscando…")
                    else -> InfoLine("Álbum", "Sencillo o no disponible")
                }
            }
            if (local.duration > 0) InfoLine("Duración", clock(local.duration))
            InfoLine("Fuente", local.source.ifBlank { "Mi música" })
            if (local.source == OnlineMusic.PIPED) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (album != null) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(Neon)
                                .clickable(onClick = onAlbum)
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Ir al álbum", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable(onClick = onArtist)
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Ver artista", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, color = Color.Gray, fontSize = 14.sp, modifier = Modifier.width(90.dp))
        Text(value, color = Color.White, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}
