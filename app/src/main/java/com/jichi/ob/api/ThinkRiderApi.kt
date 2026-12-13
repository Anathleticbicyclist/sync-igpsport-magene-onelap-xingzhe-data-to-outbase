package com.jichi.ob.api

import android.util.Log
import com.jichi.ob.model.ActivityRecord
import com.jichi.ob.model.DataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * 智骑 ThinkRider API（v9.7.5 移植自开发版 v9.7.5）
 *
 * 正式版定位：智骑仅作为「数据来源（下载）」，数据统一上传到 Outbase；
 * 因此只移植 登录/校验/拉列表/下载 origin.fit 四条链路，双向上传（PreImport/Import4Web）不移植。
 *
 * 认证: JWT Bearer token（账号密码 login 获取，纯 API 无需浏览器）
 * 登录: POST https://test.powerfun.com/NoAuth/v1/Login?Phone=&Pwd=（query 传参）
 *        → {data:{Token, Id, NickName}}
 * 列表: GET  https://test.powerfun.com/ApiNew/Map/MyRoutes?pageIndex=N&pageSize=M
 * 下载: GET  https://file.thinkrider.com/server/release/Content/MapFile/Route/{id}/origin.fit
 *
 * 一期范围如实标注：仅「我的路线」（含导入件）；训练记录（MapRouteRecord）列表 API 待补。
 */
class ThinkRiderApi {

    companion object {
        private const val TAG = "ThinkRiderApi"
        private const val API_BASE = "https://test.powerfun.com"
        private const val FILE_BASE = "https://file.thinkrider.com"
        private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(300, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    data class LoginResult(val token: String, val userId: String, val nickname: String)

    /**
     * 账号密码登录。POST /NoAuth/v1/Login?Phone=&Pwd=（query 传参，实测服务端字段名 Phone/Pwd）。
     * 返回 data.Token（JWT）/data.Id/data.NickName。
     */
    suspend fun login(phone: String, pwd: String): LoginResult? = withContext(Dispatchers.IO) {
        try {
            val url = "$API_BASE/NoAuth/v1/Login?Phone=${android.net.Uri.encode(phone)}&Pwd=${android.net.Uri.encode(pwd)}"
            val req = Request.Builder()
                .url(url)
                .addHeader("User-Agent", UA)
                .post(ByteArray(0).toRequestBody(null))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string() ?: return@withContext null
                Log.d(TAG, "login HTTP ${resp.code}: ${body.take(200)}")
                if (resp.code != 200) return@withContext null
                val json = try { JSONObject(body) } catch (_: Exception) { null } ?: return@withContext null
                val data = json.optJSONObject("data") ?: return@withContext null
                val token = data.optString("Token").takeIf { it.isNotBlank() } ?: return@withContext null
                LoginResult(
                    token = token,
                    userId = data.optString("Id"),
                    nickname = data.optString("NickName").ifBlank { "智骑用户" }
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "login error", e)
            null
        }
    }

    /** 校验 token：拉一页我的路线，HTTP 200 且 data 为数组即有效 */
    suspend fun validateToken(token: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$API_BASE/ApiNew/Map/MyRoutes?pageIndex=0&pageSize=1")
                .addHeader("Authorization", "Bearer $token")
                .addHeader("User-Agent", UA)
                .get().build()
            client.newCall(req).execute().use { resp ->
                if (resp.code != 200) return@withContext false
                val body = resp.body?.string() ?: return@withContext false
                val json = try { JSONObject(body) } catch (_: Exception) { null } ?: return@withContext false
                json.optJSONArray("data") != null
            }
        } catch (e: Exception) {
            Log.w(TAG, "validateToken error: ${e.message}")
            false
        }
    }

    /** 昵称：无独立 userinfo 接口，登录后由调用方缓存；此处兜底 */
    suspend fun getUsername(token: String): String? = withContext(Dispatchers.IO) {
        if (validateToken(token)) "智骑用户" else null
    }

    /**
     * 我的路线列表（MyRoutes）。pageIndex 为页码（0 起），映射 skip/limit。
     * 一期范围：仅路线（含导入件）；训练记录（MapRouteRecord）列表 API 待补。
     */
    suspend fun getActivities(token: String, skip: Int, limit: Int): List<ActivityRecord> =
        withContext(Dispatchers.IO) {
            try {
                val page = if (limit > 0) skip / limit else 0
                val req = Request.Builder()
                    .url("$API_BASE/ApiNew/Map/MyRoutes?pageIndex=$page&pageSize=$limit")
                    .addHeader("Authorization", "Bearer $token")
                    .addHeader("User-Agent", UA)
                    .get().build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string() ?: return@withContext emptyList()
                    if (resp.code != 200) {
                        Log.w(TAG, "getActivities HTTP ${resp.code}: ${body.take(150)}")
                        return@withContext emptyList()
                    }
                    val json = try { JSONObject(body) } catch (_: Exception) { null }
                        ?: return@withContext emptyList()
                    val arr = json.optJSONArray("data") ?: return@withContext emptyList()
                    val out = ArrayList<ActivityRecord>(arr.length())
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optLong("Id", -1L)
                        if (id <= 0) continue
                        val createTime = o.optString("CreateTime")     // ISO8601
                        out.add(
                            ActivityRecord(
                                id = id.toString(),
                                title = o.optString("Name").ifBlank { "智骑路线$id" },
                                startTime = createTime,
                                distance = o.optDouble("Distance", 0.0),   // km（实测单位）
                                duration = 0,                              // 列表无时长字段（如实 0）
                                source = DataSource.THINKRIDER,
                                extra = o.optString("ElevationPath"),      // data.json 直链（兜底线索）
                                startTimeMs = parseIsoMs(createTime),
                                sportType = null
                            )
                        )
                    }
                    out
                }
            } catch (e: Exception) {
                Log.e(TAG, "getActivities error", e)
                emptyList()
            }
        }

    /** 下载 origin.fit 原件（全轨迹，保留设备原生消息布局；上传 Outbase 走原始字节） */
    suspend fun downloadFit(token: String, routeId: String): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$FILE_BASE/server/release/Content/MapFile/Route/$routeId/origin.fit")
                .addHeader("Authorization", "Bearer $token")
                .addHeader("User-Agent", UA)
                .get().build()
            client.newCall(req).execute().use { resp ->
                val bytes = resp.body?.bytes()
                if (resp.code != 200 || bytes == null || bytes.isEmpty()) {
                    Log.w(TAG, "downloadFit HTTP ${resp.code} route=$routeId")
                    return@withContext null
                }
                bytes
            }
        } catch (e: Exception) {
            Log.e(TAG, "downloadFit error", e)
            null
        }
    }

    /** ISO8601 → 毫秒时间戳（解析失败返回 0） */
    private fun parseIsoMs(s: String?): Long {
        if (s.isNullOrBlank()) return 0L
        val t = s.trim().replace("Z", "+0000")
        for (pat in listOf("yyyy-MM-dd'T'HH:mm:ss.SSSZ", "yyyy-MM-dd'T'HH:mm:ssZ", "yyyy-MM-dd'T'HH:mm:ss.SSS", "yyyy-MM-dd'T'HH:mm:ss")) {
            try {
                val f = SimpleDateFormat(pat, Locale.US)
                f.timeZone = TimeZone.getTimeZone("UTC")
                return f.parse(t)?.time ?: 0L
            } catch (_: Exception) { }
        }
        return 0L
    }
}
