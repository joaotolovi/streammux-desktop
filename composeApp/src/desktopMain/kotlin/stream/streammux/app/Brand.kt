package stream.streammux.app

/** The name this edition goes by on the computer: windows, folders, media keys. */
internal val brand: String = if (StreamMuxConfig.ENABLED) "StreamMux" else "Nuvio"
