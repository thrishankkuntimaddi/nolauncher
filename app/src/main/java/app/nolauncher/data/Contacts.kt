package app.nolauncher.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One phone number of someone in your contacts. */
data class Person(val name: String, val number: String, val kind: String)

/** Looks people up only while you type a search; nothing is kept. */
object Contacts {
    private const val MAX = 6

    fun allowed(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    suspend fun search(context: Context, query: String): List<Person> = withContext(Dispatchers.IO) {
        runCatching {
            val found = ArrayList<Person>()
            context.contentResolver.query(
                Uri.withAppendedPath(Phone.CONTENT_FILTER_URI, Uri.encode(query.trim())),
                arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.TYPE, Phone.LABEL), null, null, Phone.DISPLAY_NAME,
            )?.use { c ->
                while (c.moveToNext()) {
                    val number = c.getString(1) ?: continue
                    found += Person(c.getString(0) ?: number, number, Phone.getTypeLabel(context.resources, c.getInt(2), c.getString(3)).toString())
                }
            }
            // The same number is often stored by several accounts, spaced differently.
            found.distinctBy { p -> p.name to p.number.filter { it.isDigit() }.takeLast(9) }.take(MAX)
        }.getOrDefault(emptyList())
    }
}
