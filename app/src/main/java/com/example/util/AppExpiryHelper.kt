package com.example.util

import java.util.Calendar
import java.util.TimeZone

/**
 * Checks whether the device clock (evaluated in GMT+05:30 / IST) has reached
 * or passed the mandatory version expiry cutoff date: 15 Jan 2027 00:00:00 GMT+5:30.
 */
object AppExpiryHelper {

    const val IST_TIMEZONE_ID = "GMT+05:30"
    const val EXPIRY_YEAR = 2027
    const val EXPIRY_MONTH = Calendar.JANUARY
    const val EXPIRY_DAY = 15

    /**
     * Cutoff epoch milliseconds corresponding to 2027-01-15 00:00:00.000 GMT+05:30 (IST).
     */
    val cutoffEpochMillis: Long by lazy {
        Calendar.getInstance(TimeZone.getTimeZone(IST_TIMEZONE_ID)).apply {
            clear()
            set(Calendar.YEAR, EXPIRY_YEAR)
            set(Calendar.MONTH, EXPIRY_MONTH)
            set(Calendar.DAY_OF_MONTH, EXPIRY_DAY)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /**
     * Returns true when [nowMillis] (defaulting to current device time) is on or after
     * 15 Jan 2027 00:00:00 GMT+05:30.
     */
    fun isAppExpired(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return nowMillis >= cutoffEpochMillis
    }
}
