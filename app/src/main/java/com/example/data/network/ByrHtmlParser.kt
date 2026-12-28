package com.example.data.network

import com.example.data.model.ByrMailDetail
import com.example.data.model.ByrMailItem
import com.example.data.model.ByrReferItem
import com.example.data.model.MemberProfile
import com.example.data.model.PagedResult
import com.example.data.model.TopicDetail
import com.example.data.model.TopicReply
import com.example.data.model.TopicSummary
import com.example.data.model.UserSession
import com.example.data.model.ByrBoard
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ByrAjaxStatus(
    val success: Boolean,
    val message: String = "",
    val code: String = "",
    val url: String = "",
    val likesCount: Int? = null
)

object ByrHtmlParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val ARTICLE_URL_REGEX = Regex("""(?:#!)?(?:/nforum|/n)?/article/([A-Za-z0-9_.\-]+)/(?:single/)?(\d+)""")
    private val THREAD_ONLY_ARTICLE_URL_REGEX = Regex("""(?:#!)?(?:/nforum|/n)?/article/([A-Za-z0-9_.\-]+)/(\d+)(?!/)""")
    private val BOARD_URL_REGEX = Regex("""(?:#!)?(?:/nforum|/n)?/board/([A-Za-z0-9_.\-]+)""")
    private val FAV_FOLDER_REGEX = Regex("""(?:list-fav-|/fav/list-|/fav/)(\d+)""")
    private val MAIL_URL_REGEX = Regex(
        """(?:#!)?(?:/nforum|/n)?/mail/(?:(?:inbox|sent|deleted|outbox|box)/)?(?:(?:read|detail|ajax_detail|show|view)/)?(\d+)(?:\.json)?"""
    )
    private val MAIL_QUERY_INDEX_REGEX = Regex("""/mail/[^"'\s]*[?&](?:num|index|id)=(\d+)""")
    private val REFER_INDEX_REGEX = Regex("""(?:/refer/[a-z]+/(?:read|delete)/|m_|[?&]_?index=|_index=)(\d+)""")
    private val REFER_READ_URL_REGEX = Regex("""(?:#!)?(?:/nforum|/n)?/refer/[a-z]+/read(?:/\d+|\?[^"'\s]*)""", RegexOption.IGNORE_CASE)
    private val SENDER_LINE_REGEX = Regex("""发信人[:：]\s*([A-Za-z0-9_.\-]+)""")
    private val DATE_LIKE_REGEX = Regex("""\d{4}-\d{2}-\d{2}|\d{2}-\d{2}|\d{2}:\d{2}|今天|昨天|前天""")
    private val PAGE_PARAM_REGEX = Regex("""[?&]p=(\d+)""")
    private val FLOOR_NUM_REGEX = Regex("""(\d+)\s*楼""")
    private val NUMBER_REGEX = Regex("""(\d+)""")
    private val MENTION_REGEX = Regex("""@([A-Za-z][A-Za-z0-9_]{1,20})""")
    private val QUOTE_AUTHOR_REGEX = Regex("""【\s*在\s+([A-Za-z0-9_]+)(?:\s*\([^)]*\))?\s*的大作中提到[:：]\s*】""")
    private val POST_TIME_REGEX = Regex("""发信站:\s*北邮人论坛\s*\(([^)]+)\)""")
    private val REPLY_COUNT_PAREN_REGEX = Regex("""[（(]\s*(\d+)\s*[）)]\s*$""")
    private val STANDALONE_COUNT_REGEX = Regex("""^[（(\[]?\s*(\d+)\s*[）)\]]?$""")
    private val TRAILING_COUNT_REGEX = Regex("""(?:[（(\s]|^)(\d+)\s*[）)]?\s*$""")
    private val TOTAL_POSTS_REGEX = Regex("""(?:共|主题数)[:：\s]*(\d+)""")

    private val KNOWN_BOARD_TITLES = mapOf(
        "Talking" to "谈天说地",
        "Feeling" to "情感的天空",
        "Job" to "毕业生找工作",
        "WorkLife" to "职场人生",
        "JobInfo" to "招聘信息",
        "AimGraduate" to "考研专版",
        "Market" to "二手市场",
        "Picture" to "贴图秀",
        "Friends" to "缘来如此",
        "Home" to "房市居家",
        "BUPT" to "北邮校园",
        "StudyShare" to "学习交流",
        "Python" to "Python",
        "CPP" to "C/C++程序设计",
        "Java" to "Java技术",
        "Linux" to "Linux系统",
        "SoftDesign" to "软件设计",
        "AI" to "人工智能",
        "Algorithm" to "算法与数据结构",
        "MobileInternet" to "移动互联网",
        "Security" to "信息安全",
        "Paper" to "论文",
        "GoAbroad" to "飞跃重洋",
        "ParttimeJob" to "兼职实习信息",
        "Financial" to "金融职场",
        "Stock" to "股市",
        "House" to "租房信息",
        "Food" to "美食天地",
        "Travel" to "海天游踪",
        "Beauty" to "美容护肤",
        "Fashion" to "服饰穿搭",
        "Movie" to "电影",
        "Music" to "音乐",
        "Reading" to "书屋",
        "Comic" to "动漫",
        "Photo" to "摄影",
        "Fitness" to "健身",
        "Football" to "足球",
        "Basketball" to "篮球",
        "Badminton" to "羽毛球",
        "LOL" to "英雄联盟",
        "Dota" to "Dota",
        "PCGame" to "单机游戏",
        "MobileGame" to "手机游戏",
        "Announce" to "全站公告",
        "Advice" to "意见与建议",
        "BBShelp" to "论坛使用帮助",
        "Auto" to "汽车",
        "Digital" to "数码",
        "Apple" to "Apple",
        "Pet" to "宠物",
        "Health" to "健康保健",
        "Law" to "法律",
        "English" to "英语",
        "Mathematics" to "数学",
        "Beijing" to "北京"
    )

    fun resolveBoardTitle(boardName: String, rawTitle: String = ""): String {
        val cleaned = rawTitle.trim()
        if (cleaned.isNotBlank() && !cleaned.equals(boardName, ignoreCase = true)) {
            return cleaned
        }
        return KNOWN_BOARD_TITLES.entries.firstOrNull {
            it.key.equals(boardName, ignoreCase = true)
        }?.value ?: cleaned.ifBlank { boardName }
    }

    fun normalizeUrl(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return ""
        return when {
            trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("http://bbs.byr.cn") -> trimmed.replaceFirst("http://", "https://")
            trimmed.startsWith("http://static.byr.cn") -> trimmed.replaceFirst("http://", "https://")
            trimmed.startsWith("http://att.byr.cn") -> trimmed.replaceFirst("http://", "https://")
            trimmed.startsWith("http://m.byr.cn") -> trimmed.replaceFirst("http://", "https://")
            trimmed.startsWith("http://") -> trimmed
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("/") -> "https://bbs.byr.cn$trimmed"
            else -> "https://bbs.byr.cn/$trimmed"
        }
    }

    fun isLoginRequired(body: String): Boolean {
        if (body.isBlank()) return false
        val trimmed = body.trim()
        if (trimmed.startsWith("{")) {
            val status = parseAjaxStatus(trimmed)
            if (!status.success && (
                    status.message.contains("未登录") ||
                        status.message.contains("请先登录") ||
                        status.message.contains("请登录") ||
                        status.code == "0005" ||
                        status.code == "0102"
                    )
            ) {
                return true
            }
        }
        return (trimmed.contains("您未登录") ||
            trimmed.contains("请先登录") ||
            trimmed.contains("需要登录") ||
            (trimmed.contains("name=\"passwd\"") && trimmed.contains("name=\"id\""))) &&
            !trimmed.contains("class=\"a-wrap") &&
            !trimmed.contains("class=\"board-list") &&
            !trimmed.contains("class=\"m-table") &&
            !trimmed.contains("class=\"m-single") &&
            !trimmed.contains("class=\"list sec") &&
            !trimmed.contains("href=\"/article/") &&
            !trimmed.contains("href=\"/refer/") &&
            !trimmed.contains("href=\"/mail/")
    }

    fun parseAjaxStatus(body: String): ByrAjaxStatus {
        val trimmed = body.trim()
        if (!trimmed.startsWith("{")) {
            return ByrAjaxStatus(success = false, message = extractErrorMessage(trimmed).orEmpty())
        }
        val obj = runCatching { json.parseToJsonElement(trimmed).jsonObject }.getOrNull()
            ?: return ByrAjaxStatus(success = false, message = "服务器返回格式异常")

        val stElem = obj["ajax_st"] ?: obj["success"]
        val success = when (stElem) {
            is JsonPrimitive -> stElem.booleanOrNull ?: ((stElem.intOrNull ?: 0) == 1)
            else -> false
        }
        val msg = obj.stringField("ajax_msg")
            .ifBlank { obj.stringField("msg") }
            .ifBlank { obj.stringField("message") }
        val code = obj.stringField("ajax_code")
        val url = obj.stringField("url")
        val likes = obj.intField("like_sum") ?: obj.intField("likes") ?: obj.intField("num")
        return ByrAjaxStatus(
            success = success,
            message = msg,
            code = code,
            url = url,
            likesCount = likes
        )
    }

    fun extractErrorMessage(html: String): String? {
        if (html.isBlank()) return null
        val trimmed = html.trim()
        if (trimmed.startsWith("{")) {
            val status = parseAjaxStatus(trimmed)
            if (!status.success && status.message.isNotBlank()) return status.message
        }
        val doc = Jsoup.parse(html)
        val errText = doc.selectFirst(".error, .b-error, #notice_error, .n-msg")?.text()?.trim()
        if (!errText.isNullOrBlank()) return errText
        return null
    }

    fun parseSessionJson(body: String): UserSession? {
        val trimmed = body.trim()
        if (!trimmed.startsWith("{")) return null
        val obj = runCatching { json.parseToJsonElement(trimmed).jsonObject }.getOrNull() ?: return null
        val isLoginFlag = obj["is_login"]?.let { el ->
            (el as? JsonPrimitive)?.booleanOrNull ?: ((el as? JsonPrimitive)?.intOrNull == 1)
        }
        val id = obj.stringField("id")
        if (isLoginFlag == false || id.isBlank() || id.equals("guest", ignoreCase = true)) {
            return UserSession(isLoggedIn = false)
        }
        val newAt = obj.intField("new_at") ?: 0
        val newReply = obj.intField("new_reply") ?: 0
        val newMail = if (obj.boolField("new_mail") == true) 1 else 0
        return UserSession(
            isLoggedIn = true,
            username = id,
            nickname = obj.stringField("user_name"),
            avatarUrl = normalizeUrl(obj.stringField("face_url")),
            level = obj.stringField("level"),
            score = obj.intField("score") ?: 0,
            postCount = obj.intField("post_count") ?: 0,
            life = obj.intField("life") ?: 0,
            unreadNotifications = newAt + newReply + newMail
        )
    }

    fun parseWidgetTopics(html: String, widgetId: String? = null): List<TopicSummary> {
        if (html.isBlank()) return emptyList()
        val trimmed = html.trim()
        if (trimmed.startsWith("<?xml") || trimmed.contains("<rss") || trimmed.contains("<channel>")) {
            return parseRssTopics(trimmed)
        }

        val doc = Jsoup.parse(html)
        val container: Element = when {
            widgetId.equals("topten", ignoreCase = true) -> {
                doc.selectFirst("#topten, #top10, .widget-topten, [id*=topten], [id*=top10]") ?: doc.body()
            }
            !widgetId.isNullOrBlank() -> {
                doc.selectFirst("#$widgetId, .widget-$widgetId, [id*=$widgetId]") ?: doc.body()
            }
            else -> {
                doc.selectFirst("#topten, #top10, #recommend, .widget-content, .topics") ?: doc.body()
            }
        }

        val seen = HashSet<String>()
        val results = mutableListOf<TopicSummary>()

        // Prefer structured list items first
        val listItems = container.select("li")
        if (listItems.isNotEmpty()) {
            listItems.forEach { li ->
                val articleLink = li.select("a[href*=/article/]").firstOrNull { a ->
                    ARTICLE_URL_REGEX.containsMatchIn(a.attr("href"))
                } ?: return@forEach

                val match = ARTICLE_URL_REGEX.find(articleLink.attr("href")) ?: return@forEach
                val boardName = match.groupValues[1]
                val topicId = match.groupValues[2].toIntOrNull() ?: return@forEach
                val key = "$boardName:$topicId"
                if (!seen.add(key)) return@forEach

                val titleAttr = articleLink.attr("title").trim()
                val linkText = articleLink.text().trim()
                var rawTitle = titleAttr.ifBlank { linkText }
                var replyCount = -1

                val attrParen = REPLY_COUNT_PAREN_REGEX.find(titleAttr)
                if (attrParen != null) {
                    replyCount = attrParen.groupValues[1].toIntOrNull() ?: -1
                    rawTitle = titleAttr.removeRange(attrParen.range).trim()
                }
                val textParen = REPLY_COUNT_PAREN_REGEX.find(linkText)
                if (textParen != null) {
                    if (replyCount < 0) {
                        replyCount = textParen.groupValues[1].toIntOrNull() ?: -1
                    }
                    if (titleAttr.isBlank()) {
                        rawTitle = linkText.removeRange(textParen.range).trim()
                    }
                }
                if (replyCount < 0) {
                    replyCount = extractWidgetReplyCount(li, articleLink)
                }

                val boardLink = li.selectFirst("a[href*=/board/]")
                val boardTitle = resolveBoardTitle(
                    boardName = boardName,
                    rawTitle = boardLink?.text()?.trim()?.trim('[', ']', '【', '】').orEmpty()
                )
                val author = li.selectFirst("a[href*=/user/query/]")?.text()?.trim().orEmpty()

                if (rawTitle.isNotBlank()) {
                    results.add(
                        TopicSummary(
                            id = topicId,
                            title = rawTitle,
                            author = author,
                            avatarUrl = "",
                            nodeName = boardName,
                            nodeTitle = boardTitle,
                            replyCount = replyCount
                        )
                    )
                }
            }
        }

        if (results.isEmpty()) {
            container.select("a[href*=/article/]").forEach { a ->
                val match = ARTICLE_URL_REGEX.find(a.attr("href")) ?: return@forEach
                val boardName = match.groupValues[1]
                val topicId = match.groupValues[2].toIntOrNull() ?: return@forEach
                val key = "$boardName:$topicId"
                if (!seen.add(key)) return@forEach
                val titleAttr = a.attr("title").trim()
                val linkText = a.text().trim()
                var title = titleAttr.ifBlank { linkText }
                if (title.isBlank() || title.all { it.isDigit() }) return@forEach
                var replyCount = -1
                val parenMatch = REPLY_COUNT_PAREN_REGEX.find(titleAttr) ?: REPLY_COUNT_PAREN_REGEX.find(linkText)
                if (parenMatch != null) {
                    replyCount = parenMatch.groupValues[1].toIntOrNull() ?: -1
                    title = title.replace(REPLY_COUNT_PAREN_REGEX, "").trim()
                }
                results.add(
                    TopicSummary(
                        id = topicId,
                        title = title,
                        author = "",
                        avatarUrl = "",
                        nodeName = boardName,
                        nodeTitle = resolveBoardTitle(boardName),
                        replyCount = replyCount
                    )
                )
            }
        }

        return results
    }

    private fun extractWidgetReplyCount(li: Element, articleLink: Element): Int {
        val boardLink = li.selectFirst("a[href*=/board/]")
        val spanCandidates = li.select("span, em, font, b, i")
        for (el in spanCandidates) {
            if (boardLink != null && (el == boardLink || boardLink.children().contains(el))) continue
            val text = el.text().trim()
            val match = STANDALONE_COUNT_REGEX.find(text)
            if (match != null) {
                match.groupValues[1].toIntOrNull()?.let { return it }
            }
        }
        val liText = li.text().trim()
        REPLY_COUNT_PAREN_REGEX.find(liText)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }

        val stripped = liText
            .replace(articleLink.text().trim(), "")
            .replace(boardLink?.text()?.trim().orEmpty(), "")
            .trim()
        if (stripped.isNotBlank()) {
            STANDALONE_COUNT_REGEX.find(stripped)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
            TRAILING_COUNT_REGEX.find(stripped)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        }
        return -1
    }

    fun parseRssTopics(xml: String): List<TopicSummary> {
        if (xml.isBlank()) return emptyList()
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        val seen = HashSet<String>()
        return doc.select("item").mapNotNull { item ->
            val link = item.selectFirst("link")?.text()?.trim().orEmpty()
            val match = ARTICLE_URL_REGEX.find(link) ?: return@mapNotNull null
            val boardName = match.groupValues[1]
            val topicId = match.groupValues[2].toIntOrNull() ?: return@mapNotNull null
            if (!seen.add("$boardName:$topicId")) return@mapNotNull null

            val rawTitle = item.selectFirst("title")?.text()?.trim().orEmpty()
            val cleanTitle = rawTitle.replace(Regex("""\s*\([^)]*\)\s*$"""), "").trim().ifBlank { rawTitle }
            val rawAuthor = item.selectFirst("author")?.text()?.trim().orEmpty()
            val author = rawAuthor
                .substringBefore("(")
                .substringBefore("（")
                .substringBefore("@")
                .trim()
            val pubDate = item.selectFirst("pubDate")?.text()?.trim().orEmpty()
            val category = item.selectFirst("category")?.text()?.trim().orEmpty()
            TopicSummary(
                id = topicId,
                title = cleanTitle,
                author = author,
                avatarUrl = "",
                nodeName = boardName,
                nodeTitle = resolveBoardTitle(boardName, category),
                replyCount = -1,
                lastTouchedText = formatRssDate(pubDate)
            )
        }
    }

    fun parseBoardTopics(
        html: String,
        boardName: String,
        boardTitle: String = ""
    ): List<TopicSummary> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html)
        val resolvedTitle = resolveBoardTitle(
            boardName = boardName,
            rawTitle = boardTitle.ifBlank {
                doc.selectFirst(".b-head .n-left, .b-head span")?.text()
                    ?.replace(Regex("""版面[:：]?\s*"""), "")
                    ?.substringBefore("(")
                    ?.trim()
                    .orEmpty()
            }
        )

        val table = doc.selectFirst("table.board-list")
        val replyColIdx = findReplyColumnIndex(table)
        val rows = table?.select("tbody tr") ?: doc.select("table.board-list tbody tr")
        val seen = HashSet<String>()
        val result = mutableListOf<TopicSummary>()

        rows.forEach { row ->
            val titleCell = row.selectFirst("td.title_9") ?: return@forEach
            val primaryLink = titleCell.select("a[href*=/article/]").firstOrNull { link ->
                val href = link.attr("href")
                ARTICLE_URL_REGEX.containsMatchIn(href) && !href.contains("?p=")
            } ?: titleCell.selectFirst("a[href*=/article/]") ?: return@forEach

            val match = ARTICLE_URL_REGEX.find(primaryLink.attr("href")) ?: return@forEach
            val itemBoard = match.groupValues[1].ifBlank { boardName }
            val topicId = match.groupValues[2].toIntOrNull() ?: return@forEach
            if (!seen.add("${itemBoard.lowercase()}:$topicId")) return@forEach

            val title = primaryLink.text().trim()
            if (title.isBlank()) return@forEach

            val isPinned = row.hasClass("top") ||
                row.selectFirst(".top, .ico-pos-top, samp.ico-pos-top") != null

            val timeCells = row.select("td.title_10")
            val createdTime = timeCells.getOrNull(0)?.text()?.trim().orEmpty()
            val lastReplyTime = timeCells.getOrNull(1)?.text()?.trim().orEmpty()

            val replyCount = extractRowReplyCount(row, replyColIdx)

            val userCells = row.select("td.title_12")
            val author = userCells.getOrNull(0)?.selectFirst("a")?.text()?.trim()
                ?: userCells.getOrNull(0)?.text()?.trim().orEmpty()
            val lastReplyBy = userCells.getOrNull(1)?.selectFirst("a")?.text()?.trim()
                ?: userCells.getOrNull(1)?.text()?.trim().orEmpty()

            val displayTime = lastReplyTime.ifBlank { createdTime }

            result.add(
                TopicSummary(
                    id = topicId,
                    title = title,
                    author = author,
                    avatarUrl = "",
                    nodeName = itemBoard,
                    nodeTitle = resolveBoardTitle(itemBoard, if (itemBoard.equals(boardName, ignoreCase = true)) resolvedTitle else ""),
                    replyCount = replyCount,
                    lastReplyBy = lastReplyBy,
                    lastTouchedText = displayTime,
                    isPinned = isPinned
                )
            )
        }

        // Mobile list fallback (m.byr.cn style ul.list)
        if (result.isEmpty()) {
            doc.select("ul.list li").forEach { li ->
                val link = li.selectFirst("a[href*=/article/]") ?: return@forEach
                val match = ARTICLE_URL_REGEX.find(link.attr("href")) ?: return@forEach
                val itemBoard = match.groupValues[1].ifBlank { boardName }
                val topicId = match.groupValues[2].toIntOrNull() ?: return@forEach
                if (!seen.add("${itemBoard.lowercase()}:$topicId")) return@forEach
                val title = link.text().trim()
                if (title.isBlank()) return@forEach
                val author = li.selectFirst("a[href*=/user/query/]")?.text()?.trim().orEmpty()
                val replyCount = extractWidgetReplyCount(li, link)
                result.add(
                    TopicSummary(
                        id = topicId,
                        title = title,
                        author = author,
                        avatarUrl = "",
                        nodeName = itemBoard,
                        nodeTitle = resolveBoardTitle(itemBoard, resolvedTitle),
                        replyCount = replyCount,
                        isPinned = li.hasClass("top")
                    )
                )
            }
        }

        return result
    }

    fun parseBoardPage(
        html: String,
        boardName: String,
        boardTitle: String = "",
        requestedPage: Int = 1
    ): PagedResult<TopicSummary> {
        val safeRequested = requestedPage.coerceAtLeast(1)
        if (html.isBlank()) {
            return PagedResult(
                items = emptyList(),
                page = safeRequested,
                hasNextPage = false,
                totalPages = safeRequested,
                nextPageUrl = null
            )
        }
        val doc = Jsoup.parse(html)
        val rawTopics = parseBoardTopics(html, boardName, boardTitle)

        var explicitCurrentPage: Int? = null
        var currentPage = safeRequested
        var totalPages = safeRequested
        var foundPagination = false

        val pageLinks = doc.select(
            ".page-main a[href*=p=], .t-pre a[href*=p=], .page a[href*=p=], a.page-normal[href*=p=], a[href*=/board/][href*=p=]"
        )
        pageLinks.forEach { a ->
            val href = a.attr("href")
            if (href.contains("/article/")) return@forEach
            val p = PAGE_PARAM_REGEX.find(href)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (p != null && p > 0) {
                foundPagination = true
                if (p > totalPages) totalPages = p
            }
        }

        doc.selectFirst(".page-select a, .page-main .page-select, .t-pre .page-select")
            ?.text()?.trim()?.toIntOrNull()?.let {
                foundPagination = true
                explicitCurrentPage = it
                currentPage = it
                if (it > totalPages) totalPages = it
            }

        val pageRatioMatch = Regex("""(\d+)\s*/\s*(\d+)""").find(
            doc.select(".page-main, .t-pre .page, .page").text()
        )
        if (pageRatioMatch != null) {
            val cur = pageRatioMatch.groupValues[1].toIntOrNull()
            val total = pageRatioMatch.groupValues[2].toIntOrNull()
            if (cur != null && total != null && total >= cur && total > 0) {
                foundPagination = true
                if (explicitCurrentPage == null) {
                    explicitCurrentPage = cur
                    currentPage = cur
                }
                if (total > totalPages) totalPages = total
            }
        }

        // If the server explicitly returned an earlier page than requested (e.g. bounced back to page 1),
        // stop pagination instead of appending duplicate items from an earlier page.
        if (safeRequested > 1 && explicitCurrentPage != null && explicitCurrentPage < safeRequested) {
            return PagedResult(
                items = emptyList(),
                page = explicitCurrentPage,
                hasNextPage = false,
                totalPages = totalPages.coerceAtLeast(explicitCurrentPage),
                nextPageUrl = null
            )
        }

        val totalTopicsCount = TOTAL_POSTS_REGEX.find(
            doc.selectFirst(".t-pre .page-pre, .t-pre")?.text().orEmpty()
        )?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (totalTopicsCount != null && totalTopicsCount > 30) {
            foundPagination = true
            val estimatedPages = (totalTopicsCount + 29) / 30
            if (estimatedPages > totalPages) totalPages = estimatedPages
        }

        val nextPageNumber = currentPage + 1
        fun isValidForwardPageHref(href: String): Boolean {
            if (href.isBlank() || href.contains("/article/") || href.startsWith("javascript", ignoreCase = true)) {
                return false
            }
            val parsedPage = PAGE_PARAM_REGEX.find(href)?.groupValues?.getOrNull(1)?.toIntOrNull()
            return parsedPage == null || parsedPage > currentPage
        }

        val nextAnchor = doc.selectFirst(".page-select + li.page-normal a[href]")
            ?.takeIf { isValidForwardPageHref(it.attr("href")) }
            ?: doc.select("a[title*=下一页][href], a[title*=下页][href]")
                .firstOrNull { isValidForwardPageHref(it.attr("href")) }
            ?: doc.select(".page-main a[href], .t-pre a[href], .page a[href]").firstOrNull { el ->
                val href = el.attr("href")
                if (!isValidForwardPageHref(href)) return@firstOrNull false
                val t = el.text().trim()
                t == ">>" || t == "下一页" || t == "下页" || t == "›"
            }
            ?: pageLinks.firstOrNull { el ->
                val href = el.attr("href")
                !href.contains("/article/") &&
                    PAGE_PARAM_REGEX.find(href)?.groupValues?.getOrNull(1)?.toIntOrNull() == nextPageNumber
            }

        val resolvedNextUrl = nextAnchor
            ?.attr("href")
            ?.takeIf { isValidForwardPageHref(it) }
            ?.let { normalizeBoardPageUrl(it, boardName) }

        if (resolvedNextUrl != null) {
            foundPagination = true
            if (totalPages <= currentPage) totalPages = nextPageNumber
        }

        // On pages > 1, strip pinned announcements that repeat on every board page.
        val filteredTopics = if (safeRequested > 1) {
            rawTopics.filterNot { it.isPinned }
        } else {
            rawTopics
        }

        val hasNextPage = when {
            filteredTopics.isEmpty() -> false
            foundPagination -> currentPage < totalPages || resolvedNextUrl != null
            else -> filteredTopics.size >= 15
        }

        return PagedResult(
            items = filteredTopics,
            page = currentPage,
            hasNextPage = hasNextPage,
            totalPages = totalPages.coerceAtLeast(currentPage),
            nextPageUrl = if (hasNextPage) resolvedNextUrl else null
        )
    }

    private fun normalizeBoardPageUrl(rawHref: String, boardName: String): String? {
        val trimmed = rawHref.trim()
        if (trimmed.isBlank()) return null
        val cleaned = trimmed.replace("#!", "")
        return when {
            cleaned.startsWith("https://", ignoreCase = true) ||
                cleaned.startsWith("http://", ignoreCase = true) -> cleaned
            cleaned.startsWith("//") -> "https:$cleaned"
            cleaned.startsWith("?") -> "${NetworkClient.BYR_BASE_URL}board/$boardName$cleaned"
            cleaned.startsWith("/") -> "${NetworkClient.BYR_BASE_URL.trimEnd('/')}$cleaned"
            else -> "${NetworkClient.BYR_BASE_URL}$cleaned"
        }
    }

    /**
     * Merges a newly fetched board page into existing topics, removing exact topicKey duplicates,
     * skipping repeated pinned rows on subsequent pages, collapsing repeated `Re:` rows
     * (in case a board responds in classic non-threaded mode), and filtering identical
     * title+author+timestamp duplicates across pages.
     */
    fun mergeBoardTopics(
        existing: List<TopicSummary>,
        incoming: List<TopicSummary>,
        isSubsequentPage: Boolean
    ): List<TopicSummary> {
        val seenKeys = HashSet<String>(existing.size + incoming.size)
        val seenReTitles = HashSet<String>()
        val seenContentFingerprints = HashSet<String>(existing.size + incoming.size)
        val result = ArrayList<TopicSummary>(existing.size + incoming.size)

        fun normalizeBaseTitle(title: String): String =
            title.trim()
                .replace(Regex("""^(?:Re[:：]\s*)+""", RegexOption.IGNORE_CASE), "")
                .trim()
                .lowercase()

        fun contentFingerprint(topic: TopicSummary): String? {
            val baseTitle = normalizeBaseTitle(topic.title)
            val author = topic.author.trim().lowercase()
            val time = topic.lastTouchedText.trim()
            if (baseTitle.isBlank() || author.isBlank() || time.isBlank()) return null
            return "${topic.nodeName.lowercase()}|$baseTitle|$author|$time"
        }

        existing.forEach { topic ->
            if (seenKeys.add(topic.topicKey)) {
                result.add(topic)
                val baseTitle = normalizeBaseTitle(topic.title)
                if (baseTitle.isNotBlank()) seenReTitles.add(baseTitle)
                contentFingerprint(topic)?.let { seenContentFingerprints.add(it) }
            }
        }

        incoming.forEach { topic ->
            if (isSubsequentPage && topic.isPinned) return@forEach
            if (!seenKeys.add(topic.topicKey)) return@forEach
            val isReplyRow = topic.title.trim().startsWith("Re:", ignoreCase = true) ||
                topic.title.trim().startsWith("Re：", ignoreCase = true)
            val baseTitle = normalizeBaseTitle(topic.title)
            if (isReplyRow && baseTitle.isNotBlank() && !seenReTitles.add(baseTitle)) {
                return@forEach
            }
            val fingerprint = contentFingerprint(topic)
            if (isSubsequentPage && fingerprint != null && !seenContentFingerprints.add(fingerprint)) {
                return@forEach
            }
            if (baseTitle.isNotBlank()) seenReTitles.add(baseTitle)
            if (fingerprint != null) seenContentFingerprints.add(fingerprint)
            result.add(topic)
        }
        return result
    }

    /**
     * In BYR nForum `table.board-list`, there are often TWO `title_11` columns:
     * 1) `评` (likes/votes, usually blank or 0)
     * 2) `回复` (actual reply count)
     * Detecting the `回复` header index dynamically avoids misreading `评` as reply count.
     */
    private fun findReplyColumnIndex(table: Element?): Int {
        val headers = table?.select("thead tr th")?.takeIf { it.isNotEmpty() }
            ?: table?.selectFirst("tr")?.select("th")
            ?: return -1
        headers.forEachIndexed { idx, th ->
            val label = th.text().trim()
            if (label.contains("回复") || label.contains("回帖") || label == "回") {
                return idx
            }
        }
        return -1
    }

    private fun extractRowReplyCount(row: Element, replyColIdx: Int): Int {
        if (replyColIdx >= 0) {
            val cellText = row.select("td").getOrNull(replyColIdx)?.text()?.trim().orEmpty()
            val parsed = cellText.toIntOrNull()
                ?: NUMBER_REGEX.find(cellText)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (parsed != null) return parsed
        }
        // Fallback when <thead> is missing: in BYR nForum `td.title_11`, `评` comes first and `回复` comes last.
        val title11Cells = row.select("td.title_11")
        val targetCell = title11Cells.lastOrNull()
        val text = targetCell?.text()?.trim().orEmpty()
        return text.toIntOrNull()
            ?: NUMBER_REGEX.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: 0
    }

    fun parseTopicDetail(
        boardName: String,
        topicId: Int,
        html: String,
        requestedPage: Int = 1,
        fallbackBoardTitle: String = ""
    ): TopicDetail? {
        if (html.isBlank() || isLoginRequired(html)) return null
        val doc = Jsoup.parse(html)
        val wraps = doc.select("div.a-wrap")
        if (wraps.isEmpty()) return null

        val rawHeaderTitle = doc.selectFirst(".b-head .n-left")?.text()
            ?.replace(Regex("""^(?:文章)?主题[:：]\s*"""), "")
            ?.trim()
            .orEmpty()

        val boardLink = doc.selectFirst("a[href*=/board/$boardName]")
            ?: doc.selectFirst(".t-head a[href*=/board/]")
            ?: doc.selectFirst(".b-head a[href*=/board/]")
        val boardTitle = resolveBoardTitle(
            boardName = boardName,
            rawTitle = boardLink?.text()?.trim().orEmpty().ifBlank { fallbackBoardTitle }
        )

        var totalPages = requestedPage
        var currentPage = requestedPage
        doc.select(".page-main a[href*=p=], .t-pre a[href*=p=], a.page-normal[href*=p=]").forEach { a ->
            val p = PAGE_PARAM_REGEX.find(a.attr("href"))?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (p != null && p > totalPages) totalPages = p
        }
        doc.selectFirst(".page-select a, .page-main .page-select")?.text()?.trim()?.toIntOrNull()?.let {
            currentPage = it
            if (it > totalPages) totalPages = it
        }
        val totalPostsCount = TOTAL_POSTS_REGEX.find(doc.selectFirst(".t-pre .page-pre, .t-pre")?.text().orEmpty())
            ?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (totalPostsCount != null && totalPostsCount > 10) {
            val estimatedPages = (totalPostsCount + 9) / 10
            if (estimatedPages > totalPages) totalPages = estimatedPages
        }

        val parsedPosts = wraps.mapIndexed { idx, wrap ->
            parseSinglePostWrap(wrap, idx, requestedPage, topicId)
        }

        val firstPost = parsedPosts.firstOrNull() ?: return null
        val isFirstMainPost = currentPage <= 1 || firstPost.floor == 0
        val opAuthor = if (isFirstMainPost) firstPost.author else ""

        val title = rawHeaderTitle.ifBlank { firstPost.subject }.ifBlank { "主题 #$topicId" }
        val mainPost = if (isFirstMainPost) firstPost else null

        val replyPosts = if (isFirstMainPost) parsedPosts.drop(1) else parsedPosts
        val replies = replyPosts.mapIndexed { idx, post ->
            val floor = when {
                post.floor > 0 -> post.floor
                currentPage <= 1 -> idx + 1
                else -> (currentPage - 1) * 10 + idx
            }
            TopicReply(
                id = post.articleId,
                floor = floor,
                author = post.author,
                avatarUrl = post.avatarUrl,
                contentHtml = post.contentHtml,
                contentPlain = post.contentPlain,
                images = post.images,
                timeText = post.timeText,
                likesCount = post.likesCount,
                isLiked = post.isLiked,
                isOp = opAuthor.isNotBlank() && post.author.equals(opAuthor, ignoreCase = true),
                mentionedUsers = post.mentionedUsers
            )
        }

        return TopicDetail(
            id = topicId,
            title = title,
            author = mainPost?.author ?: firstPost.author,
            avatarUrl = mainPost?.avatarUrl ?: firstPost.avatarUrl,
            nodeName = boardName,
            nodeTitle = boardTitle,
            createdText = mainPost?.timeText ?: firstPost.timeText,
            clicksText = if (totalPostsCount != null) "共 $totalPostsCount 贴" else "",
            contentHtml = mainPost?.contentHtml.orEmpty(),
            contentPlain = mainPost?.contentPlain.orEmpty(),
            contentImages = mainPost?.images.orEmpty(),
            replies = replies,
            currentPage = currentPage,
            totalPages = totalPages.coerceAtLeast(1),
            likesCount = mainPost?.likesCount ?: 0,
            isLiked = mainPost?.isLiked ?: false
        )
    }

    private data class ParsedPostBlock(
        val articleId: Long,
        val floor: Int,
        val author: String,
        val avatarUrl: String,
        val subject: String,
        val timeText: String,
        val contentHtml: String,
        val contentPlain: String,
        val images: List<String>,
        val likesCount: Int,
        val isLiked: Boolean,
        val mentionedUsers: List<String>
    )

    private fun parseSinglePostWrap(
        wrap: Element,
        indexInPage: Int,
        currentPage: Int,
        fallbackTopicId: Int
    ): ParsedPostBlock {
        val posText = wrap.selectFirst(".a-pos")?.text()?.trim().orEmpty()
        val floor = when {
            posText.contains("楼主") -> 0
            posText.contains("沙发") -> 1
            posText.contains("板凳") -> 2
            posText.contains("地板") -> 3
            else -> FLOOR_NUM_REGEX.find(posText)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: if (currentPage <= 1) indexInPage else (currentPage - 1) * 10 + indexInPage
        }

        val articleId = extractArticleId(wrap)
            ?: if (floor == 0) fallbackTopicId.toLong() else (fallbackTopicId.toLong() * 1000L + floor)

        val author = wrap.selectFirst(".a-u-name a")?.text()?.trim()
            ?: wrap.selectFirst(".a-u-name")?.text()?.trim()
            ?: ""

        val avatarUrl = normalizeUrl(
            wrap.selectFirst(".a-u-img img")?.attr("src")
                ?: wrap.selectFirst(".a-u-img img")?.attr("data-src")
        )

        val likeEl = wrap.selectFirst(".a-func-like, a[href*=voteup], a[href*=like], .like_num")
        val likeText = likeEl?.text().orEmpty() + " " + wrap.selectFirst(".like_num, .a-like-num")?.text().orEmpty()
        val likesCount = NUMBER_REGEX.find(likeText)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val isLiked = likeEl?.hasClass("liked") == true || likeEl?.hasClass("voted") == true

        val contentEl = wrap.selectFirst(".a-content-wrap") ?: wrap.selectFirst(".a-content")
        val rawHtml = contentEl?.html().orEmpty()
        val images = buildList {
            if (contentEl != null) {
                addAll(extractImages(contentEl))
            }
            wrap.select(".a-att, .a-attachment, .att-list").forEach { attEl ->
                if (contentEl == null || !contentEl.allElements.contains(attEl)) {
                    addAll(extractImages(attEl))
                }
            }
        }.distinct()
        val rawText = contentEl?.let { extractFormattedText(it) }.orEmpty()

        val cleaned = cleanByrPostText(rawText)
        val mentions = extractMentions(cleaned.body, author)

        return ParsedPostBlock(
            articleId = articleId,
            floor = floor,
            author = author,
            avatarUrl = avatarUrl,
            subject = cleaned.subject,
            timeText = cleaned.timeText,
            contentHtml = rawHtml,
            contentPlain = cleaned.body,
            images = images,
            likesCount = likesCount,
            isLiked = isLiked,
            mentionedUsers = mentions
        )
    }

    private fun extractArticleId(wrap: Element): Long? {
        val idAttr = wrap.id()
        if (idAttr.isNotBlank()) {
            NUMBER_REGEX.find(idAttr)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return it }
        }
        val replyOrLikeLink = wrap.select(".a-func a[href], a.a-post[href], a[href*=ajax_voteup], a[href*=/post/]")
            .firstNotNullOfOrNull { a ->
                Regex("""/(\d+)(?:\.json|\?|$)""").find(a.attr("href"))?.groupValues?.getOrNull(1)?.toLongOrNull()
            }
        if (replyOrLikeLink != null) return replyOrLikeLink
        val anchorId = wrap.selectFirst("a[name^=a]")?.attr("name")
        if (!anchorId.isNullOrBlank()) {
            NUMBER_REGEX.find(anchorId)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return it }
        }
        return null
    }

    internal data class CleanedByrText(
        val subject: String,
        val timeText: String,
        val body: String
    )

    internal fun cleanByrPostText(raw: String): CleanedByrText {
        if (raw.isBlank()) return CleanedByrText("", "", "")
        val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
        val lines = normalized.split("\n")

        var subject = ""
        var timeText = ""
        val bodyLines = mutableListOf<String>()
        var headerPhase = true

        for (i in lines.indices) {
            val line = lines[i]
            val trimmed = line.trim()

            if (headerPhase && i < 6) {
                if (trimmed.startsWith("发信人:")) continue
                if (trimmed.startsWith("标  题:") || trimmed.startsWith("标 题:") || trimmed.startsWith("标题:")) {
                    subject = trimmed.substringAfter(":").trim()
                    continue
                }
                if (trimmed.startsWith("发信站:")) {
                    timeText = formatByrStationTime(POST_TIME_REGEX.find(trimmed)?.groupValues?.getOrNull(1).orEmpty())
                    headerPhase = false
                    continue
                }
                if (trimmed.isEmpty()) continue
                headerPhase = false
            }

            // Stop at BBS signature separator "--" or BYR source footer
            if (trimmed == "--" || trimmed.startsWith("※ 来源:") || trimmed.startsWith("※ 来源：")) {
                break
            }
            if (trimmed.startsWith("※ 修改:") || trimmed.startsWith("※ 修改：")) {
                continue
            }
            if (trimmed.startsWith("FROM ") && i >= lines.size - 3) {
                continue
            }
            bodyLines.add(line)
        }

        val cleanedBody = bodyLines.joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()

        return CleanedByrText(
            subject = subject,
            timeText = timeText,
            body = cleanedBody
        )
    }

    private fun extractMentions(text: String, selfAuthor: String): List<String> {
        val result = LinkedHashSet<String>()
        QUOTE_AUTHOR_REGEX.findAll(text).forEach { m ->
            val u = m.groupValues[1].trim()
            if (u.isNotBlank() && !u.equals(selfAuthor, ignoreCase = true)) {
                result.add(u)
            }
        }
        MENTION_REGEX.findAll(text).forEach { m ->
            val u = m.groupValues[1].trim()
            if (u.isNotBlank() && !u.equals(selfAuthor, ignoreCase = true)) {
                result.add(u)
            }
        }
        return result.toList()
    }

    fun parseSectionBoards(html: String, sectionName: String): List<ByrBoard> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html)
        val seen = HashSet<String>()
        val boards = mutableListOf<ByrBoard>()

        doc.select("table.board-list tbody tr").forEach { row ->
            val boardLink = row.selectFirst("td.title_1 a[href*=/board/]") ?: return@forEach
            val match = BOARD_URL_REGEX.find(boardLink.attr("href")) ?: return@forEach
            val name = match.groupValues[1].trim()
            if (name.isBlank() || !seen.add(name.lowercase())) return@forEach

            val title = boardLink.text().trim().ifBlank { resolveBoardTitle(name) }
            val moderator = row.selectFirst("td.title_2")?.text()?.trim().orEmpty()
            val headerDesc = if (moderator.isNotBlank() && moderator != "诚征版主中") {
                "版主: $moderator"
            } else {
                ""
            }
            val topicsCount = row.selectFirst("td.title_6, td.title_5, td.title_4")
                ?.text()?.trim()?.toIntOrNull() ?: 0

            boards.add(
                ByrBoard(
                    id = name.hashCode(),
                    name = name,
                    title = title,
                    header = headerDesc,
                    topics = topicsCount,
                    category = sectionName
                )
            )
        }
        return boards
    }

    fun parseMemberProfileJson(username: String, body: String): MemberProfile? {
        val trimmed = body.trim()
        if (!trimmed.startsWith("{")) return null
        val obj = runCatching { json.parseToJsonElement(trimmed).jsonObject }.getOrNull() ?: return null
        val id = obj.stringField("id").ifBlank { username }
        if (obj.intField("ajax_st") == 0) return null

        val nickname = obj.stringField("user_name")
        val level = obj.stringField("level")
        val life = obj.intField("life") ?: 0
        val postCount = obj.intField("post_count") ?: 0
        val score = obj.intField("score") ?: 0
        val astro = obj.stringField("astro")
        val genderRaw = obj.stringField("gender").lowercase()
        val gender = when (genderRaw) {
            "m" -> "男"
            "f" -> "女"
            else -> ""
        }
        val isOnline = obj.boolField("is_online") ?: false
        val lastLoginSec = obj.longField("last_login_time") ?: 0L
        val lastLoginText = if (lastLoginSec > 0L) {
            "最近登录 " + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(lastLoginSec * 1000L))
        } else {
            ""
        }
        val homePage = obj.stringField("home_page")
        val lastIp = obj.stringField("last_login_ip")

        return MemberProfile(
            username = id,
            nickname = nickname,
            avatarUrl = normalizeUrl(obj.stringField("face_url")),
            level = level.ifBlank { "北邮人用户" },
            lastLoginText = lastLoginText,
            website = homePage.takeIf { it.startsWith("http") }.orEmpty(),
            lastLoginIp = lastIp.takeIf { it.isNotBlank() }?.let { "IP $it" }.orEmpty(),
            astro = astro,
            gender = gender,
            life = life,
            postCount = postCount,
            score = score,
            isOnline = isOnline
        )
    }

    fun parseFavoriteBoardsJson(body: String): List<ByrBoard> {
        val trimmed = body.trim()
        if (!trimmed.startsWith("[") && !trimmed.startsWith("{")) return emptyList()
        val root = runCatching { json.parseToJsonElement(trimmed) }.getOrNull() ?: return emptyList()
        val result = mutableListOf<ByrBoard>()
        fun collect(elem: JsonElement) {
            when (elem) {
                is JsonObject -> {
                    val url = elem.stringField("url")
                    val rawText = elem.stringField("t")
                        .ifBlank { elem.stringField("text") }
                        .ifBlank { elem.stringField("title") }
                    val boardMatch = BOARD_URL_REGEX.find(url)
                        ?: BOARD_URL_REGEX.find(rawText)
                        ?: elem.stringField("href").let { BOARD_URL_REGEX.find(it) }

                    if (boardMatch != null) {
                        val name = boardMatch.groupValues[1]
                        val parsedDoc = Jsoup.parseBodyFragment(rawText)
                        val linkTitle = parsedDoc.selectFirst("a")?.text()?.trim().orEmpty()
                        val cleanTitle = linkTitle.ifBlank { parsedDoc.text().trim() }
                            .substringBefore("(")
                            .trim()
                        result.add(
                            ByrBoard(
                                id = name.hashCode(),
                                name = name,
                                title = resolveBoardTitle(name, cleanTitle),
                                category = "收藏版块"
                            )
                        )
                    } else {
                        val apiName = elem.stringField("name").ifBlank { elem.stringField("bname") }
                        val apiDesc = elem.stringField("description").ifBlank { elem.stringField("desc") }
                        val isBoardFlag = elem.boolField("is_board")
                        if (apiName.isNotBlank() &&
                            apiName.matches(Regex("""[A-Za-z0-9_.\-]{2,40}""")) &&
                            (isBoardFlag == true || apiDesc.isNotBlank()) &&
                            !apiName.startsWith("list-fav")
                        ) {
                            result.add(
                                ByrBoard(
                                    id = apiName.hashCode(),
                                    name = apiName,
                                    title = resolveBoardTitle(apiName, apiDesc),
                                    category = "收藏版块"
                                )
                            )
                        }
                    }

                    listOf("children", "board", "boards", "data", "items", "list", "favorite", "sub_favorite")
                        .forEach { key -> elem[key]?.let { collect(it) } }
                }
                else -> {
                    runCatching { elem.jsonArray }.getOrNull()?.forEach { collect(it) }
                }
            }
        }
        collect(root)
        return result.distinctBy { it.name.lowercase() }
    }

    fun extractFavoriteFolderIds(body: String): List<Int> {
        val trimmed = body.trim()
        if (!trimmed.startsWith("[") && !trimmed.startsWith("{")) return emptyList()
        val root = runCatching { json.parseToJsonElement(trimmed) }.getOrNull() ?: return emptyList()
        val folderIds = LinkedHashSet<Int>()
        fun walk(elem: JsonElement) {
            when (elem) {
                is JsonObject -> {
                    val idStr = elem.stringField("id")
                    val textStr = elem.stringField("t").ifBlank { elem.stringField("text") }
                    val urlStr = elem.stringField("url")
                    val isFolder = elem.boolField("hasChildren") == true ||
                        textStr.contains("/fav/") ||
                        idStr.startsWith("list-fav-")
                    if (isFolder) {
                        val candidate = FAV_FOLDER_REGEX.find(idStr)?.groupValues?.getOrNull(1)
                            ?: FAV_FOLDER_REGEX.find(urlStr)?.groupValues?.getOrNull(1)
                            ?: FAV_FOLDER_REGEX.find(textStr)?.groupValues?.getOrNull(1)
                        candidate?.toIntOrNull()?.takeIf { it > 0 }?.let { folderIds.add(it) }
                    }
                    elem["children"]?.let { walk(it) }
                    elem["data"]?.let { walk(it) }
                }
                else -> {
                    runCatching { elem.jsonArray }.getOrNull()?.forEach { walk(it) }
                }
            }
        }
        walk(root)
        return folderIds.toList()
    }

    fun parseFavoriteBoardsHtml(html: String): List<ByrBoard> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html)
        val scope = doc.selectFirst(".b-content, #body, #m_main, main") ?: doc.body()
        val seen = HashSet<String>()
        val result = mutableListOf<ByrBoard>()

        scope.select("a[href*=/board/]").forEach { a ->
            val match = BOARD_URL_REGEX.find(a.attr("href")) ?: return@forEach
            val name = match.groupValues[1].trim()
            if (name.isBlank() || !seen.add(name.lowercase())) return@forEach
            val rawTitle = a.text().trim()
                .ifBlank { a.attr("title").trim() }
                .substringBefore("(")
                .trim()
            result.add(
                ByrBoard(
                    id = name.hashCode(),
                    name = name,
                    title = resolveBoardTitle(name, rawTitle),
                    category = "收藏版块"
                )
            )
        }
        return result
    }

    fun parseCollectedTopics(
        body: String,
        page: Int = 1
    ): PagedResult<TopicSummary> {
        val trimmed = body.trim()
        if (trimmed.isBlank()) return PagedResult(emptyList(), page, false)
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            return parseCollectedTopicsJson(trimmed, page)
        }

        val doc = Jsoup.parse(body)
        val scope = doc.selectFirst(".b-content, #body, #m_main, main") ?: doc.body()
        val items = mutableListOf<TopicSummary>()
        val seen = HashSet<String>()

        fun tryExtractFromContainer(container: Element) {
            val linkInfo = findArticleLink(container) ?: return
            val (boardName, topicId, linkEl) = linkInfo
            val key = "$boardName:$topicId".lowercase()
            if (!seen.add(key)) return

            val title = linkEl.text().trim()
                .ifBlank { linkEl.attr("title").trim() }
                .ifBlank { "主题 #$topicId" }
            if (title.all { it.isDigit() }) return

            val boardLink = container.selectFirst("a[href*=/board/]")
            val boardTitle = resolveBoardTitle(
                boardName = boardName,
                rawTitle = boardLink?.text()?.trim()?.trim('[', ']', '【', '】').orEmpty()
            )
            val author = container.selectFirst("a[href*=/user/query/]")?.text()?.trim().orEmpty()
            val timeText = extractRowTimeText(container, excludeTexts = setOf(title, author, boardTitle))

            items.add(
                TopicSummary(
                    id = topicId,
                    title = title,
                    author = author,
                    avatarUrl = "",
                    nodeName = boardName,
                    nodeTitle = boardTitle,
                    replyCount = -1,
                    lastTouchedText = timeText
                )
            )
        }

        scope.select("table tr").forEach { tr ->
            if (tr.select("td").isNotEmpty()) {
                tryExtractFromContainer(tr)
            }
        }
        if (items.isEmpty()) {
            scope.select("ul li, ol li, .list > div, .m-list > div").forEach { el ->
                tryExtractFromContainer(el)
            }
        }
        if (items.isEmpty()) {
            scope.select("a[href*=/article/]").forEach { a ->
                val match = ARTICLE_URL_REGEX.find(a.attr("href")) ?: return@forEach
                val boardName = match.groupValues[1]
                val topicId = match.groupValues[2].toIntOrNull() ?: return@forEach
                val key = "$boardName:$topicId".lowercase()
                if (!seen.add(key)) return@forEach
                val title = a.text().trim().ifBlank { a.attr("title").trim() }
                if (title.isBlank() || title.all { it.isDigit() }) return@forEach
                items.add(
                    TopicSummary(
                        id = topicId,
                        title = title,
                        author = "",
                        avatarUrl = "",
                        nodeName = boardName,
                        nodeTitle = resolveBoardTitle(boardName),
                        replyCount = -1
                    )
                )
            }
        }

        return PagedResult(
            items = items,
            page = page,
            hasNextPage = detectHasNextPage(doc, page)
        )
    }

    private fun parseCollectedTopicsJson(body: String, page: Int): PagedResult<TopicSummary> {
        val root = runCatching { json.parseToJsonElement(body) }.getOrNull()
            ?: return PagedResult(emptyList(), page, false)
        val obj = root as? JsonObject
        val array = when {
            obj == null -> runCatching { root.jsonArray }.getOrNull()
            else -> listOf("article", "articles", "collection", "collections", "data", "items", "list")
                .firstNotNullOfOrNull { key ->
                    val el = obj[key]
                    runCatching { el?.jsonArray }.getOrNull()
                        ?: (el as? JsonObject)?.let { inner ->
                            listOf("article", "articles", "items", "list").firstNotNullOfOrNull { k ->
                                runCatching { inner[k]?.jsonArray }.getOrNull()
                            }
                        }
                }
        } ?: return PagedResult(emptyList(), page, false)

        val seen = HashSet<String>()
        val items = mutableListOf<TopicSummary>()
        array.forEach { elem ->
            val itemObj = elem as? JsonObject ?: return@forEach
            val boardName = itemObj.stringField("board_name")
                .ifBlank { itemObj.stringField("bname") }
                .ifBlank { itemObj.stringField("board") }
                .ifBlank {
                    ARTICLE_URL_REGEX.find(itemObj.stringField("url"))?.groupValues?.getOrNull(1).orEmpty()
                }
            val topicId = itemObj.intField("gid")
                ?: itemObj.intField("group_id")
                ?: itemObj.intField("id")
                ?: itemObj.intField("aid")
                ?: ARTICLE_URL_REGEX.find(itemObj.stringField("url"))?.groupValues?.getOrNull(2)?.toIntOrNull()
                ?: return@forEach
            if (boardName.isBlank()) return@forEach
            if (!seen.add("$boardName:$topicId".lowercase())) return@forEach

            val title = itemObj.stringField("title")
                .ifBlank { itemObj.stringField("subject") }
                .ifBlank { "主题 #$topicId" }
            val author = extractJsonUsername(itemObj)
            val timeText = extractJsonTimeText(itemObj)
            val replyCount = itemObj.intField("reply_count")
                ?: itemObj.intField("replyCount")
                ?: -1
            items.add(
                TopicSummary(
                    id = topicId,
                    title = title,
                    author = author,
                    avatarUrl = "",
                    nodeName = boardName,
                    nodeTitle = resolveBoardTitle(boardName, itemObj.stringField("board_title")),
                    replyCount = replyCount,
                    lastTouchedText = timeText
                )
            )
        }
        return PagedResult(
            items = items,
            page = page,
            hasNextPage = detectJsonHasNextPage(obj, page)
        )
    }

    fun extractCanonicalArticleTarget(
        body: String,
        finalUrl: String = "",
        fallbackBoard: String = ""
    ): Pair<String, Int>? {
        THREAD_ONLY_ARTICLE_URL_REGEX.find(finalUrl)?.let { m ->
            val b = m.groupValues[1]
            val id = m.groupValues[2].toIntOrNull()
            if (b.isNotBlank() && id != null && id > 0) return b to id
        }
        val doc = Jsoup.parse(body)
        // Prefer explicit "同主题阅读" thread link on nForum single-post pages
        doc.select("a[href*=/article/]").firstOrNull { a ->
            val txt = a.text().trim()
            txt.contains("同主题") || txt.contains("原帖") || txt.contains("主题阅读")
        }?.let { a ->
            val href = a.attr("href")
            THREAD_ONLY_ARTICLE_URL_REGEX.find(href)?.let { m ->
                val b = m.groupValues[1]
                val id = m.groupValues[2].toIntOrNull()
                if (b.isNotBlank() && id != null && id > 0) return b to id
            }
        }
        // Fallback: any non-single /article/{board}/{id} link matching fallbackBoard (or any board)
        val candidates = doc.select("a[href*=/article/]").mapNotNull { a ->
            val href = a.attr("href")
            if (href.contains("/single/")) return@mapNotNull null
            val m = ARTICLE_URL_REGEX.find(href) ?: return@mapNotNull null
            val b = m.groupValues[1]
            val id = m.groupValues[2].toIntOrNull() ?: return@mapNotNull null
            if (b.isNotBlank() && id > 0) b to id else null
        }
        if (fallbackBoard.isNotBlank()) {
            candidates.firstOrNull { it.first.equals(fallbackBoard, ignoreCase = true) }?.let { return it }
        }
        candidates.firstOrNull()?.let { return it }

        ARTICLE_URL_REGEX.find(finalUrl)?.let { m ->
            val b = m.groupValues[1]
            val id = m.groupValues[2].toIntOrNull()
            if (b.isNotBlank() && id != null && id > 0) return b to id
        }
        return null
    }

    fun parseReferList(
        html: String,
        type: String,
        page: Int = 1
    ): PagedResult<ByrReferItem> {
        val trimmed = html.trim()
        if (trimmed.isBlank()) return PagedResult(emptyList(), page, false)
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            return parseReferListJson(trimmed, type, page)
        }

        val doc = Jsoup.parse(html)
        // Do NOT use selectFirst(".b-content") because nForum AJAX fragments often have
        // multiple sibling .b-content divs (e.g. tab/status bar first, table second).
        val scope = doc.selectFirst("#body, #m_main, main") ?: doc.body()
        val items = mutableListOf<ByrReferItem>()
        val seen = HashSet<String>()

        fun tryParseContainer(row: Element, rowIdx: Int) {
            val linkInfo = findArticleLink(row)
            val referReadLink = if (linkInfo == null) findReferReadLink(row) else null
            val boardLink = row.selectFirst("a[href*=/board/]")
            val boardFromLink = boardLink?.attr("href")?.let { BOARD_URL_REGEX.find(it)?.groupValues?.getOrNull(1) }.orEmpty()

            val boardName: String
            val topicId: Int
            val title: String
            val readUrl: String

            if (linkInfo != null) {
                boardName = linkInfo.first
                topicId = linkInfo.second
                title = linkInfo.third.text().trim()
                    .ifBlank { linkInfo.third.attr("title").trim() }
                    .ifBlank { "主题 #$topicId" }
                readUrl = linkInfo.third.attr("_href")
                    .ifBlank { linkInfo.third.attr("href") }
                    .trim()
            } else if (referReadLink != null) {
                boardName = boardFromLink
                    .ifBlank { row.attr("data-board") }
                    .ifBlank { row.attr("_board") }
                topicId = row.attr("data-gid")
                    .ifBlank { row.attr("data-aid") }
                    .ifBlank { row.attr("data-id") }
                    .toIntOrNull() ?: 0
                title = referReadLink.text().trim()
                    .ifBlank { referReadLink.attr("title").trim() }
                readUrl = referReadLink.attr("href").trim()
                if (title.isBlank() || isIgnoredNavText(title)) return
            } else {
                val dataBoard = row.attr("data-board").ifBlank { row.attr("_board") }.ifBlank { boardFromLink }
                val dataId = row.attr("data-gid").ifBlank { row.attr("data-aid") }.ifBlank { row.attr("data-id") }.toIntOrNull()
                if (dataBoard.isBlank() || dataId == null) return
                boardName = dataBoard
                topicId = dataId
                title = row.selectFirst("a")?.text()?.trim().orEmpty().ifBlank { "主题 #$topicId" }
                readUrl = ""
            }

            if (isIgnoredNavText(title)) return

            val index = extractReferIndex(row)
            val dedupKey = when {
                index >= 0 -> "$type:$index"
                topicId > 0 -> "$type:$boardName:$topicId:$rowIdx"
                else -> "$type:$readUrl:$title"
            }
            if (!seen.add(dedupKey)) return

            val boardTitle = if (boardName.isNotBlank()) {
                resolveBoardTitle(
                    boardName = boardName,
                    rawTitle = boardLink?.text()?.trim()?.trim('[', ']', '【', '】').orEmpty()
                )
            } else {
                boardLink?.text()?.trim()?.trim('[', ']', '【', '】').orEmpty()
            }
            val fromUser = row.selectFirst("a[href*=/user/query/]")?.text()?.trim().orEmpty()
            val timeText = extractRowTimeText(row, excludeTexts = setOf(title, fromUser, boardTitle))
            val isUnread = isRowUnread(row)

            items.add(
                ByrReferItem(
                    index = index,
                    type = type,
                    boardName = boardName,
                    boardTitle = boardTitle,
                    topicId = topicId,
                    title = title,
                    fromUser = fromUser,
                    timeText = timeText,
                    isUnread = isUnread,
                    readUrl = readUrl
                )
            )
        }

        // Broadly scan ALL table rows across all .b-content blocks
        scope.select("table tr").forEachIndexed { idx, row ->
            if (row.select("td").isNotEmpty()) {
                tryParseContainer(row, idx)
            }
        }

        // Fallback: mobile ul.list / div list layouts
        if (items.isEmpty()) {
            scope.select("ul li, ol li, div.refer-item, div.m-item, div.list-item").forEachIndexed { idx, el ->
                tryParseContainer(el, idx)
            }
        }

        // Last-resort fallback: direct article or refer-read links inside main content
        if (items.isEmpty()) {
            scope.select("a[href*=/article/], a[_href*=/article/], a[href*=/refer/]").forEachIndexed { idx, a ->
                val href = a.attr("_href").ifBlank { a.attr("href") }
                val articleMatch = ARTICLE_URL_REGEX.find(href)
                val referReadMatch = if (articleMatch == null) REFER_READ_URL_REGEX.find(href) else null
                if (articleMatch == null && referReadMatch == null) return@forEachIndexed
                if (href.contains("/delete", ignoreCase = true) || href.contains("all", ignoreCase = true)) {
                    return@forEachIndexed
                }

                val title = a.text().trim().ifBlank { a.attr("title").trim() }
                if (title.isBlank() || title.all { it.isDigit() } || isIgnoredNavText(title)) return@forEachIndexed

                val parent = a.parent()
                val boardName = articleMatch?.groupValues?.getOrNull(1).orEmpty()
                    .ifBlank {
                        parent?.selectFirst("a[href*=/board/]")?.attr("href")
                            ?.let { BOARD_URL_REGEX.find(it)?.groupValues?.getOrNull(1) }
                            .orEmpty()
                    }
                val topicId = articleMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
                val index = parent?.let { extractReferIndex(it) }?.takeIf { it >= 0 }
                    ?: REFER_INDEX_REGEX.find(a.attr("href"))?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: -1
                val dedupKey = if (index >= 0) "$type:$index" else "$type:$boardName:$topicId:$idx:$title"
                if (!seen.add(dedupKey)) return@forEachIndexed

                items.add(
                    ByrReferItem(
                        index = index,
                        type = type,
                        boardName = boardName,
                        boardTitle = if (boardName.isNotBlank()) resolveBoardTitle(boardName) else "",
                        topicId = topicId,
                        title = title,
                        fromUser = parent?.selectFirst("a[href*=/user/query/]")?.text()?.trim().orEmpty(),
                        timeText = parent?.let { extractRowTimeText(it, setOf(title)) }.orEmpty(),
                        isUnread = isRowUnread(a) || (parent != null && isRowUnread(parent)),
                        readUrl = a.attr("href").trim()
                    )
                )
            }
        }

        return PagedResult(
            items = items,
            page = page,
            hasNextPage = detectHasNextPage(doc, page)
        )
    }

    private fun parseReferListJson(body: String, type: String, page: Int): PagedResult<ByrReferItem> {
        val root = runCatching { json.parseToJsonElement(body) }.getOrNull()
            ?: return PagedResult(emptyList(), page, false)
        val obj = root as? JsonObject

        // Some nForum .json endpoints wrap HTML inside {"content":"<table>..."} or {"html":"..."}
        if (obj != null) {
            val wrappedHtml = obj.stringField("content").ifBlank { obj.stringField("html") }
            if (wrappedHtml.contains("<")) {
                return parseReferList(wrappedHtml, type = type, page = page)
            }
        }

        val array = when {
            obj == null -> runCatching { root.jsonArray }.getOrNull()
            else -> listOf("article", "articles", "refer", "refers", "data", "items", "list", "rows")
                .firstNotNullOfOrNull { key ->
                    val el = obj[key]
                    runCatching { el?.jsonArray }.getOrNull()
                        ?: (el as? JsonObject)?.let { inner ->
                            listOf("article", "articles", "refer", "refers", "items", "list", "rows").firstNotNullOfOrNull { k ->
                                runCatching { inner[k]?.jsonArray }.getOrNull()
                            }
                        }
                }
        } ?: return PagedResult(emptyList(), page, false)

        val items = mutableListOf<ByrReferItem>()
        array.forEach { elem ->
            val itemObj = elem as? JsonObject ?: return@forEach
            val boardName = itemObj.stringField("board_name")
                .ifBlank { itemObj.stringField("boardName") }
                .ifBlank { itemObj.stringField("bname") }
                .ifBlank { itemObj.stringField("board") }
                .ifBlank {
                    ARTICLE_URL_REGEX.find(itemObj.stringField("url"))?.groupValues?.getOrNull(1).orEmpty()
                }
            val topicId = itemObj.intField("group_id")
                ?: itemObj.intField("groupId")
                ?: itemObj.intField("gid")
                ?: itemObj.intField("id")
                ?: itemObj.intField("aid")
                ?: itemObj.intField("article_id")
                ?: itemObj.intField("articleId")
                ?: ARTICLE_URL_REGEX.find(itemObj.stringField("url"))?.groupValues?.getOrNull(2)?.toIntOrNull()
                ?: return@forEach
            if (boardName.isBlank()) return@forEach

            val index = itemObj.intField("index") ?: -1
            val title = itemObj.stringField("title")
                .ifBlank { itemObj.stringField("subject") }
                .ifBlank { "主题 #$topicId" }
            val fromUser = extractJsonUsername(itemObj)
            val timeText = extractJsonTimeText(itemObj)
            val isRead = itemObj.boolField("is_read")
                ?: itemObj.boolField("isRead")
                ?: itemObj.boolField("read")
                ?: (itemObj.intField("is_read") == 1)

            items.add(
                ByrReferItem(
                    index = index,
                    type = type,
                    boardName = boardName,
                    boardTitle = resolveBoardTitle(boardName, itemObj.stringField("board_title")),
                    topicId = topicId,
                    title = title,
                    fromUser = fromUser,
                    timeText = timeText,
                    isUnread = !isRead,
                    readUrl = itemObj.stringField("url")
                )
            )
        }
        return PagedResult(
            items = items,
            page = page,
            hasNextPage = detectJsonHasNextPage(obj, page)
        )
    }

    fun parseMailInbox(
        html: String,
        page: Int = 1
    ): PagedResult<ByrMailItem> {
        val trimmed = html.trim()
        if (trimmed.isBlank()) return PagedResult(emptyList(), page, false)
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            return parseMailInboxJson(trimmed, page)
        }

        val doc = Jsoup.parse(html)
        // Scan #body / #m_main / main or full doc.body() so multiple sibling .b-content blocks are all included
        val scope = doc.selectFirst("#body, #m_main, main") ?: doc.body()
        val items = mutableListOf<ByrMailItem>()
        val seen = HashSet<Int>()

        fun tryParseMailContainer(row: Element) {
            val linkInfo = findMailLink(row)
            val mailIndex: Int
            val title: String
            if (linkInfo != null) {
                mailIndex = linkInfo.first
                title = linkInfo.second.text().trim()
                    .ifBlank { linkInfo.second.attr("title").trim() }
                    .ifBlank { "(无主题)" }
            } else {
                // Fallback for nForum rows where mail index is only on checkbox (name="m_123") or row attributes
                val fallbackIdx = extractMailRowIndexFallback(row) ?: return
                val titleLink = row.selectFirst("td.title_3 a, a.mail-select, a.m-read, a.title")
                    ?: row.select("a").firstOrNull { a ->
                        val h = a.attr("href")
                        val t = a.text().trim()
                        t.isNotBlank() && !h.contains("/user/query/") && !isIgnoredNavText(t)
                    }
                    ?: return
                mailIndex = fallbackIdx
                title = titleLink.text().trim().ifBlank { titleLink.attr("title").trim() }
            }

            if (title.isBlank() || isIgnoredNavText(title)) return
            if (!seen.add(mailIndex)) return

            val sender = row.selectFirst("a[href*=/user/query/]")?.text()?.trim()
                ?: row.selectFirst("td.title_2, td.col-sender")?.text()?.trim().orEmpty()
            val timeText = extractRowTimeText(row, excludeTexts = setOf(title, sender))
            val isUnread = isRowUnread(row)

            items.add(
                ByrMailItem(
                    index = mailIndex,
                    title = title,
                    sender = sender,
                    timeText = timeText,
                    isUnread = isUnread
                )
            )
        }

        scope.select("table tr").forEach { row ->
            if (row.select("td").isNotEmpty()) {
                tryParseMailContainer(row)
            }
        }

        if (items.isEmpty()) {
            scope.select("ul li, ol li, div.mail-item, div.m-item, div.list-item").forEach { el ->
                tryParseMailContainer(el)
            }
        }

        if (items.isEmpty()) {
            scope.select("a[href*=/mail/], a[_href*=/mail/]").forEach { a ->
                val href = a.attr("_href").ifBlank { a.attr("href") }
                if (isMailActionUrl(href)) return@forEach
                val match = MAIL_URL_REGEX.find(href) ?: MAIL_QUERY_INDEX_REGEX.find(href) ?: return@forEach
                val mailIndex = match.groupValues[1].toIntOrNull() ?: return@forEach
                val title = a.text().trim().ifBlank { a.attr("title").trim() }
                if (title.isBlank() || isIgnoredNavText(title)) return@forEach
                if (!seen.add(mailIndex)) return@forEach
                val parent = a.parent()
                items.add(
                    ByrMailItem(
                        index = mailIndex,
                        title = title,
                        sender = parent?.selectFirst("a[href*=/user/query/]")?.text()?.trim().orEmpty(),
                        timeText = parent?.let { extractRowTimeText(it, setOf(title)) }.orEmpty(),
                        isUnread = isRowUnread(a) || (parent != null && isRowUnread(parent))
                    )
                )
            }
        }

        return PagedResult(
            items = items,
            page = page,
            hasNextPage = detectHasNextPage(doc, page)
        )
    }

    private fun parseMailInboxJson(body: String, page: Int): PagedResult<ByrMailItem> {
        val root = runCatching { json.parseToJsonElement(body) }.getOrNull()
            ?: return PagedResult(emptyList(), page, false)
        val obj = root as? JsonObject

        if (obj != null) {
            val wrappedHtml = obj.stringField("content").ifBlank { obj.stringField("html") }
            if (wrappedHtml.contains("<")) {
                return parseMailInbox(wrappedHtml, page = page)
            }
        }

        val array = when {
            obj == null -> runCatching { root.jsonArray }.getOrNull()
            else -> listOf("mail", "mails", "inbox", "data", "items", "list", "rows")
                .firstNotNullOfOrNull { key ->
                    val el = obj[key]
                    runCatching { el?.jsonArray }.getOrNull()
                        ?: (el as? JsonObject)?.let { inner ->
                            listOf("mail", "mails", "inbox", "items", "list", "rows").firstNotNullOfOrNull { k ->
                                runCatching { inner[k]?.jsonArray }.getOrNull()
                            }
                        }
                }
        } ?: return PagedResult(emptyList(), page, false)

        val seen = HashSet<Int>()
        val items = mutableListOf<ByrMailItem>()
        array.forEach { elem ->
            val itemObj = elem as? JsonObject ?: return@forEach
            val mailIndex = itemObj.intField("index")
                ?: itemObj.intField("num")
                ?: itemObj.intField("id")
                ?: itemObj.intField("mail_id")
                ?: itemObj.intField("mailId")
                ?: return@forEach
            if (!seen.add(mailIndex)) return@forEach
            val title = itemObj.stringField("title")
                .ifBlank { itemObj.stringField("subject") }
                .ifBlank { "(无主题)" }
            val sender = extractJsonUsername(itemObj)
            val timeText = extractJsonTimeText(itemObj)
            val isRead = itemObj.boolField("is_read")
                ?: itemObj.boolField("isRead")
                ?: itemObj.boolField("read")
                ?: (itemObj.intField("is_read") == 1)
            items.add(
                ByrMailItem(
                    index = mailIndex,
                    title = title,
                    sender = sender,
                    timeText = timeText,
                    isUnread = !isRead
                )
            )
        }
        return PagedResult(
            items = items,
            page = page,
            hasNextPage = detectJsonHasNextPage(obj, page)
        )
    }

    fun parseMailDetail(
        html: String,
        index: Int,
        fallbackTitle: String = "",
        fallbackSender: String = "",
        fallbackTime: String = ""
    ): ByrMailDetail? {
        val trimmed = html.trim()
        if (trimmed.isBlank() || isLoginRequired(trimmed)) return null
        if (trimmed.startsWith("{")) {
            val obj = runCatching { json.parseToJsonElement(trimmed).jsonObject }.getOrNull()
            if (obj != null && obj.intField("ajax_st") != 0) {
                val target = (obj["data"] as? JsonObject) ?: obj
                val contentRaw = target.stringField("content")
                if (contentRaw.isNotBlank()) {
                    if (contentRaw.contains("<div") || contentRaw.contains("<table") || contentRaw.contains("<p")) {
                        parseMailDetail(contentRaw, index, fallbackTitle, fallbackSender, fallbackTime)?.let { return it }
                    }
                    val cleaned = cleanByrPostText(contentRaw)
                    val title = target.stringField("title").ifBlank { cleaned.subject }.ifBlank { fallbackTitle }.ifBlank { "站内信 #$index" }
                    val sender = extractJsonUsername(target).ifBlank { fallbackSender }
                    val timeText = extractJsonTimeText(target).ifBlank { cleaned.timeText }.ifBlank { fallbackTime }
                    return ByrMailDetail(
                        index = index,
                        title = title,
                        sender = sender,
                        timeText = timeText,
                        contentPlain = cleaned.body.ifBlank { contentRaw.trim() },
                        images = emptyList()
                    )
                }
            }
        }

        val doc = Jsoup.parse(html)
        val contentEl = doc.selectFirst(".a-content-wrap")
            ?: doc.selectFirst(".a-content")
            ?: doc.selectFirst(".m-single .m-content")
            ?: doc.selectFirst(".mail-content")
            ?: doc.selectFirst(".m-single")
            ?: doc.selectFirst(".b-content .sp")
            ?: doc.selectFirst(".sp")
            ?: doc.selectFirst("#m_main")
            ?: doc.selectFirst(".b-content")
            ?: return null

        val rawText = extractFormattedText(contentEl)
        val images = extractImages(contentEl)
        val cleaned = cleanByrPostText(rawText)

        val headerTitle = doc.selectFirst(".b-head .n-left, .m-single .m-title")?.text()
            ?.replace(Regex("""^(?:站内信|信件|文章|主题|标题)[:：]\s*"""), "")
            ?.trim()
            .orEmpty()
        val senderFromDom = doc.selectFirst(".a-u-name a, .m-single a[href*=/user/query/], a[href*=/user/query/]")?.text()?.trim().orEmpty()
        val senderFromText = SENDER_LINE_REGEX.find(rawText)?.groupValues?.getOrNull(1)?.trim().orEmpty()

        val title = cleaned.subject.ifBlank { headerTitle }.ifBlank { fallbackTitle }.ifBlank { "站内信 #$index" }
        val sender = senderFromDom.ifBlank { senderFromText }.ifBlank { fallbackSender }
        val timeText = cleaned.timeText.ifBlank { fallbackTime }
        val body = cleaned.body.ifBlank { rawText.trim() }

        if (body.isBlank() && images.isEmpty()) return null

        return ByrMailDetail(
            index = index,
            title = title,
            sender = sender,
            timeText = timeText,
            contentPlain = body,
            images = images
        )
    }

    private fun findArticleLink(container: Element): Triple<String, Int, Element>? {
        val links = container.select("a")
        for (a in links) {
            val candidates = listOf(
                a.attr("href"),
                a.attr("_href"),
                a.attr("data-href"),
                a.attr("data-url"),
                a.attr("onclick")
            )
            for (cand in candidates) {
                if (cand.isBlank()) continue
                val match = ARTICLE_URL_REGEX.find(cand)
                if (match != null) {
                    val board = match.groupValues[1]
                    val id = match.groupValues[2].toIntOrNull()
                    if (board.isNotBlank() && id != null && id > 0) {
                        return Triple(board, id, a)
                    }
                }
            }
        }
        return null
    }

    private fun findReferReadLink(container: Element): Element? {
        val links = container.select("a")
        for (a in links) {
            val href = a.attr("href")
            if (href.isBlank() || href.contains("/delete", ignoreCase = true) || href.contains("all", ignoreCase = true)) {
                continue
            }
            if (REFER_READ_URL_REGEX.containsMatchIn(href)) {
                return a
            }
        }
        return null
    }

    private fun findMailLink(container: Element): Pair<Int, Element>? {
        val links = container.select("a")
        for (a in links) {
            val candidates = listOf(
                a.attr("href"),
                a.attr("_href"),
                a.attr("data-href"),
                a.attr("data-url"),
                a.attr("onclick")
            )
            for (cand in candidates) {
                if (cand.isBlank() || isMailActionUrl(cand)) continue
                val match = MAIL_URL_REGEX.find(cand) ?: MAIL_QUERY_INDEX_REGEX.find(cand)
                if (match != null) {
                    val idx = match.groupValues[1].toIntOrNull()
                    if (idx != null) {
                        return idx to a
                    }
                }
            }
        }
        return null
    }

    private fun extractMailRowIndexFallback(row: Element): Int? {
        val checkbox = row.selectFirst("input[type=checkbox]")
        if (checkbox != null) {
            checkbox.attr("value").trim().toIntOrNull()?.let { return it }
            val name = checkbox.attr("name")
            if (name.startsWith("m_", ignoreCase = true)) {
                NUMBER_REGEX.find(name)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
            }
        }
        val attrVal = row.attr("_index")
            .ifBlank { row.attr("_num") }
            .ifBlank { row.attr("data-index") }
            .ifBlank { row.attr("data-num") }
        if (attrVal.isNotBlank()) {
            return attrVal.trim().toIntOrNull()
        }
        return null
    }

    private fun isMailActionUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("/delete") ||
            lower.contains("/send") ||
            lower.contains("/reply") ||
            lower.contains("/forward") ||
            lower.contains("action=delete")
    }

    private fun isIgnoredNavText(text: String): Boolean {
        val clean = text.trim()
        return clean in setOf(
            "首页", "末页", "上一页", "下一页", "删除", "清空", "全部已读",
            "回复", "转发", "写新信", "收件箱", "发件箱", "废件箱",
            "回复我的", "@我的", "赞我的", "站内信", "设为已读", "全选"
        )
    }

    private fun extractJsonUsername(obj: JsonObject): String {
        val userEl = obj["user"] ?: obj["author"] ?: obj["sender"]
        return when (userEl) {
            is JsonPrimitive -> userEl.contentOrNull?.trim().orEmpty()
            is JsonObject -> userEl.stringField("id").ifBlank { userEl.stringField("user_name") }
            else -> ""
        }
    }

    private fun extractJsonTimeText(obj: JsonObject): String {
        val epoch = obj.longField("time")
            ?: obj.longField("post_time")
            ?: obj.longField("created_time")
            ?: obj.longField("createdTime")
        if (epoch != null && epoch > 1000000000L) {
            val ms = if (epoch > 1000000000000L) epoch else epoch * 1000L
            return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ms))
        }
        return obj.stringField("time")
            .ifBlank { obj.stringField("post_time") }
            .ifBlank { obj.stringField("created_time") }
    }

    private fun detectJsonHasNextPage(obj: JsonObject?, currentPage: Int): Boolean {
        if (obj == null) return false
        val pagination = (obj["pagination"] as? JsonObject)
            ?: ((obj["data"] as? JsonObject)?.get("pagination") as? JsonObject)
            ?: obj
        val totalPages = pagination.intField("page_all_count")
            ?: pagination.intField("total_page")
            ?: pagination.intField("totalPages")
        if (totalPages != null) return currentPage < totalPages
        return pagination.boolField("has_next") ?: false
    }

    private fun extractReferIndex(row: Element): Int {
        val checkbox = row.selectFirst("input[type=checkbox]")
        if (checkbox != null) {
            checkbox.attr("value").trim().toIntOrNull()?.let { return it }
            REFER_INDEX_REGEX.find(checkbox.attr("name"))?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
            NUMBER_REGEX.find(checkbox.attr("name"))?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        }
        val linkIndex = row.selectFirst("a[_index], a[data-index]")?.let { a ->
            a.attr("_index").ifBlank { a.attr("data-index") }.trim().toIntOrNull()
        }
        if (linkIndex != null) return linkIndex

        val dataId = row.attr("_index")
            .ifBlank { row.attr("data-index") }
            .ifBlank { row.attr("data-id") }
            .ifBlank { row.id() }
        if (dataId.isNotBlank()) {
            NUMBER_REGEX.find(dataId)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        }
        row.select("a[href*=/refer/]").forEach { a ->
            REFER_INDEX_REGEX.find(a.attr("href"))?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        }
        return -1
    }

    private fun isRowUnread(el: Element): Boolean {
        val ownClasses = el.classNames()
        if (ownClasses.any { cls ->
                cls.equals("no-read", ignoreCase = true) ||
                    cls.equals("unread", ignoreCase = true) ||
                    cls.contains("unread", ignoreCase = true) ||
                    cls.contains("no-read", ignoreCase = true) ||
                    cls.equals("b", ignoreCase = true) ||
                    cls.equals("bold", ignoreCase = true)
            }
        ) {
            return true
        }
        return el.selectFirst(
            ".no-read, .unread, .unRead, .ico-pos-unread, .ico-pos-mail-unread, .ico-mail-unread, .mail-unread, samp[title*=未读]"
        ) != null
    }

    private fun extractRowTimeText(row: Element, excludeTexts: Set<String>): String {
        val explicit = row.selectFirst("td.title_4, td.title_10, td.time, .time, .date")?.text()?.trim().orEmpty()
        if (explicit.isNotBlank() && DATE_LIKE_REGEX.containsMatchIn(explicit)) {
            return explicit
        }
        row.select("td, span").forEach { cell ->
            val text = cell.text().trim()
            if (text.isNotBlank() && text !in excludeTexts && text.length <= 32 && DATE_LIKE_REGEX.containsMatchIn(text)) {
                return text
            }
        }
        return explicit.takeIf { it !in excludeTexts }.orEmpty()
    }

    private fun detectHasNextPage(doc: org.jsoup.nodes.Document, currentPage: Int): Boolean {
        var maxPage = currentPage
        doc.select(".page-main a[href*=p=], .t-pre a[href*=p=], a.page-normal[href*=p=], a[href*=?p=], a[href*=&p=]").forEach { a ->
            val p = PAGE_PARAM_REGEX.find(a.attr("href"))?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (p != null && p > maxPage) maxPage = p
        }
        if (maxPage > currentPage) return true
        val nextLink = doc.select("a").firstOrNull { a ->
            val text = a.text().trim()
            val title = a.attr("title").trim()
            (text == "下一页" || text == "下页" || text == ">>" || title.contains("下一页")) &&
                a.attr("href").isNotBlank() &&
                !a.hasClass("disabled")
        }
        return nextLink != null
    }

    private val nonBodyClasses = setOf(
        "a-nice-comment",
        "nice-comment",
        "likes",
        "a-like",
        "like-list",
        "a-func",
        "a-bottom",
        "a-status",
        "a-back",
        "a-head",
        "a-pos",
        "a-u-info",
        "a-u-img",
        "a-u-name",
        "a-u-sex",
        "a-u-uid",
        "a-signature",
        "signature",
        "a-from",
        "a-source",
        "a-left",
        "t-btn"
    )

    private val ubbEmoticonAltRegex = Regex("""^\[em[a-z]?\d+]$""", RegexOption.IGNORE_CASE)

    private fun isNonBodyContainer(element: Element): Boolean {
        val classes = element.classNames()
        if (classes.any { it.lowercase() in nonBodyClasses }) return true
        val id = element.id().lowercase()
        if (id == "a-nice-comment" || id.startsWith("likes") || id.contains("signature")) return true
        return false
    }

    private fun isSignatureOrFooterLine(line: String): Boolean {
        val trimmed = line.trim()
        return trimmed == "--" || trimmed.startsWith("※ 来源:") || trimmed.startsWith("※ 来源：")
    }

    private val imageExtensionRegex = Regex("""\.(?:jpe?g|png|gif|webp|bmp)(?:\?.*)?$""", RegexOption.IGNORE_CASE)
    private val nonImageAttachmentExtRegex = Regex("""\.(?:pdf|zip|rar|7z|tar|gz|docx?|xlsx?|pptx?|txt|csv|mp3|mp4|mov|avi|apk|exe)$""", RegexOption.IGNORE_CASE)

    private fun isByrAttachmentUrl(normalizedUrl: String): Boolean {
        val lower = normalizedUrl.lowercase()
        val isByrHost = lower.contains("://bbs.byr.cn/") ||
            lower.contains("://static.byr.cn/") ||
            lower.contains("://m.byr.cn/") ||
            lower.contains("://nforum.byr.cn/") ||
            lower.contains(".byr.cn/")
        return isByrHost && (
            lower.contains("/att/") ||
                lower.contains("/nforum/att/") ||
                lower.contains("/api/attachment/")
            )
    }

    private fun canonicalAttachmentKey(url: String): String {
        val lower = url.lowercase().substringBefore("?").trimEnd('/')
        return lower
            .removeSuffix("/large")
            .removeSuffix("/middle")
            .removeSuffix("/small")
            .substringAfter("://")
            .substringAfter("/")
    }

    fun isValidPostImageUrl(normalizedUrl: String): Boolean {
        if (normalizedUrl.isBlank()) return false
        val lower = normalizedUrl.lowercase()
        if (lower.startsWith("data:") || lower.startsWith("javascript:")) return false

        val isByrHost = lower.contains("://bbs.byr.cn/") ||
            lower.contains("://static.byr.cn/") ||
            lower.contains("://m.byr.cn/") ||
            lower.contains("://nforum.byr.cn/") ||
            lower.contains(".byr.cn/")
        val isByrAttachment = isByrAttachmentUrl(normalizedUrl)

        // Never treat BYR avatars or site/emoticon graphics under /img/ as post body photos
        if (lower.contains("/uploadface/") ||
            lower.contains("/wforum/uploadface/") ||
            lower.contains("face_default") ||
            lower.contains("/img/ubb/") ||
            lower.contains("/ubb/em") ||
            lower.contains("/img/icon") ||
            lower.contains("emoji") ||
            lower.contains("smiley") ||
            lower.contains("smilies") ||
            lower.contains("emoticon") ||
            lower.contains("spacer") ||
            lower.contains("blank.gif") ||
            lower.contains("loading.gif")
        ) {
            return false
        }

        if (isByrHost && !isByrAttachment) {
            if (lower.contains("/img/") ||
                lower.contains("/face/") ||
                lower.contains("/ubb/") ||
                lower.contains("/static/img/") ||
                lower.contains("/nforum/img/") ||
                lower.contains("/wforum/img/")
            ) {
                return false
            }
        }
        return true
    }

    private fun isValidPostImage(img: Element, normalizedUrl: String): Boolean {
        if (!isValidPostImageUrl(normalizedUrl)) return false
        val lower = normalizedUrl.lowercase()
        val isByrAttachment = isByrAttachmentUrl(normalizedUrl)

        val alt = img.attr("alt").trim()
        if (alt.isNotEmpty() && ubbEmoticonAltRegex.matches(alt)) return false

        val classLower = img.className().lowercase()
        val isResizeable = classLower.contains("resizeable")
        if (!isByrAttachment && !isResizeable) {
            if (classLower.contains("ubb") ||
                classLower.contains("emoji") ||
                classLower.contains("smiley") ||
                classLower.contains("emoticon") ||
                classLower.contains("avatar") ||
                classLower.contains("face") ||
                classLower.contains("ico-")
            ) {
                return false
            }

            // Reject tiny inline icon/emoticon/badge images with explicit small dimensions
            val widthAttr = img.attr("width").trim().removeSuffix("px").toIntOrNull()
            val heightAttr = img.attr("height").trim().removeSuffix("px").toIntOrNull()
            if ((widthAttr != null && widthAttr in 1..64) || (heightAttr != null && heightAttr in 1..64)) {
                return false
            }

            val compactStyle = img.attr("style").lowercase().replace(" ", "")
            if (compactStyle.contains("display:inline") && lower.endsWith(".gif")) {
                return false
            }
        }

        return true
    }

    private fun resolveImgCandidateUrl(img: Element): String {
        val candidates = listOf(
            img.attr("data-original").trim(),
            img.attr("data-src").trim(),
            img.attr("src").trim()
        )
        for (raw in candidates) {
            if (raw.isNotBlank() && !raw.startsWith("data:", ignoreCase = true)) {
                val normalized = normalizeUrl(raw)
                if (isValidPostImage(img, normalized)) {
                    return normalized
                }
            }
        }
        // Fallback: if <img> was a lazy placeholder inside <a href="/att/...">
        val parentLink = img.parent()?.takeIf { it.tagName().equals("a", ignoreCase = true) }
        val parentHref = parentLink?.attr("href")?.trim().orEmpty()
        if (parentHref.isNotBlank()) {
            val normalizedHref = normalizeUrl(parentHref)
            val linkText = parentLink?.text()?.trim().orEmpty()
            val imgSrcLower = img.attr("src").lowercase()
            val isFileTypeIcon = imgSrcLower.contains("/img/file/")
            if (isByrAttachmentUrl(normalizedHref) &&
                !isFileTypeIcon &&
                !nonImageAttachmentExtRegex.containsMatchIn(linkText)
            ) {
                return normalizedHref
            }
        }
        return ""
    }

    fun extractImages(element: Element): List<String> {
        val imgs = LinkedHashSet<String>()
        val seenAttachmentKeys = HashSet<String>()
        val lineBuf = StringBuilder()
        var inFooterOrSignature = false

        fun addImageIfNew(url: String) {
            if (isByrAttachmentUrl(url)) {
                val key = canonicalAttachmentKey(url)
                if (!seenAttachmentKeys.add(key)) return
            }
            imgs.add(url)
        }

        fun flushLineCheck() {
            if (isSignatureOrFooterLine(lineBuf.toString())) {
                inFooterOrSignature = true
            }
            lineBuf.setLength(0)
        }

        fun walk(node: Node) {
            when (node) {
                is TextNode -> {
                    val text = node.text().replace("\r\n", "\n").replace("\r", "\n")
                    if (!text.contains('\n')) {
                        lineBuf.append(text)
                    } else {
                        val parts = text.split('\n')
                        for (idx in parts.indices) {
                            lineBuf.append(parts[idx])
                            if (idx < parts.lastIndex) flushLineCheck()
                        }
                    }
                }
                is Element -> {
                    val tag = node.tagName().lowercase()
                    if (tag == "script" || tag == "style" || tag == "noscript") return
                    if (node !== element && isNonBodyContainer(node)) return
                    when (tag) {
                        "br" -> {
                            flushLineCheck()
                        }
                        "img" -> {
                            val resolved = resolveImgCandidateUrl(node)
                            if (resolved.isNotBlank()) {
                                // After "--" / "※ 来源:", external images are signature banners and must be
                                // skipped, whereas BYR post attachments (/att/...) are rendered by nForum
                                // right after the source footer and MUST be collected.
                                val isAttachment = isByrAttachmentUrl(resolved)
                                if (!inFooterOrSignature || isAttachment) {
                                    addImageIfNew(resolved)
                                }
                            }
                        }
                        "a" -> {
                            val hasImgChild = node.selectFirst("img") != null
                            if (hasImgChild) {
                                node.childNodes().forEach { walk(it) }
                            } else {
                                val href = node.attr("href").trim()
                                val text = node.text().trim()
                                if (href.isNotBlank()) {
                                    val normalizedHref = normalizeUrl(href)
                                    if (isByrAttachmentUrl(normalizedHref) &&
                                        (imageExtensionRegex.containsMatchIn(text) || imageExtensionRegex.containsMatchIn(normalizedHref))
                                    ) {
                                        addImageIfNew(normalizedHref)
                                    }
                                }
                                node.childNodes().forEach { walk(it) }
                            }
                        }
                        "p", "div", "li", "blockquote", "tr", "h1", "h2", "h3", "h4" -> {
                            flushLineCheck()
                            node.childNodes().forEach { walk(it) }
                            flushLineCheck()
                        }
                        else -> {
                            node.childNodes().forEach { walk(it) }
                        }
                    }
                }
            }
        }

        element.childNodes().forEach { walk(it) }
        return imgs.toList()
    }

    fun extractFormattedText(element: Element): String {
        val sb = StringBuilder()
        fun walk(node: Node) {
            when (node) {
                is TextNode -> sb.append(node.text())
                is Element -> {
                    val tag = node.tagName().lowercase()
                    if (tag == "script" || tag == "style" || tag == "noscript") return
                    if (node !== element && isNonBodyContainer(node)) return
                    when (tag) {
                        "br" -> sb.append("\n")
                        "pre" -> {
                            sb.append("\n```\n")
                            sb.append(node.text().trimEnd())
                            sb.append("\n```\n")
                        }
                        "p", "div", "li", "blockquote", "h1", "h2", "h3", "h4" -> {
                            if (sb.isNotEmpty() && !sb.endsWith("\n")) sb.append("\n")
                            if (tag == "li") sb.append("• ")
                            node.childNodes().forEach { walk(it) }
                            if (!sb.endsWith("\n")) sb.append("\n")
                        }
                        "font", "span" -> {
                            val isQuoteSpan = node.hasClass("f006")
                            if (isQuoteSpan && sb.isNotEmpty() && !sb.endsWith("\n")) {
                                sb.append("\n")
                            }
                            node.childNodes().forEach { walk(it) }
                            if (isQuoteSpan && !sb.endsWith("\n")) {
                                sb.append("\n")
                            }
                        }
                        "img" -> Unit
                        else -> node.childNodes().forEach { walk(it) }
                    }
                }
            }
        }
        element.childNodes().forEach { walk(it) }
        return sb.toString()
            .replace("\u00A0", " ")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    data class ReplyQuote(
        val author: String,
        val nickname: String,
        val content: String
    )

    data class ParsedReplyContent(
        val mainText: String,
        val quote: ReplyQuote?
    )

    private val REPLY_QUOTE_HEADER_REGEX = Regex(
        """【\s*在\s+([A-Za-z0-9_.\-]+)(?:\s*\(([^)]*)\))?\s+的大作中提到\s*[:：]\s*】"""
    )

    /**
     * Separates the user's own reply text from BYR's quoted post block
     * ("【 在 username (nick) 的大作中提到: 】" + ": ..." lines), handling both
     * multi-line and inline-glued formats cleanly.
     */
    fun parseReplyQuoteContent(rawBody: String): ParsedReplyContent {
        if (rawBody.isBlank()) return ParsedReplyContent("", null)
        val match = REPLY_QUOTE_HEADER_REGEX.find(rawBody)
            ?: return ParsedReplyContent(rawBody.trim(), null)

        val author = match.groupValues.getOrNull(1)?.trim().orEmpty()
        val nickname = match.groupValues.getOrNull(2)?.trim().orEmpty()
        val beforeText = rawBody.substring(0, match.range.first).trim()
        val afterRaw = rawBody.substring(match.range.last + 1)

        val quoteLines = mutableListOf<String>()
        val trailingMainLines = mutableListOf<String>()
        val lines = afterRaw.replace("\r\n", "\n").replace("\r", "\n").split("\n")

        var inQuoteBlock = true
        for (idx in lines.indices) {
            val rawLine = lines[idx]
            val trimmed = rawLine.trim()
            if (idx == 0 && trimmed.isEmpty()) continue

            if (inQuoteBlock) {
                val startsWithColon = trimmed.startsWith(":") || trimmed.startsWith("：")
                val isOmissionLine = trimmed.startsWith("....") || trimmed.startsWith("……") || trimmed.contains("以下省略")
                when {
                    startsWithColon -> {
                        val stripped = trimmed.removePrefix(":").removePrefix("：").trim()
                        if (stripped.isNotEmpty() && !stripped.matches(Regex("""^[.。…]+(?:（以下省略）|\(以下省略\))?$"""))) {
                            quoteLines.add(stripped)
                        }
                    }
                    trimmed.isEmpty() -> {
                        // Look ahead: if there are more ":" lines immediately after, stay inside quote block
                        val hasMoreColon = lines.drop(idx + 1).firstOrNull { it.trim().isNotEmpty() }
                            ?.trim()
                            ?.let { it.startsWith(":") || it.startsWith("：") } == true
                        if (!hasMoreColon && quoteLines.isNotEmpty()) {
                            inQuoteBlock = false
                        }
                    }
                    isOmissionLine -> {
                        // Drop boilerplate ".................（以下省略）" noise inside quote card
                    }
                    idx == 0 && quoteLines.isEmpty() -> {
                        // Rare case: text immediately follows "】" on the same line without a leading ":"
                        quoteLines.add(trimmed)
                    }
                    else -> {
                        inQuoteBlock = false
                        trailingMainLines.add(rawLine)
                    }
                }
            } else {
                trailingMainLines.add(rawLine)
            }
        }

        val combinedMain = listOf(beforeText, trailingMainLines.joinToString("\n").trim())
            .filter { it.isNotBlank() }
            .joinToString("\n\n")
            .trim()
        val quoteContent = quoteLines.joinToString("\n").trim()

        return ParsedReplyContent(
            mainText = combinedMain,
            quote = if (author.isNotBlank() || quoteContent.isNotBlank()) {
                ReplyQuote(
                    author = author,
                    nickname = nickname,
                    content = quoteContent
                )
            } else {
                null
            }
        )
    }

    private fun formatByrStationTime(raw: String): String {
        if (raw.isBlank()) return ""
        val clean = raw.replace(Regex("\\s+"), " ").trim()
        val parsed = runCatching {
            SimpleDateFormat("EEE MMM d HH:mm:ss yyyy", Locale.US).parse(clean)
        }.getOrNull()
        return if (parsed != null) {
            SimpleDateFormat("MM-dd HH:mm", Locale.US).format(parsed)
        } else {
            clean
        }
    }

    private fun formatRssDate(raw: String): String {
        if (raw.isBlank()) return ""
        val parsed = runCatching {
            SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).parse(raw.trim())
        }.getOrNull()
        return if (parsed != null) {
            SimpleDateFormat("MM-dd HH:mm", Locale.US).format(parsed)
        } else {
            raw.take(16)
        }
    }

    private fun JsonObject.stringField(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

    private fun JsonObject.intField(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.longField(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull

    private fun JsonObject.boolField(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull
}
