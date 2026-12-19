package com.pocketfl.daw

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.pocketfl.daw.audio.NativeAudioBridge
import com.pocketfl.daw.data.ProjectRepository
import com.pocketfl.daw.model.DawTab
import com.pocketfl.daw.ui.components.TouchKeyboardDrawer
import com.pocketfl.daw.ui.screens.ChannelRackScreen
import com.pocketfl.daw.ui.screens.MixerScreen
import com.pocketfl.daw.ui.screens.PianoRollScreen
import com.pocketfl.daw.ui.screens.PlaylistScreen
import com.pocketfl.daw.ui.screens.PluginEditorOverlay
import com.pocketfl.daw.ui.screens.TransportBar
import com.pocketfl.daw.ui.theme.FlColors
import com.pocketfl.daw.ui.theme.PocketFlTheme
import com.pocketfl.daw.viewmodel.DawUiState
import com.pocketfl.daw.viewmodel.DawViewModel

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: DawViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val repo = ProjectRepository(applicationContext)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DawViewModel(NativeAudioBridge(), repo) as T
            }
        }
        viewModel = ViewModelProvider(this, factory)[DawViewModel::class.java]

        setContent {
            PocketFlTheme {
                PocketFlApp(viewModel = viewModel)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        viewModel.onAppPause()
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResume()
    }
}

