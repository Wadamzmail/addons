package dev.mutwakil.androidide.pair.plugin.domain

import dev.mutwakil.androidide.pair.plugin.data.ProtocolMessage

interface OutboundSink {
    fun send(message: ProtocolMessage)
}
