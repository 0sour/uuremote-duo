package com.sour.duoremote.protocol.rtc

import android.content.Context
import android.media.AudioAttributes
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.sour.duoremote.protocol.signaling.SignalingClient
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpCapabilities
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.ArrayDeque
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Receive-only WebRTC peer for the UU controller role.
 *
 * The controller creates the offer, five ordered data channels, and recvonly
 * video/audio transceivers. SDP/ICE are exchanged through SignalingClient.
 * The renderer owns the EglBase and attaches itself to the remote video track.
 */
class UuRtcClient(
    context: Context,
    private val eglContext: EglBase.Context,
    private val listener: Listener,
    private val preferredCodec: String = VideoCodecPreferences.H264,
) {

    interface Listener {
        fun onLocalOffer(sdp: String)
        fun onLocalAnswer(sdp: String)
        fun onLocalCandidate(candidate: IceCandidate)
        fun onRemoteVideoTrack(track: VideoTrack)

        /** All remote video tracks seen so far on this connection, in discovery order. */
        fun onRemoteVideoTracks(tracks: List<VideoTrack>) {}

        /** Requested codec is unavailable on this device and was downgraded for this session. */
        fun onCodecFallback(requested: String, actual: String) {}
        fun onDataChannel(label: String, channel: DataChannel)
        fun onConnectionState(state: PeerConnection.PeerConnectionState)
        fun onIceConnectionState(state: PeerConnection.IceConnectionState)
        fun onFailure(error: Throwable)

        /** Text frame received on the CONTROL channel (host -> controller, e.g. gpd_vibration). */
        fun onControlMessage(text: String) = Unit

        /** Binary frame received on TEXT_DATA_CHANNEL (clipboard / legacy ROM messages). */
        fun onTextMessage(bytes: ByteArray) = Unit
    }

    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()
    private val closed = AtomicBoolean(false)
    private val pendingCandidates = ArrayDeque<IceCandidate>()
    private var factory: PeerConnectionFactory? = null
    private var peer: PeerConnection? = null
    private var iceId: String = ""
    private var remoteDescriptionSet = false
    private var statsDumped = false
    private val channels = LinkedHashMap<String, DataChannel>()

    fun start(grant: SignalingClient.ControlGrant, roomIceServers: JsonArray?) {
        executor.execute {
            if (closed.get()) return@execute
            try {
                startInternal(grant, grant.iceServers ?: roomIceServers)
            } catch (e: Throwable) {
                fail(e)
            }
        }
    }

    /** Apply a raw soac payload: {"client_id":..., "data":{...}} */
    fun handleSignal(payload: JsonObject) {
        executor.execute {
            if (closed.get()) return@execute
            try {
                applySignal(payload)
            } catch (e: Throwable) {
                fail(e)
            }
        }
    }

    fun setAudioPlayout(enabled: Boolean) {
        executor.execute {
            peer?.setAudioPlayout(enabled)
        }
    }

    fun collectStats(callback: (RtcStatsSnapshot) -> Unit) {
        executor.execute {
            val connection = peer ?: return@execute
            connection.getStats { report ->
                val stats = report.statsMap
                val video = stats.values.firstOrNull {
                    it.type == "inbound-rtp" &&
                        (it.members["kind"] == "video" || it.members["mediaType"] == "video")
                }
                if (!statsDumped) {
                    statsDumped = true
                    val entries = stats.values.filter {
                        it.type == "inbound-rtp" &&
                            (it.members["kind"] == "video" || it.members["mediaType"] == "video")
                    }
                }
                val members = video?.members.orEmpty()
                // Follow the transport's actual selected pair. Picking the first
                // succeeded/nominated candidate-pair can latch onto a stale ICE path whose
                // RTT stays at a transient spike (e.g. 823/2055 ms) after the network recovers.
                val selectedPairId = stats.values.firstOrNull { it.type == "transport" }
                    ?.members
                    ?.get("selectedCandidatePairId") as? String
                val pair = selectedPairId?.let { stats[it] }
                    ?.takeIf { it.type == "candidate-pair" }
                    ?: stats.values.firstOrNull {
                        it.type == "candidate-pair" &&
                            it.members["state"] == "succeeded" &&
                            it.members["nominated"] == true
                    }
                    ?: stats.values.firstOrNull {
                        it.type == "candidate-pair" && it.members["state"] == "succeeded"
                    }
                val pairMembers = pair?.members.orEmpty()
                val currentRtt = (pairMembers["currentRoundTripTime"] as? Number)?.toDouble()
                val totalRtt = (pairMembers["totalRoundTripTime"] as? Number)?.toDouble() ?: 0.0
                val responses = (pairMembers["responsesReceived"] as? Number)?.toDouble() ?: 0.0
                val rttSeconds = currentRtt?.takeIf { it.isFinite() && it > 0.0 }
                    ?: if (totalRtt.isFinite() && totalRtt > 0.0 && responses > 0.0) {
                        totalRtt / responses
                    } else {
                        0.0
                    }
                val codecId = members["codecId"] as? String
                val codec = codecId?.let { stats[it] }
                    ?.members
                    ?.get("mimeType") as? String
                val jitterBufferEmitted =
                    (members["jitterBufferEmittedCount"] as? Number)?.toDouble() ?: 0.0
                val jitterBufferDelay =
                    (members["jitterBufferDelay"] as? Number)?.toDouble() ?: 0.0
                callback(
                    RtcStatsSnapshot(
                        fps = (members["framesPerSecond"] as? Number)?.toDouble() ?: 0.0,
                        width = (members["frameWidth"] as? Number)?.toInt() ?: 0,
                        height = (members["frameHeight"] as? Number)?.toInt() ?: 0,
                        bytesReceived = (members["bytesReceived"] as? Number)?.toLong() ?: 0L,
                        packetsReceived = (members["packetsReceived"] as? Number)?.toLong() ?: 0L,
                        packetsLost = (members["packetsLost"] as? Number)?.toLong() ?: 0L,
                        framesReceived = (members["framesReceived"] as? Number)?.toLong() ?: 0L,
                        ssrc = (members["ssrc"] as? Number)?.toLong() ?: 0L,
                        framesDecoded = (members["framesDecoded"] as? Number)?.toLong() ?: 0L,
                        framesDropped = (members["framesDropped"] as? Number)?.toLong() ?: 0L,
                        keyFramesDecoded = (members["keyFramesDecoded"] as? Number)?.toLong() ?: 0L,
                        nackCount = (members["nackCount"] as? Number)?.toLong() ?: 0L,
                        pliCount = (members["pliCount"] as? Number)?.toLong() ?: 0L,
                        firCount = (members["firCount"] as? Number)?.toLong() ?: 0L,
                        pauseCount = (members["pauseCount"] as? Number)?.toLong() ?: 0L,
                        framesAssembled =
                            (members["framesAssembledFromMultiplePackets"] as? Number)?.toLong() ?: 0L,
                        totalDecodeMs =
                            (members["totalDecodeTime"] as? Number)?.toDouble()?.times(1000.0) ?: 0.0,
                        totalProcessingMs =
                            (members["totalProcessingDelay"] as? Number)?.toDouble()?.times(1000.0) ?: 0.0,
                        totalAssemblyMs =
                            (members["totalAssemblyTime"] as? Number)?.toDouble()?.times(1000.0) ?: 0.0,
                        rttMs = rttSeconds * 1000.0,
                        jitterMs = ((members["jitter"] as? Number)?.toDouble() ?: 0.0) * 1000.0,
                        jitterBufferMs = if (jitterBufferEmitted > 0.0) {
                            jitterBufferDelay / jitterBufferEmitted * 1000.0
                        } else {
                            0.0
                        },
                        freezeCount = (members["freezeCount"] as? Number)?.toLong() ?: 0L,
                        freezeMs = ((members["totalFreezesDuration"] as? Number)?.toDouble()
                            ?: 0.0) * 1000.0,
                        codec = codec,
                    ),
                )
            }
        }
    }

    data class RtcStatsSnapshot(
        val fps: Double,
        val width: Int,
        val height: Int,
        val bytesReceived: Long,
        val packetsReceived: Long = 0L,
        val packetsLost: Long,
        val framesReceived: Long = 0L,
        val ssrc: Long = 0L,
        val framesDecoded: Long = 0L,
        val framesDropped: Long = 0L,
        val keyFramesDecoded: Long = 0L,
        val nackCount: Long = 0L,
        val pliCount: Long = 0L,
        val firCount: Long = 0L,
        val pauseCount: Long = 0L,
        val framesAssembled: Long = 0L,
        val totalDecodeMs: Double = 0.0,
        val totalProcessingMs: Double = 0.0,
        val totalAssemblyMs: Double = 0.0,
        val rttMs: Double,
        val jitterMs: Double = 0.0,
        val jitterBufferMs: Double = 0.0,
        val freezeCount: Long = 0L,
        val freezeMs: Double = 0.0,
        val codec: String?,
    )

    fun sendControl(bytes: ByteArray): Boolean {
        val channel = channels[CONTROL_CHANNEL] ?: return false
        if (channel.state() != DataChannel.State.OPEN) return false
        return channel.send(DataChannel.Buffer(java.nio.ByteBuffer.wrap(bytes), true))
    }

    /** Sends a binary payload on a named data channel (used by the SendToRom fallback). */
    fun sendControlText(text: String): Boolean {
        return sendControl(text.toByteArray(Charsets.UTF_8))
    }

    fun sendBinary(label: String, bytes: ByteArray): Boolean {
        val channel = channels[label] ?: return false
        if (channel.state() != DataChannel.State.OPEN) return false
        return channel.send(DataChannel.Buffer(java.nio.ByteBuffer.wrap(bytes), true))
    }

    /**
     * Official TEXT-channel protobufs use PPID 51 (the non-binary frame type), even though the
     * payload is raw protobuf rather than UTF-8. Match that framing for FTP RPCs.
     */
    fun sendProtobufText(label: String, bytes: ByteArray): Boolean {
        val channel = channels[label] ?: return false
        if (channel.state() != DataChannel.State.OPEN) return false
        return channel.send(DataChannel.Buffer(java.nio.ByteBuffer.wrap(bytes), false))
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        executor.execute {
            channels.values.forEach {
                runCatching { it.unregisterObserver() }
                runCatching { it.close() }
                runCatching { it.dispose() }
            }
            channels.clear()
            pendingCandidates.clear()
            peer?.let {
                runCatching { it.close() }
                runCatching { it.dispose() }
            }
            peer = null
            factory?.let { runCatching { it.dispose() } }
            factory = null
        }
        executor.shutdown()
    }

    private fun startInternal(grant: SignalingClient.ControlGrant, roomIceServers: JsonArray?) {
        ensureFactory()
        statsDumped = false
        iceId = grant.iceId
        val config = PeerConnection.RTCConfiguration(parseIceServers(grant.iceServers ?: roomIceServers))
        config.sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        config.bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
        config.iceTransportsType = if (grant.forceRelay) {
            PeerConnection.IceTransportsType.RELAY
        } else {
            PeerConnection.IceTransportsType.ALL
        }
        val connection = factory?.createPeerConnection(config, observer)
            ?: throw IllegalStateException("无法创建 WebRTC PeerConnection")
        peer = connection
        // Receive-only controller: never capture microphone audio. Remote audio playout is
        // applied by SessionController right after start().
        connection.setAudioRecording(false)

        val video = connection.addTransceiver(
            MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
            RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY),
        )
        val videoCodecs = factory?.getRtpReceiverCapabilities(MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO)
            ?.codecs
            .orEmpty()
        val requestedCodec = preferredCodec
        val effectiveCodec = if (
            requestedCodec == VideoCodecPreferences.H265 &&
            !VideoCodecPreferences.hasH265(videoCodecs)
        ) {
            listener.onCodecFallback(requestedCodec, VideoCodecPreferences.H264)
            VideoCodecPreferences.H264
        } else {
            requestedCodec
        }
        var preferred = VideoCodecPreferences.withRtx(videoCodecs, effectiveCodec)
        if (preferred.isNotEmpty()) {
            val applied = runCatching { video.setCodecPreferences(preferred) }.isSuccess
            if (!applied && effectiveCodec == VideoCodecPreferences.H265) {
                listener.onCodecFallback(requestedCodec, VideoCodecPreferences.H264)
                preferred = VideoCodecPreferences.h264WithRtx(videoCodecs)
                if (preferred.isNotEmpty()) runCatching { video.setCodecPreferences(preferred) }
            }
        }
        connection.addTransceiver(
            MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
            RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY),
        )

        CHANNELS.forEach { label ->
            val channel = connection.createDataChannel(
                label,
                DataChannel.Init().apply { ordered = true },
            )
            channel.registerObserver(dataChannelObserver(label))
            channels[label] = channel
        }

        connection.createOffer(object : SdpObserver {
            override fun onCreateSuccess(sdp: SessionDescription) {
                val raw = sdp.description
                val offerHasH265 = raw.lineSequence().any {
                    it.startsWith("a=rtpmap:") && it.contains(" H265/")
                }
                val munged = SessionDescription(
                    sdp.type,
                    H264RtxSdp.prepareOffer(
                        raw,
                        if (offerHasH265) VideoCodecPreferences.H265 else VideoCodecPreferences.H264,
                    ),
                )
                connection.setLocalDescription(object : SdpObserver {
                    override fun onCreateSuccess(description: SessionDescription) = Unit
                    override fun onSetSuccess() {
                        val localSdp = connection.localDescription?.description ?: munged.description
                        recordSdpSummary("offer", localSdp)
                        listener.onLocalOffer(localSdp)
                    }

                    override fun onCreateFailure(error: String) = fail(IllegalStateException(error))
                    override fun onSetFailure(error: String) = fail(IllegalStateException(error))
                }, munged)
            }

            override fun onSetSuccess() = Unit
            override fun onCreateFailure(error: String) = fail(IllegalStateException(error))
            override fun onSetFailure(error: String) = fail(IllegalStateException(error))
        }, MediaConstraints())
    }

    private fun applySignal(payload: JsonObject) {
        val data = payload.getAsJsonObject("data") ?: return
        val signalIceId = data.stringOrNull("ice_id")
        if (signalIceId != null && signalIceId != iceId) return
        when (data.stringOrNull("type")) {
            "answer" -> {
                val sdp = data.stringOrNull("sdp") ?: return
                recordSdpSummary("answer", sdp)
                VideoAnswerSdp.validate(sdp, preferredCodec)?.let {
                    throw IllegalStateException(it)
                }
                setRemote(SessionDescription(SessionDescription.Type.ANSWER, sdp), answer = true)
            }

            "offer", "restart_ice" -> {
                val sdp = data.stringOrNull("sdp") ?: return
                recordSdpSummary("remote_offer", sdp)
                setRemote(SessionDescription(SessionDescription.Type.OFFER, sdp), answer = false)
            }

            "candidate" -> {
                val source = data.getAsJsonObject("candidate") ?: data
                val candidate = source.stringOrNull("candidate") ?: return
                if (candidate.isBlank()) return
                val remote = IceCandidate(
                    source.stringOrNull("sdpMid") ?: "0",
                    source.get("sdpMLineIndex")?.takeIf { !it.isJsonNull }?.asInt ?: 0,
                    candidate,
                )
                if (remoteDescriptionSet) {
                    peer?.addIceCandidate(remote)
                } else {
                    if (pendingCandidates.size >= MAX_PENDING_CANDIDATES) {
                        throw IllegalStateException("远端 ICE 候选过多")
                    }
                    pendingCandidates.addLast(remote)
                }
            }
        }
    }

    private fun recordSdpSummary(label: String, sdp: String) {
        var h264 = 0
        var h265 = 0
        var rtx = 0
        var nack = 0
        var pli = 0
        var fir = 0
        sdp.lineSequence().forEach { line ->
            if (line.startsWith("a=rtpmap:")) {
                when {
                    line.contains(" H264/") -> h264++
                    line.contains(" H265/") || line.contains(" HEVC/") -> h265++
                    line.contains(" rtx/") -> rtx++
                }
            } else if (line.startsWith("a=rtcp-fb:")) {
                when {
                    line.endsWith(" nack") -> nack++
                    line.endsWith(" nack pli") -> pli++
                    line.endsWith(" ccm fir") -> fir++
                }
            }
        }
    }

    private fun setRemote(description: SessionDescription, answer: Boolean) {
        val connection = peer ?: return
        connection.setRemoteDescription(object : SdpObserver {
            override fun onCreateSuccess(description: SessionDescription) = Unit
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                while (pendingCandidates.isNotEmpty()) {
                    connection.addIceCandidate(pendingCandidates.removeFirst())
                }
                if (!answer) createAnswer(connection)
            }

            override fun onCreateFailure(error: String) = fail(IllegalStateException(error))
            override fun onSetFailure(error: String) = fail(IllegalStateException(error))
        }, description)
    }

    private fun createAnswer(connection: PeerConnection) {
        connection.createAnswer(object : SdpObserver {
            override fun onCreateSuccess(sdp: SessionDescription) {
                connection.setLocalDescription(object : SdpObserver {
                    override fun onCreateSuccess(description: SessionDescription) = Unit
                    override fun onSetSuccess() {
                        listener.onLocalAnswer(connection.localDescription?.description ?: sdp.description)
                    }

                    override fun onCreateFailure(error: String) = fail(IllegalStateException(error))
                    override fun onSetFailure(error: String) = fail(IllegalStateException(error))
                }, sdp)
            }

            override fun onSetSuccess() = Unit
            override fun onCreateFailure(error: String) = fail(IllegalStateException(error))
            override fun onSetFailure(error: String) = fail(IllegalStateException(error))
        }, MediaConstraints())
    }

    private fun ensureFactory() {
        if (factory != null) return
        synchronized(FACTORY_LOCK) {
            if (!initialized.get()) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(appContext)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions(),
                )
                initialized.set(true)
            }
        }
        // Receive-only playback must use the media stream. WebRTC's default
        // USAGE_VOICE_COMMUNICATION builds a VOIP_PLAYBACK AudioTrack on STREAM_VOICE_CALL,
        // which fails on some handheld HALs (e.g. Retroid Pocket Duo) or routes at call volume.
        val playbackAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val audio = JavaAudioDeviceModule.builder(appContext)
            .setAudioAttributes(playbackAttributes)
            .setUseHardwareAcousticEchoCanceler(false)
            .setUseHardwareNoiseSuppressor(false)
            .createAudioDeviceModule()
        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audio)
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglContext))
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglContext, true, true))
            .createPeerConnectionFactory()
    }

    private fun parseIceServers(value: JsonArray?): List<PeerConnection.IceServer> {
        if (value == null) return emptyList()
        val result = ArrayList<PeerConnection.IceServer>()
        value.forEach { element ->
            if (!element.isJsonObject) return@forEach
            val server = element.asJsonObject
            val urls = when (val raw = server.get("urls") ?: server.get("url")) {
                null -> return@forEach
                is com.google.gson.JsonArray -> raw.mapNotNull { it.takeIf { e -> e.isJsonPrimitive }?.asString }
                else -> listOfNotNull(raw.takeIf { it.isJsonPrimitive }?.asString)
            }
            val username = server.stringOrNull("username")
            val credential = server.stringOrNull("credential") ?: server.stringOrNull("password")
            urls.filter { it.isNotBlank() }.forEach { url ->
                val builder = PeerConnection.IceServer.builder(url)
                if (username != null) builder.setUsername(username)
                if (credential != null) builder.setPassword(credential)
                result += builder.createIceServer()
            }
        }
        return result
    }

    private fun dataChannelObserver(label: String): DataChannel.Observer = object : DataChannel.Observer {
        override fun onBufferedAmountChange(previousAmount: Long) = Unit
        override fun onStateChange() {
            val channel = channels[label] ?: return
            if (channel.state() == DataChannel.State.OPEN) listener.onDataChannel(label, channel)
        }

        override fun onMessage(buffer: DataChannel.Buffer) {
            val data = buffer.data
            if (!data.hasRemaining()) return
            val bytes = ByteArray(data.remaining())
            data.get(bytes)
            when {
                // CONTROL carries both JSON commands and protobuf handshakes. Try the raw
                // payload first, then the JSON path for the normal action messages.
                label == CONTROL_CHANNEL -> {
                    listener.onTextMessage(bytes)
                    if (!buffer.binary) {
                        listener.onControlMessage(String(bytes, Charsets.UTF_8))
                    }
                }

                // Protobuf handshakes/FTP RPCs may arrive as PPID 53 binary or PPID 51 text
                // frames depending on the host version; accept both on every tool channel.
                label == TEXT_CHANNEL ||
                    label == FILE_CHANNEL ||
                    label == BINARY_CHANNEL ||
                    label == STREAMER_CHANNEL ->
                    listener.onTextMessage(bytes)
            }
        }
    }

    private val remoteVideoTracks = ArrayList<VideoTrack>()

    private val observer = object : PeerConnection.Observer {
        override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
            listener.onIceConnectionState(state)
        }

        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) = Unit
        override fun onIceCandidate(candidate: IceCandidate) {
            listener.onLocalCandidate(candidate)
        }

        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) = Unit
        override fun onAddStream(stream: org.webrtc.MediaStream) = Unit
        override fun onRemoveStream(stream: org.webrtc.MediaStream) = Unit

        override fun onDataChannel(channel: DataChannel) {
            val label = channel.label()
            channels[label] = channel
            channel.registerObserver(dataChannelObserver(label))
        }

        override fun onRenegotiationNeeded() = Unit

        override fun onTrack(transceiver: RtpTransceiver) {
            val track = transceiver.receiver.track()
            if (track !is VideoTrack) return
            val snapshot = synchronized(remoteVideoTracks) {
                if (remoteVideoTracks.none { it === track }) remoteVideoTracks.add(track)
                remoteVideoTracks.toList()
            }
            listener.onRemoteVideoTrack(track)
            listener.onRemoteVideoTracks(snapshot)
        }

        override fun onConnectionChange(state: PeerConnection.PeerConnectionState) {
            listener.onConnectionState(state)
        }
    }

    private fun fail(error: Throwable) {
        if (closed.get()) return
        listener.onFailure(error)
    }

    private fun JsonObject.stringOrNull(name: String): String? {
        val value = get(name) ?: return null
        if (value.isJsonNull) return null
        return runCatching { value.asString }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    companion object {
        const val CONTROL_CHANNEL = "CONTROL_DATA_CHANNEL"
        const val TEXT_CHANNEL = "TEXT_DATA_CHANNEL"
        const val STREAMER_CHANNEL = "STREAMER_DATA_CHANNEL"
        const val FILE_CHANNEL = "FILE_DATA_CHANNEL"
        const val BINARY_CHANNEL = "BINARY_DATA_CHANNEL"
        private const val MAX_PENDING_CANDIDATES = 128
        private val CHANNELS = listOf(
            CONTROL_CHANNEL,
            TEXT_CHANNEL,
            STREAMER_CHANNEL,
            FILE_CHANNEL,
            BINARY_CHANNEL,
        )
        private val FACTORY_LOCK = Any()
        private val initialized = AtomicBoolean(false)
    }
}
