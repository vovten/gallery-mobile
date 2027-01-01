package ru.volk.gallerymobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import ru.volk.gallerymobile.R
import ru.volk.gallerymobile.data.AdminUser
import ru.volk.gallerymobile.data.ApiFactory
import ru.volk.gallerymobile.data.AdminUserRequest
import ru.volk.gallerymobile.data.FaceCluster
import ru.volk.gallerymobile.data.GalleryRepository
import ru.volk.gallerymobile.data.KinRole
import ru.volk.gallerymobile.data.VAlbum

/**
 * Сохранение карточки учётки живёт отдельно от экрана: корутина экрана
 * отменяется вместе с композицией, а правка не должна отменяться — человек
 * ушёл «назад» именно для того, чтобы отметки каталогов сохранились.
 */
private val editorScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/** Вкладки админского раздела — как кнопки «Мусор» / «Люди» в вебе. */
enum class AdminTab(val label: String) {
    USERS(t("Учётки", "Users")),
    // Люди идут первыми: имена на фото правят чаще, чем разметку мусора
    FACES(t("Люди", "People")),
    // «Дубли» перед «Мусором»: дубли убирают чаще, это первое, куда идёт админ
    DUPS(t("Дубли", "Dups")),
    TRASH(t("Мусор", "Junk")),
    OTHER(t("Прочее", "Other"))
}

/**
 * Админский раздел — то же, что панель администратора в вебе, но в телефоне:
 * список учёток, создание, пароли, флаги, доступные каталоги и альбомы.
 *
 * Почему отдельный экран, а не блок в настройках: это не «настройки вообще»,
 * а управление людьми. Вход — гаечный ключ рядом с шестернёй, виден только админу.
 */
@OptIn(ExperimentalMaterialApi::class)
@Composable
fun AdminScreen(onBack: () -> Unit, onChanged: () -> Unit = {}) {
    val context = LocalContext.current
    val repo = remember { GalleryRepository(context) }
    val scope = rememberCoroutineScope()

    var users by remember { mutableStateOf<List<AdminUser>>(emptyList()) }
    var roots by remember { mutableStateOf<List<String>>(emptyList()) }
    var albums by remember { mutableStateOf<List<VAlbum>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    /** null — список; иначе редактируемая учётка (id = -1 значит «новая»). */
    var editing by remember { mutableStateOf<AdminUser?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    /** Вкладка раздела: учётки, мусор, люди, прочее (глобальные ручки). */
    var tab by remember { mutableStateOf(AdminTab.USERS) }

    suspend fun reload() {
        loading = true
        val (data, err) = repo.adminUsers()
        loading = false
        if (data != null) {
            users = data.users
            roots = data.allRoots
            error = null
        } else {
            error = err
        }
        albums = repo.vAlbums()
    }

    LaunchedEffect(Unit) { reload() }

    // системная «назад» из редактора возвращает к списку, а не в галерею
    BackHandler(enabled = editing != null) { editing = null }
    // из другой вкладки — обратно к учёткам, только потом в галерею
    BackHandler(enabled = editing == null && tab != AdminTab.USERS) { tab = AdminTab.USERS }

    Box(
        Modifier
            .fillMaxSize()
            .background(WebColors.Bg)
            .statusBarsPadding()
    ) {
        Column(Modifier.fillMaxSize()) {
            // ---- шапка
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = t("Назад", "Back"),
                    tint = WebColors.Muted,
                    modifier = Modifier
                        .size(22.dp)
                        .clickable {
                            if (editing != null) {
                                editing = null
                            } else if (tab != AdminTab.USERS) {
                                tab = AdminTab.USERS
                            } else {
                                onBack()
                            }
                        }
                )
                Spacer(Modifier.width(14.dp))
                Text(
                    if (editing != null) {
                        val u = editing
                        if (u != null && u.id > 0) userTitle(u) else t("Новый пользователь", "New user")
                    } else {
                        t("Администрирование", "Administration")
                    },
                    fontSize = 17.sp,
                    color = WebColors.Text,
                    modifier = Modifier.weight(1f)
                )
            }

            message?.let { m ->
                Text(
                    m,
                    color = WebColors.Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                )
            }

            // ---- вкладки раздела
            if (editing == null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AdminTab.values().forEach { item ->
                        AdminChip(item.label, tab == item) { tab = item }
                    }
                }
            }

            // Классическое «потянуть вниз»: кнопка в шапке была лишней
            // и занимала место там, где и так тесно.
            val pull = rememberPullRefreshState(
                refreshing = loading,
                onRefresh = { scope.launch { reload() } }
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .weight(1f)
                    .pullRefresh(pull)
            ) {
                val u = editing
                if (u == null) {
                    when (tab) {
                        AdminTab.USERS -> UserList(
                            users = users,
                            loading = loading,
                            error = error,
                            onPick = { editing = it },
                            onCreate = { editing = AdminUser(id = -1) },
                            onRetry = { scope.launch { reload() } }
                        )
                        AdminTab.TRASH -> AdminTrashPane(repo = repo) { message = it }
                        AdminTab.DUPS -> AdminDupsPane(repo = repo) { message = it }
                        AdminTab.FACES -> AdminFacesPane(repo = repo) { message = it }
                        AdminTab.OTHER -> AdminSettingsPane(repo = repo) { message = it }
                    }
                } else {
                    UserEditor(
                        user = u,
                        isNew = u.id <= 0,
                        allRoots = roots,
                        albums = albums,
                        repo = repo,
                        onDone = { text ->
                            message = text
                            editing = null
                            onChanged()
                            scope.launch { reload() }
                        }
                    )
                }
                // своё кольцо штатного индикатора не рисуем: по центру экрана
                RefreshSpinner(rememberHeldRefreshing(loading))
            }
        }
    }
}

