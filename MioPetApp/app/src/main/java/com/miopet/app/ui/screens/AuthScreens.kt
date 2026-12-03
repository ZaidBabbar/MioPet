package com.miopet.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miopet.app.ui.AppViewModel
import com.miopet.app.ui.Banner
import com.miopet.app.ui.Field
import com.miopet.app.ui.MioColors
import com.miopet.app.ui.PrimaryButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

private val heroBrush get() = Brush.verticalGradient(listOf(MioColors.Green, MioColors.GreenDark))

/** Paw print drawn with the Canvas (four toes and a pad). */
@Composable
fun PawIcon(modifier: Modifier = Modifier, tint: Color = MioColors.Green) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        fun oval(cx: Float, cy: Float, rw: Float, rh: Float) =
            drawOval(tint, Offset(cx * w - rw * w, cy * h - rh * h), Size(rw * 2 * w, rh * 2 * h))
        oval(0.18f, 0.42f, 0.09f, 0.12f)
        oval(0.38f, 0.24f, 0.09f, 0.13f)
        oval(0.62f, 0.24f, 0.09f, 0.13f)
        oval(0.82f, 0.42f, 0.09f, 0.12f)
        oval(0.50f, 0.70f, 0.24f, 0.19f)
    }
}

/** Paws that float up and fade, used as a soft animated background. */
@Composable
fun FloatingPaws(modifier: Modifier = Modifier, tint: Color = Color.White) {
    val t = rememberInfiniteTransition(label = "paws")
    val phase by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
        label = "phase"
    )
    val spec = listOf(
        Triple(0.10f, 0.00f, 38.dp), Triple(0.78f, 0.30f, 54.dp), Triple(0.42f, 0.55f, 32.dp),
        Triple(0.90f, 0.80f, 42.dp), Triple(0.22f, 0.45f, 48.dp), Triple(0.60f, 0.12f, 30.dp)
    )
    BoxWithConstraints(modifier) {
        val wPx = constraints.maxWidth
        val hPx = constraints.maxHeight
        spec.forEach { (xf, off, size) ->
            PawIcon(
                Modifier
                    .size(size)
                    .offset {
                        val p = (phase + off) % 1f
                        IntOffset((wPx * xf).toInt(), (hPx * (1f - p)).toInt())
                    }
                    .graphicsLayer {
                        val p = (phase + off) % 1f
                        alpha = (sin(p * PI).toFloat() * 0.35f).coerceAtLeast(0f)
                        rotationZ = 20f * (p - 0.5f)
                    },
                tint
            )
        }
    }
}

@Composable
fun SplashScreen(onDone: () -> Unit) {
    val scale = remember { Animatable(0.3f) }
    val logoAlpha = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { logoAlpha.animateTo(1f, tween(500)) }
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
        textAlpha.animateTo(1f, tween(500))
        delay(600)
        onDone()
    }
    Box(Modifier.fillMaxSize().background(heroBrush), contentAlignment = Alignment.Center) {
        FloatingPaws(Modifier.fillMaxSize())
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(120.dp).scale(scale.value).alpha(logoAlpha.value).clip(CircleShape).background(Color.White),
                contentAlignment = Alignment.Center
            ) { PawIcon(Modifier.size(68.dp), MioColors.Green) }
            Spacer(Modifier.height(20.dp))
            Text("MioPet", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold, modifier = Modifier.alpha(textAlpha.value))
            Text("Smart care for cats and dogs", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, modifier = Modifier.alpha(textAlpha.value))
        }
    }
}

