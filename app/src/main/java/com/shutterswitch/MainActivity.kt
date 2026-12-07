package com.shutterswitch

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Notification shows if granted; service still runs if denied */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            ShutterSwitchTheme {
                ShutterSwitchScreen(
                    onSwitchOn = { startWakeLockService() },
                    onSwitchOff = { stopWakeLockService() },
                    onSettingsChanged = { updateWakeLockServiceIfRunning() }
                )
            }
        }
    }

    private fun startWakeLockService() {
        val intent = Intent(this, WakeLockService::class.java)
        ContextCompat.startForegroundService(this, intent)
    }

    private fun stopWakeLockService() {
        stopService(Intent(this, WakeLockService::class.java))
    }

    private fun updateWakeLockServiceIfRunning() {
        if (WakeLockService.isServiceRunning.value) {
            val intent = Intent(this, WakeLockService::class.java).apply {
                action = WakeLockService.ACTION_UPDATE_SETTINGS
            }
            ContextCompat.startForegroundService(this, intent)
        }
    }
}

// ─────────────────────────────────────────────
// Compose UI
// ─────────────────────────────────────────────

@Composable
fun ShutterSwitchScreen(
    onSwitchOn: () -> Unit,
    onSwitchOff: () -> Unit,
    onSettingsChanged: () -> Unit
) {
    val context = LocalContext.current
    val isOn by WakeLockService.isServiceRunning.collectAsState()
    val remainingSeconds by WakeLockService.remainingSeconds.collectAsState()

    var timeoutMinutes by remember { mutableIntStateOf(NoSleepPrefs.getTimeoutMinutes(context)) }
    var keepAwakeMode by remember { mutableStateOf(NoSleepPrefs.getKeepAwakeMode(context)) }

    val bgColorTop by animateColorAsState(
        targetValue = if (isOn) Color(0xFF070B18) else Color(0xFF0A0B0E),
        animationSpec = tween(800), label = "bgTop"
    )
    val bgColorBottom by animateColorAsState(
        targetValue = if (isOn) Color(0xFF0E162D) else Color(0xFF111216),
        animationSpec = tween(800), label = "bgBottom"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgColorTop, bgColorBottom))),
        contentAlignment = Alignment.Center
    ) {
        val glowSize by animateDpAsState(
            targetValue = if (isOn) 340.dp else 240.dp,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessVeryLow
            ),
            label = "glowSize"
        )
        val glowAlpha by animateFloatAsState(
            targetValue = if (isOn) 0.28f else 0.08f,
            animationSpec = tween(800), label = "glowAlpha"
        )

        Box(
            modifier = Modifier
                .size(glowSize)
                .alpha(glowAlpha)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x3D7A5AF8),
                            Color(0x1FDF71FF),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 40.dp)
        ) {
            Spacer(modifier = Modifier.height(20.dp))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "NO SLEEP",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 6.sp,
                    color = Color(0xFFEAF2FF),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "KEEP YOUR SCREEN AWAKE",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 3.sp,
                    color = Color(0xFF6B7E96),
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(36.dp))

            PowerCoreControl(
                isOn = isOn,
                onToggle = { newState ->
                    if (newState) onSwitchOn() else onSwitchOff()
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            AnimatedVisibility(visible = isOn && remainingSeconds != null) {
                val secs = remainingSeconds ?: 0L
                val hrs = secs / 3600
                val mins = (secs % 3600) / 60
                val remSecs = secs % 60
                val formatted = if (hrs > 0) {
                    String.format(java.util.Locale.getDefault(), "%02d:%02d:%02d", hrs, mins, remSecs)
                } else {
                    String.format(java.util.Locale.getDefault(), "%02d:%02d", mins, remSecs)
                }
                Box(
                    modifier = Modifier
                        .padding(bottom = 12.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0x267A5AF8))
                        .border(1.dp, Color(0x669E7EFE), RoundedCornerShape(50))
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "SLEEP IN $formatted",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.5.sp,
                        color = Color(0xFFEAF2FF)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            TimerSelectorCard(
                selectedMinutes = timeoutMinutes,
                onSelectMinutes = { minutes ->
                    timeoutMinutes = minutes
                    NoSleepPrefs.setTimeoutMinutes(context, minutes)
                    onSettingsChanged()
                }
            )

            Spacer(modifier = Modifier.height(14.dp))

            SleepBehaviorCard(
                mode = keepAwakeMode,
                onSelectMode = { mode ->
                    keepAwakeMode = mode
                    NoSleepPrefs.setKeepAwakeMode(context, mode)
                    onSettingsChanged()
                }
            )

            Spacer(modifier = Modifier.height(14.dp))
            InfoCard(
                isOn = isOn,
                timeoutMinutes = timeoutMinutes,
                mode = keepAwakeMode
            )
            Spacer(modifier = Modifier.height(20.dp))
            DeveloperInfo()
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
fun PowerCoreControl(
    isOn: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val clickTrigger = remember { mutableStateOf(0) }
    var isAnimatingClick by remember { mutableStateOf(false) }

    LaunchedEffect(clickTrigger.value) {
        if (clickTrigger.value > 0) {
            isAnimatingClick = true
            kotlinx.coroutines.delay(120)
            isAnimatingClick = false
        }
    }

    val isVisualPressed = isPressed || isAnimatingClick

    val buttonScale by animateFloatAsState(
        targetValue = if (isVisualPressed) 0.93f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "buttonScale"
    )
    val buttonTranslationY by animateDpAsState(
        targetValue = if (isVisualPressed) 6.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "buttonTranslationY"
    )
    val buttonTranslationX by animateDpAsState(
        targetValue = if (isVisualPressed) 1.5.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "buttonTranslationX"
    )
    val shadowAlpha by animateFloatAsState(
        targetValue = if (isVisualPressed) 0f else 0.45f,
        animationSpec = tween(150),
        label = "shadowAlpha"
    )
    val insetBevelHeight by animateDpAsState(
        targetValue = if (isVisualPressed) 0.dp else 4.dp,
        animationSpec = tween(150),
        label = "insetBevelHeight"
    )

    val btnBgColorStart by animateColorAsState(
        targetValue = if (isOn) Color(0xFF7A5AF8) else Color(0xFF1E2230),
        animationSpec = tween(300), label = "btnBgColorStart"
    )
    val btnBgColorEnd by animateColorAsState(
        targetValue = if (isOn) Color(0xFF7A5AF8) else Color(0xFF151821),
        animationSpec = tween(300), label = "btnBgColorEnd"
    )
    val btnBorderColor by animateColorAsState(
        targetValue = if (isOn) Color(0xFF9E7EFE) else Color(0xFF3A3F50),
        animationSpec = tween(300), label = "btnBorderColor"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "rotationTransition")
    val rotationAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotationAngle"
    )
    val rawProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rawProgress"
    )

    val iconPulse by if (isOn) {
        val pulseTransition = rememberInfiniteTransition(label = "pulseTransition")
        pulseTransition.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "iconPulse"
        )
    } else {
        remember { mutableStateOf(1.0f) }
    }

    val glowColorStart by animateColorAsState(
        targetValue = if (isOn) Color(0xFF7A5AF8) else Color(0x224C5B75),
        animationSpec = tween(600), label = "glowColorStart"
    )
    val glowColorEnd by animateColorAsState(
        targetValue = if (isOn) Color(0xFFDF71FF) else Color(0x224C5B75),
        animationSpec = tween(600), label = "glowColorEnd"
    )
    val statusLightColor by animateColorAsState(
        targetValue = if (isOn) Color(0xFFDF71FF) else Color(0x224C5B75),
        animationSpec = tween(400), label = "statusLightColor"
    )

    Box(
        modifier = Modifier.size(240.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(220.dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = if (isOn) {
                            listOf(Color(0x337A5AF8), Color(0x0CDF71FF), Color.Transparent)
                        } else {
                            listOf(Color(0x04FFFFFF), Color.Transparent)
                        }
                    ),
                    shape = CircleShape
                )
        )

        Box(
            modifier = Modifier
                .size(192.dp)
                .rotate(if (isOn) rotationAngle else 0f)
                .padding(2.dp)
                .border(
                    width = 2.dp,
                    brush = Brush.sweepGradient(
                        colors = listOf(glowColorStart, glowColorEnd, glowColorStart)
                    ),
                    shape = CircleShape
                )
        )

        Box(
            modifier = Modifier
                .offset(x = 3.dp, y = 10.dp)
                .size(156.dp)
                .alpha(shadowAlpha)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x59000000), Color.Transparent)
                    ),
                    shape = CircleShape
                )
        )

        Box(
            modifier = Modifier
                .offset(x = (-3).dp, y = (-8).dp)
                .size(156.dp)
                .alpha(shadowAlpha)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x1FFFFFFF), Color.Transparent)
                    ),
                    shape = CircleShape
                )
        )

        Box(
            modifier = Modifier
                .offset(x = buttonTranslationX, y = buttonTranslationY)
                .scale(buttonScale)
                .size(160.dp)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(btnBgColorStart, btnBgColorEnd)
                    )
                )
                .border(2.dp, btnBorderColor, CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null
                ) {
                    clickTrigger.value++
                    onToggle(!isOn)
                }
        ) {
            if (isOn) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color(0xB3DF71FF), Color.Transparent),
                                    radius = size.width * 0.7f,
                                    center = Offset(x = size.width / 2f, y = size.height)
                                )
                            )
                        }
                )
            }

            if (isOn) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                ) {
                    val width = size.width
                    val height = size.height
                    val particles = listOf(
                        Triple(0.15f, 0.2f, 1.0f),
                        Triple(0.32f, 0.5f, 0.9f),
                        Triple(0.24f, 0.1f, 1.1f),
                        Triple(0.42f, 0.0f, 0.85f),
                        Triple(0.50f, 0.3f, 1.05f),
                        Triple(0.72f, 0.6f, 1.15f),
                        Triple(0.85f, 0.2f, 0.95f),
                        Triple(0.58f, 0.8f, 1.0f),
                        Triple(0.92f, 0.1f, 0.8f),
                        Triple(0.64f, 0.4f, 0.9f)
                    )
                    particles.forEach { (xPercent, delayOffset, durationFactor) ->
                        val p = (rawProgress / durationFactor + delayOffset) % 1.0f
                        val px = width * xPercent
                        val py = height - (p * (height + 20.dp.toPx()))
                        val alpha = if (p < 0.85f) {
                            1.0f - (p / 0.85f) * 0.4f
                        } else {
                            (1.0f - p) / 0.15f
                        }
                        drawCircle(
                            color = Color.White.copy(alpha = alpha.coerceIn(0f, 1f)),
                            radius = 2.dp.toPx(),
                            center = Offset(px, py)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(80.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        if (isOn) {
                            Brush.linearGradient(
                                listOf(Color(0x22FFFFFF), Color(0x06FFFFFF))
                            )
                        } else {
                            Brush.linearGradient(
                                listOf(Color(0x0DFFFFFF), Color(0x05FFFFFF))
                            )
                        }
                    )
                    .border(
                        width = 1.dp,
                        color = if (isOn) Color(0x4DFFFFFF) else Color(0x1AFFFFFF),
                        shape = RoundedCornerShape(18.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = if (isOn) R.drawable.ic_sun else R.drawable.ic_moon),
                    contentDescription = "Power Icon",
                    modifier = Modifier
                        .size(38.dp)
                        .scale(iconPulse),
                    tint = if (isOn) Color(0xFFFFB300) else Color(0xFF5B6E85)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(statusLightColor)
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(insetBevelHeight)
                    .background(Color.White.copy(alpha = 0.08f))
            )
        }
    }
}

