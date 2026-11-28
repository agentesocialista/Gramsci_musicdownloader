package com.gramsci.app.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally

private const val MOVE = 280
private const val FADE_IN = 210
private const val FADE_OUT = 150

/**
 * Material-like screen motion: the incoming screen slides in while the old one
 * drifts slightly in the opposite direction. `forward` follows the navigation
 * order, so going back mirrors the animation.
 */
fun screenEnter(forward: Boolean = true): EnterTransition =
    fadeIn(animationSpec = tween(FADE_IN)) +
        slideInHorizontally(
            initialOffsetX = { width -> if (forward) width / 7 else -width / 7 },
            animationSpec = tween(MOVE),
        )

fun screenExit(forward: Boolean = true): ExitTransition =
    fadeOut(animationSpec = tween(FADE_OUT)) +
        slideOutHorizontally(
            targetOffsetX = { width -> if (forward) -width / 14 else width / 14 },
            animationSpec = tween(MOVE - 60),
        )
