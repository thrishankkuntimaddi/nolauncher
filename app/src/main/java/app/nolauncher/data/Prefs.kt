package app.nolauncher.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Tiny persisted state: which apps live on home, which are hidden, custom names. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("nolauncher", Context.MODE_PRIVATE)
    private val names = context.getSharedPreferences("nolauncher_names", Context.MODE_PRIVATE)

    private val _pinned = MutableStateFlow(
        sp.getString(K_PINNED, "").orEmpty().split('\n').filter { it.isNotBlank() }
    )
    val pinned: StateFlow<List<String>> = _pinned.asStateFlow()

    private val _hidden = MutableStateFlow(sp.getStringSet(K_HIDDEN, emptySet()).orEmpty().toSet())
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    private val _renames = MutableStateFlow(
        names.all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()
    )
    val renames: StateFlow<Map<String, String>> = _renames.asStateFlow()

    private val _groups = MutableStateFlow(AppGroup.listFromJson(sp.getString(K_GROUPS, null)))
    val groups: StateFlow<List<AppGroup>> = _groups.asStateFlow()

    /** Bumped when the automatic layout (groups, dock, panels) is improved, so it re-runs once. */
    var layoutVersion: Int
        get() = sp.getInt(K_LAYOUT_VERSION, if (sp.getBoolean(K_GROUPS_SEEDED, false)) 1 else 0)
        set(value) = sp.edit { putInt(K_LAYOUT_VERSION, value) }

    /** Small monochrome icons in the bottom pill. */
    val dock = KeyList(K_DOCK, MAX_DOCK, canFill = true)
    /** Panel that slides in from the right (swipe left on home). */
    val rightPanel = KeyList(K_RIGHT, MAX_PANEL)
    /** Panel that slides in from the left (swipe right on home). */
    val leftPanel = KeyList(K_LEFT, MAX_PANEL, canFill = true)

    /** [canFill]: this list can fill itself with the apps you use most. */
    inner class KeyList(private val prefKey: String, val max: Int, canFill: Boolean = false) {
        private val _flow = MutableStateFlow(
            sp.getString(prefKey, "").orEmpty().split('\n').filter { it.isNotBlank() }
        )
        val flow: StateFlow<List<String>> = _flow.asStateFlow()

        private val _auto = MutableStateFlow(canFill && sp.getBoolean(prefKey + AUTO, true))
        val auto: StateFlow<Boolean> = _auto.asStateFlow()

        /** Turning it off brings back the apps you had chosen yourself. */
        fun setAuto(on: Boolean) {
            if (on == _auto.value) return
            _auto.value = on
            sp.edit { putBoolean(prefKey + AUTO, on); remove(K_FILLED) }
            val chosen = sp.getString(prefKey + CHOSEN, null)
            if (!on && chosen != null) {
                sp.edit { remove(prefKey + CHOSEN) }
                set(chosen.split('\n').filter { it.isNotBlank() })
                dedupe()
            }
        }

        /** Apps already here keep their spot; only the ones you've stopped using make way. */
        internal fun fill(want: List<String>, size: Int) {
            if (want.isEmpty()) return
            val cur = _flow.value
            if (!sp.contains(prefKey + CHOSEN)) sp.edit { putString(prefKey + CHOSEN, cur.joinToString("\n")) }
            val new = want.filter { it !in cur }.iterator()
            val next = cur.map { if (it in want || !new.hasNext()) it else new.next() }.toMutableList()
            while (new.hasNext()) next += new.next()
            while (next.size > size) next.removeAt(next.indexOfLast { it !in want })
            set(next)
        }

        fun set(keys: List<String>) {
            val next = keys.distinct().take(max)
            _flow.value = next
            sp.edit { putString(prefKey, next.joinToString("\n")) }
        }

        /** Returns false if the list is full. */
        fun toggle(key: String): Boolean {
            val cur = _flow.value
            if (key !in cur && cur.size >= max) return false
            // Choosing by hand means it's yours from now on.
            if (_auto.value) {
                _auto.value = false
                sp.edit { putBoolean(prefKey + AUTO, false); remove(prefKey + CHOSEN) }
            }
            if (key in cur) { set(cur - key); return true }
            unplace(key)
            set(cur + key)
            return true
        }

        fun remove(key: String) { if (key in _flow.value) set(_flow.value - key) }
    }

    init { dedupe() }

    /** Where an app sits now, in words; null if it's only in All apps. */
    fun placeOf(key: String): String? = when (key) {
        in _pinned.value -> "Home"
        in rightPanel.flow.value -> "Swipe left"
        in leftPanel.flow.value -> "Swipe right"
        in dock.flow.value -> "Dock"
        else -> null
    }

    /** An app lives in one place only: adding it somewhere takes it out of where it was. */
    private fun unplace(key: String) {
        if (key in _pinned.value) setPinned(key, false)
        dock.remove(key)
        rightPanel.remove(key)
        leftPanel.remove(key)
    }

    /** Clears duplicates from older versions or the automatic layout: home wins, then swipe left, swipe right and the dock. */
    fun dedupe() {
        val home = _pinned.value.toSet()
        val panel = rightPanel.flow.value.filter { it !in home }
        if (panel != rightPanel.flow.value) rightPanel.set(panel)
        val left = leftPanel.flow.value.filter { it !in home && it !in panel }
        if (left != leftPanel.flow.value) leftPanel.set(left)
        val rest = dock.flow.value.filter { it !in home && it !in panel && it !in left }
        if (rest != dock.flow.value) dock.set(rest)
    }

    /** When the lists last filled themselves, so it happens once a day. */
    var filled: String?
        get() = sp.getString(K_FILLED, null)
        set(value) = sp.edit { putString(K_FILLED, value) }

    /** [mostUsed] first to the swipe right panel, the next ones to the dock. Home and the swipe left panel stay as you set them. */
    fun fill(mostUsed: List<String>) {
        val free = mostUsed.filter { it !in _pinned.value && it !in rightPanel.flow.value }
        if (leftPanel.auto.value) {
            leftPanel.fill(free.filter { dock.auto.value || it !in dock.flow.value }.take(FILL_PANEL), FILL_PANEL)
            dedupe()
        }
        if (dock.auto.value) dock.fill(free.filter { it !in leftPanel.flow.value }.take(FILL_DOCK), FILL_DOCK)
    }

    fun setGroups(groups: List<AppGroup>) {
        _groups.value = groups
        sp.edit { putString(K_GROUPS, AppGroup.listToJson(groups)) }
    }

    fun updateGroup(id: String, f: (AppGroup) -> AppGroup) =
        setGroups(_groups.value.map { if (it.id == id) f(it) else it })

    fun addGroup(name: String): AppGroup =
        AppGroup(AppGroup.newId(), name, emptyList()).also { setGroups(_groups.value + it) }

    fun deleteGroup(id: String) = setGroups(_groups.value.filterNot { it.id == id })

    fun moveGroupUp(id: String) {
        val l = _groups.value.toMutableList()
        val i = l.indexOfFirst { it.id == id }
        if (i > 0) { l.add(i - 1, l.removeAt(i)); setGroups(l) }
    }

    var onboarded: Boolean
        get() = sp.getBoolean(K_ONBOARDED, false)
        set(value) = sp.edit { putBoolean(K_ONBOARDED, value) }

    /** Returns false if the home screen is already full. */
    fun setPinned(key: String, pin: Boolean): Boolean {
        val cur = _pinned.value
        val next = when {
            pin && key in cur -> cur
            pin && cur.size >= MAX_PINNED -> return false
            pin -> { unplace(key); cur + key }
            else -> cur - key
        }
        _pinned.value = next
        sp.edit { putString(K_PINNED, next.joinToString("\n")) }
        return true
    }

    /** Same apps, new order (drag to rearrange). */
    fun setPinnedOrder(keys: List<String>) {
        val next = keys.distinct().filter { it in _pinned.value }.take(MAX_PINNED)
        _pinned.value = next
        sp.edit { putString(K_PINNED, next.joinToString("\n")) }
    }

    fun setHidden(key: String, hide: Boolean) {
        val next = if (hide) _hidden.value + key else _hidden.value - key
        _hidden.value = next
        sp.edit { putStringSet(K_HIDDEN, next) }
        if (hide) {
            setPinned(key, false)
            dock.remove(key); rightPanel.remove(key); leftPanel.remove(key)
        }
    }

    fun rename(key: String, name: String?) {
        val clean = name?.trim().orEmpty()
        names.edit { if (clean.isEmpty()) remove(key) else putString(key, clean) }
        _renames.value = if (clean.isEmpty()) _renames.value - key else _renames.value + (key to clean)
    }

    companion object {
        const val MAX_PINNED = 7
        private const val K_PINNED = "pinned"
        private const val K_HIDDEN = "hidden"
        private const val K_ONBOARDED = "onboarded"
        private const val K_GROUPS = "groups"
        private const val K_GROUPS_SEEDED = "groups_seeded"
        private const val K_LAYOUT_VERSION = "layout_version"
        private const val K_DOCK = "dock"
        private const val K_RIGHT = "panel_right"
        private const val K_LEFT = "panel_left"
        private const val K_FILLED = "filled"
        private const val AUTO = "_auto"
        private const val CHOSEN = "_chosen"
        const val MAX_DOCK = 12
        const val FILL_PANEL = 6
        const val FILL_DOCK = 8
        const val MAX_PANEL = 10
    }
}
