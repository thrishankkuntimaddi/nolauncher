package app.nolauncher

import android.Manifest
import android.app.DatePickerDialog
import android.app.SearchManager
import android.app.TimePickerDialog
import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CalendarContract
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import app.nolauncher.ui.keyboardPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.dp
import app.nolauncher.ui.panelWidth
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.nolauncher.data.AppEntry
import app.nolauncher.data.Backup
import app.nolauncher.data.Contacts
import app.nolauncher.data.Person
import app.nolauncher.data.Reminders
import app.nolauncher.data.Task
import app.nolauncher.data.FocusMode
import app.nolauncher.data.GroupSeeder
import app.nolauncher.data.Limits
import app.nolauncher.data.NotifApp
import app.nolauncher.data.NotifListener
import app.nolauncher.data.Prefs
import app.nolauncher.data.Usage
import app.nolauncher.data.Widget
import app.nolauncher.data.today
import app.nolauncher.data.sum
import app.nolauncher.service.LimitService
import app.nolauncher.ui.AppChecklist
import app.nolauncher.ui.AppMenu
import app.nolauncher.ui.BlockScreen
import app.nolauncher.ui.BottomBar
import app.nolauncher.ui.CityScreen
import app.nolauncher.ui.DrawerScreen
import app.nolauncher.ui.GoalScreen
import app.nolauncher.ui.GroupEditScreen
import app.nolauncher.ui.GroupsScreen
import app.nolauncher.ui.HiddenAppsScreen
import app.nolauncher.ui.HomeScreen
import app.nolauncher.ui.LimitPicker
import app.nolauncher.ui.LimitsScreen
import app.nolauncher.ui.LocalIcons
import app.nolauncher.ui.LocalKeyboardClosed
import app.nolauncher.ui.NotificationsSheet
import app.nolauncher.ui.HALF_SHEET
import app.nolauncher.ui.OnboardingScreen
import app.nolauncher.ui.Palette
import app.nolauncher.ui.PermissionItem
import app.nolauncher.ui.PermissionsScreen
import app.nolauncher.ui.AppTime
import app.nolauncher.ui.RenameDialog
import app.nolauncher.ui.ReportScreen
import app.nolauncher.ui.SettingItem
import app.nolauncher.ui.SettingsScreen
import app.nolauncher.ui.SidePanels
import app.nolauncher.ui.TodoPanel
import app.nolauncher.ui.WidgetsPanel
import app.nolauncher.ui.WidgetsScreen
import app.nolauncher.ui.filterApps
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sign

private enum class Screen {
    Onboarding, Setup, Home, Drawer, Blocked,
    Settings, Pick, Groups, GroupEdit, Limits, Permissions, Hidden,
    City, Goal, Widgets, Report,
}

/** The ordered app lists you can customise. */
private enum class ListKind { Home, Dock, Left, Right }

private const val SETUP_STEPS = 7
private const val LAYOUT_VERSION = 2

class MainActivity : ComponentActivity() {

    private val app get() = application as NoLauncherApp
    private val limits: Limits get() = app.limits
    private lateinit var focus: FocusMode

    private var screen by mutableStateOf(Screen.Home)
    private var setupStep by mutableIntStateOf(0)
    private var pickKind by mutableStateOf(ListKind.Home)
    private var pickReturn by mutableStateOf(Screen.Settings)

    private var reportReturn by mutableStateOf(Screen.Settings)
    private var widgetsReturn by mutableStateOf(Screen.Settings)

    private var query by mutableStateOf("")
    private var drawerCollapsed by mutableStateOf(false)
    private var homeDock by mutableStateOf(false)
    private var focusSignal by mutableIntStateOf(0)
    private var homeReset by mutableIntStateOf(0)
    /** Bumped when a reminder is tapped, to show the to-do list. */
    private var tasksSignal by mutableIntStateOf(0)

    private var focusOn by mutableStateOf(false)
    private var focusAccess by mutableStateOf(false)
    private var isDefault by mutableStateOf(true)
    private var notifAccess by mutableStateOf(false)
    private var limitsEnforced by mutableStateOf(false)
    private var contactsOk by mutableStateOf(false)
    private var notifyOk by mutableStateOf(false)
    private var onTime by mutableStateOf(false)
    /** The keyboard's height as Android reports it. */
    private var keyboardPx by mutableIntStateOf(0)
    private var usageOk by mutableStateOf(false)
    private var day by mutableLongStateOf(today())

    private var blockedPkg by mutableStateOf<String?>(null)
    private var editingGroup by mutableStateOf<String?>(null)
    private var limitFor by mutableStateOf<AppEntry?>(null)

    private val roleRequest =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { isDefault = checkDefault() }

