package com.hfrc.ottnavigator.uhdextreme.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Strict-model tests using the exact shapes from `app/port/server/fixtures/panel.json` and the
 * t24 contract. Every case that must fail loudly uses [IngestException].
 */
class ModelsStrictTest {

    @Test
    fun `parses the fixture login with the exact wire types`() {
        val root = Json.parse(LOGIN_JSON) as JsonValue.Obj
        val account = XtreamAccount(
            userInfo = XtreamUserInfo.parse(root.obj("", "user_info"), "user_info"),
            serverInfo = XtreamServerInfo.parse(root.obj("", "server_info"), "server_info"),
        )
        assertEquals(1, account.userInfo.auth)
        assertEquals("1828323309", account.userInfo.expDate)
        assertEquals("1700000000", account.userInfo.createdAt)
        assertEquals("1", account.userInfo.maxConnections)
        assertEquals("0", account.userInfo.activeCons)
        assertEquals(listOf("m3u8", "ts", "rtmp"), account.userInfo.allowedOutputFormats)
        assertEquals("8080", account.serverInfo.port)
        assertEquals("25463", account.serverInfo.httpsPort)
        assertTrue(account.serverInfo.process)
        assertEquals(1796890000L, account.serverInfo.timestampNow)
    }

    @Test
    fun `rejects a numeric exp_date instead of coercing it`() {
        val broken = LOGIN_JSON.replace("\"exp_date\":\"1828323309\"", "\"exp_date\":1828323309")
        val root = Json.parse(broken) as JsonValue.Obj
        expect(IngestException.WRONG_TYPE) {
            XtreamUserInfo.parse(root.obj("", "user_info"), "user_info")
        }
    }

    @Test
    fun `rejects a missing and an extra user_info field`() {
        val missing = LOGIN_JSON.replace("\"is_trial\":\"0\",", "")
        expect(IngestException.MISSING_FIELD) {
            XtreamUserInfo.parse((Json.parse(missing) as JsonValue.Obj).obj("", "user_info"), "user_info")
        }
        val extra = LOGIN_JSON.replace(
            "\"max_connections\":\"1\",",
            "\"max_connections\":\"1\",\"unexpected\":true,",
        )
        expect(IngestException.EXTRA_FIELD) {
            XtreamUserInfo.parse((Json.parse(extra) as JsonValue.Obj).obj("", "user_info"), "user_info")
        }
    }

    @Test
    fun `parses categories with a string id and integer parent_id, keeping the separator`() {
        val array = Json.parse(CATEGORIES_JSON) as JsonValue.Arr
        val categories = array.objects("categories").mapIndexed { index, item ->
            XtreamCategory.parse(item, "categories[" + index + "]")
        }
        assertEquals(3, categories.size)
        assertEquals("101", categories[0].categoryId)
        assertEquals("NL┃ NEDERLAND 4K ULTRA", categories[0].categoryName)
        assertEquals(0, categories[0].parentId)
    }

    @Test
    fun `rejects a string parent_id and a missing category field`() {
        val stringParent = CATEGORIES_JSON.replace("\"parent_id\":0", "\"parent_id\":\"0\"")
        expect(IngestException.WRONG_TYPE) {
            XtreamCategory.parse((Json.parse(stringParent) as JsonValue.Arr).items[0], "categories[0]")
        }
        val missingName = """{"category_id":"101","parent_id":0}"""
        expect(IngestException.MISSING_FIELD) {
            XtreamCategory.parse(Json.parse(missingName), "categories[0]")
        }
    }

    @Test
    fun `parses live streams with integer ids and string timestamps`() {
        val array = Json.parse(STREAMS_JSON) as JsonValue.Arr
        val streams = array.objects("streams").mapIndexed { index, item ->
            XtreamLiveStream.parse(item, "streams[" + index + "]")
        }
        assertEquals(2, streams.size)
        assertEquals(1001, streams[0].streamId)
        assertEquals("1700000000", streams[0].added)
        assertEquals("101", streams[0].categoryId)
        assertEquals(1, streams[0].tvArchive)
        assertEquals(7, streams[0].tvArchiveDuration)
        assertTrue(streams[0].hasCatchUp)
        assertEquals(false, streams[1].hasCatchUp)
    }

