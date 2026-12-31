package ru.volk.gallerymobile.data

import com.google.gson.annotations.SerializedName
import ru.volk.gallerymobile.ui.Lang
import ru.volk.gallerymobile.ui.t

/**
 * Контракт API фотогалереи (проверен вживую 2026-12-20).
 *
 * База: http://<host>:8091/
 * Авторизация: POST api/login {username, password, remember} -> token.
 * Дальше либо заголовок "Authorization: Bearer <token>", либо ?token=<token>.
 * Все ответы JSON, ошибки — {"error": "..."} с кодом 4xx.
 */
/** Расширения, которые сервер считает видео (совпадает с VID_EXTS в app.py). */
private val VIDEO_EXTS = setOf(
    "mp4", "m4v", "mov", "avi", "mkv", "webm", "3gp", "3g2", "mpg", "mpeg",
    "wmv", "flv", "ts", "mts", "m2ts", "ogv"
)

data class Photo(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("name") val name: String? = null,
    @SerializedName("title") val title: String? = null,
    @SerializedName("path") val path: String? = null,
    @SerializedName("thumb") val thumb: String? = null,
    @SerializedName("full") val full: String? = null,
    @SerializedName("width") val width: Int? = null,
    @SerializedName("height") val height: Int? = null,
    @SerializedName("w") val w: Int? = null,
    @SerializedName("h") val h: Int? = null,
    @SerializedName("size") val size: Long? = null,
    @SerializedName("date") val date: String? = null,
    @SerializedName("ts") val ts: Double? = null,
    @SerializedName("faces") val faces: Int? = null,
    @SerializedName("score") val score: Double? = null,
    @SerializedName("cos") val cos: Double? = null,
    /** "photo" или "video" — сервер различает с версии с поддержкой видео. */
    @SerializedName("kind") val kind: String? = null,
    /** Длительность ролика в секундах (у фото null). */
    @SerializedName("duration") val duration: Double? = null,
    /** Лежит ли файл в личном избранном (сервер считает по текущему пользователю). */
    @SerializedName("fav") val fav: Boolean = false,
    /** Скрыт от всех (видит только админ); у не-админа такие файлы просто не приходят. */
    @SerializedName("hidden") val hidden: Boolean = false,
    /**
     * Место съёмки: ближайший город из справочника сервера (может быть пусто —
     * тогда остаются только координаты, а если нет и их, поле null).
     */
    @SerializedName("place") val place: String? = null,
    @SerializedName("lat") val lat: Double? = null,
    @SerializedName("lon") val lon: Double? = null,
    /**
     * Можно ли скрыть/удалить именно этот файл. В своём личном каталоге
     * сервер разрешает и то и другое каждому — каталог создаётся с учёткой.
     */
    @SerializedName("can_hide") val canHide: Boolean = false,
    @SerializedName("can_delete") val canDelete: Boolean = false
) {
    val displayTitle: String get() = title ?: name ?: "Без названия"

    /**
     * Видео ли это. Поле kind приходит с сервера, но старые версии бэкенда
     * его не отдают — тогда остаётся расширение файла.
     */
    val isVideo: Boolean
        get() = kind == "video" || (kind == null && ext in VIDEO_EXTS)

    private val ext: String
        get() = (name ?: path ?: "").substringAfterLast('.', "").lowercase()

    /** "1:07" или "1:02:03" — то же форматирование, что в вебе. */
    val durationText: String?
        get() {
            val sec = (duration ?: return null).toInt()
            if (sec <= 0) return null
            val h = sec / 3600
            val m = (sec % 3600) / 60
            val s = sec % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
        }

    /**
     * Альбом (папка), где лежит фото. Сервер отдаёт полный путь, например
     * `/photos/public/2013/IMG_1.jpg` → «2013», `/photos/user/vovten/sync/a.jpg`
     * → «vovten/sync». Первый сегмент после /photos/ — корень (public/user),
     * он неинтересен, а имя файла — тем более.
     */
    val album: String?
        get() {
            val raw = path ?: return null
            val parts = raw.trim('/').split('/').filter { it.isNotEmpty() }
            if (parts.size < 3) return null
            val rel = parts.drop(1).dropLast(1) // без корня и без имени файла
            return rel.joinToString("/").ifEmpty { null }
        }

    /**
     * Строка места для просмотра: «📍 Омск» или «📍 54.9837, 73.3770».
     * Города нет — координаты всё равно полезны; нет и их — строки не будет.
     */
    val placeText: String?
        get() {
            place?.takeIf { it.isNotBlank() }?.let { return it }
            val la = lat
            val lo = lon
            if (la == null || lo == null) return null
            return String.format("%.4f, %.4f", la, lo)
        }

    /** Есть ли по чему искать: город кликабелен, голые координаты — нет. */
    val placeSearchable: Boolean get() = !place.isNullOrBlank()

    val pixels: String?
        get() {
            val ww = width ?: w
            val hh = height ?: h
            return if (ww != null && hh != null && ww > 0 && hh > 0) "$ww×$hh" else null
        }

    val sizeText: String?
        get() {
            val s = size ?: return null
            return when {
                s >= 1024L * 1024L ->
                    String.format("%.1f ", s / 1024.0 / 1024.0) + t("МБ", "MB")
                s >= 1024L -> String.format("%d ", s / 1024) + t("КБ", "KB")
                else -> "$s " + t("Б", "B")
            }
        }

    val dateText: String?
        get() {
            val d = date ?: return null
            // "2026-11-29T20:20:40+00:00" -> "29.11.2026"
            val datePart = d.substringBefore('T')
            val parts = datePart.split('-')
            return if (parts.size == 3) "${parts[2]}.${parts[1]}.${parts[0]}" else datePart
        }

    /** Человеческая дата: "2026-12-21T…" -> "21 декабря 2026". */
    val dateLong: String?
        get() {
            val d = date ?: return null
            val parts = d.substringBefore('T').split('-')
            if (parts.size != 3) return d.substringBefore('T')
            val y = parts[0].toIntOrNull() ?: return d.substringBefore('T')
            val m = parts[1].toIntOrNull() ?: return d.substringBefore('T')
            val day = parts[2].toIntOrNull() ?: return d.substringBefore('T')
            if (m !in 1..12) return d.substringBefore('T')
            return Lang.dateLong(day, m, y)
        }
}

