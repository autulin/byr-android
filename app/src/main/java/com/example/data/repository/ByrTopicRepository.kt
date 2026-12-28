package com.example.data.repository

import com.example.data.local.BrowseHistoryEntity
import com.example.data.local.CachedReplyEntity
import com.example.data.local.CachedTopicDetailEntity
import com.example.data.local.CachedTopicSummaryEntity
import com.example.data.local.FavoriteNodeDao
import com.example.data.local.FavoriteNodeEntity
import com.example.data.local.FavoriteTopicDao
import com.example.data.local.FavoriteTopicEntity
import com.example.data.local.HistoryDao
import com.example.data.local.TopicCacheDao
import com.example.data.model.ByrBoard
import com.example.data.model.ByrMailDetail
import com.example.data.model.ByrMailItem
import com.example.data.model.ByrReferItem
import com.example.data.model.ByrTab
import com.example.data.model.MemberProfile
import com.example.data.model.PagedResult
import com.example.data.model.TopicDetail
import com.example.data.model.TopicReply
import com.example.data.model.TopicSummary
import com.example.data.model.buildTopicKey
import com.example.data.network.ByrHtmlParser
import com.example.data.network.NetworkClient
import com.example.data.network.PersistentCookieJar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

data class CachedResult<T>(
    val data: T,
    val isFromCache: Boolean
)

