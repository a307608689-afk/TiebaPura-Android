package com.tiebapura.app.data.model

/** 富文本碎片类型（对齐鸿蒙 `ContentFragmentType`） */
enum class FragmentType { TEXT, EMOJI, IMAGE, LINK }

/** 富文本碎片：文字 / 黄豆表情 / 图片 / 链接 / 表情包 */
data class ContentFragment(
    val type: FragmentType,
    val text: String = "",
    val imageUrl: String = "",
    val link: String = "",
    val memePckId: Int? = null,
    val memePicId: Int? = null,
    val memeWidth: Int? = null,
    val memeHeight: Int? = null,
    val memeOriginUrl: String? = null,
)

data class FragmentsResult(
    val fragments: List<ContentFragment>,
    val text: String,
    val images: List<String>,
    val imageOrigins: List<String>,
)

/** 帖子详情（主楼） */
data class PostDetail(
    val tid: Long,
    val postId: String,
    val forumId: String,
    val forumAvatar: String,
    val title: String,
    val forumName: String,
    val author: String,
    val authorAvatar: String,
    val authorId: String,
    val content: String,
    val contentText: String,
    val images: List<String>,
    val imageOrigins: List<String>,
    val fragments: List<ContentFragment>,
    val replyNum: Int,
    val likeCount: Int,
    val isLiked: Boolean,
    val isCollected: Boolean,
    val createTime: String,
    val level: Int,
    val page: Int,
    val totalPage: Int,
    val rawCreateTime: Long = 0,
)

/** 楼层（回复区只含 2 楼及以后；楼中楼详情父楼层也复用此模型） */
data class FloorItem(
    val floorId: String,
    val floor: Int,
    val author: String,
    val authorAvatar: String,
    val authorId: String,
    val contentText: String,
    val images: List<String>,
    val imageOrigins: List<String>,
    val fragments: List<ContentFragment>,
    val createTime: String,
    val isAuthor: Boolean,
    val comments: List<CommentItem>,
    val likeCount: Int,
    val isLiked: Boolean,
    val commentsTotal: Int,
    val commentsHasMore: Boolean,
    val level: Int,
    val ipLocation: String,
    val rawCreateTime: Long = 0,
)

/** 楼中楼评论（楼层内联预览 / 楼中楼详情共用） */
data class CommentItem(
    val commentId: String,
    val author: String,
    val authorAvatar: String,
    val authorId: String,
    val parentPostId: String,
    val replyToId: String,
    val content: String,
    val images: List<String>,
    val imageOrigins: List<String>,
    val fragments: List<ContentFragment>,
    val floor: Int,
    val createTime: String,
    val isAuthor: Boolean,
    val level: Int,
    val likeCount: Int,
    val isLiked: Boolean,
    val rawCreateTime: Long = 0,
)

data class SubPostDetail(
    val tid: Long,
    val floorId: String,
    val floor: Int,
    val parent: FloorItem,
    val comments: List<CommentItem>,
    val total: Int,
    val hasMore: Boolean,
)

data class ThreadDetailResult(
    val detail: PostDetail,
    val floors: List<FloorItem>,
)

/** 发送目标（详情/楼中楼/回复面板传递回复上下文） */
data class ReplyTarget(
    val mode: String, // post / comment
    val pid: String = "",
    val author: String = "",
    val authorId: String = "",
    val floorNum: String = "",
    val subPostPid: String = "",
)

/** 图片上传结果（cooluploadpic） */
data class PicUploadResult(
    val imageInfo: String,
    val imageBaseSrc: String,
    val remoteUrl: String = "",
    val thumbUrl: String = "",
)

/** 发布结果 */
data class PublishResult(
    val success: Boolean,
    val message: String,
    val tid: String? = null,
    val newPid: String? = null,
)

/** 表情面板条目 */
data class EmojiPanelEntry(val name: String, val url: String)

/** 表情包 / 表情单张 */
data class MemePic(
    val picId: String,
    val url: String,
    val thumbnail: String,
    val width: Int,
    val height: Int,
    val sharpText: String = "",
)

data class MemePackage(
    val pckId: String,
    val name: String,
    val cover: String,
    val count: Int,
    val pics: List<MemePic>,
)

data class MyMemeData(
    val pics: List<MemePic>,
    val packageIds: List<String>,
)

/** 本地收藏表情（`LocalMemeStore`） */
data class LocalMemeItem(
    val url: String,
    val thumb: String,
    val width: Int,
    val height: Int,
    val addedAt: Long,
)
