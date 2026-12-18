package com.tiebapura.app.data.proto

/**
 * 贴吧 protobuf 请求 schema 与响应解码（对应鸿蒙 `ProtoSchema.ets` / `TiebaProtoDecoder.ets`）。
 *
 * 本片只覆盖 `frs/page`（吧主页）。字段编号**逐条对齐鸿蒙**，新增字段必须回源码核对，不得臆造。
 */
object TiebaProtoSchema {

    /** CommonReq 字段编号（字符串型） */
    private val STRING_FIELDS: Map<String, Int> = mapOf(
        "_client_version" to 2, "_client_id" to 3, "_phone_imei" to 5, "from" to 6, "cuid" to 7,
        "model" to 9, "BDUSS" to 10, "tbs" to 11, "_phone_newimei" to 14, "pversion" to 24,
        "_os_version" to 25, "brand" to 26, "lego_lib_version" to 28, "stoken" to 30, "z_id" to 31,
        "cuid_galaxy2" to 32, "cuid_gid" to 33, "oaid" to 34, "c3_aid" to 35, "sample_id" to 36,
        "sdk_ver" to 42, "framework_ver" to 43, "swan_game_ver" to 44, "event_day" to 53,
        "android_id" to 54, "start_scheme" to 56, "user_agent" to 62, "device_score" to 70,
    )

    /** CommonReq 字段编号（数值型） */
    private val NUMBER_FIELDS: Map<String, Int> = mapOf(
        "_client_type" to 1, "_timestamp" to 8, "net_type" to 12, "scr_w" to 37, "scr_h" to 38,
        "scr_dip" to 39, "q_type" to 40, "is_teenager" to 41, "active_timestamp" to 49,
        "first_install_time" to 50, "last_update_time" to 51, "cmode" to 55, "start_type" to 57,
        "personalized_rec_switch" to 63,
    )

    fun commonRequest(fields: Map<String, Any>): ByteArray {
        val writer = ProtoWriter()
        STRING_FIELDS.forEach { (key, field) ->
            fields[key]?.let { writer.writeString(field, it.toString()) }
        }
        NUMBER_FIELDS.forEach { (key, field) ->
            fields[key]?.let { writer.writeVarint(field, it.asLong()) }
        }
        return writer.toByteArray()
    }

    /** FrsPageReqIdl：data(1){ kw(1) rn(2) rn_need(3) is_good(4) cid(5) pn(15) sort_type(47) common(39) } */
    fun frsPageRequest(data: Map<String, Any>, common: ByteArray): ByteArray {
        val d = ProtoWriter()
        data["kw"]?.let { d.writeString(1, it.toString()) }
        data["rn"]?.let { d.writeVarint(2, it.asLong()) }
        data["rn_need"]?.let { d.writeVarint(3, it.asLong()) }
        data["is_good"]?.let { d.writeVarint(4, it.asLong()) }
        data["cid"]?.let { d.writeVarint(5, it.asLong()) }
        data["pn"]?.let { d.writeVarint(15, it.asLong()) }
        data["sort_type"]?.let { d.writeVarint(47, it.asLong()) }
        d.writeMessage(39, common)
        val request = ProtoWriter()
        request.writeMessage(1, d.toByteArray())
        return request.toByteArray()
    }

    private fun Any.asLong(): Long = (this as? Number)?.toLong() ?: toString().toLongOrNull() ?: 0L
}

// ---------------------------------------------------------------- 响应模型

data class PbError(val errorCode: Int = 0, val errorMsg: String = "", val userMsg: String = "")

data class PbPage(
    val pageSize: Int = 0,
    val offset: Int = 0,
    val currentPage: Int = 0,
    val totalCount: Int = 0,
    val totalPage: Int = 0,
    val hasMore: Int = 0,
    val hasPrev: Int = 0,
)

data class PbUser(
    val id: Long = 0,
    val name: String = "",
    val nameShow: String = "",
    val portrait: String = "",
    val portraith: String = "",
    val bimgUrl: String = "",
    val newIconUrl: String = "",
    val levelId: Int = 0,
    val levelName: String = "",
    val ip: String = "",
    /** 字段 127：IP 属地文案（部分接口用 ipAddress 而非 ip） */
    val ipAddress: String = "",
    /** 个人主页统计字段（profile 接口；鸿蒙解码同口径 37/87/88/118） */
    val postNum: Int = 0,
    val threadNum: Int = 0,
    val agreeNum: Int = 0,
    val totalAgreeNum: Int = 0,
    /** 个人主页扩展字段（对齐鸿蒙 decodeUser：34 简介 / 138 展示简介 / 30 粉丝 / 31 关注 / 32 性别 / 42 gender / 35 是否已关注） */
    val intro: String = "",
    val displayIntro: String = "",
    val fansNum: Int = 0,
    val concernNum: Int = 0,
    val sex: Int = 0,
    val gender: Int = 0,
    val hasConcerned: Int = 0,
)

/** profile 响应统计摘要（`data.user` 的发帖/获赞字段 + `data.userAgreeInfo.totalAgreeNum`） */
data class PbProfileStats(
    val user: PbUser? = null,
    /** `data.userAgreeInfo`（field 14）里的累计获赞数；缺失为 0 */
    val agreeTotal: Int = 0,
)

/** 黑名单旧版查询（`userMuteQuery?cmd=303028`）单条：字段对齐鸿蒙 `decodeUserMuteQueryResponse` */
data class PbMuteUser(
    val userId: String = "",
    val userName: String = "",
    val nameShow: String = "",
    val portrait: String = "",
    /** 解禁时间戳（秒）；0 = 永久屏蔽 */
    val muteTime: Long = 0L,
)

data class PbMuteQueryResult(
    val list: List<PbMuteUser> = emptyList(),
    val hasMore: Boolean = false,
    val totalCount: Int = 0,
    val errorCode: Int = 0,
    val errorMsg: String = "",
)

/** 精选二级分类项（forum.good_classify，field 21；实测只下发 class_id(3)/class_name(4)——spec §2.1） */
data class PbGoodClassify(
    val classId: Int = 0,
    val className: String = "",
)

data class PbForum(
    val id: Long = 0,
    val name: String = "",
    val avatar: String = "",
    val slogan: String = "",
    val levelName: String = "",
    val isLike: Int = 0,
    val userLevel: Int = 0,
    val memberNum: Long = 0,
    val threadNum: Long = 0,
    val postNum: Long = 0,
    /** 本吧当前经验 / 升级所需经验（吧头经验条，上游 field 13/14） */
    val curScore: Long = 0,
    val levelupScore: Long = 0,
    /** 精选二级分类清单（精选档响应下发，guest 也下发） */
    val goodClassify: List<PbGoodClassify> = emptyList(),
)

data class PbMedia(
    val type: Int = 0,
    val bigPic: String = "",
    val srcPic: String = "",
    val originPic: String = "",
    val width: Int = 0,
    val height: Int = 0,
)

data class PbAbstract(
    val type: Int = 0,
    val text: String = "",
    val link: String = "",
    val src: String = "",
)

