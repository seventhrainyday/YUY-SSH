package com.yuy.ssh.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.yuy.ssh.MainActivity
import com.yuy.ssh.data.dao.ConnectionDao
import com.yuy.ssh.data.dao.SnippetDao
import com.yuy.ssh.data.entity.ConnectionEntity
import com.yuy.ssh.data.entity.SnippetEntity
import com.yuy.ssh.data.settings.AppSettings
import com.yuy.ssh.shortcut.AppShortcuts
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/** 5D/6D: home-screen widget — hosts (tap → terminal) + favorite snippets (tap → copy command). */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface HostsWidgetEntryPoint {
    fun connectionDao(): ConnectionDao
    fun snippetDao(): SnippetDao
    fun appSettings(): AppSettings
}

class HostsGlanceWidget : GlanceAppWidget() {

    // 用实际尺寸（Exact）：Responsive 列表里没有 3x2(≈242x219dp) 这个档，Glance 会退到 170x110dp，
    // 导致按高度裁掉片段区。Exact 直接拿到真实尺寸。
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val hosts = loadHosts(context)
        val snippets = loadSnippets(context)
        provideContent { HostsWidgetContent(hosts, snippets) }
    }

    private suspend fun loadHosts(context: Context): List<ConnectionEntity> = runCatching {
        val ep = EntryPointAccessors.fromApplication(
            context.applicationContext,
            HostsWidgetEntryPoint::class.java,
        )
        ep.connectionDao().topHostsForWidget(5)
    }.getOrElse { emptyList() }

    /** 6D：收藏的片段优先；没有收藏时取前 3 条片段。 */
    private suspend fun loadSnippets(context: Context): List<SnippetEntity> = runCatching {
        val ep = EntryPointAccessors.fromApplication(
            context.applicationContext,
            HostsWidgetEntryPoint::class.java,
        )
        val all = ep.snippetDao().getAll()
        val fav = ep.appSettings().favoriteSnippets.value
        pickWidgetSnippets(all, fav)
    }.getOrElse { emptyList() }
}

class HostsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HostsGlanceWidget()
}

/**
 * 6D：小部件行数（Glance 的 Column 最多 10 个子元素，超了会被截断 → 片段区消失；且不能滚动）。
 * 子元素数 = 标题 + 空行 + hostRows + (片段区 3 个固定元素 + snippetRows)。
 * 所以有片段时 hostRows + snippetRows ≤ 5。
 */
internal fun widgetRowCounts(heightDp: Float, hasSnippets: Boolean): Pair<Int, Int> {
    val hostRows = when {
        !hasSnippets -> if (heightDp < 150f) 2 else 5
        heightDp >= 300f -> 2
        else -> 1
    }
    val snippetRows = when {
        !hasSnippets || heightDp < 120f -> 0
        heightDp >= 300f -> 3
        heightDp >= 180f -> 2
        else -> 1
    }
    return hostRows to snippetRows
}

/** 6D：小部件显示哪些片段——收藏优先；没有收藏时取列表前 [max] 条。 */
internal fun pickWidgetSnippets(
    all: List<SnippetEntity>,
    favorites: Set<Long>,
    max: Int = 3,
): List<SnippetEntity> {
    val picked = if (favorites.isNotEmpty()) all.filter { it.id in favorites } else all
    return picked.take(max)
}

/** Called from the app after host/snippet data changes so the widget refreshes. */
object HostsWidgetUpdater {
    suspend fun refresh(context: Context) {
        runCatching { HostsGlanceWidget().updateAll(context.applicationContext) }
    }
}

private fun terminalIntent(context: Context, hostId: Long): Intent =
    Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        putExtra(AppShortcuts.EXTRA_HOST_ID, hostId)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

private fun appIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

