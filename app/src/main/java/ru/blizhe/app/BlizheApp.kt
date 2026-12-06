package ru.blizhe.app

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private fun formatKm(value: Double?): String {
    if (value == null) return "—"
    return when {
        value < 0.1 -> String.format(Locale("ru"), "%.2f км", value)
        value < 10.0 -> String.format(Locale("ru"), "%.1f км", value)
        else -> "${value.roundToInt()} км"
    }
}

@Composable
fun BlizheApp(vm: AppViewModel) {
    BackHandler(enabled = vm.sheet != null || vm.showBack) {
        if (vm.sheet != null) vm.closeSheet() else vm.back()
    }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(vm.me?.userId) {
        if (vm.me == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                if (hasLocationPermission(context)) {
                    val place = deviceLocation(context)
                    if (place != null) vm.updateLocation(place.first, place.second)
                }
                delay(45_000)
            }
        }
    }
    LaunchedEffect(vm.notice) {
        if (vm.notice != null) {
            delay(2200)
            vm.consumeNotice()
        }
    }
    LaunchedEffect(vm.screen, vm.chatId) {
        if (vm.screen != Screen.Chat && vm.screen != Screen.Chats) return@LaunchedEffect
        while (true) {
            delay(1000)
            if (vm.screen == Screen.Chat) vm.refreshChat() else vm.refreshChats()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.White)
            .systemBarsPadding()
            .imePadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            if (vm.restoring) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Входим...", color = Pink.ink, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                }
            } else {
            Header(title(vm.screen), vm.showBack, vm::back)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (vm.screen) {
                    Screen.Auth -> AuthScreen(vm)
                    Screen.Home -> HomeScreen(vm)
                    Screen.Feed -> FeedScreen(vm)
                    Screen.Profile -> ProfileScreen(vm)
                    Screen.Chats -> ChatsScreen(vm)
                    Screen.Chat -> ChatScreen(vm)
                    Screen.Me -> MeScreen(vm)
                    Screen.Blocked -> BlockedScreen(vm)
                }
            }
            if (vm.screen == Screen.Chat) Composer(vm)
            TabBar(vm)
            }
        }
        vm.notice?.let { text ->
            Text(
                text,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 92.dp, start = 24.dp, end = 24.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Pink.ink)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
        vm.sheet?.let { SafetySheet(it, vm) }
    }
}

private fun title(screen: Screen) = when (screen) {
    Screen.Chats, Screen.Chat -> "Трогательные\nбеседы"
    Screen.Me -> "Мы найдем общий\nязык"
    Screen.Blocked -> "Заблокированные"
    else -> "Ближе, чем кажется"
}

@Composable
private fun Header(title: String, showBack: Boolean, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 18.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (showBack) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Назад", tint = Pink.accent)
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
        Icon(Icons.Outlined.FavoriteBorder, null, tint = Pink.ink, modifier = Modifier.padding(top = 10.dp).size(28.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, color = Pink.ink, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 26.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun TabBar(vm: AppViewModel) {
    val search = vm.screen == Screen.Home || vm.screen == Screen.Feed || vm.screen == Screen.Profile
    val chats = vm.screen == Screen.Chats || vm.screen == Screen.Chat
    val me = vm.screen == Screen.Me || vm.screen == Screen.Blocked
    Row(
        Modifier
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .fillMaxWidth()
            .height(62.dp)
            .border(1.5.dp, Pink.soft, RoundedCornerShape(22.dp))
            .padding(6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TabIcon(Icons.Outlined.ChatBubbleOutline, "Чаты", chats, vm::tabChats)
        TabIcon(Icons.Outlined.Search, "Поиск", search, vm::tabSearch)
        TabIcon(Icons.Outlined.Person, "Профиль", me, vm::tabMe)
    }
}

@Composable
private fun TabIcon(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(width = 72.dp, height = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.5.dp, if (active) Pink.soft else Color.Transparent, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (active) Pink.accent else Pink.lineStrong, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun PinkButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Pink.accent,
            contentColor = Color.White,
            disabledContainerColor = Pink.accent.copy(alpha = 0.55f),
            disabledContentColor = Color.White,
        ),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
    ) {
        Text(text, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
    }
}

@Composable
private fun GhostButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Pink.ink),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, Pink.line),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
    ) {
        Text(text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
    }
}

@Composable
private fun PinkField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    singleLine: Boolean = true,
    keyboard: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, color = Pink.placeholder, fontWeight = FontWeight.SemiBold) },
        singleLine = singleLine,
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        shape = RoundedCornerShape(14.dp),
        textStyle = androidx.compose.ui.text.TextStyle(color = Pink.ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, textAlign = if (singleLine) TextAlign.Start else TextAlign.Start),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Pink.accent,
            unfocusedBorderColor = Pink.line,
            cursorColor = Pink.accent,
            focusedTextColor = Pink.ink,
            unfocusedTextColor = Pink.ink,
        ),
    )
}