/** Сколько файлов даст каждый пункт воронки при текущих фильтрах. */
data class KindCounts(
    @SerializedName("counts") val counts: Map<String, Int> = emptyMap()
)

/**
 * «В этот день»: один год и до шести снимков этого числа.
 * Считается на сервере в поясе смотрящего, поэтому day приходит готовым.
 */
data class MemoryYear(
    @SerializedName("year") val year: Int = 0,
    /** Сколько лет назад: 1 → «год назад», 2–4 → «года», 5+ → «лет». */
    @SerializedName("ago") val ago: Int = 0,
    @SerializedName("count") val count: Int = 0,
    @SerializedName("photos") val photos: List<Photo> = emptyList()
)

data class MemoriesResponse(
    /** MM-DD — то же число, по которому искали. */
    @SerializedName("day") val day: String = "",
    @SerializedName("years") val years: List<MemoryYear> = emptyList(),
    @SerializedName("total") val total: Int = 0
)

/**
 * Событие для полки «Собрать альбом?»: один день и одно место.
 *
 * Ключ события постоянный (начало + город), поэтому «Не надо» переживает
 * пересчёт: сервер хранит отказы и больше это событие не предлагает.
 */
data class EventChip(
    @SerializedName("key") val key: String = "",
    @SerializedName("title") val title: String = "",
    @SerializedName("place") val place: String = "",
    @SerializedName("photos") val photos: Int = 0,
    @SerializedName("videos") val videos: Int = 0,
    @SerializedName("count") val count: Int = 0,
    @SerializedName("cover") val cover: String? = null
)

data class EventChipsResponse(
    @SerializedName("events") val events: List<EventChip> = emptyList(),
    @SerializedName("total") val total: Int = 0
)

/** Тело запроса «собрать альбом из события» и «больше не предлагать». */
data class EventKeyRequest(@SerializedName("key") val key: String)

data class EventAcceptResponse(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("album_id") val albumId: Long = 0,
    @SerializedName("title") val title: String = "",
    @SerializedName("added") val added: Int = 0,
    @SerializedName("error") val error: String? = null
)

/** Исходный кадр подборки «похожие»: нужен для подписи, даже если пришли по ссылке. */
data class PhotoSource(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("name") val name: String = ""
)

/** «Спроси у архива»: как сервер разобрал свободную фразу. */
data class AskInfo(
    @SerializedName("person") val person: String = "",
    @SerializedName("years") val years: List<Int> = emptyList(),
    @SerializedName("months") val months: List<Int> = emptyList(),
    @SerializedName("place") val place: String = "",
    @SerializedName("rest") val rest: String = ""
)

data class PhotoPage(
    @SerializedName("items") val items: List<Photo> = emptyList(),
    @SerializedName("photos") val photos: List<Photo> = emptyList(),
    @SerializedName("total") val total: Int = 0,
    @SerializedName("limit") val limit: Int = 0,
    @SerializedName("offset") val offset: Int = 0,
    @SerializedName("mode") val mode: String? = null,
    @SerializedName("truncated") val truncated: Boolean = false,
    /** Для /api/similar: на что искали похожих. */
    @SerializedName("source") val source: PhotoSource? = null,
    /** Как сервер понял запрос: имя человека, остаток описания и пр. */
    @SerializedName("person") val person: String? = null,
    @SerializedName("person_kind") val personKind: String? = null,
    @SerializedName("rest") val rest: String? = null,
    @SerializedName("narrow_missed") val narrowMissed: String? = null,
    /** «День рождения мамы»: дни (ММ-ДД), по которым искали. */
    @SerializedName("birthdays") val birthdays: List<String> = emptyList(),
    /** Даты есть, а снимков с человеком в этот день нет — показан весь день. */
    @SerializedName("birth_loose") val birthLoose: String? = null,
    /** Снимков этого дня нет — искали сами праздники по смыслу, текст запроса. */
    @SerializedName("birth_sem") val birthSem: String? = null,
    /** Сколько нашлось ровно в календарный день (в объединённом списке). */
    @SerializedName("birth_exact") val birthExact: Int = 0,
    /** Месяцы дня рождения (ММ): смысл ищем только в них. */
    @SerializedName("birth_months") val birthMonths: List<String> = emptyList(),
    /** В месяце пусто — смотрели все месяцы. */
    @SerializedName("birth_wide") val birthWide: Int = 0,
    /** Дней после даты, которые тоже считаем праздником (обычно 7). */
    @SerializedName("birth_window") val birthWindow: Int = 0,
    /** Где искали: window / month / day / wide. */
    @SerializedName("birth_scope") val birthScope: String? = null,
    /** 1 — оставили только похожие на праздник. */
    @SerializedName("birth_filtered") val birthFiltered: Int = 0,
    /** Сколько снимков похожи на «день рождения» по смыслу. */
    @SerializedName("birth_similar") val birthSimilar: Int = 0,
    /** Термин родни, который ни за кем не закреплён («папа»). */
    @SerializedName("kin_term") val kinTerm: String? = null,
    /** Имя или термин, которого нет в «Людях» («Пети»). */
    @SerializedName("not_found") val notFound: String? = null,
    @SerializedName("birth_missed") val birthMissed: Boolean = false,
    @SerializedName("clusters") val clusters: List<Long> = emptyList(),
    /** Год, сезон и город, вынутые из фразы (1.50.0). */
    @SerializedName("ask") val ask: AskInfo? = null
) {
    val list: List<Photo> get() = if (items.isNotEmpty()) items else photos
}

