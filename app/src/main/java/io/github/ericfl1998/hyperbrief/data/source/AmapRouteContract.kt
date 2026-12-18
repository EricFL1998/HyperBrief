package io.github.ericfl1998.hyperbrief.data.source

internal object AmapRouteContract {
    const val PACKAGE = "com.autonavi.minimap"
    const val WIDGET_PROVIDER = "com.autonavi.bundle.routecommute.desktopwidget.RouteCommuteWidgetProvider"
    const val WAKEUP_RECEIVER = "com.autonavi.minimap.app.WakeupReceiver"
    const val ACTION_QUERY_ROUTE = "io.github.ericfl1998.hyperbrief.action.AMAP_QUERY_ROUTE"
    const val EXTRA_ROUTE_KEY = "route_key"
    const val EXTRA_DESTINATION = "destination"
    const val EXTRA_KIND = "kind"
    const val KIND_TRAIN = "train"
    const val KIND_FLIGHT = "flight"
    const val KIND_EVENT = "event"
}