@Composable
fun TimerSelectorCard(
    selectedMinutes: Int,
    onSelectMinutes: (Int) -> Unit
) {
    var showCustomDialog by remember { mutableStateOf(false) }
    val presets = listOf(
        0 to "Forever",
        15 to "15m",
        30 to "30m",
        60 to "1h",
        120 to "2h"
    )
    val isCustom = presets.none { it.first == selectedMinutes }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0x0AFFFFFF))
            .border(1.dp, Color(0x12FFFFFF), RoundedCornerShape(24.dp))
            .padding(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TIME UNTIL SLEEP",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.8.sp,
                    color = Color(0xFF8FA3B6)
                )
                Text(
                    text = if (selectedMinutes == 0) "No auto-off" else "${selectedMinutes}m",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF9E7EFE)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { (minutes, label) ->
                    OptionChip(
                        label = label,
                        selected = selectedMinutes == minutes,
                        onClick = { onSelectMinutes(minutes) },
                        modifier = Modifier.weight(1f)
                    )
                }
                OptionChip(
                    label = if (isCustom) "${selectedMinutes}m" else "Custom",
                    selected = isCustom,
                    onClick = { showCustomDialog = true },
                    modifier = Modifier.weight(1.1f)
                )
            }
        }
    }

    if (showCustomDialog) {
        CustomDurationDialog(
            initialMinutes = if (selectedMinutes > 0) selectedMinutes else 45,
            onDismiss = { showCustomDialog = false },
            onConfirm = { minutes ->
                showCustomDialog = false
                onSelectMinutes(minutes)
            }
        )
    }
}

