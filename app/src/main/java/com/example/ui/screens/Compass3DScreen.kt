package com.example.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.PrayerCalculator
import com.example.ui.MainUiState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.WarmGoldAccent
import com.example.widget.PinWidgetResult
import com.example.widget.PrayerWidgetUpdater
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun Compass3DScreen(
    state: MainUiState,
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings = state.settings
    val qibla = remember(settings.latitude, settings.longitude) {
        PrayerCalculator.calculateQibla(settings.latitude, settings.longitude)
    }

    var sensorAzimuth by remember { mutableFloatStateOf(0f) }
    var sensorPitch by remember { mutableFloatStateOf(22f) }
    var sensorRoll by remember { mutableFloatStateOf(0f) }
    var hasMagnetometer by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        hasMagnetometer = rotSensor != null || magSensor != null

        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        var hasGravity = false
        var hasGeo = false
        val rotationMatrix = FloatArray(9)
        val orientation = FloatArray(3)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                        SensorManager.getOrientation(rotationMatrix, orientation)
                        val az = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()
                        val pitch = Math.toDegrees(orientation[1].toDouble()).toFloat().coerceIn(-35f, 35f)
                        val roll = Math.toDegrees(orientation[2].toDouble()).toFloat().coerceIn(-25f, 25f)
                        sensorAzimuth = smoothAngle(sensorAzimuth, az)
                        sensorPitch = 20f + (-pitch * 0.45f)
                        sensorRoll = roll * 0.5f
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        System.arraycopy(event.values, 0, gravity, 0, 3)
                        hasGravity = true
                        if (hasGeo && rotSensor == null) {
                            if (SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)) {
                                SensorManager.getOrientation(rotationMatrix, orientation)
                                val az = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()
                                val pitch = Math.toDegrees(orientation[1].toDouble()).toFloat().coerceIn(-35f, 35f)
                                val roll = Math.toDegrees(orientation[2].toDouble()).toFloat().coerceIn(-25f, 25f)
                                sensorAzimuth = smoothAngle(sensorAzimuth, az)
                                sensorPitch = 20f + (-pitch * 0.45f)
                                sensorRoll = roll * 0.5f
                            }
                        }
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                        hasGeo = true
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        if (sensorManager != null) {
            if (rotSensor != null) {
                sensorManager.registerListener(listener, rotSensor, SensorManager.SENSOR_DELAY_UI)
            } else {
                accelSensor?.let { sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
                magSensor?.let { sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
            }
        }

        onDispose {
            sensorManager?.unregisterListener(listener)
        }
    }

    val animatedAzimuth by animateFloatAsState(
        targetValue = sensorAzimuth,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "compass_azimuth"
    )
    val animatedPitch by animateFloatAsState(
        targetValue = sensorPitch,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "compass_pitch"
    )
    val animatedRoll by animateFloatAsState(
        targetValue = sensorRoll,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "compass_roll"
    )

    val qiblaBearing = qibla.bearingDegrees.toFloat()
    val angleDiff = abs(((qiblaBearing - animatedAzimuth + 540f) % 360f) - 180f)
    val isAligned = hasMagnetometer && angleDiff <= 5f

    val accentColor by animateColorAsState(
        targetValue = if (isAligned) Color(0xFF2E9D76) else WarmGoldAccent,
        label = "qibla_aligned_color"
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item(key = "qibla_summary") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LocationOn,
                                    contentDescription = "Город",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = settings.locationName,
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Text(
                                text = "Расстояние до Мекки: ${qibla.distanceKm.roundToInt()} км",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${qiblaBearing.roundToInt()}°",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = cardinalDirectionRu(qiblaBearing),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }

            item(key = "compass_3d_dial") {
                Card(
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    border = BorderStroke(
                        if (isAligned) 2.dp else 1.dp,
                        accentColor.copy(alpha = if (isAligned) 0.9f else 0.35f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("compass_3d_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            color = accentColor.copy(alpha = 0.16f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isAligned) Icons.Filled.Mosque else Icons.Filled.Explore,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = when {
                                        !hasMagnetometer -> "Азимут Киблы: ${qiblaBearing.roundToInt()}°"
                                        isAligned -> "Направление на Каабу поймано"
                                        else -> "Поверните устройство: ${angleDiff.roundToInt()}° до Киблы"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        // 3D Perspective Rotating Astrolabe Dial
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.86f)
                                .aspectRatio(1f)
                                .graphicsLayer {
                                    cameraDistance = 14f * density
                                    rotationX = animatedPitch
                                    rotationY = animatedRoll
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            val ringSurface = MaterialTheme.colorScheme.surface
                            val primaryColor = MaterialTheme.colorScheme.primary
                            val onSurfaceColor = MaterialTheme.colorScheme.onSurface
                            val outlineColor = MaterialTheme.colorScheme.outlineVariant

                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val center = Offset(size.width / 2f, size.height / 2f)
                                val outerR = size.minDimension * 0.47f

                                // 3D extruded base shadow rim
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.35f),
                                            Color.Transparent
                                        ),
                                        center = Offset(center.x, center.y + 18f),
                                        radius = outerR * 1.12f
                                    ),
                                    radius = outerR * 1.1f,
                                    center = Offset(center.x, center.y + 18f)
                                )

                                // Outer metallic bezel
                                drawCircle(
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            accentColor.copy(alpha = 0.9f),
                                            primaryColor.copy(alpha = 0.85f),
                                            accentColor.copy(alpha = 0.65f)
                                        )
                                    ),
                                    radius = outerR,
                                    center = center
                                )

                                // Inner dial disc
                                drawCircle(
                                    color = ringSurface,
                                    radius = outerR * 0.91f,
                                    center = center
                                )

                                // Rotating compass rose & degree ticks
                                rotate(degrees = -animatedAzimuth, pivot = center) {
                                    for (deg in 0 until 360 step 10) {
                                        val isMajor = deg % 90 == 0
                                        val isMid = deg % 30 == 0
                                        val tickLen = when {
                                            isMajor -> 24f
                                            isMid -> 16f
                                            else -> 9f
                                        }
                                        val rad = Math.toRadians(deg.toDouble() - 90.0)
                                        val r1 = outerR * 0.88f
                                        val r2 = r1 - tickLen
                                        drawLine(
                                            color = if (deg == 0) Color(0xFFD94A38)
                                            else if (isMajor) accentColor
                                            else outlineColor,
                                            start = Offset(
                                                center.x + (r1 * cos(rad)).toFloat(),
                                                center.y + (r1 * sin(rad)).toFloat()
                                            ),
                                            end = Offset(
                                                center.x + (r2 * cos(rad)).toFloat(),
                                                center.y + (r2 * sin(rad)).toFloat()
                                            ),
                                            strokeWidth = if (isMajor) 4f else 2f,
                                            cap = StrokeCap.Round
                                        )
                                    }

                                    // Inner geometric octagram
                                    drawCircle(
                                        color = outlineColor.copy(alpha = 0.45f),
                                        radius = outerR * 0.56f,
                                        center = center,
                                        style = Stroke(width = 2f)
                                    )
                                }

                                // 3D-faceted Qibla Needle pointing toward Mecca bearing
                                rotate(degrees = qiblaBearing - animatedAzimuth, pivot = center) {
                                    drawFacetedNeedle(
                                        center = center,
                                        length = outerR * 0.76f,
                                        goldLight = accentColor,
                                        goldDark = primaryColor,
                                        tailColor = onSurfaceColor.copy(alpha = 0.35f)
                                    )
                                }

                                // Center cap
                                drawCircle(
                                    color = accentColor,
                                    radius = 14f,
                                    center = center
                                )
                                drawCircle(
                                    color = ringSurface,
                                    radius = 6f,
                                    center = center
                                )
                            }
                        }

                        if (!hasMagnetometer) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "Магнитометр на этом устройстве/эмуляторе недоступен. Показан точный расчётный азимут Киблы относительно севера.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Держите телефон горизонтально. Золотая стрелка указывает в сторону Каабы.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }

                        Spacer(modifier = Modifier.height(2.dp))
                    }
                }
            }

            item(key = "pin_compass_widget") {
                OutlinedButton(
                    onClick = {
                        val res = PrayerWidgetUpdater.requestPinCompassWidget(context)
                        if (res == PinWidgetResult.LAUNCHED) {
                            onShowMessage("Запрос на добавление виджета компаса отправлен")
                        } else {
                            onShowMessage("Удерживайте пустое место на экране и выберите «Компас Киблы (Safa+)»")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("compass_pin_widget_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Widgets,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Добавить виджет компаса на рабочий стол")
                }
            }
        }
    }
}

