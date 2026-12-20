package app.ink.launcher

import android.annotation.SuppressLint
import android.app.Activity
import android.app.ActivityOptions
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Rect
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max

class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var icons: IconCache
    private lateinit var adapter: AppListAdapter

    private lateinit var root: FrameLayout
    private lateinit var home: LinearLayout
    private lateinit var drawer: LinearLayout
    private lateinit var search: EditText
    private lateinit var list: ListView
    private lateinit var empty: TextView
    private lateinit var favorites: LinearLayout
    private lateinit var homeEmpty: TextView
    private lateinit var battery: TextView
    private lateinit var setDefault: TextView
    private lateinit var firstHint: TextView
    private lateinit var phone: ImageView
    private lateinit var camera: ImageView

    private var allApps: List<AppEntry> = emptyList()
    private var drawerOpen = false
    private var darkApplied = false
    private var tint = ColorStateList.valueOf(0)
    private var flung = false
    private var listAtTopOnDown = true

    private val main = Handler(Looper.getMainLooper())
    private val loader = Executors.newSingleThreadExecutor()
    private val launcherApps by lazy { getSystemService(LauncherApps::class.java) }
    private val imm by lazy { getSystemService(InputMethodManager::class.java) }

    // ---------------------------------------------------------------- lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = Prefs(this)
        darkApplied = Ui.applyTheme(this, prefs)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        Ui.edgeToEdge(window)

        icons = IconCache.get(this)
        tint = ColorStateList.valueOf(Ui.fg(this))

        root = findViewById(R.id.root)
        home = findViewById(R.id.home)
        drawer = findViewById(R.id.drawer)
        search = findViewById(R.id.search)
        list = findViewById(R.id.list)
        empty = findViewById(R.id.empty)
        favorites = findViewById(R.id.favorites)
        homeEmpty = findViewById(R.id.homeEmpty)
        battery = findViewById(R.id.battery)
        setDefault = findViewById(R.id.setDefault)
        firstHint = findViewById(R.id.firstHint)
        phone = findViewById(R.id.phone)
        camera = findViewById(R.id.camera)

        setupInsets()
        setupHome()
        setupDrawer()

        launcherApps.registerCallback(packageCallback, main)
        reload()
    }

    override fun onDestroy() {
        launcherApps.unregisterCallback(packageCallback)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        if (Ui.isDark(this, prefs) != darkApplied) {
            recreate()
            return
        }
        applySettings()
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(batteryReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(batteryReceiver, filter)
        }
        sticky?.let { updateBattery(it) }
    }

    override fun onStop() {
        super.onStop()
        try { unregisterReceiver(batteryReceiver) } catch (_: Throwable) {}
        // Coming back to the launcher should always land on the calm home screen.
        if (drawerOpen) closeDrawer(animate = false)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        // Home button pressed while we're already in front.
        if (drawerOpen) closeDrawer(animate = true)
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (drawerOpen) closeDrawer(animate = true)
        // A launcher never finishes on back.
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (Ui.isDark(this, prefs) != darkApplied) recreate()
    }

    // ---------------------------------------------------------------- data

    private fun reload() {
        loader.execute {
            val apps = AppStore.load(this)
            main.post {
                allApps = apps
                refreshList()
                renderFavorites()
                icons.loadAll(apps) {
                    adapter.notifyDataSetChanged()
                    renderFavorites()
                }
            }
        }
    }

    private val reloadRunnable = Runnable { reload() }
    private fun scheduleReload(pkg: String?) {
        if (pkg != null) icons.forgetPackage(pkg)
        main.removeCallbacks(reloadRunnable)
        main.postDelayed(reloadRunnable, 400)
    }

    private val packageCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String?, user: UserHandle?) = scheduleReload(packageName)
        override fun onPackageAdded(packageName: String?, user: UserHandle?) = scheduleReload(packageName)
        override fun onPackageChanged(packageName: String?, user: UserHandle?) = scheduleReload(packageName)
        override fun onPackagesAvailable(names: Array<out String>?, user: UserHandle?, replacing: Boolean) =
            scheduleReload(null)
        override fun onPackagesUnavailable(names: Array<out String>?, user: UserHandle?, replacing: Boolean) =
            scheduleReload(null)
    }

    private fun visibleApps(): List<AppEntry> {
        val hidden = prefs.hidden
        return allApps.filter { it.key !in hidden }
    }

    // ---------------------------------------------------------------- home

    private fun setupHome() {
        home.setOnLongClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
            true
        }
        findViewById<View>(R.id.clock).setOnClickListener {
            safeStart(Intent(AlarmClock.ACTION_SHOW_ALARMS))
        }
        findViewById<View>(R.id.date).setOnClickListener {
            safeStart(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))
        }
        phone.setOnClickListener { openDialer() }
        camera.setOnClickListener { openCamera() }
        setDefault.setOnClickListener { safeStart(Intent(Settings.ACTION_HOME_SETTINGS)) }
    }

    private fun applySettings() {
        tint = ColorStateList.valueOf(Ui.fg(this))
        phone.imageTintList = tint
        camera.imageTintList = tint
        val dock = if (prefs.showDockIcons) View.VISIBLE else View.GONE
        phone.visibility = dock
        camera.visibility = dock
        battery.visibility = if (prefs.showBattery) View.VISIBLE else View.GONE
        setDefault.visibility = if (isDefaultLauncher()) View.GONE else View.VISIBLE
        firstHint.visibility = if (prefs.seenHint) View.GONE else View.VISIBLE
        adapter.showIcons = prefs.showIcons
        adapter.tint = tint
        // Labels may have been renamed / apps hidden from settings.
        allApps.forEach { AppStore.applyLabel(it, prefs) }
        refreshList()
        renderFavorites()
    }

    private fun renderFavorites() {
        favorites.removeAllViews()
        val byKey = allApps.associateBy { it.key }
        val favs = prefs.favorites.mapNotNull { byKey[it] }
        homeEmpty.visibility = if (favs.isEmpty() && allApps.isNotEmpty()) View.VISIBLE else View.GONE
        val inflater = LayoutInflater.from(this)
        for (e in favs) {
            val row = inflater.inflate(R.layout.item_home, favorites, false)
            row.findViewById<TextView>(R.id.label).text = e.label
            AppListAdapter.bindIcon(row.findViewById(R.id.icon), e, icons, prefs.showIcons, tint)
            row.setOnClickListener { launch(e, row) }
            row.setOnLongClickListener { showMenu(e, row, fromHome = true); true }
            favorites.addView(row)
        }
    }

    private fun updateBattery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level < 0 || scale <= 0) return
        val pct = level * 100 / scale
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        battery.text = "  ·  $pct%" + if (charging) " ⚡" else ""
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = updateBattery(intent)
    }

    // ---------------------------------------------------------------- drawer

    private fun setupDrawer() {
        adapter = AppListAdapter(this, icons)
        list.adapter = adapter
        list.setOnItemClickListener { _, view, position, _ -> launch(adapter.getItem(position), view) }
        list.setOnItemLongClickListener { _, view, position, _ ->
            showMenu(adapter.getItem(position), view, fromHome = false); true
        }
        list.setOnScrollListener(object : android.widget.AbsListView.OnScrollListener {
            override fun onScrollStateChanged(view: android.widget.AbsListView?, state: Int) {
                if (state == android.widget.AbsListView.OnScrollListener.SCROLL_STATE_TOUCH_SCROLL) hideKeyboard()
            }
            override fun onScroll(v: android.widget.AbsListView?, a: Int, b: Int, c: Int) {}
        })

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                refreshList()
                val q = s?.toString().orEmpty()
                if (drawerOpen && prefs.autoLaunch && q.isNotBlank() && adapter.count == 1) {
                    launch(adapter.getItem(0), search)
                }
            }
        })
        search.setOnEditorActionListener { _, actionId, event ->
            val go = actionId == EditorInfo.IME_ACTION_GO ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            if (go && adapter.count > 0) {
                launch(adapter.getItem(0), search); true
            } else go
        }
    }

    private fun refreshList() {
        val items = AppStore.filter(visibleApps(), search.text.toString())
        adapter.items = items
        empty.visibility = if (items.isEmpty() && allApps.isNotEmpty()) View.VISIBLE else View.GONE
    }

    private fun openDrawer() {
        if (drawerOpen) return
        drawerOpen = true
        if (!prefs.seenHint) {
            prefs.seenHint = true
            firstHint.visibility = View.GONE
        }
        search.setText("")
        list.setSelection(0)
        drawer.visibility = View.VISIBLE
        drawer.alpha = 0f
        drawer.translationY = root.height * 0.06f
        drawer.animate().alpha(1f).translationY(0f).setDuration(180).withEndAction(null).start()
        home.animate().alpha(0f).setDuration(150).start()
        if (prefs.autoKeyboard) {
            search.requestFocus()
            search.postDelayed({ if (drawerOpen) imm.showSoftInput(search, InputMethodManager.SHOW_IMPLICIT) }, 60)
        }
    }

    private fun closeDrawer(animate: Boolean) {
        if (!drawerOpen) return
        drawerOpen = false
        hideKeyboard()
        search.clearFocus()
        drawer.animate().cancel()
        home.animate().cancel()
        if (animate) {
            drawer.animate().alpha(0f).translationY(root.height * 0.06f).setDuration(160)
                .withEndAction { drawer.visibility = View.GONE; search.setText("") }.start()
            home.animate().alpha(1f).setDuration(180).start()
        } else {
            drawer.visibility = View.GONE
            home.alpha = 1f
            search.setText("")
        }
    }

    private fun hideKeyboard() {
        imm.hideSoftInputFromWindow(search.windowToken, 0)
    }

    private fun isListAtTop(): Boolean {
        if (list.childCount == 0) return true
        return list.firstVisiblePosition == 0 && list.getChildAt(0).top >= list.paddingTop
    }

    // ---------------------------------------------------------------- gestures

    private val swipeMinDist by lazy { Ui.dp(this, 70f) }
    private val swipeMinVel by lazy { Ui.dp(this, 300f) }

    private val homeGestures by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                e1 ?: return false
                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                if (abs(dy) > abs(dx)) {
                    if (abs(dy) < swipeMinDist || abs(vy) < swipeMinVel) return false
                    if (dy < 0) openDrawer()
                    else if (prefs.swipeDownNotifications) expandNotifications() else return false
                } else {
                    if (!prefs.sideSwipes || abs(dx) < swipeMinDist * 1.3f || abs(vx) < swipeMinVel) return false
                    if (dx > 0) openDialer() else openCamera()
                }
                flung = true
                return true
            }
        }).apply { setIsLongpressEnabled(false) }
    }

    private val drawerGestures by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                e1 ?: return false
                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                if (dy > swipeMinDist && abs(dy) > abs(dx) * 1.5f && vy > swipeMinVel && listAtTopOnDown) {
                    closeDrawer(animate = true)
                    flung = true
                    return true
                }
                return false
            }
        }).apply { setIsLongpressEnabled(false) }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        flung = false
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) listAtTopOnDown = isListAtTop()
        if (drawerOpen) drawerGestures.onTouchEvent(ev) else homeGestures.onTouchEvent(ev)
        if (flung) {
            // Don't let the swipe also count as a tap on whatever was under the finger.
            val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
            return true
        }
        return super.dispatchTouchEvent(ev)
    }

    @SuppressLint("WrongConstant")
    private fun expandNotifications() {
        try {
            val sbs = getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sbs)
        } catch (_: Throwable) {
        }
    }

    // ---------------------------------------------------------------- actions

    private fun launch(e: AppEntry, from: View?) {
        try {
            val bounds = from?.let { v ->
                val loc = IntArray(2); v.getLocationOnScreen(loc)
                Rect(loc[0], loc[1], loc[0] + v.width, loc[1] + v.height)
            }
            val opts = from?.let {
                ActivityOptions.makeScaleUpAnimation(it, 0, 0, it.width, it.height).toBundle()
            }
            launcherApps.startMainActivity(e.component, e.user, bounds, opts)
        } catch (t: Throwable) {
            Toast.makeText(this, "Can't open ${e.label}", Toast.LENGTH_SHORT).show()
            scheduleReload(e.packageName)
        }
    }

    private fun openDialer() = safeStart(Intent(Intent.ACTION_DIAL))

    private fun openCamera() = safeStart(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))

    private fun safeStart(intent: Intent) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (t: Throwable) {
            Toast.makeText(this, "No app found for that", Toast.LENGTH_SHORT).show()
        }
    }

    private fun isDefaultLauncher(): Boolean {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val r = packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)
        return r?.activityInfo?.packageName == packageName
    }

    private fun showMenu(e: AppEntry, anchor: View, fromHome: Boolean) {
        val favs = prefs.favorites.toMutableList()
        val isFav = e.key in favs
        val pm = PopupMenu(this, anchor)
        val m = pm.menu
        if (isFav) m.add(0, 1, 0, "Remove from home") else m.add(0, 1, 0, "Add to home")
        if (fromHome && isFav) {
            val idx = favs.indexOf(e.key)
            if (idx > 0) m.add(0, 2, 1, "Move up")
            if (idx < favs.size - 1) m.add(0, 3, 2, "Move down")
        }
        m.add(0, 4, 3, "Rename")
        if (!fromHome) m.add(0, 5, 4, "Hide")
        m.add(0, 6, 5, "App info")
        m.add(0, 7, 6, "Uninstall")
        pm.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    if (isFav) favs.remove(e.key)
                    else if (favs.size >= Prefs.MAX_FAVORITES) {
                        Toast.makeText(this, "Keep it to ${Prefs.MAX_FAVORITES} apps — that's the point", Toast.LENGTH_SHORT).show()
                    } else favs.add(e.key)
                    prefs.favorites = favs
                    renderFavorites()
                }
                2, 3 -> {
                    val i = favs.indexOf(e.key)
                    val j = if (item.itemId == 2) i - 1 else i + 1
                    if (i >= 0 && j in favs.indices) {
                        favs[i] = favs[j]; favs[j] = e.key
                        prefs.favorites = favs
                        renderFavorites()
                    }
                }
                4 -> renameDialog(e)
                5 -> {
                    prefs.hidden = prefs.hidden + e.key
                    refreshList()
                    Toast.makeText(this, "${e.label} hidden. Unhide it in settings.", Toast.LENGTH_SHORT).show()
                }
                6 -> try {
                    launcherApps.startAppDetailsActivity(e.component, e.user, null, null)
                } catch (_: Throwable) {
                }
                7 -> safeStart(
                    Intent(Intent.ACTION_DELETE, Uri.parse("package:${e.packageName}"))
                        .putExtra(Intent.EXTRA_USER, e.user)
                )
            }
            true
        }
        pm.show()
    }

    private fun renameDialog(e: AppEntry) {
        val input = EditText(this).apply {
            setText(prefs.rename(e.key) ?: e.originalLabel)
            setSelectAllOnFocus(true)
            setSingleLine()
        }
        val pad = Ui.dp(this, 20f)
        val box = FrameLayout(this).apply { setPadding(pad, pad / 2, pad, 0); addView(input) }
        AlertDialog.Builder(this)
            .setTitle("Rename")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                val name = input.text.toString()
                prefs.setRename(e.key, if (name.trim() == e.originalLabel) null else name)
                AppStore.applyLabel(e, prefs)
                AppStore.sort(allApps.toMutableList().also { allApps = it })
                refreshList(); renderFavorites()
            }
            .setNeutralButton("Reset") { _, _ ->
                prefs.setRename(e.key, null)
                AppStore.applyLabel(e, prefs)
                AppStore.sort(allApps.toMutableList().also { allApps = it })
                refreshList(); renderFavorites()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------------------------------------------------------------- insets

    @Suppress("DEPRECATION")
    private fun setupInsets() {
        val side = Ui.dp(this, 28f)
        val dockPad = Ui.dp(this, 8f)
        root.setOnApplyWindowInsetsListener { _, insets ->
            var top: Int; var bottom: Int; var left: Int; var right: Int; var ime: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val sb = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                top = sb.top; bottom = sb.bottom; left = sb.left; right = sb.right
                ime = insets.getInsets(WindowInsets.Type.ime()).bottom
            } else {
                top = insets.systemWindowInsetTop; bottom = insets.stableInsetBottom
                left = insets.systemWindowInsetLeft; right = insets.systemWindowInsetRight
                ime = insets.systemWindowInsetBottom
            }
            home.setPadding(side + left, top + Ui.dp(this, 12f), side + right, bottom + dockPad)
            // Align the glyphs (not their touch targets) with the text edges.
            phone.translationX = -Ui.dp(this, 14f).toFloat()
            camera.translationX = Ui.dp(this, 14f).toFloat()
            drawer.setPadding(left, top, right, max(bottom, ime))
            insets
        }
    }
}