@Composable
fun SleepBehaviorCard(
    mode: KeepAwakeMode,
    onSelectMode: (KeepAwakeMode) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0x0AFFFFFF))
            .border(1.dp, Color(0x12FFFFFF), RoundedCornerShape(24.dp))
            .padding(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "IF SCREEN SLEEPS",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp,
                color = Color(0xFF8FA3B6)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ModeOptionTile(
                    title = "One Time",
                    subtitle = "Turn off if locked",
                    selected = mode == KeepAwakeMode.ONE_TIME,
                    onClick = { onSelectMode(KeepAwakeMode.ONE_TIME) },
                    modifier = Modifier.weight(1f)
                )
                ModeOptionTile(
                    title = "All Time",
                    subtitle = "Re-arm on wake",
                    selected = mode == KeepAwakeMode.ALWAYS,
                    onClick = { onSelectMode(KeepAwakeMode.ALWAYS) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun OptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color(0x337A5AF8) else Color(0x0DFFFFFF))
            .border(
                width = 1.dp,
                color = if (selected) Color(0xFF9E7EFE) else Color(0x1AFFFFFF),
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color(0xFFEAF2FF) else Color(0xFF8FA3B6),
            maxLines = 1
        )
    }
}

@Composable
fun ModeOptionTile(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Color(0x2B7A5AF8) else Color(0x0DFFFFFF))
            .border(
                width = 1.dp,
                color = if (selected) Color(0xFF9E7EFE) else Color(0x1AFFFFFF),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Column {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) Color(0xFFEAF2FF) else Color(0xFF8FA3B6)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = Color(0xFF6B7E96)
            )
        }
    }
}