data class Folder(
    @SerializedName("name") val name: String = "",
    @SerializedName("path") val path: String = "",
    @SerializedName("count") val count: Int = 0,
    // путь от корня без технического префикса: только у результатов поиска,
    // чтобы в списке было видно, откуда папка («test/phone/2024»)
    @SerializedName("rel") val rel: String? = null
)

/** Альбом = папка. id — путь папки. */
data class Album(
    @SerializedName("id") val id: String = "",
    @SerializedName("title") val title: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("count") val count: Int = 0,
    @SerializedName("count_photos") val countPhotos: Int = 0,
    @SerializedName("path") val path: String? = null,
    @SerializedName("cover") val cover: String? = null,
    @SerializedName("cover_id") val coverId: Long? = null
) {
    val displayName: String get() = title ?: name ?: id.substringAfterLast('/')
    val photoCount: Int get() = if (countPhotos > 0) countPhotos else count
}

data class AlbumResponse(
    @SerializedName("albums") val albums: List<Album> = emptyList(),
    @SerializedName("items") val items: List<Album> = emptyList()
) {
    val list: List<Album> get() = if (albums.isNotEmpty()) albums else items
}

/**
 * Виртуальный альбом — подборка файлов, а не папка на диске.
 * Совсем не то же самое, что [Album] выше: тот приходит из /api/albums
 * и означает каталог верхнего уровня.
 */
data class VAlbum(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("title") val title: String? = null,
    @SerializedName("count") val count: Int = 0,
    /** null — альбом общий; иначе личный альбом этого пользователя. */
    @SerializedName("owner_id") val ownerId: Long? = null,
    @SerializedName("shared") val shared: Boolean = false,
    /** Может ли текущий человек класть в него файлы (админ или владелец). */
    @SerializedName("can_edit") val canEdit: Boolean = false,
    @SerializedName("cover_id") val coverId: Long? = null,
    @SerializedName("cover") val cover: String? = null,
    /** Кому выдан доступ — сервер отдаёт это поле только админу. */
    @SerializedName("user_ids") val userIds: List<Long> = emptyList(),
    /** Владелец открыл альбом всем — виден в полке у любого пользователя. */
    @SerializedName("visible_all") val visibleAll: Boolean = false,
    /** Может ли текущий человек открывать/закрывать альбом (владелец или админ). */
    @SerializedName("can_share") val canShare: Boolean = false,
    /** Чужой альбом: его можно спрятать у себя и вернуть из настроек. */
    @SerializedName("can_hide") val canHide: Boolean = false,
    /** Альбом этого человека (свой прятать нечего). */
    @SerializedName("mine") val mine: Boolean = false
) {
    val displayName: String get() = title?.takeIf { it.isNotBlank() } ?: "Без названия"
}

data class VAlbumList(
    @SerializedName("albums") val albums: List<VAlbum> = emptyList(),
    @SerializedName("items") val items: List<VAlbum> = emptyList(),
    /** Чужие альбомы, которые человек спрятал: их видно в настройках → «Просмотр». */
    @SerializedName("hidden") val hidden: List<VAlbum> = emptyList()
) {
    val list: List<VAlbum> get() = if (albums.isNotEmpty()) albums else items
}

/** Создать альбом: shared=true (общий) сервер принимает только от админа. */
data class AlbumCreateRequest(
    @SerializedName("title") val title: String,
    @SerializedName("shared") val shared: Boolean = false
)

data class AlbumCreateResponse(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("album") val album: VAlbum? = null,
    @SerializedName("error") val error: String? = null
)

/** Добавить/убрать файлы: {"id": альбом, "ids": [...]}. */
data class AlbumIdsRequest(
    @SerializedName("id") val id: Long,
    @SerializedName("ids") val ids: List<Long>
)

data class AlbumAddResponse(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("added") val added: Int = 0,
    @SerializedName("skipped") val skipped: Int = 0,
    @SerializedName("removed") val removed: Int = 0,
    @SerializedName("error") val error: String? = null,
    // create/rename возвращают сам альбом — чтобы имя обновилось сразу
    @SerializedName("album") val album: VAlbum? = null
)

