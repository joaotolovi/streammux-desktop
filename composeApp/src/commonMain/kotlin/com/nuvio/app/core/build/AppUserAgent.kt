package com.nuvio.app.core.build

internal val appUserAgent: String
    get() = stream.streammux.app.StreamMux.appAgent ?: "${AppVersionPolicy.userAgentAppName}/${AppVersionPolicy.displayVersionName.ifBlank { "dev" }}"