@Composable
fun CustomDurationDialog(
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var inputText by remember { mutableStateOf(initialMinutes.toString()) }
    val parsed = inputText.toIntOrNull()
    val isValid = parsed != null && parsed in 1..1440

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141720),
        titleContentColor = Color(0xFFEAF2FF),
        textContentColor = Color(0xFF8FA3B6),
        title = {
            Text("Custom Sleep Timer", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Enter duration in minutes (1 – 1440):", fontSize = 13.sp)
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { value ->
                        if (value.all { it.isDigit() } && value.length <= 4) {
                            inputText = value
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    suffix = { Text("min", color = Color(0xFF8FA3B6)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF9E7EFE),
                        unfocusedBorderColor = Color(0x33FFFFFF),
                        focusedTextColor = Color(0xFFEAF2FF),
                        unfocusedTextColor = Color(0xFFEAF2FF)
                    )
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (isValid && parsed != null) onConfirm(parsed) },
                enabled = isValid
            ) {
                Text("Apply", color = if (isValid) Color(0xFF9E7EFE) else Color(0xFF5B6E85))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color(0xFF8FA3B6))
            }
        }
    )
}

@Composable
fun InfoCard(
    isOn: Boolean,
    timeoutMinutes: Int,
    mode: KeepAwakeMode
) {
    val cardBg by animateColorAsState(
        targetValue = if (isOn) Color(0x0FFFFFFF) else Color(0x0AFFFFFF),
        animationSpec = tween(500), label = "cardBg"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(cardBg)
            .border(1.dp, Color(0x12FFFFFF), RoundedCornerShape(24.dp))
            .padding(20.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isOn) Color(0x1FFF9E00) else Color(0x0AFFFFFF)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = if (isOn) R.drawable.ic_sun else R.drawable.ic_lightbulb),
                    contentDescription = "Tips Icon",
                    modifier = Modifier.size(20.dp),
                    tint = if (isOn) Color(0xFFFF9E00) else Color(0xFF8FA3B6)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isOn) "Active Mode Engaged" else "Quick Settings Setup",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isOn) Color(0xFFFFC400) else Color(0xFFEAF2FF)
                )
                Spacer(modifier = Modifier.height(4.dp))
                val activeSummary = buildString {
                    append(
                        if (timeoutMinutes > 0) "Screen stays awake for ${timeoutMinutes}m. "
                        else "Screen is forced ON until you turn it off. "
                    )
                    append(
                        if (mode == KeepAwakeMode.ONE_TIME) "Auto-stops if you lock the screen."
                        else "Stays armed and re-engages on wakeup."
                    )
                }
                Text(
                    text = if (isOn)
                        activeSummary
                    else
                        "Swipe down twice from the top of your screen, tap the Edit (pencil) icon, then find and drag the 'No Sleep' tile into your active Quick Settings panel for instant access.",
                    fontSize = 12.sp,
                    color = Color(0xFF8FA3B6),
                    lineHeight = 18.sp
                )
            }
        }
    }
}