/** Список учёток: имя, флаги, когда создан. Тап — редактирование. */
@Composable
private fun UserList(
    users: List<AdminUser>,
    loading: Boolean,
    error: String?,
    onPick: (AdminUser) -> Unit,
    onCreate: () -> Unit,
    onRetry: () -> Unit
) {
    if (loading && users.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = WebColors.Accent)
        }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(WebColors.Panel)
                    .border(1.dp, WebColors.Line, RoundedCornerShape(9.dp))
                    .clickable { onCreate() }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(t("+ Новый пользователь", "+ New user"), color = WebColors.Accent, fontSize = 14.sp)
            }
        }

        error?.let { e ->
            item {
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Text(e, color = WebColors.Bad, fontSize = 13.sp)
                    TextButton(onClick = onRetry) { Text(t("Повторить", "Retry")) }
                }
            }
        }

        items(users, key = { it.id }) { u ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(WebColors.Panel)
                    .border(1.dp, WebColors.Line, RoundedCornerShape(9.dp))
                    .clickable { onPick(u) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatar(u)
                Spacer(Modifier.width(10.dp))
                Text(
                    userTitle(u),
                    color = WebColors.Text,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (u.isAdmin) Badge(t("админ", "admin"), WebColors.AccentText, WebColors.AccentSoft)
                if (u.disabled) {
                    Spacer(Modifier.width(4.dp))
                    Badge(t("заблокирован", "blocked"), WebColors.Bad, WebColors.Panel2)
                }
                // Пароль выдан, но свой человек ещё не задал
                if (u.mustChange) {
                    Spacer(Modifier.width(4.dp))
                    Badge(t("временный пароль", "temp password"), WebColors.Muted, WebColors.Panel2)
                }
                Spacer(Modifier.width(10.dp))
                // Точка связи: зелёная — человек сейчас в приложении или в вебе,
                // серая — не заходил дольше пяти минут.
                Box(
                    Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(
                            if (u.online) Color(0xFF4CC46A) else WebColors.Line
                        )
                )
            }
        }
    }
}

/**
 * Мини-фото владельца учётки. Сервер ищет в «Людях» человека с тем же именем
 * и отдаёт обложку лица; нет такого — рисуем кружок с инициалами.
 */
@Composable
private fun UserAvatar(u: AdminUser) {
    val context = LocalContext.current
    val src = remember(u.id, u.avatar) { ApiFactory.absolute(context, u.avatar) }
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(WebColors.Panel2),
        contentAlignment = Alignment.Center
    ) {
        if (src != null) {
            AsyncImage(
                model = src,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                initialOf(u),
                color = WebColors.Muted,
                fontSize = 14.sp
            )
        }
    }
}

/** Кружок с лицом человека из «Людей»: сервер отдаёт обложку кластера. */
@Composable
private fun FaceAvatar(clusterId: Long) {
    val context = LocalContext.current
    val src = remember(clusterId) {
        ApiFactory.absolute(context, "/api/face/cover/$clusterId")
    }
    Box(
        Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(WebColors.Panel2),
        contentAlignment = Alignment.Center
    ) {
        if (src != null) {
            AsyncImage(
                model = src,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text("?", color = WebColors.Muted, fontSize = 12.sp)
        }
    }
}

/** Карандаш: material-icons-extended в сборку не тянем, рисуем сами. */
@Composable
private fun PencilGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.09f
        // корпус карандаша по диагонали
        val p = Path().apply {
            moveTo(w * 0.22f, h * 0.78f)
            lineTo(w * 0.68f, h * 0.30f)
            lineTo(w * 0.80f, h * 0.42f)
            lineTo(w * 0.34f, h * 0.90f)
            close()
        }
        drawPath(p, color = tint, style = Stroke(width = stroke))
        // грифель
        drawLine(
            tint,
            start = Offset(w * 0.22f, h * 0.78f),
            end = Offset(w * 0.18f, h * 0.94f),
            strokeWidth = stroke
        )
        // ластик на другом конце
        drawLine(
            tint,
            start = Offset(w * 0.68f, h * 0.30f),
            end = Offset(w * 0.78f, h * 0.20f),
            strokeWidth = stroke * 1.6f
        )
    }
}

/** Как зовут человека: имя и фамилия, а логин — только если имени нет. */
private fun userTitle(u: AdminUser): String {
    val full = (u.firstName.trim() + " " + u.lastName.trim()).trim()
    return full.ifEmpty { u.fullName.trim() }.ifEmpty { u.username.trim() }
}

/** Первая буква имени (или логина), если фото нет. */
private fun initialOf(u: AdminUser): String {
    val name = u.firstName.trim().ifEmpty { u.username.trim() }
    return name.take(1).uppercase().ifEmpty { "?" }
}

@Composable
private fun Badge(text: String, color: Color, bg: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text, color = color, fontSize = 10.sp)
    }
}

/**
 * Редактор учётки: пароль, флаги, каталоги, альбомы. Сохраняем всё разом —
 * на телефоне одна кнопка понятнее четырёх («флаги», «каталоги», «альбомы»…).
 */