@Composable
fun PocketFlApp(viewModel: DawViewModel) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showProjectDialog by remember { mutableStateOf(false) }

    var pendingImportChannelId by remember { mutableIntStateOf(-1) }
    val context = LocalContext.current
    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            viewModel.startMicRecording()
        }
    }
    val wavPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && pendingImportChannelId >= 0) {
            viewModel.importWavForChannel(pendingImportChannelId, uri)
        }
    }
    val sf2Picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && pendingImportChannelId >= 0) {
            viewModel.importSf2ForChannel(pendingImportChannelId, uri)
        }
    }
    val midiFlpPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val targetCh = if (pendingImportChannelId >= 0) pendingImportChannelId else state.selectedChannelId
            viewModel.importMidiOrFlp(uri, targetCh)
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FlColors.BgCanvas)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TransportBar(
                state = state,
                onTogglePlay = { viewModel.togglePlay() },
                onStop = { viewModel.stopPlayback() },
                onToggleMicRecord = {
                    if (state.isRecordingMic) {
                        viewModel.stopMicRecording()
                    } else {
                        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) {
                            viewModel.startMicRecording()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                },
                onSetSongMode = { viewModel.setSongMode(it) },
                onSetBpm = { viewModel.setBpm(it) },
                onToggleMetronome = { viewModel.toggleMetronome() },
                onSelectPattern = { viewModel.selectPattern(it) },
                onAddPattern = { viewModel.addPattern() },
                onSelectTab = { viewModel.selectTab(it) },
                onToggleKeyboard = { viewModel.toggleTouchKeyboard() },
                onOpenProjectDialog = {
                    viewModel.refreshSavedProjects()
                    showProjectDialog = true
                }
            )

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (state.activeTab) {
                    DawTab.CHANNEL_RACK -> ChannelRackScreen(
                        state = state,
                        onToggleStep = { chId, step -> viewModel.toggleStep(chId, step) },
                        onSetStepVelocity = { chId, step, vel -> viewModel.setStepVelocity(chId, step, vel) },
                        onSelectChannel = { viewModel.selectChannel(it) },
                        onOpenPluginEditor = { viewModel.openInstrumentEditor(it) },
                        onOpenPianoRoll = { chId ->
                            viewModel.selectChannel(chId)
                            viewModel.selectTab(DawTab.PIANO_ROLL)
                        },
                        onUpdateChannelMix = { chId, vol, pan, mut, sol ->
                            viewModel.updateChannelMix(chId, vol, pan, mut, sol)
                        },
                        onCycleMixerTrack = { chId, nextTrack -> viewModel.setChannelMixerTrack(chId, nextTrack) },
                        onAddChannel = { pluginId, drumIdx -> viewModel.addChannel(pluginId, drumIdx) },
                        onRemoveChannel = { viewModel.removeChannel(it) },
                        onSetSwing = { viewModel.setSwing(it) },
                        onSetPatternLength = { viewModel.setActivePatternLength(it) },
                        onSetAutomationStep = { chId, pId, st, v -> viewModel.setAutomationStep(chId, pId, st, v) },
                        onClearAutomationLane = { chId, pId -> viewModel.clearAutomationLane(chId, pId) }
                    )

                    DawTab.PIANO_ROLL -> PianoRollScreen(
                        state = state,
                        onSelectChannel = { viewModel.selectChannel(it) },
                        onAddNote = { chId, pitch, start, dur -> viewModel.addOrUpdatePianoNote(chId, pitch, start, dur) },
                        onDeleteNote = { chId, noteId -> viewModel.deletePianoNote(chId, noteId) },
                        onUpdateNote = { chId, note -> viewModel.updatePianoNote(chId, note) },
                        onClearChannelNotes = { viewModel.clearChannelNotesInPattern(it) },
                        onPreviewNote = { chId, pitch ->
                            viewModel.previewNoteOn(pitch, 0.88f, chId)
                        },
                        onImportMidiOrFlp = { chId ->
                            pendingImportChannelId = chId
                            midiFlpPicker.launch(arrayOf("audio/midi", "application/octet-stream", "*/*"))
                        }
                    )

                    DawTab.PLAYLIST -> PlaylistScreen(
                        state = state,
                        onSelectPattern = { viewModel.selectPattern(it) },
                        onToggleClip = { track, bar -> viewModel.togglePlaylistClip(track, bar) },
                        onSwitchToSongMode = { viewModel.setSongMode(true) }
                    )

                    DawTab.MIXER -> MixerScreen(
                        state = state,
                        onSelectTrack = { viewModel.selectMixerTrack(it) },
                        onUpdateTrack = { idx, vol, pan, w, m, s -> viewModel.updateMixerTrack(idx, vol, pan, w, m, s) },
                        onAddFx = { tr, sl, pId -> viewModel.addMixerFx(tr, sl, pId) },
                        onRemoveFx = { tr, sl -> viewModel.removeMixerFx(tr, sl) },
                        onMoveFx = { tr, from, to -> viewModel.moveMixerFx(tr, from, to) },
                        onToggleFxBypass = { tr, sl -> viewModel.toggleMixerFxBypass(tr, sl) },
                        onOpenFxEditor = { tr, sl -> viewModel.openFxEditor(tr, sl) }
                    )
                }
            }

            if (state.showTouchKeyboard) {
                val selCh = state.project.channels.firstOrNull { it.id == state.selectedChannelId }
                TouchKeyboardDrawer(
                    selectedChannel = selCh,
                    allChannels = state.project.channels,
                    octave = state.keyboardOctave,
                    padMode = state.keyboardPadMode,
                    onTogglePadMode = { viewModel.setKeyboardPadMode(it) },
                    onShiftOctave = { viewModel.shiftKeyboardOctave(it) },
                    onNoteOn = { chId, note, vel -> viewModel.previewNoteOn(note, vel, chId) },
                    onNoteOff = { chId, note -> viewModel.previewNoteOff(note, chId) },
                    onClose = { viewModel.toggleTouchKeyboard() }
                )
            }
        }

        // Plugin Editor Modal Overlay
        if (state.editorTarget != null) {
            PluginEditorOverlay(
                state = state,
                onClose = { viewModel.closePluginEditor() },
                onSetInstrumentParam = { chId, pId, v -> viewModel.setChannelPluginParam(chId, pId, v) },
                onSetFxParam = { tr, sl, pId, v -> viewModel.setMixerFxParam(tr, sl, pId, v) },
                onSelectBuiltInDrum = { chId, idx -> viewModel.selectBuiltInDrum(chId, idx) },
                onPickWavFile = { chId ->
                    pendingImportChannelId = chId
                    wavPicker.launch(arrayOf("audio/wav", "audio/x-wav", "audio/*", "*/*"))
                },
                onPickSf2File = { chId ->
                    pendingImportChannelId = chId
                    sf2Picker.launch(arrayOf("application/octet-stream", "*/*"))
                },
                onSelectSf2Preset = { chId, idx -> viewModel.selectSf2Preset(chId, idx) },
                onApplyInstrumentPreset = { chId, preset -> viewModel.applyInstrumentPreset(chId, preset) },
                onApplyFxPreset = { tr, sl, preset -> viewModel.applyFxPreset(tr, sl, preset) },
                onTestNote = { chId -> viewModel.previewNoteOn(60, 0.90f, chId) }
            )
        }

        // Exporting indicator overlay
        if (state.isExporting) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xBB0A0D12)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = FlColors.Orange)
                    Spacer(Modifier.height(10.dp))
                    Text("Рендеринг WAV (48 kHz / 16-bit)...", color = FlColors.TextPrimary, fontWeight = FontWeight.Bold)
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = FlColors.BgElevated,
                contentColor = FlColors.TextPrimary
            )
        }
    }

    if (showProjectDialog) {
        ProjectMenuDialog(
            state = state,
            onDismiss = { showProjectDialog = false },
            onRename = { viewModel.renameProject(it) },
            onSave = {
                viewModel.saveCurrentProject()
                showProjectDialog = false
            },
            onNewEmpty = {
                viewModel.newEmptyProject()
                showProjectDialog = false
            },
            onLoadDemo = {
                viewModel.loadDemoProject()
                showProjectDialog = false
            },
            onLoadSaved = { id ->
                viewModel.loadSavedProject(id)
                showProjectDialog = false
            },
            onExportWav = { songMode ->
                viewModel.exportWav(songMode)
                showProjectDialog = false
            },
            onImportMidiFlp = {
                pendingImportChannelId = state.selectedChannelId
                showProjectDialog = false
                midiFlpPicker.launch(arrayOf("audio/midi", "application/octet-stream", "*/*"))
            }
        )
    }
}

