package com.fitbuddy.domain.validation

import com.fitbuddy.domain.model.UserProfile

enum class ProfileError {
    NAME_TOO_LONG,
    BIRTH_YEAR_OUT_OF_RANGE,
    HEIGHT_OUT_OF_RANGE,
    DAYS_PER_WEEK_OUT_OF_RANGE,
    SESSION_MINUTES_OUT_OF_RANGE,
    NOTE_TOO_LONG,
}

object ProfileRules {
    const val MAX_NAME_LENGTH = 40
    const val MAX_NOTE_LENGTH = 500
    const val MIN_AGE = 13
    const val MAX_AGE = 100
    val HEIGHT_CM = 100..250
    val DAYS_PER_WEEK = 1..7
    val SESSION_MINUTES = 10..180

    fun birthYearRange(currentYear: Int): IntRange = (currentYear - MAX_AGE)..(currentYear - MIN_AGE)

    /** Returns every rule the profile breaks; empty means valid. Unset optional fields are always valid. */
    fun validate(profile: UserProfile, currentYear: Int): Set<ProfileError> = buildSet {
        if ((profile.displayName?.length ?: 0) > MAX_NAME_LENGTH) add(ProfileError.NAME_TOO_LONG)
        profile.birthYear?.let { if (it !in birthYearRange(currentYear)) add(ProfileError.BIRTH_YEAR_OUT_OF_RANGE) }
        profile.heightCm?.let { if (it !in HEIGHT_CM) add(ProfileError.HEIGHT_OUT_OF_RANGE) }
        profile.daysPerWeek?.let { if (it !in DAYS_PER_WEEK) add(ProfileError.DAYS_PER_WEEK_OUT_OF_RANGE) }
        profile.sessionMinutes?.let { if (it !in SESSION_MINUTES) add(ProfileError.SESSION_MINUTES_OUT_OF_RANGE) }
        if ((profile.limitationsNote?.length ?: 0) > MAX_NOTE_LENGTH) add(ProfileError.NOTE_TOO_LONG)
    }
}