/** Удалить альбом целиком (файлы остаются на месте). */
data class AlbumIdRequest(@SerializedName("id") val id: Long)

/** Открыть свой альбом всем или снова закрыть. */
data class AlbumShareRequest(
    @SerializedName("id") val id: Long,
    @SerializedName("on") val on: Boolean
)

/** Переименование альбома: сервер сам проверит уникальность имени. */
data class AlbumRenameRequest(
    @SerializedName("id") val id: Long,
    @SerializedName("title") val title: String
)

/** Выдать/отозвать доступ к альбому конкретному пользователю (только админ). */
data class AlbumAccessRequest(
    @SerializedName("id") val id: Long,
    @SerializedName("user_id") val userId: Long,
    @SerializedName("on") val on: Boolean
)

data class FolderResponse(
    @SerializedName("parent") val parent: String? = null,
    @SerializedName("folders") val folders: List<Folder> = emptyList()
)

data class MonthEntry(
    @SerializedName("month") val month: Int = 0,
    @SerializedName("count") val count: Int = 0
)

data class YearEntry(
    @SerializedName("year") val year: Int = 0,
    @SerializedName("count") val count: Int = 0,
    @SerializedName("months") val months: List<MonthEntry> = emptyList()
)

data class Timeline(
    @SerializedName("years") val years: List<YearEntry> = emptyList(),
    @SerializedName("total") val total: Int = 0
)

data class UserInfo(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("username") val username: String? = null,
    @SerializedName("is_admin") val isAdmin: Boolean = false,
    /** Пароль временный: выдан админом при создании, при входе надо сменить. */
    @SerializedName("must_change") val mustChange: Boolean = false,
    /**
     * «Только альбомы»: у человека нет доступа к папкам на диске — лента
     * строится исключительно по альбомам, которые ему открыли.
     */
    @SerializedName("albums_only") val albumsOnly: Boolean = false,
    /**
     * Выгрузка с телефона включена: у человека есть своя папка на диске,
     * поэтому папки ему показываем даже при «только альбомы».
     */
    @SerializedName("phone_upload") val phoneUpload: Boolean = false
)

/** Смена своего пароля: старый (временный) и новый. */
data class PasswordRequest(
    @SerializedName("old") val old: String,
    @SerializedName("new") val new: String
)

/** Ответ на смену пароля: сервер сбрасывает сессии, поэтому отдаёт новый токен. */
data class PasswordReply(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("token") val token: String? = null,
    @SerializedName("expires_in") val expiresIn: Long = 0,
    @SerializedName("error") val error: String? = null
)

data class LoginResponse(
    @SerializedName("user") val user: UserInfo? = null,
    @SerializedName("token") val token: String? = null,
    @SerializedName("expires_in") val expiresIn: Long = 0,
    @SerializedName("roots") val roots: List<String> = emptyList(),
    @SerializedName("can_scan") val canScan: Boolean = false,
    // Права на медиа: админ — всегда да, обычному человеку выдаются галочкой
    // в его карточке. От них зависят корзина и глазик в просмотре.
    @SerializedName("can_hide") val canHide: Boolean = false,
    @SerializedName("can_delete") val canDelete: Boolean = false,
    // Какие пункты воронки разрешены обычным пользователям ("all", "photo",
    // "video", "fav"). null — сервер старый и не знает про настройку.
    @SerializedName("funnel_kinds") val funnelKinds: List<String>? = null
)

data class LoginRequest(
    @SerializedName("username") val username: String,
    @SerializedName("password") val password: String,
    @SerializedName("remember") val remember: Boolean = true
)

/** Прогресс полного скана: клиенты опрашивают его вместо плашки «Сохранение…». */
data class ScanProgress(
    @SerializedName("running") val running: Boolean = false,
    @SerializedName("pct") val pct: Int = 0,
    @SerializedName("seen") val seen: Int = 0,
    @SerializedName("expect") val expect: Int = 0
)

data class Stats(
    @SerializedName("photos") val photos: Int = 0,
    @SerializedName("bytes") val bytes: Long = 0,
    @SerializedName("human_bytes") val humanBytes: String? = null
)

data class ErrorResponse(
    @SerializedName("error") val error: String? = null
)

data class ShareRequest(
    @SerializedName("p") val path: String
)

/** Удаление фото (только админ). Сервер ждёт {"id": N}. */
data class DeleteRequest(
    @SerializedName("id") val id: Long
)

/**
 * Заметка к фото или видео.
 *
 * mine — моя, могу править; can_delete — можно удалить (своя или я админ).
 * author — имя автора, его показывает сервер: логин в интерфейсе ничего не значит.
 */
data class PhotoNote(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("text") val text: String = "",
    @SerializedName("created") val created: Double = 0.0,
    @SerializedName("updated") val updated: Double? = null,
    @SerializedName("user_id") val userId: Long = 0,
    @SerializedName("author") val author: String = "",
    @SerializedName("mine") val mine: Boolean = false,
    @SerializedName("can_delete") val canDelete: Boolean = false
)

/** Ответ по заметкам: полный список этого фото. */
data class NotesResponse(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("notes") val notes: List<PhotoNote> = emptyList(),
    @SerializedName("max") val max: Int = 2000,
    @SerializedName("error") val error: String? = null
)

