package com.genesis.papibeats

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.genesis.papibeats.audio.AutoEqProfile
import com.genesis.papibeats.audio.EngineTelemetry
import com.genesis.papibeats.ui.InteractiveSpatialSpherePad
import com.genesis.papibeats.ui.PapibeatsV2ViewModel
import com.genesis.papibeats.ui.components.SmilingFlowerOrnament
import com.genesis.papibeats.ui.theme.PapibeatsColors
import com.genesis.papibeats.ui.theme.PapibeatsTheme
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PapibeatsTheme {
                val vm: PapibeatsV2ViewModel = viewModel()
                PapibeatsV2CoreScreen(vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PapibeatsV2CoreScreen(vm: PapibeatsV2ViewModel) {
    var showProfileSheet by remember { mutableStateOf(false) }
    var showDspSheet by remember { mutableStateOf(false) }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.loadLocalFile(uri)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PapibeatsColors.BackgroundGradient)
    ) {
        // Subtle playful smiling flower ornaments tucked softly into corners/edges
        SmilingFlowerOrnament(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 18.dp, y = (-10).dp)
                .size(72.dp),
            rotationDegrees = 14f,
            alpha = 0.85f
        )
        SmilingFlowerOrnament(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = (-18).dp, y = 14.dp)
                .size(64.dp),
            rotationDegrees = -18f,
            alpha = 0.80f
        )

        // Clean, continuous main layout with generous negative space & ZERO horizontal dividers
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Minimal Floating Header + Quick Profile / DSP Pills
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Papibeats",
                            style = MaterialTheme.typography.headlineMedium,
                            color = PapibeatsColors.CrispWhite
                        )
                        Text(
                            text = if (vm.telemetry.isExclusive) {
                                "AAudio Exclusive · ${String.format(Locale.US, "%.1f ms", vm.telemetry.latencyMs)}"
                            } else {
                                "Oboe C++20 · ${vm.telemetry.sampleRate / 1000} kHz"
                            },
                            color = PapibeatsColors.NeonCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(
                            onClick = { vm.resetSphere() },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(PapibeatsColors.TranslucentSurface)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Centrar esfera",
                                tint = PapibeatsColors.CrispWhite,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Opens clean DSP & Live Telemetry Modal
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(PapibeatsColors.TranslucentSurface)
                                .border(1.2.dp, PapibeatsColors.CoolAccentGradient, RoundedCornerShape(50))
                                .clickable { showDspSheet = true }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "DSP y Telemetría",
                                tint = PapibeatsColors.NeonCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "DSP",
                                color = PapibeatsColors.CrispWhite,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Active AutoEq / JBL Profile Selector Pill (taps open 64-profile sheet)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(PapibeatsColors.TranslucentSurface)
                        .border(
                            width = 1.2.dp,
                            brush = if (vm.speakerSimEnabled) {
                                PapibeatsColors.WarmAccentGradient
                            } else {
                                PapibeatsColors.PrimaryActionGradient
                            },
                            shape = RoundedCornerShape(50)
                        )
                        .clickable { showProfileSheet = true }
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (vm.speakerSimEnabled) Icons.Default.Speaker else Icons.Default.Headphones,
                            contentDescription = null,
                            tint = if (vm.speakerSimEnabled) PapibeatsColors.SolarYellow else PapibeatsColors.VibrantMagenta,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = vm.selectedProfile?.name ?: "Seleccionar perfil AutoEq (${vm.profiles.size})",
                            color = PapibeatsColors.CrispWhite,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${vm.profiles.size}",
                        color = PapibeatsColors.SolarYellow,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // 2. Unobstructed Hero Center Stage: Interactive 3D Sphere
            InteractiveSpatialSpherePad(
                sphereX = vm.sphereX,
                sphereY = vm.sphereY,
                lowDb = vm.telemetry.sphereLowDb,
                highDb = vm.telemetry.sphereHighDb,
                stereoWidth = vm.telemetry.stereoWidth,
                autoGainDb = vm.telemetry.autoGainDb,
                maxBoostDb = vm.maxBoostDb,
                isAudioActive = vm.isPlaying || vm.isTestSynthEnabled,
                speakerSimActive = vm.speakerSimEnabled,
                onCoordinatesChanged = { x, y -> vm.updateSphere(x, y) },
                onReset = { vm.resetSphere() }
            )

            // 3. Clean Minimal Floating Playback Dock
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = vm.currentTrack?.title ?: if (vm.isTestSynthEnabled) {
                        "Synth DSP 120 BPM (Prueba en vivo)"
                    } else {
                        "Carga un WAV, MP3 o FLAC local"
                    },
                    color = PapibeatsColors.CrispWhite,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = vm.currentTrack?.let {
                        "${it.formatLabel} · ${it.sourceSampleRate / 1000f} kHz · Tope ±${vm.maxBoostDb.toInt()} dB"
                    } ?: "Doble toque en la esfera para centrar · Tope seguro ±${vm.maxBoostDb.toInt()} dB",
                    color = PapibeatsColors.MutedWhite,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val durationMs = vm.currentTrack?.durationMs ?: 0L
                if (durationMs > 0L) {
                    val progress = (vm.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Slider(
                            value = progress,
                            onValueChange = { vm.seekToMs((it * durationMs).toLong()) },
                            colors = SliderDefaults.colors(
                                thumbColor = PapibeatsColors.SolarYellow,
                                activeTrackColor = PapibeatsColors.VibrantMagenta,
                                inactiveTrackColor = PapibeatsColors.CrispWhite.copy(alpha = 0.16f)
                            ),
                            modifier = Modifier.height(22.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(formatMillis(vm.positionMs), color = PapibeatsColors.SubtleWhite, fontSize = 10.sp)
                            Text(formatMillis(durationMs), color = PapibeatsColors.SubtleWhite, fontSize = 10.sp)
                        }
                    }
                }

                // Action dock row: Open File · Play/Pause Gradient Orb · Synth Test
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Open Local WAV/MP3/FLAC
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(PapibeatsColors.TranslucentSurface)
                            .border(1.2.dp, PapibeatsColors.CoolAccentGradient, RoundedCornerShape(50))
                            .clickable { audioPicker.launch(arrayOf("audio/*")) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AudioFile,
                            contentDescription = "Abrir audio",
                            tint = PapibeatsColors.NeonCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Audio",
                            color = PapibeatsColors.CrispWhite,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Primary Vibrant Gradient Play / Pause Orb
                    Box(
                        modifier = Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .background(PapibeatsColors.PrimaryActionGradient)
                            .border(2.dp, PapibeatsColors.CrispWhite.copy(alpha = 0.7f), CircleShape)
                            .clickable { vm.togglePlayPause() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (vm.isPlaying || vm.isTestSynthEnabled) {
                                Icons.Default.Pause
                            } else {
                                Icons.Default.PlayArrow
                            },
                            contentDescription = "Reproducir o pausar",
                            tint = PapibeatsColors.CrispWhite,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    // Instant Test Synth 120 BPM Toggle
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (vm.isTestSynthEnabled) {
                                    PapibeatsColors.SolarYellow
                                } else {
                                    PapibeatsColors.TranslucentSurface
                                }
                            )
                            .border(
                                width = 1.2.dp,
                                brush = PapibeatsColors.WarmAccentGradient,
                                shape = RoundedCornerShape(50)
                            )
                            .clickable { vm.toggleTestSynth() }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = "Synth de prueba",
                            tint = if (vm.isTestSynthEnabled) PapibeatsColors.DeepNightBlue else PapibeatsColors.SolarYellow,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Synth",
                            color = if (vm.isTestSynthEnabled) PapibeatsColors.DeepNightBlue else PapibeatsColors.CrispWhite,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    // Modal 1: 64-Profile AutoEq + JBL Charge Essential 2 Catalog
    if (showProfileSheet) {
        ModalBottomSheet(
            onDismissRequest = { showProfileSheet = false },
            containerColor = PapibeatsColors.SheetSurface
        ) {
            AutoEqCatalogModalContent(
                profiles = vm.profiles,
                selectedId = vm.selectedProfile?.id,
                onSelect = { profile ->
                    vm.applyProfile(profile)
                    showProfileSheet = false
                }
            )
        }
    }

    // Modal 2: Advanced Technical DSP Controls, Live Oboe Telemetry & JBL Simulator
    if (showDspSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDspSheet = false },
            containerColor = PapibeatsColors.SheetSurface
        ) {
            DspTelemetryModalContent(
                telemetry = vm.telemetry,
                statusMessage = vm.statusMessage,
                maxBoostDb = vm.maxBoostDb,
                autoGainEnabled = vm.autoGainEnabled,
                speakerSimEnabled = vm.speakerSimEnabled,
                speakerHpfHz = vm.speakerHpfHz,
                speakerHarmonicMix = vm.speakerHarmonicMix,
                onSetMaxBoost = { vm.setMaxBoostCeiling(it) },
                onToggleAutoGain = { vm.toggleAutoGain() },
                onToggleSpeakerSim = { vm.toggleSpeakerSim(it) },
                onQuickSelectJbl = {
                    vm.profiles.firstOrNull { it.speakerSim }?.let { vm.applyProfile(it) }
                },
                onUpdateSpeakerParams = { hpf, mix -> vm.updateSpeakerParams(hpf, mix) }
            )
        }
    }
}

@Composable
private fun DspTelemetryModalContent(
    telemetry: EngineTelemetry,
    statusMessage: String,
    maxBoostDb: Float,
    autoGainEnabled: Boolean,
    speakerSimEnabled: Boolean,
    speakerHpfHz: Float,
    speakerHarmonicMix: Float,
    onSetMaxBoost: (Float) -> Unit,
    onToggleAutoGain: () -> Unit,
    onToggleSpeakerSim: (Boolean) -> Unit,
    onQuickSelectJbl: () -> Unit,
    onUpdateSpeakerParams: (Float, Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Motor C++20 · Oboe DSP",
                    style = MaterialTheme.typography.titleLarge,
                    color = PapibeatsColors.CrispWhite
                )
                Text(
                    text = statusMessage,
                    color = PapibeatsColors.MutedWhite,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            SmilingFlowerOrnament(modifier = Modifier.size(34.dp), rotationDegrees = 10f)
        }

        // Live Oboe Hardware Metrics
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(PapibeatsColors.DeepNightBlue)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TelemetryMetric("API", if (telemetry.isAAudio) "AAudio" else "OpenSL", PapibeatsColors.NeonCyan)
            TelemetryMetric("Modo", if (telemetry.isExclusive) "Excl." else "Shared", PapibeatsColors.VibrantMagenta)
            TelemetryMetric("Latencia", String.format(Locale.US, "%.1f ms", telemetry.latencyMs), PapibeatsColors.SolarYellow)
            TelemetryMetric("XRuns", "${telemetry.xrunCount}", PapibeatsColors.CrispWhite)
            TelemetryMetric("Lim GR", String.format(Locale.US, "%.1f dB", telemetry.gainReductionDb), PapibeatsColors.ElectricViolet)
        }

        // Real-time Peak & RingBuffer meters
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiveLevelBar("L", telemetry.peakL, PapibeatsColors.NeonCyan, Modifier.weight(1f))
            LiveLevelBar("R", telemetry.peakR, PapibeatsColors.VibrantMagenta, Modifier.weight(1f))
            LiveLevelBar("BUF", telemetry.ringFillRatio, PapibeatsColors.SolarYellow, Modifier.weight(0.85f))
        }

        // Safe Headroom Ceiling (±6 dB / ±9 dB) & Auto-Gain
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Protección Dinámica (Esfera 3D)", color = PapibeatsColors.CrispWhite, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = maxBoostDb <= 6.1f,
                    onClick = { onSetMaxBoost(6f) },
                    label = { Text("Tope ±6 dB", fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PapibeatsColors.NeonCyan,
                        selectedLabelColor = PapibeatsColors.DeepNightBlue
                    )
                )
                FilterChip(
                    selected = maxBoostDb > 6.1f,
                    onClick = { onSetMaxBoost(9f) },
                    label = { Text("Tope ±9 dB", fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PapibeatsColors.VibrantMagenta,
                        selectedLabelColor = PapibeatsColors.CrispWhite
                    )
                )
                FilterChip(
                    selected = autoGainEnabled,
                    onClick = onToggleAutoGain,
                    label = { Text("Auto-Gain", fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PapibeatsColors.ElectricViolet,
                        selectedLabelColor = PapibeatsColors.CrispWhite
                    )
                )
            }
        }

        // JBL Charge Essential 2 Simulation (Missing Fundamental + HPF)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(PapibeatsColors.DeepNightBlue)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Simulación JBL Charge (Missing Fundamental)",
                        color = PapibeatsColors.CrispWhite,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "HPF protector de excursión + armónicos 2f/3f",
                        color = PapibeatsColors.MutedWhite,
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = speakerSimEnabled,
                    onCheckedChange = onToggleSpeakerSim,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = PapibeatsColors.DeepNightBlue,
                        checkedTrackColor = PapibeatsColors.SolarYellow
                    )
                )
            }

            if (speakerSimEnabled) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Corte HPF protector", color = PapibeatsColors.MutedWhite, fontSize = 11.sp)
                    Text("${speakerHpfHz.toInt()} Hz", color = PapibeatsColors.SolarYellow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = speakerHpfHz,
                    onValueChange = { onUpdateSpeakerParams(it, speakerHarmonicMix) },
                    valueRange = 45f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = PapibeatsColors.SolarYellow,
                        activeTrackColor = PapibeatsColors.SolarYellow
                    )
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Mezcla Armónicos 2f/3f", color = PapibeatsColors.MutedWhite, fontSize = 11.sp)
                    Text("${(speakerHarmonicMix * 100).toInt()}%", color = PapibeatsColors.VibrantMagenta, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = speakerHarmonicMix,
                    onValueChange = { onUpdateSpeakerParams(speakerHpfHz, it) },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = PapibeatsColors.VibrantMagenta,
                        activeTrackColor = PapibeatsColors.VibrantMagenta
                    )
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(PapibeatsColors.WarmAccentGradient)
                        .clickable { onQuickSelectJbl() }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Cargar Preset JBL Charge Essential 2",
                        color = PapibeatsColors.DeepNightBlue,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun TelemetryMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = PapibeatsColors.SubtleWhite, fontSize = 10.sp)
        Text(value, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LiveLevelBar(label: String, level: Float, color: Color, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = PapibeatsColors.MutedWhite, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(PapibeatsColors.DeepNightBlue)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(level.coerceIn(0f, 1f))
                    .background(if (level > 0.92f) PapibeatsColors.VibrantMagenta else color)
            )
        }
    }
}