/** Cat and dog that bob and wiggle, with hearts rising between them. */
@Composable
private fun HeroAnimation(modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "hero")
    val bob by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")
    val wag by t.animateFloat(-10f, 10f, infiniteRepeatable(tween(450, easing = LinearEasing), RepeatMode.Reverse), label = "wag")
    val heart by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "heart")
    Box(modifier) {
        FloatingPaws(Modifier.fillMaxSize())
        Text(
            "🐶", fontSize = 84.sp,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 48.dp, top = 20.dp)
                .graphicsLayer { translationY = -18f * bob; rotationZ = wag * 0.6f }
        )
        Text(
            "🐱", fontSize = 84.sp,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 48.dp, top = 20.dp)
                .graphicsLayer { translationY = -18f * (1f - bob); rotationZ = -wag * 0.4f }
        )
        Text(
            "❤️", fontSize = 26.sp,
            modifier = Modifier.align(Alignment.Center).padding(top = 30.dp)
                .graphicsLayer { translationY = -170f * heart; alpha = 1f - heart; scaleX = 0.6f + heart * 0.6f; scaleY = 0.6f + heart * 0.6f }
        )
        Text(
            "MioPet", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 12.dp)
        )
    }
}

@Composable
fun AuthScreen(vm: AppViewModel) {
    var mode by rememberSaveable { mutableStateOf(0) } // 0 = log in, 1 = create account, 2 = forgot password
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var showPw by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { show = true }

    fun validate(): String? {
        if (mode == 1 && name.isBlank()) return "Please enter your name."
        if (!email.contains("@") || !email.contains(".")) return "Please enter a valid email address."
        if (mode != 2 && password.length < 6) return "Password must be at least 6 characters."
        return null
    }

    fun submit() {
        error = null
        info = null
        validate()?.let { error = it; return }
        loading = true
        val done: (String?) -> Unit = { err ->
            loading = false
            if (err != null) error = err
            else if (mode == 2) {
                info = "Password reset email sent. Check your inbox."
                mode = 0
            }
        }
        when (mode) {
            0 -> vm.signIn(email, password, done)
            1 -> vm.register(name, email, password, done)
            else -> vm.resetPassword(email, done)
        }
    }

    Column(Modifier.fillMaxSize().background(heroBrush)) {
        HeroAnimation(Modifier.fillMaxWidth().height(230.dp))
        AnimatedVisibility(
            visible = show,
            modifier = Modifier.weight(1f),
            enter = slideInVertically(tween(700, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(700))
        ) {
            Surface(shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp), color = Color.White, modifier = Modifier.fillMaxSize()) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
                    Text(
                        when (mode) {
                            0 -> "Welcome back"
                            1 -> "Create your account"
                            else -> "Reset password"
                        },
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        when (mode) {
                            0 -> "Log in to keep caring for your pets."
                            1 -> "Track your pet's routine and spot changes early."
                            else -> "We will email you a link to choose a new password."
                        },
                        color = MioColors.Muted, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
                    )
                    Stagger(0, mode) { if (mode == 1) Field(name, { name = it }, "Your name", modifier = Modifier.padding(bottom = 8.dp)) }
                    Stagger(1, mode) { Field(email, { email = it }, "Email", keyboard = KeyboardType.Email, modifier = Modifier.padding(bottom = 8.dp)) }
                    if (mode != 2) {
                        Stagger(2, mode) {
                            Box {
                                Field(password, { password = it }, "Password", password = true, showPassword = showPw, keyboard = KeyboardType.Password)
                                IconButton(onClick = { showPw = !showPw }, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp, bottom = 0.dp)) {
                                    Icon(if (showPw) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = "Show or hide password")
                                }
                            }
                        }
                    }
                    error?.let { Banner(it, MioColors.Pink, MioColors.PinkDark, Modifier.padding(top = 8.dp)) }
                    info?.let { Banner(it, MioColors.Mint, MioColors.GreenDark, Modifier.padding(top = 8.dp)) }
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton(
                        when (mode) {
                            0 -> "Log in"
                            1 -> "Create account"
                            else -> "Send reset link"
                        },
                        onClick = { submit() }, loading = loading
                    )
                    Spacer(Modifier.height(12.dp))
                    if (mode == 0) {
                        Text(
                            "Forgot password?", color = MioColors.GreenDark, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.fillMaxWidth().clickable { mode = 2; error = null; info = null }.padding(8.dp), textAlign = TextAlign.Center
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (mode == 1) "Already have an account?" else if (mode == 2) "Remembered it?" else "New to MioPet?", color = MioColors.Muted)
                        Text(
                            if (mode == 0) " Create account" else " Log in", color = MioColors.GreenDark, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { mode = if (mode == 0) 1 else 0; error = null; info = null }.padding(8.dp)
                        )
                    }
                }
            }
        }
    }
}