@Composable
private fun UserAvatar(person: Person, size: Dp, modifier: Modifier = Modifier) {
    if (person.photoUrl == null) {
        DrawnAvatar(person.avatar, size, modifier)
        return
    }
    var image by remember(person.photoUrl) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(person.photoUrl) {
        image = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            loadPhoto(person.photoUrl)
        }
    }
    val loaded = image
    if (loaded == null) {
        DrawnAvatar(person.avatar, size, modifier)
    } else {
        androidx.compose.foundation.Image(
            bitmap = loaded,
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = modifier.size(size).clip(CircleShape),
        )
    }
}

private fun loadPhoto(url: String): androidx.compose.ui.graphics.ImageBitmap? {
    return try {
        val connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        connection.inputStream.use { stream ->
            android.graphics.BitmapFactory.decodeStream(stream)?.asImageBitmap()
        }
    } catch (_: Exception) {
        null
    }
}

@Composable
private fun DrawnAvatar(look: Look, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size).clip(CircleShape)) {
        val w = this.size.width
        drawRect(Color(look.bg))
        drawOval(Color(look.shirt), topLeft = Offset(w * 0.12f, w * 0.72f), size = Size(w * 0.76f, w * 0.42f))
        if (look.female) {
            drawCircle(Color(look.hair), radius = w * 0.30f, center = Offset(w * 0.5f, w * 0.40f))
            drawCircle(Color(look.skin), radius = w * 0.22f, center = Offset(w * 0.5f, w * 0.50f))
            drawArc(
                Color(look.hair),
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = true,
                topLeft = Offset(w * 0.28f, w * 0.26f),
                size = Size(w * 0.44f, w * 0.30f),
            )
        } else {
            drawCircle(Color(look.hair), radius = w * 0.24f, center = Offset(w * 0.5f, w * 0.40f))
            drawCircle(Color(look.skin), radius = w * 0.21f, center = Offset(w * 0.5f, w * 0.50f))
            drawArc(
                Color(look.hair),
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = true,
                topLeft = Offset(w * 0.30f, w * 0.30f),
                size = Size(w * 0.40f, w * 0.22f),
            )
        }
        drawCircle(Color(0xFF3A2428), radius = w * 0.02f, center = Offset(w * 0.42f, w * 0.50f))
        drawCircle(Color(0xFF3A2428), radius = w * 0.02f, center = Offset(w * 0.58f, w * 0.50f))
        drawArc(
            Color(0xFFC46A78),
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(w * 0.42f, w * 0.54f),
            size = Size(w * 0.16f, w * 0.10f),
            style = Stroke(width = w * 0.015f, cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun Globe(modifier: Modifier = Modifier) {
    Canvas(modifier.aspectRatio(1f)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension / 2f
        val stroke = Stroke(width = r * 0.025f, cap = StrokeCap.Round)
        drawCircle(color = Pink.line, radius = r * 0.98f, center = c, style = stroke)
        drawArc(Pink.line, 210f, 120f, false, Offset(c.x - r * 0.95f, c.y - r * 0.72f), Size(r * 0.9f, r * 1.15f), style = stroke)
        drawArc(Pink.line, 250f, 70f, false, Offset(c.x - r * 0.55f, c.y - r * 0.05f), Size(r * 0.55f, r * 0.95f), style = stroke)
        drawArc(Pink.line, 200f, 140f, false, Offset(c.x - r * 0.15f, c.y - r * 0.78f), Size(r * 1.05f, r * 0.7f), style = stroke)
        drawArc(Pink.line, 20f, 130f, false, Offset(c.x - r * 0.05f, c.y - r * 0.25f), Size(r * 0.85f, r * 1.05f), style = stroke)
        drawArc(Pink.line, 200f, 80f, false, Offset(c.x + r * 0.28f, c.y + r * 0.18f), Size(r * 0.42f, r * 0.32f), style = stroke)
    }
}

@Composable
private fun BanButton(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(36.dp).border(1.5.dp, Pink.line, CircleShape)) {
        Icon(Icons.Outlined.Block, "Жалоба или блокировка", tint = Pink.accent, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun AuthScreen(vm: AppViewModel) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Globe(Modifier.fillMaxWidth(0.88f))
        Column(Modifier.fillMaxWidth(0.78f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PinkField(email, { email = it }, "mail", keyboard = KeyboardType.Email)
            PinkField(password, { password = it }, "pass", password = true, keyboard = KeyboardType.Password)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                PinkButton("Sign in", Modifier.weight(1f)) { vm.login(email, password) }
                PinkButton("Sign up", Modifier.weight(1f)) { vm.register(email, password) }
            }
            Text(
                ApiConfig.baseUrl,
                color = Pink.muted,
                fontSize = 12.sp,
            )
            Text(
                "Демо: demo@mail.ru / 123456",
                color = Pink.muted,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier.clickable {
                    email = "demo@mail.ru"
                    password = "123456"
                    vm.login("demo@mail.ru", "123456")
                },
            )
        }
        if (vm.awaitingCode) {
            CodeDialog(vm)
        }
    }
}

@Composable
private fun CodeDialog(vm: AppViewModel) {
    var code by remember { mutableStateOf("") }
    Box(
        Modifier.fillMaxSize().background(Color(0x474A1830)).clickable { vm.cancelCode() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(horizontal = 28.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color.White)
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {}
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Введите код для проверки", color = Pink.ink, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, textAlign = TextAlign.Center)
            PinkField(
                code,
                { code = it.filter(Char::isDigit).take(4) },
                "код",
                keyboard = KeyboardType.Number,
            )
            PinkButton("Подтвердить", Modifier.fillMaxWidth(), enabled = !vm.busy) { vm.confirmCode(code) }
            GhostButton("Отмена") { vm.cancelCode() }
        }
    }
}

@Composable
private fun HomeScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var locating by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) {
            scope.launch { searchHere(context, vm) { locating = it } }
        } else {
            vm.notify("Разрешите геолокацию: без неё расстояние неизвестно")
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Globe(Modifier.fillMaxWidth(0.88f).offset(y = (-28).dp))
        PinkButton(
            if (locating || vm.busy) "Ищем..." else "Найти",
            Modifier.offset(y = 118.dp).width(210.dp),
            enabled = !locating && !vm.busy,
            onClick = {
                if (hasLocationPermission(context)) {
                    scope.launch { searchHere(context, vm) { locating = it } }
                } else {
                    permission.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        ),
                    )
                }
            },
        )
    }
}

