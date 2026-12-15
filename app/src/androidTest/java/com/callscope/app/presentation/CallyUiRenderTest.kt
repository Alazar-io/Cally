package com.callscope.app.presentation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.callscope.app.MainActivity
import com.callscope.app.R
import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.core.permissions.DeviceInstallDiagnostics
import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.data.platform.calllog.OriginClassification
import com.callscope.app.domain.analytics.AnalyticsPeriod
import com.callscope.app.domain.analytics.CallAnalyticsEngine
import com.callscope.app.domain.analytics.CalendarPeriodMode
import com.callscope.app.domain.analytics.CallingCalendarEngine
import com.callscope.app.domain.contacts.ContactAnalyticsEngine
import com.callscope.app.domain.history.HistoryCallTypeFilter
import com.callscope.app.domain.history.HistoryDateFilter
import com.callscope.app.domain.history.HistoryFilterEngine
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.domain.model.BackgroundScheduleState
import com.callscope.app.domain.model.BackgroundSyncScheduleInfo
import com.callscope.app.domain.model.ImportStatus
import com.callscope.app.domain.model.SyncStatusSnapshot
import com.callscope.app.domain.model.SyncTrigger
import com.callscope.app.domain.repository.ContactDirectorySnapshot
import com.callscope.app.domain.sim.OsSimAccountInfo
import com.callscope.app.domain.sim.SimMetadataResolver
import com.callscope.app.presentation.components.CallOutcomeDonutChart
import com.callscope.app.presentation.components.CallScopeCard
import com.callscope.app.presentation.components.CallySectionHeader
import com.callscope.app.presentation.components.ChartDisplayStyle
import com.callscope.app.presentation.components.PatternTrendChart
import com.callscope.app.presentation.components.WeeklyWellbeingSection
import com.callscope.app.presentation.calls.CallsSubTab
import com.callscope.app.presentation.m1.CallArchiveUiState
import com.callscope.app.presentation.navigation.CallScopeAppShell
import com.callscope.app.presentation.navigation.MainTab
import com.callscope.app.presentation.theme.CallScopeTheme
import com.callscope.app.presentation.theme.ThemeMode
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(AndroidJUnit4::class)
class CallyUiRenderTest {

    @Test
    fun renderAllCallyScreensAndLauncherIconSnapshots() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val outDir = File(context.filesDir, "cally_screenshots").apply {
            deleteRecursively()
            mkdirs()
        }

        // 1. Render compiled Android AdaptiveIconDrawable + monochrome showcase
        val iconOut = File(outDir, "cally_launcher_icon.png")
        renderLauncherIconShowcase(context, iconOut)
        assertTrue("Launcher icon snapshot should be non-empty", iconOut.length() > 10_000L)

        // 2. Build realistic non-PII synthetic UiState via real analytics/filter/contact/SIM engines
        val sampleState = buildSampleUiState()

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            captureComposeScreen(
                scenario = scenario,
                outFile = File(outDir, "cally_overview_light.png"),
            ) {
                CallScopeTheme(themeMode = ThemeMode.LIGHT) {
                    RenderShell(sampleState.copy(themeMode = ThemeMode.LIGHT), MainTab.OVERVIEW)
                }
            }

            captureComposeScreen(
                scenario = scenario,
                outFile = File(outDir, "cally_overview_dark.png"),
            ) {
                CallScopeTheme(themeMode = ThemeMode.DARK) {
                    RenderShell(sampleState.copy(themeMode = ThemeMode.DARK), MainTab.OVERVIEW)
                }
            }

            captureComposeScreen(
                scenario = scenario,
                outFile = File(outDir, "cally_history.png"),
            ) {
                CallScopeTheme(themeMode = ThemeMode.LIGHT) {
                    val activeHistoryState = sampleState.copy(
                        themeMode = ThemeMode.LIGHT,
                        historyDateFilter = HistoryDateFilter.LAST_30_DAYS,
                        historyTypeFilter = HistoryCallTypeFilter.ALL,
                    )
                    RenderShell(activeHistoryState, MainTab.CALLS, CallsSubTab.TIMELINE)
                }
            }