data class PbThread(
    val id: Long = 0,
    val threadId: Long = 0,
    val title: String = "",
    val replyNum: Int = 0,
    val viewNum: Int = 0,
    val lastTimeInt: Long = 0,
    val isTop: Int = 0,
    val isGood: Int = 0,
    val createTime: Long = 0,
    val authorId: Long = 0,
    val agreeNum: Int = 0,
    val hasAgree: Int = 0,
    val hotNum: Int = 0,
    val forumName: String = "",
    val author: PbUser? = null,
    val abstracts: List<PbAbstract> = emptyList(),
    val medias: List<PbMedia> = emptyList(),
    val forumInfo: PbForum? = null,
    /** 字段 40：首楼 pid / 字段 52：postId（详情收藏 addstore 需要真实首楼 pid） */
    val firstPostId: Long = 0,
    val postId: Long = 0,
    /** 字段 50：收藏状态（接口常缺省，显示侧仍以本地收藏缓存为准） */
    val collectStatus: Int = 0,
    /** 字段 113（官方 `ala_info`）是否存在 —— 存在即信息流广告 / 直播卡，列表侧整条剔除 */
    val hasAlaInfo: Boolean = false,
    /** [临时诊断] 白名单外字段摘要，形如 `f113w2(len=85),f20w0=3` —— 定位广告贴用，验证后移除 */
    val unknownFields: String = "",
)

data class FrsPageData(
    val user: PbUser?,
    val forum: PbForum?,
    val page: PbPage?,
    val threads: List<PbThread>,
    val users: List<PbUser>,
)

data class FrsPageResponse(val error: PbError?, val data: FrsPageData?)

// ---------------------------------------------------------------- 解码器

object TiebaProtoDecoder {

