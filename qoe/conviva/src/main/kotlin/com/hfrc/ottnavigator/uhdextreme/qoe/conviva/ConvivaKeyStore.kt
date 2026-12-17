package com.hfrc.ottnavigator.uhdextreme.qoe.conviva

/**
 * Runtime source of the Conviva customer key.
 *
 * The app wiring task supplies an implementation backed by the encrypted preference store
 * (`EncryptedSharedPreferences` on API 23+, documented private-file fallback below 23). This
 * module only sees the interface: the key is never compiled into this module and never logged.
 * A non-blank value returned here overrides the BuildConfig value.
 */
fun interface ConvivaKeyStore {
    /** The customer key, or null/blank when the runtime store has none configured. */
    fun customerKey(): String?
}
