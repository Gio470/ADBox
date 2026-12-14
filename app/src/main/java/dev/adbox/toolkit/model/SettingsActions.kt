package dev.adbox.toolkit.model

// Preferences changed on the General page of Settings. FinaSU's part keeps how the app looks.

internal fun ADBoxViewModel.changeUsbEngine(enabled:Boolean){if(busy||connections.isNotEmpty()){notice="Disconnect first";return};queuedUsb=enabled;preferences.edit().putBoolean("queuedUsb",enabled).apply()}
internal fun ADBoxViewModel.changeReconnect(enabled:Boolean){autoReconnect=enabled;preferences.edit().putBoolean("reconnect",enabled).apply();publishConnections()}
internal fun ADBoxViewModel.changeBackground(enabled:Boolean){backgroundConnections=enabled;preferences.edit().putBoolean("background",enabled).apply();publishConnections()}
internal fun ADBoxViewModel.clearHistory(){history=emptyList();fastbootHistory=emptyList();preferences.edit().remove("history").remove("fastbootHistory").apply()}