@Composable
private fun UserEditor(
    user: AdminUser,
    isNew: Boolean,
    allRoots: List<String>,
    albums: List<VAlbum>,
    repo: GalleryRepository,
    onDone: (String) -> Unit
) {
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf(if (isNew) "" else user.username) }
    // Логин существующей учётки — отдельное поле: меняется только кнопкой
    // с подтверждением, автопояск здесь недопустим (это вход, а не подпись).
    var loginText by remember(user.id) { mutableStateOf(if (isNew) "" else user.username) }
    var loginAsk by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var passVisible by remember { mutableStateOf(false) }
    var isAdmin by remember { mutableStateOf(user.isAdmin) }
    var disabled by remember { mutableStateOf(user.disabled) }
    var albumsOnly by remember { mutableStateOf(user.albumsOnly) }
    // Личные права на медиа: без админки, только глазик и корзина в просмотре.
    var canHide by remember { mutableStateOf(user.canHide) }
    var canDelete by remember { mutableStateOf(user.canDelete) }
    // заливка с телефона: галочка + квота в гигабайтах (0 — как у всех)
    var phoneUpload by remember { mutableStateOf(user.phoneUpload) }
    var phoneQuotaGb by remember {
        mutableStateOf(if (user.phoneQuota > 0) (user.phoneQuota / GB).toInt() else 0)
    }
    // текст поля квоты отдельно от числа: «» в поле — это 0, а не сброс ввода
    var quotaText by remember {
        mutableStateOf(if (user.phoneQuota > 0) (user.phoneQuota / GB).toString() else "0")
    }
    var phoneInfo by remember { mutableStateOf("") }

    // Сколько человек уже занял — сразу видно, стоит ли поднимать квоту.
    LaunchedEffect(user.id, isNew) {
        if (isNew) { return@LaunchedEffect }
        val st = repo.adminUploadState(user.id)
        phoneInfo = if (st == null) "" else
            t("Занято ", "Used ") + humanSize(st.used) + t(" из ", " of ") +
                humanSize(st.quota) + t(" · файлов ", " · files ") + st.files +
                t(" · папка ", " · folder ") + (st.folder ?: "—")
    }
    var chosenRoots by remember {
        // у админа доступно всё по определению, поэтому всё рисуем отмеченным
        mutableStateOf(if (user.isAdmin) allRoots.toSet() else user.roots.toSet())
    }
    var chosenDeny by remember { mutableStateOf(user.deny.toSet()) }
    // роли родни: cluster_id → слово («тёща», «папа»). Ключ — человек, так
    // заполнять проще: список имён уже есть, надо только вписать слово
    var kinRoles by remember {
        // у одного человека может быть несколько ролей («брат, друг») — склеиваем
        mutableStateOf(
            user.kin.groupBy { it.clusterId }
                .mapValues { (_, v) -> v.joinToString(", ") { it.term } }
        )
    }
    var kinFaces by remember { mutableStateOf<List<FaceCluster>>(emptyList()) }
    // Логин — это то, чем входят; ниже — имя, фамилия и дата рождения.
    var firstName by remember { mutableStateOf(user.firstName) }
    var lastName by remember { mutableStateOf(user.lastName) }
    // Дата рождения хранится как «1981-11-28» или «--11-28».
    var birth by remember { mutableStateOf(birthFmt(user.birth)) }
    // Две вкладки карточки: 0 — общие настройки, 1 — роли родни.
    var uTab by remember(user.id) { mutableStateOf(0) }
    var kinFilter by remember { mutableStateOf("") }
    var chosenAlbums by remember {
        // админ видит все альбомы — значит, и галочки у всех
        mutableStateOf(
            if (user.isAdmin) albums.map { it.id }.toSet()
            else albums.filter { user.id in it.userIds }.map { it.id }.toSet()
        )
    }

    // Какие папки альбомов админ раскрыл руками. По умолчанию свёрнуты все:
    // полка альбомов длинная, и раскрытые папки с галочками отодвигали список
    // на два экрана. Один set, а не пара «открытые/закрытые»: на двух наборах
    // повторное сворачивание не срабатывало (старая отметка «открыто»
    // перебивала новую «закрыто»).
    val albumOpen = remember { mutableStateOf(setOf<String>()) }

    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    // автосохранение: любая правка ставит dirty, через 900 мс тишины уходит на сервер
    var dirty by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var savedText by remember { mutableStateOf("") }
    // «сохранено» — тихая подпись без плашки: показалась и ушла.
    LaunchedEffect(savedText) {
        if (savedText.isNotBlank()) {
            kotlinx.coroutines.delay(2000)
            savedText = ""
        }
    }
    // Пароль, сгенерированный сервером при создании: показываем один раз в диалоге.
    var newPwd by remember { mutableStateOf<String?>(null) }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current

    // Именованные люди — один раз на экран: их несколько десятков.
    LaunchedEffect(Unit) {
        val (data, _) = repo.adminFaces(
            minSize = 1, unnamedOnly = false, offset = 0, limit = 2000
        )
        kinFaces = (data?.clusters ?: emptyList()).filter { !it.name.isNullOrBlank() }
    }

    fun push(create: Boolean, quiet: Boolean) {
        if (saving) return
        error = null
        if (create && name.trim().length < 2) {
            error = t("Имя: минимум 2 символа", "Name: at least 2 characters")
            return
        }
        // Пустое поле — законный выбор: сервер сам придумает временный пароль.
        if (create && password.isNotEmpty() && password.length < 6) {
            error = t("Пароль: минимум 6 символов", "Password: at least 6 characters")
            return
        }
        // Сохраняем в области, которая живёт дольше экрана: «назад» — это не
        // отмена правки. Иначе последняя отметка каталогов умирала вместе с
        // корутиной экрана и человек видел пустое дерево при повторном входе.
        editorScope.launch {
            saving = true
            if (!quiet) busy = true
            val req = if (create) {
                AdminUserRequest(
                    action = "create",
                    username = name.trim(),
                    password = password,
                    isAdmin = isAdmin,
                    albumsOnly = if (isAdmin) false else albumsOnly,
                    roots = if (isAdmin) emptyList() else topRoots(chosenRoots),
                    deny = if (isAdmin) emptyList() else topDeny(chosenRoots, chosenDeny),
                    kin = kinRoles.map { KinRole(term = it.value, clusterId = it.key) },
                    firstName = firstName.trim(),
                    lastName = lastName.trim(),
                    birth = birth.trim(),
                    phoneUpload = phoneUpload,
                    phoneQuota = phoneQuotaGb.toLong() * GB,
                    canHide = canHide,
                    canDelete = canDelete
                )
            } else {
                AdminUserRequest(
                    action = "update",
                    id = user.id,
                    // пароль живёт отдельно: половину набранного нельзя сохранять
                    password = null,
                    isAdmin = isAdmin,
                    disabled = disabled,
                    albumsOnly = if (isAdmin) false else albumsOnly,
                    roots = if (isAdmin) emptyList() else topRoots(chosenRoots),
                    deny = if (isAdmin) emptyList() else topDeny(chosenRoots, chosenDeny),
                    kin = kinRoles.map { KinRole(term = it.value, clusterId = it.key) },
                    firstName = firstName.trim(),
                    lastName = lastName.trim(),
                    birth = birth.trim(),
                    phoneUpload = phoneUpload,
                    phoneQuota = phoneQuotaGb.toLong() * GB,
                    canHide = canHide,
                    canDelete = canDelete
                )
            }
            val (data, err) = repo.adminUser(req)
            if (data == null) {
                saving = false
                busy = false
                error = err
                return@launch
            }
            // доступы к альбомам — отдельными запросами, только изменённые
            val uid = if (create) {
                data.users.firstOrNull { it.username == name.trim() }?.id ?: 0L
            } else user.id
            if (uid > 0) {
                albums.forEach { a ->
                    val want = a.id in chosenAlbums
                    val had = if (create) false else user.id in a.userIds
                    if (want != had) repo.setAlbumAccess(a.id, uid, want)
                }
            }
            saving = false
            busy = false
            if (create) {
                val gen = data.createdPassword
                if (gen.isNullOrBlank()) {
                    onDone(t("Пользователь создан", "User created"))
                } else {
                    // Пароль показываем один раз и не закрываем сам: его надо успеть
                    // передать человеку, а «создан» без пароля бесполезно.
                    newPwd = gen
                }
            } else {
                // Роли берём из ответа: если карточку успело перерисовать,
                // в поле не должно остаться старое слово.
                data.users.firstOrNull { it.id == user.id }?.let { fresh ->
                    kinRoles = fresh.kin.groupBy { it.clusterId }
                        .mapValues { (_, v) -> v.joinToString(", ") { it.term } }
                }
                savedText = t("сохранено", "saved")
            }
        }
    }

    // Пауза после последней правки — и на сервер. Никакой кнопки «Сохранить».
    // Ушли из поля — отправляем сразу: пауза не должна ждать, пока человек
    // уйдёт с экрана, иначе последняя правка пропадала.
    var flush by remember { mutableStateOf(0) }
    LaunchedEffect(dirty, saving, flush) {
        if (!dirty || saving) return@LaunchedEffect
        if (flush == 0) kotlinx.coroutines.delay(900)
        if (dirty && !saving) {
            flush = 0
            dirty = false
            push(create = false, quiet = true)
        }
    }

    // Уход с экрана не должен отменять правку: «назад» после отметки каталогов
    // — это как раз «сохрани и выйди», а не «забудь». Досылаем в области,
    // которая живёт дольше композиции, и ждём текущее сохранение, чтобы
    // второй запрос не обогнал первый.
    DisposableEffect(Unit) {
        onDispose {
            if (isNew) return@onDispose
            if (!dirty && !saving) return@onDispose
            editorScope.launch {
                var guard = 0
                while (saving && guard < 40) {
                    kotlinx.coroutines.delay(100)
                    guard++
                }
                if (dirty) {
                    dirty = false
                    push(create = false, quiet = true)
                }
            }
        }
    }

    /** Пароль — единственное, что нельзя сохранять на лету: нужен явный жест. */    fun setPassword() {
        if (saving || password.isBlank()) return
        scope.launch {
            saving = true
            val (data, err) = repo.adminUser(
                AdminUserRequest(action = "update", id = user.id, password = password)
            )
            saving = false
            if (data == null) {
                error = err
            } else {
                password = ""
                savedText = t("пароль обновлён", "password updated")
            }
        }
    }

    /** Смена логина: отдельный жест и подтверждение — по нему человек входит. */
    fun changeLogin() {
        if (saving || isNew) return
        val want = loginText.trim()
        if (want.isEmpty() || want == user.username) return
        scope.launch {
            saving = true
            val (data, err) = repo.adminUser(
                AdminUserRequest(action = "update", id = user.id, username = want)
            )
            saving = false
            if (data == null) {
                error = err
                loginText = user.username
            } else {
                error = null
                savedText = t("логин изменён", "login changed")
                onDone(t("Логин изменён", "Login changed"))
            }
        }
    }

    fun remove() {
        if (busy) return
        scope.launch {
            busy = true
            val (data, err) = repo.adminUser(AdminUserRequest(action = "delete", id = user.id))
            busy = false
            confirmDelete = false
            if (data == null) error = err else onDone(t("Пользователь удалён", "User deleted"))
        }
    }

    fun logoutAll() {
        if (busy) return
        scope.launch {
            busy = true
            val (data, err) = repo.adminUser(AdminUserRequest(action = "logout_all", id = user.id))
            busy = false
            error = err
            if (data != null) error = t("Все сессии закрыты", "All sessions closed")
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 4.dp)
            // Фокус ушёл из полей карточки (тап по галочке, уход с экрана) —
            // не ждём конца паузы, отправляем сразу.
            .onFocusChanged { if (!it.hasFocus && dirty && !saving) flush++ }
    ) {
        // Вкладки — первое, что видно: они переключают всю карточку, и искать
        // их под полем логина было неудобно. Всё про сопоставление людей и
        // роли живёт во второй вкладке, чтобы не смешиваться с паролем.
        if (!isNew) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AdminChip(t("Общие", "General"), uTab == 0) { uTab = 0 }
                AdminChip(t("Родные и близкие", "Family and friends"), uTab == 1) { uTab = 1 }
                // Альбомы — отдельной вкладкой: на общей они тонули под правами
                // и каталогами, а список длинный и им пользуются чаще всего.
                AdminChip(t("Альбомы", "Albums"), uTab == 2) { uTab = 2 }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (isNew) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(t("Логин", "Login")) },
                singleLine = true,
                enabled = !busy,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
        } else if (uTab == 0) {
            // Действия над учётной записью — над полем логина: в самом низу
            // карточки их приходилось искать прокруткой всего экрана.
            Row(Modifier.fillMaxWidth()) {
                TextButton(onClick = { logoutAll() }, enabled = !busy) {
                    Text(t("Разлогинить везде", "Sign out everywhere"), fontSize = 13.sp)
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { confirmDelete = true }, enabled = !busy) {
                    Text(t("Удалить", "Delete"), color = WebColors.Bad, fontSize = 13.sp)
                }
            }
            Text(
                t("Создан: ${user.createdText}", "Created: ${user.createdText}"),
                color = WebColors.Muted,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))

            // Логин правится явно: автосохранение по буквам сломало бы вход.
            // Карандаш стоит в самом поле справа: отдельная кнопка «Изменить
            // логин» занимала строку и выглядела как ещё одно поле.
            val loginChanged = loginText.trim().isNotEmpty() &&
                loginText.trim() != user.username
            OutlinedTextField(
                value = loginText,
                onValueChange = { loginText = it },
                label = { Text(t("Логин", "Login"), fontSize = 11.sp, color = WebColors.Muted) },
                singleLine = true,
                enabled = !busy && !saving,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                trailingIcon = {
                    val on = loginChanged && !saving && !busy
                    Box(
                        Modifier
                            .size(34.dp)
                            .clickable(enabled = on) { loginAsk = true },
                        contentAlignment = Alignment.Center
                    ) {
                        PencilGlyph(
                            tint = if (on) WebColors.Accent else WebColors.Muted,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
        }

        // Пароль — сразу под логином: это вторая половина входа, а имя и дата
        // рождения к доступу отношения не имеют.
        if (uTab == 0 || isNew) {
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = {
                Text(
                    if (isNew) t("Пароль (пусто — сгенерирую сам)",
                        "Password (blank — generate one)")
                    else t("Новый пароль (пусто — не менять)", "New password (blank — keep)"),
                    fontSize = 11.sp,
                    color = WebColors.Muted
                )
            },
            singleLine = true,
            enabled = !busy,
            visualTransformation = if (passVisible) VisualTransformation.None
            else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done
            ),
            trailingIcon = {
                // Глазик как в вебе (lucide): закрытый — веко с ресничками,
                // открытый — контур глаза со зрачком. Текстовая надпись лезла в вёрстку.
                Box(
                    Modifier
                        .size(34.dp)
                        .clickable { passVisible = !passVisible },
                    contentAlignment = Alignment.Center
                ) {
                    EyeGlyph(open = passVisible, tint = WebColors.Muted, modifier = Modifier.size(20.dp))
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        // Пароль — единственное поле, которое нельзя сохранить само: половина
        // набранного ушла бы на сервер. Поэтому явная кнопка, и только для учётки.
        if (!isNew && password.isNotBlank()) {
            TextButton(onClick = { setPassword() }, enabled = !saving) {
                Text(t("Задать пароль", "Set password"), fontSize = 13.sp)
            }
        }
        }

        if (uTab == 0 || isNew) {

        // Логин — это для входа, а тут человеческое имя: «Владимир».
        // Пусто — в списке останется только логин.
        OutlinedTextField(
            value = firstName,
            onValueChange = { firstName = it; dirty = true },
            label = { Text(t("Имя", "First name"), fontSize = 11.sp, color = WebColors.Muted) },
            placeholder = { Text(t("Владимир", "Vladimir"), fontSize = 13.sp) },
            singleLine = true,
            enabled = !busy,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = lastName,
            onValueChange = { lastName = it; dirty = true },
            label = { Text(t("Фамилия", "Last name"), fontSize = 11.sp, color = WebColors.Muted) },
            placeholder = { Text(t("Алешков", "Aleshkov"), fontSize = 13.sp) },
            singleLine = true,
            enabled = !busy,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = birth,
            onValueChange = { birth = it; dirty = true },
            label = { Text(t("Дата рождения", "Date of birth"), fontSize = 11.sp, color = WebColors.Muted) },
            // Подсказка тоже про свой формат: русский пишет день первым,
            // английскому привычнее год впереди.
            placeholder = {
                Text(
                    t("28.11.1981 или 28.11", "1981-11-28 or 11-28"),
                    fontSize = 13.sp
                )
            },
            singleLine = true,
            enabled = !busy,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))

        Spacer(Modifier.height(10.dp))
        SectionLabel(t("Права", "Permissions"))
        CheckRow(t("Администратор", "Administrator"), isAdmin, !busy) {
            isAdmin = it
            // включаем админа — сразу показываем, что ему доступно всё
            if (it) {
                chosenRoots = allRoots.toSet()
                chosenDeny = emptySet()
                chosenAlbums = albums.map { a -> a.id }.toSet()
            }
            dirty = true
        }
        CheckRow(t("Заблокирован", "Blocked"), disabled, !busy) {
            disabled = it; dirty = true
        }
        CheckRow(
            t("Только альбомы", "Albums only"),
            albumsOnly,
            !busy && !isAdmin,
            hint = if (isAdmin) t("Администратор видит всё", "Administrators see everything") else null
        ) { albumsOnly = it; dirty = true }
        // Коротко и без полных прав: человек получает только две пиктограммы
        // в просмотре — глазик и корзину. Админу галочки не нужны.
        CheckRow(
            t("Может скрывать фото", "Can hide photos"),
            canHide, !busy && !isAdmin,
            hint = if (isAdmin) t("Администратор может всё", "Administrators can do everything") else null
        ) { canHide = it; dirty = true }
        CheckRow(
            t("Может удалять фото", "Can delete photos"),
            canDelete, !busy && !isAdmin,
            hint = if (isAdmin) t("Администратор может всё", "Administrators can do everything") else null
        ) { canDelete = it; dirty = true }

        Spacer(Modifier.height(10.dp))
        SectionLabel(t("Фото с телефона", "Photos from phone"))
        // Без галочки ручки /api/upload/* отвечают 403 — раздел в настройках
        // у человека просто не появится.
        CheckRow(
            t("Загружать фото и видео с телефона", "Upload photos and videos from phone"),
            phoneUpload, !busy
        ) { phoneUpload = it; dirty = true }
        if (phoneUpload && !isNew) {
            OutlinedTextField(
                value = quotaText,
                onValueChange = { v ->
                    val digits = v.filter { it.isDigit() }.take(4)
                    quotaText = digits
                    phoneQuotaGb = digits.toIntOrNull() ?: 0
                    dirty = true
                },
                label = { Text(t("Квота, ГБ (0 — как у всех)", "Quota, GB (0 — default)"), fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp)
            )
            if (phoneInfo.isNotBlank()) {
                Text(phoneInfo, color = WebColors.Muted, fontSize = 11.sp)
            }
        }

        Spacer(Modifier.height(10.dp))
        SectionLabel(t("Доступные каталоги", "Visible folders"))
        Text(
            if (isAdmin) t(
                "Администратор видит все каталоги — галочки стоят для наглядности и не снимаются.",
                "Administrators see every folder — ticks are shown for clarity and cannot be cleared."
            ) else t(
                "Можно отметить отдельные папки; выбранная папка открывает и все её подпапки. " +
                    "Подпапку внутри отмеченной можно снять галочкой — она станет исключением.",
                "Individual folders can be ticked; a ticked folder includes all its subfolders. " +
                    "A subfolder inside a ticked one can be unticked — it becomes an exception."
            ),
            color = WebColors.Muted,
            fontSize = 11.sp
        )
        if (allRoots.isEmpty()) {
            Text(t("Корни не найдены", "No roots found"), color = WebColors.Muted, fontSize = 12.sp)
        } else {
            RootsTree(
                repo = repo,
                allRoots = allRoots,
                initial = chosenRoots,
                initialDeny = chosenDeny,
                enabled = !busy && !isAdmin
            ) { r, d -> chosenRoots = r; chosenDeny = d; dirty = true }
        }
        }

        // Вкладка «Альбомы»: только доступ к полке. Ничего про вход и права —
        // их правят на «Общих», и мешать одно с другим было неудобно.
        if (uTab == 2) {
        Spacer(Modifier.height(10.dp))
        SectionLabel(t("Доступные альбомы", "Visible albums"))
        if (albums.isEmpty()) {
            Text(
                t(
                    "Альбомов нет — создайте их в галерее",
                    "No albums — create them in the gallery"
                ),
                color = WebColors.Muted,
                fontSize = 12.sp
            )
        } else {
            val one: @Composable (VAlbum, Int) -> Unit = { a, indent ->
                Row(Modifier.fillMaxWidth().padding(start = indent.dp)) {
                    CheckRow(
                        a.displayName + if (a.count > 0) " · ${a.count}" else "",
                        a.id in chosenAlbums,
                        !busy && !isAdmin
                    ) { on ->
                        chosenAlbums = if (on) chosenAlbums + a.id else chosenAlbums - a.id
                        dirty = true
                    }
                }
            }
            albumFolders(albums).forEach { folder ->
                val chosen = folder.albums.count { it.id in chosenAlbums }
                if (folder.albums.size > 1) {
                    val open = folder.key in albumOpen.value
                    FolderRow(
                        title = folder.key,
                        chosen = chosen,
                        total = folder.albums.size,
                        open = open
                    ) {
                        albumOpen.value =
                            if (open) albumOpen.value - folder.key
                            else albumOpen.value + folder.key
                    }
                    if (open) folder.albums.forEach { a -> one(a, 26) }
                } else {
                    one(folder.albums[0], 0)
                }
            }
        }
        }

        if (uTab == 1) {
        // Заголовок не нужен: вкладка сверху уже называет раздел.
        Text(
            t(
                "Слева человек, справа — кто он вам. Пишите так, как говорите: " +
                    "папа, мама, тёща, тесть. Список личный: у каждого пользователя свой. " +
                    "В поиске работают падежи — «шашлыки с тёщей», «фото мамы».",
                "On the left a person, on the right who they are to you. Write it the way " +
                    "you say it: dad, mum, mother-in-law. The list is per user. " +
                    "Search understands cases: “barbecue with mother-in-law”."
            ),
            color = WebColors.Muted,
            fontSize = 11.sp
        )
        if (kinFaces.isEmpty()) {
            Text(
                t("Именованных людей нет", "No named people yet"),
                color = WebColors.Muted,
                fontSize = 12.sp
            )
        } else {
            OutlinedTextField(
                value = kinFilter,
                onValueChange = { kinFilter = it },
                label = { Text(t("Найти человека", "Find a person")) },
                singleLine = true,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            )
            val needle = kinFilter.trim().lowercase()
            val shown = kinFaces.filter { f ->
                val nm = (f.name ?: "").lowercase()
                needle.isEmpty() || nm.contains(needle) || kinRoles[f.id] != null
            }
            Text(
                t(
                    "заполнено: ${kinRoles.size}",
                    "filled: ${kinRoles.size}"
                ),
                color = WebColors.Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
            )
            shown.forEach { f ->
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Сначала лицо, потом имя: по фотографии человек
                            // узнаёт родственника быстрее, чем по подписи.
                        FaceAvatar(f.id)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            f.name ?: "#${f.id}",
                            fontSize = 13.sp,
                            // в тёмной теме имя не должно сливаться с фоном
                            color = WebColors.Text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedTextField(
                            value = kinRoles[f.id] ?: "",
                            onValueChange = { v ->
                                val s = v.trim()
                                kinRoles = if (s.isEmpty()) kinRoles - f.id
                                else kinRoles + (f.id to s)
                                dirty = true
                            },
                            placeholder = { Text(t("папа, тёща, друг…", "dad, in-law, friend…"), fontSize = 12.sp) },
                            singleLine = true,
                            enabled = !busy,
                            modifier = Modifier.width(160.dp)
                        )
                    }
                }
            }
        }
        }

        error?.let { e ->
            Spacer(Modifier.height(8.dp))
            Text(e, color = if (e.contains(t("сессии", "sessions"))) WebColors.Muted else WebColors.Bad, fontSize = 12.5.sp)
        }

        Spacer(Modifier.height(14.dp))
        if (isNew) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(WebColors.Accent)
                    .clickable(enabled = !busy) { push(create = true, quiet = false) }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                if (busy) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Text(t("Создать", "Create"), color = Color.White, fontSize = 14.sp)
                }
            }
        } else {
            // Кнопки «Сохранить» нет: всё уходит само через 900 мс после правки,
            // здесь только честный статус — чтобы было видно, что данные ушли.
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (saving) {
                    CircularProgressIndicator(
                        color = WebColors.Muted, strokeWidth = 1.6.dp,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(t("сохраняю…", "saving…"), color = WebColors.Muted, fontSize = 12.5.sp)
                } else if (savedText.isNotBlank()) {
                    // В покое подписи нет: «изменения сохраняются сами» внизу
                    // карточки только мешало читать.
                    Text(
                        savedText, color = WebColors.Muted,
                        fontSize = 11.sp, modifier = Modifier.alpha(0.7f)
                    )
                }
            }
        }

        Spacer(Modifier.height(30.dp))
        Box(Modifier.navigationBarsPadding())
    }

    newPwd?.let { pwd ->
        AlertDialog(
            onDismissRequest = { },
            title = { Text(t("Временный пароль", "Temporary password")) },
            text = {
                Column {
                    Text(
                        t("Передайте его человеку. При первом входе приложение попросит "
                          + "сменить пароль на свой.",
                          "Give it to the person. On first sign-in the app will ask to "
                          + "change it."),
                        fontSize = 13.sp,
                        color = WebColors.Muted
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(pwd, fontSize = 20.sp, color = WebColors.Text)
                }
            },
            confirmButton = {
                TextButton(onClick = { newPwd = null }) {
                    Text(t("Готово", "Done"))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(pwd))
                }) {
                    Text(t("Скопировать", "Copy"))
                }
            }
        )
    }

    // Подтверждение смены логина: старый перестанет работать сразу.
    if (loginAsk) {
        AlertDialog(
            onDismissRequest = { if (!saving) loginAsk = false },
            title = { Text(t("Изменить логин?", "Change the login?")) },
            text = {
                Text(
                    t(
                        "Входить нужно будет по логину «${loginText.trim()}»." +
                            " Старый «${user.username}» работать перестанет." +
                            " Пароль и фото остаются на месте.",
                        "You will sign in as “${loginText.trim()}”." +
                            " The old “${user.username}” stops working." +
                            " Password and photos stay."
                    ),
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { loginAsk = false; changeLogin() },
                    enabled = !saving
                ) { Text(t("Изменить", "Change"), color = WebColors.Accent) }
            },
            dismissButton = {
                TextButton(
                    onClick = { loginText = user.username; loginAsk = false },
                    enabled = !saving
                ) { Text(t("Отмена", "Cancel")) }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!busy) confirmDelete = false },
            title = { Text(t("Удалить пользователя?", "Delete the user?")) },
            text = {
                Text(
                    t(
                        "«${user.username}» больше не сможет войти. Его альбомы останутся.",
                        "“${user.username}” will no longer be able to sign in. Albums stay."
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = { remove() }, enabled = !busy) {
                    Text(t("Удалить", "Delete"), color = WebColors.Bad)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }, enabled = !busy) {
                    Text(t("Отмена", "Cancel"))
                }
            }
        )
    }
}