@Composable
private fun ProjectMenuDialog(
    state: DawUiState,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onSave: () -> Unit,
    onNewEmpty: () -> Unit,
    onLoadDemo: () -> Unit,
    onLoadSaved: (String) -> Unit,
    onExportWav: (songMode: Boolean) -> Unit,
    onImportMidiFlp: () -> Unit
) {
    var nameInput by remember(state.project.name) { mutableStateOf(state.project.name) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FlColors.BgSurface,
        title = { Text("PocketFL Studio — Проект", color = FlColors.OrangeGlow, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = {
                        nameInput = it
                        onRename(it)
                    },
                    label = { Text("Название проекта", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onSave,
                        colors = ButtonDefaults.buttonColors(containerColor = FlColors.GreenLed, contentColor = Color(0xFF101318)),
                        modifier = Modifier.weight(1f)
                    ) { Text("Save .pfl", fontWeight = FontWeight.Bold, fontSize = 11.sp) }

                    Button(
                        onClick = onNewEmpty,
                        colors = ButtonDefaults.buttonColors(containerColor = FlColors.BgElevated, contentColor = FlColors.TextPrimary),
                        modifier = Modifier.weight(1f)
                    ) { Text("New", fontSize = 11.sp) }

                    Button(
                        onClick = onLoadDemo,
                        colors = ButtonDefaults.buttonColors(containerColor = FlColors.BgElevated, contentColor = FlColors.OrangeGlow),
                        modifier = Modifier.weight(1f)
                    ) { Text("Demo", fontSize = 11.sp) }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onExportWav(false) },
                        colors = ButtonDefaults.buttonColors(containerColor = FlColors.Orange, contentColor = Color(0xFF101318)),
                        modifier = Modifier.weight(1f)
                    ) { Text("Export PAT .WAV", fontWeight = FontWeight.Bold, fontSize = 11.sp) }

                    Button(
                        onClick = { onExportWav(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = FlColors.Cyan, contentColor = Color(0xFF101318)),
                        modifier = Modifier.weight(1f)
                    ) { Text("Export SONG .WAV", fontWeight = FontWeight.Bold, fontSize = 11.sp) }
                }

                Button(
                    onClick = onImportMidiFlp,
                    colors = ButtonDefaults.buttonColors(containerColor = FlColors.Purple, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Import .MID / .FLP into Piano Roll", fontWeight = FontWeight.Bold, fontSize = 11.sp) }

                if (state.savedProjects.isNotEmpty()) {
                    Text("Сохранённые проекты:", color = FlColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    LazyColumn(modifier = Modifier.height(120.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(state.savedProjects) { summary ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(FlColors.BgCanvas)
                                    .border(1.dp, FlColors.BorderSubtle, RoundedCornerShape(5.dp))
                                    .clickable { onLoadSaved(summary.id) }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(summary.name, color = FlColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Text("Открыть", color = FlColors.Orange, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть", color = FlColors.TextSecondary) }
        }
    )
}
