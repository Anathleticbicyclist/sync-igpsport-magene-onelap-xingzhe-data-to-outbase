package com.jichi.ob

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.jichi.ob.api.*
import com.jichi.ob.model.ActivityRecord
import com.jichi.ob.model.DownloadSupport
import com.jichi.ob.model.DataSource
import com.jichi.ob.model.UploadSupport
import com.jichi.ob.util.PrefsManager
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * v7.5.5: 后台自动同步Worker（WorkManager调度）
 * v7.5.6: 修复闪退(manifest前台服务声明)、关闭后通知不消失(onStopped取消)、
 *         增强状态栏信息(源→目标、间隔、最近检测日期与状态、下次检测时间)
 *
 * 替代原AutoSyncService前台Service方案：
 * - 系统调度，跨开机自动恢复，Doze/省电模式下仍可执行
 * - 最低间隔15分钟（PeriodicWorkRequest限制）
 * - 实际执行时间由系统优化，不保证精确
 */
class AutoSyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    companion object {
        private const val TAG = "AutoSyncWorker"
        private const val NOTIF_ID_FOREGROUND = 1002
        private const val NOTIF_ID_SUMMARY = 1003
        private const val CHANNEL_ID = "jichi_ob_autosync"
        const val WORK_TAG = "jichi_ob_autosync_work"

        /** 全局同步互斥：避免后台自动同步与前台手动同步并发执行 */
        @Volatile
        var syncing: Boolean = false

