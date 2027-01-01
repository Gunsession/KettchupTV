package com.kettchuptv.tv.data

import android.content.Context
import android.media.AudioAttributes
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.webrtc.*
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.ConcurrentHashMap

/**
 * Party voice chat: audio only, one WebRTC connection to each other person in the voice chat,
 * always through the Odyssey TURN relay (phones never see each other's addresses). Nothing is
 * recorded; the microphone is on only while you're in voice and not muted.
 */
object VoiceChat {
    const val MAX = 10
    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var factory: PeerConnectionFactory? = null
    private var source: AudioSource? = null
    private var track: AudioTrack? = null
    private var ice: List<PeerConnection.IceServer> = emptyList()
    private var partyId: String? = null
    private var me = ""
    private val peers = ConcurrentHashMap<String, PeerConnection>()
    /** ICE candidates that came before the other side's description was set. */
    private val pending = ConcurrentHashMap<String, MutableList<IceCandidate>>()
    private fun drain(code: String) { val pc = peers[code] ?: return; pending.remove(code)?.forEach { pc.addIceCandidate(it) } }

    private val _on = MutableStateFlow(false)
    val on: StateFlow<Boolean> = _on
    private val _muted = MutableStateFlow(false)
    val muted: StateFlow<Boolean> = _muted
    private val _talking = MutableStateFlow<List<String>>(emptyList())
    /** Names of the others in the voice chat. */
    val others: StateFlow<List<String>> = _talking
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private data class Cand(val mid: String? = null, val idx: Int = 0, val cand: String? = null)
    /** type: offer, answer, or ices (a bundle of ICE candidates, sent together to spare the server). */
    private data class Sig(val type: String, val sdp: String? = null, val ices: List<Cand>? = null)