@Composable
private fun AutoEqCatalogModalContent(
    profiles: List<AutoEqProfile>,
    selectedId: String?,
    onSelect: (AutoEqProfile) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Todos") }
    val categories = listOf(
        "Todos", "Bocina Sim", "Estudio", "Over-Ear BT",
        "TWS", "IEM", "Económicos", "Gaming", "Referencia"
    )

    val filtered = remember(profiles, query, selectedCategory) {
        profiles.filter { p ->
            val matchCat = selectedCategory == "Todos" || p.category == selectedCategory
            val matchQuery = query.isBlank() ||
                p.name.contains(query, ignoreCase = true) ||
                p.brand.contains(query, ignoreCase = true)
            matchCat && matchQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Perfiles AutoEq (${filtered.size})",
                style = MaterialTheme.typography.titleLarge,
                color = PapibeatsColors.CrispWhite
            )
            SmilingFlowerOrnament(modifier = Modifier.size(32.dp), rotationDegrees = -12f)
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Buscar Sony, Sennheiser, KZ, JBL, 1HORA...", fontSize = 13.sp, color = PapibeatsColors.SubtleWhite) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = PapibeatsColors.NeonCyan) },
            singleLine = true,
            shape = RoundedCornerShape(50),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PapibeatsColors.NeonCyan,
                unfocusedBorderColor = PapibeatsColors.ElectricViolet.copy(alpha = 0.4f),
                focusedTextColor = PapibeatsColors.CrispWhite,
                unfocusedTextColor = PapibeatsColors.CrispWhite
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = if (cat == "Bocina Sim") PapibeatsColors.SolarYellow else PapibeatsColors.VibrantMagenta,
                        selectedLabelColor = if (cat == "Bocina Sim") PapibeatsColors.DeepNightBlue else PapibeatsColors.CrispWhite
                    )
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .height(360.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.id }) { profile ->
                val isSelected = profile.id == selectedId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isSelected) PapibeatsColors.ElectricViolet.copy(alpha = 0.25f)
                            else PapibeatsColors.DeepNightBlue
                        )
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            brush = if (isSelected) PapibeatsColors.PrimaryActionGradient
                            else Brush.linearGradient(
                                listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.08f))
                            ),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable { onSelect(profile) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile.name,
                            color = PapibeatsColors.CrispWhite,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${profile.category} · Preamp ${String.format(Locale.US, "%+.1f dB", profile.preampDb)} · ${profile.bands.size} filtros f64",
                            color = if (profile.speakerSim) PapibeatsColors.SolarYellow else PapibeatsColors.MutedWhite,
                            fontSize = 11.sp
                        )
                    }
                    if (isSelected) {
                        Text(
                            text = "ACTIVO",
                            color = PapibeatsColors.NeonCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
    }
}

private fun formatMillis(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", min, sec)
}
