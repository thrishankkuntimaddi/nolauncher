package app.nolauncher

import android.app.Application
import app.nolauncher.data.AppRepository
import app.nolauncher.data.History
import app.nolauncher.data.IconLoader
import app.nolauncher.data.Limits
import app.nolauncher.data.Prefs
import app.nolauncher.data.Todos
import app.nolauncher.data.Usage
import app.nolauncher.data.Widgets

class NoLauncherApp : Application() {
    lateinit var prefs: Prefs
        private set
    lateinit var repo: AppRepository
        private set
    lateinit var limits: Limits
        private set
    lateinit var icons: IconLoader
        private set

    lateinit var widgets: Widgets
        private set
    lateinit var todos: Todos
        private set
    lateinit var history: History
        private set
    lateinit var usage: Usage
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        repo = AppRepository(this)
        limits = Limits(this)
        icons = IconLoader(this)
        history = History(this)
        usage = Usage(this, history)
        repo.onLaunch = usage::opened
        widgets = Widgets(this, history)
        todos = Todos(this, history)
        todos.syncReminders()
    }
}
