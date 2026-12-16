package ru.gusev.tastyandtochka.client.data

import platform.Foundation.NSBundle

/** Set via the BACKEND_BASE_URL build setting (Info.plist key BackendBaseUrl); the simulator reaches the Mac as localhost. */
actual fun defaultBaseUrl(): String =
    (NSBundle.mainBundle.objectForInfoDictionaryKey("BackendBaseUrl") as? String)?.takeIf { it.isNotBlank() }
        ?: "http://localhost:8080/api/v1"