    private val backupSave =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> if (uri != null) saveBackup(uri) }
    private val backupOpen =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) openBackup(uri) }

    private var asking: String? = null
    private var couldExplain = false
    private val permissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val permission = asking
            asking = null
            // Refused for good earlier: Android won't show the question again, so open the switch itself.
            if (!granted && permission != null && !couldExplain && !canExplain(permission)) {
                toast("Turn it on under Permissions")
                openOwnAppInfo()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        focus = FocusMode(this)
        screen = if (app.prefs.onboarded) Screen.Home else Screen.Onboarding
        handleBlocked(intent)
        handleTasks(intent)
        ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { v, insets ->
            keyboardPx = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            ViewCompat.onApplyWindowInsets(v, insets)
        }
        setContent {
            // Leave while the keyboard is sliding and Compose can miss that it closed, keeping its space.
            // So once Android has said it's closed, and it's had time to slide away, that space is dropped.
            var closed by remember { mutableStateOf(true) }
            LaunchedEffect(keyboardPx) { if (keyboardPx == 0) { delay(500); closed = true } else closed = false }
            CompositionLocalProvider(LocalIcons provides app.icons, LocalKeyboardClosed provides closed) {
                Root()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
        if (notifAccess) NotifListener.rebind(this)
        limits.rollover()
        app.widgets.start()
        ViewCompat.requestApplyInsets(window.decorView)
    }

    override fun onPause() {
        super.onPause()
        app.widgets.stop()
    }

    private fun refreshPermissions() {
        focusOn = focus.isOn
        focusAccess = focus.hasAccess
        isDefault = checkDefault()
        notifAccess = NotifListener.hasAccess(this)
        limitsEnforced = LimitService.isEnabled(this)
        contactsOk = Contacts.allowed(this)
        notifyOk = Reminders.canNotify(this)
        onTime = Reminders.onTime(this)
        usageOk = Usage.allowed(this)
        day = today()
    }

    override fun onStop() {
        super.onStop()
        // Coming back to the phone should always land on the calm home screen.
        if (screen == Screen.Drawer) screen = Screen.Home
        homeReset++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (handleBlocked(intent)) return
        // Home button pressed while we're already in front.
        if (screen != Screen.Onboarding && screen != Screen.Setup) screen = Screen.Home
        homeReset++
        handleTasks(intent)
    }

    private fun handleTasks(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_TASKS, false) != true) return
        intent.removeExtra(EXTRA_TASKS)
        if (screen == Screen.Home) tasksSignal++
    }

    private fun handleBlocked(intent: Intent?): Boolean {
        val pkg = intent?.getStringExtra(EXTRA_BLOCKED) ?: return false
        intent.removeExtra(EXTRA_BLOCKED)
        if (!app.prefs.onboarded) return false
        blockedPkg = pkg
        screen = Screen.Blocked
        return true
    }

    @Composable
    private fun Root() {
        val prefs = app.prefs
        val rawApps by app.repo.apps.collectAsState()
        val pinned by prefs.pinned.collectAsState()
        val dockKeys by prefs.dock.flow.collectAsState()
        val rightKeys by prefs.rightPanel.flow.collectAsState()
        val leftKeys by prefs.leftPanel.flow.collectAsState()
        val dockAuto by prefs.dock.auto.collectAsState()
        val leftAuto by prefs.leftPanel.auto.collectAsState()
        val hidden by prefs.hidden.collectAsState()
        val names by prefs.renames.collectAsState()
        val groups by prefs.groups.collectAsState()
        val notifs by NotifListener.apps.collectAsState()
        val limitMap by limits.limits.collectAsState()
        val pendingMap by limits.pending.collectAsState()
        val usage by limits.usage.collectAsState()
        val widgetsOn by app.widgets.enabled.collectAsState()

        val all = remember(rawApps, names) {
            rawApps.map { a -> names[a.key]?.let { a.copy(label = it) } ?: a }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
        }
        val visible = remember(all, hidden) { all.filter { it.key !in hidden } }
        val byKey = remember(all) { all.associateBy { it.key } }
        fun resolve(keys: List<String>) = keys.mapNotNull { byKey[it] }.filter { it.key !in hidden }
        val homeApps = remember(byKey, pinned, hidden) { resolve(pinned) }
        val dockApps = remember(byKey, dockKeys, hidden) { resolve(dockKeys) }
        val leftApps = remember(byKey, leftKeys, hidden) { resolve(leftKeys) }
        val rightApps = remember(byKey, rightKeys, hidden) { resolve(rightKeys) }
        val groupPages = remember(groups, byKey, hidden) {
            groups.map { g -> g to resolve(g.keys).sortedBy { it.label.lowercase() } }
        }
        val originalLabels = remember(rawApps) { rawApps.associate { it.key to it.label } }
        val notifRows = remember(notifs, all) {
            val byPkg = all.associateBy { it.packageName to it.user }
            notifs.map { n -> (byPkg[n.packageName to n.user]?.label ?: labelFor(n.packageName)) to n }
        }

        // Automatic layout on first run, and once more whenever it's improved.
        LaunchedEffect(rawApps) {
            if (prefs.layoutVersion < LAYOUT_VERSION && rawApps.isNotEmpty()) {
                val ctx = this@MainActivity
                prefs.setGroups(GroupSeeder.groups(ctx, rawApps))
                limits.seed(GroupSeeder.limits(ctx, rawApps))
                if (prefs.dock.flow.value.isEmpty()) prefs.dock.set(GroupSeeder.dock(rawApps))
                if (prefs.rightPanel.flow.value.isEmpty()) prefs.rightPanel.set(GroupSeeder.rightPanel(rawApps))
                if (prefs.leftPanel.flow.value.isEmpty()) prefs.leftPanel.set(GroupSeeder.leftPanel(rawApps))
                prefs.dedupe()
                prefs.layoutVersion = LAYOUT_VERSION
            }
        }

        // Once a day, the swipe right panel and the dock take in the apps you use most.
        LaunchedEffect(rawApps, usageOk, day, dockAuto, leftAuto) {
            val stamp = "$day $usageOk"
            if (rawApps.isEmpty() || !(dockAuto || leftAuto) || prefs.filled == stamp) return@LaunchedEffect
            val installed = rawApps.associateBy { it.key }
            prefs.fill(app.usage.mostUsed(rawApps).filter { k ->
                // Something you're trying to use less shouldn't get a front seat.
                k !in prefs.hidden.value && installed[k]?.let { it.packageName !in limits.limits.value } == true
            })
            prefs.filled = stamp
        }

        var menuFor by remember { mutableStateOf<AppEntry?>(null) }
        var renaming by remember { mutableStateOf<AppEntry?>(null) }

        // ── Side panels: -3 (to-do alone) -2 (to-do) -1 (right panel) 0 (closed) +1 (left panel) +2 (widgets) +3 (widgets alone)
        val scope = rememberCoroutineScope()
        val panel = remember { Animatable(0f) }
        // Where the panels rest, or are springing to. A swipe moves one stop from here, even mid-spring.
        var panelStop by remember { mutableFloatStateOf(0f) }
        val haptic = LocalHapticFeedback.current
        val dragged = remember { mutableFloatStateOf(0f) }
        val panelTo: (Float) -> Unit = { stop ->
            panelStop = stop
            scope.launch { panel.animateTo(stop, spring(1f, Spring.StiffnessMediumLow)) }
        }
        val panelDrag: (Float) -> Unit = { f ->
            dragged.floatValue += f
            val from = (panelStop - 1f).coerceAtLeast(-3f)
            val to = (panelStop + 1f).coerceAtMost(3f)
            scope.launch { panel.snapTo((panel.value + f).coerceIn(from, to)) }
        }
        val panelSettle: () -> Unit = {
            val d = dragged.floatValue
            dragged.floatValue = 0f
            // A short flick is enough, except to push the icons away: that takes a firmer one.
            val needed = if (abs(panelStop) == 2f && sign(d) == sign(panelStop)) 0.25f else 0.08f
            val stop = if (abs(d) > needed) (panelStop + sign(d)).coerceIn(-3f, 3f) else panelStop
            if (stop != panelStop) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            panelTo(stop)
        }
        val panelClose: () -> Unit = { panelTo(0f) }

        // ── Notifications: 0 (closed), 1 (the top half, home drops below), 2 (whole screen). Swiping up opens All apps.
        val halfPx = with(LocalDensity.current) { LocalConfiguration.current.screenHeightDp.dp.toPx() } * HALF_SHEET
        val tapPx = with(LocalDensity.current) { 48.dp.toPx() }
        val sheet = remember { Animatable(0f) }
        var sheetStop by remember { mutableFloatStateOf(0f) }
        val pulled = remember { mutableFloatStateOf(0f) }
        val sheetTo: (Float) -> Unit = { stop ->
            sheetStop = stop
            scope.launch { sheet.animateTo(stop, spring(1f, Spring.StiffnessMediumLow)) }
        }
        val sheetDrag: (Float) -> Unit = { dy ->
            pulled.floatValue += dy
            // The notifications belong to home itself, not to an open side panel.
            if (panelStop == 0f) {
                val from = (sheetStop - 1f).coerceAtLeast(0f)
                val to = (sheetStop + 1f).coerceAtMost(2f)
                scope.launch { sheet.snapTo((sheet.value + dy / halfPx).coerceIn(from, to)) }
            }
        }
        val sheetSettle: () -> Unit = {
            val d = pulled.floatValue
            pulled.floatValue = 0f
            if (sheetStop == 0f && d < -tapPx * 1.5f) {
                sheetTo(0f)
                drawerCollapsed = false
                screen = Screen.Drawer
            } else if (panelStop == 0f) {
                // Opening it all the way takes a firmer pull.
                val needed = if (sheetStop == 1f && d > 0f) tapPx * 2f else tapPx
                val stop = if (abs(d) > needed) (sheetStop + sign(d)).coerceIn(0f, 2f) else sheetStop
                if (stop != sheetStop) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                sheetTo(stop)
            }
        }
        LaunchedEffect(homeReset) { panelStop = 0f; sheetStop = 0f; homeDock = false; sheet.snapTo(0f); panel.snapTo(0f) }
        LaunchedEffect(tasksSignal) { if (tasksSignal > 0) panelTo(-2f) }

        // ── Search state is shared by the bar and the drawer.
        val keyboard = LocalSoftwareKeyboardController.current
        val focusManager = LocalFocusManager.current
        LaunchedEffect(panelStop) {
            // Swiped away from the to-do list or the widgets: stop writing.
            if (abs(panelStop) < 3f && screen == Screen.Home) { keyboard?.hide(); focusManager.clearFocus() }
        }
        LaunchedEffect(screen) {
            if (screen != Screen.Home) homeDock = false
            if (screen != Screen.Drawer) {
                query = ""
                drawerCollapsed = false
                keyboard?.hide()
                focusManager.clearFocus()
            }
        }

        val people by produceState(emptyList<Person>(), query, contactsOk) {
            if (!contactsOk || query.isBlank()) { value = emptyList(); return@produceState }
            delay(120)
            value = Contacts.search(this@MainActivity, query)
        }

        val open: (AppEntry) -> Unit = { a ->
            if (limits.isBlocked(a.packageName)) {
                blockedPkg = a.packageName
                screen = Screen.Blocked
            } else if (!app.repo.launch(a)) {
                toast("Couldn't open ${a.label}")
            }
        }
        val showMenu: (AppEntry) -> Unit = { menuFor = it }
        val openSettings: () -> Unit = { panelClose(); screen = Screen.Settings }
        fun editList(kind: ListKind, returnTo: Screen) {
            pickKind = kind; pickReturn = returnTo; screen = Screen.Pick
        }

        // Back never leaves the launcher; it just steps toward home.
        BackHandler {
            screen = when (screen) {
                Screen.Hidden, Screen.Groups, Screen.Limits, Screen.Permissions -> Screen.Settings
                Screen.Widgets -> widgetsReturn
                Screen.Report -> reportReturn
                Screen.Pick -> pickReturn
                Screen.GroupEdit -> Screen.Groups
                Screen.Setup -> when {
                    setupStep > 0 -> { setupStep--; Screen.Setup }
                    prefs.onboarded -> Screen.Settings
                    else -> Screen.Onboarding
                }
                Screen.Onboarding -> Screen.Onboarding
                else -> Screen.Home
            }
        }
        BackHandler(enabled = screen == Screen.Home && homeDock) { homeDock = false }
        // Editors opened from a panel come back to it, so it can still be open behind them.
        BackHandler(enabled = screen == Screen.Home && panelStop != 0f) { panelTo(panelStop - sign(panelStop)) }

        BackHandler(enabled = screen == Screen.Home && sheetStop != 0f) { sheetTo((sheetStop - 1f).coerceAtLeast(0f)) }

        // ── Shared lists for the editors.
        fun listFor(kind: ListKind) = when (kind) {
            ListKind.Home -> pinned
            ListKind.Dock -> dockKeys
            ListKind.Left -> leftKeys
            ListKind.Right -> rightKeys
        }
        fun toggle(kind: ListKind, a: AppEntry) {
            val from = prefs.placeOf(a.key)
            val wasAuto = (kind == ListKind.Dock && dockAuto) || (kind == ListKind.Left && leftAuto)
            val ok = when (kind) {
                ListKind.Home -> prefs.setPinned(a.key, a.key !in pinned)
                ListKind.Dock -> prefs.dock.toggle(a.key)
                ListKind.Left -> prefs.leftPanel.toggle(a.key)
                ListKind.Right -> prefs.rightPanel.toggle(a.key)
            }
            val to = prefs.placeOf(a.key)
            if (!ok) toast("That's the maximum")
            else if (wasAuto) toast("Most used apps is off. This list is yours now")
            else if (from != null && to != null && from != to) toast("Moved from $from to $to")
        }
        fun reorder(kind: ListKind, keys: List<String>) = when (kind) {
            ListKind.Home -> prefs.setPinnedOrder(keys)
            ListKind.Dock -> prefs.dock.set(keys)
            ListKind.Left -> prefs.leftPanel.set(keys)
            ListKind.Right -> prefs.rightPanel.set(keys)
        }
        fun maxFor(kind: ListKind) = when (kind) {
            ListKind.Home -> Prefs.MAX_PINNED
            ListKind.Dock -> Prefs.MAX_DOCK
            else -> Prefs.MAX_PANEL
        }
        val listText = mapOf(
            ListKind.Home to ("Home" to "Up to 7 names on your home screen."),
            ListKind.Dock to ("Dock" to "Small icons beside search. Scroll the dock sideways to see them all."),
            ListKind.Left to ("Swipe right" to "These slide in from the left when you swipe right on home. Swipe right again for your widgets."),
            ListKind.Right to ("Swipe left" to "These slide in from the right when you swipe left on home. Swipe left again for your to-do list."),
        )
        @Composable
        fun ListEditor(kind: ListKind, step: String?, cta: String, onDone: () -> Unit) {
            val (title, sub) = listText.getValue(kind)
            AppChecklist(
                title = title, subtitle = sub, apps = visible, selected = listFor(kind), max = maxFor(kind),
                showIcons = kind != ListKind.Home, step = step, cta = cta,
                onToggle = { toggle(kind, it) }, onReorder = { reorder(kind, it) }, onDone = onDone,
                auto = when (kind) { ListKind.Dock -> dockAuto; ListKind.Left -> leftAuto; else -> null },
                onAuto = { if (kind == ListKind.Dock) prefs.dock.setAuto(!dockAuto) else prefs.leftPanel.setAuto(!leftAuto) },
                onAllowUsage = if (usageOk) null else ::requestUsage,
            )
        }

        val permissionItems = listOf(
            PermissionItem("Default home", "So the home button always brings you here", isDefault, ::requestDefaultHome),
            PermissionItem("Time limits", "Closes apps when their time is up. Also locks the phone when you double-tap home", limitsEnforced, ::requestLimitEnforcement),
            PermissionItem("Notification names", "Swipe down to see who's waiting — names only", notifAccess, ::requestNotifAccess),
            PermissionItem("Task reminders", "Notifications for tasks you give a time", notifyOk, ::requestReminders),
            PermissionItem("Reminders on time", "Without it Android may show them a few minutes late", onTime, ::requestOnTime),
            PermissionItem("App usage", "Puts your most used apps in the swipe right panel and dock, and shows screen time", usageOk, ::requestUsage),
            PermissionItem("Contacts", "Find people to call from search", contactsOk) { askPermission(Manifest.permission.READ_CONTACTS) },
            PermissionItem("Focus", "The moon in the dock turns on Do Not Disturb", focusAccess) {
                safeStart(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            },
        )

        // Sideways drags are read here, on something that never moves: measured on a moving panel, a quick
        // second swipe would travel along with it and look like no movement at all.
        val panelPx = with(LocalDensity.current) { panelWidth(LocalConfiguration.current.screenWidthDp.dp).toPx() }
        val panelsMove = screen == Screen.Home && menuFor == null && limitFor == null && renaming == null
        // One direction at a time: the notifications don't move sideways, and the to-do list and widgets scroll.
        val sideways = if (!panelsMove || sheetStop != 0f) Modifier else Modifier.pointerInput(panelPx) {
            detectHorizontalDragGestures(onDragEnd = panelSettle, onDragCancel = panelSettle) { change, dx ->
                change.consume(); panelDrag(dx / panelPx)
            }
        }
        val upDown = if (!panelsMove || abs(panelStop) > 1f) Modifier else Modifier.pointerInput(halfPx) {
            detectVerticalDragGestures(onDragEnd = sheetSettle, onDragCancel = sheetSettle) { change, dy ->
                change.consume(); sheetDrag(dy)
            }
        }
        Box(Modifier.fillMaxSize().background(Palette.Bg).then(sideways).then(upDown)) {
            AnimatedContent(
                targetState = screen,
                transitionSpec = {
                    when {
                        targetState == Screen.Drawer ->
                            (fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 10 }) togetherWith fadeOut(tween(140))
                        else -> fadeIn(tween(220)) togetherWith fadeOut(tween(160))
                    }
                },
                label = "screen",
            ) { s ->
                when (s) {
                    Screen.Onboarding -> OnboardingScreen(onRestore = ::chooseBackup, onStart = {
                        if (!checkDefault()) requestDefaultHome()
                        setupStep = 0
                        screen = Screen.Setup
                    })

                    Screen.Setup -> {
                        val step = "Step ${setupStep + 1} of $SETUP_STEPS"
                        val next: () -> Unit = {
                            if (setupStep < SETUP_STEPS - 1) setupStep++ else {
                                prefs.onboarded = true
                                screen = Screen.Home
                            }
                        }
                        when (setupStep) {
                            0 -> ListEditor(ListKind.Home, step, "Next", next)
                            1 -> ListEditor(ListKind.Dock, step, "Next", next)
                            2 -> ListEditor(ListKind.Left, step, "Next", next)
                            3 -> WidgetsScreen(
                                on = widgetsOn, step = step, cta = "Next",
                                onToggle = { app.widgets.setEnabled(it, it !in widgetsOn) }, onDone = next,
                            )
                            4 -> ListEditor(ListKind.Right, step, "Next", next)
                            5 -> LimitsScreen(
                                apps = visible.distinctBy { it.packageName }.filterNot { isProtected(it.packageName) },
                                limits = limitMap, pending = pendingMap, usage = usage, enforced = limitsEnforced,
                                onEnable = ::requestLimitEnforcement, onPick = { limitFor = it },
                                step = step, cta = "Next", onCta = next,
                            )
                            else -> PermissionsScreen(permissionItems, step, "Finish", ::openOwnAppInfo, next)
                        }
                    }

                    Screen.Home -> HomeScreen(
                        apps = homeApps,
                        onOpen = open,
                        onMenu = showMenu,
                        onSettings = openSettings,
                        panelNow = { panel.value },
                        onPanelClose = { if (sheetStop != 0f) sheetTo(0f) else if (panel.value != 0f) panelClose() },
                        onLock = { if (sheetStop == 0f && panelStop == 0f) lockPhone() },
                        fall = { sheet.value.coerceAtMost(1f) * (halfPx / 2f + tapPx / 2f) },
                    )

                    Screen.Drawer -> DrawerScreen(
                        apps = visible,
                        groups = groupPages,
                        query = query,
                        onOpen = open,
                        onMenu = showMenu,
                        onClose = { screen = Screen.Home },
                        // Scrolling only puts the keyboard away; the dock opens only from its button.
                        onScrolled = {
                            keyboard?.hide()
                            focusManager.clearFocus()
                        },
                        onEditGroup = { g -> editingGroup = g.id; screen = Screen.GroupEdit },
                        onWebSearch = ::webSearch,
                        onAddTask = { text ->
                            if (app.todos.add(listOf(text.trim())) != null) { toast("Added to tasks"); screen = Screen.Home }
                            else toast("Your list is full")
                        },
                        onCopy = ::copy,
                        people = people,
                        onCall = ::call,
                        onAllowContacts = if (contactsOk) null else { { askPermission(Manifest.permission.READ_CONTACTS) } },
                    )

                    Screen.Blocked -> {
                        val pkg = blockedPkg.orEmpty()
                        BlockScreen(
                            label = all.firstOrNull { it.packageName == pkg }?.label ?: labelFor(pkg),
                            usedMinutes = ((usage[pkg] ?: 0L) / 60_000).toInt(),
                            limitMinutes = limitMap[pkg] ?: 0,
                            canExtend = limits.canExtend(pkg),
                            onHome = { screen = Screen.Home; homeReset++ },
                            onExtend = {
                                limits.extend(pkg)
                                screen = Screen.Home
                                all.firstOrNull { it.packageName == pkg }?.let { app.repo.launch(it) }
                                    ?: packageManager.getLaunchIntentForPackage(pkg)?.let { safeStart(it) }
                            },
                        )
                    }

                    Screen.Settings -> SettingsScreen(
                        listOf(
                            SettingItem("Home apps", "${homeApps.size} of ${Prefs.MAX_PINNED}") { editList(ListKind.Home, Screen.Settings) },
                            SettingItem("Dock", if (dockAuto) "Most used · ${dockApps.size} apps" else "${dockApps.size} quick apps beside search") { editList(ListKind.Dock, Screen.Settings) },
                            SettingItem("Swipe right panel", if (leftAuto) "Most used · ${leftApps.size} apps" else "${leftApps.size} apps") { editList(ListKind.Left, Screen.Settings) },
                            SettingItem("Swipe left panel", "${rightApps.size} apps") { editList(ListKind.Right, Screen.Settings) },
                            SettingItem("Widgets", "Swipe right twice · ${widgetsOn.size} of ${Widget.entries.size} on") {
                                widgetsReturn = Screen.Settings; screen = Screen.Widgets
                            },
                            SettingItem("Report", "Tasks, daily activities, steps and screen time") {
                                reportReturn = Screen.Settings; screen = Screen.Report
                            },
                            SettingItem("Groups", "${groups.size} groups in All apps") { screen = Screen.Groups },
                            SettingItem(
                                "Time limits",
                                when {
                                    limitMap.isEmpty() -> "None"
                                    !limitsEnforced -> "${limitMap.size} apps · not enforced yet"
                                    else -> "${limitMap.size} apps"
                                },
                            ) { screen = Screen.Limits },
                            SettingItem("Permissions", "${permissionItems.count { it.on }} of ${permissionItems.size} on") {
                                screen = Screen.Permissions
                            },
                            SettingItem("Hidden apps", if (hidden.isEmpty()) "None" else "${hidden.size} hidden") { screen = Screen.Hidden },
                            SettingItem("Save a backup", "Layout, tasks, routine, limits and report, in a file you keep") {
                                val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                                tryDocuments { backupSave.launch("NoLauncher-backup-$date.json") }
                            },
                            SettingItem("Restore a backup", "Replaces what's here with the file you choose") { chooseBackup() },
                            SettingItem("Run setup again", "Walk through every step") { setupStep = 0; screen = Screen.Setup },
                            SettingItem("Phone settings", null) { safeStart(Intent(Settings.ACTION_SETTINGS)) },
                        )
                    )

                    Screen.Pick -> ListEditor(pickKind, null, "Done") { screen = pickReturn }

                    Screen.Permissions -> PermissionsScreen(permissionItems, null, "Done", ::openOwnAppInfo) {
                        screen = Screen.Settings
                    }

                    Screen.Groups -> GroupsScreen(
                        groups = groups,
                        onOpen = { g -> editingGroup = g.id; screen = Screen.GroupEdit },
                        onMoveUp = { g -> prefs.moveGroupUp(g.id) },
                        onNew = {
                            val g = prefs.addGroup("New group")
                            editingGroup = g.id
                            screen = Screen.GroupEdit
                        },
                        onResort = {
                            prefs.setGroups(GroupSeeder.groups(this@MainActivity, rawApps))
                            toast("Sorted")
                        },
                    )

                    Screen.GroupEdit -> {
                        val g = groups.firstOrNull { it.id == editingGroup }
                        if (g == null) {
                            LaunchedEffect(Unit) { screen = Screen.Groups }
                        } else {
                            GroupEditScreen(
                                group = g,
                                apps = visible,
                                onRename = { n -> prefs.updateGroup(g.id) { it.copy(name = n) } },
                                onToggle = { a ->
                                    prefs.updateGroup(g.id) {
                                        it.copy(keys = if (a.key in it.keys) it.keys - a.key else it.keys + a.key)
                                    }
                                },
                                onDelete = { prefs.deleteGroup(g.id); screen = Screen.Groups },
                                onDone = { screen = Screen.Groups },
                            )
                        }
                    }

                    Screen.Limits -> LimitsScreen(
                        apps = visible.distinctBy { it.packageName }.filterNot { isProtected(it.packageName) },
                        limits = limitMap,
                        pending = pendingMap,
                        usage = usage,
                        enforced = limitsEnforced,
                        onEnable = ::requestLimitEnforcement,
                        onPick = { limitFor = it },
                    )

                    Screen.Report -> {
                        val days by app.history.days.collectAsState()
                        val activities by app.widgets.activities.collectAsState()
                        val goal by app.widgets.goal.collectAsState()
                        val screenTime by app.history.screen.collectAsState()
                        val use by app.usage.today.collectAsState()
                        LaunchedEffect(usageOk, rawApps) { app.usage.refresh(rawApps, Usage.WEEK) }
                        ReportScreen(
                            days = days,
                            activities = activities.map { it.name },
                            tasksLeft = app.todos.tasks.count { !it.done && it.text.isNotBlank() },
                            stepGoal = goal.steps,
                            screen = screenTime,
                            apps = (limitMap.keys + use.orEmpty().keys).map { pkg ->
                                val ms = maxOf(usage[pkg] ?: 0L, use?.get(pkg)?.ms ?: 0L)
                                AppTime(all.firstOrNull { it.packageName == pkg }?.label ?: labelFor(pkg), (ms / 60_000).toInt(), limitMap[pkg])
                            }.filter { it.minutes > 0 }.sortedByDescending { it.minutes }.take(8),
                            onAllowUsage = if (usageOk) null else ::requestUsage,
                        )
                    }

                    Screen.City -> CityScreen(app.widgets) { screen = Screen.Home }

                    Screen.Goal -> GoalScreen(app.widgets) { screen = Screen.Home }

                    Screen.Widgets -> WidgetsScreen(
                        on = widgetsOn, step = null, cta = "Done",
                        onToggle = { app.widgets.setEnabled(it, it !in widgetsOn) },
                        onDone = { screen = widgetsReturn },
                    )

                    Screen.Hidden -> HiddenAppsScreen(
                        apps = all.filter { it.key in hidden },
                        onUnhide = { prefs.setHidden(it.key, false) },
                    )
                }
            }

            // ── The bar: a dock on home, a search field in All apps (it shrinks back to the dock as you scroll).
            AnimatedVisibility(
                visible = screen == Screen.Home || screen == Screen.Drawer,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(120)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                BottomBar(
                    expanded = if (screen == Screen.Drawer) !drawerCollapsed else !homeDock,
                    editable = screen == Screen.Drawer,
                    query = query,
                    onQuery = { query = it },
                    focusSignal = focusSignal,
                    onGo = {
                        filterApps(visible, query).firstOrNull()?.let(open)
                            ?: people.firstOrNull()?.let(::call)
                            ?: sum(query)?.let(::copy)
                            ?: if (query.isNotBlank()) webSearch(query) else Unit
                    },
                    onSearchTap = {
                        panelClose()
                        drawerCollapsed = false
                        homeDock = false
                        screen = Screen.Drawer
                        focusSignal++
                    },
                    onShowDock = { if (screen == Screen.Drawer) drawerCollapsed = true else homeDock = true },
                    onHideDock = { if (screen == Screen.Drawer) drawerCollapsed = false else homeDock = false },
                    dock = dockApps,
                    focusOn = focusOn,
                    onFocus = ::toggleFocus,
                    onOpen = open,
                    onEditDock = { editList(ListKind.Dock, screen) },
                    onSettings = openSettings,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .keyboardPadding()
                        .graphicsLayer {
                            if (screen == Screen.Home) {
                                alpha = (1f - abs(panel.value).coerceIn(0f, 1f)) * (1f - sheet.value.coerceIn(0f, 1f))
                                translationY = sheet.value.coerceIn(0f, 1f) * size.height
                            }
                        },
                )
            }

            if (screen == Screen.Home) {
                SidePanels(
                    progressNow = { panel.value },
                    left = leftApps,
                    widgets = {
                        WidgetsPanel(
                            widgets = app.widgets,
                            usage = app.usage,
                            apps = all,
                            editing = panelStop == 3f,
                            onAllow = ::allowWidget,
                            onCity = { screen = Screen.City },
                            onGoal = { screen = Screen.Goal },
                            onEvent = { e ->
                                safeStart(
                                    Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id))
                                        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin)
                                        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end)
                                )
                            },
                            onEdit = { widgetsReturn = Screen.Home; screen = Screen.Widgets },
                            onReport = { reportReturn = Screen.Home; screen = Screen.Report },
                        )
                    },
                    right = rightApps,
                    todo = { TodoPanel(app.todos, app.widgets, editing = panelStop == -3f, onRemind = ::pickReminder) },
                    onOpen = open,
                    onMenu = showMenu,
                    onEdit = { leftSide ->
                        panelClose()
                        editList(if (leftSide) ListKind.Left else ListKind.Right, Screen.Home)
                    },
                    onEditWidgets = { widgetsReturn = Screen.Home; screen = Screen.Widgets },
                    homeCount = homeApps.size,
                )
            }

            if (screen == Screen.Home) {
                NotificationsSheet(
                    progressNow = { sheet.value },
                    hasAccess = notifAccess,
                    items = notifRows,
                    onOpen = ::openFromNotification,
                    onClear = { NotifListener.dismiss(it.keys) },
                    onClearAll = { NotifListener.dismissAll() },
                    onGrantAccess = ::requestNotifAccess,
                    onAppInfo = ::openOwnAppInfo,
                    onDrag = sheetDrag,
                    onDragEnd = sheetSettle,
                )
            }

            AnimatedVisibility(menuFor != null, enter = fadeIn(tween(160)), exit = fadeOut(tween(120))) {
                // Keep the last value around during the exit animation.
                val a = remember { mutableStateOf(menuFor) }.apply { if (menuFor != null) value = menuFor }.value
                    ?: return@AnimatedVisibility
                AppMenu(
                    app = a,
                    pinned = a.key in pinned,
                    homeFull = pinned.size >= Prefs.MAX_PINNED,
                    onDismiss = { menuFor = null },
                    onTogglePin = { toggle(ListKind.Home, a); menuFor = null },
                    onRename = { menuFor = null; renaming = a },
                    onHide = { prefs.setHidden(a.key, true); menuFor = null; toast("${a.label} hidden") },
                    onInfo = { menuFor = null; app.repo.openDetails(a) },
                    onUninstall = { menuFor = null; uninstall(a) },
                    limitText = limitMap[a.packageName]?.let { "$it min" } ?: "none",
                    onLimit = {
                        menuFor = null
                        if (isProtected(a.packageName)) toast("Settings can't be limited") else limitFor = a
                    },
                )
            }

            limitFor?.let { a ->
                LimitPicker(
                    label = a.label,
                    usedMinutes = ((usage[a.packageName] ?: 0L) / 60_000).toInt(),
                    current = limitMap[a.packageName],
                    pending = pendingMap[a.packageName],
                    onDismiss = { limitFor = null },
                    onPick = { m ->
                        when (limits.setLimit(a.packageName, m)) {
                            Limits.Change.Tomorrow -> toast("Starts tomorrow")
                            Limits.Change.Applied -> if (!limitsEnforced) toast("Turn on Time limits in Settings → Permissions")
                            Limits.Change.NoChange -> Unit
                        }
                        limitFor = null
                    },
                )
            }

            renaming?.let { a ->
                RenameDialog(
                    app = a,
                    originalLabel = originalLabels[a.key] ?: a.label,
                    onDismiss = { renaming = null },
                    onSave = { name ->
                        val original = originalLabels[a.key]
                        prefs.rename(a.key, name?.takeIf { it.isNotBlank() && it.trim() != original })
                        renaming = null
                    },
                )
            }
        }
    }

    // ── System integrations ──────────────────────────────────────────────

    /** Never let a limit lock you out of Settings (that's where limits are turned off). */
    private fun isProtected(pkg: String): Boolean =
        pkg == packageManager.resolveActivity(Intent(Settings.ACTION_SETTINGS), 0)?.activityInfo?.packageName

    private fun labelFor(pkg: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    private fun openFromNotification(n: NotifApp) {
        if (limits.isBlocked(n.packageName)) {
            blockedPkg = n.packageName; screen = Screen.Blocked; return
        }
        val entry = app.repo.apps.value.firstOrNull { it.packageName == n.packageName && it.user == n.user }
        val ok = entry?.let { app.repo.launch(it) }
            ?: packageManager.getLaunchIntentForPackage(n.packageName)?.let { safeStart(it, quiet = true) }
            ?: false
        if (!ok) toast("Can't open this app directly")
    }

    private fun canExplain(permission: String) =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && shouldShowRequestPermissionRationale(permission)

    private fun allowWidget(w: Widget) {
        if (w == Widget.Screen) { requestUsage(); return }
        askPermission(app.widgets.permissionFor(w) ?: return)
    }

    private fun askPermission(permission: String) {
        asking = permission
        couldExplain = canExplain(permission)
        permissionRequest.launch(permission)
    }

    // ── Backup ──────────────────────────────────────────────────────────

    // Some phones and emulators ship without Android's file picker.
    private fun tryDocuments(open: () -> Unit) {
        runCatching(open).onFailure { toast("Not available on this phone") }
    }

    /** File pickers label .json files differently, so any file can be picked; it's checked before use. */
    private fun chooseBackup() = tryDocuments { backupOpen.launch(arrayOf("*/*")) }

    private fun saveBackup(uri: Uri) {
        app.limits.flush()
        app.history.save()
        val ok = runCatching {
            contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Backup.write(this).toByteArray()) }
        }.isSuccess
        toast(if (ok) "Backup saved" else "Couldn't save the backup")
    }

    private fun openBackup(uri: Uri) {
        val backup = runCatching {
            contentResolver.openInputStream(uri)!!.use { Backup.read(it.bufferedReader().readText()) }
        }.getOrNull()
        if (backup == null) { toast("That isn't a NoLauncher backup"); return }
        AlertDialog.Builder(this)
            .setTitle("Restore this backup?")
            .setMessage("Saved ${DateFormat.getMediumDateFormat(this).format(Date(backup.savedAt))}. It replaces your layout, tasks, routine and report. If a time limit differs, the stricter one stays.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Restore") { _, _ ->
                if (Backup.restore(this, backup)) restart() else toast("Couldn't restore the backup")
            }
            .show()
    }

    /** Everything in memory is from before the restore, so start from scratch. */
    private fun restart() {
        startActivity(Intent.makeRestartActivityTask(ComponentName(this, MainActivity::class.java)))
        Runtime.getRuntime().exit(0)
    }

    private fun requestUsage() {
        val own = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.fromParts("package", packageName, null))
        if (!safeStart(own, quiet = true)) safeStart(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }

    private fun requestReminders() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifyOk) askPermission(Manifest.permission.POST_NOTIFICATIONS)
        else openOwnAppInfo()
    }

    private fun requestOnTime() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !onTime) {
            safeStart(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", packageName, null)))
        } else toast("Already on")
    }

    /** A date, then a time. A task that already has one can drop it here too. */
    private fun pickReminder(task: Task) {
        val at = Calendar.getInstance().apply {
            if (task.remindAt != null) timeInMillis = task.remindAt else add(Calendar.HOUR_OF_DAY, 1)
            if (task.remindAt == null) set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        DatePickerDialog(this, { _, y, m, d ->
            TimePickerDialog(this, { _, h, min ->
                at.set(y, m, d, h, min)
                if (at.timeInMillis <= System.currentTimeMillis()) {
                    toast("That time has passed")
                } else {
                    app.todos.remindAt(task.id, at.timeInMillis)
                    if (!notifyOk) requestReminders()
                    else if (!onTime) toast("May be a few minutes late. Settings → Permissions → Reminders on time")
                }
            }, at.get(Calendar.HOUR_OF_DAY), at.get(Calendar.MINUTE), DateFormat.is24HourFormat(this)).show()
        }, at.get(Calendar.YEAR), at.get(Calendar.MONTH), at.get(Calendar.DAY_OF_MONTH)).apply {
            datePicker.minDate = System.currentTimeMillis() - 1000
            if (task.remindAt != null) setButton(DatePickerDialog.BUTTON_NEUTRAL, "No reminder") { _, _ -> app.todos.remindAt(task.id, null) }
        }.show()
    }

    /** Opens the dialler with the number filled in; you press call. */
    private fun call(p: Person) {
        safeStart(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", p.number, null)))
    }

    private fun lockPhone() {
        when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.P -> toast("Locking needs Android 9 or newer")
            !LimitService.isEnabled(this) -> toast("To lock with a double tap, turn on Time limits in Settings → Permissions")
            !LimitService.lock() -> toast("Couldn't lock. Try again in a moment")
        }
    }

    private fun requestNotifAccess() {
        if (NotifListener.hasAccess(this)) {
            toast("Already on"); return
        }
        val detail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, NotifListener.component(this).flattenToString())
        } else null
        if (detail == null || !safeStart(detail, quiet = true)) {
            safeStart(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
    }

    private fun requestLimitEnforcement() {
        if (LimitService.isEnabled(this)) {
            toast("Already on"); return
        }
        toast("Find “NoLauncher time limits” and turn it on")
        safeStart(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun openOwnAppInfo() {
        safeStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }

    private fun toggleFocus() {
        if (!focus.isSupported) {
            toast("Focus needs Android 6 or newer"); return
        }
        if (!focus.hasAccess) {
            toast("Allow access so Focus can silence notifications")
            safeStart(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            return
        }
        if (focus.set(!focus.isOn)) focusOn = focus.isOn
        toast(if (focusOn) "Focus on" else "Focus off")
    }

    private fun checkDefault(): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName == packageName
    }

    private fun requestDefaultHome() {
        if (checkDefault()) {
            toast("Already your home app"); return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                runCatching { roleRequest.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME)) }
                    .onSuccess { return }
            }
        }
        safeStart(Intent(Settings.ACTION_HOME_SETTINGS))
    }

    private fun uninstall(a: AppEntry) {
        safeStart(
            Intent(Intent.ACTION_DELETE, Uri.fromParts("package", a.packageName, null))
                .putExtra(Intent.EXTRA_USER, a.user)
        )
    }

    private fun webSearch(query: String) {
        val search = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query)
        if (!safeStart(search, quiet = true)) {
            safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))))
        }
    }

    private fun safeStart(intent: Intent, quiet: Boolean = false): Boolean = runCatching {
        startActivity(intent)
    }.onFailure { if (!quiet) toast("Not available on this phone") }.isSuccess

    private fun copy(text: String) {
        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Result", text))
        // Android 13 and newer show their own confirmation.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) toast("Copied")
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    companion object {
        const val EXTRA_BLOCKED = "app.nolauncher.BLOCKED"
        const val EXTRA_TASKS = "app.nolauncher.TASKS"
    }
}