/** Последний сегмент пути: «/photos/public» → «public», остальное — подсказкой. */
private fun rootTitle(path: String): String =
    path.trimEnd('/').substringAfterLast('/').ifBlank { path }

/**
 * Оставить только верхние пути: если отмечено и «/photos/public», и «/photos/public/2026»,
 * хранить надо только родителя — потомок уже входит в него (так же делает веб).
 */
private fun topRoots(checked: Set<String>): List<String> =
    checked.filter { p -> checked.none { q -> q != p && p.startsWith("$q/") } }.sorted()

/** Ближайший отмеченный предок пути — или null. */
private fun coveredBy(path: String, checked: Set<String>): String? {
    var i = path.lastIndexOf('/')
    while (i > 0) {
        val p = path.substring(0, i)
        if (p in checked) return p
        i = p.lastIndexOf('/')
    }
    return null
}

/** Ближайшее вычеркивание (сам путь или предок) — или null. */
private fun deniedBy(path: String, deny: Set<String>): String? {
    if (path in deny) return path
    var i = path.lastIndexOf('/')
    while (i > 0) {
        val p = path.substring(0, i)
        if (p in deny) return p
        i = p.lastIndexOf('/')
    }
    return null
}

/** Вычеркивания — только верхние и только внутри выданного корня. */
private fun topDeny(roots: Set<String>, deny: Set<String>): List<String> {
    val tops = topRoots(roots)
    return deny.filter { p ->
        tops.any { p.startsWith("$it/") } && deny.none { q -> q != p && p.startsWith("$q/") }
    }.sorted()
}

