package ru.vovten.gallery.ui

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
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import ru.vovten.gallery.R
import ru.vovten.gallery.data.AdminUser
import ru.vovten.gallery.data.AdminUserRequest
import ru.vovten.gallery.data.ApiFactory
import ru.vovten.gallery.data.FaceCluster
import ru.vovten.gallery.data.GalleryRepository
import ru.vovten.gallery.data.KinRole
import ru.vovten.gallery.data.VAlbum
import ru.vovten.gallery.logic.coveredBy
import ru.vovten.gallery.logic.deniedBy
import ru.vovten.gallery.logic.rootTitle
import ru.vovten.gallery.logic.topDeny
import ru.vovten.gallery.logic.topRoots
import ru.vovten.gallery.logic.userDisplayName
import ru.vovten.gallery.logic.userInitial
import ru.vovten.gallery.logic.albumFolders as albumFoldersByTitle
import ru.vovten.gallery.logic.humanSizeShort as humanSize

/**
 * Saving an account card lives apart from the screen: the screen's coroutine is
 * cancelled together with the composition, while an edit must not be cancelled —
 * the person went "back" precisely so that the folder ticks were saved.
 */
private val editorScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/** Admin section tabs — like the "Junk" / "People" buttons in the web. */
enum class AdminTab(val label: String) {
    USERS(t("Учётки", "Users")),

    // People come first: names on photos are edited more often than junk labels
    FACES(t("Люди", "People")),

    // "Duplicates" before "Junk": duplicates are removed more often, it is the first place the admin goes
    DUPS(t("Дубли", "Dups")),
    TRASH(t("Мусор", "Junk")),
    OTHER(t("Прочее", "Other")),
}

/**
 * The admin section — the same as the administrator panel in the web, but on the
 * phone: a list of accounts, creation, passwords, flags, available folders and
 * albums.
 *
 * Why a separate screen and not a block in the settings: this is not "settings in
 * general" but managing people. The entry is the wrench next to the gear, visible
 * to the admin only.
 */
@OptIn(ExperimentalMaterialApi::class)
@Composable
fun AdminScreen(
    onBack: () -> Unit,
    onChanged: () -> Unit = {},
) {
    val context = LocalContext.current
    val repo = remember { GalleryRepository(context) }
    val scope = rememberCoroutineScope()

    var users by remember { mutableStateOf<List<AdminUser>>(emptyList()) }
    var roots by remember { mutableStateOf<List<String>>(emptyList()) }
    var albums by remember { mutableStateOf<List<VAlbum>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    /** null — the list; otherwise the account being edited (id = -1 means "new"). */
    var editing by remember { mutableStateOf<AdminUser?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    /** The section tab: accounts, junk, people, misc (global handles). */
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

    // the system "back" from the editor returns to the list, not to the gallery
    BackHandler(enabled = editing != null) { editing = null }
    // from another tab — back to the accounts, and only then to the gallery
    BackHandler(enabled = editing == null && tab != AdminTab.USERS) { tab = AdminTab.USERS }

    Box(
        Modifier
            .fillMaxSize()
            .background(WebColors.Bg)
            .statusBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            // ---- header
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = t("Назад", "Back"),
                    tint = WebColors.Muted,
                    modifier =
                        Modifier
                            .size(22.dp)
                            .clickable {
                                if (editing != null) {
                                    editing = null
                                } else if (tab != AdminTab.USERS) {
                                    tab = AdminTab.USERS
                                } else {
                                    onBack()
                                }
                            },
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
                    modifier = Modifier.weight(1f),
                )
            }

            message?.let { m ->
                Text(
                    m,
                    color = WebColors.Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
                )
            }

            // ---- section tabs
            if (editing == null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AdminTab.values().forEach { item ->
                        AdminChip(item.label, tab == item) { tab = item }
                    }
                }
            }

            // The classic "pull to refresh": the button in the header was redundant
            // and took space where it is already tight.
            val pull =
                rememberPullRefreshState(
                    refreshing = loading,
                    onRefresh = { scope.launch { reload() } },
                )
            Box(
                Modifier
                    .fillMaxSize()
                    .weight(1f)
                    .pullRefresh(pull),
            ) {
                val u = editing
                if (u == null) {
                    when (tab) {
                        AdminTab.USERS ->
                            UserList(
                                users = users,
                                loading = loading,
                                error = error,
                                onPick = { editing = it },
                                onCreate = { editing = AdminUser(id = -1) },
                                onRetry = { scope.launch { reload() } },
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
                        },
                    )
                }
                // we do not draw our own ring on top of the stock indicator: it sits in the middle of the screen
                RefreshSpinner(rememberHeldRefreshing(loading))
            }
        }
    }
}