private fun DrawScope.drawFacetedNeedle(
    center: Offset,
    length: Float,
    goldLight: Color,
    goldDark: Color,
    tailColor: Color
) {
    val tip = Offset(center.x, center.y - length)
    val left = Offset(center.x - 16f, center.y)
    val right = Offset(center.x + 16f, center.y)
    val tail = Offset(center.x, center.y + length * 0.55f)

    // Left facet (bright gold)
    val leftFacet = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(left.x, left.y)
        lineTo(center.x, center.y)
        close()
    }
    drawPath(leftFacet, color = goldLight)

    // Right facet (shaded 3D depth)
    val rightFacet = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(right.x, right.y)
        lineTo(center.x, center.y)
        close()
    }
    drawPath(rightFacet, color = goldDark)

    // Tail counter-needle
    val tailPath = Path().apply {
        moveTo(tail.x, tail.y)
        lineTo(left.x, left.y)
        lineTo(right.x, right.y)
        close()
    }
    drawPath(tailPath, color = tailColor)
}

private fun smoothAngle(current: Float, target: Float): Float {
    val diff = ((target - current + 540f) % 360f) - 180f
    return (current + diff * 0.25f + 360f) % 360f
}

private fun cardinalDirectionRu(degrees: Float): String {
    val dirs = arrayOf("С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ")
    val idx = (((degrees + 22.5f) % 360f) / 45f).toInt().coerceIn(0, 7)
    return dirs[idx]
}