@Composable
fun DeveloperInfo() {
    val uriHandler = LocalUriHandler.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0x07FFFFFF))
            .border(1.dp, Color(0x0CFFFFFF), RoundedCornerShape(24.dp))
            .padding(18.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "ABOUT THE DEVELOPER",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = Color(0xFF5B6E85)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start,
                modifier = Modifier.fillMaxWidth()
            ) {
                Image(
                    painter = painterResource(id = R.drawable.saheermk),
                    contentDescription = "saheermk Logo",
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .border(1.dp, Color(0x3300E5FF), CircleShape),
                    contentScale = ContentScale.Crop
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = "saheermk",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFEAF2FF)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Fullstack Developer & Designer",
                        fontSize = 12.sp,
                        color = Color(0xFF8FA3B6)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                SocialPill(
                    iconId = R.drawable.ic_website,
                    label = "Website",
                    onClick = { uriHandler.openUri("https://saheermk.pages.dev") },
                    modifier = Modifier.weight(1f)
                )
                SocialPill(
                    iconId = R.drawable.ic_linkedin,
                    label = "LinkedIn",
                    onClick = { uriHandler.openUri("https://in.linkedin.com/in/saheermk") },
                    modifier = Modifier.weight(1f)
                )
                SocialPill(
                    iconId = R.drawable.ic_github,
                    label = "GitHub",
                    onClick = { uriHandler.openUri("https://github.com/saheermk/") },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun SocialPill(
    iconId: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val bgAlpha by animateFloatAsState(
        targetValue = if (isPressed) 0.16f else 0.06f,
        animationSpec = tween(200), label = "pillBgAlpha"
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = bgAlpha))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                painter = painterResource(id = iconId),
                contentDescription = label,
                modifier = Modifier.size(15.dp),
                tint = Color(0xFFEAF2FF)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFFEAF2FF)
            )
        }
    }
}

// ─────────────────────────────────────────────
// Theme
// ─────────────────────────────────────────────

@Composable
fun ShutterSwitchTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF00E5FF),
            background = Color(0xFF0A0B0E),
            surface = Color(0xFF141720)
        ),
        content = content
    )
}