private suspend fun searchHere(context: android.content.Context, vm: AppViewModel, locating: (Boolean) -> Unit) {
    locating(true)
    val place = deviceLocation(context, fast = true)
    locating(false)
    if (place == null) vm.notify("Не удалось определить местоположение. Включите GPS")
    else vm.find(place.first, place.second)
}

@Composable
private fun FeedScreen(vm: AppViewModel) {
    Box(Modifier.fillMaxSize()) {
        Globe(Modifier.align(Alignment.Center).fillMaxWidth(0.72f).alpha(0.28f))
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (vm.feed.isEmpty()) {
                    Text("Рядом пока никого нет", color = Pink.muted, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 32.dp).fillMaxWidth(), textAlign = TextAlign.Center)
                }
                vm.feed.forEach { person ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.5.dp, Pink.lineStrong, RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.94f))
                            .clickable { vm.openProfile(person.userId) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        UserAvatar(person, 42.dp)
                        Text(person.name, color = Pink.accent, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                        Text(formatKm(person.distanceKm), color = Pink.accent, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            PinkButton("Далее", Modifier.padding(vertical = 10.dp).width(210.dp).align(Alignment.CenterHorizontally), onClick = vm::nextPage)
        }
    }
}

@Composable
private fun ProfileScreen(vm: AppViewModel) {
    val person = vm.profile ?: return
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Box(Modifier.padding(top = 84.dp).fillMaxWidth()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, Pink.lineStrong, RoundedCornerShape(22.dp))
                    .padding(start = 16.dp, end = 16.dp, top = 92.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(person.name, color = Pink.accent, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    person.bio.ifBlank { "Пока ничего не написал" },
                    color = Pink.bio,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp).heightIn(max = 150.dp),
                )
                Spacer(Modifier.height(16.dp))
                PinkButton("Chat!", Modifier.width(210.dp), onClick = vm::startChat)
            }
            UserAvatar(
                person,
                156.dp,
                Modifier.align(Alignment.TopCenter).offset(y = (-78).dp).border(6.dp, Color.White, CircleShape),
            )
            Box(Modifier.align(Alignment.TopEnd).padding(12.dp)) {
                BanButton { vm.openSafety(person.userId, person.name) }
            }
        }
    }
}