/** Новая заметка или правка/удаление существующей. */
data class NoteRequest(
    @SerializedName("id") val id: Long,
    @SerializedName("text") val text: String? = null,
    @SerializedName("note") val note: Long? = null,
    @SerializedName("delete") val delete: Boolean? = null
)

/** Избранное: {"id": N, "on": true|false}. */
data class FavoriteRequest(
    @SerializedName("id") val id: Long,
    @SerializedName("on") val on: Boolean
)

/** Скрытие файла от всех (только админ): {"id": N, "on": true|false}. */
data class HideRequest(
    @SerializedName("id") val id: Long,
    @SerializedName("on") val on: Boolean
)

/** Правка даты съёмки: date — «ГГГГ-ММ-ДДTЧЧ:ММ» в часах клиента; reset — вернуть как в файле. */
data class DateRequest(
    @SerializedName("id") val id: Long,
    @SerializedName("date") val date: String? = null,
    @SerializedName("tz") val tz: Int? = null,
    @SerializedName("reset") val reset: Boolean? = null
)

data class DateResponse(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("id") val id: Long = 0,
    @SerializedName("ts") val ts: Double? = null,
    @SerializedName("date") val date: String? = null,
    @SerializedName("fixed") val fixed: Boolean = false,
    @SerializedName("error") val error: String? = null
)

/** Результат правки даты: новые значения либо текст ошибки. */
data class DateEdit(
    val ts: Double? = null,
    val date: String? = null,
    val error: String? = null
)

/** Пакетно: {"ids": [...], "on": true|false} — выделение в сетке. */
data class ManyRequest(
    @SerializedName("ids") val ids: List<Long>,
    @SerializedName("on") val on: Boolean? = null
)

/** Ответ пакетной операции: что сервер реально сделал. */
data class ManyResponse(
    @SerializedName("ids") val ids: List<Long> = emptyList(),
    @SerializedName("count") val count: Int = 0,
    @SerializedName("deleted") val deleted: Int = 0,
    @SerializedName("hidden") val hidden: Boolean = false,
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("error") val error: String? = null
)

data class HideResponse(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("hidden") val hidden: Boolean = false,
    @SerializedName("error") val error: String? = null
)

/** Ответ сердечка: новое состояние и сколько всего в избранном. */
data class FavoriteResponse(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("fav") val fav: Boolean = false,
    @SerializedName("count") val count: Int = 0,
    @SerializedName("error") val error: String? = null
)

/**
 * Ответ удаления: файл не стирается, а уезжает в корзину на сервере.
 * trashed — куда именно перемещён (null, если файла уже не было),
 * missing — файла на диске не было, убрали только запись из базы.
 */
data class DeleteResponse(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("id") val id: Long = 0,
    @SerializedName("name") val name: String? = null,
    @SerializedName("trashed") val trashed: String? = null,
    @SerializedName("missing") val missing: Boolean = false,
    @SerializedName("error") val error: String? = null
)

data class ShareResponse(
    @SerializedName("token") val token: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("expires") val expires: Double = 0.0,
    @SerializedName("url") val url: String? = null
) {
    /** Сколько дней осталось жить ссылке. */
    val daysLeft: Int
        get() {
            if (expires <= 0.0) return 0
            val millis = (expires * 1000L) - System.currentTimeMillis()
            return (millis / 86_400_000L).toInt().coerceAtLeast(0)
        }
}

/** Учётка из админского списка (поля ровно как в auth.py). */
data class AdminUser(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("username") val username: String = "",
    @SerializedName("is_admin") val isAdmin: Boolean = false,
    @SerializedName("disabled") val disabled: Boolean = false,
    /** Секунды UNIX. */
    @SerializedName("created_at") val createdAt: Double = 0.0,
    @SerializedName("search_mode") val searchMode: String = "auto",
    @SerializedName("albums_only") val albumsOnly: Boolean = false,
    @SerializedName("roots") val roots: List<String> = emptyList(),
    /** Человеческое имя рядом с логином: «vovten» → «Владимир». */
    @SerializedName("full_name") val fullName: String = "",
    /** Имя и фамилия — по отдельности: логин это для входа, а это — как зовут. */
    @SerializedName("first_name") val firstName: String = "",
    @SerializedName("last_name") val lastName: String = "",
    /** Дата рождения: «1981-11-28» или «--11-28», если год неизвестен. */
    @SerializedName("birth") val birth: String = "",
    /** Вычеркнутые подпапки внутри выданных корней. */
    @SerializedName("deny") val deny: List<String> = emptyList(),
    /** Роли родни: «тёща» → Баба Ната. Личные для каждого пользователя. */
    @SerializedName("kin") val kin: List<KinRole> = emptyList(),
    /** Временный пароль ещё не сменён — в списке рисуем метку. */
    @SerializedName("must_change") val mustChange: Boolean = false,
    /** Разрешена ли заливка фото и видео с телефона. */
    @SerializedName("phone_upload") val phoneUpload: Boolean = false,
    /** Личные права на медиа: скрывать и удалять фото без админских полномочий. */
    @SerializedName("can_hide") val canHide: Boolean = false,
    @SerializedName("can_delete") val canDelete: Boolean = false,
    /** Квота в байтах; 0 — «как у всех» (20 ГБ на сервере). */
    @SerializedName("phone_quota") val phoneQuota: Long = 0,
    /** Мини-фото владельца: обложка лица из «Людей» с тем же именем. */
    @SerializedName("avatar") val avatar: String? = null,
    /** Сессия пользователя активна прямо сейчас — зелёная точка в списке. */
    @SerializedName("online") val online: Boolean = false
) {
    /** Дата создания строкой — как в вебе, только без локали браузера. */
    val createdText: String
        get() {
            if (createdAt <= 0.0) return ""
            val d = java.util.Date((createdAt * 1000L).toLong())
            val f = java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.US)
            return f.format(d)
        }
}

