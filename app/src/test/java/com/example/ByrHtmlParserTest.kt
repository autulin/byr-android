package com.example

import com.example.data.model.ByrTab
import com.example.data.model.ReplySortMode
import com.example.data.model.TopicDetail
import com.example.data.model.TopicReply
import com.example.data.network.ByrHtmlParser
import com.example.data.network.NetworkClient
import com.example.data.network.PersistentCookieJar
import com.example.ui.navigation.ByrDeepLink
import com.example.ui.navigation.parseByrDeepLink
import com.example.ui.topic.TopicDetailUiState
import com.example.ui.topic.computeReplyMentionCounts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class ByrHtmlParserTest {

    @Test
    fun networkClientDecodeBytes_handlesGb18030AndUtf8() {
        val sample = "北邮人论坛 谈天说地 十大热门话题"
        val gbBytes = sample.toByteArray(Charset.forName("GB18030"))
        val utf8Bytes = sample.toByteArray(Charsets.UTF_8)

        assertEquals(sample, NetworkClient.decodeBytes(gbBytes, "text/html; charset=gbk"))
        assertEquals(sample, NetworkClient.decodeBytes(gbBytes, null))
        assertEquals(sample, NetworkClient.decodeBytes(utf8Bytes, "application/json; charset=utf-8"))
        assertEquals(sample, NetworkClient.decodeBytes(utf8Bytes, null))
    }

    @Test
    fun cookieHeaderValidation_rejectsGuestAndAcceptsRealByrSession() {
        assertFalse(PersistentCookieJar.hasByrAuthCookieHeader(null))
        assertFalse(PersistentCookieJar.hasByrAuthCookieHeader("nforum[UTMPUSERID]=guest; nforum[UTMPKEY]=12345"))
        assertFalse(PersistentCookieJar.hasByrAuthCookieHeader("nforum[UTMPUSERID]=buptuser"))
        assertTrue(
            PersistentCookieJar.hasByrAuthCookieHeader(
                "nforum[UTMPUSERID]=buptuser; nforum[UTMPKEY]=987654321"
            )
        )
        assertTrue(
            PersistentCookieJar.hasByrAuthCookieHeader(
                "nforum%5BUTMPUSERID%5D=buptuser; nforum%5BPASSWORD%5D=abcdef"
            )
        )
    }

    @Test
    fun parseWidgetTopics_parsesToptenHtmlAndRssXml() {
        val html = """
            <div id="topten">
              <ul>
                <li>
                  <a href="/board/Talking">[谈天说地]</a>
                  <a href="/article/Talking/6543210" title="今天食堂新窗口怎么样">今天食堂新窗口怎么样<span style="color:red">(128)</span></a>
                </li>
                <li>
                  <a href="/article/Job/998877">秋招 Offer 对比求助</a>
                  <span style="color:red">45</span>
                </li>
                <li>
                  <a href="/article/Feeling/123456">无回复数推荐帖</a>
                </li>
              </ul>
            </div>
        """.trimIndent()

        val topics = ByrHtmlParser.parseWidgetTopics(html, widgetId = "topten")
        assertEquals(3, topics.size)
        assertEquals("Talking", topics[0].nodeName)
        assertEquals("谈天说地", topics[0].nodeTitle)
        assertEquals(6543210, topics[0].id)
        assertEquals("今天食堂新窗口怎么样", topics[0].title)
        assertEquals(128, topics[0].replyCount)

        assertEquals("Job", topics[1].nodeName)
        assertEquals("毕业生找工作", topics[1].nodeTitle)
        assertEquals(998877, topics[1].id)
        assertEquals(45, topics[1].replyCount)

        assertEquals(-1, topics[2].replyCount)

        val rss = """
            <?xml version="1.0" encoding="utf-8"?>
            <rss version="2.0"><channel>
              <item>
                <title>今天食堂新窗口怎么样 (Talking)</title>
                <link>https://bbs.byr.cn/article/Talking/6543210</link>
                <author>alice (爱丽丝)</author>
                <pubDate>Sat, 26 Dec 2026 10:20:00 +0800</pubDate>
              </item>
            </channel></rss>
        """.trimIndent()
        val rssTopics = ByrHtmlParser.parseWidgetTopics(rss)
        assertEquals(1, rssTopics.size)
        assertEquals("Talking", rssTopics[0].nodeName)
        assertEquals(6543210, rssTopics[0].id)
        assertEquals("alice", rssTopics[0].author)
        assertEquals("今天食堂新窗口怎么样", rssTopics[0].title)
        assertEquals(-1, rssTopics[0].replyCount)
        assertTrue(rssTopics[0].lastTouchedText.isNotBlank())

        // Verify merging HTML widget replyCount with RSS author & pubDate
        val rssByKey = rssTopics.associateBy { it.topicKey }
        val mergedFirst = topics.first().let { t ->
            val r = rssByKey[t.topicKey]!!
            t.copy(
                author = t.author.ifBlank { r.author },
                lastTouchedText = t.lastTouchedText.ifBlank { r.lastTouchedText }
            )
        }
        assertEquals("alice", mergedFirst.author)
        assertEquals(128, mergedFirst.replyCount)
        assertTrue(mergedFirst.lastTouchedText.isNotBlank())
    }

    @Test
    fun parseBoardTopics_extractsPinnedAndNormalRows() {
        val html = """
            <div class="b-head"><span class="n-left">版面: 谈天说地(Talking)</span></div>
            <table class="board-list tiz">
              <thead>
                <tr>
                  <th class="title_8">状态</th>
                  <th class="title_9">主题</th>
                  <th class="title_10">发帖时间</th>
                  <th class="title_12">作者</th>
                  <th class="title_11 middle">评</th>
                  <th class="title_11 middle">回复</th>
                  <th class="title_10">最新回复</th>
                  <th class="title_12">作者</th>
                </tr>
              </thead>
              <tbody>
                <tr class="top">
                  <td class="title_8"><samp class="ico-pos-top"></samp></td>
                  <td class="title_9"><a href="/article/Talking/10001">版规必读</a></td>
                  <td class="title_10">2026-01-01</td>
                  <td class="title_12"><a href="/user/query/admin">admin</a></td>
                  <td class="title_11 middle"></td>
                  <td class="title_11 middle">12</td>
                  <td class="title_10">12:30:00</td>
                  <td class="title_12"><a href="/user/query/bob">bob</a></td>
                </tr>
                <tr>
                  <td class="title_8"></td>
                  <td class="title_9"><a href="/article/Talking/20002">沙河校区快递点搬了吗</a></td>
                  <td class="title_10">14:10:00</td>
                  <td class="title_12"><a href="/user/query/student1">student1</a></td>
                  <td class="title_11 middle">0</td>
                  <td class="title_11 middle">37</td>
                  <td class="title_10">15:02:11</td>
                  <td class="title_12"><a href="/user/query/student2">student2</a></td>
                </tr>
              </tbody>
            </table>
        """.trimIndent()

        val topics = ByrHtmlParser.parseBoardTopics(html, boardName = "Talking")
        assertEquals(2, topics.size)
        assertTrue(topics[0].isPinned)
        assertEquals(10001, topics[0].id)
        assertEquals("admin", topics[0].author)
        assertEquals(12, topics[0].replyCount)

        assertFalse(topics[1].isPinned)
        assertEquals(20002, topics[1].id)
        assertEquals("student1", topics[1].author)
        assertEquals("student2", topics[1].lastReplyBy)
        assertEquals("15:02:11", topics[1].lastTouchedText)
        assertEquals(37, topics[1].replyCount)

        // Without <thead>, fallback must still pick the second (last) td.title_11 (`回复`), not the first (`评`)
        val noTheadHtml = """
            <table class="board-list tiz">
              <tbody>
                <tr>
                  <td class="title_8"></td>
                  <td class="title_9"><a href="/article/Talking/30003">无表头测试帖</a></td>
                  <td class="title_10">16:00:00</td>
                  <td class="title_12"><a href="/user/query/u1">u1</a></td>
                  <td class="title_11 middle"></td>
                  <td class="title_11 middle">84</td>
                  <td class="title_10">16:20:00</td>
                  <td class="title_12"><a href="/user/query/u2">u2</a></td>
                </tr>
              </tbody>
            </table>
        """.trimIndent()
        val noTheadTopics = ByrHtmlParser.parseBoardTopics(noTheadHtml, boardName = "Talking")
        assertEquals(1, noTheadTopics.size)
        assertEquals(84, noTheadTopics[0].replyCount)
    }

    @Test
    fun parseTopicDetail_parsesFloorsHeadersSignaturesImagesLikesAndMentions() {
        val html = """
            <div class="t-pre">
              <div class="page-pre">贴数:<i>25</i> 共25贴</div>
              <ul class="page-main">
                <li class="page-select"><a>1</a></li>
                <li class="page-normal"><a href="/article/Talking/50000?p=2">2</a></li>
                <li class="page-normal"><a href="/article/Talking/50000?p=3">3</a></li>
              </ul>
            </div>
            <div class="b-head"><span class="n-left">文章主题: 分享一个好用的学习工具</span></div>
            <div class="a-wrap corner" id="a50000">
              <div class="a-u-name"><a href="/user/query/opuser">opuser</a></div>
              <div class="a-u-img"><img src="//static.byr.cn/uploadFace/O/opuser.jpg" /></div>
              <span class="a-pos">楼主</span>
              <div class="a-func"><a class="a-func-like" href="/article/Talking/ajax_voteup/50000.json">赞(8)</a></div>
              <div class="a-content-wrap">
                发信人: opuser (小邮), 信区: Talking<br/>
                标  题: 分享一个好用的学习工具<br/>
                发信站: 北邮人论坛 (Sat Dec 26 10:00:00 2026), 站内<br/><br/>
                正文内容第一行<br/>
                <img src="/att/Talking/50000/123" />
                <img src="/img/ubb/ema/1.gif" />
                --<br/>
                这是签名档内容<br/>
                ※ 来源:·北邮人论坛 http://bbs.byr.cn·[FROM: 10.128.0.*]
              </div>
            </div>
            <div class="a-wrap corner" id="a50001">
              <div class="a-u-name"><a href="/user/query/alice">alice</a></div>
              <div class="a-u-img"><img src="/uploadFace/A/alice.jpg" /></div>
              <span class="a-pos">沙发</span>
              <div class="a-func"><a class="a-func-like liked" href="/article/Talking/ajax_voteup/50001.json">赞(15)</a></div>
              <div class="a-content-wrap">
                发信人: alice (爱丽丝), 信区: Talking<br/>
                标  题: Re: 分享一个好用的学习工具<br/>
                发信站: 北邮人论坛 (Sat Dec 26 10:05:00 2026), 站内<br/><br/>
                非常实用，感谢分享！@opuser<br/>
                【 在 opuser (小邮) 的大作中提到: 】<br/>
                : 正文内容第一行<br/>
                --<br/>
                ※ 来源:·北邮人论坛·
              </div>
            </div>
            <div class="a-wrap corner" id="a50002">
              <div class="a-u-name"><a href="/user/query/opuser">opuser</a></div>
              <span class="a-pos">板凳</span>
              <div class="a-func"><a class="a-func-like" href="/article/Talking/ajax_voteup/50002.json">赞(2)</a></div>
              <div class="a-content-wrap">
                发信人: opuser (小邮), 信区: Talking<br/>
                发信站: 北邮人论坛 (Sat Dec 26 10:08:00 2026), 站内<br/><br/>
                不客气 @alice
              </div>
            </div>
        """.trimIndent()

        val detail = ByrHtmlParser.parseTopicDetail(
            boardName = "Talking",
            topicId = 50000,
            html = html,
            requestedPage = 1
        )
        assertNotNull(detail)
        detail!!

        assertEquals("分享一个好用的学习工具", detail.title)
        assertEquals("opuser", detail.author)
        assertEquals("https://static.byr.cn/uploadFace/O/opuser.jpg", detail.avatarUrl)
        assertEquals(3, detail.totalPages)
        assertEquals(8, detail.likesCount)
        assertEquals("正文内容第一行", detail.contentPlain)
        assertFalse(detail.contentPlain.contains("签名档"))
        assertFalse(detail.contentPlain.contains("发信人:"))
        assertEquals(listOf("https://bbs.byr.cn/att/Talking/50000/123"), detail.contentImages)

        assertEquals(2, detail.replies.size)
        val r1 = detail.replies[0]
        assertEquals(50001L, r1.id)
        assertEquals(1, r1.floor)
        assertEquals("alice", r1.author)
        assertEquals(15, r1.likesCount)
        assertTrue(r1.isLiked)
        assertFalse(r1.isOp)
        assertTrue("opuser" in r1.mentionedUsers)

        val r2 = detail.replies[1]
        assertEquals(50002L, r2.id)
        assertEquals(2, r2.floor)
        assertTrue(r2.isOp)
        assertEquals(2, r2.likesCount)
        assertTrue("alice" in r2.mentionedUsers)
    }

    @Test
    fun parseSectionSessionAndMemberProfileJson_workCorrectly() {
        val sectionHtml = """
            <table class="board-list">
              <tbody>
                <tr>
                  <td class="title_1"><a href="/board/Python">Python</a></td>
                  <td class="title_2">pymaster</td>
                  <td class="title_6">4321</td>
                </tr>
              </tbody>
            </table>
        """.trimIndent()
        val boards = ByrHtmlParser.parseSectionBoards(sectionHtml, "学术科技")
        assertEquals(1, boards.size)
        assertEquals("Python", boards[0].name)
        assertEquals("版主: pymaster", boards[0].header)
        assertEquals(4321, boards[0].topics)

        val sessionJson = """
            {"id":"buptuser","user_name":"北邮小同学","face_url":"//static.byr.cn/u/1.jpg","level":"用户","score":520,"post_count":88,"life":365,"is_login":true,"new_at":2,"new_reply":1,"new_like":0,"new_mail":false}
        """.trimIndent()
        val session = ByrHtmlParser.parseSessionJson(sessionJson)
        assertNotNull(session)
        assertTrue(session!!.isLoggedIn)
        assertEquals("buptuser", session.username)
        assertEquals("北邮小同学", session.nickname)
        assertEquals(520, session.score)
        assertEquals(3, session.unreadNotifications)

        val guestSession = ByrHtmlParser.parseSessionJson("""{"id":"guest","is_login":false}""")
        assertNotNull(guestSession)
        assertFalse(guestSession!!.isLoggedIn)

        val profileJson = """
            {"id":"buptuser","user_name":"北邮小同学","face_url":"/face/1.png","gender":"m","astro":"天秤座","life":666,"post_count":123,"score":9800,"level":"中级用户","is_online":true,"last_login_time":1798200000,"last_login_ip":"10.128.*.*","home_page":"https://example.org"}
        """.trimIndent()
        val profile = ByrHtmlParser.parseMemberProfileJson("buptuser", profileJson)
        assertNotNull(profile)
        assertEquals("buptuser", profile!!.username)
        assertEquals("中级用户", profile.level)
        assertEquals("IP 10.128.*.*", profile.lastLoginIp)
        assertEquals("男", profile.gender)
        assertEquals("天秤座", profile.astro)
        assertEquals(666, profile.life)
        assertEquals(9800, profile.score)
        assertTrue(profile.isOnline)
        assertEquals("https://example.org", profile.website)
    }

    @Test
    fun popularSorting_prioritizesLikesThenMentionHeatThenFloor() {
        val r1 = TopicReply(id = 1, floor = 1, author = "alice", avatarUrl = "", contentHtml = "", contentPlain = "一楼观点", likesCount = 0)
        val r2 = TopicReply(id = 2, floor = 2, author = "bob", avatarUrl = "", contentHtml = "", contentPlain = "二楼讨论很多", likesCount = 0)
        val r3 = TopicReply(id = 3, floor = 3, author = "carol", avatarUrl = "", contentHtml = "", contentPlain = "@bob #2 同意你的看法", likesCount = 2, mentionedUsers = listOf("bob"))
        val r4 = TopicReply(id = 4, floor = 4, author = "dave", avatarUrl = "", contentHtml = "", contentPlain = "2楼说得对 @bob", likesCount = 0, mentionedUsers = listOf("bob"))
        val r5 = TopicReply(id = 5, floor = 5, author = "eve", avatarUrl = "", contentHtml = "", contentPlain = "高赞神评", likesCount = 9)

        val detail = TopicDetail(
            id = 1,
            title = "测试",
            author = "op",
            avatarUrl = "",
            nodeName = "Talking",
            nodeTitle = "谈天说地",
            createdText = "",
            clicksText = "",
            contentHtml = "",
            contentPlain = "",
            replies = listOf(r1, r2, r3, r4, r5)
        )

        val mentions = computeReplyMentionCounts(detail.replies)
        assertEquals(2, mentions[r2.id])

        val state = TopicDetailUiState(
            boardName = "Talking",
            topicId = 1,
            detail = detail,
            sortMode = ReplySortMode.POPULAR
        )

        assertEquals(listOf(5, 3, 2, 1, 4), state.displayedReplies.map { it.floor })
        assertEquals(2, state.likedReplyCount)
        assertTrue(r5.id in state.hotReplyIds)
        assertTrue(r3.id in state.hotReplyIds)
        assertTrue(r2.id in state.hotReplyIds)
    }

    @Test
    fun parseReferList_extractsUnreadStateIndexAuthorAndPagination() {
        val html = """
            <table class="m-table">
              <tbody>
                <tr class="no-read">
                  <td class="title_1"><input type="checkbox" name="m_42" value="42" /></td>
                  <td class="title_2"><a href="/article/Talking/654321">今天食堂新窗口怎么样</a></td>
                  <td class="title_3"><a href="/user/query/alice">alice</a></td>
                  <td class="title_4">2026-12-26 10:15:00</td>
                </tr>
                <tr>
                  <td class="title_1"><input type="checkbox" name="m_41" value="41" /></td>
                  <td class="title_2"><a href="/board/Job">[毕业生找工作]</a> <a href="/article/Job/889900">秋招 Offer 对比</a></td>
                  <td class="title_3"><a href="/user/query/bob">bob</a></td>
                  <td class="title_4">2026-12-25 18:00:00</td>
                </tr>
              </tbody>
            </table>
            <ul class="page-main">
              <li class="page-select"><a>1</a></li>
              <li class="page-normal"><a href="/refer/reply?p=2">2</a></li>
            </ul>
        """.trimIndent()

        assertFalse(ByrHtmlParser.isLoginRequired(html))
        val page1 = ByrHtmlParser.parseReferList(html, type = "reply", page = 1)
        assertEquals(2, page1.items.size)
        assertTrue(page1.hasNextPage)

        val first = page1.items[0]
        assertEquals(42, first.index)
        assertEquals("Talking", first.boardName)
        assertEquals("谈天说地", first.boardTitle)
        assertEquals(654321, first.topicId)
        assertEquals("今天食堂新窗口怎么样", first.title)
        assertEquals("alice", first.fromUser)
        assertEquals("2026-12-26 10:15:00", first.timeText)
        assertTrue(first.isUnread)

        val second = page1.items[1]
        assertEquals(41, second.index)
        assertEquals("Job", second.boardName)
        assertEquals("毕业生找工作", second.boardTitle)
        assertEquals(889900, second.topicId)
        assertFalse(second.isUnread)
    }

    @Test
    fun parseMailInboxAndDetail_extractsMailsAndCleanedBody() {
        val inboxHtml = """
            <table class="m-table">
              <tbody>
                <tr class="no-read">
                  <td class="title_1"><samp class="ico-pos-mail-unread"></samp></td>
                  <td class="title_2"><a href="/user/query/carol">carol</a></td>
                  <td class="title_3"><a href="/mail/inbox/108">关于二手书转让的咨询</a></td>
                  <td class="title_4">2026-12-26 11:30:00</td>
                </tr>
                <tr>
                  <td class="title_1"></td>
                  <td class="title_2"><a href="/user/query/SYSOP">SYSOP</a></td>
                  <td class="title_3"><a href="/mail/inbox/107">系统通知</a></td>
                  <td class="title_4">2026-12-20 09:00:00</td>
                </tr>
              </tbody>
            </table>
        """.trimIndent()

        val inbox = ByrHtmlParser.parseMailInbox(inboxHtml, page = 1)
        assertEquals(2, inbox.items.size)
        assertFalse(inbox.hasNextPage)
        assertEquals(108, inbox.items[0].index)
        assertEquals("carol", inbox.items[0].sender)
        assertEquals("关于二手书转让的咨询", inbox.items[0].title)
        assertTrue(inbox.items[0].isUnread)
        assertEquals(107, inbox.items[1].index)
        assertFalse(inbox.items[1].isUnread)

        val detailHtml = """
            <div class="b-head"><span class="n-left">站内信: 关于二手书转让的咨询</span></div>
            <div class="m-single">
              <div class="a-u-name"><a href="/user/query/carol">carol</a></div>
              <div class="a-content-wrap">
                发信人: carol (卡罗尔), 信区: mail<br/>
                标  题: 关于二手书转让的咨询<br/>
                发信站: 北邮人论坛 (Sat Dec 26 11:30:00 2026), 站内<br/><br/>
                同学你好，请问《算法导论》还在吗？<br/>
                <img src="/att/mail/108/1" />
                --<br/>
                ※ 来源:·北邮人论坛·
              </div>
            </div>
        """.trimIndent()

        val detail = ByrHtmlParser.parseMailDetail(detailHtml, index = 108)
        assertNotNull(detail)
        detail!!
        assertEquals(108, detail.index)
        assertEquals("关于二手书转让的咨询", detail.title)
        assertEquals("carol", detail.sender)
        assertEquals("同学你好，请问《算法导论》还在吗？", detail.contentPlain)
        assertEquals(listOf("https://bbs.byr.cn/att/mail/108/1"), detail.images)
    }

    @Test
    fun parseFavoriteBoards_handlesNForumTreeviewJsonSubfoldersAndMobileHtml() {
        val treeviewJson = """
            [
              {"t":"<a href=\"/board/Talking\" title=\"谈天说地\">谈天说地</a>","id":"list-Talking"},
              {"t":"<a href=\"/board/Job\" title=\"毕业生找工作\">毕业生找工作(Job)</a>","id":"list-Job"},
              {"t":"<a href=\"/fav/3\">自定义目录</a>","id":"list-fav-3","hasChildren":true}
            ]
        """.trimIndent()

        val boards = ByrHtmlParser.parseFavoriteBoardsJson(treeviewJson)
        assertEquals(2, boards.size)
        assertEquals("Talking", boards[0].name)
        assertEquals("谈天说地", boards[0].title)
        assertEquals("Job", boards[1].name)
        assertEquals("毕业生找工作", boards[1].title)

        val folderIds = ByrHtmlParser.extractFavoriteFolderIds(treeviewJson)
        assertEquals(listOf(3), folderIds)

        val mobileFavHtml = """
            <div id="m_main">
              <ul class="slist sec">
                <li><a href="/board/Python">Python</a></li>
                <li><a href="/board/AI">人工智能</a></li>
              </ul>
            </div>
        """.trimIndent()
        val htmlBoards = ByrHtmlParser.parseFavoriteBoardsHtml(mobileFavHtml)
        assertEquals(2, htmlBoards.size)
        assertEquals("Python", htmlBoards[0].name)
        assertEquals("AI", htmlBoards[1].name)
    }

    @Test
    fun parseCollectedTopics_handlesHtmlAndJsonFormats() {
        val html = """
            <div class="b-content">
              <table class="c-table">
                <tbody>
                  <tr>
                    <td><a href="/article/Job/777123">2026 秋招大厂薪资汇总</a></td>
                    <td><a href="/board/Job">毕业生找工作</a></td>
                    <td><a href="/user/query/offerking">offerking</a></td>
                    <td>2026-12-20 08:30:00</td>
                  </tr>
                </tbody>
              </table>
              <ul class="page-main"><li class="page-normal"><a href="/collection?p=2">2</a></li></ul>
            </div>
        """.trimIndent()
        val parsedHtml = ByrHtmlParser.parseCollectedTopics(html, page = 1)
        assertEquals(1, parsedHtml.items.size)
        assertTrue(parsedHtml.hasNextPage)
        assertEquals("Job", parsedHtml.items[0].nodeName)
        assertEquals(777123, parsedHtml.items[0].id)
        assertEquals("2026 秋招大厂薪资汇总", parsedHtml.items[0].title)
        assertEquals("offerking", parsedHtml.items[0].author)

        val jsonBody = """
            {
              "article": [
                {"bname":"Talking","gid":888999,"title":"北邮周边美食清单","author":"foodie","postTime":"2026-12-25"}
              ],
              "pagination": {"page_current_count":1,"page_all_count":2}
            }
        """.trimIndent()
        val parsedJson = ByrHtmlParser.parseCollectedTopics(jsonBody, page = 1)
        assertEquals(1, parsedJson.items.size)
        assertTrue(parsedJson.hasNextPage)
        assertEquals("Talking", parsedJson.items[0].nodeName)
        assertEquals(888999, parsedJson.items[0].id)
        assertEquals("北邮周边美食清单", parsedJson.items[0].title)
        assertEquals("foodie", parsedJson.items[0].author)
    }

    @Test
    fun parseReferAndMail_handlesMobileListGenericTableAndJson() {
        val mobileReferHtml = """
            <div id="m_main">
              <ul class="list sec">
                <li class="no-read">
                  <div><a href="/refer/reply/read?index=15" _href="/article/Talking/112233">校园网升级通知</a></div>
                  <div><a href="/user/query/netadmin">netadmin</a> · 2026-12-26 14:20</div>
                </li>
              </ul>
            </div>
        """.trimIndent()
        val mobileRefers = ByrHtmlParser.parseReferList(mobileReferHtml, type = "reply", page = 1)
        assertEquals(1, mobileRefers.items.size)
        assertEquals(15, mobileRefers.items[0].index)
        assertEquals("Talking", mobileRefers.items[0].boardName)
        assertEquals(112233, mobileRefers.items[0].topicId)
        assertEquals("netadmin", mobileRefers.items[0].fromUser)
        assertTrue(mobileRefers.items[0].isUnread)

        val referJson = """
            {
              "article": [
                {"index":7,"board_name":"AI","group_id":445566,"title":"大模型推理优化","user":{"id":"researcher"},"is_read":false,"time":1798200000}
              ],
              "pagination": {"page_current_count":1,"page_all_count":1}
            }
        """.trimIndent()
        val jsonRefers = ByrHtmlParser.parseReferList(referJson, type = "at", page = 1)
        assertEquals(1, jsonRefers.items.size)
        assertEquals(7, jsonRefers.items[0].index)
        assertEquals("AI", jsonRefers.items[0].boardName)
        assertEquals(445566, jsonRefers.items[0].topicId)
        assertEquals("researcher", jsonRefers.items[0].fromUser)
        assertTrue(jsonRefers.items[0].isUnread)

        val mobileMailHtml = """
            <div id="m_main">
              <ul class="list sec">
                <li class="unread">
                  <div><a href="/mail/inbox/205">版主通知：精华区收录</a></div>
                  <div><a href="/user/query/bm">bm</a> 2026-12-26 15:00</div>
                </li>
              </ul>
            </div>
        """.trimIndent()
        val mobileMails = ByrHtmlParser.parseMailInbox(mobileMailHtml, page = 1)
        assertEquals(1, mobileMails.items.size)
        assertEquals(205, mobileMails.items[0].index)
        assertEquals("版主通知：精华区收录", mobileMails.items[0].title)
        assertEquals("bm", mobileMails.items[0].sender)
        assertTrue(mobileMails.items[0].isUnread)

        val mailJson = """
            {"mail":[{"index":301,"title":"JSON 站内信测试","user":{"id":"alice"},"is_read":false,"post_time":1798200000}]}
        """.trimIndent()
        val jsonMails = ByrHtmlParser.parseMailInbox(mailJson, page = 1)
        assertEquals(1, jsonMails.items.size)
        assertEquals(301, jsonMails.items[0].index)
        assertEquals("JSON 站内信测试", jsonMails.items[0].title)
        assertEquals("alice", jsonMails.items[0].sender)
        assertTrue(jsonMails.items[0].isUnread)
    }

    @Test
    fun parseReferAndMail_handlesSinglePostUrlsMultiBContentAndCheckboxRows() {
        // Real nForum AJAX fragment: first .b-content is toolbar, second .b-content has /article/{board}/single/{id}/0
        val desktopReferHtml = """
            <div class="b-head corner"><span class="n-left">回复我的</span></div>
            <div class="b-content"><div class="m-nav">全部已读</div></div>
            <div class="b-content">
              <table class="m-table">
                <tbody>
                  <tr class="no-read" _index="88">
                    <td class="title_1"><input type="checkbox" name="m_88" /></td>
                    <td class="title_2"><a href="/article/Talking/single/654321/0" class="m-read">食堂窗口测评回复</a></td>
                    <td class="title_3"><a href="/board/Talking">谈天说地</a></td>
                    <td class="title_4"><a href="/user/query/bupt_a">bupt_a</a></td>
                    <td class="title_5">2026-12-26 20:10:00</td>
                  </tr>
                </tbody>
              </table>
            </div>
        """.trimIndent()
        val desktopRefers = ByrHtmlParser.parseReferList(desktopReferHtml, type = "reply", page = 1)
        assertEquals(1, desktopRefers.items.size)
        assertEquals(88, desktopRefers.items[0].index)
        assertEquals("Talking", desktopRefers.items[0].boardName)
        assertEquals(654321, desktopRefers.items[0].topicId)
        assertEquals("食堂窗口测评回复", desktopRefers.items[0].title)
        assertEquals("bupt_a", desktopRefers.items[0].fromUser)
        assertTrue(desktopRefers.items[0].isUnread)

        // Mobile refer row with only /refer/reply/read?index=99 (no /article/ link)
        val mobileReferOnlyRead = """
            <div id="m_main">
              <ul class="list sec">
                <li class="no-read">
                  <div><a href="/refer/reply/read?index=99">移动版仅含 read 链接的回复提醒</a></div>
                  <div><a href="/board/Job">Job</a> | <a href="/user/query/hr1">hr1</a> | 2026-12-26</div>
                </li>
              </ul>
            </div>
        """.trimIndent()
        val readOnlyRefers = ByrHtmlParser.parseReferList(mobileReferOnlyRead, type = "reply", page = 1)
        assertEquals(1, readOnlyRefers.items.size)
        assertEquals(99, readOnlyRefers.items[0].index)
        assertEquals("Job", readOnlyRefers.items[0].boardName)
        assertEquals("/refer/reply/read?index=99", readOnlyRefers.items[0].readUrl)

        // Canonical thread resolution from single-post HTML
        val singleHtml = """
            <div class="t-pre"><a href="/article/Talking/650000">同主题阅读</a></div>
        """.trimIndent()
        val canonical = ByrHtmlParser.extractCanonicalArticleTarget(singleHtml, fallbackBoard = "Talking")
        assertEquals("Talking" to 650000, canonical)

        // Multi .b-content mail inbox with ajax_detail and checkbox-only mail row
        val desktopMailHtml = """
            <div class="b-content">已用空间 12%</div>
            <div class="b-content">
              <table class="m-table">
                <tbody>
                  <tr class="no-read">
                    <td class="title_1"><input type="checkbox" name="m_10" /></td>
                    <td class="title_2"><a href="/user/query/bob">bob</a></td>
                    <td class="title_3"><a href="/mail/inbox/ajax_detail/10.json">ajax_detail 站内信</a></td>
                    <td class="title_4">2026-12-26 21:00:00</td>
                  </tr>
                  <tr>
                    <td class="title_1"><input type="checkbox" name="m_9" value="9" /></td>
                    <td class="title_2"><a href="/user/query/eve">eve</a></td>
                    <td class="title_3"><a href="javascript:void(0)" class="mail-select">纯勾选框索引站内信</a></td>
                    <td class="title_4">2026-12-25 19:00:00</td>
                  </tr>
                </tbody>
              </table>
            </div>
        """.trimIndent()
        val mails = ByrHtmlParser.parseMailInbox(desktopMailHtml, page = 1)
        assertEquals(2, mails.items.size)
        assertEquals(10, mails.items[0].index)
        assertEquals("ajax_detail 站内信", mails.items[0].title)
        assertTrue(mails.items[0].isUnread)
        assertEquals(9, mails.items[1].index)
        assertEquals("纯勾选框索引站内信", mails.items[1].title)
        assertFalse(mails.items[1].isUnread)
    }

    @Test
    fun parseTopicDetail_filtersRelativeEmoticonsAvatarsNiceCommentsAndSignatureImages() {
        val html = """
            <div class="b-head"><span class="n-left">文章主题: 纯文字讨论贴</span></div>
            <div class="a-wrap corner" id="a70000">
              <div class="a-u-name"><a href="/user/query/opuser">opuser</a></div>
              <div class="a-u-img"><img src="//static.byr.cn/uploadFace/O/opuser.jpg" /></div>
              <span class="a-pos">楼主</span>
              <div class="a-content-wrap">
                发信人: opuser (小邮), 信区: Talking<br/>
                标  题: 纯文字讨论贴<br/>
                发信站: 北邮人论坛 (Sun Dec 27 06:00:00 2026), 站内<br/><br/>
                今天西土城食堂不错<img src="img/ubb/ema/12.gif" style="display:inline" />
                <img src="//static.byr.cn/img/ubb/emc/28.gif" alt="[emc28]" />
                <img src="/img/file/pdf.gif" />
                <img src="/img/face_default_m.jpg" />
                <img src="https://example.com/tiny.png" width="24" height="24" />
                <br/>
                --<br/>
                签名档里的图片：<img src="https://example.com/signature-banner.jpg" /><br/>
                ※ 来源:·北邮人论坛 http://bbs.byr.cn·[FROM: 10.128.0.*]
                <div class="a-nice-comment">
                  <div class="nc-item">
                    <img src="//static.byr.cn/uploadFace/B/bob.jpg" />
                    <img src="https://example.com/comment-img.jpg" />
                    <span>精彩回复内容</span>
                  </div>
                </div>
              </div>
            </div>
            <div class="a-wrap corner" id="a70001">
              <div class="a-u-name"><a href="/user/query/alice">alice</a></div>
              <span class="a-pos">沙发</span>
              <div class="a-content-wrap">
                发信人: alice (爱丽丝), 信区: Talking<br/>
                发信站: 北邮人论坛 (Sun Dec 27 06:05:00 2026), 站内<br/><br/>
                附上一张实拍图<br/>
                <a href="/att/Talking/70001/1024"><img src="/att/Talking/70001/1024" class="resizeable" /></a>
                <img src="https://pic.example.org/campus-photo.jpg" />
                <br/>--<br/>
                <img src="https://pic.example.org/sig-only.jpg" />
              </div>
            </div>
        """.trimIndent()

        val detail = ByrHtmlParser.parseTopicDetail(
            boardName = "Talking",
            topicId = 70000,
            html = html,
            requestedPage = 1
        )
        assertNotNull(detail)
        detail!!

        // OP had ONLY emoticons, icons, signature image, and nice-comment avatar/image -> must be empty
        assertTrue(detail.contentImages.isEmpty())
        assertFalse(detail.contentPlain.contains("精彩回复内容"))

        // Reply 1 had 1 real BYR attachment + 1 real body photo before "--" (and 1 signature image after "--")
        assertEquals(1, detail.replies.size)
        assertEquals(
            listOf(
                "https://bbs.byr.cn/att/Talking/70001/1024",
                "https://pic.example.org/campus-photo.jpg"
            ),
            detail.replies[0].images
        )
    }

    @Test
    fun parseByrDeepLink_parsesArticleBoardUserAndHashbangUrls() {
        assertEquals(
            ByrDeepLink.Topic("Talking", 6458957),
            parseByrDeepLink("https://bbs.byr.cn/article/Talking/6458957")
        )
        assertEquals(
            ByrDeepLink.Topic("Talking", 6458957),
            parseByrDeepLink("https://bbs.byr.cn/#!article/Talking/6458957?p=2")
        )
        assertEquals(
            ByrDeepLink.Topic("Talking", 6458957),
            parseByrDeepLink("https://m.byr.cn/article/Talking/6458957")
        )
        assertEquals(
            ByrDeepLink.Topic("Job", 123456),
            parseByrDeepLink("http://bbs.byr.cn/article/Job/single/123456/0")
        )
        assertEquals(
            ByrDeepLink.Board("Talking"),
            parseByrDeepLink("https://bbs.byr.cn/#!board/Talking")
        )
        assertEquals(
            ByrDeepLink.Member("Hcx1122"),
            parseByrDeepLink("https://bbs.byr.cn/user/query/Hcx1122")
        )
        assertEquals(null, parseByrDeepLink("https://example.com/article/Talking/6458957"))
    }

    @Test
    fun parseReplyQuoteContent_separatesInlineAndMultilineQuotesFromMainReply() {
        val inlineGlued = "请问你安调了多长时间呀【 在 Hcx1122 的大作中提到: 】: 能下 就是看运气 我是多大phd在读 有什么你可以问我"
        val parsedInline = ByrHtmlParser.parseReplyQuoteContent(inlineGlued)
        assertEquals("请问你安调了多长时间呀", parsedInline.mainText)
        assertNotNull(parsedInline.quote)
        assertEquals("Hcx1122", parsedInline.quote!!.author)
        assertEquals("", parsedInline.quote!!.nickname)
        assertEquals("能下 就是看运气 我是多大phd在读 有什么你可以问我", parsedInline.quote!!.content)

        val multiLine = """
            非常实用，感谢分享！
            【 在 opuser (小邮) 的大作中提到: 】
            : 正文内容第一行
            : 正文内容第二行
            : .................（以下省略）
        """.trimIndent()
        val parsedMulti = ByrHtmlParser.parseReplyQuoteContent(multiLine)
        assertEquals("非常实用，感谢分享！", parsedMulti.mainText)
        assertNotNull(parsedMulti.quote)
        assertEquals("opuser", parsedMulti.quote!!.author)
        assertEquals("小邮", parsedMulti.quote!!.nickname)
        assertEquals("正文内容第一行\n正文内容第二行", parsedMulti.quote!!.content)

        val quoteFirst = """
            【 在 alice (爱丽丝) 的大作中提到: 】
            : 明天几点集合？
            早上九点西门见！
        """.trimIndent()
        val parsedQuoteFirst = ByrHtmlParser.parseReplyQuoteContent(quoteFirst)
        assertEquals("早上九点西门见！", parsedQuoteFirst.mainText)
        assertEquals("alice", parsedQuoteFirst.quote?.author)
        assertEquals("明天几点集合？", parsedQuoteFirst.quote?.content)

        val plainReply = ByrHtmlParser.parseReplyQuoteContent("纯回复内容，没有引用")
        assertEquals("纯回复内容，没有引用", plainReply.mainText)
        assertEquals(null, plainReply.quote)
    }

    @Test
    fun byrTab_customVisibleTabsParsingAndRecommendLabel() {
        assertEquals("热点活动", ByrTab.RECOMMEND.label)
        assertEquals(ByrTab.defaultTabs, ByrTab.parseVisibleTabs(null))
        assertEquals(ByrTab.defaultTabs, ByrTab.parseVisibleTabs(""))
        assertEquals(ByrTab.defaultTabs, ByrTab.parseVisibleTabs("invalid_key,foo"))

        val custom = listOf(ByrTab.TALKING, ByrTab.TOPTEN, ByrTab.FAV)
        val encoded = ByrTab.encodeVisibleTabs(custom)
        assertEquals("Talking,topten,fav", encoded)
        assertEquals(custom, ByrTab.parseVisibleTabs(encoded))

        // Deduplicates and ignores unknown keys while keeping user order
        assertEquals(
            listOf(ByrTab.JOB, ByrTab.RECOMMEND),
            ByrTab.parseVisibleTabs("job,unknown,recommend,JOB")
        )
    }

    @Test
    fun parseBoardPage_extractsBoardPaginationAndIgnoresArticlePageLinks() {
        val multiPageHtml = """
            <div class="t-pre">
                <div class="page">
                    <ul class="pagination">
                        <li class="page-pre">贴数: 1200</li>
                        <li class="page-main">
                            <ol>
                                <li class="page-select"><a href="javascript:void(0)">1</a></li>
                                <li class="page-normal"><a href="/board/Talking?p=2">2</a></li>
                                <li class="page-normal"><a href="/board/Talking?p=40">40</a></li>
                                <li class="page-normal"><a title="下一页" href="/board/Talking?p=2">&gt;&gt;</a></li>
                            </ol>
                        </li>
                    </ul>
                </div>
            </div>
            <table class="board-list">
                <thead><tr><th></th><th>主题</th><th>发帖时间</th><th>作者</th><th>评</th><th>回复</th><th>最新回复</th><th>作者</th></tr></thead>
                <tbody>
                    <tr>
                        <td></td>
                        <td class="title_9">
                            <a href="/article/Talking/6458957">谈天说地测试帖</a>
                            <span class="threads-tab"><a href="/article/Talking/6458957?p=99">99</a></span>
                        </td>
                        <td class="title_10">10:00:00</td>
                        <td class="title_12"><a href="/user/query/alice">alice</a></td>
                        <td class="title_11"></td>
                        <td class="title_11">12</td>
                        <td class="title_10">10:05:00</td>
                        <td class="title_12"><a href="/user/query/bob">bob</a></td>
                    </tr>
                </tbody>
            </table>
        """.trimIndent()

        val page1 = ByrHtmlParser.parseBoardPage(multiPageHtml, boardName = "Talking", boardTitle = "谈天说地", requestedPage = 1)
        assertEquals(1, page1.items.size)
        assertEquals(1, page1.page)
        assertEquals(40, page1.totalPages)
        assertTrue(page1.hasNextPage)

        val lastPageHtml = """
            <div class="t-pre">
                <ul class="pagination">
                    <li class="page-main">
                        <ol>
                            <li class="page-normal"><a href="/board/Talking?p=1">1</a></li>
                            <li class="page-select"><a href="javascript:void(0)">2</a></li>
                        </ol>
                    </li>
                </ul>
            </div>
            <table class="board-list">
                <tbody>
                    <tr>
                        <td class="title_9"><a href="/article/Talking/100">最后一页帖子</a></td>
                        <td class="title_10">昨天</td>
                        <td class="title_12">user1</td>
                        <td class="title_11">3</td>
                    </tr>
                </tbody>
            </table>
        """.trimIndent()

        val lastPage = ByrHtmlParser.parseBoardPage(lastPageHtml, boardName = "Talking", requestedPage = 2)
        assertEquals(2, lastPage.page)
        assertEquals(2, lastPage.totalPages)
        assertFalse(lastPage.hasNextPage)
        assertEquals(null, lastPage.nextPageUrl)
        assertEquals("https://bbs.byr.cn/board/Talking?p=2", page1.nextPageUrl)
    }

    @Test
    fun parseBoardPage_rejectsServerBounceBackAndStripsPinnedRowsOnLaterPages() {
        val bouncedToPage1Html = """
            <div class="t-pre">
                <ul class="pagination">
                    <li class="page-main">
                        <ol>
                            <li class="page-select"><a href="javascript:void(0)">1</a></li>
                            <li class="page-normal"><a href="/board/Talking?p=2">2</a></li>
                        </ol>
                    </li>
                </ul>
            </div>
            <table class="board-list">
                <tbody>
                    <tr>
                        <td class="title_9"><a href="/article/Talking/6458957">第一页帖子</a></td>
                        <td class="title_10">10:00:00</td>
                        <td class="title_12">alice</td>
                        <td class="title_11">5</td>
                    </tr>
                </tbody>
            </table>
        """.trimIndent()

        val bounced = ByrHtmlParser.parseBoardPage(
            html = bouncedToPage1Html,
            boardName = "Talking",
            requestedPage = 2
        )
        assertTrue(bounced.items.isEmpty())
        assertEquals(1, bounced.page)
        assertFalse(bounced.hasNextPage)
        assertEquals(null, bounced.nextPageUrl)

        val page2WithPinnedHtml = """
            <div class="t-pre">
                <ul class="pagination">
                    <li class="page-main">
                        <ol>
                            <li class="page-normal"><a href="/board/Talking?p=1">1</a></li>
                            <li class="page-select"><a href="javascript:void(0)">2</a></li>
                            <li class="page-normal"><a href="/board/Talking?mode=2&amp;p=3">3</a></li>
                        </ol>
                    </li>
                </ul>
            </div>
            <table class="board-list">
                <tbody>
                    <tr class="top">
                        <td class="title_9"><a href="/article/Talking/10001">置顶公告</a></td>
                        <td class="title_10">2026-01-01</td>
                        <td class="title_12">admin</td>
                        <td class="title_11">0</td>
                    </tr>
                    <tr>
                        <td class="title_9"><a href="/article/Talking/6458000">第二页普通帖</a></td>
                        <td class="title_10">09:30:00</td>
                        <td class="title_12">bob</td>
                        <td class="title_11">8</td>
                    </tr>
                </tbody>
            </table>
        """.trimIndent()

        val page2 = ByrHtmlParser.parseBoardPage(
            html = page2WithPinnedHtml,
            boardName = "Talking",
            requestedPage = 2
        )
        assertEquals(2, page2.page)
        assertTrue(page2.hasNextPage)
        assertEquals("https://bbs.byr.cn/board/Talking?mode=2&p=3", page2.nextPageUrl)
        assertEquals(1, page2.items.size)
        assertEquals(6458000, page2.items[0].id)
        assertFalse(page2.items[0].isPinned)
    }

    @Test
    fun mergeBoardTopics_deduplicatesKeysPinnedReRowsAndIdenticalFingerprints() {
        val existing = listOf(
            com.example.data.model.TopicSummary(
                id = 10001,
                title = "版规必读",
                author = "admin",
                avatarUrl = "",
                nodeName = "Talking",
                nodeTitle = "谈天说地",
                replyCount = 0,
                lastTouchedText = "2026-01-01",
                isPinned = true
            ),
            com.example.data.model.TopicSummary(
                id = 20001,
                title = "沙河食堂新菜测评",
                author = "alice",
                avatarUrl = "",
                nodeName = "Talking",
                nodeTitle = "谈天说地",
                replyCount = 12,
                lastTouchedText = "10:00:00"
            )
        )

        val incoming = listOf(
            // Repeated pinned item on page 2 with different id
            com.example.data.model.TopicSummary(
                id = 10002,
                title = "另一个置顶帖",
                author = "admin",
                avatarUrl = "",
                nodeName = "Talking",
                nodeTitle = "谈天说地",
                replyCount = 0,
                lastTouchedText = "2026-01-02",
                isPinned = true
            ),
            // Exact duplicate topicKey (different board casing)
            com.example.data.model.TopicSummary(
                id = 20001,
                title = "沙河食堂新菜测评",
                author = "alice",
                avatarUrl = "",
                nodeName = "talking",
                nodeTitle = "谈天说地",
                replyCount = 13,
                lastTouchedText = "10:05:00"
            ),
            // Classic-mode Re: row for an already displayed thread
            com.example.data.model.TopicSummary(
                id = 20002,
                title = "Re: 沙河食堂新菜测评",
                author = "bob",
                avatarUrl = "",
                nodeName = "Talking",
                nodeTitle = "谈天说地",
                replyCount = 0,
                lastTouchedText = "10:06:00"
            ),
            // Same title+author+timestamp duplicate with different id
            com.example.data.model.TopicSummary(
                id = 20003,
                title = "沙河食堂新菜测评",
                author = "alice",
                avatarUrl = "",
                nodeName = "Talking",
                nodeTitle = "谈天说地",
                replyCount = 12,
                lastTouchedText = "10:00:00"
            ),
            // Legitimate new thread on page 2
            com.example.data.model.TopicSummary(
                id = 20004,
                title = "西土城图书馆自习位推荐",
                author = "carol",
                avatarUrl = "",
                nodeName = "Talking",
                nodeTitle = "谈天说地",
                replyCount = 5,
                lastTouchedText = "09:45:00"
            )
        )

        val merged = ByrHtmlParser.mergeBoardTopics(
            existing = existing,
            incoming = incoming,
            isSubsequentPage = true
        )
        assertEquals(listOf(10001, 20001, 20004), merged.map { it.id })
    }

    @Test
    fun parseTopicDetail_extractsByrAttachmentsRenderedAfterSignatureAndSourceFooter() {
        val jokePostHtml = """
            <div class="b-head"><span class="n-left">文章主题: 沙雕图 2026.12.28</span></div>
            <div class="a-wrap corner" id="a743400">
              <div class="a-u-name"><a href="/user/query/flyingwolf">flyingwolf</a></div>
              <div class="a-u-img"><img src="//static.byr.cn/uploadFace/F/flyingwolf.jpg" /></div>
              <span class="a-pos">楼主</span>
              <div class="a-content-wrap">
                发信人: flyingwolf (飞狼), 信区: Joke<br/>
                标  题: 沙雕图 2026.12.28<br/>
                发信站: 北邮人论坛 (Mon Dec 28 00:58:00 2026), 站内<br/><br/>
                .<br/>
                --<br/>
                签名档外链图片：<img src="https://example.com/sig-banner.png" /><br/>
                ※ 来源:·北邮人论坛 http://bbs.byr.cn·[FROM: 10.128.*.*]<br/><br/>
                <a target="_blank" href="//static.byr.cn/att/Joke/743400/101"><img src="//static.byr.cn/att/Joke/743400/101/large" class="resizeable" /></a><br/>
                <a target="_blank" href="/att/Joke/743400/102"><img src="/att/Joke/743400/102/middle" class="resizeable" /></a><br/>
                <a target="_blank" href="/att/Joke/743400/103">meme3.jpg</a><br/>
                <a target="_blank" href="/att/Joke/743400/104">notes.pdf</a>
              </div>
            </div>
            <div class="a-wrap corner" id="a743401">
              <div class="a-u-name"><a href="/user/query/flyingwolf">flyingwolf</a></div>
              <span class="a-pos">沙发</span>
              <div class="a-content-wrap">
                发信人: flyingwolf (飞狼), 信区: Joke<br/>
                发信站: 北邮人论坛 (Mon Dec 28 01:00:00 2026), 站内<br/><br/>
                .<br/>
                --<br/>
                ※ 来源:·北邮人论坛 http://bbs.byr.cn·[FROM: 10.128.*.*]<br/>
                <a target="_blank" href="/att/Joke/743401/201"><img src="/att/Joke/743401/201/large" class="resizeable" /></a>
              </div>
            </div>
        """.trimIndent()

        val detail = ByrHtmlParser.parseTopicDetail(
            boardName = "Joke",
            topicId = 743400,
            html = jokePostHtml,
            requestedPage = 1
        )
        assertNotNull(detail)
        detail!!

        assertEquals(
            listOf(
                "https://static.byr.cn/att/Joke/743400/101/large",
                "https://bbs.byr.cn/att/Joke/743400/102/middle",
                "https://bbs.byr.cn/att/Joke/743400/103"
            ),
            detail.contentImages
        )
        assertEquals(1, detail.replies.size)
        assertEquals(
            listOf("https://bbs.byr.cn/att/Joke/743401/201/large"),
            detail.replies[0].images
        )
    }
}