/** The account list: name, flags, when created. Tap — edit. */
@Composable
private fun UserList(
    users: List<AdminUser>,
    loading: Boolean,
    error: String?,
    onPick: (AdminUser) -> Unit,
    onCreate: () -> Unit,
    onRetry: () -> Unit,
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
        verticalArrangement = Arrangement.spacedBy(6.dp),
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
                contentAlignment = Alignment.Center,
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
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UserAvatar(u)
                Spacer(Modifier.width(10.dp))
                Text(
                    userTitle(u),
                    color = WebColors.Text,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (u.isAdmin) Badge(t("админ", "admin"), WebColors.AccentText, WebColors.AccentSoft)
                if (u.disabled) {
                    Spacer(Modifier.width(4.dp))
                    Badge(t("заблокирован", "blocked"), WebColors.Bad, WebColors.Panel2)
                }
                // The password was issued, but the person has not set their own yet
                if (u.mustChange) {
                    Spacer(Modifier.width(4.dp))
                    Badge(t("временный пароль", "temp password"), WebColors.Muted, WebColors.Panel2)
                }
                Spacer(Modifier.width(10.dp))
                // The connection dot: green — the person is in the app or the web right
                // now, grey — has not signed in for more than five minutes.
                Box(
                    Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(
                            if (u.online) Color(0xFF4CC46A) else WebColors.Line,
                        ),
                )
            }
        }
    }
}

/**
 * A mini photo of the account owner. The server looks for a person with the same
 * name in "People" and returns the face cover; if there is none — we draw a
 * circle with the initials.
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
        contentAlignment = Alignment.Center,
    ) {
        if (src != null) {
            AsyncImage(
                model = src,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                initialOf(u),
                color = WebColors.Muted,
                fontSize = 14.sp,
            )
        }
    }
}

/** A circle with the person's face from "People": the server returns the cluster cover. */
@Composable
private fun FaceAvatar(clusterId: Long) {
    val context = LocalContext.current
    val src =
        remember(clusterId) {
            ApiFactory.absolute(context, "/api/face/cover/$clusterId")
        }
    Box(
        Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(WebColors.Panel2),
        contentAlignment = Alignment.Center,
    ) {
        if (src != null) {
            AsyncImage(
                model = src,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text("?", color = WebColors.Muted, fontSize = 12.sp)
        }
    }
}

/** The pencil: we do not pull material-icons-extended into the build, we draw it ourselves. */
@Composable
private fun PencilGlyph(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.09f
        // the pencil body along the diagonal
        val p =
            Path().apply {
                moveTo(w * 0.22f, h * 0.78f)
                lineTo(w * 0.68f, h * 0.30f)
                lineTo(w * 0.80f, h * 0.42f)
                lineTo(w * 0.34f, h * 0.90f)
                close()
            }
        drawPath(p, color = tint, style = Stroke(width = stroke))
        // the lead
        drawLine(
            tint,
            start = Offset(w * 0.22f, h * 0.78f),
            end = Offset(w * 0.18f, h * 0.94f),
            strokeWidth = stroke,
        )
        // the eraser at the other end
        drawLine(
            tint,
            start = Offset(w * 0.68f, h * 0.30f),
            end = Offset(w * 0.78f, h * 0.20f),
            strokeWidth = stroke * 1.6f,
        )
    }
}

/** What the person is called: first and last name, and the login only if there is no name. */
private fun userTitle(u: AdminUser): String = userDisplayName(u.firstName, u.lastName, u.fullName, u.username)

/** The first letter of the name (or login) when there is no photo. */
private fun initialOf(u: AdminUser): String = userInitial(u.firstName, u.username)

@Composable
private fun Badge(
    text: String,
    color: Color,
    bg: Color,
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(text, color = color, fontSize = 10.sp)
    }
}

/**
 * The account editor: password, flags, folders, albums. We save everything at
 * once — on a phone one button is clearer than four ("flags", "folders",
 * "albums"…).
 */
