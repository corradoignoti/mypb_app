package it.corradoignoti.mypb.settings

import android.content.Context
import androidx.core.content.edit
import it.corradoignoti.mypb.core.SearchPreferences

/**
 * What the app remembers on the device (iOS UserDefaults): the search
 * defaults chosen in Impostazioni and the last presentation seen. Never
 * sent anywhere; `allowBackup="false"` keeps it out of backups too, as the
 * privacy policy says.
 */
class AppPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mypb", Context.MODE_PRIVATE)

    var search: SearchPreferences
        get() = SearchPreferences.decode(prefs.getString(SEARCH_KEY, null))
        set(value) = prefs.edit { putString(SEARCH_KEY, value.encode()) }

    /** Last [Onboarding.VERSION] the user dismissed; 0 = never. */
    var onboardingSeenVersion: Int
        get() = prefs.getInt(ONBOARDING_KEY, 0)
        set(value) = prefs.edit { putInt(ONBOARDING_KEY, value) }

    /** Last [WhatsNew.VERSION] the user dismissed; 0 = never. */
    var whatsNewSeenVersion: Int
        get() = prefs.getInt(WHATS_NEW_KEY, 0)
        set(value) = prefs.edit { putInt(WHATS_NEW_KEY, value) }

    private companion object {
        const val SEARCH_KEY = "searchPreferences"
        const val ONBOARDING_KEY = "onboardingSeenVersion"
        const val WHATS_NEW_KEY = "whatsNewSeenVersion"
    }
}

object Onboarding {
    /**
     * Bump to show the presentation again to users who update from an older
     * version (only with the owner's say-so). New installs always see it.
     * 1 = MyPB 1.1, the first Android version.
     */
    const val VERSION = 1
}

object WhatsNew {
    /**
     * Bump with a new "Novità" box, shown once to users who saw the
     * presentation in an earlier version. 1 = Elettrico (MyPB 1.3).
     */
    const val VERSION = 1
}