data class AdminUsersResponse(
    @SerializedName("users") val users: List<AdminUser> = emptyList(),
    /** Все корни на диске — из них выбираются доступные каталоги. */
    @SerializedName("all_roots") val allRoots: List<String> = emptyList(),
    /** Пароль, сгенерированный при создании: приходит один раз в этом ответе. */
    @SerializedName("created_password") val createdPassword: String? = null,
    @SerializedName("created_username") val createdUsername: String? = null
)

/** Ответ /api/admin/tree: подпапки указанной папки (или корней, если пусто). */
data class AdminTreeResponse(
    @SerializedName("parent") val parent: String = "",
    @SerializedName("folders") val folders: List<String> = emptyList()
)

/**
 * Глобальные настройки галереи (/api/admin/settings): задержка поиска и скрытие документов.
 * Действуют на всех пользователей, поэтому править может только админ.
 */
/** Ответ /api/video/fix: что сервер делает с этим роликом. */
data class VideoFixState(
    val state: String? = null
)

data class AdminSettings(
    @SerializedName("search_delay_ms") val searchDelayMs: Int = 0,
    @SerializedName("min") val min: Int = 0,
    @SerializedName("max") val max: Int = 0,
    @SerializedName("hide_documents") val hideDocuments: Boolean = false,
    // Отдельный флаг: «похожий мусор» — не документы, у него своя галочка.
    @SerializedName("hide_junk") val hideJunk: Boolean = true,
    @SerializedName("docs_threshold") val docsThreshold: Double = 0.0,
    @SerializedName("trash_threshold") val trashThreshold: Double = 0.0,
    @SerializedName("docs_flagged") val docsFlagged: DocsFlagged? = null
)

/**
 * Расписание полного скана. mode: off | interval (каждые every секунд) |
 * daily (раз в сутки в at по часам админа, смещение tz в минутах).
 */
data class AdminScanConfig(
    val mode: String = "interval",
    @SerializedName("every") val everySec: Int = 0,
    val at: String = "04:00",
    val tz: Int = 0,
    @SerializedName("every_min") val everyMin: Int = 1800,
    /**
     * Очистка корзины приходит в том же ответе отдельным блоком: своё
     * расписание и срок хранения. Пустой блок = сервер старый, не показываем.
     */
    val trash: AdminTrashConfig? = null
)

/** Расписание очистки корзины: mode/every/at + срок хранения в днях. */
data class AdminTrashConfig(
    val mode: String = "off",
    @SerializedName("every") val everySec: Int = 604800,
    val at: String = "05:00",
    val tz: Int = 0,
    val days: Int = 30,
    @SerializedName("every_min") val everyMin: Int = 3600,
    @SerializedName("days_max") val daysMax: Int = 3650,
    @SerializedName("last_files") val lastFiles: Int = 0,
    @SerializedName("last_bytes") val lastBytes: Long = 0,
    val last: Double = 0.0
)

/** Сколько фото уже распознано как документы — подсказка рядом с галочкой. */
data class DocsFlagged(
    @SerializedName("hidden") val hidden: Int = 0,
    // Только документы: мусор живёт в своей вкладке, в строке про документы
    // его число было лишним и путало.
    @SerializedName("docs") val docs: Int = 0
)

/** PATCH-подобный запрос: null-поля не отправляются, сервер меняет только присланное. */
data class AdminSettingsRequest(
    @SerializedName("search_delay_ms") val searchDelayMs: Int? = null,
    @SerializedName("hide_documents") val hideDocuments: Boolean? = null,
    @SerializedName("hide_junk") val hideJunk: Boolean? = null,
    @SerializedName("doc_threshold") val docThreshold: Double? = null,
    @SerializedName("docs_threshold") val docsThreshold: Double? = null,
    @SerializedName("funnel_kinds") val funnelKinds: List<String>? = null
)

/**
 * Фото в сетке разметки мусора. label: 1 — мусор, 0 — оставить, null — метки нет.
 * score — автооценка от сервиса поиска, hidden — спрятано ли сейчас.
 */
data class TrashPhoto(
    val id: Long = 0,
    val name: String? = null,
    val path: String = "",
    val label: Int? = null,
    val score: Double? = null,
    val hidden: Boolean = false
)

/** Счётчики сетки мусора: сколько отмечено, сколько спрячется автоматически. */
data class TrashCounts(
    val trash: Int = 0,
    val keep: Int = 0,
    val auto: Int = 0
)

data class TrashResponse(
    val total: Int = 0,
    val photos: List<TrashPhoto> = emptyList(),
    val counts: TrashCounts? = null,
    @SerializedName("hide_on") val hideOn: Boolean = true,
    // Галочка «скрыть документы» — отдельно от мусора.
    @SerializedName("docs_on") val docsOn: Boolean = false,
    val threshold: Double? = null
)