@Composable
private fun UserEditor(
    user: AdminUser,
    isNew: Boolean,
    allRoots: List<String>,
    albums: List<VAlbum>,
    repo: GalleryRepository,
    onDone: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf(if (isNew) "" else user.username) }
    // The login of an existing account is a separate field: it changes only with the
    // confirm button, an auto-check is unacceptable here (this is a sign-in, not a label).
    var loginText by remember(user.id) { mutableStateOf(if (isNew) "" else user.username) }
    var loginAsk by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var passVisible by remember { mutableStateOf(false) }
    var isAdmin by remember { mutableStateOf(user.isAdmin) }
    var disabled by remember { mutableStateOf(user.disabled) }
    var albumsOnly by remember { mutableStateOf(user.albumsOnly) }
    // Personal media rights: without the admin panel, only the eye and the bin in the viewer.
    var canHide by remember { mutableStateOf(user.canHide) }
    var canDelete by remember { mutableStateOf(user.canDelete) }
    // upload from the phone: a tick plus a quota in gigabytes (0 — same as everyone)
    var phoneUpload by remember { mutableStateOf(user.phoneUpload) }
    var phoneQuotaGb by remember {
        mutableStateOf(if (user.phoneQuota > 0) (user.phoneQuota / GB).toInt() else 0)
    }
    // the quota field text is separate from the number: "" in the field is 0, not a reset of the input
    var quotaText by remember {
        mutableStateOf(if (user.phoneQuota > 0) (user.phoneQuota / GB).toString() else "0")
    }
    var phoneInfo by remember { mutableStateOf("") }

    // How much the person already occupies — one can see at once whether the quota should be raised.
    LaunchedEffect(user.id, isNew) {
        if (isNew) {
            return@LaunchedEffect
        }
        val st = repo.adminUploadState(user.id)
        phoneInfo =
            if (st == null) {
                ""
            } else {
                t("Занято ", "Used ") + humanSize(st.used) + t(" из ", " of ") +
                    humanSize(st.quota) + t(" · файлов ", " · files ") + st.files +
                    t(" · папка ", " · folder ") + (st.folder ?: "—")
            }
    }
    var chosenRoots by remember {
        // for the admin everything is available by definition, so we draw everything ticked
        mutableStateOf(if (user.isAdmin) allRoots.toSet() else user.roots.toSet())
    }
    var chosenDeny by remember { mutableStateOf(user.deny.toSet()) }
    // kinship roles: cluster_id → word ("тёща", "папа"). The key is the person, it is
    // simpler to fill in: the list of names already exists, only the word is missing
    var kinRoles by remember {
        // one person may have several roles ("brother, friend") — we join them
        mutableStateOf(
            user.kin.groupBy { it.clusterId }
                .mapValues { (_, v) -> v.joinToString(", ") { it.term } },
        )
    }
    var kinFaces by remember { mutableStateOf<List<FaceCluster>>(emptyList()) }
    // The login is what one signs in with; below are the first name, the last name and the birth date.
    var firstName by remember { mutableStateOf(user.firstName) }
    var lastName by remember { mutableStateOf(user.lastName) }
    // The birth date is stored as "1981-11-28" or "--11-28".
    var birth by remember { mutableStateOf(birthFmt(user.birth)) }
    // Two card tabs: 0 — general settings, 1 — kinship roles.
    var uTab by remember(user.id) { mutableStateOf(0) }
    var kinFilter by remember { mutableStateOf("") }
    var chosenAlbums by remember {
        // the admin sees all albums — which means the ticks of everyone as well
        mutableStateOf(
            if (user.isAdmin) {
                albums.map { it.id }.toSet()
            } else {
                albums.filter { user.id in it.userIds }.map { it.id }.toSet()
            },
        )
    }

    // Which album folders the admin expanded by hand. All are collapsed by default:
    // the album shelf is long, and expanded folders with ticks pushed the list two
    // screens down. One set, not an "open/closed" pair: with two sets a repeated
    // collapse did not work (the old "open" mark overrode the new "closed" one).
    val albumOpen = remember { mutableStateOf(setOf<String>()) }

    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    // autosave: any edit sets dirty, and after 900 ms of silence it goes to the server
    var dirty by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var savedText by remember { mutableStateOf("") }
    // "saved" — a quiet caption without a plate: it appeared and went away.
    LaunchedEffect(savedText) {
        if (savedText.isNotBlank()) {
            kotlinx.coroutines.delay(2000)
            savedText = ""
        }
    }
    // The password generated by the server on creation: shown once in a dialog.
    var newPwd by remember { mutableStateOf<String?>(null) }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current

    // Named people — once per screen: there are several dozen of them.
    LaunchedEffect(Unit) {
        val (data, _) =
            repo.adminFaces(
                minSize = 1,
                unnamedOnly = false,
                offset = 0,
                limit = 2000,
            )
        kinFaces = (data?.clusters ?: emptyList()).filter { !it.name.isNullOrBlank() }
    }

    fun push(
        create: Boolean,
        quiet: Boolean,
    ) {
        if (saving) return
        error = null
        if (create && name.trim().length < 2) {
            error = t("Имя: минимум 2 символа", "Name: at least 2 characters")
            return
        }
        // An empty field is a legitimate choice: the server will invent a temporary password itself.
        if (create && password.isNotEmpty() && password.length < 8) {
            error = t("Пароль: минимум 8 символов", "Password: at least 8 characters")
            return
        }
        // We save in a scope that lives longer than the screen: "back" is not a
        // cancellation of the edit. Otherwise the last folder tick died together with
        // the screen coroutine and the person saw an empty tree on the next visit.
        editorScope.launch {
            saving = true
            if (!quiet) busy = true
            val req =
                if (create) {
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
                        canDelete = canDelete,
                    )
                } else {
                    AdminUserRequest(
                        action = "update",
                        id = user.id,
                        // the password lives separately: half of what was typed must not be saved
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
                        canDelete = canDelete,
                    )
                }
            val (data, err) = repo.adminUser(req)
            if (data == null) {
                saving = false
                busy = false
                error = err
                return@launch
            }
            // album access — by separate requests, changed ones only
            val uid =
                if (create) {
                    data.users.firstOrNull { it.username == name.trim() }?.id ?: 0L
                } else {
                    user.id
                }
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
                    // We show the password once and do not close it ourselves: it must have
                    // time to reach the person, and "created" without a password is useless.
                    newPwd = gen
                }
            } else {
                // We take the roles from the answer: if the card managed to be redrawn,
                // the old word must not stay in the field.
                data.users.firstOrNull { it.id == user.id }?.let { fresh ->
                    kinRoles =
                        fresh.kin.groupBy { it.clusterId }
                            .mapValues { (_, v) -> v.joinToString(", ") { it.term } }
                }
                savedText = t("сохранено", "saved")
            }
        }
    }

    // A pause after the last edit — and then to the server. No "Save" button at all.
    // Left the field — we send at once: the pause must not wait until the person
    // leaves the screen, otherwise the last edit was lost.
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

    // Leaving the screen must not cancel the edit: "back" after ticking folders is
    // exactly "save and exit", not "forget". We send it off in a scope that lives
    // longer than the composition, and wait for the current save so that the second
    // request does not overtake the first.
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

    /** The password is the only thing that cannot be saved on the fly: an explicit gesture is needed. */
    fun setPassword() {
        if (saving || password.isBlank()) return
        scope.launch {
            saving = true
            val (data, err) =
                repo.adminUser(
                    AdminUserRequest(action = "update", id = user.id, password = password),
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

    /** Changing the login: a separate gesture and confirmation — it is what the person signs in with. */
    fun changeLogin() {
        if (saving || isNew) return
        val want = loginText.trim()
        if (want.isEmpty() || want == user.username) return
        scope.launch {
            saving = true
            val (data, err) =
                repo.adminUser(
                    AdminUserRequest(action = "update", id = user.id, username = want),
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
            // Focus left the card's fields (a tap on a tick, leaving the screen) — we
            // do not wait for the pause to end, we send at once.
            .onFocusChanged { if (!it.hasFocus && dirty && !saving) flush++ },
    ) {
        // The tabs are the first thing one sees: they switch the whole card, and looking
        // for them under the login field was inconvenient. Everything about matching
        // people and roles lives in the second tab so as not to mix with the password.
        if (!isNew) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AdminChip(t("Общие", "General"), uTab == 0) { uTab = 0 }
                AdminChip(t("Родные и близкие", "Family and friends"), uTab == 1) { uTab = 1 }
                // Albums get a separate tab: on the general one they drowned under the
                // rights and the folders, and the list is long and used most often.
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
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        } else if (uTab == 0) {
            // Actions on the account — above the login field: at the very bottom of the
            // card they had to be looked for by scrolling the whole screen.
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
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(8.dp))

            // The login is edited explicitly: autosave by letters would break the
            // sign-in. The pencil sits in the field itself on the right: a separate
            // "Change login" button took a line and looked like another field.
            val loginChanged =
                loginText.trim().isNotEmpty() &&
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
                        contentAlignment = Alignment.Center,
                    ) {
                        PencilGlyph(
                            tint = if (on) WebColors.Accent else WebColors.Muted,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
        }

        // The password right under the login: it is the second half of the sign-in,
        // while the name and the birth date have nothing to do with access.
        if (uTab == 0 || isNew) {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = {
                    Text(
                        if (isNew) {
                            t(
                                "Пароль (пусто — сгенерирую сам)",
                                "Password (blank — generate one)",
                            )
                        } else {
                            t("Новый пароль (пусто — не менять)", "New password (blank — keep)")
                        },
                        fontSize = 11.sp,
                        color = WebColors.Muted,
                    )
                },
                singleLine = true,
                enabled = !busy,
                visualTransformation =
                    if (passVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                trailingIcon = {
                    // The eye as in the web (lucide): closed — an eyelid with lashes, open —
                    // an eye outline with a pupil. A text label crept into the layout.
                    Box(
                        Modifier
                            .size(34.dp)
                            .clickable { passVisible = !passVisible },
                        contentAlignment = Alignment.Center,
                    ) {
                        EyeGlyph(open = passVisible, tint = WebColors.Muted, modifier = Modifier.size(20.dp))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            // The password is the only field that cannot save itself: half of what was
            // typed would go to the server. So an explicit button, and for accounts only.
            if (!isNew && password.isNotBlank()) {
                TextButton(onClick = { setPassword() }, enabled = !saving) {
                    Text(t("Задать пароль", "Set password"), fontSize = 13.sp)
                }
            }
        }

        if (uTab == 0 || isNew) {
            // The login is for signing in, while here it is the human name: "Владимир".
            // Empty — only the login remains in the list.
            OutlinedTextField(
                value = firstName,
                onValueChange = {
                    firstName = it
                    dirty = true
                },
                label = { Text(t("Имя", "First name"), fontSize = 11.sp, color = WebColors.Muted) },
                placeholder = { Text(t("Владимир", "Vladimir"), fontSize = 13.sp) },
                singleLine = true,
                enabled = !busy,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = lastName,
                onValueChange = {
                    lastName = it
                    dirty = true
                },
                label = { Text(t("Фамилия", "Last name"), fontSize = 11.sp, color = WebColors.Muted) },
                placeholder = { Text(t("Алешков", "Aleshkov"), fontSize = 13.sp) },
                singleLine = true,
                enabled = !busy,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = birth,
                onValueChange = {
                    birth = it
                    dirty = true
                },
                label = { Text(t("Дата рождения", "Date of birth"), fontSize = 11.sp, color = WebColors.Muted) },
                // The hint is about one's own format too: Russian writes the day first,
                // English is more used to the year in front.
                placeholder = {
                    Text(
                        t("28.11.1981 или 28.11", "1981-11-28 or 11-28"),
                        fontSize = 13.sp,
                    )
                },
                singleLine = true,
                enabled = !busy,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))

            Spacer(Modifier.height(10.dp))
            SectionLabel(t("Права", "Permissions"))
            CheckRow(t("Администратор", "Administrator"), isAdmin, !busy) {
                isAdmin = it
                // we enable the admin — and show at once that everything is available to them
                if (it) {
                    chosenRoots = allRoots.toSet()
                    chosenDeny = emptySet()
                    chosenAlbums = albums.map { a -> a.id }.toSet()
                }
                dirty = true
            }
            CheckRow(t("Заблокирован", "Blocked"), disabled, !busy) {
                disabled = it
                dirty = true
            }
            CheckRow(
                t("Только альбомы", "Albums only"),
                albumsOnly,
                !busy && !isAdmin,
                hint = if (isAdmin) t("Администратор видит всё", "Administrators see everything") else null,
            ) {
                albumsOnly = it
                dirty = true
            }
            // Short and without full rights: the person gets only two icons in the viewer —
            // the eye and the bin. The admin does not need ticks.
            CheckRow(
                t("Может скрывать фото", "Can hide photos"),
                canHide,
                !busy && !isAdmin,
                hint = if (isAdmin) t("Администратор может всё", "Administrators can do everything") else null,
            ) {
                canHide = it
                dirty = true
            }
            CheckRow(
                t("Может удалять фото", "Can delete photos"),
                canDelete,
                !busy && !isAdmin,
                hint = if (isAdmin) t("Администратор может всё", "Administrators can do everything") else null,
            ) {
                canDelete = it
                dirty = true
            }

            Spacer(Modifier.height(10.dp))
            SectionLabel(t("Фото с телефона", "Photos from phone"))
            // Without the tick the /api/upload/* handles answer 403 — the section simply
            // will not appear in the person's settings.
            CheckRow(
                t("Загружать фото и видео с телефона", "Upload photos and videos from phone"),
                phoneUpload,
                !busy,
            ) {
                phoneUpload = it
                dirty = true
            }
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
                    textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp),
                )
                if (phoneInfo.isNotBlank()) {
                    Text(phoneInfo, color = WebColors.Muted, fontSize = 11.sp)
                }
            }

            Spacer(Modifier.height(10.dp))
            SectionLabel(t("Доступные каталоги", "Visible folders"))
            Text(
                if (isAdmin) {
                    t(
                        "Администратор видит все каталоги — галочки стоят для наглядности и не снимаются.",
                        "Administrators see every folder — ticks are shown for clarity and cannot be cleared.",
                    )
                } else {
                    t(
                        "Можно отметить отдельные папки; выбранная папка открывает и все её подпапки. " +
                            "Подпапку внутри отмеченной можно снять галочкой — она станет исключением.",
                        "Individual folders can be ticked; a ticked folder includes all its subfolders. " +
                            "A subfolder inside a ticked one can be unticked — it becomes an exception.",
                    )
                },
                color = WebColors.Muted,
                fontSize = 11.sp,
            )
            if (allRoots.isEmpty()) {
                Text(t("Корни не найдены", "No roots found"), color = WebColors.Muted, fontSize = 12.sp)
            } else {
                RootsTree(
                    repo = repo,
                    allRoots = allRoots,
                    initial = chosenRoots,
                    initialDeny = chosenDeny,
                    enabled = !busy && !isAdmin,
                ) { r, d ->
                    chosenRoots = r
                    chosenDeny = d
                    dirty = true
                }
            }
        }

        // The "Albums" tab: access to the shelf only. Nothing about the sign-in and
        // rights — those are edited on "General", and mixing the two was inconvenient.
        if (uTab == 2) {
            Spacer(Modifier.height(10.dp))
            SectionLabel(t("Доступные альбомы", "Visible albums"))
            if (albums.isEmpty()) {
                Text(
                    t(
                        "Альбомов нет — создайте их в галерее",
                        "No albums — create them in the gallery",
                    ),
                    color = WebColors.Muted,
                    fontSize = 12.sp,
                )
            } else {
                val one: @Composable (VAlbum, Int) -> Unit = { a, indent ->
                    Row(Modifier.fillMaxWidth().padding(start = indent.dp)) {
                        CheckRow(
                            a.displayName + if (a.count > 0) " · ${a.count}" else "",
                            a.id in chosenAlbums,
                            !busy && !isAdmin,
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
                            open = open,
                        ) {
                            albumOpen.value =
                                if (open) {
                                    albumOpen.value - folder.key
                                } else {
                                    albumOpen.value + folder.key
                                }
                        }
                        if (open) folder.albums.forEach { a -> one(a, 26) }
                    } else {
                        one(folder.albums[0], 0)
                    }
                }
            }
        }

        if (uTab == 1) {
            // No heading needed: the tab above already names the section.
            Text(
                t(
                    "Слева человек, справа — кто он вам. Пишите так, как говорите: " +
                        "папа, мама, тёща, тесть. Список личный: у каждого пользователя свой. " +
                        "В поиске работают падежи — «шашлыки с тёщей», «фото мамы».",
                    "On the left a person, on the right who they are to you. Write it the way " +
                        "you say it: dad, mum, mother-in-law. The list is per user. " +
                        "Search understands cases: “barbecue with mother-in-law”.",
                ),
                color = WebColors.Muted,
                fontSize = 11.sp,
            )
            if (kinFaces.isEmpty()) {
                Text(
                    t("Именованных людей нет", "No named people yet"),
                    color = WebColors.Muted,
                    fontSize = 12.sp,
                )
            } else {
                OutlinedTextField(
                    value = kinFilter,
                    onValueChange = { kinFilter = it },
                    label = { Text(t("Найти человека", "Find a person")) },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                val needle = kinFilter.trim().lowercase()
                val shown =
                    kinFaces.filter { f ->
                        val nm = (f.name ?: "").lowercase()
                        needle.isEmpty() || nm.contains(needle) || kinRoles[f.id] != null
                    }
                Text(
                    t(
                        "заполнено: ${kinRoles.size}",
                        "filled: ${kinRoles.size}",
                    ),
                    color = WebColors.Muted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                )
                shown.forEach { f ->
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // The face first, then the name: a person recognises a relative
                            // from a photo faster than from a caption.
                            FaceAvatar(f.id)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                f.name ?: "#${f.id}",
                                fontSize = 13.sp,
                                // in the dark theme the name must not blend into the background
                                color = WebColors.Text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            OutlinedTextField(
                                value = kinRoles[f.id] ?: "",
                                onValueChange = { v ->
                                    val s = v.trim()
                                    kinRoles =
                                        if (s.isEmpty()) {
                                            kinRoles - f.id
                                        } else {
                                            kinRoles + (f.id to s)
                                        }
                                    dirty = true
                                },
                                placeholder = { Text(t("папа, тёща, друг…", "dad, in-law, friend…"), fontSize = 12.sp) },
                                singleLine = true,
                                enabled = !busy,
                                modifier = Modifier.width(160.dp),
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
                contentAlignment = Alignment.Center,
            ) {
                if (busy) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Text(t("Создать", "Create"), color = Color.White, fontSize = 14.sp)
                }
            }
        } else {
            // There is no "Save" button: everything goes off by itself 900 ms after an
            // edit, only an honest status here — so it is visible that the data went.
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (saving) {
                    CircularProgressIndicator(
                        color = WebColors.Muted,
                        strokeWidth = 1.6.dp,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(t("сохраняю…", "saving…"), color = WebColors.Muted, fontSize = 12.5.sp)
                } else if (savedText.isNotBlank()) {
                    // At rest there is no caption: "changes save themselves" at the bottom
                    // of the card only got in the way of reading.
                    Text(
                        savedText,
                        color = WebColors.Muted,
                        fontSize = 11.sp,
                        modifier = Modifier.alpha(0.7f),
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
                        t(
                            "Передайте его человеку. При первом входе приложение попросит " +
                                "сменить пароль на свой.",
                            "Give it to the person. On first sign-in the app will ask to " +
                                "change it.",
                        ),
                        fontSize = 13.sp,
                        color = WebColors.Muted,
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
            },
        )
    }

    // Confirmation of the login change: the old one stops working at once.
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
                            " Password and photos stay.",
                    ),
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        loginAsk = false
                        changeLogin()
                    },
                    enabled = !saving,
                ) { Text(t("Изменить", "Change"), color = WebColors.Accent) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        loginText = user.username
                        loginAsk = false
                    },
                    enabled = !saving,
                ) { Text(t("Отмена", "Cancel")) }
            },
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
                        "“${user.username}” will no longer be able to sign in. Albums stay.",
                    ),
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
            },
        )
    }
}