/**
 * Дерево каталогов с галочками — как в веб-админке (`/api/admin/tree`).
 * Подпапки грузятся по требованию, при раскрытии: дерево бывает большим,
 * а тащить всё сразу на телефон незачем.
 */
@Composable
private fun RootsTree(
    repo: GalleryRepository,
    allRoots: List<String>,
    initial: Set<String>,
    initialDeny: Set<String>,
    enabled: Boolean,
    onChange: (Set<String>, Set<String>) -> Unit
) {
    val scope = rememberCoroutineScope()
    var checked by remember { mutableStateOf(initial) }
    var deny by remember { mutableStateOf(initialDeny) }
    // По умолчанию дерево свёрнуто: каталогов много, и раскрытое дерево
    // уводило список альбомов на два-три экрана вниз. Чтобы не казалось, что
    // «всё слетело со всех каталогов», у свёрнутой ветки показываем, сколько
    // отметок внутри (счётчик рисует RootNode).
    var expanded by remember { mutableStateOf(emptySet<String>()) }
    var children by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }

    fun toggleExpand(path: String) {
        if (path in expanded) {
            expanded = expanded - path
            return
        }
        expanded = expanded + path
        // дети кэшируются: повторное раскрытие без запроса
        if (children[path] == null) scope.launch {
            val list = repo.adminTree(path)
            children = children + (path to list)
        }
    }

    /**
     * Отметка родителя распространяется на подпапки, но подпапки остаются
     * живыми галочками: любую можно вычеркнуть поштучно.
     */
    fun toggleCheck(path: String, on: Boolean) {
        var c = checked
        var d = deny
        if (on) {
            // включаем: снимаем вычеркивание с себя и со всех потомков
            d = d.filterNot { it == path || it.startsWith("$path/") }.toSet()
            if (coveredBy(path, c) == null) c = c + path
        } else if (path in c) {
            // была своя отметка — снимаем её (потомки станут недоступны)
            c = c - path
        } else if (coveredBy(path, c) != null) {
            // включено родителем — вычёркиваем именно эту папку
            d = d + path
        }
        checked = c
        deny = d
        onChange(c, d)
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolChip(t("✓ Все", "✓ All"), enabled) {
                val all = allRoots.toSet()
                checked = all
                deny = emptySet()
                onChange(all, emptySet())
            }
            Spacer(Modifier.width(6.dp))
            ToolChip(t("✕ Ничего", "✕ None"), enabled) {
                checked = emptySet()
                deny = emptySet()
                onChange(emptySet(), emptySet())
            }
            Spacer(Modifier.weight(1f))
            val n = topRoots(checked).size
            val ex = deny.size
            Text(
                when {
                    n == 0 -> t("доступа нет", "no access")
                    ex > 0 -> t("выбрано: $n · исключено: $ex", "selected: $n · excluded: $ex")
                    else -> t("выбрано: $n", "selected: $n")
                },
                color = WebColors.Muted,
                fontSize = 11.sp
            )
        }

        allRoots.forEach { root ->
            RootNode(
                path = root,
                level = 0,
                checked = checked,
                deny = deny,
                expanded = expanded,
                children = children,
                enabled = enabled,
                onToggleExpand = { toggleExpand(it) },
                onToggleCheck = { p, on -> toggleCheck(p, on) }
            )
        }
    }
}