            captureComposeScreen(
                scenario = scenario,
                outFile = File(outDir, "cally_history_filter_sheet.png"),
            ) {
                CallScopeTheme(themeMode = ThemeMode.LIGHT) {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.42f)),
                        contentAlignment = androidx.compose.ui.Alignment.BottomCenter,
                    ) {
                        Surface(
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                            color = MaterialTheme.colorScheme.background,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            com.callscope.app.presentation.history.HistoryFilterSheetContent(
                                initialDateFilter = HistoryDateFilter.LAST_30_DAYS,
                                initialTypeFilter = HistoryCallTypeFilter.OUTGOING,
                                initialSimAccountId = "0",
                                simInventory = sampleState.simInventory,
                                onApply = { _, _, _ -> },
                                onClearAll = {},
                                modifier = Modifier.padding(top = 20.dp),
                            )
                        }
                    }
                }
            }

            captureComposeScreen(
                scenario = scenario,
                outFile = File(outDir, "cally_first_launch_splash.png"),
            ) {
                CallScopeTheme(themeMode = ThemeMode.LIGHT) {
                    com.callscope.app.presentation.components.CallyLaunchSplash(settledForPreview = true)
                }
            }

            captureComposeScreen(
                scenario = scenario,
                outFile = File(outDir, "cally_first_launch_denied_notice.png"),
            ) {
                CallScopeTheme(themeMode = ThemeMode.LIGHT) {
                    val deniedState = sampleState.copy(
                        themeMode = ThemeMode.LIGHT,
                        permissionState = CallLogPermissionState.PERMANENTLY_DENIED_OR_BLOCKED,
                        contactsPermissionGranted = false,
                        contactsPermissionState = CallLogPermissionState.DENIED_CAN_RETRY,
                        diagnostics = DeviceInstallDiagnostics(
                            manufacturer = "samsung",
                            model = "SM-A155F",
                            androidVersion = "15",
                            sdkInt = 35,
                            installerPackage = "com.google.android.packageinstaller",
                        ),
                    )
                    RenderShell(deniedState, MainTab.OVERVIEW)
                }
            }

            captureComposeScreen(
                scenario = scenario,
                outFile = File(outDir, "cally_contacts.png"),
            ) {
                CallScopeTheme(themeMode = ThemeMode.DARK) {
                    RenderShell(sampleState.copy(themeMode = ThemeMode.DARK), MainTab.CALLS, CallsSubTab.PEOPLE)
                }
            }

            captureComposeScreen(
                scenario = scenario,
                outFile = File(outDir, "cally_insights_calendar_light.png"),
            ) {
                CallScopeTheme(themeMode = ThemeMode.LIGHT) {
                    RenderShell(sampleState.copy(themeMode = ThemeMode.LIGHT), MainTab.INSIGHTS)
                }
            }

            captureComposeScreen(
                scenario = scenario,
                outFile = File(outDir, "cally_insights_calendar_dark.png"),
            ) {
                CallScopeTheme(themeMode = ThemeMode.DARK) {
                    RenderShell(sampleState.copy(themeMode = ThemeMode.DARK), MainTab.INSIGHTS)
                }
            }

            captureComposeScreen(
                scenario = scenario,
                outFile = File(outDir, "cally_settings.png"),
            ) {
                CallScopeTheme(themeMode = ThemeMode.DARK) {
                    RenderShell(sampleState.copy(themeMode = ThemeMode.DARK), MainTab.OVERVIEW, showSettings = true)
                }
            }

            captureComposeScreen(
                scenario = scenario,
                outFile = File(outDir, "cally_weekly_wellbeing_dark.png"),
            ) {
                CallScopeTheme(themeMode = ThemeMode.DARK) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CallySectionHeader(title = "Weekly Report")
                            WeeklyWellbeingSection(
                                reports = sampleState.weeklyReports,
                                maskNumbers = sampleState.maskNumbers,
                                simLabelsByAccountId = sampleState.simInventory.labelsByAccountId,
                                initialSelectedDayIndex = 0,
                            )
                        }
                    }
                }
            }

            captureComposeScreen(
                scenario = scenario,
                outFile = File(outDir, "cally_weekly_detail_dark.png"),
            ) {
                CallScopeTheme(themeMode = ThemeMode.DARK) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        com.callscope.app.presentation.components.WeeklyDetailSheetContent(
                            reports = sampleState.weeklyReports,
                            selectedWeekIndex = sampleState.weeklyReports.lastIndex,
                            selectedDayIndex = null,
                            maskNumbers = sampleState.maskNumbers,
                            simLabelsByAccountId = sampleState.simInventory.labelsByAccountId,
                            onSelectWeek = {},
                            onSelectDay = {},
                            onOpenContact = null,
                            onClose = {},
                            modifier = Modifier.padding(top = 24.dp),
                        )
                    }
                }
            }

            captureComposeScreen(
                scenario = scenario,
                outFile = File(outDir, "cally_pattern_explorer_light.png"),
            ) {
                CallScopeTheme(themeMode = ThemeMode.LIGHT) {
                    val analytics = sampleState.analytics!!
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CallySectionHeader(
                                title = "Pattern Explorer",
                                subtitle = "Alternate Line & Donut chart styles with explicit units",
                            )
                            CallScopeCard {
                                PatternTrendChart(
                                    xLabels = analytics.weekdayActivity.map { it.shortLabel },
                                    values = analytics.weekdayActivity.map { it.totalDurationSeconds },
                                    isDurationSeconds = true,
                                    style = ChartDisplayStyle.LINE,
                                )
                            }
                            CallScopeCard {
                                CallOutcomeDonutChart(breakdown = analytics.breakdown)
                            }
                        }
                    }
                }
            }

            captureComposeScreen(
                scenario = scenario,
                outFile = File(outDir, "cally_insights_heatmap.png"),
            ) {
                CallScopeTheme(themeMode = ThemeMode.DARK) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            CallySectionHeader(
                                title = "Weekly Activity Heatmap",
                                subtitle = "Forest Dark — 1-tap Direction, Period & Calls/Talk Time filters",
                            )
                            com.callscope.app.presentation.components.ActivityHeatmapCard(
                                records = sampleState.archivedRecords,
                                selectedPeriod = sampleState.selectedPeriod,
                            )
                            CallScopeTheme(themeMode = ThemeMode.LIGHT) {
                                Surface(
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                                    color = MaterialTheme.colorScheme.background,
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        CallySectionHeader(
                                            title = "Light Theme Preview",
                                            subtitle = "AM/PM Weekly 24h grid",
                                        )
                                        com.callscope.app.presentation.components.ActivityHeatmapCard(
                                            records = sampleState.archivedRecords,
                                            selectedPeriod = sampleState.selectedPeriod,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            captureComposeScreen(
                scenario = scenario,
                outFile = File(outDir, "cally_insights_facts.png"),
            ) {
                CallScopeTheme(themeMode = ThemeMode.LIGHT) {
                    val analytics = sampleState.analytics!!
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CallySectionHeader(
                                title = "Facts About You",
                                subtitle = "Personal calling highlights for ${analytics.period.label}",
                            )
                            com.callscope.app.presentation.insights.PersonalFactsHeroCard(
                                analytics = analytics,
                                isLight = true,
                                onOpenContact = null,
                            )
                        }
                    }
                }
            }
        }

        val expectedFiles = listOf(
            "cally_launcher_icon.png",
            "cally_overview_light.png",
            "cally_overview_dark.png",
            "cally_history.png",
            "cally_history_filter_sheet.png",
            "cally_first_launch_splash.png",
            "cally_first_launch_denied_notice.png",
            "cally_contacts.png",
            "cally_insights_calendar_light.png",
            "cally_insights_calendar_dark.png",
            "cally_settings.png",
            "cally_weekly_wellbeing_dark.png",
            "cally_weekly_detail_dark.png",
            "cally_pattern_explorer_light.png",
            "cally_insights_heatmap.png",
            "cally_insights_facts.png",
        )
        for (name in expectedFiles) {
            val file = File(outDir, name)
            assertTrue("Expected snapshot $name to exist and be > 15KB", file.exists() && file.length() > 15_000L)
        }
    }

    @androidx.compose.runtime.Composable
    private fun RenderShell(
        state: CallArchiveUiState,
        tab: MainTab,
        callsSubTab: CallsSubTab = CallsSubTab.TIMELINE,
        showSettings: Boolean = false,
    ) {
        CallScopeAppShell(
            uiState = state,
            onRequestPermission = {},
            onRequestContactsPermission = {},
            onRequestPhoneStatePermission = {},
            onRefreshContacts = {},
            onOpenAppSettings = {},
            onSyncNow = {},
            onFullRescan = {},
            onToggleMaskNumbers = {},
            onThemeModeChange = {},
            onSelectAnalyticsPeriod = {},
            onHistoryQueryChange = {},
            onSelectHistoryDateFilter = {},
            onSelectHistoryTypeFilter = {},
            onSelectHistorySimFilter = {},
            onContactsQueryChange = {},
            onSelectContactsSortOption = {},
            onSelectContactProfile = {},
            onOpenContactForRecord = {},
            onLaunchExportBackup = {},
            onLaunchRestorePicker = {},
            onConfirmRestore = {},
            onDismissPendingBackup = {},
            initialTab = tab,
            initialCallsSubTab = callsSubTab,
            initialShowSettings = showSettings,
        )
    }

    private fun captureComposeScreen(
        scenario: ActivityScenario<MainActivity>,
        outFile: File,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) {
        val widthPx = 1080
        val heightPx = 2280
        lateinit var composeView: ComposeView

        scenario.onActivity { activity ->
            val container = FrameLayout(activity)
            composeView = ComposeView(activity).apply {
                setContent(content)
            }
            container.addView(
                composeView,
                FrameLayout.LayoutParams(widthPx, heightPx),
            )
            activity.setContentView(container)
            container.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
            )
            container.layout(0, 0, widthPx, heightPx)
        }

        Thread.sleep(250L)

        scenario.onActivity { activity ->
            val root = activity.window.decorView.findViewById<View>(android.R.id.content)
            root.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
            )
            root.layout(0, 0, widthPx, heightPx)
            val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            root.draw(canvas)
            FileOutputStream(outFile).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
            bitmap.recycle()
        }
    }

    private fun renderLauncherIconShowcase(context: Context, outFile: File) {
        val w = 1080
        val h = 1080
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Top half: Light launcher surface (#F3F5F4), Bottom half: Forest Dark (#09110E)
        paint.color = Color.parseColor("#F3F5F4")
        canvas.drawRect(0f, 0f, w.toFloat(), h / 2f, paint)
        paint.color = Color.parseColor("#09110E")
        canvas.drawRect(0f, h / 2f, w.toFloat(), h.toFloat(), paint)

        val adaptive = ContextCompat.getDrawable(context, R.mipmap.ic_launcher)!!
        val mono = ContextCompat.getDrawable(context, R.drawable.ic_launcher_monochrome)!!

        // Squircle & Circle light-surface previews + 48dp scaled preview
        drawMaskedDrawable(canvas, adaptive, 120, 140, 260, roundedCornerPx = 68f)
        drawMaskedDrawable(canvas, adaptive, 430, 140, 260, roundedCornerPx = 130f)
        // Small 48dp (~144px at 3x density) silhouette verification
        drawMaskedDrawable(canvas, adaptive, 760, 200, 144, roundedCornerPx = 38f)

        // Dark-surface squircle + Monochrome Material You tinted icon preview
        drawMaskedDrawable(canvas, adaptive, 120, 680, 260, roundedCornerPx = 68f)
        drawMaskedDrawable(canvas, adaptive, 430, 680, 260, roundedCornerPx = 130f)

        val tintedCircleBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#192A23") }
        canvas.drawCircle(832f, 810f, 110f, tintedCircleBg)
        mono.setTint(Color.parseColor("#BCE842"))
        mono.setBounds(722, 700, 942, 920)
        mono.draw(canvas)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 36f
            textAlign = Paint.Align.CENTER
        }
        textPaint.color = Color.parseColor("#091C14")
        canvas.drawText("LIGHT LAUNCHER (SQUIRCLE / CIRCLE / 48DP)", w / 2f, 80f, textPaint)
        textPaint.color = Color.parseColor("#98ADA3")
        canvas.drawText("DARK LAUNCHER & MONOCHROME THEMED", w / 2f, 600f, textPaint)

        FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
    }

    private fun drawMaskedDrawable(
        canvas: Canvas,
        drawable: android.graphics.drawable.Drawable,
        left: Int,
        top: Int,
        size: Int,
        roundedCornerPx: Float,
    ) {
        canvas.save()
        val clip = Path().apply {
            addRoundRect(
                RectF(left.toFloat(), top.toFloat(), (left + size).toFloat(), (top + size).toFloat()),
                roundedCornerPx,
                roundedCornerPx,
                Path.Direction.CW,
            )
        }
        canvas.clipPath(clip)
        drawable.setBounds(left, top, left + size, top + size)
        drawable.draw(canvas)
        canvas.restore()
    }

    private fun buildSampleUiState(): CallArchiveUiState {
        val zone = ZoneId.systemDefault()
        val nowZdt = ZonedDateTime.now(zone).withMinute(25).withSecond(0).withNano(0)
        val nowMs = nowZdt.toInstant().toEpochMilli()

        val directory = ContactDirectorySnapshot(
            namesByLookupKey = mapOf(
                "k1" to "Maya Lin",
                "k2" to "Daniel Okafor",
                "k3" to "Sofia Alvarez",
                "k4" to "Liam Patel",
                "k5" to "Nadia Haddad",
            ),
            lookupKeyByNumberKey = mapOf(
                "+14155550101" to "k1",
                "+14155550102" to "k1",
                "+14155550204" to "k2",
                "+14155550308" to "k3",
                "+14155550412" to "k4",
                "+14155550519" to "k5",
            ),
            numbersByLookupKey = mapOf(
                "k1" to listOf("+14155550101", "+14155550102"),
                "k2" to listOf("+14155550204"),
                "k3" to listOf("+14155550308"),
                "k4" to listOf("+14155550412"),
                "k5" to listOf("+14155550519"),
            ),
        )

        fun call(
            id: Long,
            hoursAgo: Long,
            daysAgo: Long,
            number: String,
            name: String?,
            type: CallTypeKind,
            durationSec: Long,
            simId: String = if (id % 3L == 0L) "1" else "0",
        ): ArchivedCallRecord {
            val ts = nowZdt.minusDays(daysAgo).minusHours(hoursAgo).toInstant().toEpochMilli()
            return ArchivedCallRecord(
                id = id,
                providerCallId = id,
                dateEpochMs = ts,
                rawNumber = number,
                normalizedNumber = number,
                countryIso = "US",
                callType = type,
                durationSeconds = durationSec,
                cachedName = name,
                phoneAccountId = simId,
                phoneAccountComponentName = "com.android.phone/TelephonyConnectionService",
                featuresMask = 64,
                featureFlags = listOf("VoLTE"),
                originClassification = OriginClassification.CELLULAR_CANDIDATE,
                isRead = true,
                firstSeenEpochMs = ts,
                lastSyncedEpochMs = nowMs,
            )
        }

        val records = listOf(
            call(1L, 0L, 0L, "+14155550101", "Maya Lin", CallTypeKind.Outgoing, 1_420L),
            call(2L, 2L, 0L, "+14155550204", "Daniel Okafor", CallTypeKind.Incoming, 680L),
            call(3L, 4L, 0L, "+14155550308", "Sofia Alvarez", CallTypeKind.Missed, 0L),
            call(4L, 5L, 0L, "+14155550890", null, CallTypeKind.Outgoing, 0L),
            call(5L, 1L, 1L, "+14155550102", "Maya Lin", CallTypeKind.Incoming, 930L),
            call(6L, 3L, 1L, "+14155550412", "Liam Patel", CallTypeKind.Outgoing, 415L),
            call(7L, 6L, 2L, "+14155550519", "Nadia Haddad", CallTypeKind.Incoming, 1_110L),
            call(8L, 2L, 4L, "+14155550204", "Daniel Okafor", CallTypeKind.Outgoing, 540L),
            call(9L, 3L, 4L, "+14155550101", "Maya Lin", CallTypeKind.Incoming, 320L),
            call(10L, 4L, 4L, "+14155550308", "Sofia Alvarez", CallTypeKind.Missed, 0L),
            call(11L, 5L, 6L, "+14155550308", "Sofia Alvarez", CallTypeKind.Incoming, 825L),
            call(12L, 6L, 6L, "+14155550412", "Liam Patel", CallTypeKind.Outgoing, 210L),
            call(13L, 4L, 9L, "+14155550101", "Maya Lin", CallTypeKind.Outgoing, 1_890L),
            call(14L, 5L, 9L, "+14155550204", "Daniel Okafor", CallTypeKind.Incoming, 410L),
            call(15L, 6L, 9L, "+14155550519", "Nadia Haddad", CallTypeKind.Outgoing, 180L),
            call(16L, 7L, 9L, "+14155550308", "Sofia Alvarez", CallTypeKind.Missed, 0L),
            call(17L, 8L, 9L, "+14155550102", "Maya Lin", CallTypeKind.Incoming, 520L),
            call(18L, 7L, 12L, "+14155550412", "Liam Patel", CallTypeKind.Missed, 0L),
            call(19L, 1L, 16L, "+14155550519", "Nadia Haddad", CallTypeKind.Outgoing, 645L),
            call(20L, 3L, 21L, "+14155550204", "Daniel Okafor", CallTypeKind.Incoming, 740L),
            call(21L, 6L, 34L, "+14155550101", "Maya Lin", CallTypeKind.Outgoing, 990L),
            call(22L, 2L, 42L, "+14155550308", "Sofia Alvarez", CallTypeKind.Incoming, 520L),
        )

        val osSims = mapOf(
            "0" to OsSimAccountInfo("0", slotIndex = 0, displayName = "Personal"),
            "1" to OsSimAccountInfo("1", slotIndex = 1, displayName = "Work"),
        )
        val simInventory = SimMetadataResolver.resolve(records, osSims)
        val analytics = CallAnalyticsEngine.compute(
            records = records,
            period = AnalyticsPeriod.THIRTY_DAYS,
            nowEpochMs = nowMs,
            zoneId = zone,
            maskNumbersForTopList = true,
            contactKeySelector = { ContactAnalyticsEngine.resolveContactIdentity(it, directory, true) },
        )
        val filteredHistory = HistoryFilterEngine.filter(
            records = records,
            query = "",
            typeFilter = HistoryCallTypeFilter.ALL,
            dateFilter = HistoryDateFilter.ALL_TIME,
            directory = directory,
            nowEpochMs = nowMs,
            zoneId = zone,
        )
        val profiles = ContactAnalyticsEngine.buildProfiles(records, directory, maskNumbers = true)
        val calendarSnapshot = CallingCalendarEngine.build(
            records = records,
            mode = CalendarPeriodMode.MONTH,
            periodOffset = 0,
            nowEpochMs = nowMs,
            zoneId = zone,
        )
        val weeklyReports = CallAnalyticsEngine.computeWeeklyReports(
            records = records,
            nowEpochMs = nowMs,
            zoneId = zone,
            maskNumbersForTopList = true,
            contactKeySelector = { ContactAnalyticsEngine.resolveContactIdentity(it, directory, true) },
        )

        return CallArchiveUiState(
            permissionState = CallLogPermissionState.GRANTED,
            contactsPermissionGranted = true,
            phoneStatePermissionGranted = true,
            diagnostics = DeviceInstallDiagnostics("samsung", "SM-A155F", "15", 35, null),
            maskNumbers = true,
            themeMode = ThemeMode.SYSTEM,
            selectedPeriod = AnalyticsPeriod.THIRTY_DAYS,
            calendarMode = CalendarPeriodMode.MONTH,
            calendarPeriodOffset = 0,
            calendarSnapshot = calendarSnapshot,
            totalArchivedCount = records.size,
            archivedRecords = records,
            filteredHistoryRecords = filteredHistory,
            contactProfiles = profiles,
            contactDirectory = directory,
            simInventory = simInventory,
            analytics = analytics,
            weeklyReports = weeklyReports,
            syncStatus = SyncStatusSnapshot(
                lastImportStartedEpochMs = nowMs - 60_000L,
                lastSuccessfulSyncEpochMs = nowMs - 58_000L,
                providerWatermarkDateMs = nowMs,
                providerWatermarkModifiedMs = nowMs,
                lastSyncTrigger = SyncTrigger.FOREGROUND_RESUME,
                lastImportStatus = ImportStatus.SUCCESS,
                consecutiveFailureCount = 0,
                lastImportBatchCount = 1,
                lastInsertedCount = 2,
                lastUpdatedCount = 0,
                lastUnchangedCount = 13,
                lastErrorMessage = null,
            ),
            backgroundSchedule = BackgroundSyncScheduleInfo(BackgroundScheduleState.ENQUEUED),
        )
    }
}