/**
 * A folder tree with ticks — like in the web admin (`/api/admin/tree`).
 * Subfolders are loaded on demand, when expanded: the tree can be large, and
 * there is no point in dragging all of it to the phone at once.
 */
@Composable
private fun RootsTree(
    repo: GalleryRepository,
    allRoots: List<String>,
    initial: Set<String>,
    initialDeny: Set<String>,
    enabled: Boolean,
    onChange: (Set<String>, Set<String>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var checked by remember { mutableStateOf(initial) }
    var deny by remember { mutableStateOf(initialDeny) }
    // By default the tree is collapsed: there are many folders, and an expanded tree
    // pushed the album list two or three screens down. So that it does not look like
    // "everything fell off all folders", a collapsed branch shows how many marks are
    // inside (the counter is drawn by RootNode).
    var expanded by remember { mutableStateOf(emptySet<String>()) }
    var children by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }

    fun toggleExpand(path: String) {
        if (path in expanded) {
            expanded = expanded - path
            return
        }
        expanded = expanded + path
        // children are cached: a repeated expansion needs no request
        if (children[path] == null) {
            scope.launch {
                val list = repo.adminTree(path)
                children = children + (path to list)
            }
        }
    }

    /**
     * A parent's tick propagates to subfolders, but the subfolders stay live ticks:
     * any of them can be crossed out individually.
     */
    fun toggleCheck(
        path: String,
        on: Boolean,
    ) {
        var c = checked
        var d = deny
        if (on) {
            // enabling: we remove the cross from itself and from all descendants
            d = d.filterNot { it == path || it.startsWith("$path/") }.toSet()
            if (coveredBy(path, c) == null) c = c + path
        } else if (path in c) {
            // it had its own tick — we remove it (the descendants become unavailable)
            c = c - path
        } else if (coveredBy(path, c) != null) {
            // enabled by the parent — we cross out exactly this folder
            d = d + path
        }
        checked = c
        deny = d
        onChange(c, d)
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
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
                fontSize = 11.sp,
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
                onToggleCheck = { p, on -> toggleCheck(p, on) },
            )
        }
    }
}