    @Test
    fun `rejects a string stream_id`() {
        val broken = STREAMS_JSON.replace("\"stream_id\":1001", "\"stream_id\":\"1001\"")
        expect(IngestException.WRONG_TYPE) {
            XtreamLiveStream.parse((Json.parse(broken) as JsonValue.Arr).items[0], "streams[0]")
        }
    }

    @Test
    fun `real panel shape category_ids is_adult null custom_sid parses`() {
        val stream = XtreamLiveStream.parse(Json.parse(REAL_STREAM_JSON), "streams[0]")
        assertEquals(1001, stream.streamId)
        assertEquals("", stream.customSid)
        assertEquals(listOf("101", "104"), stream.categoryIds)
        assertEquals(0, stream.isAdult)
        assertEquals("101", stream.categoryId)
    }

    @Test
    fun `real panel nulls integer category ids and numeric string archive parse`() {
        val json = REAL_STREAM_JSON
            .replace("\"epg_channel_id\":\"npo1.nl\"", "\"epg_channel_id\":null")
            .replace("\"category_id\":\"101\"", "\"category_id\":null")
            .replace("[\"101\",\"104\"]", "[101,104]")
            .replace("\"tv_archive_duration\":7", "\"tv_archive_duration\":\"0\"")
        val stream = XtreamLiveStream.parse(Json.parse(json), "streams[0]")
        assertEquals("", stream.epgChannelId)
        assertEquals("", stream.categoryId)
        assertEquals(listOf("101", "104"), stream.categoryIds)
        assertEquals(0, stream.tvArchiveDuration)

        val nullCategories = REAL_STREAM_JSON.replace("[\"101\",\"104\"]", "null")
        val withoutCategories = XtreamLiveStream.parse(Json.parse(nullCategories), "streams[0]")
        assertEquals(emptyList<String>(), withoutCategories.categoryIds)
    }

    @Test
    fun `unknown extra stream field still fails`() {
        val broken = REAL_STREAM_JSON.replace("\"is_adult\":0", "\"is_adult\":0,\"unexpected\":true")
        expect(IngestException.EXTRA_FIELD) {
            XtreamLiveStream.parse(Json.parse(broken), "streams[0]")
        }
    }

    @Test
    fun `real optional stream fields keep their types`() {
        val badCategoryIds = REAL_STREAM_JSON.replace("[\"101\",\"104\"]", "\"101\"")
        expect(IngestException.WRONG_TYPE) {
            XtreamLiveStream.parse(Json.parse(badCategoryIds), "streams[0]")
        }
        val badIsAdult = REAL_STREAM_JSON.replace("\"is_adult\":0", "\"is_adult\":\"0\"")
        expect(IngestException.WRONG_TYPE) {
            XtreamLiveStream.parse(Json.parse(badIsAdult), "streams[0]")
        }
        val badCustomSid = REAL_STREAM_JSON.replace("\"custom_sid\":null", "\"custom_sid\":42")
        expect(IngestException.WRONG_TYPE) {
            XtreamLiveStream.parse(Json.parse(badCustomSid), "streams[0]")
        }
    }

    @Test
    fun `parses EPG listings and decodes their base64 title and description`() {
        val epg = EpgList.parse(Json.parse(EPG_JSON), "short_epg")
        assertEquals(1, epg.listings.size)
        assertEquals("Synthetic Morning News", epg.listings[0].title)
        assertEquals("Synthetic breakfast bulletin for contract tests.", epg.listings[0].description)
        assertEquals("1796882400", epg.listings[0].startTimestamp)
        assertEquals("npo1.nl", epg.listings[0].channelId)
    }

    @Test
    fun `rejects invalid base64 in an EPG title`() {
        val broken = EPG_JSON.replace("U3ludGhldGljIE1vcm5pbmcgTmV3cw==", "not-base64!")
        expect(IngestException.BASE64_INVALID) { EpgList.parse(Json.parse(broken), "short_epg") }
    }