@Composable
private fun ChatsScreen(vm: AppViewModel) {
    Box(
        Modifier
            .padding(horizontal = 18.dp, vertical = 8.dp)
            .fillMaxSize()
            .border(1.5.dp, Pink.lineStrong, RoundedCornerShape(22.dp)),
    ) {
        Globe(Modifier.align(Alignment.Center).fillMaxWidth(0.75f).alpha(0.28f))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (vm.chats.isEmpty()) {
                Text("Пока нет диалогов. Найдите кого-нибудь рядом.", color = Pink.muted, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(24.dp).fillMaxWidth())
            }
            vm.chats.forEach { chat ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.5.dp, Pink.lineStrong, RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .clickable { vm.openDialog(chat.chatId) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    UserAvatar(chat.peer, 42.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(chat.peer.name, color = Pink.accent, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(chat.lastText, color = Pink.muted, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    BanButton { vm.openSafety(chat.peer.userId, chat.peer.name) }
                }
            }
        }
    }
}

@Composable
private fun ChatScreen(vm: AppViewModel) {
    val person = vm.profile
    val scroll = rememberScrollState()
    LaunchedEffect(vm.messages.size) { scroll.scrollTo(scroll.maxValue) }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 6.dp)) {
        if (person != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatar(person, 42.dp)
                Spacer(Modifier.width(10.dp))
                Text(person.name, color = Pink.accent, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.weight(1f))
                BanButton { vm.openSafety(person.userId, person.name) }
            }
            Spacer(Modifier.height(8.dp))
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .border(1.5.dp, Pink.lineStrong, RoundedCornerShape(22.dp)),
        ) {
            Globe(Modifier.align(Alignment.Center).fillMaxWidth(0.72f).alpha(0.28f))
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(12.dp)) {
                if (vm.messages.isEmpty()) {
                    Text("Напишите первое сообщение", color = Pink.muted, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                }
                vm.messages.forEachIndexed { index, message ->
                    val mine = message.senderId == vm.me?.userId
                    val previous = vm.messages.getOrNull(index - 1)
                    if (previous == null || !sameDay(previous.sentAt, message.sentAt)) {
                        Text(
                            formatDay(message.sentAt),
                            color = Pink.muted,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp),
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
                    ) {
                        Column(
                            Modifier
                                .widthIn(max = 280.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (mine) Pink.accent else Color.White)
                                .border(
                                    if (mine) 0.dp else 1.5.dp,
                                    Pink.line,
                                    RoundedCornerShape(18.dp),
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                message.text,
                                color = if (mine) Color.White else Pink.ink,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                message.time,
                                color = if (mine) Color.White.copy(alpha = 0.85f) else Pink.muted,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                modifier = Modifier.align(Alignment.End).padding(top = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun sameDay(first: Long, second: Long): Boolean {
    return localDate(first) == localDate(second)
}

private fun formatDay(sentAt: Long): String {
    val date = localDate(sentAt)
    val pattern = if (date.year == LocalDate.now().year) "d MMMM" else "d MMMM yyyy"
    return date.format(DateTimeFormatter.ofPattern(pattern, Locale("ru")))
}

private fun localDate(sentAt: Long): LocalDate {
    return Instant.ofEpochMilli(sentAt).atZone(ZoneId.systemDefault()).toLocalDate()
}

@Composable
private fun Composer(vm: AppViewModel) {
    var text by remember { mutableStateOf("") }
    Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        PinkField(text, { text = it }, "Сообщение", Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        IconButton(
            onClick = {
                val value = text
                text = ""
                vm.send(value)
            },
            modifier = Modifier.size(48.dp).border(1.5.dp, Pink.line, RoundedCornerShape(14.dp)),
        ) {
            Icon(Icons.AutoMirrored.Outlined.Send, "Отправить", tint = Pink.accent)
        }
    }
}

@Composable
private fun MeScreen(vm: AppViewModel) {
    val person = vm.me ?: return
    var name by remember(person.userId, person.name) { mutableStateOf(person.name) }
    var age by remember(person.userId, person.age) { mutableStateOf(person.age.toString()) }
    var bio by remember(person.userId, person.bio) { mutableStateOf(person.bio) }
    val focus = remember { FocusRequester() }
    var picking by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
            val source = android.graphics.BitmapFactory.decodeStream(stream) ?: return@use null
            val side = minOf(source.width, source.height)
            val cropped = android.graphics.Bitmap.createBitmap(source, (source.width - side) / 2, (source.height - side) / 2, side, side)
            val scaled = android.graphics.Bitmap.createScaledBitmap(cropped, 512, 512, true)
            java.io.ByteArrayOutputStream().also { scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, it) }.toByteArray()
        }
        if (bytes != null) {
            vm.uploadPhoto(bytes)
            picking = false
        } else {
            vm.notify("Не удалось прочитать фото")
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Box(Modifier.padding(top = 84.dp).fillMaxWidth()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, Pink.lineStrong, RoundedCornerShape(22.dp))
                    .padding(start = 16.dp, end = 16.dp, top = 92.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PinkField(name, { name = it }, "Имя", Modifier.focusRequester(focus))
                PinkField(age, { age = it.filter(Char::isDigit).take(2) }, "Возраст", Modifier.width(140.dp), keyboard = KeyboardType.Number)
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it.take(300) },
                    modifier = Modifier.fillMaxWidth().height(130.dp),
                    placeholder = { Text("Коротко о себе", color = Pink.placeholder, fontWeight = FontWeight.SemiBold) },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Pink.accent,
                        unfocusedBorderColor = Pink.line,
                        cursorColor = Pink.accent,
                        focusedTextColor = Pink.ink,
                        unfocusedTextColor = Pink.ink,
                    ),
                )
                PinkButton("Save", Modifier.width(210.dp)) { vm.saveMe(name, age.toIntOrNull() ?: 0, bio) }
            }
            UserAvatar(
                person,
                156.dp,
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-78).dp)
                    .border(6.dp, Color.White, CircleShape)
                    .clickable { picking = true },
            )
            IconButton(
                onClick = { focus.requestFocus() },
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).size(36.dp).border(1.5.dp, Pink.line, RoundedCornerShape(12.dp)),
            ) {
                Icon(Icons.Outlined.Edit, "Редактировать имя", tint = Pink.accent)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
            Text("Заблокированные", color = Pink.muted, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(onClick = vm::openBlocked).padding(8.dp))
            Text("Выйти", color = Pink.muted, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(onClick = vm::logout).padding(8.dp))
        }
    }
    if (picking) {
        AvatarPicker(
            onPhoto = { gallery.launch("image/*") },
            onPreset = { id ->
                vm.setAvatarPreset(id)
                picking = false
            },
            onClose = { picking = false },
        )
    }
}