/** One tree row: an arrow, a tick, the name, the full path. */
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
    onToggleCheck: (String, Boolean) -> Unit,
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
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // the triangle is larger and has a 36dp target: the small one was hard to hit with a finger
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { onToggleExpand(path) },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (isOpen) "\u25BE" else "\u25B8",
                color = if (isOpen) WebColors.Accent else WebColors.Muted,
                fontSize = 19.sp,
            )
        }
        Checkbox(
            checked = isChecked,
            onCheckedChange = { onToggleCheck(path, it) },
            enabled = enabled,
        )
        // A collapsed branch with marks inside: we show their number, otherwise it is
        // unclear where exactly access was granted.
        val insideMarks =
            if (isOpen) {
                0
            } else {
                (
                    checked.count { it.startsWith("$path/") } +
                        deny.count { it.startsWith("$path/") }
                )
            }
        Column(Modifier.weight(1f)) {
            Text(
                if (insideMarks > 0) "${rootTitle(path)} · $insideMarks" else rootTitle(path),
                fontSize = 13.sp,
                textDecoration = if (den != null) TextDecoration.LineThrough else null,
                color =
                    when {
                        den != null -> WebColors.Bad
                        cov != null -> WebColors.Muted
                        else -> WebColors.Text
                    },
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
                modifier = Modifier.padding(start = ((level + 1) * 14 + 26).dp, top = 2.dp, bottom = 2.dp),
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
                    onToggleCheck = onToggleCheck,
                )
            }
        }
    }
}

