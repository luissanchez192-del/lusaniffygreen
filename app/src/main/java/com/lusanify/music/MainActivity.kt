package com.lusanify.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView

data class Song(val id: String, val title: String, val artist: String, val youtubeId: String)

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
fun LusanifyApp() {
    var search by remember { mutableStateOf("") }
    var currentSong by remember { mutableStateOf<Song?>(null) }

    val allSongs = listOf(
        Song("1", "Green Light", "Lusanify", "dQw4w9WgXcQ"),
        Song("2", "Verde Esperanza", "Lusanify", "9bZkp7q19f0"),
        Song("3", "Noche en GDL", "Lusanify", "kJQP7kiw5Fk")
    )

    val filtered = allSongs.filter {
        it.title.contains(search, true) || it.artist.contains(search, true)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Lusanify Green", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF1DB954))
            )
        },
        bottomBar = {
            currentSong?.let { YouTubePlayerComposable(it.youtubeId, it.title) }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().background(Color(0xFF121212))) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                placeholder = { Text("Buscar en Lusanify...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White
                )
            )
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(filtered) { song ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { currentSong = song }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = "https://img.youtube.com/vi/${song.youtubeId}/0.jpg",
                            contentDescription = null,
                            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(song.title, color = Color.White, fontWeight = FontWeight.Bold)
                            Text(song.artist, color = Color.Gray)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun YouTubePlayerComposable(youtubeId: String, title: String) {
    val lifecycleOwner = LocalLifecycleOwner.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black)
            .padding(8.dp)
    ) {
        Text(title, color = Color.White, modifier = Modifier.padding(bottom = 4.dp))
        key(youtubeId) {
            AndroidView(
                factory = { ctx ->
                    YouTubePlayerView(ctx).apply {
                        lifecycleOwner.lifecycle.addObserver(this)
                        addYouTubePlayerListener(object : AbstractYouTubePlayerListener() {
                            override fun onReady(youTubePlayer: YouTubePlayer) {
                                youTubePlayer.loadVideo(youtubeId, 0f)
                            }
                        })
                    }
                },
                onRelease = {
                    lifecycleOwner.lifecycle.removeObserver(it)
                    it.release()
                },
                modifier = Modifier.fillMaxWidth().height(200.dp)
            )
        }
    }
}
