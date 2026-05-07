package com.soundbooster.app

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.MediaStore
import android.widget.SeekBar
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.soundbooster.app.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var playerService: PlayerService? = null
    private var isBound = false
    private val songs = mutableListOf<Song>()
    private lateinit var songAdapter: SongAdapter

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as PlayerService.PlayerBinder
            playerService = binder.getService()
            isBound = true
            playerService?.setOnUpdateListener { updateUI() }
            updateUI()
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            isBound = false
        }
    }

    private val pickAudio = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { addSongFromUri(it) }
    }

    private val requestPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) loadDeviceSongs()
        else Toast.makeText(this, "Нужно разрешение для доступа к музыке", Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupRecyclerView()
        setupControls()
        setupEqualizer()
        setupAmplifier()

        val intent = Intent(this, PlayerService::class.java)
        startService(intent)
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)

        checkPermissionAndLoad()
    }

    private fun setupRecyclerView() {
        songAdapter = SongAdapter(songs) { song, position ->
            playerService?.playSong(song, songs, position)
            updateUI()
        }
        binding.rvSongs.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = songAdapter
        }
    }

    private fun setupControls() {
        binding.btnPlay.setOnClickListener {
            playerService?.togglePlayPause()
            updateUI()
        }

        binding.btnPrev.setOnClickListener {
            playerService?.playPrevious()
            updateUI()
        }

        binding.btnNext.setOnClickListener {
            playerService?.playNext()
            updateUI()
        }

        binding.btnAddFile.setOnClickListener {
            pickAudio.launch("audio/*")
        }

        binding.btnLoadDevice.setOnClickListener {
            checkPermissionAndLoad()
        }

        binding.seekbarProgress.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) playerService?.seekTo(progress)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // Update progress every second
        binding.root.postDelayed(object : Runnable {
            override fun run() {
                updateProgress()
                binding.root.postDelayed(this, 500)
            }
        }, 500)
    }

    private fun setupAmplifier() {
        binding.seekbarAmplifier.max = 200
        binding.seekbarAmplifier.progress = 0

        binding.seekbarAmplifier.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val percent = progress
                binding.tvAmplifierValue.text = "+${percent}%"
                playerService?.setAmplification(percent)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        binding.tvAmplifierValue.text = "+0%"
    }

    private fun setupEqualizer() {
        val eqBands = listOf(
            binding.seekEq60 to binding.tvEq60,
            binding.seekEq170 to binding.tvEq170,
            binding.seekEq310 to binding.tvEq310,
            binding.seekEq600 to binding.tvEq600,
            binding.seekEq1k to binding.tvEq1k,
            binding.seekEq3k to binding.tvEq3k,
            binding.seekEq6k to binding.tvEq6k,
            binding.seekEq12k to binding.tvEq12k,
            binding.seekEq14k to binding.tvEq14k,
            binding.seekEq16k to binding.tvEq16k
        )

        eqBands.forEachIndexed { index, (seekBar, label) ->
            seekBar.max = 1500  // -750 to +750 millibels (center = 750)
            seekBar.progress = 750

            seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val db = (progress - 750) / 100.0
                    val sign = if (db >= 0) "+" else ""
                    label.text = "${sign}${String.format("%.1f", db)}dB"
                    playerService?.setEqualizerBand(index, (progress - 750).toShort())
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }

        binding.btnEqFlat.setOnClickListener {
            eqBands.forEach { (seekBar, label) ->
                seekBar.progress = 750
                label.text = "+0.0dB"
            }
            playerService?.resetEqualizer()
        }

        binding.btnEqBass.setOnClickListener {
            val bassPreset = listOf(900, 850, 800, 750, 750, 750, 750, 750, 750, 750)
            applyPreset(eqBands, bassPreset)
        }

        binding.btnEqVocal.setOnClickListener {
            val vocalPreset = listOf(700, 700, 750, 820, 870, 870, 800, 750, 700, 700)
            applyPreset(eqBands, vocalPreset)
        }

        binding.btnEqRock.setOnClickListener {
            val rockPreset = listOf(900, 820, 750, 700, 750, 800, 850, 900, 870, 850)
            applyPreset(eqBands, rockPreset)
        }
    }

    private fun applyPreset(
        eqBands: List<Pair<SeekBar, android.widget.TextView>>,
        values: List<Int>
    ) {
        eqBands.forEachIndexed { index, (seekBar, label) ->
            seekBar.progress = values[index]
            val db = (values[index] - 750) / 100.0
            val sign = if (db >= 0) "+" else ""
            label.text = "${sign}${String.format("%.1f", db)}dB"
            playerService?.setEqualizerBand(index, (values[index] - 750).toShort())
        }
    }

    private fun checkPermissionAndLoad() {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            Manifest.permission.READ_MEDIA_AUDIO
        else
            Manifest.permission.READ_EXTERNAL_STORAGE

        when {
            ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED -> loadDeviceSongs()
            else -> requestPermission.launch(permission)
        }
    }

    private fun loadDeviceSongs() {
        val newSongs = mutableListOf<Song>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

        contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection, selection, null, sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val uri = Uri.withAppendedPath(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id.toString())
                newSongs.add(Song(
                    id = id,
                    title = cursor.getString(titleCol) ?: "Неизвестно",
                    artist = cursor.getString(artistCol) ?: "Неизвестно",
                    duration = cursor.getLong(durationCol),
                    uri = uri,
                    path = cursor.getString(dataCol) ?: ""
                ))
            }
        }

        songs.clear()
        songs.addAll(newSongs)
        songAdapter.notifyDataSetChanged()

        if (newSongs.isEmpty()) {
            Toast.makeText(this, "Музыка не найдена на устройстве", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Загружено ${newSongs.size} треков", Toast.LENGTH_SHORT).show()
        }
    }

    private fun addSongFromUri(uri: Uri) {
        val cursor = contentResolver.query(uri, null, null, null, null)
        cursor?.use {
            if (it.moveToFirst()) {
                val titleIndex = it.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val title = if (titleIndex >= 0) it.getString(titleIndex) ?: "Аудиофайл"
                else uri.lastPathSegment ?: "Аудиофайл"
                val song = Song(
                    id = System.currentTimeMillis(),
                    title = title,
                    artist = "Неизвестный исполнитель",
                    duration = 0,
                    uri = uri,
                    path = uri.toString()
                )
                songs.add(0, song)
                songAdapter.notifyItemInserted(0)
                binding.rvSongs.scrollToPosition(0)
            }
        }
    }

    private fun updateUI() {
        runOnUiThread {
            val service = playerService ?: return@runOnUiThread
            val current = service.getCurrentSong()

            if (current != null) {
                binding.tvCurrentTitle.text = current.title
                binding.tvCurrentArtist.text = current.artist
                binding.btnPlay.setImageResource(
                    if (service.isPlaying()) android.R.drawable.ic_media_pause
                    else android.R.drawable.ic_media_play
                )
            } else {
                binding.tvCurrentTitle.text = "Выберите трек"
                binding.tvCurrentArtist.text = ""
            }
        }
    }

    private fun updateProgress() {
        val service = playerService ?: return
        val duration = service.getDuration()
        val position = service.getCurrentPosition()
        if (duration > 0) {
            binding.seekbarProgress.max = duration
            binding.seekbarProgress.progress = position
            binding.tvCurrentTime.text = formatTime(position)
            binding.tvTotalTime.text = formatTime(duration)
        }
    }

    private fun formatTime(ms: Int): String {
        val seconds = ms / 1000
        val minutes = seconds / 60
        val secs = seconds % 60
        return String.format("%d:%02d", minutes, secs)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isBound) {
            unbindService(serviceConnection)
            isBound = false
        }
    }
}