class ByrTopicRepository(
    private val okHttpClient: OkHttpClient,
    private val cookieJar: PersistentCookieJar,
    private val topicCacheDao: TopicCacheDao,
    private val historyDao: HistoryDao,
    private val favoriteNodeDao: FavoriteNodeDao,
    private val favoriteTopicDao: FavoriteTopicDao,
    private val webViewUserAgentProvider: () -> String? = { null },
    private val onSessionExpired: (suspend (String) -> Unit)? = null
) {

    private data class ByrHttpResponse(
        val code: Int,
        val isSuccessful: Boolean,
        val finalUrl: String,
        val body: String
    )

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cachedBoards: List<ByrBoard> = emptyList()

    private val byrSections = listOf(
        0 to "本站站务",
        1 to "北邮校园",
        2 to "学术科技",
        3 to "信息社会",
        4 to "人文艺术",
        5 to "生活时尚",
        6 to "休闲娱乐",
        7 to "体育健身",
        8 to "游戏对战",
        9 to "乡亲乡爱"
    )

    private val fallbackCuratedBoards = listOf(
        ByrBoard(1, "Talking", "谈天说地", "北邮人日常讨论与热门话题广场", 0, "生活时尚"),
        ByrBoard(2, "Feeling", "情感的天空", "倾诉心声、情感交流与生活感悟", 0, "生活时尚"),
        ByrBoard(3, "Job", "毕业生找工作", "校招、实习、面经与求职交流", 0, "信息社会"),
        ByrBoard(4, "WorkLife", "职场人生", "跳槽、薪资、行业动态与职场经验", 0, "信息社会"),
        ByrBoard(5, "JobInfo", "招聘信息", "内推与社招/校招职位发布", 0, "信息社会"),
        ByrBoard(6, "AimGraduate", "考研专版", "北邮考研备考、复试与经验分享", 0, "北邮校园"),
        ByrBoard(7, "Market", "二手市场", "校园闲置物品转让与求购", 0, "生活时尚"),
        ByrBoard(8, "Picture", "贴图秀", "美图、摄影、趣图与日常分享", 0, "休闲娱乐"),
        ByrBoard(9, "Friends", "缘来如此", "交友征友与校园缘分", 0, "乡亲乡爱"),
        ByrBoard(10, "Home", "房市居家", "买房、租房与家居生活讨论", 0, "生活时尚"),
        ByrBoard(11, "House", "租房信息", "北京及校园周边租房合租信息", 0, "生活时尚"),
        ByrBoard(12, "BUPT", "北邮校园", "校园生活、通知与校内新鲜事", 0, "北邮校园"),
        ByrBoard(13, "StudyShare", "学习交流", "课程资料、选课指南与学习探讨", 0, "北邮校园"),
        ByrBoard(14, "GoAbroad", "飞跃重洋", "出国留学申请、GT 考试与海外生活", 0, "北邮校园"),
        ByrBoard(15, "Paper", "论文", "科研投稿、论文写作与学术讨论", 0, "学术科技"),
        ByrBoard(16, "Python", "Python", "Python 编程与生态开发交流", 0, "学术科技"),
        ByrBoard(17, "CPP", "C/C++程序设计", "C/C++ 语言、系统编程与性能优化", 0, "学术科技"),
        ByrBoard(18, "Java", "Java技术", "Java 后端、JVM 与架构讨论", 0, "学术科技"),
        ByrBoard(19, "Linux", "Linux系统", "Linux 运维、内核与开源软件", 0, "学术科技"),
        ByrBoard(20, "SoftDesign", "软件设计", "软件工程、架构设计与工程实践", 0, "学术科技"),
        ByrBoard(21, "AI", "人工智能", "深度学习、大模型与人工智能前沿", 0, "学术科技"),
        ByrBoard(22, "Algorithm", "算法与数据结构", "刷题、竞赛与算法研究", 0, "学术科技"),
        ByrBoard(23, "Security", "信息安全", "网络安全、CTF 与安全技术", 0, "学术科技"),
        ByrBoard(24, "ParttimeJob", "兼职实习信息", "日常实习与兼职机会发布", 0, "信息社会"),
        ByrBoard(25, "Financial", "金融职场", "金融行业求职与行业资讯", 0, "信息社会"),
        ByrBoard(26, "Stock", "股市", "A股、美股与投资理财讨论", 0, "信息社会"),
        ByrBoard(27, "Digital", "数码", "手机、电脑与数码硬件评测", 0, "生活时尚"),
        ByrBoard(28, "Auto", "汽车", "选车、用车与汽车资讯", 0, "生活时尚"),
        ByrBoard(29, "Food", "美食天地", "校园食堂与北京美食推荐", 0, "生活时尚"),
        ByrBoard(30, "Travel", "海天游踪", "旅行攻略、游记与结伴出行", 0, "生活时尚"),
        ByrBoard(31, "Beauty", "美容护肤", "护肤美妆与个人护理交流", 0, "生活时尚"),
        ByrBoard(32, "Health", "健康保健", "运动健康、就医咨询与日常养生", 0, "生活时尚"),
        ByrBoard(33, "Movie", "电影", "影评、院线新片与经典影片推荐", 0, "人文艺术"),
        ByrBoard(34, "Music", "音乐", "流行、古典、摇滚与现场演出", 0, "人文艺术"),
        ByrBoard(35, "Reading", "书屋", "读书笔记与好书推荐", 0, "人文艺术"),
        ByrBoard(36, "Photo", "摄影", "器材讨论与摄影作品交流", 0, "人文艺术"),
        ByrBoard(37, "Comic", "动漫", "新番、漫画与二次元文化", 0, "休闲娱乐"),
        ByrBoard(38, "Pet", "宠物", "萌宠日常与养宠经验", 0, "休闲娱乐"),
        ByrBoard(39, "Fitness", "健身", "力量训练、减脂塑形与打卡", 0, "体育健身"),
        ByrBoard(40, "Football", "足球", "中超、五大联赛与校园约球", 0, "体育健身"),
        ByrBoard(41, "Basketball", "篮球", "NBA、CBA 与校内篮球活动", 0, "体育健身"),
        ByrBoard(42, "Badminton", "羽毛球", "羽毛球约球、装备与技术交流", 0, "体育健身"),
        ByrBoard(43, "LOL", "英雄联盟", "赛事讨论与开黑组队", 0, "游戏对战"),
        ByrBoard(44, "PCGame", "单机游戏", "主机与 PC 单机游戏交流", 0, "游戏对战"),
        ByrBoard(45, "MobileGame", "手机游戏", "热门手游攻略与讨论", 0, "游戏对战"),
        ByrBoard(46, "Announce", "全站公告", "北邮人论坛官方公告", 0, "本站站务"),
        ByrBoard(47, "Advice", "意见与建议", "论坛功能反馈与建议", 0, "本站站务"),
        ByrBoard(48, "BBShelp", "论坛使用帮助", "新手指南与常见问题解答", 0, "本站站务")
    )

    private fun Request.Builder.applyByrHeaders(
        ajax: Boolean = true,
        referer: String = NetworkClient.BYR_BASE_URL,
        noCache: Boolean = false
    ): Request.Builder {
        if (ajax) {
            header("X-Requested-With", "XMLHttpRequest")
        }
        header("Referer", referer)
        if (noCache) {
            header("Cache-Control", "no-cache")
            header("Pragma", "no-cache")
        }
        webViewUserAgentProvider()?.takeIf { it.isNotBlank() }?.let { ua ->
            header("User-Agent", ua)
        }
        return this
    }

    private fun executeRequest(request: Request): ByrHttpResponse {
        return okHttpClient.newCall(request).execute().use { resp ->
            ByrHttpResponse(
                code = resp.code,
                isSuccessful = resp.isSuccessful,
                finalUrl = resp.request.url.toString(),
                body = NetworkClient.readDecodedBody(resp)
            )
        }
    }

    private fun ensureCookiesFromWebViewIfNeeded() {
        if (!cookieJar.hasAuthCookie()) {
            cookieJar.importFromWebView(NetworkClient.BYR_BASE_URL, force = true)
        }
    }

    private fun isAjaxFailureJson(body: String): Boolean {
        val trimmed = body.trim()
        if (!trimmed.startsWith("{")) return false
        val status = ByrHtmlParser.parseAjaxStatus(trimmed)
        return !status.success && trimmed.contains("\"ajax_st\"")
    }

    private fun executeByrGet(
        url: String,
        ajax: Boolean = true,
        referer: String = NetworkClient.BYR_BASE_URL,
        noCache: Boolean = false
    ): ByrHttpResponse {
        var resp = executeRequest(
            Request.Builder().url(url).applyByrHeaders(ajax = ajax, referer = referer, noCache = noCache).get().build()
        )
        if (ByrHtmlParser.isLoginRequired(resp.body) &&
            cookieJar.importFromWebView(NetworkClient.BYR_BASE_URL, force = true)
        ) {
            resp = executeRequest(
                Request.Builder().url(url).applyByrHeaders(ajax = ajax, referer = referer, noCache = noCache).get().build()
            )
        }
        return resp
    }

    private fun buildBoardPageUrl(boardName: String, safePage: Int, pageUrl: String?): String {
        if (safePage <= 1) {
            return "${NetworkClient.BYR_BASE_URL}board/$boardName"
        }
        val explicit = pageUrl?.trim()?.takeIf {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        }
        return explicit ?: "${NetworkClient.BYR_BASE_URL}board/$boardName?p=$safePage"
    }

    private fun isRedirectedToEarlierPage(finalUrl: String, requestedPage: Int): Boolean {
        if (requestedPage <= 1) return false
        val pageInUrl = Regex("""[?&]p=(\d+)""").find(finalUrl)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return pageInUrl != null && pageInUrl < requestedPage
    }

    private suspend fun notifySessionExpiredAndThrow(reason: String, message: String): Nothing {
        onSessionExpired?.invoke(reason)
        throw IllegalStateException(message)
    }

    suspend fun getCachedTabTopics(tabKey: String): List<TopicSummary> = withContext(Dispatchers.IO) {
        topicCacheDao.getTabTopics(tabKey).map { it.toDomain() }
    }

    suspend fun fetchTabTopics(tab: ByrTab): Result<CachedResult<List<TopicSummary>>> =
        fetchTabTopicsPage(tab, page = 1).map { cached ->
            CachedResult(cached.data.items, isFromCache = cached.isFromCache)
        }

    suspend fun fetchTabTopicsPage(
        tab: ByrTab,
        page: Int = 1,
        pageUrl: String? = null
    ): Result<CachedResult<PagedResult<TopicSummary>>> = withContext(Dispatchers.IO) {
        val safePage = page.coerceAtLeast(1)
        if (safePage > 1 && !tab.isBoardTab) {
            return@withContext Result.success(
                CachedResult(
                    PagedResult(items = emptyList(), page = 1, hasNextPage = false, totalPages = 1),
                    isFromCache = false
                )
            )
        }
        try {
            val pageResult: PagedResult<TopicSummary> = when {
                tab == ByrTab.TOPTEN -> PagedResult(fetchTopTenTopics(), page = 1, hasNextPage = false, totalPages = 1)
                tab == ByrTab.RECOMMEND -> PagedResult(fetchRecommendTopics(), page = 1, hasNextPage = false, totalPages = 1)
                tab == ByrTab.FAV -> PagedResult(fetchFavoriteBoardsTopics(), page = 1, hasNextPage = false, totalPages = 1)
                tab.isBoardTab -> {
                    val requestUrl = buildBoardPageUrl(tab.key, safePage, pageUrl)
                    val resp = executeByrGet(
                        url = requestUrl,
                        referer = "${NetworkClient.BYR_BASE_URL}board/${tab.key}",
                        noCache = true
                    )
                    if (ByrHtmlParser.isLoginRequired(resp.body)) {
                        throw IllegalStateException("访问「${tab.label}」需要先登录北邮人论坛账号")
                    }
                    if (isRedirectedToEarlierPage(resp.finalUrl, safePage)) {
                        PagedResult(
                            items = emptyList(),
                            page = safePage - 1,
                            hasNextPage = false,
                            totalPages = safePage - 1,
                            nextPageUrl = null
                        )
                    } else {
                        val parsed = ByrHtmlParser.parseBoardPage(
                            html = resp.body,
                            boardName = tab.key,
                            boardTitle = tab.label,
                            requestedPage = safePage
                        )
                        if (safePage == 1) {
                            parsed.copy(
                                items = ByrHtmlParser.mergeBoardTopics(
                                    existing = emptyList(),
                                    incoming = parsed.items,
                                    isSubsequentPage = false
                                )
                            )
                        } else {
                            parsed
                        }
                    }
                }
                else -> PagedResult(emptyList(), page = safePage, hasNextPage = false, totalPages = safePage)
            }

            if (pageResult.items.isNotEmpty()) {
                if (safePage == 1) {
                    val now = System.currentTimeMillis()
                    topicCacheDao.replaceTabTopics(
                        tab.key,
                        pageResult.items.mapIndexed { idx, t -> t.toCacheEntity(tab.key, idx, now) }
                    )
                }
                return@withContext Result.success(CachedResult(pageResult, isFromCache = false))
            }

            if (safePage > 1) {
                return@withContext Result.success(
                    CachedResult(
                        PagedResult(
                            items = emptyList(),
                            page = safePage,
                            hasNextPage = false,
                            totalPages = safePage
                        ),
                        isFromCache = false
                    )
                )
            }

            val cached = topicCacheDao.getTabTopics(tab.key).map { it.toDomain() }
            if (cached.isNotEmpty()) {
                Result.success(
                    CachedResult(
                        PagedResult(items = cached, page = 1, hasNextPage = false, totalPages = 1),
                        isFromCache = true
                    )
                )
            } else {
                val emptyHint = if (tab == ByrTab.FAV) {
                    "暂无收藏版块动态，请先在「版块」页收藏常逛的版块或登录同步"
                } else {
                    "暂未获取到「${tab.label}」帖子，北邮人论坛部分内容可能需要登录后浏览"
                }
                Result.failure(IllegalStateException(emptyHint))
            }
        } catch (e: Exception) {
            if (safePage > 1) {
                return@withContext Result.failure(e)
            }
            val cached = topicCacheDao.getTabTopics(tab.key).map { it.toDomain() }
            if (cached.isNotEmpty()) {
                Result.success(
                    CachedResult(
                        PagedResult(items = cached, page = 1, hasNextPage = false, totalPages = 1),
                        isFromCache = true
                    )
                )
            } else {
                Result.failure(e)
            }
        }
    }

    private suspend fun fetchTopTenTopics(): List<TopicSummary> =
        fetchWidgetMergedWithRss(
            widgetId = "topten",
            widgetPath = "widget/topten",
            rssPath = "rss/topten",
            loginPrompt = "请先登录北邮人论坛账号后浏览十大热帖"
        )

    private suspend fun fetchRecommendTopics(): List<TopicSummary> {
        val merged = fetchWidgetMergedWithRss(
            widgetId = "recommend",
            widgetPath = "widget/recommend",
            rssPath = "rss/recommend",
            loginPrompt = null
        )
        return merged.ifEmpty { fetchTopTenTopics() }
    }

    private suspend fun fetchWidgetMergedWithRss(
        widgetId: String,
        widgetPath: String,
        rssPath: String,
        loginPrompt: String?
    ): List<TopicSummary> = coroutineScope {
        val widgetDeferred = async(Dispatchers.IO) {
            val defaultResp = runCatching { executeByrGet("${NetworkClient.BYR_BASE_URL}default") }.getOrNull()
            val loginRequired = defaultResp != null && ByrHtmlParser.isLoginRequired(defaultResp.body)
            if (defaultResp != null && defaultResp.isSuccessful && !loginRequired) {
                val parsed = ByrHtmlParser.parseWidgetTopics(defaultResp.body, widgetId = widgetId)
                if (parsed.isNotEmpty()) return@async parsed to false
            }
            val widgetResp = runCatching { executeByrGet("${NetworkClient.BYR_BASE_URL}$widgetPath") }.getOrNull()
            if (widgetResp != null && widgetResp.isSuccessful && !ByrHtmlParser.isLoginRequired(widgetResp.body)) {
                val parsed = ByrHtmlParser.parseWidgetTopics(widgetResp.body)
                if (parsed.isNotEmpty()) return@async parsed to false
            }
            emptyList<TopicSummary>() to loginRequired
        }

        val rssDeferred = async(Dispatchers.IO) {
            val rssResp = runCatching { executeByrGet("${NetworkClient.BYR_BASE_URL}$rssPath", ajax = false) }.getOrNull()
            if (rssResp != null && rssResp.isSuccessful) {
                ByrHtmlParser.parseRssTopics(rssResp.body)
            } else {
                emptyList()
            }
        }

        val (widgetTopics, loginRequired) = widgetDeferred.await()
        val rssTopics = rssDeferred.await()
        val merged = mergeWidgetWithRss(widgetTopics, rssTopics)
        if (merged.isEmpty() && loginRequired && !loginPrompt.isNullOrBlank()) {
            throw IllegalStateException(loginPrompt)
        }
        merged
    }

    internal fun mergeWidgetWithRss(
        widgetTopics: List<TopicSummary>,
        rssTopics: List<TopicSummary>
    ): List<TopicSummary> {
        if (widgetTopics.isEmpty()) return rssTopics
        if (rssTopics.isEmpty()) return widgetTopics
        val rssByKey = rssTopics.associateBy { it.topicKey }
        return widgetTopics.map { topic ->
            val rss = rssByKey[topic.topicKey] ?: return@map topic
            topic.copy(
                author = topic.author.ifBlank { rss.author },
                lastTouchedText = topic.lastTouchedText.ifBlank { rss.lastTouchedText },
                nodeTitle = topic.nodeTitle.ifBlank { rss.nodeTitle }
            )
        }
    }

    private suspend fun fetchFavoriteBoardsTopics(): List<TopicSummary> = coroutineScope {
        val localFavs = favoriteNodeDao.getFavoriteNodes().map { it.nodeName to it.nodeTitle }
        ensureCookiesFromWebViewIfNeeded()
        val remoteFavs = if (cookieJar.hasAuthCookie()) {
            fetchRemoteFavoriteBoards()
                .getOrDefault(emptyList())
                .map { it.name to it.title }
        } else {
            emptyList()
        }

        val combinedBoards = (localFavs + remoteFavs)
            .distinctBy { it.first.lowercase() }
            .take(5)

        if (combinedBoards.isEmpty()) return@coroutineScope emptyList()

        combinedBoards.map { (boardName, boardTitle) ->
            async(Dispatchers.IO) {
                runCatching {
                    val resp = executeByrGet("${NetworkClient.BYR_BASE_URL}board/$boardName?p=1")
                    if (resp.isSuccessful && !ByrHtmlParser.isLoginRequired(resp.body)) {
                        ByrHtmlParser.parseBoardTopics(resp.body, boardName, boardTitle)
                            .filterNot { it.isPinned }
                            .take(6)
                    } else {
                        emptyList()
                    }
                }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten().distinctBy { it.topicKey }
    }

    suspend fun fetchBoardTopics(
        boardName: String,
        boardTitle: String,
        page: Int = 1
    ): Result<CachedResult<List<TopicSummary>>> =
        fetchBoardTopicsPage(boardName, boardTitle, page).map { cached ->
            CachedResult(cached.data.items, isFromCache = cached.isFromCache)
        }

    suspend fun fetchBoardTopicsPage(
        boardName: String,
        boardTitle: String,
        page: Int = 1,
        pageUrl: String? = null
    ): Result<CachedResult<PagedResult<TopicSummary>>> = withContext(Dispatchers.IO) {
        val safePage = page.coerceAtLeast(1)
        val cacheKey = "board:$boardName"
        try {
            val url = buildBoardPageUrl(boardName, safePage, pageUrl)
            val resp = executeByrGet(
                url = url,
                referer = "${NetworkClient.BYR_BASE_URL}board/$boardName",
                noCache = true
            )
            if (ByrHtmlParser.isLoginRequired(resp.body)) {
                throw IllegalStateException("浏览版块「${boardTitle.ifBlank { boardName }}」需要登录北邮人论坛账号")
            }
            val pageResult = when {
                !resp.isSuccessful -> {
                    PagedResult(emptyList(), page = safePage, hasNextPage = false, totalPages = safePage, nextPageUrl = null)
                }
                isRedirectedToEarlierPage(resp.finalUrl, safePage) -> {
                    PagedResult(emptyList(), page = safePage - 1, hasNextPage = false, totalPages = safePage - 1, nextPageUrl = null)
                }
                else -> {
                    val parsed = ByrHtmlParser.parseBoardPage(
                        html = resp.body,
                        boardName = boardName,
                        boardTitle = boardTitle,
                        requestedPage = safePage
                    )
                    if (safePage == 1) {
                        parsed.copy(
                            items = ByrHtmlParser.mergeBoardTopics(
                                existing = emptyList(),
                                incoming = parsed.items,
                                isSubsequentPage = false
                            )
                        )
                    } else {
                        parsed
                    }
                }
            }

            if (pageResult.items.isNotEmpty()) {
                if (safePage == 1) {
                    val now = System.currentTimeMillis()
                    topicCacheDao.replaceTabTopics(
                        cacheKey,
                        pageResult.items.mapIndexed { idx, t -> t.toCacheEntity(cacheKey, idx, now) }
                    )
                }
                Result.success(CachedResult(pageResult, isFromCache = false))
            } else {
                val cached = topicCacheDao.getTabTopics(cacheKey).map { it.toDomain() }
                if (cached.isNotEmpty() && safePage == 1) {
                    Result.success(
                        CachedResult(
                            PagedResult(items = cached, page = 1, hasNextPage = false, totalPages = 1),
                            isFromCache = true
                        )
                    )
                } else {
                    Result.success(
                        CachedResult(
                            PagedResult(items = emptyList(), page = safePage, hasNextPage = false, totalPages = safePage),
                            isFromCache = false
                        )
                    )
                }
            }
        } catch (e: Exception) {
            val cached = topicCacheDao.getTabTopics(cacheKey).map { it.toDomain() }
            if (cached.isNotEmpty() && safePage == 1) {
                Result.success(
                    CachedResult(
                        PagedResult(items = cached, page = 1, hasNextPage = false, totalPages = 1),
                        isFromCache = true
                    )
                )
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun fetchTopicDetail(
        boardName: String,
        topicId: Int,
        page: Int = 1,
        fallbackBoardTitle: String = ""
    ): Result<TopicDetail> = withContext(Dispatchers.IO) {
        val topicKey = buildTopicKey(boardName, topicId)
        try {
            val url = if (page <= 1) {
                "${NetworkClient.BYR_BASE_URL}article/$boardName/$topicId"
            } else {
                "${NetworkClient.BYR_BASE_URL}article/$boardName/$topicId?p=$page"
            }
            val resp = executeByrGet(url, referer = "${NetworkClient.BYR_BASE_URL}board/$boardName")
            if (ByrHtmlParser.isLoginRequired(resp.body)) {
                val cached = loadCachedTopicDetail(topicKey)
                if (cached != null) return@withContext Result.success(cached)
                return@withContext Result.failure(IllegalStateException("查看该主题需要先登录北邮人论坛账号"))
            }

            val parsed = if (resp.isSuccessful) {
                ByrHtmlParser.parseTopicDetail(
                    boardName = boardName,
                    topicId = topicId,
                    html = resp.body,
                    requestedPage = page,
                    fallbackBoardTitle = fallbackBoardTitle
                )
            } else {
                null
            }

            if (parsed != null) {
                cacheTopicAndHistory(parsed)
                val isFav = favoriteTopicDao.isFavorite(topicKey)
                return@withContext Result.success(parsed.copy(isFavorited = isFav))
            }

            // Fallback: if topicId was a reply's articleId (e.g. from /refer/* /article/{board}/single/{id}/0),
            // resolve the parent thread via the single-article page and load the full thread.
            if (page <= 1) {
                val singleResp = runCatching {
                    executeByrGet(
                        url = "${NetworkClient.BYR_BASE_URL}article/$boardName/single/$topicId/0",
                        referer = "${NetworkClient.BYR_BASE_URL}board/$boardName"
                    )
                }.getOrNull()
                if (singleResp != null && singleResp.isSuccessful && !ByrHtmlParser.isLoginRequired(singleResp.body)) {
                    val canonical = ByrHtmlParser.extractCanonicalArticleTarget(
                        body = singleResp.body,
                        finalUrl = singleResp.finalUrl,
                        fallbackBoard = boardName
                    )
                    if (canonical != null && canonical.second != topicId) {
                        val threadResp = runCatching {
                            executeByrGet(
                                url = "${NetworkClient.BYR_BASE_URL}article/${canonical.first}/${canonical.second}",
                                referer = "${NetworkClient.BYR_BASE_URL}board/${canonical.first}"
                            )
                        }.getOrNull()
                        val threadParsed = threadResp?.takeIf { it.isSuccessful && !ByrHtmlParser.isLoginRequired(it.body) }?.let { tr ->
                            ByrHtmlParser.parseTopicDetail(
                                boardName = canonical.first,
                                topicId = canonical.second,
                                html = tr.body,
                                requestedPage = 1,
                                fallbackBoardTitle = fallbackBoardTitle
                            )
                        }
                        if (threadParsed != null) {
                            cacheTopicAndHistory(threadParsed)
                            val isFav = favoriteTopicDao.isFavorite(threadParsed.topicKey)
                            return@withContext Result.success(threadParsed.copy(isFavorited = isFav))
                        }
                    }
                    val singleParsed = ByrHtmlParser.parseTopicDetail(
                        boardName = boardName,
                        topicId = topicId,
                        html = singleResp.body,
                        requestedPage = 1,
                        fallbackBoardTitle = fallbackBoardTitle
                    )
                    if (singleParsed != null) {
                        cacheTopicAndHistory(singleParsed)
                        val isFav = favoriteTopicDao.isFavorite(topicKey)
                        return@withContext Result.success(singleParsed.copy(isFavorited = isFav))
                    }
                }
            }

            val cached = loadCachedTopicDetail(topicKey)
            if (cached != null) {
                Result.success(cached)
            } else {
                val problem = ByrHtmlParser.extractErrorMessage(resp.body)
                Result.failure(IllegalStateException(problem ?: "无法加载该主题，可能已删除或需要登录查看"))
            }
        } catch (e: Exception) {
            val cached = loadCachedTopicDetail(topicKey)
            if (cached != null) {
                Result.success(cached)
            } else {
                Result.failure(e)
            }
        }
    }

    private suspend fun cacheTopicAndHistory(detail: TopicDetail) {
        val now = System.currentTimeMillis()
        val key = detail.topicKey
        val detailEntity = CachedTopicDetailEntity(
            topicKey = key,
            topicId = detail.id,
            title = detail.title,
            author = detail.author,
            avatarUrl = detail.avatarUrl,
            nodeName = detail.nodeName,
            nodeTitle = detail.nodeTitle,
            createdText = detail.createdText,
            clicksText = detail.clicksText,
            contentHtml = detail.contentHtml,
            contentPlain = detail.contentPlain,
            contentImagesJson = json.encodeToString(detail.contentImages),
            totalPages = detail.totalPages,
            likesCount = detail.likesCount,
            cachedAt = now
        )
        val replyEntities = detail.replies.map { r ->
            CachedReplyEntity(
                replyId = r.id,
                topicKey = key,
                topicId = detail.id,
                floor = r.floor,
                author = r.author,
                avatarUrl = r.avatarUrl,
                contentHtml = r.contentHtml,
                contentPlain = r.contentPlain,
                imagesJson = json.encodeToString(r.images),
                timeText = r.timeText,
                likesCount = r.likesCount,
                isLiked = r.isLiked,
                isOp = r.isOp,
                mentionedUsersJson = json.encodeToString(r.mentionedUsers)
            )
        }
        topicCacheDao.saveTopicWithReplies(detailEntity, replyEntities)
        historyDao.upsertHistory(
            BrowseHistoryEntity(
                topicKey = key,
                topicId = detail.id,
                title = detail.title,
                author = detail.author,
                avatarUrl = detail.avatarUrl,
                nodeName = detail.nodeName,
                nodeTitle = detail.nodeTitle,
                replyCount = detail.replies.size,
                visitedAt = now
            )
        )
    }

    private suspend fun loadCachedTopicDetail(topicKey: String): TopicDetail? {
        val entity = topicCacheDao.getTopicDetail(topicKey) ?: return null
        val replies = topicCacheDao.getRepliesForTopic(topicKey).map { r ->
            TopicReply(
                id = r.replyId,
                floor = r.floor,
                author = r.author,
                avatarUrl = r.avatarUrl,
                contentHtml = r.contentHtml,
                contentPlain = r.contentPlain,
                images = runCatching { json.decodeFromString<List<String>>(r.imagesJson) }
                    .getOrDefault(emptyList())
                    .filter { ByrHtmlParser.isValidPostImageUrl(it) },
                timeText = r.timeText,
                likesCount = r.likesCount,
                isLiked = r.isLiked,
                isOp = r.isOp,
                mentionedUsers = runCatching { json.decodeFromString<List<String>>(r.mentionedUsersJson) }.getOrDefault(emptyList())
            )
        }
        return TopicDetail(
            id = entity.topicId,
            title = entity.title,
            author = entity.author,
            avatarUrl = entity.avatarUrl,
            nodeName = entity.nodeName,
            nodeTitle = entity.nodeTitle,
            createdText = entity.createdText,
            clicksText = entity.clicksText,
            contentHtml = entity.contentHtml,
            contentPlain = entity.contentPlain,
            contentImages = runCatching { json.decodeFromString<List<String>>(entity.contentImagesJson) }
                .getOrDefault(emptyList())
                .filter { ByrHtmlParser.isValidPostImageUrl(it) },
            replies = replies,
            currentPage = 1,
            totalPages = entity.totalPages,
            likesCount = entity.likesCount,
            isFavorited = favoriteTopicDao.isFavorite(topicKey),
            isFromCache = true
        )
    }

    suspend fun postReply(
        boardName: String,
        topicId: Int,
        topicTitle: String,
        content: String,
        replyTargetArticleId: Long = topicId.toLong()
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            ensureCookiesFromWebViewIfNeeded()
            val subject = if (topicTitle.startsWith("Re:", ignoreCase = true)) {
                topicTitle
            } else {
                "Re: $topicTitle"
            }
            val form = FormBody.Builder()
                .add("subject", subject)
                .add("content", content.trim())
                .add("id", replyTargetArticleId.toString())
                .build()
            val req = Request.Builder()
                .url("${NetworkClient.BYR_BASE_URL}article/$boardName/ajax_post.json")
                .applyByrHeaders(
                    ajax = true,
                    referer = "${NetworkClient.BYR_BASE_URL}article/$boardName/$topicId"
                )
                .header("Origin", "https://bbs.byr.cn")
                .post(form)
                .build()
            val resp = executeRequest(req)
            if (ByrHtmlParser.isLoginRequired(resp.body)) {
                notifySessionExpiredAndThrow(
                    reason = "发表回复时检测到登录状态已失效",
                    message = "北邮人论坛登录已失效，请重新登录"
                )
            }
            val status = ByrHtmlParser.parseAjaxStatus(resp.body)
            if (!resp.isSuccessful || !status.success) {
                throw IllegalStateException(status.message.ifBlank { "回复发送失败 (${resp.code})" })
            }
        }
    }

    suspend fun likeArticle(
        boardName: String,
        topicId: Int,
        articleId: Long
    ): Result<Int?> = withContext(Dispatchers.IO) {
        runCatching {
            ensureCookiesFromWebViewIfNeeded()
            val referer = "${NetworkClient.BYR_BASE_URL}article/$boardName/$topicId"
            val endpoints = listOf(
                "${NetworkClient.BYR_BASE_URL}article/$boardName/ajax_voteup/$articleId.json",
                "${NetworkClient.BYR_BASE_URL}article/$boardName/ajax_like/$articleId.json"
            )
            var lastError = "点赞失败，请确认登录状态"
            for (endpoint in endpoints) {
                val req = Request.Builder()
                    .url(endpoint)
                    .applyByrHeaders(ajax = true, referer = referer)
                    .header("Origin", "https://bbs.byr.cn")
                    .post(FormBody.Builder().build())
                    .build()
                val resp = executeRequest(req)
                if (ByrHtmlParser.isLoginRequired(resp.body)) {
                    notifySessionExpiredAndThrow(
                        reason = "点赞时检测到登录状态已失效",
                        message = "请先登录北邮人论坛账号后再点赞"
                    )
                }
                if (resp.code == 404) continue
                val status = ByrHtmlParser.parseAjaxStatus(resp.body)
                if (resp.isSuccessful && status.success) {
                    return@runCatching status.likesCount
                }
                if (status.message.isNotBlank()) {
                    lastError = status.message
                }
            }
            throw IllegalStateException(lastError)
        }
    }

    suspend fun createTopic(
        title: String,
        content: String,
        boardName: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            ensureCookiesFromWebViewIfNeeded()
            val form = FormBody.Builder()
                .add("subject", title.trim())
                .add("content", content.trim())
                .add("id", "0")
                .build()
            val req = Request.Builder()
                .url("${NetworkClient.BYR_BASE_URL}article/$boardName/ajax_post.json")
                .applyByrHeaders(
                    ajax = true,
                    referer = "${NetworkClient.BYR_BASE_URL}board/$boardName"
                )
                .header("Origin", "https://bbs.byr.cn")
                .post(form)
                .build()
            val resp = executeRequest(req)
            if (ByrHtmlParser.isLoginRequired(resp.body)) {
                notifySessionExpiredAndThrow(
                    reason = "发帖时检测到登录状态已失效",
                    message = "北邮人论坛登录已失效，请重新登录"
                )
            }
            val status = ByrHtmlParser.parseAjaxStatus(resp.body)
            if (!resp.isSuccessful || !status.success) {
                throw IllegalStateException(status.message.ifBlank { "发布失败，请检查版块发帖权限或内容规范" })
            }

            val idFromUrl = Regex("""/article/[A-Za-z0-9_.\-]+/(\d+)""")
                .find(status.url)
                ?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (idFromUrl != null) return@runCatching idFromUrl

            val boardResp = runCatching { executeByrGet("${NetworkClient.BYR_BASE_URL}board/$boardName?p=1") }.getOrNull()
            val latestMatch = boardResp?.takeIf { it.isSuccessful }?.let { r ->
                ByrHtmlParser.parseBoardTopics(r.body, boardName)
                    .firstOrNull { it.title.trim() == title.trim() }
                    ?.id
            }
            latestMatch ?: 0
        }
    }

    suspend fun fetchAllBoards(forceRefresh: Boolean = false): List<ByrBoard> = withContext(Dispatchers.IO) {
        if (!forceRefresh && cachedBoards.isNotEmpty()) return@withContext cachedBoards

        val fetched = runCatching {
            coroutineScope {
                byrSections.map { (sectionId, sectionName) ->
                    async(Dispatchers.IO) {
                        runCatching {
                            val resp = executeByrGet("${NetworkClient.BYR_BASE_URL}section/$sectionId")
                            if (resp.isSuccessful && !ByrHtmlParser.isLoginRequired(resp.body)) {
                                ByrHtmlParser.parseSectionBoards(resp.body, sectionName)
                            } else {
                                emptyList()
                            }
                        }.getOrDefault(emptyList())
                    }
                }.awaitAll().flatten()
            }
        }.getOrDefault(emptyList())

        val merged = LinkedHashMap<String, ByrBoard>()
        fetched.forEach { board ->
            merged[board.name.lowercase()] = board
        }
        fallbackCuratedBoards.forEach { board ->
            val key = board.name.lowercase()
            if (key !in merged) {
                merged[key] = board
            }
        }

        val result = merged.values.toList()
        cachedBoards = result
        result
    }

    suspend fun fetchMemberProfile(username: String): Result<MemberProfile> = withContext(Dispatchers.IO) {
        val cleanUsername = username.trim()
        if (cleanUsername.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("无效的用户名"))
        }
        try {
            val encodedUser = URLEncoder.encode(cleanUsername, "UTF-8")
            val userResp = executeByrGet("${NetworkClient.BYR_BASE_URL}user/query/$encodedUser.json")
            if (ByrHtmlParser.isLoginRequired(userResp.body)) {
                return@withContext Result.failure(IllegalStateException("查看用户资料需要先登录北邮人论坛账号"))
            }
            val parsed = ByrHtmlParser.parseMemberProfileJson(cleanUsername, userResp.body)
                ?: return@withContext Result.failure(IllegalStateException("未找到用户 @$cleanUsername 的资料"))

            Result.success(parsed)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("无法加载 @$cleanUsername 的个人主页：${e.message ?: "请检查网络"}"))
        }
    }

    fun observeBrowseHistory(): Flow<List<BrowseHistoryEntity>> = historyDao.observeBrowseHistory()

    suspend fun removeBrowseHistory(topicKey: String) = historyDao.deleteHistoryItem(topicKey)

    suspend fun clearBrowseHistory() = historyDao.clearBrowseHistory()

    fun observeFavoriteBoards(): Flow<List<FavoriteNodeEntity>> = favoriteNodeDao.observeFavoriteNodes()

    suspend fun toggleFavoriteBoard(boardName: String, boardTitle: String): Boolean = withContext(Dispatchers.IO) {
        val nowFavorited = if (favoriteNodeDao.isFavorite(boardName)) {
            favoriteNodeDao.removeFavorite(boardName)
            false
        } else {
            favoriteNodeDao.addFavorite(FavoriteNodeEntity(boardName, boardTitle, System.currentTimeMillis()))
            true
        }
        ensureCookiesFromWebViewIfNeeded()
        if (cookieJar.hasAuthCookie()) {
            syncRemoteFavoriteBoard(boardName = boardName, add = nowFavorited)
        }
        nowFavorited
    }

    suspend fun removeFavoriteBoard(
        boardName: String,
        removeFromServer: Boolean = false
    ) = withContext(Dispatchers.IO) {
        favoriteNodeDao.removeFavorite(boardName)
        if (removeFromServer && boardName.isNotBlank()) {
            ensureCookiesFromWebViewIfNeeded()
            if (cookieJar.hasAuthCookie()) {
                syncRemoteFavoriteBoard(boardName = boardName, add = false)
            }
        }
    }

    private fun syncRemoteFavoriteBoard(
        boardName: String,
        add: Boolean
    ) {
        runCatching {
            val action = if (add) "ab" else "db"
            val form = FormBody.Builder()
                .add("ac", action)
                .add("v", boardName)
                .build()
            val req = Request.Builder()
                .url("${NetworkClient.BYR_BASE_URL}fav/op/0.json")
                .applyByrHeaders(
                    ajax = true,
                    referer = "${NetworkClient.BYR_BASE_URL}fav/0"
                )
                .header("Origin", "https://bbs.byr.cn")
                .post(form)
                .build()
            executeRequest(req)
        }
    }

    fun observeFavoriteTopics(): Flow<List<FavoriteTopicEntity>> = favoriteTopicDao.observeFavoriteTopics()

    suspend fun toggleFavoriteTopic(detail: TopicDetail): Boolean = withContext(Dispatchers.IO) {
        val key = detail.topicKey
        val nowFavorited = if (favoriteTopicDao.isFavorite(key)) {
            favoriteTopicDao.removeFavoriteTopic(key)
            false
        } else {
            favoriteTopicDao.upsertFavoriteTopic(
                FavoriteTopicEntity(
                    topicKey = key,
                    topicId = detail.id,
                    title = detail.title,
                    author = detail.author,
                    avatarUrl = detail.avatarUrl,
                    nodeName = detail.nodeName,
                    nodeTitle = detail.nodeTitle,
                    replyCount = detail.replies.size,
                    savedAt = System.currentTimeMillis()
                )
            )
            true
        }
        ensureCookiesFromWebViewIfNeeded()
        if (cookieJar.hasAuthCookie()) {
            syncRemoteTopicCollection(
                boardName = detail.nodeName,
                topicId = detail.id,
                add = nowFavorited
            )
        }
        nowFavorited
    }

    suspend fun removeFavoriteTopic(
        topicKey: String,
        boardName: String = "",
        topicId: Int = 0,
        removeFromServer: Boolean = false
    ) = withContext(Dispatchers.IO) {
        favoriteTopicDao.removeFavoriteTopic(topicKey)
        if (removeFromServer && boardName.isNotBlank() && topicId > 0) {
            ensureCookiesFromWebViewIfNeeded()
            if (cookieJar.hasAuthCookie()) {
                syncRemoteTopicCollection(boardName = boardName, topicId = topicId, add = false)
            }
        }
    }

    private fun syncRemoteTopicCollection(
        boardName: String,
        topicId: Int,
        add: Boolean
    ) {
        runCatching {
            val action = if (add) "add" else "delete"
            val form = FormBody.Builder()
                .add("bname", boardName)
                .add("board", boardName)
                .add("gid", topicId.toString())
                .add("id", topicId.toString())
                .build()
            val req = Request.Builder()
                .url("${NetworkClient.BYR_BASE_URL}collection/$action.json")
                .applyByrHeaders(
                    ajax = true,
                    referer = "${NetworkClient.BYR_BASE_URL}article/$boardName/$topicId"
                )
                .header("Origin", "https://bbs.byr.cn")
                .post(form)
                .build()
            executeRequest(req)
        }
    }

    suspend fun fetchRemoteFavoriteBoards(): Result<List<ByrBoard>> = withContext(Dispatchers.IO) {
        runCatching {
            ensureCookiesFromWebViewIfNeeded()
            var sawLoginRequired = false
            var sawValidResponse = false
            var lastServerError: String? = null

            // 1. Primary nForum treeview JSON endpoint (+ recursive subfolders)
            val jsonResp = runCatching {
                executeByrGet(
                    url = "${NetworkClient.BYR_BASE_URL}fav/list-0.json",
                    ajax = true,
                    referer = "${NetworkClient.BYR_BASE_URL}fav/0"
                )
            }.getOrNull()

            if (jsonResp != null) {
                when {
                    ByrHtmlParser.isLoginRequired(jsonResp.body) -> sawLoginRequired = true
                    isAjaxFailureJson(jsonResp.body) -> {
                        lastServerError = ByrHtmlParser.extractErrorMessage(jsonResp.body)
                    }
                    jsonResp.isSuccessful -> {
                        val combined = mutableListOf<ByrBoard>()
                        combined.addAll(ByrHtmlParser.parseFavoriteBoardsJson(jsonResp.body))
                        val subFolderIds = ByrHtmlParser.extractFavoriteFolderIds(jsonResp.body).take(5)
                        if (subFolderIds.isNotEmpty()) {
                            val subBoards = coroutineScope {
                                subFolderIds.map { folderId ->
                                    async(Dispatchers.IO) {
                                        runCatching {
                                            val subResp = executeByrGet(
                                                url = "${NetworkClient.BYR_BASE_URL}fav/list-$folderId.json",
                                                ajax = true,
                                                referer = "${NetworkClient.BYR_BASE_URL}fav/$folderId"
                                            )
                                            if (subResp.isSuccessful && !ByrHtmlParser.isLoginRequired(subResp.body)) {
                                                ByrHtmlParser.parseFavoriteBoardsJson(subResp.body)
                                            } else {
                                                emptyList()
                                            }
                                        }.getOrDefault(emptyList())
                                    }
                                }.awaitAll().flatten()
                            }
                            combined.addAll(subBoards)
                        }
                        val deduped = combined.distinctBy { it.name.lowercase() }
                        if (deduped.isNotEmpty()) {
                            return@runCatching deduped
                        }
                        if (jsonResp.body.trim().startsWith("[")) {
                            sawValidResponse = true
                        }
                    }
                }
            }

            // 2. HTML fallbacks: desktop nForum /fav/0, /fav, and mobile m.byr.cn/favor
            val htmlCandidates = listOf(
                Triple("${NetworkClient.BYR_BASE_URL}fav/0", true, "${NetworkClient.BYR_BASE_URL}fav"),
                Triple("${NetworkClient.BYR_BASE_URL}fav", true, NetworkClient.BYR_BASE_URL),
                Triple("${NetworkClient.BYR_MOBILE_BASE_URL}favor", false, NetworkClient.BYR_MOBILE_BASE_URL)
            )
            for ((url, ajax, referer) in htmlCandidates) {
                val resp = runCatching {
                    executeByrGet(url = url, ajax = ajax, referer = referer)
                }.getOrNull() ?: continue
                if (ByrHtmlParser.isLoginRequired(resp.body)) {
                    sawLoginRequired = true
                    continue
                }
                if (isAjaxFailureJson(resp.body)) {
                    lastServerError = ByrHtmlParser.extractErrorMessage(resp.body)
                    continue
                }
                if (!resp.isSuccessful) continue
                val boards = ByrHtmlParser.parseFavoriteBoardsHtml(resp.body)
                if (boards.isNotEmpty()) {
                    return@runCatching boards
                }
                sawValidResponse = true
            }

            if (sawValidResponse) {
                emptyList()
            } else if (sawLoginRequired) {
                throw IllegalStateException("同步收藏版块需要先登录北邮人论坛账号")
            } else if (!lastServerError.isNullOrBlank()) {
                throw IllegalStateException(lastServerError)
            } else {
                emptyList()
            }
        }
    }

    suspend fun fetchRemoteCollectedTopics(page: Int = 1): Result<PagedResult<TopicSummary>> =
        withContext(Dispatchers.IO) {
            runCatching {
                ensureCookiesFromWebViewIfNeeded()
                val pageQuery = if (page > 1) "?p=$page" else ""
                val candidates = listOf(
                    Triple(
                        "${NetworkClient.BYR_BASE_URL}collection$pageQuery",
                        true,
                        "${NetworkClient.BYR_BASE_URL}collection"
                    ),
                    Triple(
                        "${NetworkClient.BYR_BASE_URL}collection.json$pageQuery",
                        true,
                        "${NetworkClient.BYR_BASE_URL}collection"
                    ),
                    Triple(
                        "${NetworkClient.BYR_MOBILE_BASE_URL}collection$pageQuery",
                        false,
                        NetworkClient.BYR_MOBILE_BASE_URL
                    )
                )

                var sawLoginRequired = false
                var sawValidResponse = false
                var lastServerError: String? = null

                for ((url, ajax, referer) in candidates) {
                    val resp = runCatching {
                        executeByrGet(url = url, ajax = ajax, referer = referer)
                    }.getOrNull() ?: continue
                    if (ByrHtmlParser.isLoginRequired(resp.body)) {
                        sawLoginRequired = true
                        continue
                    }
                    if (isAjaxFailureJson(resp.body)) {
                        lastServerError = ByrHtmlParser.extractErrorMessage(resp.body)
                        continue
                    }
                    if (!resp.isSuccessful) continue

                    val parsed = ByrHtmlParser.parseCollectedTopics(resp.body, page = page)
                    if (parsed.items.isNotEmpty()) {
                        return@runCatching parsed
                    }
                    sawValidResponse = true
                }

                when {
                    sawValidResponse -> PagedResult(emptyList(), page = page, hasNextPage = false)
                    sawLoginRequired -> throw IllegalStateException("同步收藏主题需要先登录北邮人论坛账号")
                    !lastServerError.isNullOrBlank() -> throw IllegalStateException(lastServerError)
                    else -> PagedResult(emptyList(), page = page, hasNextPage = false)
                }
            }
        }

    suspend fun fetchReferMessages(
        type: String,
        page: Int = 1
    ): Result<PagedResult<ByrReferItem>> = withContext(Dispatchers.IO) {
        runCatching {
            ensureCookiesFromWebViewIfNeeded()
            val pageQuery = if (page > 1) "?p=$page" else ""
            val candidates = listOf(
                Triple(
                    "${NetworkClient.BYR_BASE_URL}refer/$type$pageQuery",
                    true,
                    "${NetworkClient.BYR_BASE_URL}refer/$type"
                ),
                Triple(
                    "${NetworkClient.BYR_MOBILE_BASE_URL}refer/$type$pageQuery",
                    false,
                    NetworkClient.BYR_MOBILE_BASE_URL
                ),
                Triple(
                    "${NetworkClient.BYR_BASE_URL}refer/$type$pageQuery",
                    false,
                    NetworkClient.BYR_BASE_URL
                ),
                Triple(
                    "${NetworkClient.BYR_BASE_URL}refer/$type.json$pageQuery",
                    true,
                    "${NetworkClient.BYR_BASE_URL}refer/$type"
                ),
                Triple(
                    "${NetworkClient.BYR_BASE_URL}n/b/refer/$type.json$pageQuery",
                    true,
                    "${NetworkClient.BYR_BASE_URL}n/"
                )
            )

            var sawLoginRequired = false
            var sawValidResponse = false
            var lastError: String? = null

            for ((url, ajax, referer) in candidates) {
                val resp = runCatching {
                    executeByrGet(url = url, ajax = ajax, referer = referer)
                }.getOrNull() ?: continue

                if (ByrHtmlParser.isLoginRequired(resp.body)) {
                    sawLoginRequired = true
                    continue
                }
                if (isAjaxFailureJson(resp.body)) {
                    lastError = ByrHtmlParser.extractErrorMessage(resp.body) ?: lastError
                    continue
                }
                if (!resp.isSuccessful) {
                    lastError = "消息加载失败 (${resp.code})"
                    continue
                }
                val parsed = ByrHtmlParser.parseReferList(resp.body, type = type, page = page)
                if (parsed.items.isNotEmpty()) {
                    return@runCatching parsed
                }
                sawValidResponse = true
            }

            when {
                sawValidResponse -> PagedResult(emptyList(), page = page, hasNextPage = false)
                sawLoginRequired -> throw IllegalStateException("查看消息提醒需要先登录北邮人论坛账号")
                !lastError.isNullOrBlank() -> throw IllegalStateException(lastError)
                else -> throw IllegalStateException("消息列表加载失败，请检查网络或重新登录")
            }
        }
    }

    suspend fun resolveReferTarget(item: ByrReferItem): Pair<String, Int>? = withContext(Dispatchers.IO) {
        if (item.boardName.isNotBlank() && item.topicId > 0 && !item.readUrl.contains("/single/")) {
            return@withContext item.boardName to item.topicId
        }
        ensureCookiesFromWebViewIfNeeded()
        val rawUrl = item.readUrl.trim()
        val candidateUrls = buildList {
            if (rawUrl.isNotBlank()) {
                if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                    add(rawUrl to false)
                } else {
                    add(ByrHtmlParser.normalizeUrl(rawUrl) to true)
                    add("${NetworkClient.BYR_MOBILE_BASE_URL}${rawUrl.trimStart('/')}" to false)
                }
            }
            if (item.index >= 0) {
                add("${NetworkClient.BYR_MOBILE_BASE_URL}refer/${item.type}/read?index=${item.index}" to false)
            }
        }
        for ((url, ajax) in candidateUrls) {
            val resp = runCatching { executeByrGet(url = url, ajax = ajax) }.getOrNull() ?: continue
            val target = ByrHtmlParser.extractCanonicalArticleTarget(
                body = resp.body,
                finalUrl = resp.finalUrl,
                fallbackBoard = item.boardName
            )
            if (target != null) return@withContext target
        }
        if (item.boardName.isNotBlank() && item.topicId > 0) {
            item.boardName to item.topicId
        } else {
            null
        }
    }

    suspend fun markReferRead(type: String, index: Int): Result<Unit> = withContext(Dispatchers.IO) {
        if (index < 0) return@withContext Result.success(Unit)
        runCatching {
            ensureCookiesFromWebViewIfNeeded()
            val referer = "${NetworkClient.BYR_BASE_URL}refer/$type"
            val primaryReq = Request.Builder()
                .url("${NetworkClient.BYR_BASE_URL}refer/$type/ajax_read.json")
                .applyByrHeaders(ajax = true, referer = referer)
                .header("Origin", "https://bbs.byr.cn")
                .post(FormBody.Builder().add("index", index.toString()).build())
                .build()
            val primaryResp = executeRequest(primaryReq)
            if (primaryResp.code == 404) {
                val fallbackReq = Request.Builder()
                    .url("${NetworkClient.BYR_BASE_URL}refer/$type/read/$index.json")
                    .applyByrHeaders(ajax = true, referer = referer)
                    .header("Origin", "https://bbs.byr.cn")
                    .post(FormBody.Builder().build())
                    .build()
                executeRequest(fallbackReq)
            }
            Unit
        }
    }

    suspend fun markAllRefersRead(type: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            ensureCookiesFromWebViewIfNeeded()
            val referer = "${NetworkClient.BYR_BASE_URL}refer/$type"
            val primaryReq = Request.Builder()
                .url("${NetworkClient.BYR_BASE_URL}refer/$type/ajax_read.json")
                .applyByrHeaders(ajax = true, referer = referer)
                .header("Origin", "https://bbs.byr.cn")
                .post(FormBody.Builder().add("index", "all").build())
                .build()
            val primaryResp = executeRequest(primaryReq)
            if (ByrHtmlParser.isLoginRequired(primaryResp.body)) {
                notifySessionExpiredAndThrow(
                    reason = "标记消息已读时检测到登录状态已失效",
                    message = "请先登录北邮人论坛账号"
                )
            }
            val primaryStatus = ByrHtmlParser.parseAjaxStatus(primaryResp.body)
            if (!primaryResp.isSuccessful || !primaryStatus.success) {
                val fallbackReq = Request.Builder()
                    .url("${NetworkClient.BYR_BASE_URL}refer/$type/read/all.json")
                    .applyByrHeaders(ajax = true, referer = referer)
                    .header("Origin", "https://bbs.byr.cn")
                    .post(FormBody.Builder().build())
                    .build()
                executeRequest(fallbackReq)
            }
            Unit
        }
    }

    suspend fun fetchMailInbox(page: Int = 1): Result<PagedResult<ByrMailItem>> = withContext(Dispatchers.IO) {
        runCatching {
            ensureCookiesFromWebViewIfNeeded()
            val pageQuery = if (page > 1) "?p=$page" else ""
            val candidates = listOf(
                Triple(
                    "${NetworkClient.BYR_BASE_URL}mail/inbox$pageQuery",
                    true,
                    "${NetworkClient.BYR_BASE_URL}mail/inbox"
                ),
                Triple(
                    "${NetworkClient.BYR_BASE_URL}mail$pageQuery",
                    true,
                    "${NetworkClient.BYR_BASE_URL}mail"
                ),
                Triple(
                    "${NetworkClient.BYR_MOBILE_BASE_URL}mail/inbox$pageQuery",
                    false,
                    NetworkClient.BYR_MOBILE_BASE_URL
                ),
                Triple(
                    "${NetworkClient.BYR_MOBILE_BASE_URL}mail$pageQuery",
                    false,
                    NetworkClient.BYR_MOBILE_BASE_URL
                ),
                Triple(
                    "${NetworkClient.BYR_BASE_URL}mail/inbox$pageQuery",
                    false,
                    NetworkClient.BYR_BASE_URL
                ),
                Triple(
                    "${NetworkClient.BYR_BASE_URL}mail/inbox.json$pageQuery",
                    true,
                    "${NetworkClient.BYR_BASE_URL}mail/inbox"
                ),
                Triple(
                    "${NetworkClient.BYR_BASE_URL}n/b/mail/inbox.json$pageQuery",
                    true,
                    "${NetworkClient.BYR_BASE_URL}n/"
                )
            )

            var sawLoginRequired = false
            var sawValidResponse = false
            var lastError: String? = null

            for ((url, ajax, referer) in candidates) {
                val resp = runCatching {
                    executeByrGet(url = url, ajax = ajax, referer = referer)
                }.getOrNull() ?: continue

                if (ByrHtmlParser.isLoginRequired(resp.body)) {
                    sawLoginRequired = true
                    continue
                }
                if (isAjaxFailureJson(resp.body)) {
                    lastError = ByrHtmlParser.extractErrorMessage(resp.body) ?: lastError
                    continue
                }
                if (!resp.isSuccessful) {
                    lastError = "站内信加载失败 (${resp.code})"
                    continue
                }
                val parsed = ByrHtmlParser.parseMailInbox(resp.body, page = page)
                if (parsed.items.isNotEmpty()) {
                    return@runCatching parsed
                }
                sawValidResponse = true
            }

            when {
                sawValidResponse -> PagedResult(emptyList(), page = page, hasNextPage = false)
                sawLoginRequired -> throw IllegalStateException("查看站内信需要先登录北邮人论坛账号")
                !lastError.isNullOrBlank() -> throw IllegalStateException(lastError)
                else -> throw IllegalStateException("站内信加载失败，请检查网络或重新登录")
            }
        }
    }

    suspend fun fetchMailDetail(
        index: Int,
        fallbackTitle: String = "",
        fallbackSender: String = "",
        fallbackTime: String = ""
    ): Result<ByrMailDetail> = withContext(Dispatchers.IO) {
        runCatching {
            ensureCookiesFromWebViewIfNeeded()
            val candidates = listOf(
                Triple("${NetworkClient.BYR_BASE_URL}mail/inbox/$index", true, "${NetworkClient.BYR_BASE_URL}mail/inbox"),
                Triple("${NetworkClient.BYR_BASE_URL}mail/inbox/$index.json", true, "${NetworkClient.BYR_BASE_URL}mail/inbox"),
                Triple("${NetworkClient.BYR_MOBILE_BASE_URL}mail/inbox/$index", false, "${NetworkClient.BYR_MOBILE_BASE_URL}mail/inbox"),
                Triple("${NetworkClient.BYR_BASE_URL}mail/inbox/ajax_detail/$index.json", true, "${NetworkClient.BYR_BASE_URL}mail/inbox"),
                Triple("${NetworkClient.BYR_BASE_URL}n/b/mail/inbox/$index.json", true, "${NetworkClient.BYR_BASE_URL}n/")
            )
            var sawLoginRequired = false
            var lastError: String? = null

            for ((url, ajax, referer) in candidates) {
                val resp = runCatching {
                    executeByrGet(url = url, ajax = ajax, referer = referer)
                }.getOrNull() ?: continue
                if (ByrHtmlParser.isLoginRequired(resp.body)) {
                    sawLoginRequired = true
                    continue
                }
                if (isAjaxFailureJson(resp.body)) {
                    lastError = ByrHtmlParser.extractErrorMessage(resp.body) ?: lastError
                    continue
                }
                if (!resp.isSuccessful) continue
                val detail = ByrHtmlParser.parseMailDetail(
                    html = resp.body,
                    index = index,
                    fallbackTitle = fallbackTitle,
                    fallbackSender = fallbackSender,
                    fallbackTime = fallbackTime
                )
                if (detail != null) return@runCatching detail
                lastError = ByrHtmlParser.extractErrorMessage(resp.body) ?: lastError
            }

            if (sawLoginRequired) {
                throw IllegalStateException("查看站内信需要先登录北邮人论坛账号")
            }
            throw IllegalStateException(lastError ?: "无法读取该站内信内容")
        }
    }

    suspend fun sendMail(
        recipient: String,
        title: String,
        content: String,
        replyMailIndex: Int? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRecipient = recipient.trim()
            val cleanTitle = title.trim().ifBlank { "无主题" }
            val cleanContent = content.trim()
            if (cleanRecipient.isBlank()) {
                throw IllegalArgumentException("请填写收件人 ID")
            }
            if (cleanContent.isBlank()) {
                throw IllegalArgumentException("请输入站内信内容")
            }

            ensureCookiesFromWebViewIfNeeded()
            val formBuilder = FormBody.Builder()
                .add("id", cleanRecipient)
                .add("title", cleanTitle)
                .add("content", cleanContent)
                .add("backup", "1")
            if (replyMailIndex != null && replyMailIndex >= 0) {
                formBuilder.add("num", replyMailIndex.toString())
                formBuilder.add("type", "inbox")
            }
            val form = formBuilder.build()

            val endpoints = buildList {
                if (replyMailIndex != null && replyMailIndex >= 0) {
                    add(
                        "${NetworkClient.BYR_BASE_URL}mail/inbox/send/$replyMailIndex.json" to
                            "${NetworkClient.BYR_BASE_URL}mail/inbox/$replyMailIndex"
                    )
                }
                add(
                    "${NetworkClient.BYR_BASE_URL}mail/send.json" to
                        "${NetworkClient.BYR_BASE_URL}mail/send"
                )
                add(
                    "${NetworkClient.BYR_BASE_URL}mail/inbox/send.json" to
                        "${NetworkClient.BYR_BASE_URL}mail/inbox"
                )
            }

            var lastError = "站内信发送失败，请稍后重试"
            for ((endpoint, referer) in endpoints) {
                val req = Request.Builder()
                    .url(endpoint)
                    .applyByrHeaders(ajax = true, referer = referer)
                    .header("Origin", "https://bbs.byr.cn")
                    .post(form)
                    .build()
                val resp = executeRequest(req)
                if (ByrHtmlParser.isLoginRequired(resp.body)) {
                    notifySessionExpiredAndThrow(
                        reason = "发送站内信时检测到登录状态已失效",
                        message = "北邮人论坛登录已失效，请重新登录"
                    )
                }
                if (resp.code == 404) continue
                val status = ByrHtmlParser.parseAjaxStatus(resp.body)
                if (resp.isSuccessful && status.success) {
                    return@runCatching Unit
                }
                if (status.message.isNotBlank()) {
                    lastError = status.message
                }
            }
            throw IllegalStateException(lastError)
        }
    }

    fun observeCachedTopicCount(): Flow<Int> = topicCacheDao.observeCachedTopicCount()

    suspend fun clearOfflineCache() = withContext(Dispatchers.IO) {
        topicCacheDao.clearAllReplies()
        topicCacheDao.clearAllTopicDetails()
        topicCacheDao.clearAllSummaries()
    }

    private fun TopicSummary.toCacheEntity(tabKey: String, orderIndex: Int, cachedAt: Long) =
        CachedTopicSummaryEntity(
            tabKey = tabKey,
            topicKey = topicKey,
            topicId = id,
            title = title,
            author = author,
            avatarUrl = avatarUrl,
            nodeName = nodeName,
            nodeTitle = nodeTitle,
            replyCount = replyCount,
            lastReplyBy = lastReplyBy,
            lastTouchedText = lastTouchedText,
            isPinned = isPinned,
            orderIndex = orderIndex,
            cachedAt = cachedAt
        )

    private fun CachedTopicSummaryEntity.toDomain() = TopicSummary(
        id = topicId,
        title = title,
        author = author,
        avatarUrl = avatarUrl,
        nodeName = nodeName,
        nodeTitle = nodeTitle,
        replyCount = replyCount,
        lastReplyBy = lastReplyBy,
        lastTouchedText = lastTouchedText,
        isPinned = isPinned
    )
}