/** Одна строка дерева: стрелка, галочка, имя, полный путь. */
@Composable
private fun RootNode(
    path: String,
    level: Int,
    checked: Set<String>,
    deny: Set<String>,
    expanded: Set<String>,
    children: Map<String, List<String>>,
    enabled: Boolean,
    onToggleExpand: (String) -> Unit,
    onToggleCheck: (String, Boolean) -> Unit
) {
    val isOpen = path in expanded
    val cov = coveredBy(path, checked)
    val den = deniedBy(path, deny)
    val isChecked = (path in checked || cov != null) && den == null

    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = (level * 14).dp)
            .clip(RoundedCornerShape(7.dp))
            .clickable(enabled = enabled) { onToggleCheck(path, !isChecked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        // треугольник крупнее и с площадкой 36dp: в мелкий было трудно попасть пальцем
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { onToggleExpand(path) },
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (isOpen) "\u25BE" else "\u25B8",
                color = if (isOpen) WebColors.Accent else WebColors.Muted,
                fontSize = 19.sp
            )
        }
        Checkbox(
            checked = isChecked,
            onCheckedChange = { onToggleCheck(path, it) },
            enabled = enabled
        )
        // Свёрнутая ветка с отметками внутри: показываем их число, иначе
        // непонятно, где именно выдан доступ.
        val insideMarks = if (isOpen) 0 else
            (checked.count { it.startsWith("$path/") } +
                deny.count { it.startsWith("$path/") })
        Column(Modifier.weight(1f)) {
            Text(
                if (insideMarks > 0) "${rootTitle(path)} · $insideMarks" else rootTitle(path),
                fontSize = 13.sp,
                textDecoration = if (den != null) TextDecoration.LineThrough else null,
                color = when {
                    den != null -> WebColors.Bad
                    cov != null -> WebColors.Muted
                    else -> WebColors.Text
                }
            )
            if (level == 0) {
                Text(path, fontSize = 10.sp, color = WebColors.Muted)
            }
        }
    }

    if (isOpen) {
        val kids = children[path]
        if (kids.isNullOrEmpty()) {
            Text(
                t("пусто", "empty"),
                color = WebColors.Muted,
                fontSize = 11.sp,
                modifier = Modifier.padding(start = ((level + 1) * 14 + 26).dp, top = 2.dp, bottom = 2.dp)
            )
        } else {
            kids.forEach { child ->
                RootNode(
                    path = child,
                    level = level + 1,
                    checked = checked,
                    deny = deny,
                    expanded = expanded,
                    children = children,
                    enabled = enabled,
                    onToggleExpand = onToggleExpand,
                    onToggleCheck = onToggleCheck
                )
            }
        }
    }
}