/** Fades and slides a field in with a small delay per index, replaying whenever [key] changes. */
@Composable
private fun Stagger(index: Int, key: Any, content: @Composable () -> Unit) {
    val a = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        delay(120L * index)
        a.animateTo(1f, tween(450))
    }
    Box(Modifier.graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 40f }) { content() }
}

/** Shown for a moment after logging in: a ring and check mark that draw themselves. */
@Composable
fun WelcomeOverlay(name: String) {
    val ring = remember { Animatable(0f) }
    val check = remember { Animatable(0f) }
    val pop = remember { Animatable(0.6f) }
    val textA = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy)) }
        ring.animateTo(1f, tween(500, easing = FastOutSlowInEasing))
        check.animateTo(1f, tween(350))
        textA.animateTo(1f, tween(300))
    }
    Box(Modifier.fillMaxSize().background(heroBrush), contentAlignment = Alignment.Center) {
        FloatingPaws(Modifier.fillMaxSize())
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(130.dp).scale(pop.value)) {
                val stroke = 10f
                drawCircle(Color.White.copy(alpha = 0.2f), radius = size.minDimension / 2f)
                drawArc(
                    Color.White, startAngle = -90f, sweepAngle = 360f * ring.value, useCenter = false,
                    topLeft = Offset(stroke, stroke), size = Size(size.width - 2 * stroke, size.height - 2 * stroke),
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
                val p1 = Offset(size.width * 0.30f, size.height * 0.52f)
                val p2 = Offset(size.width * 0.45f, size.height * 0.66f)
                val p3 = Offset(size.width * 0.72f, size.height * 0.36f)
                val c = check.value
                val firstEnd = if (c < 0.4f) p1 + (p2 - p1) * (c / 0.4f) else p2
                drawLine(Color.White, p1, firstEnd, strokeWidth = 12f, cap = StrokeCap.Round)
                if (c > 0.4f) drawLine(Color.White, p2, p2 + (p3 - p2) * ((c - 0.4f) / 0.6f), strokeWidth = 12f, cap = StrokeCap.Round)
            }
            Spacer(Modifier.height(20.dp))
            Text("Welcome, $name!", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.alpha(textA.value))
            Text("Let's take care of your pets", color = Color.White.copy(alpha = 0.85f), modifier = Modifier.alpha(textA.value))
        }
    }
}

/** Shown when app/google-services.json is missing. */
@Composable
fun SetupScreen() {
    Column(Modifier.fillMaxSize().background(MioColors.Mint).statusBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        PawIcon(Modifier.size(56.dp))
        Spacer(Modifier.height(12.dp))
        Text("Firebase setup needed", style = MaterialTheme.typography.headlineMedium)
        Text(
            "MioPet stores your pets and records in your own free Firebase project. The file app/google-services.json was not found when this app was built.",
            color = MioColors.Muted, modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
        )
        listOf(
            "Open console.firebase.google.com and create a project (the free Spark plan is enough).",
            "Add an Android app with the package name com.miopet.app and download google-services.json.",
            "Copy google-services.json into the project's app/ folder.",
            "In Firebase: Authentication > Sign-in method > enable Email/Password.",
            "In Firebase: Firestore Database > Create database, then paste firestore.rules from the project root into the Rules tab and Publish.",
            "In Android Studio run File > Sync Project with Gradle Files, then build and run again."
        ).forEachIndexed { i, s ->
            Row(Modifier.padding(vertical = 6.dp)) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(MioColors.Green), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Spacer(Modifier.size(10.dp))
                Text(s, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(12.dp))
        Banner("The README in the project folder has the same steps with more detail.", MioColors.Yellow, MioColors.Ink)
    }
}