/** A small chip button in the tree toolbar row. */
@Composable
private fun ToolChip(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(WebColors.Panel2)
            .border(1.dp, WebColors.Line, RoundedCornerShape(7.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text,
            color = if (enabled) WebColors.Accent else WebColors.Muted,
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, fontSize = 12.sp, color = WebColors.Muted)
}

/** A row with a checkbox; hint — the second line in small grey. */
@Composable
private fun CheckRow(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    hint: String? = null,
    small: Boolean = false,
    onCheck: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheck(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onCheck(it) },
            enabled = enabled,
        )
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = if (small) 12.5.sp else 14.sp,
                color = if (enabled) WebColors.Text else WebColors.Muted,
            )
            hint?.let { Text(it, fontSize = 11.sp, color = WebColors.Muted) }
        }
    }
}

/**
 * The wrench for entering the admin section. We draw it ourselves: the basic
 * Material icon set has no "Build", and pulling material-icons-extended into the
 * build for one icon is not allowed (we already did that with the heart).
 */
@Composable
fun WrenchIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    // A real wrench from the resource: a handle plus an open head. Our own drawn
    // version read as "a key to something unclear".
    Icon(
        painter = painterResource(R.drawable.ic_wrench),
        contentDescription = null,
        tint = tint,
        modifier = modifier,
    )
}

