package com.lt.videodownloader.navigation

import kotlinx.serialization.Serializable

enum class AppTab {
    HOME,
    DOWNLOADS,
    COMPLETED,
    SETTINGS,
}

@Serializable
sealed interface AppRoute {
    @Serializable
    data object Home : AppRoute

    @Serializable
    data object Downloads : AppRoute

    @Serializable
    data object Completed : AppRoute

    @Serializable
    data object Settings : AppRoute
}

fun AppTab.toRoute(): AppRoute = when (this) {
    AppTab.HOME -> AppRoute.Home
    AppTab.DOWNLOADS -> AppRoute.Downloads
    AppTab.COMPLETED -> AppRoute.Completed
    AppTab.SETTINGS -> AppRoute.Settings
}
