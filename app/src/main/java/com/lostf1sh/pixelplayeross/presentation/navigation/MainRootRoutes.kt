package com.lostf1sh.pixelplayeross.presentation.navigation

internal fun isMainRootRoute(route: String?): Boolean = when (route) {
    Screen.Tracker.route,
    Screen.Home.route,
    Screen.Search.route,
    Screen.Library.route -> true
    else -> false
}

internal fun mainRootRouteIndex(route: String?): Int? = when (route) {
    Screen.Tracker.route -> 0
    Screen.Home.route -> 1
    Screen.Search.route -> 2
    Screen.Library.route -> 3
    else -> null
}