/** Мелкая кнопка-чип в строке инструментов дерева. */
@Composable
private fun ToolChip(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(WebColors.Panel2)
            .border(1.dp, WebColors.Line, RoundedCornerShape(7.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text,
            color = if (enabled) WebColors.Accent else WebColors.Muted,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, fontSize = 12.sp, color = WebColors.Muted)
}

/** Строка с чекбоксом; hint — вторая строка мелким серым. */
@Composable
private fun CheckRow(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    hint: String? = null,
    small: Boolean = false,
    onCheck: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheck(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onCheck(it) },
            enabled = enabled
        )
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = if (small) 12.5.sp else 14.sp,
                color = if (enabled) WebColors.Text else WebColors.Muted
            )
            hint?.let { Text(it, fontSize = 11.sp, color = WebColors.Muted) }
        }
    }
}

/**
 * Гаечный ключ для входа в админку. Рисуем сами: в базовом наборе иконок
 * Material «Build» нет, а тянуть material-icons-extended ради одной иконки
 * в сборку нельзя (уже так делали с сердечком).
 */
@Composable
fun WrenchIcon(tint: Color, modifier: Modifier = Modifier) {
    // Настоящий гаечный ключ из ресурса: рукоятка + разомкнутая головка.
    // Своя рисованная версия читалась как «ключ непонятно чего».
    Icon(
        painter = painterResource(R.drawable.ic_wrench),
        contentDescription = null,
        tint = tint,
        modifier = modifier
    )
}