        /** 取消所有自动同步通知（关闭自动同步时调用） */
        fun cancelAllNotifications(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NOTIF_ID_FOREGROUND)
            nm.cancel(NOTIF_ID_SUMMARY)
        }
    }

    private val prefs = PrefsManager(applicationContext)
    private val igpsportApi = IgpsportApi()
    private val xingzheApi = XingzheApi()
    private val mageneApi = MageneApi()
    private val blackbirdApi = BlackbirdApi()
    private val brytonApi = BrytonApi()
    private val garminApi = GarminApi()
    private val corosApi = CorosApi()
    private val wahooApi = WahooApi()
    private val mywhooshApi = MyWhooshApi()
    private val zwiftApi = ZwiftApi()
    private val keepApi = KeepApi()
    private val codoonApi = CodoonApi()
    private val zeppApi = ZeppApi()
    private val komootApi = KomootApi()
    private val suuntoApi = SuuntoApi()
    private val thinkriderApi = ThinkRiderApi()
    private val uploadEngine = UploadEngine(applicationContext)

    override suspend fun doWork(): Result {
        createNotificationChannel()
        if (syncing) {
            Log.d(TAG, "手动同步进行中，跳过本次自动同步")
            // v7.6.9: 跳过也要留痕，避免"假同步"用户无感知
            plog("⏭️ 自动同步被跳过：手动同步正在进行中")
            // v8.1.0: 跳过也发通知，用户可感知自动同步确实执行过
            postSkipNotification("手动同步正在进行中，本次自动同步已跳过")
            return Result.success()
        }

        // v8.0.0 正式版: 多对一 Outbase —— 后台自动同步从多来源读取 → 上传 Outbase
        val sources = prefs.getLastSources()
            .mapNotNull { DataSource.fromShortName(it) }
            .filter { prefs.isLoggedIn(it) && DownloadSupport.fromDataSource(it).available }
        if (sources.isEmpty()) {
            plog("⏭️ 自动同步: 未选择可用的数据来源")
            postSkipNotification("未选择可用的数据来源，本次自动同步已跳过")
            return Result.success()
        }
        val target = DataSource.OUTBASE
        if (!prefs.isLoggedIn(target)) {
            plog("⏭️ 自动同步: Outbase未登录，跳过")
            postSkipNotification("Outbase 未登录，本次自动同步已跳过")
            return Result.success()
        }
        val targets = listOf(target)
        val sourceNames = sources.joinToString("、") { it.displayName }
        val intervalSec = prefs.getAutoInterval().coerceAtLeast(900)
        val intervalMin = intervalSec / 60
        val targetNames = target.displayName

        // v7.5.7: setForeground()在部分ROM(如vivo OriginOS+Android16)可能抛异常导致闪退
        // 包进try-catch，失败时降级为普通通知，保证不闪退
        var foregroundOk = false
        try {
            setForeground(createForegroundInfo(
                "正在检测: $sourceNames→$targetNames",
                sources.first(), target, intervalMin
            ))
            foregroundOk = true
            Log.d(TAG, "setForeground成功")
        } catch (e: Exception) {
            Log.e(TAG, "setForeground失败，降级为普通通知: ${e.message}", e)
            // 降级：发普通通知（不可保持后台存活，但不闪退）
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ID_FOREGROUND, buildForegroundNotification(
                "正在检测: $sourceNames→$targetNames",
                sources.first(), target, intervalMin
            ))
        }

        return try {
            // v8.4.0: 任务级自动同步统一调度——存在启用的 autoSync 任务时优先按任务执行（多来源→Outbase），否则回退全局批量
            val autoTasks = prefs.getTasks().filter { it.enabled && it.autoSync }
            if (autoTasks.isNotEmpty()) {
                var totalSynced = 0; var totalSkipped = 0; var totalFailed = 0
                val successDetails = mutableListOf<String>()
                val failedDetails = mutableListOf<String>()
                val taskLines = mutableListOf<String>()
                for (task in autoTasks) {
                    val srcs = task.sources.mapNotNull { DataSource.fromShortName(it) }.distinct()
                    val tgts = task.targets.mapNotNull { DataSource.fromShortName(it) }.distinct()
                    var tSynced = 0; var tSkipped = 0; var tFailed = 0
                    // v8.4.5: 各来源明细统计（对齐开发版 v8.4.7）
                    val perSource = mutableMapOf<String, IntArray>()  // source.shortName -> [dl, skip, fail]
                    for (s in srcs) {
                        val r = doSync(listOf(s), tgts)
                        tSynced += r.synced; tSkipped += r.skipped; tFailed += r.failed
                        perSource[s.shortName] = intArrayOf(r.synced, r.skipped, r.failed)
                        successDetails += r.successDetails
                        failedDetails += r.failedDetails
                    }
                    totalSynced += tSynced; totalSkipped += tSkipped; totalFailed += tFailed
                    val tgtNames = tgts.joinToString("、") { it.displayName }
                    taskLines.add("${task.name}: ${srcs.joinToString("、") { it.displayName }}→$tgtNames · 新${tSynced} 跳${tSkipped} 败${tFailed}")
                    // v8.4.5: 后台任务跑完更新 lastRun + 各平台明细 JSON（对齐开发版 v8.4.7）
                    val detailJson = org.json.JSONObject().apply {
                        put("scanned", tSynced + tSkipped + tFailed)
                        perSource.forEach { (k, v) ->
                            put(k, org.json.JSONObject().apply {
                                put("dl", v[0]); put("up", v[0]); put("fail", v[2])
                            })
                        }
                        tgts.forEach { t ->
                            val existing = optJSONObject(t.shortName)
                            if (existing != null) existing.put("up", tSynced)
                            else put(t.shortName, org.json.JSONObject().apply { put("up", tSynced) })
                        }
                    }.toString()
                    prefs.upsertTask(task.copyRun(tSynced, tSkipped, tFailed, detailJson))
                }
                prefs.setLastAutoSyncTime(System.currentTimeMillis())
                prefs.setLastAutoSyncResult("任务: 新上传$totalSynced 条")
                try {
                    updateForeground("任务同步完成: 新上传$totalSynced 条", sources.first(), target, intervalMin)
                    val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    val pendingIntent = getLaunchPendingIntent()
                    val hasFail = totalFailed > 0
                    val statusLine = buildString {
                        if (totalSynced > 0) append("✅ 新上传${totalSynced}条")
                        if (totalSynced > 0 && hasFail) append(" · ")
                        if (hasFail) append("❌ 失败${totalFailed}条")
                        if (totalSynced == 0 && !hasFail) append("📋 无新记录")
                        if (totalSkipped > 0) append(" · 跳过${totalSkipped}")
                    }
                    val detail = buildString {
                        taskLines.forEach { append("$it\n") }
                        if (successDetails.isNotEmpty()) {
                            append("✅ 明细:\n")
                            successDetails.take(10).forEach { append(" · $it\n") }
                            if (successDetails.size > 10) append(" · …共${successDetails.size}条\n")
                        }
                        if (failedDetails.isNotEmpty()) {
                            append("❌ 失败:\n")
                            failedDetails.take(10).forEach { append(" · $it\n") }
                            if (failedDetails.size > 10) append(" · …共${failedDetails.size}条\n")
                        }
                        if (totalSkipped > 0) append("⏭️ 跳过 ${totalSkipped} 条（已在同步记忆）\n")
                        append("间隔${intervalMin}分钟 | 下次约${intervalMin}分钟后")
                    }
                    val taskNames = autoTasks.joinToString("、") { it.name }
                    val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                        .setContentTitle(if (hasFail) "迈向Ob 任务同步（部分失败）" else "迈向Ob 任务同步")
                        .setContentText("$statusLine · ${autoTasks.size}个任务")
                        .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
                        .setSmallIcon(if (hasFail) android.R.drawable.stat_notify_error else android.R.drawable.ic_popup_sync)
                        .setAutoCancel(true)
                        .setContentIntent(pendingIntent)
                        .setPriority(NotificationCompat.PRIORITY_LOW)
                        .build()
                    nm.notify(NOTIF_ID_SUMMARY, notification)
                } catch (_: Exception) {}
                return Result.success()
            }

            val result = doSync(sources, targets)

            // 记录最近同步信息
            prefs.setLastAutoSyncTime(System.currentTimeMillis())
            prefs.setLastDetectedDate(result.detectedDate)
            val resultText = if (result.synced > 0) "新上传${result.synced}条" else "无最新(已上传)"
            prefs.setLastAutoSyncResult(resultText)

            // 同步完成后发摘要通知（可手动清除，显示最近状态+下次检测时间）
            postSummaryNotification(sources.first(), target, intervalMin, result, targetNames)

            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Auto sync error", e)
            plog("❌ 自动同步出错: ${e.message?.take(60)}")
            try {
                updateForeground("同步出错: ${e.message?.take(30) ?: "未知"}", sources.first(), target, intervalMin)
                // v7.6.9: 失败也发通知，避免"假同步"用户无感知
                postFailureNotification(e.message?.take(60) ?: "未知错误", sources.first(), targetNames)
            } catch (_: Exception) {}
            Result.retry()
        } finally {
            // v7.5.6: Worker正常结束或被取消(用户关闭自动同步)时，取消前台通知
            // CoroutineWorker.onStopped是final不可override，用finally替代
            try {
                val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(NOTIF_ID_FOREGROUND)
            } catch (_: Exception) {}
        }
    }

    private data class AutoSyncResult(
        val synced: Int, val skipped: Int, val failed: Int,
        val lastTitle: String, val detectedDate: String,
        val failedDetails: MutableList<String> = mutableListOf(),
        val successDetails: MutableList<String> = mutableListOf(),
        val skippedDetails: MutableList<String> = mutableListOf()
    )

    /** v7.6.9: 自动同步日志统一加[自动]前缀，与手动同步区分 */
    private fun plog(msg: String) = prefs.appendPersistLog("[自动] $msg")

    /** v7.6.9: 迈金列表401自动刷新token后重试一次（v9.6.6: 仅 MageneAuthException 触发刷新，403 风控不重试） */
    private suspend fun getMageneActivitiesWithRefresh(token: String, skip: Int, limit: Int): List<ActivityRecord> {
        try {
            return mageneApi.getActivities(token, skip, limit)
        } catch (e: MageneApi.MageneAuthException) {
            val refresh = prefs.getMageneRefreshToken()
            if (!refresh.isNullOrEmpty()) {
                val fresh = mageneApi.refreshToken(refresh)
                if (fresh != null) {
                    prefs.saveMageneToken(fresh.first)
                    // 服务端下发新轮换令牌才覆盖，未下发时保留旧值
                    fresh.second?.let { prefs.saveMageneRefreshToken(it) }
                    plog("🔄 迈金登录已过期，自动刷新token后重试")
                    return mageneApi.getActivities(fresh.first, skip, limit)
                }
            }
            throw e
        } catch (e: MageneApi.MageneRiskControlException) {
            plog("⚠️ 迈金风控未解除，本平台跳过重试: ${e.message}")
            throw e
        }
    }

    /** v8.0.0 正式版: 多对一 Outbase —— 多来源依次拉取 → 统一上传 Outbase */
    private suspend fun doSync(sources: List<DataSource>, targets: List<DataSource>): AutoSyncResult {
        // v8.0.0: 目标固定 Outbase（多对一）
        val validTargets = targets.filter { t ->
            prefs.isLoggedIn(t) && UploadSupport.fromDataSource(t).available && t != DataSource.BRYTON
        }
        if (validTargets.isEmpty()) {
            plog("⏭️ 自动同步: 无可用目标（Outbase未登录）")
            return AutoSyncResult(0, 0, 0, "", "无记录")
        }
        val validTargetNames = validTargets.joinToString("、") { it.displayName }
        val sourceNames = sources.joinToString("、") { it.displayName }
        // v7.6.9: 自动同步过程写入持久日志，用户可在同步页查看
        com.jichi.ob.api.GarminApi.setAppContext(applicationContext)  // v8.2.0: 佳明429风控冷却持久化（后台自动同步也生效）
        plog("⏰ 自动同步开始: $sourceNames → $validTargetNames")
        syncing = true
        try {
            var synced = 0
            var skipped = 0
            var failed = 0
            val statMap = HashMap<String, IntArray>()
            var lastTitle = ""
            var detectedDate = "无记录"
            val failedDetails = mutableListOf<String>()
            val successDetails = mutableListOf<String>()
            val skippedDetails = mutableListOf<String>()
            for (source in sources) {
                val sourceCred = prefs.getCredential(source) ?: run {
                    plog("❌ 自动同步: [${source.displayName}] 未登录")
                    continue
                }
                plog("📥 [${source.displayName}] 获取活动列表...")
                val activities = try {
                    when (source) {
                        DataSource.IGPSPORT -> igpsportApi.getActivities(sourceCred, 0, 8)
                        DataSource.IGPSPORT_INT -> igpsportApi.getActivitiesInternational(sourceCred, 0, 8)
                        DataSource.XINGZHE -> xingzheApi.getActivities(sourceCred, 0, 8)
                        DataSource.MAGENE -> getMageneActivitiesWithRefresh(sourceCred, 0, 8)
                        DataSource.BLACKBIRD -> blackbirdApi.getActivities(sourceCred, 0, 8)
                        DataSource.BRYTON -> brytonApi.getActivities(sourceCred, 0, 8)
                        // v8.1.2: 自动同步数据源扩展到10个（对齐开发体验版 v7.8.3）
                        DataSource.GARMIN_COM -> garminApi.getActivities(source, sourceCred, 0, 8)
                        DataSource.GARMIN_CN -> garminApi.getActivities(source, sourceCred, 0, 8)
                        DataSource.COROS_CN -> corosApi.getActivities(sourceCred, 0, 8, DataSource.COROS_CN)
                        DataSource.COROS_INT -> corosApi.getActivities(sourceCred, 0, 8, DataSource.COROS_INT)
                        DataSource.WAHOO -> getWahooActivitiesWithRefresh(sourceCred, 0, 8)
                        DataSource.MYWHOOSH -> mywhooshApi.getActivities(sourceCred, prefs.getMywhooshWhooshId() ?: "", 0, 8)
                        DataSource.ZWIFT -> getZwiftActivitiesWithRefresh(sourceCred, prefs.getZwiftPlayerId(), prefs.getZwiftRefreshToken(), 0, 8)
                        DataSource.KEEP -> keepApi.getActivities(sourceCred, 0, 8)
                        DataSource.CODOON -> codoonApi.getActivities(sourceCred, prefs.getCodoonUserId() ?: "", 0, 8)
                        DataSource.ZEPP -> zeppApi.getActivities(sourceCred, prefs.getZeppUserId() ?: "", 0, 8)
                        DataSource.KOMOT -> {
                            val email = prefs.getKomootAccount()
                            if (email.isNullOrEmpty()) emptyList() else komootApi.getActivities(email, sourceCred, 0, 8)
                        }
                        DataSource.SUUNTO -> suuntoApi.getActivities(sourceCred, prefs.getSuuntoSubscriptionKey() ?: "", 0, 8)
                        DataSource.THINKRIDER -> thinkriderApi.getActivities(sourceCred, 0, 8)
                        else -> emptyList()
                    }
                } catch (e: Exception) {
                    plog("❌ [${source.displayName}] 获取列表失败 ${e.message?.take(60)}")
                    continue
                }
                plog("📋 [${source.displayName}] 获取到 ${activities.size} 条活动")
                // v8.4.2: 列表写入缓存库（登录页条数徽标数据源）
                try {
                    com.jichi.ob.util.ActivityCache.get(applicationContext).upsertBatch(source.shortName, activities.map {
                        com.jichi.ob.util.ActivityCache.Entry(
                            id = it.id, platform = source.shortName,
                            startTime = if (it.startTimeMs > 0) it.startTimeMs else com.jichi.ob.util.ActivityCache.parseStartTimeMs(it.startTime),
                            type = it.title, title = it.title, distanceKm = it.distance, durationSec = it.duration,
                            filename = "", extra = it.extra ?: ""
                        )
                    })
                } catch (_: Exception) {}
                // 记录源平台最新活动日期（用于通知显示"最近检测的运动日期"）
                activities.firstOrNull()?.let { detectedDate = it.startTime }
                // v8.6.5: 取消 take(5) 截断——修复"积累>5条新记录时只有最新5条被同步、更早记录被饿死"问题。
                // isSynced 记忆逐条判断保证已同步的不重复处理，全量遍历无重复风险。
                for (record in activities) {
                    try {
                        // v8.1.0: 日期截止过滤 —— 开启后自动同步也只同步指定日期之前的数据
                        if (prefs.isDateCutoffEnabled()) {
                            val cutoff = prefs.getCutoffDate()
                            if (cutoff.isNotBlank() && !isBeforeCutoffDate(record.startTime, cutoff)) {
                                skipped++
                                plog("⏭️ 日期过滤跳过(≥$cutoff): ${record.title.take(20)}")
                                continue
                            }
                        }
                        // v7.6.9: 自动同步保持【纯增量】（不读"忽略记忆"开关）——强制重传只作用于手动同步。
                        // 自动同步本质是增量同步新记录。
                        val pendingTargets = validTargets.filter { t ->
                            !prefs.isSynced("${source.shortName}_${record.id}_to_${t.shortName}")
                        }
                        if (pendingTargets.isEmpty()) {
                            skipped++
                            plog("⏭️ 已同步跳过: ${record.title.take(20)}")
                            continue
                        }
                        val data = downloadActivity(source, sourceCred, record)
                        if (data == null || data.size < 100) {
                            failed++
                            plog("❌ 下载失败: ${record.title.take(20)}")
                            failedDetails.add("下载失败:${record.title.take(10)}")
                            continue
                        }
                        plog("⬇️ 下载: ${record.title.take(20)} (${data.size}字节)")
                        for (target in pendingTargets) {
                            val syncKey = "${source.shortName}_${record.id}_to_${target.shortName}"
                            var targetCred = prefs.getCredential(target) ?: continue
                            plog("📤 上传到 ${target.displayName}...")
                            val result = uploadEngine.upload(target, targetCred, data, record, emptyMap())
                            if (result.success) {
                                prefs.addSyncedId(syncKey)
                                synced++
                                statMap.getOrPut(source.shortName){IntArray(3)}[0]++
                                lastTitle = record.title.take(15)
                                successDetails.add("${formatDate(record.startTime)} ${record.title.take(20)} → ${target.displayName}")
                                plog("✅ 上传成功: ${target.displayName} - ${record.title.take(20)}")
                                updateForeground(
                                    "已上传${synced}条: ${record.title.take(12)}",
                                    source, target, intervalMin = prefs.getAutoInterval().coerceAtLeast(900) / 60
                                )
                            } else if (result.skipped) {
                                skipped++
                                statMap.getOrPut(source.shortName){IntArray(3)}[1]++
                                prefs.addSyncedId(syncKey)
                                skippedDetails.add("${formatDate(record.startTime)} ${record.title.take(20)} → ${target.displayName}")
                                plog("⏭️ 已存在跳过: ${target.displayName}")
                            } else if (result.pending) {
                                // v8.6.5: 已上传但目标端"待处理/未确认入库"——不写已同步记忆，下次自动同步重试；
                                // OB端处理完会返回"已存在"→记已同步，保证最终一致，不再静默假成功。
                                skipped++
                                statMap.getOrPut(source.shortName){IntArray(3)}[1]++
                                skippedDetails.add("${formatDate(record.startTime)} ${record.title.take(20)} → ${target.displayName}（已上传待确认）")
                                plog("🕐 已上传待确认: ${target.displayName} - ${result.message.take(60)}")
                            } else {
                                failed++
                                statMap.getOrPut(source.shortName){IntArray(3)}[2]++
                                failedDetails.add("${record.title.take(12)}→${target.displayName}:${result.message.take(20)}")
                                plog("❌ 上传失败: ${target.displayName} - ${result.message.take(60)}")
                            }
                            delay(200)
                        }
                    } catch (e: Exception) {
                        failed++
                        failedDetails.add(e.message?.take(20) ?: "未知")
                        Log.w(TAG, "AutoSync item error", e)
                        plog("❌ 自动同步单条异常: ${e.message?.take(50)}")
                    }
                }
            }
            plog("📊 自动同步完成: 成功$synced / 跳过$skipped / 失败$failed")
            try {
                val cache = com.jichi.ob.util.ActivityCache.get(applicationContext)
                for ((p, arr) in statMap) {
                    cache.addPlatformStat(p, arr[0], arr[1], arr[2], System.currentTimeMillis())
                    cache.addPlatformLog(p, "导出", "自动同步→Outbase 成功${arr[0]} 跳过${arr[1]} 失败${arr[2]}")
                }
            } catch (_: Exception) {}
            return AutoSyncResult(synced, skipped, failed, lastTitle, detectedDate, failedDetails, successDetails, skippedDetails)
        } finally {
            syncing = false
        }
    }

    private suspend fun downloadActivity(source: DataSource, cred: String, record: ActivityRecord): ByteArray? {
        return when (source) {
            DataSource.IGPSPORT -> igpsportApi.downloadFitFile(cred, record.id, record.extra)
            DataSource.XINGZHE -> { val (bytes, _) = xingzheApi.downloadGpxOrFit(cred, record.id); bytes }
            DataSource.MAGENE -> {
                try {
                    val result = mageneApi.downloadFit(cred, record.id)
                    // v8.5.9: 与手动同步一致——迈金两个通道分别由独立开关控制：
                    // ① 七牛云直链(durl)：绝大多数为 WGS-84，建议关闭（默认关）
                    // ② fit_content 接口：绝大多数为 GCJ-02，建议开启（默认开）
                    // 后台无WebView，用纯Kotlin实现FitGcj02Fixer（算法与WebView版magene_fix.js完全一致）
                    if (result.fromFitContent) {
                        if (prefs.isMageneFitContentGcj02Convert() && isFit(result.data)) {
                            plog("🔄 迈金fit_content(GCJ-02)坐标转WGS84...")
                            val fixed = com.jichi.ob.util.FitGcj02Fixer.fix(result.data)
                            if (fixed != null) fixed else result.data
                        } else result.data
                    } else {
                        if (prefs.isMageneQiniuGcj02Convert() && isFit(result.data)) {
                            plog("🔄 迈金七牛云通道(GCJ-02)坐标转WGS84...")
                            val fixed = com.jichi.ob.util.FitGcj02Fixer.fix(result.data)
                            if (fixed != null) fixed else result.data
                        } else result.data
                    }
                } catch (_: Exception) { null }
            }
            DataSource.BLACKBIRD -> blackbirdApi.downloadActivity(cred, record.id)
            // v8.8.6: 百锐腾改用移动端 REST 下载原始 FIT（网页端 /api/activity/{id}/fit 返回 SPA HTML）
            DataSource.BRYTON -> {
                val tok = prefs.getBrytonToken()
                val uid = prefs.getBrytonUserId()
                if (tok != null && uid != null) {
                    brytonApi.downloadFitMobile(uid, tok, record.id)
                        ?: try { brytonApi.downloadFit(cred, record.id) } catch (_: Exception) { brytonApi.downloadGpx(cred, record.id) }
                } else {
                    try { brytonApi.downloadFit(cred, record.id) } catch (_: Exception) { brytonApi.downloadGpx(cred, record.id) }
                }
            }
            DataSource.IGPSPORT_INT -> igpsportApi.downloadFitInternational(cred, record.id)
            // v8.1.2: 自动同步数据源扩展到10个（对齐开发体验版 v7.8.3）
            DataSource.GARMIN_COM -> garminApi.downloadFit(source, cred, record.id)
            DataSource.GARMIN_CN -> garminApi.downloadFit(source, cred, record.id)
            DataSource.COROS_CN -> corosApi.downloadFit(cred, record.id, record.extra)
            DataSource.COROS_INT -> corosApi.downloadFit(cred, record.id, record.extra)
            DataSource.WAHOO -> {
                // 与手动同步一致：Wahoo源优先用内置生产凭证刷新token，其次用户配置
                var token = cred
                val refresh = prefs.getWahooRefresh()
                val clientId = if (WahooApi.isBuiltinConfigured()) WahooApi.BUILTIN_CLIENT_ID else prefs.getWahooClientId()
                val clientSecret = if (WahooApi.isBuiltinConfigured()) WahooApi.BUILTIN_CLIENT_SECRET else prefs.getWahooClientSecret()
                if (refresh != null && !clientId.isNullOrEmpty() && !clientSecret.isNullOrEmpty()) {
                    val fresh = wahooApi.refreshToken(refresh, clientId, clientSecret)
                    if (fresh != null) {
                        prefs.saveWahooToken(fresh.first); prefs.saveWahooRefresh(fresh.second)
                        token = fresh.first
                        plog("🔄 Wahoo源 token已自动刷新")
                    }
                }
                wahooApi.downloadFit(token, record.id)
            }
            DataSource.MYWHOOSH -> {
                val whooshId = prefs.getMywhooshWhooshId() ?: ""
                mywhooshApi.downloadFit(cred, whooshId, record.extra ?: "")
            }
            DataSource.ZWIFT -> zwiftApi.downloadFit(record.extra ?: "")
            DataSource.KEEP -> keepApi.downloadGpx(cred, record.extra ?: record.id)
            DataSource.CODOON -> codoonApi.downloadGpx(cred, record.extra ?: record.id)
            DataSource.ZEPP -> zeppApi.downloadGpx(cred, record.id, record.extra ?: "")
            DataSource.KOMOT -> {
                val email = prefs.getKomootAccount()
                if (email.isNullOrEmpty()) null else komootApi.downloadGpx(email, cred, record.extra ?: record.id)
            }
            DataSource.SUUNTO -> suuntoApi.download(cred, prefs.getSuuntoSubscriptionKey() ?: "", record.extra ?: record.id, gpx = false)
            DataSource.THINKRIDER -> thinkriderApi.downloadFit(cred, record.id)
            else -> null
        }
    }


    /** v8.2.0: Zwift作为自动同步源——401时refresh_token刷新后重试 */
    private suspend fun getZwiftActivitiesWithRefresh(token: String, playerId: String?, refresh: String?, skip: Int, limit: Int): List<ActivityRecord> {
        try {
            return zwiftApi.getActivities(token, playerId, skip, limit)
        } catch (e: Exception) {
            if (e.message?.contains("401") == true && !refresh.isNullOrEmpty()) {
                val fresh = zwiftApi.refreshToken(refresh)
                if (fresh != null) {
                    prefs.saveZwiftToken(fresh.first)
                    prefs.saveZwiftRefreshToken(fresh.second)
                    plog("🔄 Zwift源 token已自动刷新")
                    return zwiftApi.getActivities(fresh.first, prefs.getZwiftPlayerId(), skip, limit)
                }
            }
            throw e
        }
    }
    /** v8.1.2: Wahoo作为自动同步源——刷新token后拉取活动列表（对齐开发体验版 v7.8.3） */
    private suspend fun getWahooActivitiesWithRefresh(cred: String, skip: Int, limit: Int): List<ActivityRecord> {
        var token = cred
        val refresh = prefs.getWahooRefresh()
        val clientId = if (WahooApi.isBuiltinConfigured()) WahooApi.BUILTIN_CLIENT_ID else prefs.getWahooClientId()
        val clientSecret = if (WahooApi.isBuiltinConfigured()) WahooApi.BUILTIN_CLIENT_SECRET else prefs.getWahooClientSecret()
        if (refresh != null && !clientId.isNullOrEmpty() && !clientSecret.isNullOrEmpty()) {
            val fresh = wahooApi.refreshToken(refresh, clientId, clientSecret)
            if (fresh != null) {
                prefs.saveWahooToken(fresh.first); prefs.saveWahooRefresh(fresh.second)
                token = fresh.first
                plog("🔄 Wahoo源 token已自动刷新")
            }
        }
        return wahooApi.getActivities(token, skip, limit)
    }

    private fun isFit(bytes: ByteArray): Boolean =
        bytes.size >= 14 && bytes[8] == '.'.code.toByte() && bytes[9] == 'F'.code.toByte()

    // ==================== 通知构建 ====================

    private fun createForegroundInfo(message: String, source: DataSource, target: DataSource, intervalMin: Int): ForegroundInfo {
        // v7.5.8: 必须用三参数构造函数显式指定foregroundServiceType，
        // 否则Android16+报InvalidForegroundServiceTypeException(type none)闪退
        return ForegroundInfo(
            NOTIF_ID_FOREGROUND,
            buildForegroundNotification(message, source, target, intervalMin),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
    }

    /** 同步进行中的前台通知：不可清除，显示源→目标、间隔、当前动作 */
    private fun buildForegroundNotification(message: String, source: DataSource, target: DataSource, intervalMin: Int): Notification {
        val pendingIntent = getLaunchPendingIntent()
        val bigText = "$message\n${source.displayName}→${target.displayName} | 间隔${intervalMin}分钟"
        return NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle("迈向Ob 自动同步中")
            .setContentText("${source.displayName}→${target.displayName} | $message")
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateForeground(message: String, source: DataSource, target: DataSource, intervalMin: Int) {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID_FOREGROUND, buildForegroundNotification(message, source, target, intervalMin))
    }

    /**
     * v7.5.6: 同步完成后的摘要通知（可手动清除）
     * v7.6.9: 显示成功/跳过/失败明细与目标平台
     */
    private fun postSummaryNotification(
        source: DataSource, target: DataSource, intervalMin: Int,
        result: AutoSyncResult, targetNames: String
    ) {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val pendingIntent = getLaunchPendingIntent()

        val hasFail = result.failed > 0
        val statusLine = buildString {
            if (result.synced > 0) append("✅ 新上传${result.synced}条")
            if (result.synced > 0 && hasFail) append(" · ")
            if (hasFail) append("❌ 失败${result.failed}条")
            if (result.synced == 0 && !hasFail) append("📋 无新记录")
            if (result.skipped > 0) append(" · 跳过${result.skipped}")
        }
        val detail = buildString {
            if (result.synced > 0) {
                append("✅ 新上传${result.synced}条\n")
                result.successDetails.forEach { append(" · $it\n") }
            }
            if (result.failed > 0) {
                append("❌ 失败${result.failed}条\n")
                result.failedDetails.forEach { append(" · $it\n") }
            }
            if (result.skipped > 0) append("⏭️ 跳过${result.skipped}条（已在同步记忆）\n")
            append("源:${source.displayName} → $targetNames | 间隔${intervalMin}分钟 | 下次约${intervalMin}分钟后")
        }

        // v7.6.9: 有失败→红色错误图标 + 标题标注，但保持LOW静默（不响铃不震动，避免夜间自动同步骚扰）
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle(if (hasFail) "迈向Ob 自动同步（部分失败）" else "迈向Ob 自动同步")
            .setContentText(statusLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setSmallIcon(if (hasFail) android.R.drawable.stat_notify_error else android.R.drawable.ic_popup_sync)
            .setOngoing(false)  // 可手动清除
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        nm.notify(NOTIF_ID_SUMMARY, notification)
    }

    /** v7.6.9: 自动同步异常通知（用户可感知，不再静默失败） */
    private fun postFailureNotification(error: String, source: DataSource, targetNames: String) {
        try {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val pendingIntent = getLaunchPendingIntent()
            val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                .setContentTitle("迈向Ob 自动同步出错")
                .setContentText(error)
                .setStyle(NotificationCompat.BigTextStyle().bigText("$error\n${source.displayName}→$targetNames"))
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            nm.notify(NOTIF_ID_SUMMARY, notification)
        } catch (e: Exception) { Log.e(TAG, "postFailureNotification error", e) }
    }

    /** v8.1.0: 自动同步被跳过时的通知（静默、可清除，用户可感知） */
    private fun postSkipNotification(message: String) {
        try {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val pendingIntent = getLaunchPendingIntent()
            val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                .setContentTitle("迈向Ob 自动同步（已跳过）")
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText("$message\n\n如需启用，请到「同步」页检查数据来源与 Outbase 登录状态"))
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
            nm.notify(NOTIF_ID_SUMMARY, notification)
        } catch (e: Exception) { Log.e(TAG, "postSkipNotification error", e) }
    }

    private fun getLaunchPendingIntent(): PendingIntent {
        val intent = applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName)
        return PendingIntent.getActivity(
            applicationContext, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** v8.1.0: 日期截止过滤 —— 统一提取 yyyy-MM-dd 判断是否早于截止日期 */
    private fun isBeforeCutoffDate(startTime: String, cutoff: String): Boolean {
        val d = extractDatePart(startTime) ?: return false
        return d < cutoff
    }

    private fun extractDatePart(raw: String): String? {
        if (raw.isBlank()) return null
        var v = raw.trim()
        if (v.all { it.isDigit() }) {
            return try {
                val ms = if (v.length >= 13) v.toLong() else v.toLong() * 1000L
                java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(ms))
            } catch (_: Exception) { null }
        }
        v = v.replace("/", "-").replace("T", " ")
        val d = v.take(10)
        return d.takeIf { it.length == 10 && it[4] == '-' && it[7] == '-' }
    }

    /** 将各种格式的日期字符串统一为 MM-dd HH:mm 显示 */
    private fun formatDate(raw: String): String {
        if (raw.isBlank()) return "无记录"
        return try {
            // 尝试常见格式
            val formats = listOf(
                "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss",
                "yyyy/MM/dd HH:mm:ss", "yyyy-MM-dd HH:mm",
                "MMM dd, yyyy HH:mm:ss"
            )
            for (fmt in formats) {
                try {
                    val sdf = SimpleDateFormat(fmt, Locale.US)
                    val date = sdf.parse(raw)
                    if (date != null) {
                        return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(date)
                    }
                } catch (_: Exception) {}
            }
            raw.take(16)  // 解析失败则截断显示
        } catch (_: Exception) {
            raw.take(16)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            // 防止重复创建
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(CHANNEL_ID, "自动同步", NotificationManager.IMPORTANCE_LOW)
                channel.description = "后台自动同步运动数据"
                nm.createNotificationChannel(channel)
            }
        }
    }
}