/**
 * The "show password" eye. The geometry repeats the web version (lucide): closed
 * — an eyelid with four lashes, open — an eye outline with a pupil. Drawn on
 * Canvas because we do not pull material-icons-extended into the build.
 */
@Composable
private fun EyeGlyph(
    open: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val s = size.minDimension / 24f
        val w = 1.9f * s

        fun pt(
            x: Float,
            y: Float,
        ) = Offset(x * s, y * s)
        val st = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (open) {
            val eye =
                Path().apply {
                    moveTo(2.2f * s, 12f * s)
                    cubicTo(6.4f * s, 6.4f * s, 17.6f * s, 6.4f * s, 21.8f * s, 12f * s)
                    cubicTo(17.6f * s, 17.6f * s, 6.4f * s, 17.6f * s, 2.2f * s, 12f * s)
                    close()
                }
            drawPath(eye, tint, style = st)
            drawCircle(tint, radius = 3f * s, center = pt(12f, 12f), style = st)
        } else {
            val lid =
                Path().apply {
                    moveTo(2f * s, 8.2f * s)
                    cubicTo(6f * s, 18.4f * s, 18f * s, 18.4f * s, 22f * s, 8.2f * s)
                }
            drawPath(lid, tint, style = st)
            val from = arrayOf(4f to 15.2f, 20f to 15.2f, 9f to 18f, 15f to 18f)
            val to = arrayOf(5.7f to 13f, 18.3f to 13f, 9.7f to 14.8f, 14.3f to 14.8f)
            for (i in from.indices) {
                drawLine(
                    tint,
                    pt(from[i].first, from[i].second),
                    pt(to[i].first, to[i].second),
                    strokeWidth = w,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

/** A gigabyte in bytes — the upload quota is set in gigabytes. */
private const val GB = 1024L * 1024 * 1024

/** An album folder in the access list: a shared title header and its albums. */
private data class AlbumFolder(val key: String, val albums: List<VAlbum>)

/** The album layout into folders: the rule lives in logic, the UI model here. */
private fun albumFolders(albums: List<VAlbum>): List<AlbumFolder> =
    albumFoldersByTitle(albums.map { it.displayName })
        .map { f -> AlbumFolder(f.key, f.indexes.map(albums::get)) }

/** A folder row: a triangle, the name and how many ticks are inside. */
@Composable
private fun FolderRow(
    title: String,
    chosen: Int,
    total: Int,
    open: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(7.dp))
            .clickable { onToggle() }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
            Text(
                if (open) "\u25BE" else "\u25B8",
                color = if (open) WebColors.Accent else WebColors.Muted,
                fontSize = 17.sp,
            )
        }
        Text(title, fontSize = 13.sp, color = WebColors.Text)
        Spacer(Modifier.weight(1f))
        Text(
            if (chosen > 0) "$chosen / $total" else "$total",
            color = WebColors.Muted,
            fontSize = 11.sp,
            modifier = Modifier.padding(end = 6.dp),
        )
    }
}