@Composable
private fun AvatarPicker(onPhoto: () -> Unit, onPreset: (String) -> Unit, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0x474A1830)).clickable(onClick = onClose)) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(Color.White)
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {}
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Аватар", color = Pink.ink, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            PinkButton("Загрузить фото", Modifier.fillMaxWidth(), onClick = onPhoto)
            Text("Женские", color = Pink.muted, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AvatarCatalog.female.forEach { preset ->
                    DrawnAvatar(preset.look, 64.dp, Modifier.clickable { onPreset(preset.id) })
                }
            }
            Text("Мужские", color = Pink.muted, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AvatarCatalog.male.forEach { preset ->
                    DrawnAvatar(preset.look, 64.dp, Modifier.clickable { onPreset(preset.id) })
                }
            }
            GhostButton("Отмена", onClose)
        }
    }
}

@Composable
private fun BlockedScreen(vm: AppViewModel) {
    val people = vm.blocked
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (people.isEmpty()) {
            Text("Список пуст", color = Pink.muted, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
        people.forEach { person ->
            Row(
                Modifier.fillMaxWidth().border(1.5.dp, Pink.lineStrong, RoundedCornerShape(16.dp)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UserAvatar(person, 42.dp)
                Spacer(Modifier.width(10.dp))
                Text(person.name, color = Pink.accent, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                Text("Вернуть", color = Pink.accent, fontWeight = FontWeight.ExtraBold, modifier = Modifier.clickable { vm.unblock(person.userId) }.padding(8.dp))
            }
        }
    }
}

@Composable
private fun SafetySheet(sheet: Sheet, vm: AppViewModel) {
    Box(Modifier.fillMaxSize().background(Color(0x474A1830)).clickable { vm.closeSheet() }) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(Color.White)
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {}
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (sheet) {
                is Sheet.Menu -> {
                    Text(sheet.name, color = Pink.ink, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    GhostButton("Пожаловаться", vm::showReport)
                    PinkButton("Заблокировать", Modifier.fillMaxWidth(), onClick = vm::askBlock)
                    GhostButton("Отмена", vm::closeSheet)
                }
                is Sheet.Report -> {
                    var comment by remember { mutableStateOf("") }
                    Text("Жалоба", color = Pink.ink, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("spam" to "Спам", "insult" to "Оскорбления", "fake" to "Фейк", "other" to "Другое").forEach { (id, label) ->
                            val on = sheet.reason == id
                            Text(
                                label,
                                color = if (on) Color.White else Pink.ink,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (on) Pink.accent else Color.White)
                                    .border(1.5.dp, if (on) Pink.accent else Pink.line, RoundedCornerShape(20.dp))
                                    .clickable { vm.selectReason(id) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it.take(500) },
                        modifier = Modifier.fillMaxWidth().height(100.dp),
                        placeholder = { Text("Что случилось", color = Pink.placeholder) },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Pink.accent, unfocusedBorderColor = Pink.line, cursorColor = Pink.accent),
                    )
                    PinkButton("Отправить", Modifier.fillMaxWidth()) { vm.sendReport(comment) }
                    GhostButton("Отмена", vm::closeSheet)
                }
                is Sheet.ConfirmBlock -> {
                    Text("Заблокировать?", color = Pink.ink, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    Text("${sheet.name} пропадёт из ленты и чатов. Диалог можно вернуть позже.", color = Pink.muted, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    PinkButton("Заблокировать", Modifier.fillMaxWidth(), onClick = vm::confirmBlock)
                    GhostButton("Отмена", vm::closeSheet)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