/** Одно фото внутри группы дубликатов: миниатюра, размер, дата. */
data class DupItem(
    val id: Long = 0,
    val name: String? = null,
    val size: Long = 0,
    val w: Int? = null,
    val h: Int? = null,
    val kind: String? = null,
    // фото уже скрыто раньше: файл на месте, из галереи пропало
    val hidden: Boolean = false,
    val ts: Double? = null,
    val thumb: String = ""
)

/**
 * Группа почти одинаковых кадров. extra_bytes — сколько освободится, если
 * в группе оставить один файл (сумма минус самый крупный).
 */
data class DupGroup(
    val n: Int = 0,
    @SerializedName("extra_bytes") val extraBytes: Long = 0,
    val items: List<DupItem> = emptyList()
)

/** Ответ /api/duplicates: страница групп плюс общие цифры по всему архиву. */
data class DupResponse(
    val ok: Boolean = false,
    val threshold: Double = 0.999,
    @SerializedName("total_groups") val totalGroups: Int = 0,
    @SerializedName("total_photos") val totalPhotos: Int = 0,
    val extra: Int = 0,
    @SerializedName("extra_bytes") val extraBytes: Long = 0,
    val groups: List<DupGroup> = emptyList(),
    val limit: Int = 0,
    val offset: Int = 0,
    // auto=1: набор «лишних» по ВСЕМ группам (ids/sizes — параллельные списки)
    val auto: DupAuto? = null,
    val error: String? = null
)

/** Набор для уборки по всему кэшу: группы на экране листаются по 40. */
data class DupAuto(
    val ids: List<Long> = emptyList(),
    val sizes: List<Long> = emptyList(),
    val count: Int = 0,
    val bytes: Long = 0
)

/** Поставить/снять метку: label = 1 мусор, 0 оставить, null — снять. */
data class TrashLabelRequest(
    val id: Long,
    val label: Int? = null
)

data class TrashLabelResponse(
    val ok: Boolean = false,
    val label: Int? = null,
    val score: Double? = null,
    val hidden: Boolean = false,
    val counts: TrashCounts? = null
)

/** Итог обучения фильтра: сколько оценено, сколько спрячется, попадание по меткам. */
data class TrashTrainStats(
    val total: Int = 0,
    @SerializedName("hidden_now") val hiddenNow: Int = 0,
    @SerializedName("would_hit") val wouldHit: Int = 0,
    val pos: Int = 0,
    val ms: Long? = null,
    val threshold: Double? = null
)

data class TrashTrainResponse(
    val ok: Boolean = false,
    val stats: TrashTrainStats? = null
)

/** Кластер лиц: обложка берётся по id, size — сколько фото в кластере. */
data class FaceCluster(
    val id: Long = 0,
    @SerializedName("size") val count: Int = 0,
    @SerializedName("photo_id") val photoId: Long = 0,
    val name: String? = null,
    /** Дата рождения человека: «1985-05-14» или «--05-14» (год неизвестен). */
    val birth: String? = null,
    val aliases: List<String> = emptyList()
)

data class FacesResponse(
    val total: Int = 0,
    val unnamed: Int = 0,
    val clusters: List<FaceCluster> = emptyList()
)

data class FaceNameRequest(val id: Long, val name: String)

/** Пустая строка стирает дату; год можно не указывать («14.05»). */
data class FaceBirthRequest(val id: Long, val birth: String)

data class FaceNameResponse(
    val name: String? = null,
    val aliases: List<String> = emptyList()
)

/** Слияние кластеров: ids — что сливаем, target — кто останется (можно не задавать). */
data class FaceMergeRequest(val ids: List<Long>, val target: Long? = null)

data class FaceMergeResponse(
    val id: Long = 0,
    val size: Int = 0,
    val name: String? = null,
    val merged: Int = 0
)

/**
 * Один запрос на все действия с учётками: create / update / delete / logout_all.
 * Пустые (null) поля Gson не отправляет — сервер меняет только присланное.
 */
data class AdminUserRequest(
    @SerializedName("action") val action: String,
    @SerializedName("id") val id: Long? = null,
    @SerializedName("username") val username: String? = null,
    @SerializedName("password") val password: String? = null,
    @SerializedName("is_admin") val isAdmin: Boolean? = null,
    @SerializedName("disabled") val disabled: Boolean? = null,
    @SerializedName("albums_only") val albumsOnly: Boolean? = null,
    @SerializedName("roots") val roots: List<String>? = null,
    @SerializedName("full_name") val fullName: String? = null,
    @SerializedName("first_name") val firstName: String? = null,
    @SerializedName("last_name") val lastName: String? = null,
    /** «ГГГГ-ММ-ДД» или «--ММ-ДД»; пустая строка — стереть дату. */
    @SerializedName("birth") val birth: String? = null,
    /** Пустой список — снять все исключения; null — не трогать. */
    @SerializedName("deny") val deny: List<String>? = null,
    /** Роли родни: [{term, cluster_id}]. Пустой список — снять все. */
    @SerializedName("kin") val kin: List<KinRole>? = null,
    /** Разрешить заливку с телефона; null — не трогать. */
    @SerializedName("phone_upload") val phoneUpload: Boolean? = null,
    /** Квота в байтах; 0 — как у всех. */
    @SerializedName("phone_quota") val phoneQuota: Long? = null,
    /** Право скрывать фото; null — не трогать. */
    @SerializedName("can_hide") val canHide: Boolean? = null,
    /** Право удалять фото; null — не трогать. */
    @SerializedName("can_delete") val canDelete: Boolean? = null
)