    @Test
    fun `rejects an EPG listing with an extra field`() {
        val broken = EPG_JSON.replace("\"lang\":\"en\",", "\"lang\":\"en\",\"extra\":1,")
        expect(IngestException.EXTRA_FIELD) { EpgList.parse(Json.parse(broken), "short_epg") }
    }

    @Test
    fun `credentials reject a non-http base url`() {
        expect(IngestException.INVALID_BASE_URL) {
            XtreamCredentials("ftp://panel", "demo", "demo")
        }
        expect(IngestException.AUTH_FAILED) {
            XtreamCredentials("http://panel", " ", "demo")
        }
    }

    private fun expect(code: String, block: () -> Unit) {
        try {
            block()
            fail("expected IngestException " + code)
        } catch (e: IngestException) {
            assertEquals(code, e.code)
        }
    }

    companion object {
        val LOGIN_JSON: String = """
            {"user_info":{"username":"demo","password":"demo","message":"","auth":1,"status":"Active",
            "exp_date":"1828323309","is_trial":"0","active_cons":"0","created_at":"1700000000",
            "max_connections":"1","allowed_output_formats":["m3u8","ts","rtmp"]},
            "server_info":{"url":"127.0.0.1","port":"8080","https_port":"25463","rtmp_port":"25462",
            "server_protocol":"http","timezone":"Europe/Amsterdam","timestamp_now":1796890000,
            "time_now":"2026-12-10 05:26:40","process":true}}
        """.trimIndent()

        val CATEGORIES_JSON: String = """
            [{"category_id":"101","category_name":"NL┃ NEDERLAND 4K ULTRA","parent_id":0},
             {"category_id":"102","category_name":"AR┃ BEIN SPORTS 8K/4K","parent_id":0},
             {"category_id":"103","category_name":"ES┃ DEPORTES HD","parent_id":0}]
        """.trimIndent()

        val STREAMS_JSON: String = """
            [{"num":1,"name":"NL┃ NPO 1 4K ULTRA","stream_type":"live","stream_id":1001,
              "stream_icon":"https://icons.example.invalid/live/npo1.png","epg_channel_id":"npo1.nl",
              "added":"1700000000","category_id":"101","custom_sid":"","tv_archive":1,
              "direct_source":"","tv_archive_duration":7},
             {"num":2,"name":"NL┃ NPO 2 4K ULTRA","stream_type":"live","stream_id":1002,
              "stream_icon":"https://icons.example.invalid/live/npo2.png","epg_channel_id":"npo2.nl",
              "added":"1700000001","category_id":"101","custom_sid":"","tv_archive":0,
              "direct_source":"","tv_archive_duration":0}]
        """.trimIndent()

        /** The shape observed on the real panel in G3: category_ids array, is_adult int, null custom_sid. */
        val REAL_STREAM_JSON: String = """
            {"num":1,"name":"NL┃ NPO 1 4K ULTRA","stream_type":"live","stream_id":1001,
             "stream_icon":"https://icons.example.invalid/live/npo1.png","epg_channel_id":"npo1.nl",
             "added":"1700000000","category_id":"101","category_ids":["101","104"],
             "custom_sid":null,"tv_archive":1,"direct_source":"","tv_archive_duration":7,"is_adult":0}
        """.trimIndent()

        val EPG_JSON: String = """
            {"epg_listings":[{"id":"1","epg_id":"1","title":"U3ludGhldGljIE1vcm5pbmcgTmV3cw==",
            "lang":"en","start":"2026-12-10 06:00:00","end":"2026-12-10 07:00:00",
            "description":"U3ludGhldGljIGJyZWFrZmFzdCBidWxsZXRpbiBmb3IgY29udHJhY3QgdGVzdHMu",
            "channel_id":"npo1.nl","start_timestamp":"1796882400","stop_timestamp":"1796886000"}]}
        """.trimIndent()
    }
}
