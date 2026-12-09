package ru.itoltec.swypent.appearance

import android.animation.ValueAnimator
import android.content.ContentResolver
import android.os.Build
import android.provider.Settings

internal fun systemAnimationsEnabled(resolver: ContentResolver): Boolean =
    (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled()) &&
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