/**
 * Глазик «показать пароль». Геометрия повторяет веб-версию (lucide):
 * закрытый — веко с четырьмя ресничками, открытый — контур глаза со зрачком.
 * Нарисован на Canvas, потому что material-icons-extended в сборку не тянем.
 */
@Composable
private fun EyeGlyph(open: Boolean, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.minDimension / 24f
        val w = 1.9f * s
        fun pt(x: Float, y: Float) = Offset(x * s, y * s)
        val st = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (open) {
            val eye = Path().apply {
                moveTo(2.2f * s, 12f * s)
                cubicTo(6.4f * s, 6.4f * s, 17.6f * s, 6.4f * s, 21.8f * s, 12f * s)
                cubicTo(17.6f * s, 17.6f * s, 6.4f * s, 17.6f * s, 2.2f * s, 12f * s)
                close()
            }
            drawPath(eye, tint, style = st)
            drawCircle(tint, radius = 3f * s, center = pt(12f, 12f), style = st)
        } else {
            val lid = Path().apply {
                moveTo(2f * s, 8.2f * s)
                cubicTo(6f * s, 18.4f * s, 18f * s, 18.4f * s, 22f * s, 8.2f * s)
            }
            drawPath(lid, tint, style = st)
            val from = arrayOf(4f to 15.2f, 20f to 15.2f, 9f to 18f, 15f to 18f)
            val to = arrayOf(5.7f to 13f, 18.3f to 13f, 9.7f to 14.8f, 14.3f to 14.8f)
            for (i in from.indices) {
                drawLine(
                    tint, pt(from[i].first, from[i].second), pt(to[i].first, to[i].second),
                    strokeWidth = w, cap = StrokeCap.Round
                )
            }
        }
    }
}

/** Гигабайт в байтах — квота заливки задаётся в гигабайтах. */
private const val GB = 1024L * 1024 * 1024

/** Размер по-человечески: «1,2 ГБ», «840 МБ» — как в настройках. */
private fun humanSize(bytes: Long): String {
    val gb = 1024.0 * 1024 * 1024
    return when {
        bytes >= gb -> "%.1f ГБ".format(bytes / gb)
        bytes >= 1024 * 1024 -> "%d МБ".format(bytes / (1024 * 1024))
        bytes >= 1024 -> "%d КБ".format(bytes / 1024)
        else -> "$bytes Б"
    }
}

/** Папка альбомов в списке доступа: общая шапка названия и её альбомы. */
private data class AlbumFolder(val key: String, val albums: List<VAlbum>)

/** Шапка названия: «Новый год · 2009» → «Новый год», «Санкт-Петербург, 5–11
 *  августа 2022» → «Санкт-Петербург». Пусто — в папку не собирать: короткие
 *  шапки, шапки с цифрами и названия без букв остаются отдельными строками. */
private fun albumFolderKey(title: String): String {
    val t = title.trim()
    if (t.isEmpty()) return ""
    val cut = t.substringBefore('·').substringBefore(',').trim()
    if (cut.length < 3 || cut == t) return ""
    if (cut.any { it.isDigit() }) return ""
    if (cut.none { it.isLetter() }) return ""
    return cut
}

/** Раскладываем альбомы по папкам, сохраняя порядок сервера. Альбом, чьё имя
 *  совпало с шапкой («Рыбалка» и «Рыбалка · 2»), уезжает в ту же папку. */
private fun albumFolders(albums: List<VAlbum>): List<AlbumFolder> {
    val byKey = linkedMapOf<String, MutableList<VAlbum>>()
    val lone = mutableListOf<VAlbum>()
    albums.forEach { a ->
        val k = albumFolderKey(a.displayName)
        if (k.isEmpty()) lone += a else byKey.getOrPut(k) { mutableListOf() }.add(a)
    }
    val rest = mutableListOf<VAlbum>()
    lone.forEach { a ->
        val target = byKey[a.displayName]
        if (target != null) target.add(0, a) else rest += a
    }
    val out = mutableListOf<AlbumFolder>()
    val done = mutableSetOf<String>()
    val restDone = mutableSetOf<Long>()
    albums.forEach { a ->
        val k = albumFolderKey(a.displayName)
        val key = when {
            a.displayName in byKey -> a.displayName
            k.isNotEmpty() && k in byKey -> k
            else -> ""
        }
        if (key.isEmpty()) {
            if (restDone.add(a.id)) {
                val one = rest.firstOrNull { it.id == a.id } ?: a
                out += AlbumFolder("", listOf(one))
            }
        } else if (done.add(key)) {
            out += AlbumFolder(key, byKey[key].orEmpty())
        }
    }
    return out
}

/** Строка-папка: треугольник, название и сколько галочек внутри. */
@Composable
private fun FolderRow(
    title: String,
    chosen: Int,
    total: Int,
    open: Boolean,
    onToggle: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .clickable { onToggle() }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
            Text(
                if (open) "\u25BE" else "\u25B8",
                color = if (open) WebColors.Accent else WebColors.Muted,
                fontSize = 17.sp
            )
        }
        Text(title, fontSize = 13.sp, color = WebColors.Text)
        Spacer(Modifier.weight(1f))
        Text(
            if (chosen > 0) "$chosen / $total" else "$total",
            color = WebColors.Muted,
            fontSize = 11.sp,
            modifier = Modifier.padding(end = 6.dp)
        )
    }
}