    fun decodeFrsPageResponse(bytes: ByteArray): FrsPageResponse {
        var error: PbError? = null
        var data: FrsPageData? = null
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            if (tag.wire != 2) {
                reader.skip(tag.wire)
                continue
            }
            val value = reader.readBytes()
            when (tag.field) {
                1 -> error = decodeError(value)
                2 -> data = decodeFrsPageData(value)
            }
        }
        return FrsPageResponse(error, data)
    }

    private fun decodeFrsPageData(bytes: ByteArray): FrsPageData {
        var user: PbUser? = null
        var forum: PbForum? = null
        var page: PbPage? = null
        val threads = ArrayList<PbThread>()
        val users = ArrayList<PbUser>()
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            if (tag.wire == 2) {
                val value = reader.readBytes()
                when (tag.field) {
                    1 -> user = decodeUser(value)
                    2 -> forum = decodeFrsForum(value)
                    3 -> page = decodePage(value)
                    7 -> threads.add(decodeThreadInfo(value))
                    17 -> users.add(decodeUser(value))
                }
            } else {
                reader.skip(tag.wire)
            }
        }
        return FrsPageData(user, forum, page, threads, users)
    }

    private fun decodeError(bytes: ByteArray): PbError {
        var code = 0
        var msg = ""
        var userMsg = ""
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            when {
                tag.field == 1 && tag.wire == 0 -> code = reader.readInt()
                tag.field == 2 && tag.wire == 2 -> msg = reader.readString()
                tag.field == 3 && tag.wire == 2 -> userMsg = reader.readString()
                else -> reader.skip(tag.wire)
            }
        }
        return PbError(code, msg, userMsg)
    }

    private fun decodePage(bytes: ByteArray): PbPage {
        var pageSize = 0
        var offset = 0
        var currentPage = 0
        var totalCount = 0
        var totalPage = 0
        var hasMore = 0
        var hasPrev = 0
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            if (tag.wire != 0) {
                reader.skip(tag.wire)
                continue
            }
            val v = reader.readInt()
            when (tag.field) {
                1 -> pageSize = v
                2 -> offset = v
                3 -> currentPage = v
                4 -> totalCount = v
                5 -> totalPage = v
                6 -> hasMore = v
                7 -> hasPrev = v
            }
        }
        return PbPage(pageSize, offset, currentPage, totalCount, totalPage, hasMore, hasPrev)
    }

    private fun decodeUser(bytes: ByteArray): PbUser {
        var id = 0L
        var name = ""
        var nameShow = ""
        var portrait = ""
        var portraith = ""
        var bimgUrl = ""
        var newIconUrl = ""
        var levelId = 0
        var levelName = ""
        var ip = ""
        var ipAddress = ""
        var postNum = 0
        var threadNum = 0
        var agreeNum = 0
        var totalAgreeNum = 0
        var intro = ""
        var displayIntro = ""
        var fansNum = 0
        var concernNum = 0
        var sex = 0
        var gender = 0
        var hasConcerned = 0
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            when (tag.wire) {
                2 -> {
                    val v = reader.readString()
                    when (tag.field) {
                        3 -> name = v
                        4 -> nameShow = v
                        5 -> portrait = v
                        13 -> bimgUrl = v
                        27 -> portraith = v
                        28 -> ip = v
                        125 -> levelName = v
                        127 -> ipAddress = v
                        139 -> if (newIconUrl.isEmpty()) newIconUrl = v
                        34 -> intro = v
                        138 -> displayIntro = v
                    }
                }
                0 -> {
                    val v = reader.readVarint()
                    when (tag.field) {
                        2 -> id = v
                        23 -> levelId = v.toInt()
                        37 -> postNum = v.toInt()
                        87 -> threadNum = v.toInt()
                        88 -> agreeNum = v.toInt()
                        118 -> totalAgreeNum = v.toInt()
                        30 -> fansNum = v.toInt()
                        31 -> concernNum = v.toInt()
                        32 -> sex = v.toInt()
                        35 -> hasConcerned = v.toInt()
                        42 -> gender = v.toInt()
                    }
                }
                else -> reader.skip(tag.wire)
            }
        }
        return PbUser(
            id = id,
            name = name,
            nameShow = nameShow,
            portrait = portrait,
            portraith = portraith,
            bimgUrl = bimgUrl,
            newIconUrl = newIconUrl,
            levelId = levelId,
            levelName = levelName,
            ip = ip,
            ipAddress = ipAddress,
            postNum = postNum,
            threadNum = threadNum,
            agreeNum = agreeNum,
            totalAgreeNum = totalAgreeNum,
            intro = intro,
            displayIntro = displayIntro,
            fansNum = fansNum,
            concernNum = concernNum,
            sex = sex,
            gender = gender,
            hasConcerned = hasConcerned,
        )
    }

    /** good_classify 项（嵌套消息，spec §2.1：class_id=3 / class_name=4；name(1)/id(2) 兼容解析） */
    private fun decodeGoodClassify(bytes: ByteArray): PbGoodClassify {
        var classId = 0
        var className = ""
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            when (tag.wire) {
                0 -> if (tag.field == 2 || tag.field == 3) classId = reader.readVarint().toInt()
                2 -> when (tag.field) {
                    1 -> className = reader.readString()
                    4 -> className = reader.readString()
                }
                else -> reader.skip(tag.wire)
            }
        }
        return PbGoodClassify(classId, className)
    }

    private fun decodeFrsForum(bytes: ByteArray): PbForum {
        var id = 0L
        var name = ""
        var avatar = ""
        var slogan = ""
        var levelName = ""
        var isLike = 0
        var userLevel = 0
        var memberNum = 0L
        var threadNum = 0L
        var postNum = 0L
        var curScore = 0L
        var levelupScore = 0L
        val goodClassify = ArrayList<PbGoodClassify>()
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            when (tag.wire) {
                2 -> {
                    // good_classify（field 21）：嵌套消息必须 readBytes 解码，落进 readString 通道会产出乱码（spec §3）
                    if (tag.field == 21) {
                        goodClassify.add(decodeGoodClassify(reader.readBytes()))
                    } else {
                        val v = reader.readString()
                        when (tag.field) {
                            2 -> name = v
                            8 -> levelName = v
                            24 -> avatar = v
                            25 -> slogan = v
                        }
                    }
                }
                0 -> {
                    val v = reader.readVarint()
                    when (tag.field) {
                        1 -> id = v
                        6 -> isLike = v.toInt()
                        7 -> userLevel = v.toInt()
                        9 -> memberNum = v
                        10 -> threadNum = v
                        11 -> postNum = v
                        // 本吧经验 / 升级经验（吧头经验条）
                        13 -> curScore = v
                        14 -> levelupScore = v
                    }
                }
                else -> reader.skip(tag.wire)
            }
        }
        return PbForum(id, name, avatar, slogan, levelName, isLike, userLevel, memberNum, threadNum, postNum, curScore, levelupScore, goodClassify)
    }

    private fun decodeSimpleForum(bytes: ByteArray): PbForum {
        var id = 0L
        var name = ""
        var avatar = ""
        var memberNum = 0L
        var postNum = 0L
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            when (tag.wire) {
                2 -> {
                    val v = reader.readString()
                    when (tag.field) {
                        2 -> name = v
                        4 -> avatar = v
                    }
                }
                0 -> {
                    val v = reader.readVarint()
                    when (tag.field) {
                        1 -> id = v
                        12 -> memberNum = v
                        13 -> postNum = v
                    }
                }
                else -> reader.skip(tag.wire)
            }
        }
        return PbForum(id = id, name = name, avatar = avatar, memberNum = memberNum, postNum = postNum)
    }

    private fun decodeThreadInfo(bytes: ByteArray): PbThread {
        var id = 0L
        var threadId = 0L
        var title = ""
        var replyNum = 0
        var viewNum = 0
        var lastTimeInt = 0L
        var isTop = 0
        var isGood = 0
        var createTime = 0L
        var authorId = 0L
        var agreeNum = 0
        var hasAgree = 0
        var hotNum = 0
        var forumName = ""
        var author: PbUser? = null
        val abstracts = ArrayList<PbAbstract>()
        val medias = ArrayList<PbMedia>()
        var forumInfo: PbForum? = null
        var firstPostId = 0L
        var postId = 0L
        var collectStatus = 0
        // [临时诊断] 未知字段留痕（广告贴定位），验证后移除
        val unk = StringBuilder()
        var hasAla = false

        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            when (tag.wire) {
                2 -> {
                    when (tag.field) {
                        // author：不同 proto 版本字段号不同（17 旧版 / 18 标准版），兼容两者
                        17, 18 -> author = decodeUser(reader.readBytes())
                        21 -> abstracts.add(decodeAbstract(reader.readBytes()))
                        22 -> medias.add(decodeMedia(reader.readBytes()))
                        126 -> {
                            val a = decodeAgree(reader.readBytes())
                            agreeNum = maxOf(agreeNum, a.agreeNum)
                            hasAgree = maxOf(hasAgree, a.hasAgree)
                        }
                        155 -> forumInfo = decodeSimpleForum(reader.readBytes())
                        else -> {
                            val v = reader.readString()
                            when (tag.field) {
                                3 -> title = v
                                28 -> forumName = v
                                else -> {
                                    // [临时诊断] 白名单外 wire2 字段（113 = 官方 ala_info 广告标记）
                                    if (tag.field == 113) hasAla = true
                                    unk.diagField(tag.field, 2, v)
                                }
                            }
                        }
                    }
                }
                0 -> {
                    val v = reader.readVarint()
                    when (tag.field) {
                        1 -> id = v
                        2 -> threadId = v
                        4 -> replyNum = v.toInt()
                        5 -> viewNum = v.toInt()
                        7 -> lastTimeInt = v
                        9 -> isTop = v.toInt()
                        10 -> isGood = v.toInt()
                        40 -> firstPostId = v
                        45 -> createTime = v
                        50 -> collectStatus = v.toInt()
                        52 -> postId = v
                        56 -> authorId = v
                        124 -> agreeNum = maxOf(agreeNum, v.toInt())
                        125 -> if (v == 0L || v == 1L) hasAgree = maxOf(hasAgree, v.toInt())
                        182 -> hotNum = v.toInt()
                        else -> unk.diagVarint(tag.field, v) // [临时诊断] 白名单外 varint 字段
                    }
                }
                else -> {
                    unk.diagFixed(tag.field, tag.wire) // [临时诊断] 白名单外定长字段
                    reader.skip(tag.wire)
                }
            }
        }
        return PbThread(
            id = id,
            threadId = threadId,
            title = title,
            replyNum = replyNum,
            viewNum = viewNum,
            lastTimeInt = lastTimeInt,
            isTop = isTop,
            isGood = isGood,
            createTime = createTime,
            authorId = authorId,
            agreeNum = agreeNum,
            hasAgree = hasAgree,
            hotNum = hotNum,
            forumName = forumName,
            author = author,
            abstracts = abstracts,
            medias = medias,
            forumInfo = forumInfo,
            firstPostId = firstPostId,
            postId = postId,
            collectStatus = collectStatus,
            hasAlaInfo = hasAla,
            unknownFields = unk.toString(),
        )
    }

    // ------------------------------------------------------------ [临时诊断] 未知字段摘要（广告贴定位）
    private fun StringBuilder.diagVarint(field: Int, v: Long) {
        if (isNotEmpty()) append(',')
        append('f').append(field).append("w0=").append(v)
    }

    private fun StringBuilder.diagFixed(field: Int, wire: Int) {
        if (isNotEmpty()) append(',')
        append('f').append(field).append('w').append(wire)
    }

    private fun StringBuilder.diagField(field: Int, wire: Int, text: String) {
        if (isNotEmpty()) append(',')
        append('f').append(field).append('w').append(wire).append("(len=").append(text.length).append(')')
        val head = text.take(24)
        val printable = head.isNotEmpty() && head.all {
            it.code in 32..126 || it.code in 0x4E00..0x9FFF || it.code in 0x3000..0x303F || it.code in 0xFF00..0xFFEF
        }
        if (printable) append('=').append(head.replace(' ', '_'))
    }

    private fun decodeAbstract(bytes: ByteArray): PbAbstract {
        var type = 0
        var text = ""
        var link = ""
        var src = ""
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            when (tag.wire) {
                2 -> {
                    val v = reader.readString()
                    when (tag.field) {
                        2 -> text = v
                        3 -> link = v
                        4 -> src = v
                    }
                }
                0 -> if (tag.field == 1) type = reader.readInt() else reader.skip(tag.wire)
                else -> reader.skip(tag.wire)
            }
        }
        return PbAbstract(type, text, link, src)
    }

    private fun decodeMedia(bytes: ByteArray): PbMedia {
        var type = 0
        var bigPic = ""
        var srcPic = ""
        var originPic = ""
        var width = 0
        var height = 0
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            when (tag.wire) {
                2 -> {
                    val v = reader.readString()
                    when (tag.field) {
                        3 -> bigPic = v
                        8 -> srcPic = v
                        15 -> originPic = v
                    }
                }
                0 -> {
                    val v = reader.readInt()
                    when (tag.field) {
                        1 -> type = v
                        10 -> width = v
                        11 -> height = v
                    }
                }
                else -> reader.skip(tag.wire)
            }
        }
        return PbMedia(type, bigPic, srcPic, originPic, width, height)
    }

    // ============================================================ 详情（pb/page）

    fun decodePbPageResponse(bytes: ByteArray): PbPageResponse {
        var error: PbError? = null
        var data: PbPageData? = null
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            if (tag.wire != 2) {
                reader.skip(tag.wire)
                continue
            }
            val value = reader.readBytes()
            when (tag.field) {
                1 -> error = decodeError(value)
                2 -> data = decodePbPageData(value)
            }
        }
        return PbPageResponse(error, data)
    }

    private fun decodePbPageData(bytes: ByteArray): PbPageData {
        var user: PbUser? = null
        var forum: PbForum? = null
        var page: PbPage? = null
        var thread: PbThread? = null
        val posts = ArrayList<PbPost>()
        val users = ArrayList<PbUser>()
        var hasFloor = 0
        var serverTime = 0L

        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            when (tag.wire) {
                2 -> {
                    val value = reader.readBytes()
                    when (tag.field) {
                        1 -> user = decodeUser(value)
                        2 -> forum = decodeSimpleForum(value)
                        3 -> page = decodePage(value)
                        6 -> posts.add(decodePost(value))
                        8 -> thread = decodeThreadInfo(value)
                        13 -> users.add(decodeUser(value))
                        39 -> forum = forum ?: decodeSimpleForum(value)
                    }
                }
                0 -> {
                    val v = reader.readVarint()
                    when (tag.field) {
                        7 -> hasFloor = v.toInt()
                        14 -> serverTime = v
                    }
                }
                else -> reader.skip(tag.wire)
            }
        }
        return PbPageData(user, forum, page, thread, posts, users, hasFloor, serverTime)
    }

    /**
     * 楼层（对齐鸿蒙 `decodePost` 的**严格字段分类**）：
     * - field 13 = sub_post_number（楼中楼数），**不是**点赞数；
     * - 点赞数在 field 37 的 Agree 消息内（f1=agreeNum / f2=hasAgree）；
     * - field 124/125 为旧协议兼容候选（124 只取 0~99999999，且与 Agree 取 max；125 为 OR）；
     * - 其他未知 varint 字段**一律不写**，避免 time/authorId 大数字污染点赞候选。
     */
    private fun decodePost(bytes: ByteArray): PbPost {
        var id = 0L
        var floor = 0
        var time = 0L
        var authorId = 0L
        var subPostNumber = 0
        var agreeNum = 0
        var hasAgree = 0
        var agreeType = 0
        var author: PbUser? = null
        val content = ArrayList<PbContent>()
        val subPosts = ArrayList<PbSubPost>()

        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            when (tag.wire) {
                2 -> {
                    val value = reader.readBytes()
                    when (tag.field) {
                        5 -> content.add(decodePbContent(value))
                        15 -> subPosts.addAll(decodePostSubPost(value))
                        23 -> author = decodeUser(value)
                        37 -> {
                            val agree = decodeAgree(value)
                            agreeNum = agree.agreeNum
                            hasAgree = agree.hasAgree
                            agreeType = agree.agreeType
                        }
                    }
                }
                0 -> {
                    val v = reader.readVarint()
                    when (tag.field) {
                        1 -> id = v
                        3 -> floor = v.toInt()
                        4 -> time = v
                        6 -> authorId = v
                        19 -> authorId = v // authorId 的另一种写法
                        13 -> subPostNumber = v.toInt()
                        14 -> if (v == 0L || v == 1L) hasAgree = maxOf(hasAgree, v.toInt())
                        124 -> if (v in 0..99_999_999) agreeNum = maxOf(agreeNum, v.toInt())
                        125 -> if (v == 0L || v == 1L) hasAgree = maxOf(hasAgree, v.toInt())
                    }
                }
                else -> reader.skip(tag.wire)
            }
        }
        return PbPost(id, floor, time, authorId, subPostNumber, agreeNum, hasAgree, agreeType, author, content, subPosts)
    }

    private fun decodeAgree(bytes: ByteArray): PbAgree {
        var agreeNum = 0
        var hasAgree = 0
        var agreeType = 0
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            if (tag.wire != 0) {
                reader.skip(tag.wire)
                continue
            }
            val v = reader.readVarint()
            when (tag.field) {
                1 -> agreeNum = v.toInt()
                2 -> hasAgree = v.toInt()
                3 -> agreeType = v.toInt()
            }
        }
        return PbAgree(agreeNum, hasAgree, agreeType)
    }

    private fun decodeMemeInfo(bytes: ByteArray): PbMemeInfo {
        var pckId = 0
        var picId = 0
        var picUrl = ""
        var thumbnail = ""
        var detailLink = ""
        var width = 0
        var height = 0
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            when (tag.wire) {
                2 -> {
                    val v = reader.readString()
                    when (tag.field) {
                        3 -> picUrl = v
                        4 -> thumbnail = v
                        7 -> detailLink = v
                    }
                }
                0 -> {
                    val v = reader.readInt()
                    when (tag.field) {
                        1 -> pckId = v
                        2 -> picId = v
                        5 -> width = v
                        6 -> height = v
                    }
                }
                else -> reader.skip(tag.wire)
            }
        }
        return PbMemeInfo(pckId, picId, picUrl, thumbnail, detailLink, width, height)
    }

    private fun decodePbContent(bytes: ByteArray): PbContent {
        var type = 0
        var text = ""
        var link = ""
        var src = ""
        var bigSrc = ""
        var cdnSrc = ""
        var bigCdnSrc = ""
        var originSrc = ""
        var bsize = ""
        var bigSize = ""
        var imgType = ""
        var c = ""
        var width = 0
        var height = 0
        var cdnSrcActive = ""
        var memeInfo: PbMemeInfo? = null
        var originSize = 0L
        var isLongPic = 0
        var showOriginalBtn = 0
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            when (tag.wire) {
                2 -> {
                    if (tag.field == 33) {
                        memeInfo = decodeMemeInfo(reader.readBytes())
                    } else {
                        val v = reader.readString()
                        when (tag.field) {
                            2 -> text = v
                            3 -> link = v
                            4 -> src = v
                            5 -> bsize = v
                            6 -> bigSrc = v
                            7 -> bigSize = v
                            8 -> cdnSrc = v
                            9 -> bigCdnSrc = v
                            10 -> imgType = v
                            11 -> c = v
                            25 -> originSrc = v
                            36 -> cdnSrcActive = v
                        }
                    }
                }
                0 -> {
                    val v = reader.readVarint()
                    when (tag.field) {
                        1 -> type = v.toInt()
                        18 -> width = v.toInt()
                        19 -> height = v.toInt()
                        27 -> originSize = v
                        34 -> isLongPic = v.toInt()
                        35 -> showOriginalBtn = v.toInt()
                    }
                }
                else -> reader.skip(tag.wire)
            }
        }
        return PbContent(
            type = type, text = text, link = link, src = src, bigSrc = bigSrc,
            cdnSrc = cdnSrc, bigCdnSrc = bigCdnSrc, originSrc = originSrc,
            bsize = bsize, bigSize = bigSize, imgType = imgType, c = c,
            width = width, height = height,
            cdnSrcActive = cdnSrcActive, memeInfo = memeInfo,
            originSize = originSize, isLongPic = isLongPic, showOriginalBtn = showOriginalBtn,
        )
    }

    // ============================================================ 楼中楼

    /** Post.field15 → PostSubPost.field2 → repeated SubPostList */
    private fun decodePostSubPost(bytes: ByteArray): List<PbSubPost> {
        val result = ArrayList<PbSubPost>()
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            if (tag.wire == 2 && tag.field == 2) {
                result.add(decodeSubPostList(reader.readBytes()))
            } else {
                reader.skip(tag.wire)
            }
        }
        return result
    }

    private fun decodeSubPostList(bytes: ByteArray): PbSubPost {
        var id = 0L
        var time = 0L
        var authorId = 0L
        var floor = 0
        var title = ""
        var author: PbUser? = null
        val content = ArrayList<PbContent>()
        var agreeNum = 0
        var hasAgree = 0
        var agreeType = 0

        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            when (tag.wire) {
                2 -> {
                    val value = reader.readBytes()
                    when (tag.field) {
                        2 -> content.add(decodePbContent(value))
                        5 -> title = String(value, Charsets.UTF_8)
                        7 -> author = decodeUser(value)
                        9 -> {
                            val agree = decodeAgree(value)
                            agreeNum = maxOf(agreeNum, agree.agreeNum)
                            hasAgree = maxOf(hasAgree, agree.hasAgree)
                            agreeType = maxOf(agreeType, agree.agreeType)
                        }
                    }
                }
                0 -> {
                    val v = reader.readVarint()
                    when (tag.field) {
                        1 -> id = v
                        3 -> time = v
                        4 -> authorId = v
                        6 -> floor = v.toInt()
                        // pb/page 楼中楼预览字段号不稳定：未分配 varint 字段启发式归类（对齐鸿蒙）
                        124 -> if (v in 0..99_999_999) agreeNum = maxOf(agreeNum, v.toInt())
                        125 -> if (v == 0L || v == 1L) hasAgree = maxOf(hasAgree, v.toInt())
                        else -> {
                            if (v == 0L || v == 1L) {
                                hasAgree = maxOf(hasAgree, v.toInt())
                            } else if (v in 2..99_999_999) {
                                agreeNum = maxOf(agreeNum, v.toInt())
                            }
                        }
                    }
                }
                else -> reader.skip(tag.wire)
            }
        }
        return PbSubPost(id, time, authorId, floor, title, author, content, agreeNum, hasAgree, agreeType)
    }

    // ============================================================ 楼中楼详情（pb/floor）

    fun decodePbFloorResponse(bytes: ByteArray): PbFloorResponse {
        var error: PbError? = null
        var data: PbFloorData? = null
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            if (tag.wire != 2) {
                reader.skip(tag.wire)
                continue
            }
            val value = reader.readBytes()
            when (tag.field) {
                1 -> error = decodeError(value)
                2 -> data = decodePbFloorData(value)
            }
        }
        return PbFloorResponse(error, data)
    }

    private fun decodePbFloorData(bytes: ByteArray): PbFloorData {
        var page: PbPage? = null
        var post: PbPost? = null
        var thread: PbThread? = null
        var forum: PbForum? = null
        val subPosts = ArrayList<PbSubPost>()

        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            if (tag.wire != 2) {
                reader.skip(tag.wire)
                continue
            }
            val value = reader.readBytes()
            when (tag.field) {
                1 -> page = decodePage(value)
                3 -> post = decodePost(value)
                4 -> subPosts.add(decodeSubPostList(value))
                5 -> thread = decodeThreadInfo(value)
                6 -> forum = decodeSimpleForum(value)
            }
        }
        return PbFloorData(page, post, subPosts, thread, forum)
    }

    // ============================================================ 用户发帖（关注动态用）

    /**
     * `c/u/feed/userpost?cmd=303002`：error(1) / data(2){ postList(1) repeated PostInfoList }
     *
     * PostInfoList 字段：1 forumId / 2 threadId / 3 postId / 4 isThread / 5 createTime /
     * 17 replyNum / 18 userId / 37 agreeNum / 6 forumName / 7 title / 8 content(repeated Abstract) /
     * 10 userName / 35 nameShow
     */
    fun decodeUserPostList(bytes: ByteArray): List<PbPostInfo> {
        val out = ArrayList<PbPostInfo>()
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            if (tag.wire != 2) {
                reader.skip(tag.wire)
                continue
            }
            val value = reader.readBytes()
            when (tag.field) {
                1 -> decodeError(value) // error 消息，忽略（调用方错误码另判）
                2 -> {
                    val dataReader = ProtoReader(value)
                    while (dataReader.hasNext()) {
                        val t = dataReader.readTag() ?: break
                        if (t.wire == 2 && t.field == 1) {
                            out.add(decodePostInfo(dataReader.readBytes()))
                        } else {
                            dataReader.skip(t.wire)
                        }
                    }
                }
            }
        }
        return out
    }

    private fun decodePostInfo(bytes: ByteArray): PbPostInfo {
        var forumId = 0L
        var threadId = 0L
        var postId = 0L
        var createTime = 0L
        var replyNum = 0
        var userId = 0L
        var agreeNum = 0
        var forumName = ""
        var title = ""
        var userName = ""
        var nameShow = ""
        var contentHtml = ""
        val texts = ArrayList<String>()
        val images = ArrayList<String>()
        val origins = ArrayList<String>()

        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            when (tag.wire) {
                2 -> {
                    val value = reader.readBytes()
                    when (tag.field) {
                        6 -> forumName = String(value, Charsets.UTF_8)
                        7 -> title = String(value, Charsets.UTF_8)
                        // 8 = content、15 = abstract，两段都要看 ——
                        // 鸿蒙 extractContentImages 是 `(abstract ?? []).concat(content ?? [])`，
                        // 只解 content 会**丢掉 abstract 里的图片**（关注页宫格空就是这条）。
                        8, 15 -> {
                            val abs = decodeAbstract(value)
                            collectImagePart(abs, images, origins, texts)
                        }
                        // 14 = abstract 的纯文本片段（也是 repeated，可能是纯 URL）
                        14 -> {
                            val s = String(value, Charsets.UTF_8)
                            if (s.startsWith("http")) addImage(s, images, origins) else texts.add(s)
                        }
                        10 -> userName = String(value, Charsets.UTF_8)
                        // 9 = contentHtml：pb 图片段缺失时，图片只能从这里（<img class="BDE_Image">）拿
                        9 -> contentHtml = String(value, Charsets.UTF_8)
                        35 -> nameShow = String(value, Charsets.UTF_8)
                    }
                }
                0 -> {
                    val v = reader.readVarint()
                    when (tag.field) {
                        1 -> forumId = v
                        2 -> threadId = v
                        3 -> postId = v
                        5 -> createTime = v
                        17 -> replyNum = v.toInt()
                        18 -> userId = v
                        37 -> agreeNum = v.toInt()
                    }
                }
                else -> reader.skip(tag.wire)
            }
        }
        return PbPostInfo(
            forumId = forumId,
            threadId = threadId,
            postId = postId,
            createTime = createTime,
            replyNum = replyNum,
            userId = userId,
            agreeNum = agreeNum,
            forumName = forumName,
            title = title,
            userName = userName,
            nameShow = nameShow,
            abstractText = texts.joinToString(""),
            // 图片：pb 段优先，**为空时退回 contentHtml 的 <img class="BDE_Image">**
            // （对齐鸿蒙 `pickPostImages` 的两级策略；只看 pb 会得到 0 张图）
            images = if (images.isNotEmpty()) images else parseHtmlImages(contentHtml),
            imageOrigins = if (origins.isNotEmpty()) origins else parseHtmlImages(contentHtml),
            contentHtml = contentHtml,
        )
    }

    /** 从 contentHtml 里抓 BDE_Image 的 src，并做 URL 归一（鸿蒙 `pickPostImages` 第 2 级） */
    private fun parseHtmlImages(html: String): List<String> {
        if (html.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        val tagRegex = Regex("""<img[^>]*>""", RegexOption.IGNORE_CASE)
        val srcRegex = Regex("""src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        for (m in tagRegex.findAll(html)) {
            val tag = m.value
            if (!tag.contains("BDE_Image")) continue
            val src = srcRegex.find(tag)?.groupValues?.get(1) ?: continue
            var u = src
            if (u.startsWith("//")) u = "https:$u"
            if (u.startsWith("http://")) u = "https://" + u.removePrefix("http://")
            // 老域替换：与 ImageCache 归一一致，避免防盗链占位图
            if (u.startsWith("https://tiebapic.baidu.com/")) {
                u = u.replace("tiebapic.baidu.com", "imgsrc.baidu.com")
            }
            if (u.isNotEmpty() && !out.contains(u)) {
                out.add(u)
                if (out.size >= 9) break
            }
        }
        return out
    }

    /**
     * 单个 Abstract 片段归类（对齐鸿蒙 `extractContentImages`）：
     * **`link` 以 `http` 开头即视为图片**，不判断 type；其余当正文文本。
     */
    private fun collectImagePart(
        abs: PbAbstract,
        images: MutableList<String>,
        origins: MutableList<String>,
        texts: MutableList<String>,
    ) {
        val link = abs.link.trim()
        if (link.startsWith("http")) {
            addImage(link, images, origins)
            return
        }
        if (abs.text.isNotEmpty()) texts.add(abs.text)
    }

    /** 去重 + 上限 9 张（鸿蒙同限） */
    private fun addImage(url: String, images: MutableList<String>, origins: MutableList<String>) {
        if (images.size >= 9) return
        if (images.contains(url)) return
        images.add(url)
        origins.add(url)
    }

    // ============================================================ 用户资料（昵称校准）

    /** `c/u/user/profile?cmd=303012`：error(1) / data(2){ user(1) } */
    fun decodeProfileUser(bytes: ByteArray): PbUser? {
        var user: PbUser? = null
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            if (tag.wire != 2) {
                reader.skip(tag.wire)
                continue
            }
            val value = reader.readBytes()
            if (tag.field != 2) continue
            val dataReader = ProtoReader(value)
            while (dataReader.hasNext()) {
                val t = dataReader.readTag() ?: break
                if (t.wire != 2) {
                    dataReader.skip(t.wire)
                    continue
                }
                val v = dataReader.readBytes()
                if (t.field == 1) user = decodeUser(v)
            }
        }
        return user
    }

    /**
     * profile 接口错误体（`c/u/user/profile?cmd=303012` 顶层 `error(1)`）；成功响应无 error 字段返回 null。
     */
    fun decodeProfileError(bytes: ByteArray): PbError? {
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            if (tag.wire != 2) {
                reader.skip(tag.wire)
                continue
            }
            val value = reader.readBytes()
            if (tag.field == 1) return decodeError(value)
        }
        return null
    }

    /**
     * profile 响应统计（`c/u/user/profile?cmd=303012`）：
     * 顶层 `data(2)` → `user(1)`（threadNum 87 / postNum 37 / agreeNum 88 / totalAgreeNum 118）
     * + `userAgreeInfo(14)` → `totalAgreeNum(1)`。任一缺失按 0 返回。
     */
    fun decodeProfileStats(bytes: ByteArray): PbProfileStats? {
        var user: PbUser? = null
        var agreeTotal = 0
        var sawData = false
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            if (tag.wire != 2) {
                reader.skip(tag.wire)
                continue
            }
            val value = reader.readBytes()
            if (tag.field != 2) continue
            sawData = true
            val dr = ProtoReader(value)
            while (dr.hasNext()) {
                val t = dr.readTag() ?: break
                if (t.wire != 2) {
                    dr.skip(t.wire)
                    continue
                }
                val v = dr.readBytes()
                when (t.field) {
                    1 -> user = decodeUser(v)
                    14 -> {
                        val ar = ProtoReader(v)
                        while (ar.hasNext()) {
                            val at = ar.readTag() ?: break
                            if (at.wire == 0) {
                                val n = ar.readVarint()
                                if (at.field == 1) agreeTotal = n.toInt()
                            } else {
                                ar.skip(at.wire)
                            }
                        }
                    }
                }
            }
        }
        return if (sawData) PbProfileStats(user, agreeTotal) else null
    }

    /**
     * 黑名单旧版查询响应（`userMuteQuery?cmd=303028`，对齐鸿蒙 `decodeUserMuteQueryResponse`）：
     * 顶层 `data(1){ mute_user(1) repeated, page(2) }` / `error(2)`；
     * mute_user：`user_id(1) user_name(2) mute_time(3) portrait(4) name_show(5)`。
     */
    fun decodeUserMuteQueryResponse(bytes: ByteArray): PbMuteQueryResult {
        val list = ArrayList<PbMuteUser>()
        var hasMore = false
        var totalCount = 0
        var errorCode = 0
        var errorMsg = ""
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            if (tag.wire != 2) {
                reader.skip(tag.wire)
                continue
            }
            val value = reader.readBytes()
            when (tag.field) {
                1 -> {
                    val dr = ProtoReader(value)
                    while (dr.hasNext()) {
                        val t = dr.readTag() ?: break
                        if (t.wire != 2) {
                            dr.skip(t.wire)
                            continue
                        }
                        val v = dr.readBytes()
                        if (t.field == 1) {
                            var userId = ""
                            var userName = ""
                            var nameShow = ""
                            var portrait = ""
                            var muteTime = 0L
                            val mr = ProtoReader(v)
                            while (mr.hasNext()) {
                                val mt = mr.readTag() ?: break
                                when (mt.wire) {
                                    0 -> if (mt.field == 1) userId = mr.readVarint().toString()
                                        else if (mt.field == 3) muteTime = mr.readVarint() else mr.skip(mt.wire)
                                    2 -> {
                                        val s = mr.readString()
                                        when (mt.field) {
                                            2 -> userName = s
                                            4 -> portrait = s
                                            5 -> nameShow = s
                                        }
                                    }
                                    else -> mr.skip(mt.wire)
                                }
                            }
                            list.add(PbMuteUser(userId, userName, nameShow, portrait, muteTime))
                        } else if (t.field == 2) {
                            val page = decodePage(v)
                            hasMore = page.hasMore == 1
                            totalCount = page.totalCount
                        }
                    }
                }
                2 -> {
                    val err = decodeError(value)
                    errorCode = err.errorCode
                    errorMsg = err.errorMsg
                }
            }
        }
        return PbMuteQueryResult(list, hasMore, totalCount, errorCode, errorMsg)
    }

    /**
     * SetUserBlack 响应（`c/c/user/setUserBlack?cmd=309697`）：顶层 `error(1)`；无 error 视为成功。
     */
    fun decodeSetUserBlackError(bytes: ByteArray): PbError? {
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            if (tag.wire != 2) {
                reader.skip(tag.wire)
                continue
            }
            val value = reader.readBytes()
            if (tag.field == 1) return decodeError(value)
        }
        return null
    }

    /**
     * 个人帖子接口错误体（`c/u/feed/userpost?cmd=303002` 顶层 `error(1)`）；
     * 成功响应无 error 字段时返回 null（列表解码复用 [decodeUserPostList]）。
     */
    fun decodeUserPostError(bytes: ByteArray): PbError? {
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            if (tag.wire != 2) {
                reader.skip(tag.wire)
                continue
            }
            val value = reader.readBytes()
            if (tag.field == 1) return decodeError(value)
        }
        return null
    }

    /**
     * AddPost 响应（`c/c/post/add?cmd=309731&format=protobuf`）：
     * 顶层 error(1) / data(2){ field 3 = 新楼层 pid }；无 error 或 errorCode=0 视为成功。
     */
    fun decodeAddPostResponse(bytes: ByteArray): PbAddPostResult {
        var errorCode = 0
        var errorMsg = ""
        var userMsg = ""
        var newPid = ""
        val reader = ProtoReader(bytes)
        while (reader.hasNext()) {
            val tag = reader.readTag() ?: break
            if (tag.wire != 2) {
                reader.skip(tag.wire)
                continue
            }
            val value = reader.readBytes()
            when (tag.field) {
                1 -> {
                    val err = decodeError(value)
                    if (err.errorCode != 0 || err.errorMsg.isNotEmpty() || err.userMsg.isNotEmpty()) {
                        errorCode = err.errorCode
                        errorMsg = err.errorMsg
                        userMsg = err.userMsg
                    }
                }
                2 -> {
                    val dr = ProtoReader(value)
                    while (dr.hasNext()) {
                        val t = dr.readTag() ?: break
                        if (t.wire == 2 && t.field == 3) {
                            newPid = dr.readString()
                        } else {
                            dr.skip(t.wire)
                        }
                    }
                }
            }
        }
        return PbAddPostResult(errorCode, errorMsg, userMsg, newPid)
    }
}

// ---------------------------------------------------------------- 详情模型

data class PbContent(
    val type: Int = 0,
    val text: String = "",
    val link: String = "",
    val src: String = "",
    val bigSrc: String = "",
    val cdnSrc: String = "",
    val bigCdnSrc: String = "",
    val originSrc: String = "",
    val bsize: String = "",
    val bigSize: String = "",
    val imgType: String = "",
    val c: String = "",
    val width: Int = 0,
    val height: Int = 0,
    /** 字段 36：cdnSrcActive（部分内容图片活跃 CDN 链） */
    val cdnSrcActive: String = "",
    /** 字段 33：表情包信息（pckId/picId/宽高/图床 url） */
    val memeInfo: PbMemeInfo? = null,
    val originSize: Long = 0,
    val isLongPic: Int = 0,
    val showOriginalBtn: Int = 0,
)

data class PbMemeInfo(
    val pckId: Int = 0,
    val picId: Int = 0,
    val picUrl: String = "",
    val thumbnail: String = "",
    val detailLink: String = "",
    val width: Int = 0,
    val height: Int = 0,
)

data class PbAgree(val agreeNum: Int = 0, val hasAgree: Int = 0, val agreeType: Int = 0)

data class PbPost(
    val id: Long = 0,
    val floor: Int = 0,
    val time: Long = 0,
    val authorId: Long = 0,
    val subPostNumber: Int = 0,
    val agreeNum: Int = 0,
    val hasAgree: Int = 0,
    val agreeType: Int = 0,
    val author: PbUser? = null,
    val content: List<PbContent> = emptyList(),
    val subPosts: List<PbSubPost> = emptyList(),
)

/** 楼中楼评论（对齐鸿蒙 `decodeSubPostList`） */
data class PbSubPost(
    val id: Long = 0,
    val time: Long = 0,
    val authorId: Long = 0,
    val floor: Int = 0,
    val title: String = "",
    val author: PbUser? = null,
    val content: List<PbContent> = emptyList(),
    val agreeNum: Int = 0,
    val hasAgree: Int = 0,
    val agreeType: Int = 0,
)

/** AddPost 响应解码结果（`c/c/post/add?cmd=309731&format=protobuf`） */
data class PbAddPostResult(
    val errorCode: Int = 0,
    val errorMsg: String = "",
    val userMsg: String = "",
    val newPid: String = "",
)

data class PbPageData(
    val user: PbUser?,
    val forum: PbForum?,
    val page: PbPage?,
    val thread: PbThread?,
    val posts: List<PbPost>,
    val users: List<PbUser>,
    val hasFloor: Int,
    val serverTime: Long,
)

data class PbPageResponse(val error: PbError?, val data: PbPageData?)

data class PbFloorData(
    val page: PbPage?,
    val post: PbPost?,
    val subPosts: List<PbSubPost>,
    val thread: PbThread?,
    val forum: PbForum?,
)

data class PbFloorResponse(val error: PbError?, val data: PbFloorData?)

/** 用户发帖列表项（`c/u/feed/userpost`） */
data class PbPostInfo(
    val forumId: Long = 0,
    val threadId: Long = 0,
    val postId: Long = 0,
    val createTime: Long = 0,
    val replyNum: Int = 0,
    val userId: Long = 0,
    val agreeNum: Int = 0,
    val forumName: String = "",
    val title: String = "",
    val userName: String = "",
    val nameShow: String = "",
    val abstractText: String = "",
    val images: List<String> = emptyList(),
    val imageOrigins: List<String> = emptyList(),
    /** 正文 HTML（图片兜底来源，`<img class="BDE_Image">`） */
    val contentHtml: String = "",
)

/**
 * 楼中楼请求（`c/f/pb/floor?cmd=302002`）：data(1){ tid(1) pid(2) pn(4) common(9) }
 */
fun TiebaProtoSchema.pbFloorRequest(tid: Long, pid: Long, pn: Int, common: ByteArray): ByteArray {
    val writer = ProtoWriter()
    writer.writeVarint(1, tid)
    writer.writeVarint(2, pid)
    writer.writeVarint(4, pn)
    writer.writeMessage(9, common)
    val request = ProtoWriter()
    request.writeMessage(1, writer.toByteArray())
    return request.toByteArray()
}

/**
 * 用户资料请求（`c/u/user/profile?cmd=303012`）：data(1){ uid(1) load_type(2)=1 page(6) common(9) }
 */
/**
 * 用户发帖请求（`c/u/feed/userpost?cmd=303002`）：
 * data(1){ uid(1) rn(2)=20 is_thread(4) pn(5)=1 page(26) common(27) }
 */
fun TiebaProtoSchema.userPostRequest(
    userId: Long,
    page: Int,
    isThread: Boolean,
    common: ByteArray,
): ByteArray {
    val writer = ProtoWriter()
    writer.writeVarint(1, userId)
    writer.writeVarint(2, 20)
    writer.writeVarint(4, if (isThread) 1 else 0)
    writer.writeVarint(5, 1)
    writer.writeVarint(26, page)
    writer.writeMessage(27, common)
    val request = ProtoWriter()
    request.writeMessage(1, writer.toByteArray())
    return request.toByteArray()
}

fun TiebaProtoSchema.profileRequest(uid: Long, page: Int, common: ByteArray): ByteArray {
    val writer = ProtoWriter()
    writer.writeVarint(1, uid)
    writer.writeVarint(2, 1)
    writer.writeVarint(6, page)
    writer.writeMessage(9, common)
    val request = ProtoWriter()
    request.writeMessage(1, writer.toByteArray())
    return request.toByteArray()
}

/**
 * 黑名单旧版查询（`tiebac c/u/user/userMuteQuery?cmd=303028`）：
 * data(1){ common(2) pn(4) rn(5) }（对齐鸿蒙 `ProtoSchema.userMuteQueryRequest`）
 */
fun TiebaProtoSchema.userMuteQueryRequest(pn: Int, rn: Int, common: ByteArray): ByteArray {
    val data = ProtoWriter()
    data.writeMessage(2, common)
    data.writeVarint(4, pn.coerceAtLeast(1).toLong())
    data.writeVarint(5, rn.coerceAtLeast(1).toLong())
    val request = ProtoWriter()
    request.writeMessage(1, data.toByteArray())
    return request.toByteArray()
}

/**
 * SetUserBlackReqIdl（对齐鸿蒙 `ProtoSchema.setUserBlackRequest`，`c/c/user/setUserBlack?cmd=309697`）：
 * data(1){ common(1) uid(2) perm(3){ follow(1) interact(2) chat(3) } }
 * perm 取值：1 = 开启屏蔽，2 = 不屏蔽。
 */
fun TiebaProtoSchema.setUserBlackRequest(
    uid: Long,
    follow: Int,
    interact: Int,
    chat: Int,
    common: ByteArray,
): ByteArray {
    val perm = ProtoWriter()
    perm.writeVarint(1, follow)
    perm.writeVarint(2, interact)
    perm.writeVarint(3, chat)
    val data = ProtoWriter()
    data.writeMessage(1, common)
    data.writeVarint(2, uid)
    data.writeMessage(3, perm.toByteArray())
    val request = ProtoWriter()
    request.writeMessage(1, data.toByteArray())
    return request.toByteArray()
}

// ---------------------------------------------------------------- 详情请求 schema

/**
 * PbPageReqIdl（对齐鸿蒙 `ProtoSchema.pbPageRequest`）：
 * data(1){ 各字段… common(25) }
 *
 * 注意 `st_type` 是 **string**、`scr_dip` 是 **double**，其余为 varint。
 */
fun TiebaProtoSchema.pbPageRequest(data: Map<String, Any>, common: ByteArray): ByteArray {
    val fieldMap = mapOf(
        "pb_rn" to 1, "mark" to 2, "back" to 3, "kz" to 4, "lz" to 5, "r" to 6, "pid" to 7,
        "with_floor" to 8, "floor_rn" to 9, "rn" to 13, "scr_w" to 14, "scr_h" to 15,
        "scr_dip" to 16, "q_type" to 17, "pn" to 18, "st_type" to 19, "thread_type" to 20,
        "is_comm_reverse" to 33, "is_jumpfloor" to 34, "jumpfloor_num" to 35,
        "forum_id" to 56, "from_smart_frs" to 54, "need_repost_recommend_forum" to 57,
        "ori_ugc_type" to 65, "from_push" to 71, "broadcast_id" to 73, "floor_sort_type" to 74,
        "source_type" to 75, "immersion_video_comment_source" to 76, "is_fold_comment_req" to 78,
        "request_times" to 80, "last_pid" to 81, "similar_from" to 82,
    )
    val writer = ProtoWriter()
    fieldMap.forEach { (key, field) ->
        val value = data[key] ?: return@forEach
        when (key) {
            "st_type" -> writer.writeString(field, value.toString())
            "scr_dip" -> writer.writeDouble(field, (value as? Number)?.toDouble() ?: value.toString().toDoubleOrNull() ?: 1.0)
            else -> writer.writeVarint(field, (value as? Number)?.toLong() ?: value.toString().toLongOrNull() ?: 0L)
        }
    }
    writer.writeMessage(25, common)
    val request = ProtoWriter()
    request.writeMessage(1, writer.toByteArray())
    return request.toByteArray()
}

/**
 * 楼中楼回复请求 AddPost（`POST tiebac.baidu.com/c/c/post/add?cmd=309731&format=protobuf`）。
 * 字段编号逐条对齐鸿蒙 `ProtoSchema.addPostRequest`：
 * - 回复楼层：`quote_id(46)` + `repostid(49)` = 楼层 pid、`post_from(55)='0'`，不写 sub_post_id；
 * - 回复楼中楼评论：上述基础上加 `sub_post_id(50)` = 评论 pid、`reply_uid(20)` = 对方 uid；
 * - 只带 sub_post_id 会被服务端忽略并落位成主楼新楼层（P3.2 实证）。
 */
fun TiebaProtoSchema.addPostRequest(
    threadId: String,
    postPid: String,
    subPostPid: String,
    replyUid: String,
    fid: String,
    kw: String,
    content: String,
    nameShow: String,
    common: ByteArray,
): ByteArray {
    val isSubPostReply = subPostPid.isNotEmpty()
    val isFloorReply = !isSubPostReply
    val d = ProtoWriter()
    d.writeMessage(1, common)
    d.writeString(6, "0") // anonymous
    if (isFloorReply) d.writeString(32, "0") // barrage_time
    d.writeString(7, "0") // can_no_forum
    d.writeString(19, content)
    d.writeString(10, "0") // entrance_type
    d.writeString(26, fid)
    d.writeString(48, "0") // floor_num
    d.writeString(30, kw)
    d.writeString(51, "0") // is_ad
    d.writeString(52, "0") // is_addition
    d.writeString(31, "0") // is_barrage
    d.writeString(8, "0") // is_feedback
    d.writeString(53, "0") // is_giftpost
    d.writeString(60, "0") // is_pictxt
    d.writeVarint(67, 0) // is_show_bless
    d.writeString(47, "0") // is_twzhibo_thread
    d.writeString(58, nameShow)
    d.writeString(18, "1") // new_vcode
    if (isFloorReply) d.writeString(55, "0") // post_from
    if (postPid.isNotEmpty()) {
        d.writeString(46, postPid) // quote_id
        d.writeString(49, postPid) // repostid
    }
    if (replyUid.isNotEmpty()) d.writeString(20, replyUid)
    if (isSubPostReply) d.writeString(50, subPostPid)
    d.writeVarint(64, 0) // show_custom_figure
    d.writeString(9, "0") // takephoto_num
    d.writeString(45, threadId)
    if (postPid.isEmpty()) {
        d.writeString(28, "") // v_fid
        d.writeString(29, "") // v_fname
    }
    d.writeString(16, "12") // vcode_tag
    val request = ProtoWriter()
    request.writeMessage(1, d.toByteArray())
    return request.toByteArray()
}