/**
 * Роль родни: слово пользователя и человек, к которому оно относится.
 * У Вовы «тёща» — Баба Ната, у Ксюши «мама» — тоже Баба Ната, а «мама» Вовы — Галя.
 */
data class KinRole(
    @SerializedName("term") val term: String = "",
    @SerializedName("cluster_id") val clusterId: Long = 0,
    /** Приходит только от сервера — для подписи в списке. */
    @SerializedName("name") val name: String? = null,
    /** Дата рождения человека: «1985-05-14» или «--05-14», если год неизвестен. */
    @SerializedName("birth") val birth: String? = null
)

/** Ответ на сохранение даты рождения: пустая строка = дата стёрта. */
data class BirthReply(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("id") val id: Long = 0,
    @SerializedName("birth") val birth: String = ""
)

/* ---------- загрузка с телефона (сервер 1.9.0) ---------- */

/** Что сервер думает о загрузке для текущего человека. */
data class UploadState(
    @SerializedName("enabled") val enabled: Boolean = false,
    @SerializedName("used") val used: Long = 0,
    @SerializedName("quota") val quota: Long = 0,
    @SerializedName("files") val files: Int = 0,
    @SerializedName("folder") val folder: String = ""
)

data class UploadCheckRequest(
    @SerializedName("hashes") val hashes: List<String>
)

/** known — хеши, которые уже лежат на сервере: их не льём. */
/** Текст ошибки с телефона: у нас нет устройства, краши приходят так. */
data class ClientLogRequest(
    @SerializedName("text") val text: String = ""
)

data class SimpleReply(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("error") val error: String? = null
)

data class UploadCheckReply(
    @SerializedName("known") val known: List<String> = emptyList(),
    @SerializedName("enabled") val enabled: Boolean = true
)

data class UploadBeginRequest(
    @SerializedName("name") val name: String,
    @SerializedName("size") val size: Long,
    @SerializedName("hash") val hash: String,
    /** Секунды эпохи: дата съёмки, чтобы сервер разложил по годам/месяцам. */
    @SerializedName("taken") val taken: Double? = null
)

/** id — начинать с нуля; exists=true — файл уже есть, лить не надо. */
data class UploadBeginReply(
    @SerializedName("id") val id: String? = null,
    @SerializedName("offset") val offset: Long = 0,
    @SerializedName("name") val name: String? = null,
    @SerializedName("size") val size: Long = 0,
    @SerializedName("exists") val exists: Boolean = false,
    @SerializedName("hash") val hash: String? = null,
    @SerializedName("photo_id") val photoId: Long = 0
)

data class UploadPartReply(
    @SerializedName("received") val received: Long = 0
)

data class UploadDoneRequest(
    @SerializedName("id") val id: String
)

data class UploadDoneReply(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("exists") val exists: Boolean = false,
    @SerializedName("hash") val hash: String? = null,
    @SerializedName("path") val path: String? = null,
    @SerializedName("photo_id") val photoId: Long = 0,
    @SerializedName("used") val used: Long = 0
)

/* ------------------------------- гостевая ссылка на альбом -------------------
   Ссылка живёт только строкой в базе: удалили строку — ссылка мертва.
   Токен и есть ключ, пароля от галереи у гостя нет. */
data class AlbumLink(
    @SerializedName("token") val token: String = "",
    @SerializedName("album_id") val albumId: Long = 0,
    @SerializedName("album") val album: String? = null,
    @SerializedName("url") val url: String = "",
    @SerializedName("created") val created: Double = 0.0,
    /** null — бессрочная. */
    @SerializedName("expires") val expires: Double? = null,
    @SerializedName("upload") val upload: Boolean = false,
    /** Стоит ли на ссылке пароль (сам пароль сервер не отдаёт). */
    @SerializedName("password") val password: Boolean = false,
    @SerializedName("views") val views: Int = 0,
    @SerializedName("uploads") val uploads: Int = 0
)

data class AlbumLinkList(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("items") val items: List<AlbumLink> = emptyList(),
    @SerializedName("links") val links: List<AlbumLink> = emptyList()
) {
    val list: List<AlbumLink> get() = if (items.isNotEmpty()) items else links
}

/** Создать ссылку. days = 0 — бессрочно. */
data class AlbumLinkRequest(
    @SerializedName("album_id") val albumId: Long,
    @SerializedName("days") val days: Int = 7,
    @SerializedName("password") val password: String? = null,
    @SerializedName("upload") val upload: Boolean = true
)

data class AlbumLinkCreateResponse(
    @SerializedName("ok") val ok: Boolean = false,
    @SerializedName("token") val token: String? = null,
    @SerializedName("url") val url: String? = null,
    @SerializedName("expires") val expires: Double? = null,
    @SerializedName("error") val error: String? = null
)

data class TokenRequest(@SerializedName("token") val token: String)

/**
 * Ответ `/api/ids`: id всей выборки и признак обрезки.
 *
 * Список ограничен сервером (5000): «альбом из всей библиотеки» — это не
 * альбом, а второй экземпляр галереи, и грузить его в память телефона незачем.
 */
data class IdsReply(
    val ids: List<Long> = emptyList(),
    val total: Int = 0,
    val truncated: Boolean = false
)