/** 6D：点片段 → 透明 Activity 复制命令到剪贴板。 */
private fun copySnippetIntent(context: Context, s: SnippetEntity): Intent =
    Intent(context, WidgetCopyActivity::class.java).apply {
        putExtra(WidgetCopyActivity.EXTRA_COMMAND, s.command)
        putExtra(WidgetCopyActivity.EXTRA_TITLE, s.title)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

/** 6D.3：点「执行」→ 选主机 Activity（选完用 exec 通道跑并通知结果）。 */
private fun runSnippetIntent(context: Context, s: SnippetEntity): Intent =
    Intent(context, WidgetRunActivity::class.java).apply {
        putExtra(WidgetRunActivity.EXTRA_COMMAND, s.command)
        putExtra(WidgetRunActivity.EXTRA_TITLE, s.title)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }

@androidx.compose.runtime.Composable
private fun HostsWidgetContent(hosts: List<ConnectionEntity>, snippets: List<SnippetEntity> = emptyList()) {
    val ctx = LocalContext.current
    val size = LocalSize.current
    val (hostRows, snippetRows) = widgetRowCounts(size.height.value, snippets.isNotEmpty())
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(Color(0xFF0F1418)))
            .padding(12.dp),
    ) {
        Text(
            "YUY-SSH",
            style = TextStyle(
                color = ColorProvider(Color(0xFF7AD6C3)),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        Spacer(GlanceModifier.height(6.dp))
        if (hosts.isEmpty() && snippets.isEmpty()) {
            Text(
                "还没有主机，打开 App 添加",
                modifier = GlanceModifier.clickable(actionStartActivity(appIntent(ctx))),
                style = TextStyle(color = ColorProvider(Color(0xFF9AA6AD)), fontSize = 12.sp),
            )
            return@Column
        }
        hosts.take(hostRows).forEach { h ->
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clickable(actionStartActivity(terminalIntent(ctx, h.id))),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "●",
                    style = TextStyle(color = ColorProvider(Color(0xFF58C08A)), fontSize = 12.sp),
                )
                Spacer(GlanceModifier.width(6.dp))
                Column(GlanceModifier.fillMaxWidth()) {
                    Text(
                        h.name,
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(Color(0xFFECF3F5)),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    Text(
                        "${h.username}@${h.host}:${h.port}",
                        maxLines = 1,
                        style = TextStyle(color = ColorProvider(Color(0xFF8A969D)), fontSize = 11.sp),
                    )
                }
            }
        }
        if (snippetRows > 0) {
            Spacer(GlanceModifier.height(6.dp))
            Text(
                "片段 · 复制 / 执行到主机",
                style = TextStyle(color = ColorProvider(Color(0xFF7AD6C3)), fontSize = 11.sp),
            )
            Spacer(GlanceModifier.height(2.dp))
            snippets.take(snippetRows).forEach { s ->
                Row(
                    modifier = GlanceModifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("⌘", style = TextStyle(color = ColorProvider(Color(0xFF9AA6AD)), fontSize = 12.sp))
                    Spacer(GlanceModifier.width(6.dp))
                    Column(
                        modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(copySnippetIntent(ctx, s))),
                    ) {
                        Text(
                            s.title,
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(Color(0xFFECF3F5)),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                        Text(
                            s.command,
                            maxLines = 1,
                            style = TextStyle(color = ColorProvider(Color(0xFF8A969D)), fontSize = 10.sp),
                        )
                    }
                    Text(
                        "复制",
                        modifier = GlanceModifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            .clickable(actionStartActivity(copySnippetIntent(ctx, s))),
                        style = TextStyle(color = ColorProvider(Color(0xFF7AD6C3)), fontSize = 11.sp),
                    )
                    Text(
                        "执行",
                        modifier = GlanceModifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            .clickable(actionStartActivity(runSnippetIntent(ctx, s))),
                        style = TextStyle(color = ColorProvider(Color(0xFFFFC66B)), fontSize = 11.sp),
                    )
                }
            }
        }
    }
}
