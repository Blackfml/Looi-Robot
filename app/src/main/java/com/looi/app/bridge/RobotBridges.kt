package com.looi.app.bridge

import com.looi.app.model.BodyEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** Protocolo BLE ASCII/JSON futuro para base ESP32 com 2 motores, servo e sensores de penhasco/obstáculo. */
interface RobotBodyController {
    val events: Flow<BodyEvent>
    suspend fun move(leftSpeed: Int, rightSpeed: Int)
    suspend fun tiltHead(deg: Int)
    suspend fun stop()
}

class NoOpRobotBodyController : RobotBodyController {
    override val events: Flow<BodyEvent> = emptyFlow()
    override suspend fun move(leftSpeed: Int, rightSpeed: Int) = Unit
    override suspend fun tiltHead(deg: Int) = Unit
    override suspend fun stop() = Unit
}

class Esp32BleBridge : RobotBodyController {
    private val delegate = NoOpRobotBodyController()
    override val events: Flow<BodyEvent> get() = delegate.events
    override suspend fun move(leftSpeed: Int, rightSpeed: Int) = delegate.move(leftSpeed, rightSpeed)
    override suspend fun tiltHead(deg: Int) = delegate.tiltHead(deg)
    override suspend fun stop() = delegate.stop()
}

/** Contrato para o PC Agent (implementado por PcBridgeClient). */
interface ScreenCompanionBridge {
    suspend fun requestScreen(maxWidth: Int, quality: Int, focusActiveWindow: Boolean): com.looi.app.model.ScreenResult
    fun isConnected(): Boolean
}

/** Contrato futuro de telepresença/avatar remoto via WebRTC. */
interface RemoteAvatarTransport {
    suspend fun connect(roomToken: String)
    suspend fun sendVideoJpeg(frame: ByteArray)
    fun close()
}
