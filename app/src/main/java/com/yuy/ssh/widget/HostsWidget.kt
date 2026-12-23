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
import com.yuy.ssh.data.entity.ConnectionEntity
import com.yuy.ssh.shortcut.AppShortcuts
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/** 5D: home-screen widget — favorite / recent hosts, tap a row to open its terminal. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface HostsWidgetEntryPoint {
    fun connectionDao(): ConnectionDao
}

class HostsGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(170.dp, 110.dp),
            DpSize(280.dp, 110.dp),
            DpSize(280.dp, 220.dp),
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val hosts = loadHosts(context)
        provideContent { HostsWidgetContent(hosts) }
    }

    private suspend fun loadHosts(context: Context): List<ConnectionEntity> = runCatching {
        val ep = EntryPointAccessors.fromApplication(
            context.applicationContext,
            HostsWidgetEntryPoint::class.java,
        )
        ep.connectionDao().topHostsForWidget(5)
    }.getOrElse { emptyList() }
}

class HostsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HostsGlanceWidget()
}

/** Called from the app after host data changes so the widget refreshes. */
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

@androidx.compose.runtime.Composable
private fun HostsWidgetContent(hosts: List<ConnectionEntity>) {
    val ctx = LocalContext.current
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
        if (hosts.isEmpty()) {
            Text(
                "还没有主机，打开 App 添加",
                modifier = GlanceModifier.clickable(actionStartActivity(appIntent(ctx))),
                style = TextStyle(color = ColorProvider(Color(0xFF9AA6AD)), fontSize = 12.sp),
            )
            return@Column
        }
        hosts.take(5).forEach { h ->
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
    }
}