    private fun ensureFactory(context: Context): PeerConnectionFactory = factory ?: run {
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context.applicationContext).createInitializationOptions())
        // Play voices like media (loudspeaker, media volume); the phone's own echo cancelling stays on.
        val adm = JavaAudioDeviceModule.builder(context.applicationContext)
            .setUseHardwareAcousticEchoCanceler(true).setUseHardwareNoiseSuppressor(true)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .createAudioDeviceModule()
        PeerConnectionFactory.builder().setAudioDeviceModule(adm).createPeerConnectionFactory().also { factory = it }
    }

    /** Joins the voice chat of party [id]. The caller has already been granted the microphone. */
    suspend fun start(context: Context, id: String): Boolean {
        if (_on.value) return true
        _error.value = null
        val creds = Party.turn(id) ?: run { _error.value = "Voice chat isn't available right now."; return false }
        Party.voice(id, true)?.let { e -> _error.value = if (e == "voice_full") "Voice chat is full ($MAX people)." else "Couldn't join voice chat."; return false }
        val f = ensureFactory(context)
        ice = listOf(PeerConnection.IceServer.builder(creds.urls).setUsername(creds.username).setPassword(creds.credential).createIceServer())
        source = f.createAudioSource(MediaConstraints().apply {
            mandatory += MediaConstraints.KeyValuePair("googEchoCancellation", "true")
            mandatory += MediaConstraints.KeyValuePair("googNoiseSuppression", "true")
            mandatory += MediaConstraints.KeyValuePair("googAutoGainControl", "true")
        })
        track = f.createAudioTrack("mic", source).apply { setEnabled(true) }
        partyId = id; _muted.value = false; _on.value = true
        renewJob?.cancel(); renewJob = scope.launch { while (true) { kotlinx.coroutines.delay(50 * 60_000L); renew() } }
        return true
    }

    private var renewJob: kotlinx.coroutines.Job? = null
    private fun config() = PeerConnection.RTCConfiguration(ice).apply {
        iceTransportsType = PeerConnection.IceTransportsType.RELAY
        sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
    }
    /** Relay logins last an hour: fetch a fresh one every 50 minutes and reconnect through it
     *  (the caller side restarts ICE; the other side just answers the new offer). */
    private suspend fun renew() {
        val id = partyId ?: return
        val c = Party.turn(id) ?: return
        ice = listOf(PeerConnection.IceServer.builder(c.urls).setUsername(c.username).setPassword(c.credential).createIceServer())
        peers.forEach { (code, pc) -> pc.setConfiguration(config()); if (me < code) call(code, restart = true) }
    }

    fun setMuted(m: Boolean) { _muted.value = m; track?.setEnabled(!m) }

    fun stop() {
        val id = partyId
        renewJob?.cancel(); renewJob = null
        peers.values.forEach { runCatching { it.close() } }
        peers.clear(); pending.clear()
        runCatching { track?.dispose() }; runCatching { source?.dispose() }
        track = null; source = null; partyId = null
        _on.value = false; _talking.value = emptyList()
        if (id != null) scope.launch { Party.voice(id, false) }
    }

    /** Called with every party poll: connects to newcomers, drops leavers, handles offers and answers. */
    fun onPoll(v: PartyView) {
        if (!_on.value || v.id != partyId) return
        me = v.me
        val others = v.voice.filter { it.code != me }
        _talking.value = others.map { it.name }
        val codes = others.map { it.code }.toSet()
        peers.keys.filter { it !in codes }.forEach { peers.remove(it)?.close() }
        // The lower device code calls; the other answers. Avoids both sides calling at once.
        others.filter { !peers.containsKey(it.code) && me < it.code }.forEach { call(it.code) }
        v.signals.forEach { s -> runCatching { handle(s.from, gson.fromJson(s.data, Sig::class.java)) } }
    }

    /** Sends one signal, retrying a few times if the server is busy (429) or unreachable. */
    private fun send(to: String, s: Sig) {
        val id = partyId ?: return
        scope.launch {
            repeat(4) { n -> if (Party.signal(id, to, gson.toJson(s))) return@launch; kotlinx.coroutines.delay(1_000L shl n) }
        }
    }
    /** Candidates collected for ~400 ms, then sent as one message per person. */
    private val outgoing = ConcurrentHashMap<String, MutableList<Cand>>()
    private fun queueIce(to: String, c: Cand) {
        val first = outgoing[to] == null
        outgoing.getOrPut(to) { java.util.Collections.synchronizedList(mutableListOf()) }.add(c)
        if (first) scope.launch { kotlinx.coroutines.delay(400); outgoing.remove(to)?.let { send(to, Sig("ices", ices = it.toList())) } }
    }

    private fun connection(code: String): PeerConnection? = peers[code] ?: run {
        val f = factory ?: return null
        val cfg = config()
        val pc = f.createPeerConnection(cfg, object : PeerConnection.Observer {
            override fun onIceCandidate(c: IceCandidate) = queueIce(code, Cand(c.sdpMid, c.sdpMLineIndex, c.sdp))
            override fun onSignalingChange(s: PeerConnection.SignalingState?) {}
            // Lost the path (network change, expired relay login): the caller side reconnects.
            override fun onIceConnectionChange(s: PeerConnection.IceConnectionState?) {
                if (s == PeerConnection.IceConnectionState.FAILED && me < code) scope.launch { renew() }
            }
            override fun onIceConnectionReceivingChange(b: Boolean) {}
            override fun onIceGatheringChange(s: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(c: Array<out IceCandidate>?) {}
            override fun onAddStream(s: MediaStream?) {}
            override fun onRemoveStream(s: MediaStream?) {}
            override fun onDataChannel(d: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(r: RtpReceiver?, s: Array<out MediaStream>?) {}
        }) ?: return null
        track?.let { pc.addTrack(it, listOf("odyssey")) }
        peers[code] = pc
        pc
    }

    private fun call(code: String, restart: Boolean = false) {
        val pc = connection(code) ?: return
        val mc = MediaConstraints().apply { if (restart) mandatory += MediaConstraints.KeyValuePair("IceRestart", "true") }
        pc.createOffer(sdp { d -> pc.setLocalDescription(sdp {}, d); send(code, Sig("offer", sdp = d.description)) }, mc)
    }

    private fun handle(from: String, s: Sig) {
        when (s.type) {
            "offer" -> {
                val pc = connection(from) ?: return
                pc.setRemoteDescription(sdp {
                    drain(from)
                    pc.createAnswer(sdp { d -> pc.setLocalDescription(sdp {}, d); send(from, Sig("answer", sdp = d.description)) }, MediaConstraints())
                }, SessionDescription(SessionDescription.Type.OFFER, s.sdp))
            }
            "answer" -> peers[from]?.setRemoteDescription(sdp { drain(from) }, SessionDescription(SessionDescription.Type.ANSWER, s.sdp))
            "ices" -> s.ices.orEmpty().forEach { x ->
                val c = IceCandidate(x.mid, x.idx, x.cand)
                val pc = peers[from]
                if (pc?.remoteDescription != null) pc.addIceCandidate(c) else pending.getOrPut(from) { mutableListOf() }.add(c)
            }
        }
    }

    /** SdpObserver that runs [done] on success (with the description, when there is one). */
    private fun sdp(done: (SessionDescription) -> Unit) = object : SdpObserver {
        override fun onCreateSuccess(d: SessionDescription) = done(d)
        override fun onSetSuccess() = done(SessionDescription(SessionDescription.Type.ANSWER, ""))
        override fun onCreateFailure(e: String?) {}
        override fun onSetFailure(e: String?) {}
    }
}
